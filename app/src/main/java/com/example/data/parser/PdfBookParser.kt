package com.example.data.parser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.domain.model.BookFormat
import com.example.domain.model.ParsedBook
import com.example.domain.model.ParsedChapter
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayOutputStream
import java.io.File

object PdfBookParser {

    private var pdfBoxInitialized = false

    fun parse(context: Context, file: File, fallbackTitle: String): ParsedBook {
        if (!pdfBoxInitialized) {
            PDFBoxResourceLoader.init(context.applicationContext)
            pdfBoxInitialized = true
        }

        val document = try {
            PDDocument.load(file)
        } catch (_: InvalidPasswordException) {
            throw BookParseException.DrmProtected(
                "This PDF is password- or DRM-protected and cannot be read."
            )
        } catch (e: Exception) {
            throw BookParseException.EmptyOrCorrupt(
                "Could not open PDF: ${e.localizedMessage ?: "corrupt or invalid file"}."
            )
        }

        return document.use { doc ->
            if (doc.isEncrypted && doc.currentAccessPermission != null && !doc.currentAccessPermission.canExtractContent()) {
                throw BookParseException.DrmProtected(
                    "This PDF restricts text extraction (DRM-protected)."
                )
            }

            val totalPages = doc.numberOfPages
            if (totalPages <= 0) {
                throw BookParseException.EmptyOrCorrupt("This PDF has no pages.")
            }

            val info = doc.documentInformation
            val title = info?.title?.trim()?.takeIf { it.isNotBlank() } ?: fallbackTitle
            val author = info?.author?.trim()?.takeIf { it.isNotBlank() } ?: "Unknown Author"
            val coverBytes = renderFirstPageCover(file)

            val stripper = PDFTextStripper()
            val chapters = mutableListOf<ParsedChapter>()
            val pagesPerSection = 10
            var chapterIdx = 0

            var startPage = 1
            while (startPage <= totalPages) {
                val endPage = minOf(startPage + pagesPerSection - 1, totalPages)
                stripper.startPage = startPage
                stripper.endPage = endPage
                val rawText = stripper.getText(doc) ?: ""
                val paragraphs = normalizePdfTextToParagraphs(rawText)
                if (paragraphs.isNotEmpty()) {
                    val chTitle = if (totalPages <= pagesPerSection) {
                        "Full Document"
                    } else {
                        "Pages $startPage–$endPage"
                    }
                    chapters.add(
                        ParsedChapter(
                            index = chapterIdx++,
                            title = chTitle,
                            paragraphs = paragraphs
                        )
                    )
                }
                startPage = endPage + 1
            }

            if (chapters.isEmpty()) {
                throw BookParseException.EmptyOrCorrupt(
                    "No selectable text found in this PDF (it may be a scanned image-only PDF)."
                )
            }

            ParsedBook(
                title = title,
                author = author,
                format = BookFormat.PDF,
                coverBytes = coverBytes,
                chapters = chapters
            )
        }
    }

    private fun renderFirstPageCover(file: File): ByteArray? {
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { page ->
                        val targetWidth = 420
                        val targetHeight = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetWidth)
                            .toInt().coerceIn(280, 720)
                        val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val out = ByteArrayOutputStream()
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
                        bitmap.recycle()
                        out.toByteArray()
                    }
                }
            }
        }.getOrNull()
    }

    private fun normalizePdfTextToParagraphs(raw: String): List<String> {
        val normalized = raw
            .replace("\r\n", "\n")
            .replace("-\n", "")
        return normalized
            .split(Regex("\n\\s*\n+"))
            .map { block ->
                block.replace('\n', ' ')
                    .replace(Regex("\\s+"), " ")
                    .trim()
            }
            .filter { it.length > 1 }
    }
}
