package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.PlaybackUiState
import com.example.audio.SleepTimerOption
import com.example.audio.TtsAvailability
import com.example.data.preferences.ReaderSettings
import com.example.domain.model.ReadingMode
import com.example.domain.model.SentenceItem
import com.example.ui.theme.LiterataFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    playbackState: PlaybackUiState,
    settings: ReaderSettings,
    ttsAvailability: TtsAvailability,
    onGoToLibrary: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onTapSentence: (Int) -> Unit,
    onNextSentence: () -> Unit,
    onPrevSentence: () -> Unit,
    onNextParagraph: () -> Unit,
    onPrevParagraph: () -> Unit,
    onNextChapter: () -> Unit,
    onPrevChapter: () -> Unit,
    onJumpToChapter: (Int) -> Unit,
    onSetReadingMode: (ReadingMode) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetAmbientVolume: (Float) -> Unit,
    onSetFontSizeSp: (Float) -> Unit,
    onSetDarkTheme: (Boolean) -> Unit,
    onSetSleepTimer: (SleepTimerOption) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val book = playbackState.activeBook

    if (book == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text("No Book Open", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Select or import an EPUB, PDF, or TXT ebook from your Library to start listening.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onGoToLibrary,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reader_go_library_button")
                    ) {
                        Text("Open Library")
                    }
                }
            }
        }
        return
    }

    var showChapterSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showTypographySheet by remember { mutableStateOf(false) }
    var showExpandedControls by remember { mutableStateOf(false) }

    val sentencesByParagraph = remember(playbackState.sentences) {
        playbackState.sentences.groupBy { it.paragraphIndex }.toSortedMap()
    }
    val paragraphKeys = remember(sentencesByParagraph) {
        sentencesByParagraph.keys.toList()
    }

    val listState = rememberLazyListState()

    // Auto-scroll smoothly when active spoken sentence moves to another paragraph
    val activeParagraph = playbackState.sentences
        .getOrNull(playbackState.activeSentenceIndex)?.paragraphIndex

    LaunchedEffect(playbackState.activeSentenceIndex, playbackState.currentChapterIndex) {
        if (activeParagraph != null) {
            // +1 accounts for chapter header item at index 0
            val targetItemIndex = paragraphKeys.indexOf(activeParagraph) + 1
            if (targetItemIndex >= 1) {
                val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == targetItemIndex }
                if (!visible || playbackState.isPlaying) {
                    runCatching {
                        listState.animateScrollToItem(index = targetItemIndex, scrollOffset = -140)
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Top Chapter & Quick Tools Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = { showChapterSheet = true },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("chapter_picker_button"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.List,
                            contentDescription = "Chapters",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = book.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = playbackState.currentChapterTitle.ifBlank {
                                    "Chapter ${playbackState.currentChapterIndex + 1}"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(
                    onClick = { showTypographySheet = true },
                    modifier = Modifier.testTag("quick_typography_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FormatSize,
                        contentDescription = "Text size and theme"
                    )
                }

                IconButton(
                    onClick = { showSleepSheet = true },
                    modifier = Modifier.testTag("sleep_timer_button")
                ) {
                    val isTimerActive = playbackState.sleepTimerOption != SleepTimerOption.OFF
                    Icon(
                        imageVector = Icons.Default.Bedtime,
                        contentDescription = "Sleep timer",
                        tint = if (isTimerActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

        // Error or No-Voices Warning Banner
        if (ttsAvailability is TtsAvailability.NoVoicesInstalled) {
            Surface(
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "No offline speech voices installed.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                            }
                        }
                    ) {
                        Text("Install Voice")
                    }
                }
            }
        } else if (playbackState.errorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = playbackState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClearError) {
                        Text("Dismiss")
                    }
                }
            }
        }

        // Scrollable Chapter Text Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (playbackState.isLoadingChapter) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 700.dp),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    item(key = "chapter_header_${playbackState.currentChapterIndex}") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "CHAPTER ${playbackState.currentChapterIndex + 1} OF ${playbackState.chapters.size.coerceAtLeast(1)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.primary
                                )
                            )
                            Text(
                                text = playbackState.currentChapterTitle,
                                style = MaterialTheme.typography.headlineMedium
                            )
                            if (!playbackState.isPlaying) {
                                Text(
                                    text = "Tap any sentence to start reading from there",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        }
                    }

                    items(
                        items = paragraphKeys,
                        key = { pIdx -> "${playbackState.currentChapterIndex}_$pIdx" }
                    ) { paragraphIdx ->
                        val paraSentences = sentencesByParagraph[paragraphIdx].orEmpty()
                        InteractiveParagraphText(
                            sentences = paraSentences,
                            activeSentenceIndex = playbackState.activeSentenceIndex,
                            fontSizeSp = settings.fontSizeSp,
                            onSentenceTap = onTapSentence
                        )
                    }

                    item(key = "chapter_footer_spacer") {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }

        // Docked Expressive Narration Player
        NarrationPlayerDeck(
            playbackState = playbackState,
            settings = settings,
            expanded = showExpandedControls,
            onToggleExpanded = { showExpandedControls = !showExpandedControls },
            onTogglePlayPause = onTogglePlayPause,
            onPrevSentence = onPrevSentence,
            onNextSentence = onNextSentence,
            onPrevParagraph = onPrevParagraph,
            onNextParagraph = onNextParagraph,
            onPrevChapter = onPrevChapter,
            onNextChapter = onNextChapter,
            onSetReadingMode = onSetReadingMode,
            onSetSpeed = onSetSpeed,
            onSetPitch = onSetPitch,
            onSetAmbientVolume = onSetAmbientVolume
        )
    }

    // Chapters Modal Sheet
    if (showChapterSheet) {
        ModalBottomSheet(onDismissRequest = { showChapterSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Chapters",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(playbackState.chapters, key = { it.chapterIndex }) { ch ->
                        val selected = ch.chapterIndex == playbackState.currentChapterIndex
                        Surface(
                            onClick = {
                                onJumpToChapter(ch.chapterIndex)
                                showChapterSheet = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${ch.chapterIndex + 1}. ${ch.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${ch.sentenceCount} sent.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Sleep Timer Sheet
    if (showSleepSheet) {
        ModalBottomSheet(onDismissRequest = { showSleepSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Sleep Timer", style = MaterialTheme.typography.headlineSmall)
                playbackState.sleepRemainingSeconds?.let { sec ->
                    val m = sec / 60
                    val s = sec % 60
                    Text(
                        text = "Remaining: %02d:%02d".format(m, s),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                SleepTimerOption.entries.forEach { option ->
                    val selected = playbackState.sleepTimerOption == option
                    Surface(
                        onClick = {
                            onSetSleepTimer(option)
                            showSleepSheet = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(option.label, style = MaterialTheme.typography.titleSmall)
                            if (selected) {
                                Text(
                                    text = "Active",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Quick Typography & Theme Sheet
    if (showTypographySheet) {
        ModalBottomSheet(onDismissRequest = { showTypographySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Reading Appearance", style = MaterialTheme.typography.headlineSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (settings.isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("Cinematic Dark Mode", style = MaterialTheme.typography.titleMedium)
                    }
                    Switch(
                        checked = settings.isDarkTheme,
                        onCheckedChange = onSetDarkTheme
                    )
                }
                Text(
                    text = "Serif Text Size: ${settings.fontSizeSp.roundToInt()} sp",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.fontSizeSp,
                    onValueChange = onSetFontSizeSp,
                    valueRange = 14f..32f
                )
            }
        }
    }
}

@Composable
private fun InteractiveParagraphText(
    sentences: List<SentenceItem>,
    activeSentenceIndex: Int,
    fontSizeSp: Float,
    onSentenceTap: (Int) -> Unit
) {
    val highlightBg = MaterialTheme.colorScheme.primaryContainer
    val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer
    val normalFg = MaterialTheme.colorScheme.onBackground

    val annotated = remember(sentences, activeSentenceIndex, highlightBg, highlightFg, normalFg) {
        buildAnnotatedString {
            sentences.forEachIndexed { idx, sentence ->
                if (idx > 0) append(" ")
                val isActive = sentence.indexInChapter == activeSentenceIndex
                pushStringAnnotation(tag = "sentence", annotation = sentence.indexInChapter.toString())
                if (isActive) {
                    pushStyle(
                        SpanStyle(
                            background = highlightBg,
                            color = highlightFg,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    append(sentence.text)
                    pop()
                } else {
                    pushStyle(SpanStyle(color = normalFg))
                    append(sentence.text)
                    pop()
                }
                pop()
            }
        }
    }

    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge.copy(
            fontFamily = LiterataFontFamily,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.56f).sp
        ),
        onTextLayout = { layoutResult = it },
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(annotated) {
                detectTapGestures { offset ->
                    val layout = layoutResult ?: return@detectTapGestures
                    val charOffset = layout.getOffsetForPosition(offset)
                    val target = annotated
                        .getStringAnnotations(tag = "sentence", start = charOffset, end = charOffset)
                        .firstOrNull()
                        ?.item
                        ?.toIntOrNull()
                    if (target != null) {
                        onSentenceTap(target)
                    }
                }
            }
    )
}

@Composable
private fun NarrationPlayerDeck(
    playbackState: PlaybackUiState,
    settings: ReaderSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevSentence: () -> Unit,
    onNextSentence: () -> Unit,
    onPrevParagraph: () -> Unit,
    onNextParagraph: () -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSetReadingMode: (ReadingMode) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetAmbientVolume: (Float) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 700.dp)) {
                // Status + Expandable Prosody Drawer Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = settings.readingMode.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Text(
                            text = "${((settings.speechSpeed * 10).roundToInt() / 10f)}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (playbackState.sleepTimerOption != SleepTimerOption.OFF) {
                            val badge = playbackState.sleepRemainingSeconds?.let { sec ->
                                "%d:%02d".format(sec / 60, sec % 60)
                            } ?: "Ch. End"
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = "Sleep $badge",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    TextButton(
                        onClick = onToggleExpanded,
                        modifier = Modifier.testTag("toggle_audio_controls_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tone & Mode")
                        Icon(
                            imageVector = if (expanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Expandable Reading Mode, Drone Volume, Speed, Pitch
                AnimatedVisibility(visible = expanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ReadingMode.entries.forEach { mode ->
                                val selected = settings.readingMode == mode
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSetReadingMode(mode) },
                                    label = { Text(mode.label) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("mode_chip_${mode.name.lowercase()}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }

                        if (settings.readingMode == ReadingMode.EPIC) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = "Ambient drone volume",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Drone",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.width(52.dp)
                                )
                                Slider(
                                    value = settings.ambientVolume,
                                    onValueChange = onSetAmbientVolume,
                                    valueRange = 0f..1f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("reader_drone_volume_slider")
                                )
                                Text(
                                    text = "${(settings.ambientVolume * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.width(38.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Speed",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.width(52.dp)
                            )
                            Slider(
                                value = settings.speechSpeed,
                                onValueChange = onSetSpeed,
                                valueRange = 0.5f..2.0f,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reader_speed_slider")
                            )
                            Text(
                                text = "${((settings.speechSpeed * 10).roundToInt() / 10f)}x",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.width(38.dp)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Pitch",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.width(52.dp)
                            )
                            Slider(
                                value = settings.speechPitch,
                                onValueChange = onSetPitch,
                                valueRange = 0.6f..1.5f,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reader_pitch_slider")
                            )
                            Text(
                                text = "${((settings.speechPitch * 10).roundToInt() / 10f)}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.width(38.dp)
                            )
                        }
                    }
                }

                // Transport Controls Row: Chapter, Paragraph, Sentence, Play/Pause, Sentence, Paragraph, Chapter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onPrevChapter,
                        modifier = Modifier.testTag("prev_chapter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous chapter"
                        )
                    }

                    IconButton(
                        onClick = onPrevParagraph,
                        modifier = Modifier.testTag("prev_paragraph_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FastRewind,
                            contentDescription = "Previous paragraph"
                        )
                    }

                    IconButton(
                        onClick = onPrevSentence,
                        modifier = Modifier.testTag("prev_sentence_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous sentence"
                        )
                    }

                    Surface(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("play_pause_button"),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shadowElevation = 4.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (playbackState.isPlaying) "Pause narration" else "Start narration",
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onNextSentence,
                        modifier = Modifier.testTag("next_sentence_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next sentence"
                        )
                    }

                    IconButton(
                        onClick = onNextParagraph,
                        modifier = Modifier.testTag("next_paragraph_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FastForward,
                            contentDescription = "Next paragraph"
                        )
                    }

                    IconButton(
                        onClick = onNextChapter,
                        modifier = Modifier.testTag("next_chapter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next chapter"
                        )
                    }
                }
            }
        }
    }
}
