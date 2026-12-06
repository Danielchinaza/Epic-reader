package com.example.data.parser

import com.example.domain.model.BookFormat
import com.example.domain.model.ParsedBook
import com.example.domain.model.ParsedChapter
import java.io.File

object TxtBookParser {

    private val headingRegex = Regex(
        """^(chapter|part|book|prologue|epilogue|act|scene)\b.{0,80}$""",
        RegexOption.IGNORE_CASE
    )

    fun parse(file: File, fallbackTitle: String): ParsedBook {
        val raw = runCatching { file.readText(Charsets.UTF_8) }
            .getOrElse { throw BookParseException.EmptyOrCorrupt("Unable to read text file.") }
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .trim()

        if (raw.isBlank()) {
            throw BookParseException.EmptyOrCorrupt("This text file is empty.")
        }

        val rawParagraphs = raw
            .split(Regex("\n\\s*\n+"))
            .map { it.replace('\n', ' ').replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotBlank() }

        if (rawParagraphs.isEmpty()) {
            throw BookParseException.EmptyOrCorrupt("No readable paragraphs found in this text file.")
        }

        val headingIndices = rawParagraphs.mapIndexedNotNull { idx, p ->
            if (headingRegex.matches(p)) idx else null
        }

        val chapters = mutableListOf<ParsedChapter>()
        if (headingIndices.size >= 2) {
            var chIdx = 0
            if (headingIndices.first() > 0) {
                chapters.add(
                    ParsedChapter(
                        index = chIdx++,
                        title = "Opening",
                        paragraphs = rawParagraphs.subList(0, headingIndices.first())
                    )
                )
            }
            for (i in headingIndices.indices) {
                val start = headingIndices[i]
                val end = if (i + 1 < headingIndices.size) headingIndices[i + 1] else rawParagraphs.size
                val slice = rawParagraphs.subList(start, end)
                if (slice.isNotEmpty()) {
                    chapters.add(
                        ParsedChapter(
                            index = chIdx++,
                            title = slice.first().take(80),
                            paragraphs = slice
                        )
                    )
                }
            }
        } else {
            val chunkSize = 25
            rawParagraphs.chunked(chunkSize).forEachIndexed { idx, chunk ->
                val title = if (rawParagraphs.size <= chunkSize) "Chapter 1" else "Part ${idx + 1}"
                chapters.add(ParsedChapter(index = idx, title = title, paragraphs = chunk))
            }
        }

        return ParsedBook(
            title = fallbackTitle,
            author = "Local Text Document",
            format = BookFormat.TXT,
            coverBytes = null,
            chapters = chapters
        )
    }
}
