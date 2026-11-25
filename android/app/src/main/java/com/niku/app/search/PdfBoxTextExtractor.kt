package com.niku.app.search

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android PDFBox-backed extractor producing per-page text and normalized [0..1] word/span coordinates
 * off the main thread while honoring encrypted and image-only/zero-text PDFs honestly.
 */
class PdfBoxTextExtractor(context: Context) : PdfTextExtractor {

    private val appContext = context.applicationContext

    init {
        ensureInitialized(appContext)
    }

    override fun extract(filePath: String): ExtractedPdfResult {
        ensureInitialized(appContext)
        val file = File(filePath)
        if (!file.exists() || file.length() <= 0L) {
            return ExtractedPdfResult(PdfTextExtractionStatus.NO_EXTRACTABLE_TEXT, emptyList())
        }

        val doc: PDDocument = try {
            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly())
        } catch (err: Throwable) {
            val msg = err.message.orEmpty().lowercase()
            val status = if (msg.contains("decrypt") || msg.contains("password") || msg.contains("encrypt")) {
                PdfTextExtractionStatus.ENCRYPTED
            } else {
                PdfTextExtractionStatus.NO_EXTRACTABLE_TEXT
            }
            return ExtractedPdfResult(status, emptyList())
        }

        return doc.use { pdDocument ->
            if (pdDocument.isEncrypted) {
                return@use ExtractedPdfResult(PdfTextExtractionStatus.ENCRYPTED, emptyList())
            }
            val pageCount = pdDocument.numberOfPages
            if (pageCount <= 0) {
                return@use ExtractedPdfResult(PdfTextExtractionStatus.NO_EXTRACTABLE_TEXT, emptyList())
            }

            val pageRecords = ArrayList<PdfPageTextRecord>(pageCount)
            var hasAnyNonBlankText = false

            for (pageIndex in 0 until pageCount) {
                val pdPage = pdDocument.getPage(pageIndex)
                val cropBox = pdPage.cropBox ?: pdPage.mediaBox
                val rotation = ((pdPage.rotation % 360) + 360) % 360
                val rawWidth = cropBox?.width?.takeIf { it > 0f } ?: 595f
                val rawHeight = cropBox?.height?.takeIf { it > 0f } ?: 842f
                val displayWidth = if (rotation == 90 || rotation == 270) rawHeight else rawWidth
                val displayHeight = if (rotation == 90 || rotation == 270) rawWidth else rawHeight

                val collector = CoordinateTextStripper(displayWidth, displayHeight).apply {
                    sortByPosition = true
                    startPage = pageIndex + 1
                    endPage = pageIndex + 1
                }
                collector.getText(pdDocument)
                val pageText = collector.collectedText()
                if (pageText.isNotBlank()) hasAnyNonBlankText = true
                pageRecords += PdfPageTextRecord(
                    pageIndex = pageIndex,
                    text = pageText,
                    wordBoxes = collector.collectedBoxes()
                )
            }

            val status = if (hasAnyNonBlankText) {
                PdfTextExtractionStatus.READY
            } else {
                PdfTextExtractionStatus.NO_EXTRACTABLE_TEXT
            }
            ExtractedPdfResult(status, pageRecords)
        }
    }

    private class CoordinateTextStripper(
        private val pageWidth: Float,
        private val pageHeight: Float
    ) : PDFTextStripper() {

        private val textBuilder = StringBuilder()
        private val boxes = ArrayList<PdfWordBox>(128)

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (text.isNullOrEmpty()) return
            val baseOffset = textBuilder.length
            textBuilder.append(text)

            if (textPositions.isNullOrEmpty() || pageWidth <= 0f || pageHeight <= 0f) return

            // Map each TextPosition glyph to its character span inside `text`, then group contiguous
            // non-whitespace glyphs into tight word-level PdfWordBox entries.
            var textCursor = 0
            var wordStart = -1
            var wordEnd = -1
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = Float.MIN_VALUE
            var maxY = Float.MIN_VALUE

            fun flushWord() {
                if (wordStart >= 0 && wordEnd > wordStart && maxX > minX && maxY > minY) {
                    boxes += PdfWordBox(
                        charStart = baseOffset + wordStart,
                        charEnd = baseOffset + wordEnd,
                        left = (minX / pageWidth).coerceIn(0f, 1f),
                        top = (minY / pageHeight).coerceIn(0f, 1f),
                        right = (maxX / pageWidth).coerceIn(0f, 1f),
                        bottom = (maxY / pageHeight).coerceIn(0f, 1f)
                    )
                }
                wordStart = -1
                wordEnd = -1
                minX = Float.MAX_VALUE
                minY = Float.MAX_VALUE
                maxX = Float.MIN_VALUE
                maxY = Float.MIN_VALUE
            }

            for (pos in textPositions) {
                val u = pos.unicode ?: ""
                val glyphLen = if (u.isNotEmpty() && textCursor + u.length <= text.length &&
                    text.regionMatches(textCursor, u, 0, u.length)
                ) {
                    u.length
                } else if (textCursor < text.length) {
                    1
                } else {
                    0
                }
                val charStart = textCursor
                val charEnd = (textCursor + glyphLen).coerceAtMost(text.length)
                textCursor = charEnd

                val isWhitespace = u.isBlank() || (charStart < charEnd && text.substring(charStart, charEnd).isBlank())
                if (isWhitespace) {
                    flushWord()
                    continue
                }

                val x = pos.xDirAdj
                val w = pos.widthDirAdj.coerceAtLeast(1f)
                val baselineY = pos.yDirAdj
                // On Android PdfDocument fonts, heightDir is ~half cap height; combine with fontSizeInPt
                // so the highlight encloses ascenders through descenders cleanly.
                val rawH = pos.heightDir
                val pt = pos.fontSizeInPt.takeIf { it > 0f } ?: (rawH * 1.6f)
                val ascent = maxOf(rawH * 1.55f, pt * 0.85f, 5f)
                val descent = maxOf(rawH * 0.35f, pt * 0.22f, 1.5f)
                val topY = baselineY - ascent
                val bottomY = baselineY + descent

                if (wordStart < 0) wordStart = charStart
                wordEnd = charEnd
                minX = minOf(minX, x)
                minY = minOf(minY, topY)
                maxX = maxOf(maxX, x + w)
                maxY = maxOf(maxY, bottomY)
            }
            flushWord()
        }

        override fun writeLineSeparator() {
            textBuilder.append('\n')
        }

        override fun writeWordSeparator() {
            textBuilder.append(' ')
        }

        fun collectedText(): String = textBuilder.toString()
        fun collectedBoxes(): List<PdfWordBox> = boxes
    }

    companion object {
        private val initialized = AtomicBoolean(false)

        fun ensureInitialized(context: Context) {
            if (initialized.compareAndSet(false, true)) {
                runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
            }
        }
    }
}
