package com.example.domain.model

enum class ReadingMode(val label: String, val subtitle: String) {
    NATURAL("Natural", "Balanced cadence with subtle expressive inflection"),
    EPIC("Epic", "Deep, dramatic narration with procedural ambient drone"),
    CALM("Calm", "Slow, gentle bedtime pacing")
}

enum class BookFormat {
    EPUB, PDF, TXT
}

data class VoiceOption(
    val name: String,
    val displayName: String,
    val localeTag: String,
    val isEnhanced: Boolean,
    val quality: Int
)

data class ClauseSegment(
    val text: String,
    val pauseAfterMs: Long,
    val isDialogue: Boolean,
    val isQuestion: Boolean,
    val isExclamation: Boolean
)

data class SentenceItem(
    val indexInChapter: Int,
    val paragraphIndex: Int,
    val text: String,
    val clauses: List<ClauseSegment>,
    val isParagraphEnd: Boolean
)

data class ParsedChapter(
    val index: Int,
    val title: String,
    val paragraphs: List<String>
)

data class ParsedBook(
    val title: String,
    val author: String,
    val format: BookFormat,
    val coverBytes: ByteArray?,
    val chapters: List<ParsedChapter>
)
