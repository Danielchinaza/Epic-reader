package com.example.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.db.BookEntity
import com.example.data.db.ChapterSummary
import com.example.data.preferences.ReaderPreferences
import com.example.data.preferences.ReaderSettings
import com.example.data.repository.BookRepository
import com.example.domain.model.ReadingMode
import com.example.domain.model.SentenceItem
import com.example.domain.model.VoiceOption
import com.example.domain.narration.TextSegmenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class SleepTimerOption(val label: String, val minutes: Int?) {
    OFF("Off", null),
    MIN_10("10 min", 10),
    MIN_15("15 min", 15),
    MIN_30("30 min", 30),
    MIN_45("45 min", 45),
    MIN_60("60 min", 60),
    END_OF_CHAPTER("End of chapter", -1)
}

data class PlaybackUiState(
    val activeBook: BookEntity? = null,
    val chapters: List<ChapterSummary> = emptyList(),
    val currentChapterIndex: Int = 0,
    val currentChapterTitle: String = "",
    val paragraphs: List<String> = emptyList(),
    val sentences: List<SentenceItem> = emptyList(),
    val activeSentenceIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isLoadingChapter: Boolean = false,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepRemainingSeconds: Int? = null,
    val errorMessage: String? = null
)

class PlaybackController(
    private val context: Context,
    private val repository: BookRepository,
    private val preferences: ReaderPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val droneEngine = AmbientDroneEngine()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var currentSettings: ReaderSettings = ReaderSettings()
    private var sleepTimerJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null
    private var chapterBaseSentenceOffset: Int = 0

    private val ttsEngine: ExpressiveTtsEngine = ExpressiveTtsEngine(
        context = context,
        onSentenceActive = { sentenceIdx ->
            scope.launch {
                _state.update { it.copy(activeSentenceIndex = sentenceIdx) }
                persistProgress(sentenceIdx)
            }
        },
        onSentenceCompleted = { _ -> },
        onChapterFinished = {
            scope.launch {
                handleChapterFinished()
            }
        },
        onTtsError = { msg ->
            scope.launch {
                pauseInternal()
                _state.update { it.copy(errorMessage = msg) }
            }
        }
    )

    val ttsAvailability: StateFlow<TtsAvailability> = ttsEngine.availability
    val availableVoices: StateFlow<List<VoiceOption>> = ttsEngine.voices

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (_state.value.isPlaying) pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                droneEngine.setVolume(currentSettings.ambientVolume * 0.25f)
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                droneEngine.setVolume(currentSettings.ambientVolume)
            }
        }
    }

    init {
        scope.launch {
            preferences.settingsFlow.collectLatest { newSettings ->
                val prev = currentSettings
                currentSettings = newSettings
                droneEngine.setVolume(newSettings.ambientVolume)

                if (_state.value.isPlaying) {
                    if (newSettings.readingMode == ReadingMode.EPIC) {
                        droneEngine.start(newSettings.ambientVolume)
                    } else {
                        droneEngine.stop()
                    }
                    val needsRestart = prev.readingMode != newSettings.readingMode ||
                        prev.speechSpeed != newSettings.speechSpeed ||
                        prev.speechPitch != newSettings.speechPitch ||
                        prev.selectedVoiceName != newSettings.selectedVoiceName
                    if (needsRestart) {
                        ttsEngine.startFrom(
                            sentences = _state.value.sentences,
                            startSentenceIndex = _state.value.activeSentenceIndex,
                            settings = newSettings
                        )
                    }
                } else {
                    ttsEngine.updateSettings(newSettings)
                }
            }
        }
    }

    fun refreshVoices() {
        ttsEngine.reinitialize()
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun openBook(bookId: Long, autoPlay: Boolean = false) {
        scope.launch {
            val book = repository.getBookById(bookId) ?: return@launch
            val summaries = repository.getChapterSummaries(bookId)
            val targetChapter = book.currentChapterIndex.coerceIn(0, (summaries.size - 1).coerceAtLeast(0))
            val targetSentence = book.currentSentenceIndex.coerceAtLeast(0)

            _state.update {
                it.copy(
                    activeBook = book,
                    chapters = summaries,
                    isLoadingChapter = true,
                    errorMessage = null
                )
            }

            loadChapterInternal(
                book = book,
                summaries = summaries,
                chapterIndex = targetChapter,
                startSentenceIndex = targetSentence,
                autoPlay = autoPlay
            )
        }
    }

    private suspend fun loadChapterInternal(
        book: BookEntity,
        summaries: List<ChapterSummary>,
        chapterIndex: Int,
        startSentenceIndex: Int,
        autoPlay: Boolean
    ) {
        val chapter = repository.getChapter(book.id, chapterIndex)
        if (chapter == null) {
            _state.update { it.copy(isLoadingChapter = false, isPlaying = false) }
            return
        }

        val paragraphs = TextSegmenter.decodeParagraphs(chapter.paragraphsJson)
        val sentences = TextSegmenter.segmentChapter(paragraphs)
        val safeSentence = startSentenceIndex.coerceIn(0, (sentences.size - 1).coerceAtLeast(0))
        chapterBaseSentenceOffset = summaries
            .filter { it.chapterIndex < chapterIndex }
            .sumOf { it.sentenceCount }

        _state.update {
            it.copy(
                activeBook = book.copy(
                    currentChapterIndex = chapterIndex,
                    currentSentenceIndex = safeSentence
                ),
                currentChapterIndex = chapterIndex,
                currentChapterTitle = chapter.title,
                paragraphs = paragraphs,
                sentences = sentences,
                activeSentenceIndex = safeSentence,
                isLoadingChapter = false
            )
        }

        persistProgress(safeSentence)

        if (autoPlay && sentences.isNotEmpty()) {
            startPlaybackAt(safeSentence)
        } else {
            notifyServiceState()
        }
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    fun play() {
        val st = _state.value
        if (st.activeBook == null || st.sentences.isEmpty()) return
        startPlaybackAt(st.activeSentenceIndex)
    }

    fun tapSentence(sentenceIndex: Int) {
        val st = _state.value
        if (st.sentences.isEmpty()) return
        val safe = sentenceIndex.coerceIn(0, st.sentences.lastIndex)
        _state.update { it.copy(activeSentenceIndex = safe) }
        persistProgressAsync(safe)
        startPlaybackAt(safe)
    }

    private fun startPlaybackAt(sentenceIndex: Int) {
        val availability = ttsAvailability.value
        if (availability is TtsAvailability.NoVoicesInstalled) {
            _state.update {
                it.copy(errorMessage = "No Text-to-Speech voices installed. Open Android TTS settings to install a free voice.")
            }
            return
        }
        if (availability is TtsAvailability.Error) {
            _state.update { it.copy(errorMessage = availability.message) }
            return
        }
        if (availability is TtsAvailability.Initializing) {
            _state.update { it.copy(errorMessage = "Voice engine is still initializing. Please try again in a moment.") }
            return
        }

        requestAudioFocus()
        _state.update { it.copy(isPlaying = true, activeSentenceIndex = sentenceIndex, errorMessage = null) }

        if (currentSettings.readingMode == ReadingMode.EPIC) {
            droneEngine.start(currentSettings.ambientVolume)
        } else {
            droneEngine.stop()
        }

        ttsEngine.startFrom(
            sentences = _state.value.sentences,
            startSentenceIndex = sentenceIndex,
            settings = currentSettings
        )
        startOrUpdateService()
    }

    fun pause() {
        pauseInternal()
        notifyServiceState()
    }

    fun stopCompletely() {
        pauseInternal()
        val intent = Intent(context, NarrationPlaybackService::class.java).apply {
            action = NarrationPlaybackService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
    }

    private fun pauseInternal() {
        ttsEngine.stop()
        droneEngine.stop()
        abandonAudioFocus()
        _state.update { it.copy(isPlaying = false) }
    }

    fun nextSentence() {
        val st = _state.value
        if (st.sentences.isEmpty()) return
        val next = st.activeSentenceIndex + 1
        if (next <= st.sentences.lastIndex) {
            jumpToSentence(next)
        } else {
            nextChapter()
        }
    }

    fun previousSentence() {
        val st = _state.value
        if (st.sentences.isEmpty()) return
        val prev = st.activeSentenceIndex - 1
        if (prev >= 0) {
            jumpToSentence(prev)
        } else {
            previousChapter()
        }
    }

    fun nextParagraph() {
        val st = _state.value
        val curP = st.sentences.getOrNull(st.activeSentenceIndex)?.paragraphIndex ?: return
        val nextIdx = st.sentences.indexOfFirst { it.paragraphIndex > curP }
        if (nextIdx >= 0) {
            jumpToSentence(nextIdx)
        } else {
            nextChapter()
        }
    }

    fun previousParagraph() {
        val st = _state.value
        val cur = st.sentences.getOrNull(st.activeSentenceIndex) ?: return
        val startOfCurrent = st.sentences.indexOfFirst { it.paragraphIndex == cur.paragraphIndex }
        if (st.activeSentenceIndex > startOfCurrent) {
            jumpToSentence(startOfCurrent)
        } else {
            val prevP = (cur.paragraphIndex - 1).coerceAtLeast(0)
            val prevIdx = st.sentences.indexOfFirst { it.paragraphIndex == prevP }
            if (prevIdx >= 0 && prevP < cur.paragraphIndex) {
                jumpToSentence(prevIdx)
            } else {
                previousChapter()
            }
        }
    }

    fun nextChapter() {
        val st = _state.value
        val book = st.activeBook ?: return
        val nextCh = st.currentChapterIndex + 1
        if (nextCh < st.chapters.size) {
            jumpToChapter(nextCh, autoPlay = st.isPlaying)
        } else {
            pause()
        }
    }

    fun previousChapter() {
        val st = _state.value
        val prevCh = (st.currentChapterIndex - 1).coerceAtLeast(0)
        if (prevCh != st.currentChapterIndex) {
            jumpToChapter(prevCh, autoPlay = st.isPlaying)
        } else {
            jumpToSentence(0)
        }
    }

    fun jumpToChapter(chapterIndex: Int, autoPlay: Boolean = _state.value.isPlaying) {
        val st = _state.value
        val book = st.activeBook ?: return
        if (chapterIndex !in st.chapters.indices) return
        val wasPlaying = autoPlay
        ttsEngine.stop()
        scope.launch {
            loadChapterInternal(
                book = book,
                summaries = st.chapters,
                chapterIndex = chapterIndex,
                startSentenceIndex = 0,
                autoPlay = wasPlaying
            )
        }
    }

    private fun jumpToSentence(sentenceIdx: Int) {
        val st = _state.value
        val safe = sentenceIdx.coerceIn(0, (st.sentences.size - 1).coerceAtLeast(0))
        _state.update { it.copy(activeSentenceIndex = safe) }
        persistProgressAsync(safe)
        if (st.isPlaying) {
            startPlaybackAt(safe)
        } else {
            notifyServiceState()
        }
    }

    private suspend fun handleChapterFinished() {
        val st = _state.value
        if (st.sleepTimerOption == SleepTimerOption.END_OF_CHAPTER) {
            pauseInternal()
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingSeconds = null) }
            notifyServiceState()
            return
        }
        val nextCh = st.currentChapterIndex + 1
        val book = st.activeBook
        if (book != null && nextCh < st.chapters.size) {
            loadChapterInternal(
                book = book,
                summaries = st.chapters,
                chapterIndex = nextCh,
                startSentenceIndex = 0,
                autoPlay = true
            )
        } else {
            pauseInternal()
            notifyServiceState()
        }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val mins = option.minutes
        if (option == SleepTimerOption.OFF) {
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingSeconds = null) }
            return
        }
        if (option == SleepTimerOption.END_OF_CHAPTER) {
            _state.update { it.copy(sleepTimerOption = option, sleepRemainingSeconds = null) }
            return
        }
        val totalSeconds = (mins ?: 0) * 60
        _state.update { it.copy(sleepTimerOption = option, sleepRemainingSeconds = totalSeconds) }
        sleepTimerJob = scope.launch {
            var remaining = totalSeconds
            while (isActive && remaining > 0) {
                delay(1000L)
                if (_state.value.isPlaying) {
                    remaining--
                    _state.update { it.copy(sleepRemainingSeconds = remaining) }
                }
            }
            if (isActive && remaining <= 0) {
                pauseInternal()
                _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingSeconds = null) }
                notifyServiceState()
            }
        }
    }

    private fun persistProgressAsync(sentenceIdx: Int) {
        scope.launch { persistProgress(sentenceIdx) }
    }

    private suspend fun persistProgress(sentenceIdx: Int) {
        val st = _state.value
        val book = st.activeBook ?: return
        val completed = (chapterBaseSentenceOffset + sentenceIdx).coerceIn(0, book.totalSentences)
        repository.updateProgress(
            bookId = book.id,
            chapterIndex = st.currentChapterIndex,
            sentenceIndex = sentenceIdx,
            completedSentences = completed
        )
    }

    private fun startOrUpdateService() {
        val intent = Intent(context, NarrationPlaybackService::class.java).apply {
            action = NarrationPlaybackService.ACTION_PLAY_OR_UPDATE
        }
        ContextCompat.startForegroundService(context, intent)
    }

    private fun notifyServiceState() {
        if (_state.value.activeBook == null) return
        val intent = Intent(context, NarrationPlaybackService::class.java).apply {
            action = NarrationPlaybackService.ACTION_UPDATE_STATE
        }
        runCatching { context.startService(intent) }
    }

    private fun requestAudioFocus() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(focusChangeListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusChangeListener)
        }
    }
}
