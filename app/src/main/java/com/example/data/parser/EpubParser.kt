package com.example.data.parser

import com.example.domain.model.BookFormat
import com.example.domain.model.ParsedBook
import com.example.domain.model.ParsedChapter
import org.jsoup.Jsoup
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.StringReader
import java.net.URLDecoder
import java.util.zip.ZipFile

object EpubParser {

    private data class ManifestItem(
        val id: String,
        val href: String,
        val mediaType: String,
        val properties: String
    )

    fun parse(file: File, fallbackTitle: String): ParsedBook {
        ZipFile(file).use { zip ->
            // Check DRM
            val rightsEntry = zip.getEntry("META-INF/rights.xml")
            if (rightsEntry != null) {
                throw BookParseException.DrmProtected(
                    "This EPUB is protected by DRM (rights.xml) and cannot be read aloud."
                )
            }
            val encryptionEntry = zip.getEntry("META-INF/encryption.xml")
            if (encryptionEntry != null) {
                val encXml = zip.getInputStream(encryptionEntry).bufferedReader().use { it.readText() }
                if (hasContentDrm(encXml)) {
                    throw BookParseException.DrmProtected(
                        "This EPUB appears to be DRM-encrypted and cannot be opened."
                    )
                }
            }

            // Locate OPF via META-INF/container.xml
            val containerEntry = zip.getEntry("META-INF/container.xml")
                ?: throw BookParseException.EmptyOrCorrupt("Invalid EPUB: missing META-INF/container.xml.")
            val containerXml = zip.getInputStream(containerEntry).bufferedReader().use { it.readText() }
            val opfPath = parseContainerOpfPath(containerXml)
                ?: throw BookParseException.EmptyOrCorrupt("Invalid EPUB: could not locate OPF package.")

            val opfEntry = zip.getEntry(opfPath)
                ?: throw BookParseException.EmptyOrCorrupt("Invalid EPUB: OPF file '$opfPath' not found.")
            val opfXml = zip.getInputStream(opfEntry).bufferedReader().use { it.readText() }
            val opfDir = opfPath.substringBeforeLast('/', "")

            var title = fallbackTitle
            var author = "Unknown Author"
            var coverMetaId: String? = null
            val manifest = mutableMapOf<String, ManifestItem>()
            val spineIds = mutableListOf<String>()

            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
            val parser = factory.newPullParser().apply { setInput(StringReader(opfXml)) }

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val name = parser.name?.lowercase() ?: ""
                    when (name) {
                        "title" -> {
                            val text = runCatching { parser.nextText().trim() }.getOrNull()
                            if (!text.isNullOrBlank()) title = text
                        }
                        "creator" -> {
                            val text = runCatching { parser.nextText().trim() }.getOrNull()
                            if (!text.isNullOrBlank() && author == "Unknown Author") author = text
                        }
                        "meta" -> {
                            val metaName = parser.getAttributeValue(null, "name")
                            val content = parser.getAttributeValue(null, "content")
                            if (metaName == "cover" && !content.isNullOrBlank()) {
                                coverMetaId = content
                            }
                        }
                        "item" -> {
                            val id = parser.getAttributeValue(null, "id") ?: ""
                            val href = parser.getAttributeValue(null, "href") ?: ""
                            val mediaType = parser.getAttributeValue(null, "media-type") ?: ""
                            val props = parser.getAttributeValue(null, "properties") ?: ""
                            if (id.isNotBlank() && href.isNotBlank()) {
                                manifest[id] = ManifestItem(id, href, mediaType, props)
                            }
                        }
                        "itemref" -> {
                            val idref = parser.getAttributeValue(null, "idref")
                            val linear = parser.getAttributeValue(null, "linear")
                            if (!idref.isNullOrBlank() && linear != "no") {
                                spineIds.add(idref)
                            }
                        }
                    }
                }
                event = parser.next()
            }

            // Cover image lookup
            val coverItem = manifest[coverMetaId]
                ?: manifest.values.firstOrNull { it.properties.contains("cover-image") }
                ?: manifest.values.firstOrNull {
                    it.id.contains("cover", ignoreCase = true) && it.mediaType.startsWith("image/")
                }
            val coverBytes = coverItem?.let { item ->
                val resolved = resolveZipPath(opfDir, item.href)
                zip.getEntry(resolved)?.let { entry ->
                    zip.getInputStream(entry).use { it.readBytes() }
                }
            }

            // Parse spine chapters
            val chapters = mutableListOf<ParsedChapter>()
            var chapterNum = 0
            spineIds.forEach { idref ->
                val item = manifest[idref] ?: return@forEach
                if (!item.mediaType.contains("html", ignoreCase = true) &&
                    !item.href.endsWith(".xhtml", true) &&
                    !item.href.endsWith(".html", true) &&
                    !item.href.endsWith(".htm", true)
                ) {
                    return@forEach
                }

                val resolvedPath = resolveZipPath(opfDir, item.href)
                val zipEntry = zip.getEntry(resolvedPath) ?: return@forEach
                val html = zip.getInputStream(zipEntry).bufferedReader().use { it.readText() }
                val doc = Jsoup.parse(html)

                // Skip pure nav landmarks if they have very little prose
                val heading = doc.selectFirst("h1, h2, h3")?.text()?.trim()
                    ?.takeIf { it.isNotBlank() && it.length <= 120 }
                    ?: doc.title().trim().takeIf { it.isNotBlank() && it.length <= 120 }

                val blocks = doc.select("h1, h2, h3, h4, p, blockquote, li")
                    .map { it.text().replace(Regex("\\s+"), " ").trim() }
                    .filter { it.isNotBlank() }
                    .distinctAdjacent()

                val paragraphs = if (blocks.isNotEmpty()) {
                    blocks
                } else {
                    doc.body()?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList()
                }

                if (paragraphs.isNotEmpty()) {
                    val chTitle = heading ?: "Chapter ${chapterNum + 1}"
                    chapters.add(
                        ParsedChapter(
                            index = chapterNum++,
                            title = chTitle,
                            paragraphs = paragraphs
                        )
                    )
                }
            }

            if (chapters.isEmpty()) {
                throw BookParseException.EmptyOrCorrupt("No readable text chapters were found in this EPUB.")
            }

            return ParsedBook(
                title = title,
                author = author,
                format = BookFormat.EPUB,
                coverBytes = coverBytes,
                chapters = chapters
            )
        }
    }

    private fun hasContentDrm(encXml: String): Boolean {
        // Font obfuscation uses idpf.org/2008/embedding or adobe.com/pdf/enc#RC on .ttf/.otf/.woff
        // Flag DRM if EncryptedData exists and is not purely font embedding
        val hasEncryptedData = encXml.contains("EncryptedData", ignoreCase = true)
        if (!hasEncryptedData) return false
        val lines = encXml.lowercase()
        val onlyFonts = (lines.contains("idpf.org/2008/embedding") || lines.contains("ns.adobe.com/pdf/enc#rc")) &&
            !lines.contains(".xhtml") && !lines.contains(".html")
        return !onlyFonts
    }

    private fun parseContainerOpfPath(xml: String): String? {
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "rootfile") {
                val path = parser.getAttributeValue(null, "full-path")
                if (!path.isNullOrBlank()) return path
            }
            event = parser.next()
        }
        return null
    }

    private fun resolveZipPath(baseDir: String, href: String): String {
        val decoded = runCatching { URLDecoder.decode(href, "UTF-8") }.getOrDefault(href)
            .substringBefore('#')
        val combined = if (baseDir.isBlank()) decoded else "$baseDir/$decoded"
        val parts = mutableListOf<String>()
        combined.split('/').forEach { segment ->
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts.add(segment)
            }
        }
        return parts.joinToString("/")
    }

    private fun List<String>.distinctAdjacent(): List<String> {
        val out = mutableListOf<String>()
        for (item in this) {
            if (out.isEmpty() || out.last() != item) out.add(item)
        }
        return out
    }
}
