package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.SleepTimerOption
import com.example.audio.TtsAvailability
import com.example.data.preferences.ReaderSettings
import com.example.domain.model.ReadingMode
import com.example.domain.model.VoiceOption
import com.example.ui.theme.LiterataFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: ReaderSettings,
    voices: List<VoiceOption>,
    ttsAvailability: TtsAvailability,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSeconds: Int?,
    onSetDarkTheme: (Boolean) -> Unit,
    onSetFontSizeSp: (Float) -> Unit,
    onSetReadingMode: (ReadingMode) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetAmbientVolume: (Float) -> Unit,
    onSelectVoice: (String) -> Unit,
    onRefreshVoices: () -> Unit,
    onSetSleepTimer: (SleepTimerOption) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.displaySmall.copy(
                        color = MaterialTheme.colorScheme.primary
                    )
                )
            }

            // 1. Appearance & Serif Typography
            item {
                SettingsSectionCard(
                    title = "Appearance & Typography",
                    icon = Icons.Default.DarkMode
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cinematic Dark Theme", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (settings.isDarkTheme) "Obsidian & gold night mode" else "Warm vellum daylight mode",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.isDarkTheme,
                            onCheckedChange = onSetDarkTheme,
                            modifier = Modifier.testTag("dark_theme_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                    Text(
                        text = "Reader Font Size (${settings.fontSizeSp.roundToInt()} sp)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = settings.fontSizeSp,
                        onValueChange = onSetFontSizeSp,
                        valueRange = 14f..32f,
                        modifier = Modifier.testTag("font_size_slider")
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = "\"Sing in me, Muse, and through me tell the story…\"",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = LiterataFontFamily,
                                fontSize = settings.fontSizeSp.sp,
                                lineHeight = (settings.fontSizeSp * 1.45f).sp
                            ),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // 2. Reading Mode & Prosody
            item {
                SettingsSectionCard(
                    title = "Narration Mode & Pacing",
                    icon = Icons.Default.GraphicEq
                ) {
                    ReadingMode.entries.forEach { mode ->
                        val selected = settings.readingMode == mode
                        Surface(
                            onClick = { onSetReadingMode(mode) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_mode_${mode.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onSetReadingMode(mode) }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(mode.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Reading Speed", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${((settings.speechSpeed * 10).roundToInt() / 10f)}x",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.speechSpeed,
                        onValueChange = onSetSpeed,
                        valueRange = 0.5f..2.0f,
                        modifier = Modifier.testTag("settings_speed_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Base Voice Pitch", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${((settings.speechPitch * 10).roundToInt() / 10f)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.speechPitch,
                        onValueChange = onSetPitch,
                        valueRange = 0.6f..1.5f,
                        modifier = Modifier.testTag("settings_pitch_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("Epic Ambient Drone Volume", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "${(settings.ambientVolume * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.ambientVolume,
                        onValueChange = onSetAmbientVolume,
                        valueRange = 0f..1f,
                        modifier = Modifier.testTag("settings_drone_volume_slider")
                    )
                }
            }

            // 3. Sleep Timer
            item {
                SettingsSectionCard(
                    title = "Sleep Timer",
                    icon = Icons.Default.Bedtime
                ) {
                    if (sleepRemainingSeconds != null) {
                        Text(
                            text = "Pausing in %02d:%02d".format(sleepRemainingSeconds / 60, sleepRemainingSeconds % 60),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SleepTimerOption.entries.forEach { option ->
                            val selected = sleepTimerOption == option
                            FilterChip(
                                selected = selected,
                                onClick = { onSetSleepTimer(option) },
                                label = { Text(option.label) },
                                modifier = Modifier.testTag("settings_sleep_${option.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }

            // 4. Voice Picker
            item {
                SettingsSectionCard(
                    title = "Offline Voice Picker",
                    icon = Icons.Default.RecordVoiceOver,
                    headerTrailing = {
                        IconButton(
                            onClick = onRefreshVoices,
                            modifier = Modifier.testTag("refresh_voices_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh voices")
                        }
                    }
                ) {
                    if (ttsAvailability is TtsAvailability.NoVoicesInstalled || voices.isEmpty()) {
                        Text(
                            text = "No offline speech voices were found on this device. Install a free voice pack in Android Text-to-Speech settings.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Neural, Enhanced, and Google voices are listed first. All selected voices run locally on-device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            voices.take(25).forEachIndexed { idx, voice ->
                                val isSelected = settings.selectedVoiceName == voice.name ||
                                    (settings.selectedVoiceName.isBlank() && idx == 0)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectVoice(voice.name) }
                                        .testTag("voice_option_$idx"),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = voice.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = voice.localeTag,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (voice.isEnhanced) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                                ) {
                                                    Text(
                                                        text = "Neural / HD",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            color = MaterialTheme.colorScheme.primary,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "Selected voice",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("open_system_tts_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Android TTS Voice Settings")
                    }
                }
            }

            // 5. Privacy & Offline Guarantee
            item {
                SettingsSectionCard(
                    title = "100% Free & On-Device",
                    icon = Icons.Default.Lock
                ) {
                    Text(
                        text = "EpicReader stores all uploaded EPUB, PDF, and TXT books, reading progress, and preferences strictly on your device. No accounts, no subscriptions, and no cloud APIs are used.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    headerTrailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                headerTrailing?.invoke()
            }
            content()
        }
    }
}
