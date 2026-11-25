package com.niku.app.ui.viewers

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.niku.app.model.ViewerItem
import com.niku.app.search.PdfBoxTextExtractor
import com.niku.app.search.PdfPageHighlightMatch
import com.niku.app.search.PdfSearchIndexCoordinator
import com.niku.app.search.PdfTextExtractionStatus
import com.niku.app.search.PdfTextExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

// Evict cached references, not Bitmap.recycle(): a LazyColumn item may still
// display an evicted bitmap until its next composition. Recycling here would
// invalidate the pixels currently owned by Compose.
internal class BoundedPdfPageCache(val maxPages: Int = 4) {
    private val pages = mutableStateMapOf<Int, ImageBitmap>()
    private val recency = mutableListOf<Int>()

    operator fun get(index: Int): ImageBitmap? = synchronized(this) {
        val image = pages[index] ?: return null
        recency.remove(index)
        recency.add(index)
        return image
    }

    fun put(index: Int, image: ImageBitmap) = synchronized(this) {
        pages[index] = image
        recency.remove(index)
        recency.add(index)
        while (recency.size > maxPages) {
            val oldest = recency.removeAt(0)
            pages.remove(oldest)
        }
    }

    fun contains(index: Int): Boolean = synchronized(this) {
        pages.containsKey(index)
    }

    fun cachedPages(): List<Int> = synchronized(this) {
        recency.toList()
    }

    fun clear() = synchronized(this) {
        pages.clear()
        recency.clear()
    }

    val size: Int
        get() = synchronized(this) { pages.size }
}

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

    fun renderPage(pageIndex: Int, viewportWidthPx: Float): ImageBitmap? = synchronized(lock) {
        if (closed) return null
        val total = renderer.pageCount
        if (total <= 0) return null
        val index = pageIndex.coerceIn(0, total - 1)
        val page = renderer.openPage(index)
        return try {
            val targetW = viewportWidthPx.roundToInt().coerceIn(320, 2048)
            val aspectRatio = page.height.toFloat() / page.width.toFloat().coerceAtLeast(0.1f)
            val targetH = (targetW * aspectRatio).roundToInt().coerceIn(320, 3200)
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PdfViewerContent(
    item: ViewerItem,
    onUpdateItem: ((ViewerItem) -> ViewerItem) -> Unit,
    pdfIndexCoordinator: PdfSearchIndexCoordinator? = null,
    onPdfCached: (String, File, PdfTextExtractor) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    var pdfHandle by remember(item.id) { mutableStateOf<PdfHandle?>(null) }
    var loadError by remember(item.id) { mutableStateOf<String?>(null) }
    var retryNonce by remember(item.id) { mutableIntStateOf(0) }
    var isInitialLoading by remember(item.id) { mutableStateOf(true) }
    var searchMatches by remember(item.id) { mutableStateOf<List<PdfPageHighlightMatch>>(emptyList()) }
    var activeMatchIdx by remember(item.id) { mutableIntStateOf(0) }
    var extractionStatus by remember(item.id) { mutableStateOf(PdfTextExtractionStatus.READY) }

    val pageCount = (pdfHandle?.pageCount ?: 0).takeIf { it > 0 } ?: item.pdfPages.size.coerceAtLeast(1)
    val initialPage = item.pdfPageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))

    val lazyListState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialPage,
        initialFirstVisibleItemScrollOffset = item.scrollOffsetPx.coerceAtLeast(0)
    )

    // Preserve reading position on continuous vertical scrolling / minimize / restore
    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.firstVisibleItemIndex to lazyListState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (page, offset) ->
                onUpdateItem { current ->
                    if (current.pdfPageIndex == page && current.scrollOffsetPx == offset) current
                    else current.copy(pdfPageIndex = page, scrollOffsetPx = offset)
                }
            }
    }

    // Load PDF file & ensure text coordinates are indexed
    LaunchedEffect(item.id, retryNonce) {
        isInitialLoading = true
        loadError = null
        val previous = pdfHandle
        pdfHandle = null
        if (previous != null) {
            withContext(Dispatchers.IO) { previous.closeSafely() }
        }

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val file: File = PdfDemoGenerator.ensureDemoPdfFile(context, item)
                val extractor = PdfBoxTextExtractor(context)
                onPdfCached(item.id, file, extractor)
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                PdfHandle(pfd, renderer) to extractor
            }
        }
        result.onSuccess { (handle, _) ->
            pdfHandle = handle
            isInitialLoading = false
        }.onFailure { err ->
            loadError = err.message ?: "Unable to open PDF document."
            isInitialLoading = false
        }
    }

    // Recompute visual matches & jump to target page + match #1 when opened from Search
    LaunchedEffect(item.id, item.pdfSearchQuery, item.pdfSearchJumpTrigger, isInitialLoading) {
        val activeQuery = item.pdfSearchQuery?.trim().orEmpty()
        if (activeQuery.isEmpty() || isInitialLoading) {
            searchMatches = emptyList()
            activeMatchIdx = 0
            return@LaunchedEffect
        }
        val entry = pdfIndexCoordinator?.getEntry(item.id)
        if (entry != null) {
            extractionStatus = entry.status
            val matches = PdfSearchIndexCoordinator.findVisualMatches(entry.pages, activeQuery)
            searchMatches = matches
            val targetIdx = matches.indexOfFirst { it.pageIndex == item.pdfPageIndex }.takeIf { it >= 0 } ?: 0
            activeMatchIdx = targetIdx
            val targetPage = matches.getOrNull(targetIdx)?.pageIndex ?: item.pdfPageIndex
            if (targetPage in 0 until pageCount) {
                lazyListState.scrollToItem(targetPage)
            }
        } else {
            searchMatches = emptyList()
            if (item.pdfPageIndex in 0 until pageCount) {
                lazyListState.scrollToItem(item.pdfPageIndex)
            }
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

    var isToolbarVisible by remember { mutableStateOf(true) }
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -12f) {
                    isToolbarVisible = false
                } else if (available.y > 12f) {
                    isToolbarVisible = true
                }
                return Offset.Zero
            }
        }
    }

    // Page bitmap cache
    val pageBitmapCache = remember(pdfHandle) { BoundedPdfPageCache(maxPages = 4) }

    Column(modifier = modifier.fillMaxSize()) {
        // Compact top toolbar hiding on scroll down and revealing on scroll up / tap
        AnimatedVisibility(
            visible = isToolbarVisible,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + shrinkVertically() + fadeOut()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Page ${lazyListState.firstVisibleItemIndex + 1} of $pageCount",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        if (!item.pdfSearchQuery.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val statusLabel = when {
                        extractionStatus == PdfTextExtractionStatus.ENCRYPTED -> "Encrypted PDF — text unavailable"
                        extractionStatus == PdfTextExtractionStatus.NO_EXTRACTABLE_TEXT -> "No searchable text"
                        searchMatches.isEmpty() -> "No matches for \"${item.pdfSearchQuery}\""
                        else -> "\"${item.pdfSearchQuery}\" • ${activeMatchIdx + 1} / ${searchMatches.size}"
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (searchMatches.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val next = if (activeMatchIdx <= 0) searchMatches.lastIndex else activeMatchIdx - 1
                                activeMatchIdx = next
                                val targetPage = searchMatches[next].pageIndex
                                coroutineScope.launch {
                                    lazyListState.animateScrollToItem(targetPage)
                                }
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous match"
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = (activeMatchIdx + 1) % searchMatches.size
                                activeMatchIdx = next
                                val targetPage = searchMatches[next].pageIndex
                                coroutineScope.launch {
                                    lazyListState.animateScrollToItem(targetPage)
                                }
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next match"
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            onUpdateItem { it.copy(pdfSearchQuery = null, pdfSearchJumpTrigger = 0) }
                        }
                    ) {
                        Text("Clear")
                    }
                }
            }
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }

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

        if (isInitialLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
        ) {
            val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(320f)
            val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(320f)
            val handle = pdfHandle

            // Pinch-to-zoom / panning support
            var zoomScale by remember { mutableFloatStateOf(1f) }
            var panOffset by remember { mutableStateOf(Offset.Zero) }

            val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
                val nextScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
                zoomScale = nextScale
                if (nextScale > 1.05f) {
                    val maxPanX = (viewportWidthPx * (nextScale - 1f)) / 2f
                    val maxPanY = (viewportHeightPx * (nextScale - 1f)) / 2f
                    panOffset = Offset(
                        x = (panOffset.x + panChange.x * nextScale).coerceIn(-maxPanX, maxPanX),
                        y = (panOffset.y + panChange.y * nextScale).coerceIn(-maxPanY, maxPanY)
                    )
                } else {
                    panOffset = Offset.Zero
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { isToolbarVisible = !isToolbarVisible },
                            onDoubleTap = {
                                if (zoomScale > 1.2f) {
                                    zoomScale = 1f
                                    panOffset = Offset.Zero
                                } else {
                                    zoomScale = 2f
                                }
                            }
                        )
                    }
                    .transformable(
                        state = transformableState,
                        canPan = { zoomScale > 1.05f }
                    )
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
            ) {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(nestedScrollConnection),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    items(pageCount, key = { it }) { pageIndex ->
                        val pageMatches = searchMatches.filter { it.pageIndex == pageIndex }
                        val focusedMatch = searchMatches.getOrNull(activeMatchIdx)?.takeIf { it.pageIndex == pageIndex }
                        ContinuousPdfPage(
                            handle = handle,
                            pageIndex = pageIndex,
                            pageCount = pageCount,
                            viewportWidthPx = viewportWidthPx,
                            cache = pageBitmapCache,
                            density = density,
                            pageMatches = pageMatches,
                            focusedMatch = focusedMatch
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinuousPdfPage(
    handle: PdfHandle?,
    pageIndex: Int,
    pageCount: Int,
    viewportWidthPx: Float,
    cache: BoundedPdfPageCache,
    density: Density,
    pageMatches: List<PdfPageHighlightMatch> = emptyList(),
    focusedMatch: PdfPageHighlightMatch? = null
) {
    var pageBitmap by remember(handle, pageIndex) { mutableStateOf(cache[pageIndex]) }
    var isLoading by remember(handle, pageIndex) { mutableStateOf(pageBitmap == null) }

    LaunchedEffect(handle, pageIndex, viewportWidthPx) {
        if (pageBitmap != null || handle == null) return@LaunchedEffect
        isLoading = true
        val result = withContext(Dispatchers.IO) {
            runCatching { handle.renderPage(pageIndex, viewportWidthPx) }
        }
        val bmp = result.getOrNull()
        if (bmp != null) {
            cache.put(pageIndex, bmp)
            pageBitmap = bmp
        }
        isLoading = false
    }

    val bmp = pageBitmap
    Surface(
        shape = RoundedCornerShape(8.dp),
        shadowElevation = 2.dp,
        color = Color.White,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
    ) {
        if (bmp != null) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Image(
                    bitmap = bmp,
                    contentDescription = "Page ${pageIndex + 1} of $pageCount",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth()
                )
                if (pageMatches.isNotEmpty()) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        for (match in pageMatches) {
                            val isFocused = focusedMatch != null && focusedMatch.matchIndex == match.matchIndex
                            val fill = if (isFocused) Color(0x88F59E0B) else Color(0x55FACC15)
                            val stroke = if (isFocused) Color(0xFFD97706) else Color.Transparent
                            for (box in match.boxes) {
                                val x = (box.left * size.width).coerceIn(0f, size.width)
                                val y = (box.top * size.height).coerceIn(0f, size.height)
                                val w = ((box.right - box.left) * size.width).coerceAtLeast(4f)
                                val h = ((box.bottom - box.top) * size.height).coerceAtLeast(4f)
                                drawRect(
                                    color = fill,
                                    topLeft = Offset(x, y),
                                    size = Size(w, h)
                                )
                                if (isFocused) {
                                    drawRect(
                                        color = stroke,
                                        topLeft = Offset(x, y),
                                        size = Size(w, h),
                                        style = Stroke(width = 2.5f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.707f) // Standard document page aspect ratio (~1.414 height/width)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.dp
                    )
                }
            }
        }
    }
}
