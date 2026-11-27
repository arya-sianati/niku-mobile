package com.niku.app.ui.viewers

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.niku.app.data.AcademicSnapshot
import com.niku.app.data.storage.CacheScopeKey
import com.niku.app.data.storage.IntelligentResourceCacheManager
import com.niku.app.data.storage.ResourceTransferRequest
import com.niku.app.model.ContentType
import com.niku.app.model.CourseColorToken
import com.niku.app.model.ResourceCategory
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.search.PdfBoxTextExtractor
import com.niku.app.search.PdfSearchIndexCoordinator
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileOutputStream

/**
 * Generates real multi-page local demo PDF files on-demand inside context.cacheDir/niku_pdfs
 * using Android's built-in PdfDocument API so PdfRenderer renders genuine PDF pages offline.
 */
object PdfDemoGenerator {
    private const val PAGE_WIDTH_PT = 595
    private const val PAGE_HEIGHT_PT = 842
    private const val MARGIN_PT = 44

    fun cacheDirectory(context: Context): File {
        val dir = File(context.cacheDir, "niku_pdfs")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * Generates curated demo PDFs into cacheDir/niku_pdfs ONLY when invoked from UI startup
     * (never from unit-test NikuStateHolder constructor) and ONLY when cacheClearedAtMillis == null.
     * Extracts & indexes real disk PDF pages via PdfBoxTextExtractor into [pdfIndexCoordinator].
     */
    fun seedDemoLocalPdfsIfNeeded(
        context: Context,
        snapshot: AcademicSnapshot,
        cacheClearedAtMillis: Long?,
        pdfIndexCoordinator: PdfSearchIndexCoordinator,
        resourceCacheManager: IntelligentResourceCacheManager? = null
    ) {
        if (cacheClearedAtMillis != null) {
            pdfIndexCoordinator.purgeAllBodies()
            if (resourceCacheManager != null) {
                runCatching { cacheDirectory(context).deleteRecursively() }
            }
            return
        }
        val extractor = PdfBoxTextExtractor(context)
        val courseMap = snapshot.courses.associateBy { it.id }
        val archivedTermIds = snapshot.terms.filter { it.isArchived }.mapTo(hashSetOf()) { it.id }
        val existingFiles = linkedMapOf<String, File>()

        for (mod in snapshot.modules) {
            val course = courseMap[mod.courseId]
            if (course != null && course.termId in archivedTermIds) continue
            val prefix = course?.code ?: "UCM"
            val token = course?.defaultColorToken ?: CourseColorToken.COBALT
            for (item in mod.items) {
                if (item.type != ContentType.PDF) continue
                val viewerItem = ViewerItem(
                    id = "content:${item.id}",
                    title = item.title,
                    subtitle = "$prefix • ${item.durationOrPages}",
                    kind = ViewerKind.PDF,
                    courseColorToken = token,
                    sourceReference = item.urlOrReference,
                    summary = item.summary,
                    pdfPages = item.pdfPages.ifEmpty { listOf("${item.title}\n\n${item.summary}") },
                    courseId = mod.courseId
                )
                val file = resolveOrGenerateManagedPdf(
                    context = context,
                    item = viewerItem,
                    courseId = mod.courseId,
                    resourceCacheManager = resourceCacheManager
                )
                existingFiles[viewerItem.id] = file
            }
        }

        for (task in snapshot.tasks) {
            if (task.requiresLockDownBrowser) continue
            val course = task.courseId?.let { courseMap[it] }
            val prefix = task.courseCode ?: course?.code ?: "UCM"
            val token = course?.defaultColorToken ?: CourseColorToken.COBALT
            val scopeCourseId = task.courseId ?: "general"
            for (att in task.attachments) {
                if (att.type != ContentType.PDF) continue
                val viewerItem = ViewerItem(
                    id = "att:${att.id}",
                    title = att.title,
                    subtitle = "$prefix • ${att.pagesOrDuration}",
                    kind = ViewerKind.PDF,
                    courseColorToken = token,
                    sourceReference = att.reference,
                    summary = att.summary,
                    pdfPages = att.pdfPages.ifEmpty { listOf("${att.title}\n\n${att.summary}") },
                    courseId = scopeCourseId
                )
                val file = resolveOrGenerateManagedPdf(
                    context = context,
                    item = viewerItem,
                    courseId = scopeCourseId,
                    resourceCacheManager = resourceCacheManager
                )
                existingFiles[viewerItem.id] = file
            }
        }

        if (resourceCacheManager != null) {
            // Remove any legacy unmanaged copies in cacheDir/niku_pdfs so eviction/clear is authoritative
            runCatching { cacheDirectory(context).deleteRecursively() }
        }

        pdfIndexCoordinator.syncWithDiskFiles(existingFiles, extractor)
    }

    /**
     * Resolves a PDF from [IntelligentResourceCacheManager] (cache hit) or generates and registers it
     * into the managed cache without leaving duplicate unmanaged copies in cacheDir/niku_pdfs.
     */
    fun resolveOrGenerateManagedPdf(
        context: Context,
        item: ViewerItem,
        courseId: String,
        resourceCacheManager: IntelligentResourceCacheManager?
    ): File {
        if (resourceCacheManager == null) {
            return ensureDemoPdfFile(context, item)
        }
        val scope = CacheScopeKey(courseId = courseId.ifBlank { "general" })
        val cached = runCatching {
            runBlocking { resourceCacheManager.getCachedFile(scope, item.id) }
        }.getOrNull()
        if (cached != null && cached.exists() && cached.length() > 0L) {
            return cached
        }
        val tempGenerated = ensureDemoPdfFile(context, item)
        val registered = runCatching {
            runBlocking {
                resourceCacheManager.registerExistingFile(
                    request = ResourceTransferRequest(
                        resourceId = item.id,
                        scope = scope,
                        category = ResourceCategory.DOCUMENTS,
                        versionToken = "v2",
                        fileExtension = "pdf",
                        isPdf = true
                    ),
                    sourceFile = tempGenerated
                )
                resourceCacheManager.getCachedFile(scope, item.id)
            }
        }.getOrNull()
        if (registered != null && registered.exists() && registered.length() > 0L) {
            runCatching { tempGenerated.delete() }
            return registered
        }
        return tempGenerated
    }

    fun resolveCachedPdfFileIfExists(context: Context, item: ViewerItem): File? {
        val pages = item.pdfPages.ifEmpty {
            listOf("${item.title}\n\n${item.summary.ifBlank { "Sample UCM Demo Document" }}")
        }
        val safeId = item.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val contentHash = pages.joinToString("\n---\n").hashCode().toUInt().toString(16)
        val outFile = File(cacheDirectory(context), "${safeId}_$contentHash.pdf")
        return outFile.takeIf { it.exists() && it.length() > 0L }
    }

    fun ensureDemoPdfFile(context: Context, item: ViewerItem): File {
        val pages = item.pdfPages.ifEmpty {
            listOf("${item.title}\n\n${item.summary.ifBlank { "Sample UCM Demo Document" }}")
        }
        val safeId = item.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val contentHash = pages.joinToString("\n---\n").hashCode().toUInt().toString(16)
        val outFile = File(cacheDirectory(context), "${safeId}_$contentHash.pdf")
        if (outFile.exists() && outFile.length() > 0L) {
            return outFile
        }

        val tempFile = File(cacheDirectory(context), "${safeId}_$contentHash.pdf.tmp")
        val document = PdfDocument()
        try {
            val headerPaint = Paint().apply {
                color = Color.rgb(37, 99, 235)
                textSize = 11f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                isAntiAlias = true
            }
            val titlePaint = Paint().apply {
                color = Color.rgb(15, 23, 42)
                textSize = 18f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                isAntiAlias = true
            }
            val dividerPaint = Paint().apply {
                color = Color.rgb(203, 213, 225)
                strokeWidth = 1f
            }
            val bodyPaint = TextPaint().apply {
                color = Color.rgb(30, 41, 59)
                textSize = 12.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                isAntiAlias = true
            }
            val footerPaint = Paint().apply {
                color = Color.rgb(100, 116, 139)
                textSize = 10f
                isAntiAlias = true
            }

            val contentWidth = PAGE_WIDTH_PT - MARGIN_PT * 2
            pages.forEachIndexed { index, rawPageText ->
                val pageInfo = PdfDocument.PageInfo.Builder(
                    PAGE_WIDTH_PT,
                    PAGE_HEIGHT_PT,
                    index + 1
                ).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                canvas.drawColor(Color.WHITE)

                var y = MARGIN_PT.toFloat()
                canvas.drawText(
                    "UNIVERSITY OF CENTRAL MISSOURI • NIKU DEMO PDF",
                    MARGIN_PT.toFloat(),
                    y,
                    headerPaint
                )
                y += 22f

                val displayTitle = if (index == 0) item.title else "${item.title} (cont.)"
                val titleLayout = StaticLayout.Builder.obtain(
                    displayTitle,
                    0,
                    displayTitle.length,
                    TextPaint(titlePaint),
                    contentWidth
                )
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2f, 1.08f)
                    .build()
                canvas.save()
                canvas.translate(MARGIN_PT.toFloat(), y)
                titleLayout.draw(canvas)
                canvas.restore()
                y += titleLayout.height + 10f

                canvas.drawLine(
                    MARGIN_PT.toFloat(),
                    y,
                    (PAGE_WIDTH_PT - MARGIN_PT).toFloat(),
                    y,
                    dividerPaint
                )
                y += 18f

                val bodyText = buildString {
                    append(rawPageText)
                    if (index == 0 && item.summary.isNotBlank() && !rawPageText.contains(item.summary)) {
                        append("\n\nSummary:\n")
                        append(item.summary)
                    }
                    append("\n\nSource Reference: ")
                    append(item.sourceReference)
                }

                val bodyLayout = StaticLayout.Builder.obtain(
                    bodyText,
                    0,
                    bodyText.length,
                    bodyPaint,
                    contentWidth
                )
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(4f, 1.25f)
                    .build()

                canvas.save()
                canvas.translate(MARGIN_PT.toFloat(), y)
                bodyLayout.draw(canvas)
                canvas.restore()

                canvas.drawText(
                    "${item.subtitle} • Page ${index + 1} of ${pages.size}",
                    MARGIN_PT.toFloat(),
                    (PAGE_HEIGHT_PT - 26).toFloat(),
                    footerPaint
                )
                document.finishPage(page)
            }

            FileOutputStream(tempFile).use { stream ->
                document.writeTo(stream)
            }
            if (!tempFile.renameTo(outFile)) {
                tempFile.copyTo(outFile, overwrite = true)
                tempFile.delete()
            }
        } finally {
            document.close()
        }
        return outFile
    }
}
