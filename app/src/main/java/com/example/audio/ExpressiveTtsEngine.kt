package com.example.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.data.preferences.ReaderSettings
import com.example.domain.model.ClauseSegment
import com.example.domain.model.ReadingMode
import com.example.domain.model.SentenceItem
import com.example.domain.model.VoiceOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

sealed interface TtsAvailability {
    data object Initializing : TtsAvailability
    data object Ready : TtsAvailability
    data object NoVoicesInstalled : TtsAvailability
    data class Error(val message: String) : TtsAvailability
}

class ExpressiveTtsEngine(
    context: Context,
    private val onSentenceActive: (sentenceIndex: Int) -> Unit,
    private val onSentenceCompleted: (sentenceIndex: Int) -> Unit,
    private val onChapterFinished: () -> Unit,
    private val onTtsError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null

    private val _availability = MutableStateFlow<TtsAvailability>(TtsAvailability.Initializing)
    val availability: StateFlow<TtsAvailability> = _availability.asStateFlow()

    private val _voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val voices: StateFlow<List<VoiceOption>> = _voices.asStateFlow()

    private var rawVoiceMap: Map<String, Voice> = emptyMap()

    // Track utterance ID -> (sentenceIndex, isLastClauseOfSentence, isChapterEndMarker)
    private data class UtteranceMeta(
        val sentenceIndex: Int,
        val isSentenceEnd: Boolean,
        val isChapterEnd: Boolean
    )

    private val utteranceMeta = ConcurrentHashMap<String, UtteranceMeta>()
    private var currentSentenceQueue: List<SentenceItem> = emptyList()
    private var queuedUpToSentence: Int = -1
    private var activeSettings: ReaderSettings = ReaderSettings()
    private var activeSessionToken: Long = 0L

    init {
        initTts()
    }

    fun reinitialize() {
        shutdown()
        _availability.value = TtsAvailability.Initializing
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val langRes = engine.setLanguage(Locale.getDefault())
                if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.US)
                }
                loadAvailableVoices(engine)
                attachListener(engine)
            } else {
                _availability.value = TtsAvailability.Error(
                    "Text-to-Speech engine unavailable on this device. Install Google Speech Services in Android settings."
                )
            }
        }
    }

    private fun loadAvailableVoices(engine: TextToSpeech) {
        val available = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        if (available.isEmpty()) {
            // Some devices return null voices until language is checked, check defaultVoice
            val fallback = runCatching { engine.defaultVoice }.getOrNull()
            if (fallback == null) {
                _voices.value = emptyList()
                _availability.value = TtsAvailability.NoVoicesInstalled
                return
            }
            rawVoiceMap = mapOf(fallback.name to fallback)
            _voices.value = listOf(toVoiceOption(fallback))
            _availability.value = TtsAvailability.Ready
            return
        }

        val currentLocaleLang = Locale.getDefault().language
        val sorted = available
            .filter { !it.isNetworkConnectionRequired || it.quality >= Voice.QUALITY_HIGH }
            .ifEmpty { available }
            .sortedWith(
                compareByDescending<Voice> { it.locale.language == currentLocaleLang }
                    .thenByDescending { isPreferredVoiceName(it.name) }
                    .thenByDescending { it.quality }
                    .thenBy { it.locale.displayName }
                    .thenBy { it.name }
            )

        rawVoiceMap = sorted.associateBy { it.name }
        _voices.value = sorted.map { toVoiceOption(it) }
        _availability.value = TtsAvailability.Ready
    }

    private fun isPreferredVoiceName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.contains("neural") ||
            lower.contains("enhanced") ||
            lower.contains("natural") ||
            lower.contains("wavenet") ||
            lower.contains("studio") ||
            lower.contains("google")
    }

    private fun toVoiceOption(voice: Voice): VoiceOption {
        val enhanced = isPreferredVoiceName(voice.name) || voice.quality >= Voice.QUALITY_HIGH
        val langLabel = voice.locale.displayName.ifBlank { voice.locale.toLanguageTag() }
        val shortCode = voice.name
            .substringAfterLast('-')
            .replace('_', ' ')
            .replaceFirstChar { it.uppercase() }
        val badge = when {
            voice.name.contains("neural", true) -> "Neural"
            voice.name.contains("enhanced", true) -> "Enhanced"
            voice.name.contains("google", true) -> "Google"
            voice.quality >= Voice.QUALITY_HIGH -> "HD"
            else -> "Standard"
        }
        return VoiceOption(
            name = voice.name,
            displayName = "$langLabel ($badge · $shortCode)",
            localeTag = voice.locale.toLanguageTag(),
            isEnhanced = enhanced,
            quality = voice.quality
        )
    }

    private fun attachListener(engine: TextToSpeech) {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val meta = utteranceId?.let { utteranceMeta[it] } ?: return
                if (!utteranceId.startsWith("${activeSessionToken}_")) return
                if (!meta.isChapterEnd) {
                    onSentenceActive(meta.sentenceIndex)
                }
            }

            override fun onDone(utteranceId: String?) {
                val meta = utteranceId?.let { utteranceMeta.remove(it) } ?: return
                if (!utteranceId.startsWith("${activeSessionToken}_")) return
                if (meta.isChapterEnd) {
                    onChapterFinished()
                    return
                }
                if (meta.isSentenceEnd) {
                    onSentenceCompleted(meta.sentenceIndex)
                    // Pre-queue lookahead sentence seamlessly
                    val nextToQueue = queuedUpToSentence + 1
                    if (nextToQueue in currentSentenceQueue.indices) {
                        enqueueSentence(nextToQueue, flush = false)
                        queuedUpToSentence = nextToQueue
                    } else if (queuedUpToSentence == currentSentenceQueue.lastIndex &&
                        meta.sentenceIndex == currentSentenceQueue.lastIndex
                    ) {
                        enqueueChapterEndPause()
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                onTtsError("Speech synthesis encountered an error on this voice.")
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                onTtsError("Speech synthesis error (code $errorCode).")
            }
        })
    }

    fun startFrom(
        sentences: List<SentenceItem>,
        startSentenceIndex: Int,
        settings: ReaderSettings
    ) {
        val engine = tts ?: return
        if (_availability.value !is TtsAvailability.Ready) {
            onTtsError("No speech voices available on this device.")
            return
        }
        if (sentences.isEmpty()) return

        activeSessionToken++
        utteranceMeta.clear()
        currentSentenceQueue = sentences
        activeSettings = settings
        applyVoiceSelection(engine, settings.selectedVoiceName)

        val safeStart = startSentenceIndex.coerceIn(0, sentences.lastIndex)
        queuedUpToSentence = safeStart

        // Queue current sentence (flush) and pre-queue next sentence for gapless flow
        enqueueSentence(safeStart, flush = true)
        if (safeStart + 1 <= sentences.lastIndex) {
            enqueueSentence(safeStart + 1, flush = false)
            queuedUpToSentence = safeStart + 1
        } else {
            enqueueChapterEndPause()
        }
    }

    fun updateSettings(settings: ReaderSettings) {
        activeSettings = settings
        tts?.let { applyVoiceSelection(it, settings.selectedVoiceName) }
    }

    fun stop() {
        activeSessionToken++
        utteranceMeta.clear()
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
    }

    private fun applyVoiceSelection(engine: TextToSpeech, selectedVoiceName: String) {
        val targetVoice = if (selectedVoiceName.isNotBlank()) {
            rawVoiceMap[selectedVoiceName]
        } else {
            rawVoiceMap.values.firstOrNull { isPreferredVoiceName(it.name) }
                ?: rawVoiceMap.values.firstOrNull()
        }
        if (targetVoice != null) {
            runCatching { engine.voice = targetVoice }
        }
    }

    private fun enqueueSentence(sentenceIdx: Int, flush: Boolean) {
        val engine = tts ?: return
        val sentence = currentSentenceQueue.getOrNull(sentenceIdx) ?: return
        val clauses = sentence.clauses.ifEmpty {
            listOf(
                ClauseSegment(
                    text = sentence.text,
                    pauseAfterMs = if (sentence.isParagraphEnd) 900L else 600L,
                    isDialogue = false,
                    isQuestion = sentence.text.endsWith('?'),
                    isExclamation = sentence.text.endsWith('!')
                )
            )
        }

        val pauseScale = when (activeSettings.readingMode) {
            ReadingMode.NATURAL -> 1.0f
            ReadingMode.EPIC -> 1.35f
            ReadingMode.CALM -> 1.25f
        }

        clauses.forEachIndexed { clauseIdx, clause ->
            val isFirstOfAll = flush && clauseIdx == 0
            val isLastClause = clauseIdx == clauses.lastIndex
            val queueMode = if (isFirstOfAll) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD

            val (rate, pitch) = computeProsody(clause, activeSettings)
            engine.setSpeechRate(rate)
            engine.setPitch(pitch)

            val speakId = "${activeSessionToken}_s${sentenceIdx}_c${clauseIdx}"
            // If pause is 0, this utterance ends the sentence directly
            val scaledPause = (clause.pauseAfterMs * pauseScale).toLong().coerceAtLeast(80L)

            utteranceMeta[speakId] = UtteranceMeta(
                sentenceIndex = sentenceIdx,
                isSentenceEnd = false,
                isChapterEnd = false
            )
            val params = Bundle().apply {
                if (activeSettings.readingMode == ReadingMode.CALM) {
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 0.85f)
                }
            }
            engine.speak(clause.text, queueMode, params, speakId)

            val pauseId = "${activeSessionToken}_p${sentenceIdx}_c${clauseIdx}"
            utteranceMeta[pauseId] = UtteranceMeta(
                sentenceIndex = sentenceIdx,
                isSentenceEnd = isLastClause,
                isChapterEnd = false
            )
            engine.playSilentUtterance(scaledPause, TextToSpeech.QUEUE_ADD, pauseId)
        }
    }

    private fun enqueueChapterEndPause() {
        val engine = tts ?: return
        val pauseId = "${activeSessionToken}_chapter_end"
        utteranceMeta[pauseId] = UtteranceMeta(
            sentenceIndex = currentSentenceQueue.lastIndex,
            isSentenceEnd = false,
            isChapterEnd = true
        )
        // 1.5s dramatic chapter pause
        engine.playSilentUtterance(1500L, TextToSpeech.QUEUE_ADD, pauseId)
    }

    private fun computeProsody(clause: ClauseSegment, settings: ReaderSettings): Pair<Float, Float> {
        val modeRate = when (settings.readingMode) {
            ReadingMode.NATURAL -> 1.0f
            ReadingMode.EPIC -> 0.85f
            ReadingMode.CALM -> 0.82f
        }
        val modePitch = when (settings.readingMode) {
            ReadingMode.NATURAL -> 1.0f
            ReadingMode.EPIC -> 0.88f
            ReadingMode.CALM -> 0.94f
        }

        var rate = settings.speechSpeed * modeRate
        var pitch = settings.speechPitch * modePitch

        if (clause.isDialogue) {
            pitch += 0.07f
            rate *= 1.03f
        }
        if (clause.isQuestion) {
            pitch += 0.10f
        } else if (clause.isExclamation) {
            pitch -= 0.08f
            rate *= 0.93f
        }

        return rate.coerceIn(0.45f, 2.2f) to pitch.coerceIn(0.55f, 1.6f)
    }
}
