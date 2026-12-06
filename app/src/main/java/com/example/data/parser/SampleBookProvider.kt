package com.example.data.parser

import com.example.domain.model.BookFormat
import com.example.domain.model.ParsedBook
import com.example.domain.model.ParsedChapter

object SampleBookProvider {

    fun createClassicSample(): ParsedBook {
        val chapters = listOf(
            ParsedChapter(
                index = 0,
                title = "Prologue — The Wine-Dark Sea",
                paragraphs = listOf(
                    "Sing in me, Muse, and through me tell the story of that man skilled in all ways of contending, the wanderer, harried for years on end, after he plundered the stronghold on the proud height of Troy.",
                    "Darkness settled across the Aegean as the black ship cut through silver swells; far upon the horizon, a solitary lantern flickered like a fallen star.",
                    "\"Hold fast to the steering oar, Eurylochus!\" cried Odysseus over the rising gale. \"Do you see that amber glow beyond the headland?\"",
                    "\"Aye, captain!\" shouted the helmsman, gripping the salt-crusted timber. \"Could it be the fires of Phaeacia, or merely a trick of the storm?\"",
                    "Odysseus narrowed his eyes against the spray. A stillness fell over the deck — the strange, expectant quiet before destiny turns its wheel."
                )
            ),
            ParsedChapter(
                index = 1,
                title = "Chapter II — Voices in the Hall",
                paragraphs = listOf(
                    "By dawn the wind had softened into a warm hush, and the exhausted crew drew their vessel onto a crescent of pale sand.",
                    "Up in the high cedar hall, torches burned low in bronze brackets; courtiers leaned close to hear the stranger's tale.",
                    "\"Tell us your name, traveler,\" asked the king gently. \"What distant shores have shaped your journey, and why do your eyes carry the weight of ten winters?\"",
                    "\"I am Odysseus, son of Laertes,\" he replied softly, \"and my home is rocky Ithaca — though the sea has long kept me from her hearth.\""
                )
            )
        )
        return ParsedBook(
            title = "Odyssey: Tales of the Wanderer",
            author = "Homer (Adapted Excerpt)",
            format = BookFormat.EPUB,
            coverBytes = null,
            chapters = chapters
        )
    }
}
