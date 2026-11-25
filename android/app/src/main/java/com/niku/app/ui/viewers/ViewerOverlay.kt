package com.niku.app.ui.viewers

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.LocalReducedMotion
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import kotlin.math.roundToInt

@Composable
fun ViewerOverlay(
    viewer: ViewerItem,
    state: NikuStateHolder,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val reducedMotion = LocalReducedMotion.current

    var dragOffsetPx by remember(viewer.id) { mutableFloatStateOf(0f) }
    val animatedOffsetY by animateIntAsState(
        targetValue = dragOffsetPx.roundToInt(),
        label = "viewerSwipeOffset"
    )
    var isChromeVisible by remember(viewer.id) { mutableStateOf(true) }
    var showOverflowMenu by remember(viewer.id) { mutableStateOf(false) }
    var showPdfFindBar by remember(viewer.id) { mutableStateOf(false) }
    var showSessionSwitcher by remember(viewer.id) { mutableStateOf(false) }

    // Never hide LockDown exam controls
    val effectiveChromeVisible = viewer.requiresLockDownBrowser || isChromeVisible
    val sessions = state.viewerManager.sessions

    fun shareViewerItem() {
        val shareBody = buildString {
            append(viewer.title)
            if (viewer.subtitle.isNotBlank()) {
                append(" — ")
                append(viewer.subtitle)
            }
            if (viewer.sourceReference.isNotBlank()) {
                append("\n")
                append(viewer.sourceReference)
            }
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, viewer.title)
            putExtra(Intent.EXTRA_TEXT, shareBody)
        }
        runCatching {
            context.startActivity(Intent.createChooser(sendIntent, "Share ${viewer.title}"))
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .offset {
                IntOffset(0, if (reducedMotion) dragOffsetPx.roundToInt() else animatedOffsetY)
            },
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        ) {
            // Content-First Edge-to-Edge Viewer Body
            val updater: ((ViewerItem) -> ViewerItem) -> Unit = { transform ->
                state.viewerManager.updateSession(viewer.id, transform)
            }
            when (viewer.kind) {
                ViewerKind.PDF -> PdfViewerContent(
                    item = viewer,
                    onUpdateItem = updater,
                    pdfIndexCoordinator = state.pdfSearchIndexCoordinator,
                    onPdfCached = { docId, file, extractor ->
                        state.onPdfFileCached(docId, file, extractor)
                    },
                    isChromeVisible = effectiveChromeVisible,
                    onToggleChrome = { isChromeVisible = !isChromeVisible },
                    onChromeScrollVisibility = { visible -> isChromeVisible = visible },
                    showFindBar = showPdfFindBar,
                    onDismissFindBar = { showPdfFindBar = false },
                    modifier = Modifier.fillMaxSize()
                )
                ViewerKind.DOCUMENT -> DocumentViewerContent(
                    item = viewer,
                    onUpdateItem = updater,
                    modifier = Modifier.fillMaxSize()
                )
                ViewerKind.VIDEO -> VideoViewerContent(
                    item = viewer,
                    onUpdateItem = updater,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 76.dp, bottom = 72.dp)
                )
                ViewerKind.WEB -> WebViewerContent(
                    item = viewer,
                    isDark = isDark,
                    onUpdateItem = updater,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 76.dp, bottom = if (viewer.requiresLockDownBrowser) 0.dp else 72.dp)
                )
                ViewerKind.DISCUSSION_DRAFT -> {
                    LaunchedEffect(viewer.id) {
                        state.restoreDiscussionViewerSession(viewer)
                    }
                }
            }

            // Animated Overlay M3 TopAppBar-style Header
            val dragModifier = if (!viewer.requiresLockDownBrowser) {
                Modifier.pointerInput(viewer.id) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffsetPx >= dismissThresholdPx) {
                                state.viewerManager.minimizeActive()
                            }
                            dragOffsetPx = 0f
                        },
                        onDragCancel = { dragOffsetPx = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            dragOffsetPx = (dragOffsetPx + dragAmount).coerceAtLeast(0f)
                        }
                    )
                }
            } else {
                Modifier
            }

            AnimatedVisibility(
                visible = effectiveChromeVisible,
                enter = if (reducedMotion) fadeIn() else (fadeIn() + slideInVertically { -it }),
                exit = if (reducedMotion) fadeOut() else (fadeOut() + slideOutVertically { -it }),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    tonalElevation = 3.dp,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(dragModifier)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                    ) {
                        if (!viewer.requiresLockDownBrowser) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(36.dp)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = viewer.courseColorToken.softTint(isDark)
                            ) {
                                Icon(
                                    imageVector = viewerKindIcon(viewer.kind),
                                    contentDescription = viewer.kind.label,
                                    tint = viewer.courseColorToken.accessibleInk(isDark),
                                    modifier = Modifier
                                        .padding(7.dp)
                                        .size(18.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = viewer.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${viewer.kind.label} • ${viewer.subtitle}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (!viewer.requiresLockDownBrowser) {
                                IconButton(onClick = { state.viewerManager.minimizeActive() }) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = "Minimize viewer to bar"
                                    )
                                }

                                Box {
                                    IconButton(onClick = { showOverflowMenu = true }) {
                                        Icon(
                                            imageVector = NikuIcons.MoreVert,
                                            contentDescription = "Viewer options"
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Share") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = NikuIcons.Share,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                shareViewerItem()
                                            }
                                        )
                                        if (viewer.kind == ViewerKind.PDF) {
                                            DropdownMenuItem(
                                                text = { Text("Find in PDF") },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Filled.Search,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showPdfFindBar = true
                                                }
                                            )
                                        }
                                        if (viewer.kind == ViewerKind.WEB) {
                                            DropdownMenuItem(
                                                text = { Text("Back") },
                                                enabled = viewer.webCanGoBack,
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    WebViewPool.goBack(viewer.id)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Forward") },
                                                enabled = viewer.webCanGoForward,
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    WebViewPool.goForward(viewer.id)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Reload") },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Filled.Refresh,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    WebViewPool.reloadSession(viewer.id)
                                                }
                                            )
                                        }
                                        if (sessions.size > 1) {
                                            DropdownMenuItem(
                                                text = { Text("Switch Session (${sessions.size})") },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = NikuIcons.Layers,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showSessionSwitcher = true
                                                }
                                            )
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("Close") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                state.viewerManager.requestClose(viewer.id)
                                            }
                                        )
                                    }
                                }
                            }

                            IconButton(onClick = { state.viewerManager.requestClose(viewer.id) }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close viewer"
                                )
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }

            // Floating M3 Bottom Action Bar (hidden on LockDown exams or when reading chrome is hidden)
            AnimatedVisibility(
                visible = effectiveChromeVisible && !viewer.requiresLockDownBrowser,
                enter = if (reducedMotion) fadeIn() else (fadeIn() + slideInVertically { it }),
                exit = if (reducedMotion) fadeOut() else (fadeOut() + slideOutVertically { it }),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    tonalElevation = 3.dp,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = { shareViewerItem() }) {
                            Icon(
                                imageVector = NikuIcons.Share,
                                contentDescription = "Share ${viewer.title}",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (viewer.kind == ViewerKind.PDF) {
                            IconButton(onClick = { showPdfFindBar = true }) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = "Find in PDF",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (viewer.kind == ViewerKind.WEB) {
                            IconButton(
                                onClick = { WebViewPool.goBack(viewer.id) },
                                enabled = viewer.webCanGoBack
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Web Back",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { WebViewPool.goForward(viewer.id) },
                                enabled = viewer.webCanGoForward
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Web Forward",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { WebViewPool.reloadSession(viewer.id) }) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Reload page",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (sessions.size > 1) {
                            IconButton(onClick = { showSessionSwitcher = true }) {
                                Icon(
                                    imageVector = NikuIcons.Layers,
                                    contentDescription = "Open Viewers (${sessions.size})",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(onClick = { state.viewerManager.minimizeActive() }) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Minimize viewer",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSessionSwitcher && sessions.isNotEmpty()) {
        MinimizedViewerSwitcherSheet(
            sessions = sessions,
            onRestore = { id ->
                showSessionSwitcher = false
                val target = state.viewerManager.sessions.firstOrNull { it.id == id }
                if (target?.kind == ViewerKind.DISCUSSION_DRAFT) {
                    state.restoreDiscussionViewerSession(target)
                } else {
                    state.viewerManager.restore(id)
                }
            },
            onRequestClose = { id ->
                state.viewerManager.requestClose(id)
            },
            onDismiss = { showSessionSwitcher = false }
        )
    }
}

/**
 * Telegram-style Material 3 compact bar docked/floating directly above the NavigationBar.
 */
@Composable
fun MinimizedViewerBar(
    sessions: List<ViewerItem>,
    onRestoreTop: () -> Unit,
    onOpenSwitcher: () -> Unit,
    onRequestCloseTop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val top = sessions.firstOrNull() ?: return
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val accentInk = top.courseColorToken.accessibleInk(isDark)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onRestoreTop)
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                .semantics {
                    contentDescription = "Minimized viewer ${top.title}. Tap to restore."
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = top.courseColorToken.softTint(isDark)
            ) {
                Icon(
                    imageVector = viewerKindIcon(top.kind),
                    contentDescription = "Restore ${top.title}",
                    tint = accentInk,
                    modifier = Modifier
                        .padding(7.dp)
                        .size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = top.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (top.kind == ViewerKind.DISCUSSION_DRAFT && top.subtitle.isNotBlank()) {
                        top.subtitle
                    } else {
                        sessionProgressHint(top)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenSwitcher),
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = NikuIcons.Layers,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (sessions.size > 1) "${sessions.size}" else "Open",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            IconButton(
                onClick = onRequestCloseTop,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close ${top.title}",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MinimizedViewerSwitcherSheet(
    sessions: List<ViewerItem>,
    onRestore: (String) -> Unit,
    onRequestClose: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Open Viewers (${sessions.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close switcher")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sessions, key = { it.id }) { session ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRestore(session.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = session.courseColorToken.softTint(isDark)
                            ) {
                                Icon(
                                    imageVector = viewerKindIcon(session.kind),
                                    contentDescription = null,
                                    tint = session.courseColorToken.accessibleInk(isDark),
                                    modifier = Modifier
                                        .padding(7.dp)
                                        .size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${session.kind.label} • ${sessionProgressHint(session)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (session.hasActiveQuizOrForm) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            IconButton(
                                onClick = { onRequestClose(session.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close ${session.title}",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CloseActiveQuizConfirmDialog(
    session: ViewerItem,
    onConfirmClose: () -> Unit,
    onKeepOpen: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepOpen,
        title = { Text("Close Active Quiz / Form?") },
        text = {
            Text(
                "\"${session.title}\" may contain in-progress demo quiz or web form selections. " +
                    "Minimizing keeps it in memory while using Niku, whereas closing discards the WebView session permanently. " +
                    "Unsaved quiz responses also do not survive app termination or restart."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmClose,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Close Anyway")
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepOpen) {
                Text("Keep Open")
            }
        }
    )
}

@Composable
fun DiscardDraftConfirmDialog(
    session: ViewerItem,
    onConfirmDiscard: () -> Unit,
    onKeepEditing: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = { Text("Discard Draft?") },
        text = {
            Text("Are you sure you want to discard your unsent reply draft for ${session.title}? Your text will be lost.")
        },
        confirmButton = {
            TextButton(
                onClick = onConfirmDiscard
            ) {
                Text("Discard", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepEditing) {
                Text("Keep Editing")
            }
        }
    )
}

private fun viewerKindIcon(kind: ViewerKind): ImageVector = when (kind) {
    ViewerKind.PDF, ViewerKind.DOCUMENT -> NikuIcons.Document
    ViewerKind.VIDEO -> Icons.Filled.PlayArrow
    ViewerKind.WEB -> NikuIcons.Globe
    ViewerKind.DISCUSSION_DRAFT -> NikuIcons.Chat
}

private fun sessionProgressHint(item: ViewerItem): String = when (item.kind) {
    ViewerKind.PDF -> {
        val total = item.pdfPages.size.coerceAtLeast(1)
        "Page ${item.pdfPageIndex + 1} of $total"
    }
    ViewerKind.DOCUMENT -> "Reading notes saved"
    ViewerKind.VIDEO -> {
        val sec = (item.videoPositionMs / 1000).coerceAtLeast(0)
        val min = sec / 60
        val rem = sec % 60
        String.format(java.util.Locale.US, "Paused at %02d:%02d", min, rem)
    }
    ViewerKind.WEB -> if (item.hasActiveQuizOrForm) {
        "Active quiz session (in memory only)"
    } else {
        item.webTitle ?: "Web resource"
    }
    ViewerKind.DISCUSSION_DRAFT -> {
        val snippet = if (item.replyTargetAuthor != null) {
            "To ${item.replyTargetAuthor}: ${item.draftText.trim().replace("\n", " ")}"
        } else {
            item.draftText.trim().replace("\n", " ")
        }
        if (snippet.isNotBlank()) snippet else "Draft in progress"
    }
}
