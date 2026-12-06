package com.example.domain.narration

import com.example.domain.model.ClauseSegment
import com.example.domain.model.SentenceItem
import org.json.JSONArray

object TextSegmenter {

    private val abbreviations = setOf(
        "mr.", "mrs.", "ms.", "dr.", "prof.", "sr.", "jr.", "st.", "vs.",
        "etc.", "e.g.", "i.e.", "capt.", "lt.", "gen.", "col.", "rev."
    )

    fun decodeParagraphs(paragraphsJson: String): List<String> {
        return runCatching {
            val arr = JSONArray(paragraphsJson)
            List(arr.length()) { i -> arr.getString(i) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun encodeParagraphs(paragraphs: List<String>): String {
        val arr = JSONArray()
        paragraphs.forEach { if (it.isNotBlank()) arr.put(it) }
        return arr.toString()
    }

    fun countSentencesInParagraphs(paragraphs: List<String>): Int {
        return paragraphs.sumOf { splitIntoSentences(it).size.coerceAtLeast(1) }
    }

    fun segmentChapter(paragraphs: List<String>): List<SentenceItem> {
        val items = mutableListOf<SentenceItem>()
        var globalIdx = 0
        paragraphs.forEachIndexed { pIdx, paragraph ->
            val rawSentences = splitIntoSentences(paragraph)
            rawSentences.forEachIndexed { sIdx, sentenceText ->
                val isParagraphEnd = sIdx == rawSentences.lastIndex
                val clauses = splitIntoClauses(sentenceText, isParagraphEnd)
                items.add(
                    SentenceItem(
                        indexInChapter = globalIdx++,
                        paragraphIndex = pIdx,
                        text = sentenceText,
                        clauses = clauses,
                        isParagraphEnd = isParagraphEnd
                    )
                )
            }
        }
        return items
    }

    fun splitIntoSentences(paragraph: String): List<String> {
        val clean = paragraph.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return emptyList()

        val result = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < clean.length) {
            val c = clean[i]
            current.append(c)

            if (c == '.' || c == '?' || c == '!') {
                // Consume ellipsis or repeated ?!
                while (i + 1 < clean.length && (clean[i + 1] == '.' || clean[i + 1] == '?' || clean[i + 1] == '!')) {
                    i++
                    current.append(clean[i])
                }
                var consumedQuote = false
                while (i + 1 < clean.length && clean[i + 1] in listOf('"', '”', '\'', '’', ')', ']')) {
                    i++
                    if (clean[i] in listOf('"', '”', '\'', '’')) consumedQuote = true
                    current.append(clean[i])
                }

                val token = current.toString().trim()
                val lastWord = token.substringAfterLast(' ').lowercase()
                    .trimEnd('"', '”', '\'', '’', ')', ']')
                val isAbbrev = c == '.' && abbreviations.contains(lastWord)
                val nextIsSpaceOrEnd = i + 1 >= clean.length || clean[i + 1].isWhitespace()

                var nextNonSpaceIdx = i + 1
                while (nextNonSpaceIdx < clean.length && clean[nextNonSpaceIdx].isWhitespace()) {
                    nextNonSpaceIdx++
                }
                val isLowercaseAttribution = consumedQuote &&
                    nextNonSpaceIdx < clean.length &&
                    clean[nextNonSpaceIdx].isLowerCase()

                if (!isAbbrev && nextIsSpaceOrEnd && !isLowercaseAttribution) {
                    if (token.isNotBlank()) result.add(token)
                    current.clear()
                    while (i + 1 < clean.length && clean[i + 1].isWhitespace()) {
                        i++
                    }
                }
            }
            i++
        }

        val remainder = current.toString().trim()
        if (remainder.isNotEmpty()) {
            result.add(remainder)
        }
        return result
    }

    fun splitIntoClauses(sentence: String, isParagraphEnd: Boolean): List<ClauseSegment> {
        val trimmed = sentence.trim()
        if (trimmed.isEmpty()) return emptyList()

        val rawParts = mutableListOf<Pair<String, Long>>()
        val buf = StringBuilder()
        var inQuote = false

        var i = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            val isOpenQuote = ch == '“' || (ch == '"' && !inQuote)
            val isCloseQuote = ch == '”' || (ch == '"' && inQuote)

            if (isOpenQuote) {
                if (buf.isNotBlank()) {
                    rawParts.add(buf.toString().trim() to 180L)
                    buf.clear()
                }
                inQuote = true
                buf.append(ch)
                i++
                continue
            }

            if (isCloseQuote) {
                buf.append(ch)
                inQuote = false
                // Peek if followed by punctuation like comma/period; let punctuation loop handle it
                val next = trimmed.getOrNull(i + 1)
                if (next != null && next !in listOf(',', ';', ':', '.', '?', '!', '—', '–')) {
                    if (buf.isNotBlank()) {
                        rawParts.add(buf.toString().trim() to 180L)
                        buf.clear()
                    }
                }
                i++
                continue
            }

            buf.append(ch)

            val pauseMs: Long? = when (ch) {
                ',' -> 250L
                ';', ':' -> 400L
                '—', '–' -> 350L
                '-' -> if (i > 0 && i + 1 < trimmed.length && trimmed[i - 1] == ' ' && trimmed[i + 1] == ' ') 320L else null
                else -> null
            }

            if (pauseMs != null) {
                // Include trailing closing quote right after comma if present
                if (i + 1 < trimmed.length && trimmed[i + 1] in listOf('"', '”', '’')) {
                    i++
                    buf.append(trimmed[i])
                    if (trimmed[i] == '”' || trimmed[i] == '"') inQuote = false
                }
                val part = buf.toString().trim()
                if (part.isNotBlank()) {
                    rawParts.add(part to pauseMs)
                    buf.clear()
                }
            }
            i++
        }

        val tail = buf.toString().trim()
        if (tail.isNotEmpty()) {
            val endPause = if (isParagraphEnd) 900L else 600L
            rawParts.add(tail to endPause)
        } else if (rawParts.isNotEmpty()) {
            val last = rawParts.removeAt(rawParts.lastIndex)
            rawParts.add(last.first to (if (isParagraphEnd) 900L else 600L))
        }

        if (rawParts.isEmpty()) {
            return listOf(
                ClauseSegment(
                    text = trimmed,
                    pauseAfterMs = if (isParagraphEnd) 900L else 600L,
                    isDialogue = trimmed.contains('"') || trimmed.contains('“'),
                    isQuestion = trimmed.endsWith('?') || trimmed.endsWith("?\"") || trimmed.endsWith("?”"),
                    isExclamation = trimmed.endsWith('!') || trimmed.endsWith("!\"") || trimmed.endsWith("!”")
                )
            )
        }

        val sentenceIsQuestion = trimmed.trimEnd('"', '”', '\'', '’', ')', ' ').endsWith('?')
        val sentenceIsExclamation = trimmed.trimEnd('"', '”', '\'', '’', ')', ' ').endsWith('!')

        var quoteActive = false
        return rawParts.mapIndexed { idx, (raw, pause) ->
            val startsWithQuote = raw.startsWith('"') || raw.startsWith('“')
            val endsWithQuote = raw.endsWith('"') || raw.endsWith('”')
            val quoteCount = raw.count { it == '"' || it == '“' || it == '”' }
            val isDialogue = quoteActive || startsWithQuote || (raw.contains('"') || raw.contains('“'))
            if (quoteCount % 2 == 1) {
                quoteActive = !quoteActive
            } else if (endsWithQuote && !startsWithQuote) {
                quoteActive = false
            }

            val cleanSpeakable = raw
                .replace("“", "")
                .replace("”", "")
                .replace("\"", "")
                .trim()
                .ifEmpty { raw }

            val isLast = idx == rawParts.lastIndex
            ClauseSegment(
                text = cleanSpeakable,
                pauseAfterMs = pause,
                isDialogue = isDialogue,
                isQuestion = (isLast && sentenceIsQuestion) || raw.trimEnd('"', '”', ' ').endsWith('?'),
                isExclamation = (isLast && sentenceIsExclamation) || raw.trimEnd('"', '”', ' ').endsWith('!')
            )
        }
    }
}
