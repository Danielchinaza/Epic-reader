package com.example

import com.example.domain.narration.TextSegmenter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSegmenterTest {

    @Test
    fun splitIntoSentences_preservesAbbreviationsAndQuotes() {
        val paragraph = "Dr. Watson looked up. \"Do you hear that, Holmes?\" he asked! Yes; indeed."
        val sentences = TextSegmenter.splitIntoSentences(paragraph)
        assertEquals(3, sentences.size)
        assertEquals("Dr. Watson looked up.", sentences[0])
        assertEquals("\"Do you hear that, Holmes?\" he asked!", sentences[1])
        assertEquals("Yes; indeed.", sentences[2])
    }

    @Test
    fun splitIntoClauses_assignsPausesAndProsody() {
        val clauses = TextSegmenter.splitIntoClauses(
            sentence = "\"Wait,\" she whispered; \"is someone there?\"",
            isParagraphEnd = true
        )
        assertTrue(clauses.any { it.pauseAfterMs == 250L })
        assertTrue(clauses.any { it.pauseAfterMs == 400L })
        assertTrue(clauses.any { it.isDialogue })
        assertTrue(clauses.last().isQuestion)
        assertEquals(900L, clauses.last().pauseAfterMs)
    }
}
