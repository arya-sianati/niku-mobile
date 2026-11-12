package com.niku.app.ui.viewers

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.niku.app.model.ViewerItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private class PdfHandle(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) {
    private val lock = Any()
    private var closed = false

    val pageCount: Int
        get() = synchronized(lock) {
            if (closed) 0 else renderer.pageCount
        }

    fun renderPage(pageIndex: Int, viewportWidthPx: Float, zoomScale: Float): ImageBitmap? = synchronized(lock) {
        if (closed) return null
        val total = renderer.pageCount
        if (total <= 0) return null
        val index = pageIndex.coerceIn(0, total - 1)
        val page = renderer.openPage(index)
        return try {
            val targetW = (viewportWidthPx * zoomScale).roundToInt().coerceIn(320, 2048)
            val aspectRatio = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
            val targetH = (targetW * aspectRatio).roundToInt().coerceIn(320, 2800)
            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawColor(AndroidColor.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp.asImageBitmap()
        } finally {
            page.close()
        }
    }

    fun closeSafely(): Unit = synchronized(lock) {
        if (closed) return
        closed = true
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}

@Composable
fun PdfViewerContent(
    item: ViewerItem,
    onUpdateItem: ((ViewerItem) -> ViewerItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var pdfHandle by remember(item.id) { mutableStateOf<PdfHandle?>(null) }
    var loadError by remember(item.id) { mutableStateOf<String?>(null) }
    var retryNonce by remember(item.id) { mutableIntStateOf(0) }
    var renderedBitmap by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    var isRenderingPage by remember(item.id) { mutableStateOf(true) }

    val pageCount = (pdfHandle?.pageCount ?: 0).takeIf { it > 0 } ?: item.pdfPages.size.coerceAtLeast(1)
    val safePageIndex = item.pdfPageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))

    val verticalScroll = rememberScrollState(initial = item.scrollOffsetPx)
    val horizontalScroll = rememberScrollState()
    var scrollRestored by remember(item.id, safePageIndex) { mutableStateOf(false) }

    LaunchedEffect(item.id, renderedBitmap != null, safePageIndex) {
        if (renderedBitmap == null) return@LaunchedEffect
        if (!scrollRestored) {
            // Wait one frame so Image lays out and verticalScroll attaches maxValue before restoring offset
            withFrameNanos { }
            val saved = item.scrollOffsetPx.coerceAtLeast(0)
            if (saved > 0 && verticalScroll.value != saved) {
                verticalScroll.scrollTo(saved)
            }
            scrollRestored = true
        }
        snapshotFlow { verticalScroll.value }
            .distinctUntilChanged()
            .collect { offset ->
                onUpdateItem { current ->
                    if (current.scrollOffsetPx == offset) current else current.copy(scrollOffsetPx = offset)
                }
            }
    }

    LaunchedEffect(item.id, retryNonce) {
        isRenderingPage = true
        loadError = null
        renderedBitmap = null
        val previous = pdfHandle
        pdfHandle = null
        if (previous != null) {
            withContext(Dispatchers.IO) { previous.closeSafely() }
        }

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val file: File = PdfDemoGenerator.ensureDemoPdfFile(context, item)
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                PdfHandle(pfd, renderer)
            }
        }
        result.onSuccess { handle ->
            pdfHandle = handle
        }.onFailure { err ->
            loadError = err.message ?: "Unable to open PDF document."
            isRenderingPage = false
        }
    }

    DisposableEffect(item.id) {
        onDispose {
            val handleToClose = pdfHandle
            pdfHandle = null
            if (handleToClose != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    handleToClose.closeSafely()
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Zoom & Page Summary Control Strip
        @OptIn(ExperimentalLayoutApi::class)
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            onUpdateItem {
                                it.copy(
                                    pdfPageIndex = (safePageIndex - 1).coerceAtLeast(0),
                                    scrollOffsetPx = 0
                                )
                            }
                        },
                        enabled = safePageIndex > 0,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous page"
                        )
                    }
                    Text(
                        text = "Page ${safePageIndex + 1} / $pageCount",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(
                        onClick = {
                            onUpdateItem {
                                it.copy(
                                    pdfPageIndex = (safePageIndex + 1).coerceAtMost(pageCount - 1),
                                    scrollOffsetPx = 0
                                )
                            }
                        },
                        enabled = safePageIndex < pageCount - 1,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next page"
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1.0f, 1.5f, 2.0f).forEach { scale ->
                        val label = when (scale) {
                            1.0f -> "1×"
                            1.5f -> "1.5×"
                            else -> "2×"
                        }
                        FilterChip(
                            selected = item.pdfZoomScale == scale,
                            onClick = {
                                onUpdateItem { it.copy(pdfZoomScale = scale) }
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)

        if (loadError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "PDF Preview Unavailable",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = loadError ?: "Unknown PDF rendering error.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { retryNonce++ }) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry")
                            }
                            if (item.sourceReference.startsWith("http")) {
                                Button(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(item.sourceReference))
                                            )
                                        }
                                    }
                                ) {
                                    Text("Open Externally")
                                }
                            }
                        }
                    }
                }
            }
            return
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(320f)
            val handle = pdfHandle

            LaunchedEffect(handle, safePageIndex, item.pdfZoomScale, viewportWidthPx) {
                if (handle == null) return@LaunchedEffect
                isRenderingPage = true
                val bitmapResult = withContext(Dispatchers.IO) {
                    runCatching {
                        handle.renderPage(safePageIndex, viewportWidthPx, item.pdfZoomScale)
                    }
                }
                bitmapResult.onSuccess { bmp ->
                    if (bmp != null) {
                        renderedBitmap = bmp
                    }
                    isRenderingPage = false
                }.onFailure { err ->
                    loadError = err.message ?: "Failed to render PDF page."
                    isRenderingPage = false
                }
            }

            val bmp = renderedBitmap
            if (bmp != null) {
                val displayWidthDp = with(density) { (bmp.width / density.density).dp }
                val scrollMod = Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScroll)
                    .then(
                        if (item.pdfZoomScale > 1.0f) {
                            Modifier.horizontalScroll(horizontalScroll)
                        } else {
                            Modifier
                        }
                    )
                Box(
                    modifier = scrollMod.padding(12.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        shadowElevation = 2.dp,
                        color = Color.White
                    ) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "${item.title}, page ${safePageIndex + 1} of $pageCount",
                            contentScale = if (item.pdfZoomScale > 1.0f) ContentScale.None else ContentScale.FillWidth,
                            modifier = if (item.pdfZoomScale > 1.0f) {
                                Modifier.width(displayWidthDp)
                            } else {
                                Modifier.fillMaxWidth()
                            }
                        )
                    }
                }
            } else if (isRenderingPage) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}
