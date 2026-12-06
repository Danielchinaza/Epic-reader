package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.ReadingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "epic_reader_prefs")

data class ReaderSettings(
    val isDarkTheme: Boolean = true,
    val fontSizeSp: Float = 20f,
    val readingMode: ReadingMode = ReadingMode.NATURAL,
    val speechSpeed: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val selectedVoiceName: String = "",
    val ambientVolume: Float = 0.35f
)

class ReaderPreferences(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val READING_MODE = stringPreferencesKey("reading_mode")
        val SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val SELECTED_VOICE = stringPreferencesKey("selected_voice")
        val AMBIENT_VOLUME = floatPreferencesKey("ambient_volume")
    }

    val settingsFlow: Flow<ReaderSettings> = context.dataStore.data.map { prefs ->
        val modeStr = prefs[Keys.READING_MODE] ?: ReadingMode.NATURAL.name
        val mode = runCatching { ReadingMode.valueOf(modeStr) }.getOrDefault(ReadingMode.NATURAL)
        ReaderSettings(
            isDarkTheme = prefs[Keys.DARK_THEME] ?: true,
            fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 20f).coerceIn(14f, 32f),
            readingMode = mode,
            speechSpeed = (prefs[Keys.SPEECH_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
            speechPitch = (prefs[Keys.SPEECH_PITCH] ?: 1.0f).coerceIn(0.6f, 1.5f),
            selectedVoiceName = prefs[Keys.SELECTED_VOICE] ?: "",
            ambientVolume = (prefs[Keys.AMBIENT_VOLUME] ?: 0.35f).coerceIn(0f, 1f)
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setFontSizeSp(size: Float) {
        context.dataStore.edit { it[Keys.FONT_SIZE_SP] = size.coerceIn(14f, 32f) }
    }

    suspend fun setReadingMode(mode: ReadingMode) {
        context.dataStore.edit { it[Keys.READING_MODE] = mode.name }
    }

    suspend fun setSpeechSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.SPEECH_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setSpeechPitch(pitch: Float) {
        context.dataStore.edit { it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.6f, 1.5f) }
    }

    suspend fun setSelectedVoiceName(voiceName: String) {
        context.dataStore.edit { it[Keys.SELECTED_VOICE] = voiceName }
    }

    suspend fun setAmbientVolume(volume: Float) {
        context.dataStore.edit { it[Keys.AMBIENT_VOLUME] = volume.coerceIn(0f, 1f) }
    }
}
