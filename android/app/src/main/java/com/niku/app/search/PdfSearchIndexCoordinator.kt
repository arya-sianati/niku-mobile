package com.niku.app.search

import com.niku.app.util.JsonArray
import com.niku.app.util.JsonCodec
import com.niku.app.util.JsonNumber
import com.niku.app.util.JsonObject
import com.niku.app.util.JsonString
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

data class ExtractedPdfResult(
    val status: PdfTextExtractionStatus,
    val pages: List<PdfPageTextRecord>
)

interface PdfTextExtractor {
    fun extract(filePath: String): ExtractedPdfResult
}

/**
 * Pure-Kotlin PDF full-text index coordinator & coordinate match resolver.
 * Tracks real cached PDFs keyed by (documentId, fileSize, modifiedAtMillis).
 * Serialized index is optionally stored OUTSIDE cacheDir/niku_pdfs so it never affects viewer cache size.
 */
class PdfSearchIndexCoordinator(
    private val indexStorageFile: File? = null
) {
    private val entries = ConcurrentHashMap<String, PdfDocumentIndexEntry>()

    init {
        loadPersistedIndexIfPresent()
    }

    fun getEntry(documentId: String): PdfDocumentIndexEntry? = entries[documentId]

    fun hasIndexedBody(documentId: String): Boolean {
        val entry = entries[documentId] ?: return false
        return entry.status == PdfTextExtractionStatus.READY && entry.pages.any { it.text.isNotBlank() }
    }

    fun putEntry(entry: PdfDocumentIndexEntry) {
        entries[entry.documentId] = entry
        persistIndexSafely()
    }

    fun invalidate(documentId: String) {
        if (entries.remove(documentId) != null) {
            persistIndexSafely()
        }
    }

    fun purgeAllBodies() {
        if (entries.isNotEmpty()) {
            entries.clear()
        }
        runCatching {
            if (indexStorageFile != null && indexStorageFile.exists()) {
                indexStorageFile.delete()
            }
        }
    }

    /**
     * Indexes or refreshes a single PDF file on disk if (fileSize, modifiedAtMillis) changed.
     */
    fun indexFileIfNeeded(
        documentId: String,
        file: File,
        extractor: PdfTextExtractor
    ): PdfDocumentIndexEntry? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            invalidate(documentId)
            return null
        }
        val size = file.length()
        val modified = file.lastModified()
        val existing = entries[documentId]
        if (existing != null && existing.fileSize == size && existing.modifiedAtMillis == modified) {
            return existing
        }
        val extracted = runCatching { extractor.extract(file.absolutePath) }
            .getOrElse { ExtractedPdfResult(PdfTextExtractionStatus.NO_EXTRACTABLE_TEXT, emptyList()) }
        val entry = PdfDocumentIndexEntry(
            documentId = documentId,
            filePath = file.absolutePath,
            fileSize = size,
            modifiedAtMillis = modified,
            status = extracted.status,
            pages = extracted.pages
        )
        entries[documentId] = entry
        persistIndexSafely()
        return entry
    }

    /**
     * Reconciles the in-memory/persisted index against actual PDF files currently on disk.
     * Drops any document whose backing disk file was deleted, moved, or replaced.
     */
    fun syncWithDiskFiles(
        filesByDocumentId: Map<String, File>,
        extractor: PdfTextExtractor
    ) {
        val toRemove = entries.keys.filter { it !in filesByDocumentId.keys }
        var changed = false
        for (id in toRemove) {
            entries.remove(id)
            changed = true
        }
        for ((docId, file) in filesByDocumentId) {
            if (!file.exists() || file.length() <= 0L) {
                if (entries.remove(docId) != null) changed = true
                continue
            }
            val existing = entries[docId]
            if (existing == null || existing.fileSize != file.length() || existing.modifiedAtMillis != file.lastModified()) {
                val extracted = runCatching { extractor.extract(file.absolutePath) }
                    .getOrElse { ExtractedPdfResult(PdfTextExtractionStatus.NO_EXTRACTABLE_TEXT, emptyList()) }
                entries[docId] = PdfDocumentIndexEntry(
                    documentId = docId,
                    filePath = file.absolutePath,
                    fileSize = file.length(),
                    modifiedAtMillis = file.lastModified(),
                    status = extracted.status,
                    pages = extracted.pages
                )
                changed = true
            }
        }
        if (changed) {
            persistIndexSafely()
        }
    }

    /**
     * Searches an indexed PDF using the exact same visual-match matcher used by the PDF viewer
     * so total occurrence counts in Search cards ALWAYS match the viewer's `1 / N` bar!
     */
    fun searchDocument(
        documentId: String,
        queryTokens: List<String>,
        normalizedQuery: String
    ): PdfSearchMatchSummary? {
        val entry = entries[documentId] ?: return null
        if (entry.status != PdfTextExtractionStatus.READY || entry.pages.isEmpty()) return null
        if (queryTokens.isEmpty()) return null

        val allMatches = findVisualMatchesForQuery(
            pages = entry.pages,
            queryTokens = queryTokens,
            normalizedQuery = normalizedQuery
        )
        if (allMatches.isEmpty()) return null

        val countsByPage = allMatches.groupingBy { it.pageIndex }.eachCount()
        val bestPageIdx = countsByPage.entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            .first()
            .key
        val bestPageOcc = countsByPage[bestPageIdx] ?: 0
        val bestPageText = entry.pages.firstOrNull { it.pageIndex == bestPageIdx }?.text.orEmpty()
        val snippet = SearchRanker.buildSnippet(bestPageText, queryTokens, normalizedQuery).text

        return PdfSearchMatchSummary(
            totalOccurrences = allMatches.size,
            bestPageIndex = bestPageIdx,
            bestPageSnippet = snippet,
            bestPageOccurrences = bestPageOcc,
            extractionStatus = entry.status
        )
    }

    private fun loadPersistedIndexIfPresent() {
        val file = indexStorageFile ?: return
        if (!file.exists() || !file.isFile) return
        val raw = runCatching { file.readText() }.getOrNull() ?: return
        val root = JsonCodec.parseObjectOrNull(raw) ?: return
        if ((root.intOrNull("schemaVersion") ?: 1) < INDEX_SCHEMA_VERSION) return
        val docs = root.arrayOrNull("documents") ?: return
        for (item in docs.items) {
            val obj = item as? JsonObject ?: continue
            val docId = obj.stringOrNull("documentId") ?: continue
            val filePath = obj.stringOrNull("filePath") ?: continue
            val diskFile = File(filePath)
            val fileSize = obj.longOrNull("fileSize") ?: continue
            val mod = obj.longOrNull("modifiedAtMillis") ?: continue
            if (!diskFile.exists() || diskFile.length() != fileSize || diskFile.lastModified() != mod) {
                continue
            }
            val statusStr = obj.stringOrNull("status") ?: PdfTextExtractionStatus.READY.name
            val status = PdfTextExtractionStatus.entries.firstOrNull { it.name == statusStr }
                ?: PdfTextExtractionStatus.READY
            val pagesArr = obj.arrayOrNull("pages") ?: JsonArray(emptyList())
            val pages = pagesArr.items.mapNotNull { pItem ->
                val pObj = pItem as? JsonObject ?: return@mapNotNull null
                val pIdx = pObj.intOrNull("pageIndex") ?: return@mapNotNull null
                val text = pObj.stringOrNull("text") ?: ""
                val boxesArr = pObj.arrayOrNull("boxes")
                val boxes = boxesArr?.items?.mapNotNull { bItem ->
                    val bObj = bItem as? JsonObject ?: return@mapNotNull null
                    PdfWordBox(
                        charStart = bObj.intOrNull("cs") ?: return@mapNotNull null,
                        charEnd = bObj.intOrNull("ce") ?: return@mapNotNull null,
                        left = bObj.doubleOrNull("l")?.toFloat() ?: return@mapNotNull null,
                        top = bObj.doubleOrNull("t")?.toFloat() ?: return@mapNotNull null,
                        right = bObj.doubleOrNull("r")?.toFloat() ?: return@mapNotNull null,
                        bottom = bObj.doubleOrNull("b")?.toFloat() ?: return@mapNotNull null
                    )
                } ?: emptyList()
                PdfPageTextRecord(pageIndex = pIdx, text = text, wordBoxes = boxes)
            }
            entries[docId] = PdfDocumentIndexEntry(
                documentId = docId,
                filePath = filePath,
                fileSize = fileSize,
                modifiedAtMillis = mod,
                status = status,
                pages = pages
            )
        }
    }

    private fun persistIndexSafely() {
        val file = indexStorageFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val docs = entries.values.sortedBy { it.documentId }.map { entry ->
                JsonObject(
                    linkedMapOf(
                        "documentId" to JsonString(entry.documentId),
                        "filePath" to JsonString(entry.filePath),
                        "fileSize" to JsonNumber(entry.fileSize),
                        "modifiedAtMillis" to JsonNumber(entry.modifiedAtMillis),
                        "status" to JsonString(entry.status.name),
                        "pages" to JsonArray(
                            entry.pages.map { page ->
                                JsonObject(
                                    linkedMapOf(
                                        "pageIndex" to JsonNumber(page.pageIndex),
                                        "text" to JsonString(page.text),
                                        "boxes" to JsonArray(
                                            page.wordBoxes.map { b ->
                                                JsonObject(
                                                    linkedMapOf(
                                                        "cs" to JsonNumber(b.charStart),
                                                        "ce" to JsonNumber(b.charEnd),
                                                        "l" to JsonNumber(b.left.toDouble()),
                                                        "t" to JsonNumber(b.top.toDouble()),
                                                        "r" to JsonNumber(b.right.toDouble()),
                                                        "b" to JsonNumber(b.bottom.toDouble())
                                                    )
                                                )
                                            }
                                        )
                                    )
                                )
                            }
                        )
                    )
                )
            }
            val json = JsonObject(
                linkedMapOf(
                    "schemaVersion" to JsonNumber(INDEX_SCHEMA_VERSION),
                    "documents" to JsonArray(docs)
                )
            ).toJsonString()
            file.writeText(json)
        }
    }

    companion object {
        private const val INDEX_SCHEMA_VERSION = 2
        private val WORD_REGEX = Regex("[\\p{L}\\p{N}]+")

        /**
         * Pure-Kotlin matcher that locates every occurrence of [query] across [pages]
         * and returns exact [0..1] highlight boxes per match for the continuous PDF viewer.
         */
        fun findVisualMatches(
            pages: List<PdfPageTextRecord>,
            query: String
        ): List<PdfPageHighlightMatch> {
            val parsed = NaturalLanguageParser.parse(query)
            val effectiveQuery = parsed.remainingNormalizedQuery.ifBlank { SearchNormalizer.normalizeText(query) }
            val effectiveTokens = parsed.remainingTokens.ifEmpty { SearchNormalizer.queryTokens(query) }
            return findVisualMatchesForQuery(pages, effectiveTokens, effectiveQuery)
        }

        internal fun findVisualMatchesForQuery(
            pages: List<PdfPageTextRecord>,
            queryTokens: List<String>,
            normalizedQuery: String
        ): List<PdfPageHighlightMatch> {
            if (queryTokens.isEmpty() && normalizedQuery.isBlank()) return emptyList()
            val sortedPages = pages.sortedBy { it.pageIndex }

            // 1. Check exact / contiguous phrase or exact token matches across the whole document first.
            val exactRangesByPage = linkedMapOf<Int, List<IntRange>>()
            var hasAnyExact = false

            for (page in sortedPages) {
                val raw = page.text
                if (raw.isBlank()) continue
                val ranges = findExactRangesOnPage(raw, queryTokens, normalizedQuery)
                if (ranges.isNotEmpty()) {
                    exactRangesByPage[page.pageIndex] = ranges
                    hasAnyExact = true
                }
            }

            if (hasAnyExact) {
                return buildHighlightMatches(sortedPages, exactRangesByPage)
            }

            // 2. Fallback: document-wide bounded typo / token AND match across all pages.
            val matchedDocTokens = HashSet<String>()
            val fuzzyRangesByPage = linkedMapOf<Int, List<IntRange>>()

            for (page in sortedPages) {
                val raw = page.text
                if (raw.isBlank()) continue
                val ranges = mutableListOf<IntRange>()
                for (m in WORD_REGEX.findAll(raw)) {
                    val normWord = SearchNormalizer.normalizeText(m.value)
                    for (qt in queryTokens) {
                        if (TypoTolerance.matchToken(qt, normWord).isMatch) {
                            ranges += m.range
                            matchedDocTokens += qt
                            break
                        }
                    }
                }
                if (ranges.isNotEmpty()) {
                    fuzzyRangesByPage[page.pageIndex] = ranges
                }
            }

            if (queryTokens.isNotEmpty() && !queryTokens.all { it in matchedDocTokens }) {
                return emptyList()
            }
            return buildHighlightMatches(sortedPages, fuzzyRangesByPage)
        }

        private fun findExactRangesOnPage(
            raw: String,
            queryTokens: List<String>,
            normalizedQuery: String
        ): List<IntRange> {
            val lowerRaw = raw.lowercase()
            val isMultiWord = normalizedQuery.contains(' ')
            if (isMultiWord && normalizedQuery.length >= 2) {
                val phraseRanges = mutableListOf<IntRange>()
                var from = 0
                while (from < lowerRaw.length) {
                    val idx = lowerRaw.indexOf(normalizedQuery, from)
                    if (idx < 0) break
                    val end = idx + normalizedQuery.length
                    val leftBoundaryOk = idx == 0 || !lowerRaw[idx - 1].isLetterOrDigit()
                    val rightBoundaryOk = end >= lowerRaw.length || !lowerRaw[end].isLetterOrDigit()
                    if (leftBoundaryOk && rightBoundaryOk) {
                        phraseRanges += idx until end
                    }
                    from = end
                }
                if (phraseRanges.isNotEmpty()) return phraseRanges
            }

            if (queryTokens.size == 1) {
                val single = queryTokens.first()
                val wordRanges = mutableListOf<IntRange>()
                for (m in WORD_REGEX.findAll(raw)) {
                    val normWord = SearchNormalizer.normalizeText(m.value)
                    if (normWord == single) {
                        wordRanges += m.range
                    }
                }
                if (wordRanges.isNotEmpty()) return wordRanges

                // Substring fallback if query token matches part of a hyphenated/attached code (e.g. cs4120)
                val subRanges = mutableListOf<IntRange>()
                var from = 0
                while (from < lowerRaw.length) {
                    val idx = lowerRaw.indexOf(single, from)
                    if (idx < 0) break
                    subRanges += idx until (idx + single.length)
                    from = idx + single.length
                }
                return subRanges
            }

            return emptyList()
        }

        private fun buildHighlightMatches(
            sortedPages: List<PdfPageTextRecord>,
            rangesByPage: Map<Int, List<IntRange>>
        ): List<PdfPageHighlightMatch> {
            val results = mutableListOf<PdfPageHighlightMatch>()
            var globalIdx = 0
            for (page in sortedPages) {
                val pageRanges = rangesByPage[page.pageIndex] ?: continue
                for (range in pageRanges) {
                    val boxes = page.wordBoxes.filter { box ->
                        box.charStart <= range.last && box.charEnd > range.first
                    }
                    results += PdfPageHighlightMatch(
                        matchIndex = globalIdx++,
                        pageIndex = page.pageIndex,
                        charStart = range.first,
                        charEnd = range.last + 1,
                        boxes = mergeAdjacentLineBoxes(boxes)
                    )
                }
            }
            return results
        }

        private fun mergeAdjacentLineBoxes(boxes: List<PdfWordBox>): List<PdfWordBox> {
            if (boxes.size <= 1) return boxes
            val sorted = boxes.sortedWith(compareBy<PdfWordBox> { it.top }.thenBy { it.left })
            val merged = mutableListOf<PdfWordBox>()
            var current = sorted.first()
            for (i in 1 until sorted.size) {
                val next = sorted[i]
                val sameLine = kotlin.math.abs(current.top - next.top) < 0.015f &&
                    kotlin.math.abs(current.bottom - next.bottom) < 0.015f
                if (sameLine && next.left <= current.right + 0.025f) {
                    current = current.copy(
                        charEnd = maxOf(current.charEnd, next.charEnd),
                        left = min(current.left, next.left),
                        top = min(current.top, next.top),
                        right = maxOf(current.right, next.right),
                        bottom = maxOf(current.bottom, next.bottom)
                    )
                } else {
                    merged.add(current)
                    current = next
                }
            }
            merged.add(current)
            return merged
        }
    }
}
