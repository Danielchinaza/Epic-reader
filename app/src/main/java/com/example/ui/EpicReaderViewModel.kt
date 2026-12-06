package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.PlaybackController
import com.example.audio.PlaybackUiState
import com.example.audio.SleepTimerOption
import com.example.audio.TtsAvailability
import com.example.data.db.BookEntity
import com.example.data.preferences.ReaderPreferences
import com.example.data.preferences.ReaderSettings
import com.example.data.repository.BookRepository
import com.example.domain.model.ReadingMode
import com.example.domain.model.VoiceOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ImportUiState {
    data object Idle : ImportUiState
    data object Importing : ImportUiState
    data class Error(val message: String) : ImportUiState
}

class EpicReaderViewModel(
    private val repository: BookRepository,
    private val preferences: ReaderPreferences,
    private val playbackController: PlaybackController
) : ViewModel() {

    val books: StateFlow<List<BookEntity>> = repository.allBooks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<ReaderSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderSettings())

    val playbackState: StateFlow<PlaybackUiState> = playbackController.state
    val ttsAvailability: StateFlow<TtsAvailability> = playbackController.ttsAvailability
    val availableVoices: StateFlow<List<VoiceOption>> = playbackController.availableVoices

    private val _importState = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val importState: StateFlow<ImportUiState> = _importState.asStateFlow()

    fun importBookUri(uri: Uri, onImportedOpenReader: (Long) -> Unit) {
        viewModelScope.launch {
            _importState.value = ImportUiState.Importing
            runCatching {
                repository.importFromUri(uri)
            }.onSuccess { bookId ->
                _importState.value = ImportUiState.Idle
                playbackController.openBook(bookId, autoPlay = false)
                onImportedOpenReader(bookId)
            }.onFailure { throwable ->
                _importState.value = ImportUiState.Error(
                    throwable.message ?: "Failed to import ebook. Please check the file format."
                )
            }
        }
    }

    fun importSampleBook(onImportedOpenReader: (Long) -> Unit) {
        viewModelScope.launch {
            _importState.value = ImportUiState.Importing
            runCatching {
                repository.importSampleBook()
            }.onSuccess { bookId ->
                _importState.value = ImportUiState.Idle
                playbackController.openBook(bookId, autoPlay = false)
                onImportedOpenReader(bookId)
            }.onFailure { throwable ->
                _importState.value = ImportUiState.Error(
                    throwable.message ?: "Could not load sample story."
                )
            }
        }
    }

    fun dismissImportError() {
        _importState.value = ImportUiState.Idle
    }

    fun deleteBook(book: BookEntity) {
        viewModelScope.launch {
            if (playbackState.value.activeBook?.id == book.id) {
                playbackController.stopCompletely()
            }
            repository.deleteBook(book)
        }
    }

    fun openBook(bookId: Long, autoPlay: Boolean = false) {
        playbackController.openBook(bookId, autoPlay = autoPlay)
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun tapSentence(sentenceIndex: Int) = playbackController.tapSentence(sentenceIndex)
    fun nextSentence() = playbackController.nextSentence()
    fun previousSentence() = playbackController.previousSentence()
    fun nextParagraph() = playbackController.nextParagraph()
    fun previousParagraph() = playbackController.previousParagraph()
    fun nextChapter() = playbackController.nextChapter()
    fun previousChapter() = playbackController.previousChapter()
    fun jumpToChapter(chapterIndex: Int) = playbackController.jumpToChapter(chapterIndex)
    fun setSleepTimer(option: SleepTimerOption) = playbackController.setSleepTimer(option)
    fun clearPlaybackError() = playbackController.clearError()
    fun refreshVoices() = playbackController.refreshVoices()

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { preferences.setDarkTheme(enabled) }
    }

    fun setFontSizeSp(size: Float) {
        viewModelScope.launch { preferences.setFontSizeSp(size) }
    }

    fun setReadingMode(mode: ReadingMode) {
        viewModelScope.launch { preferences.setReadingMode(mode) }
    }

    fun setSpeechSpeed(speed: Float) {
        viewModelScope.launch { preferences.setSpeechSpeed(speed) }
    }

    fun setSpeechPitch(pitch: Float) {
        viewModelScope.launch { preferences.setSpeechPitch(pitch) }
    }

    fun setSelectedVoiceName(name: String) {
        viewModelScope.launch { preferences.setSelectedVoiceName(name) }
    }

    fun setAmbientVolume(volume: Float) {
        viewModelScope.launch { preferences.setAmbientVolume(volume) }
    }

    class Factory(
        private val repository: BookRepository,
        private val preferences: ReaderPreferences,
        private val playbackController: PlaybackController
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EpicReaderViewModel(repository, preferences, playbackController) as T
        }
    }
}
