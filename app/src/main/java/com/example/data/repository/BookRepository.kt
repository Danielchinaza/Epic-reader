package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.db.BookDao
import com.example.data.db.BookEntity
import com.example.data.db.ChapterEntity
import com.example.data.db.ChapterSummary
import com.example.data.parser.BookParseException
import com.example.data.parser.EpubParser
import com.example.data.parser.PdfBookParser
import com.example.data.parser.SampleBookProvider
import com.example.data.parser.TxtBookParser
import com.example.domain.model.ParsedBook
import com.example.domain.narration.TextSegmenter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class BookRepository(
    private val context: Context,
    private val bookDao: BookDao
) {
    val allBooks: Flow<List<BookEntity>> = bookDao.observeAllBooks()

    fun observeBook(bookId: Long): Flow<BookEntity?> = bookDao.observeBook(bookId)

    suspend fun getBookById(bookId: Long): BookEntity? = bookDao.getBookById(bookId)

    suspend fun getChapter(bookId: Long, chapterIndex: Int): ChapterEntity? =
        bookDao.getChapter(bookId, chapterIndex)

    suspend fun getChapterSummaries(bookId: Long): List<ChapterSummary> =
        bookDao.getChapterSummaries(bookId)

    suspend fun updateProgress(
        bookId: Long,
        chapterIndex: Int,
        sentenceIndex: Int,
        completedSentences: Int
    ) {
        bookDao.updateProgress(
            bookId = bookId,
            chapterIndex = chapterIndex,
            sentenceIndex = sentenceIndex,
            completedSentences = completedSentences,
            lastReadAt = System.currentTimeMillis()
        )
    }

    suspend fun deleteBook(book: BookEntity) = withContext(Dispatchers.IO) {
        book.coverPath?.let { path ->
            runCatching { File(path).delete() }
        }
        bookDao.deleteBookById(book.id)
    }

    suspend fun importSampleBook(): Long = withContext(Dispatchers.IO) {
        saveParsedBook(SampleBookProvider.createClassicSample())
    }

    suspend fun importFromUri(uri: Uri): Long = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "Imported Book"
        val mimeType = context.contentResolver.getType(uri)?.lowercase() ?: ""
        val ext = displayName.substringAfterLast('.', "").lowercase()

        val tempFile = File(context.cacheDir, "import_${UUID.randomUUID()}.tmp")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw BookParseException.EmptyOrCorrupt("Could not open the selected file.")
            input.use { src ->
                tempFile.outputStream().use { dst -> src.copyTo(dst) }
            }
            if (tempFile.length() == 0L) {
                throw BookParseException.EmptyOrCorrupt("The selected file is empty.")
            }

            val fallbackTitle = displayName.substringBeforeLast('.').ifBlank { "Untitled Book" }
            val parsed = when {
                ext == "epub" || mimeType.contains("epub") ->
                    EpubParser.parse(tempFile, fallbackTitle)
                ext == "pdf" || mimeType.contains("pdf") ->
                    PdfBookParser.parse(context, tempFile, fallbackTitle)
                ext == "txt" || mimeType.startsWith("text/") ->
                    TxtBookParser.parse(tempFile, fallbackTitle)
                looksLikePdf(tempFile) ->
                    PdfBookParser.parse(context, tempFile, fallbackTitle)
                looksLikeZip(tempFile) ->
                    EpubParser.parse(tempFile, fallbackTitle)
                else -> {
                    val label = if (ext.isNotBlank()) ".$ext" else mimeType.ifBlank { "unknown" }
                    throw BookParseException.UnsupportedFormat(label)
                }
            }
            saveParsedBook(parsed)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private suspend fun saveParsedBook(parsed: ParsedBook): Long {
        val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
        val coverPath = parsed.coverBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
            val file = File(coversDir, "cover_${UUID.randomUUID()}.jpg")
            file.writeBytes(bytes)
            file.absolutePath
        }

        val now = System.currentTimeMillis()
        val chapterSentenceCounts = parsed.chapters.map { ch ->
            TextSegmenter.countSentencesInParagraphs(ch.paragraphs)
        }
        val totalSentences = chapterSentenceCounts.sum().coerceAtLeast(1)

        val bookId = bookDao.insertBook(
            BookEntity(
                title = parsed.title,
                author = parsed.author,
                format = parsed.format.name,
                coverPath = coverPath,
                addedAt = now,
                lastReadAt = now,
                totalChapters = parsed.chapters.size,
                totalSentences = totalSentences,
                currentChapterIndex = 0,
                currentSentenceIndex = 0,
                completedSentencesEstimate = 0
            )
        )

        val chapterEntities = parsed.chapters.mapIndexed { idx, ch ->
            ChapterEntity(
                bookId = bookId,
                chapterIndex = ch.index,
                title = ch.title,
                paragraphsJson = TextSegmenter.encodeParagraphs(ch.paragraphs),
                sentenceCount = chapterSentenceCounts[idx]
            )
        }
        bookDao.insertChapters(chapterEntities)
        return bookId
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx)
                    }
                }
        }
        return uri.lastPathSegment
    }

    private fun looksLikePdf(file: File): Boolean {
        return runCatching {
            file.inputStream().use {
                val buf = ByteArray(4)
                it.read(buf) == 4 && String(buf, Charsets.US_ASCII) == "%PDF"
            }
        }.getOrDefault(false)
    }

    private fun looksLikeZip(file: File): Boolean {
        return runCatching {
            file.inputStream().use {
                val buf = ByteArray(2)
                it.read(buf) == 2 && buf[0] == 0x50.toByte() && buf[1] == 0x4B.toByte()
            }
        }.getOrDefault(false)
    }
}
