package com.niku.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.model.CourseColorToken
import com.niku.app.model.DiscussionDraft
import com.niku.app.state.AppTab
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.DemoReminderPreviewDialog
import com.niku.app.ui.components.ExternalEventDetailSheet
import com.niku.app.ui.screens.CourseDetailScreen
import com.niku.app.ui.screens.CoursesScreen
import com.niku.app.ui.screens.HomeScreen
import com.niku.app.ui.screens.PlannerScreen
import com.niku.app.ui.screens.SearchScreen
import com.niku.app.ui.screens.SettingsScreen
import com.niku.app.ui.screens.TaskDetailScreen
import com.niku.app.ui.screens.UpdatesScreen
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.NikuTheme
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import com.niku.app.model.ViewerKind
import com.niku.app.ui.viewers.CloseActiveQuizConfirmDialog
import com.niku.app.ui.viewers.DiscardDraftConfirmDialog
import com.niku.app.ui.viewers.MinimizedViewerBar
import com.niku.app.ui.viewers.MinimizedViewerSwitcherSheet
import com.niku.app.ui.viewers.ViewerOverlay

@Composable
fun NikuApp(
    state: NikuStateHolder,
    reducedMotion: Boolean = false
) {
    NikuTheme(
        appearanceMode = state.persisted.appearanceMode,
        reducedMotion = reducedMotion
    ) {
        val snackbarHostState = remember { SnackbarHostState() }
        val statusMessage = state.statusBannerMessage
        LaunchedEffect(statusMessage) {
            if (statusMessage != null) {
                snackbarHostState.showSnackbar(statusMessage)
                state.clearStatusBanner()
            }
        }

        val activeTask = state.taskById(state.activeTaskId)
        val activeCourse = if (state.selectedTab == AppTab.COURSES) {
            state.courseById(state.selectedCourseId)
        } else {
            null
        }
        val activeViewer = state.viewerManager.activeViewer
        val minimizedSessions = state.viewerManager.minimizedSessions
        var showViewerSwitcher by remember { mutableStateOf(false) }
        var prevActiveViewerId by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(activeViewer?.id) {
            val currentId = activeViewer?.id
            if (prevActiveViewerId != null && currentId == null && state.searchReturnContext?.launchedViewerId == prevActiveViewerId) {
                state.notifySearchViewerDismissed(prevActiveViewerId)
            }
            prevActiveViewerId = currentId
        }

        LaunchedEffect(minimizedSessions.size) {
            if (minimizedSessions.isEmpty()) {
                showViewerSwitcher = false
            }
        }

        BackHandler(
            enabled = activeViewer != null ||
                state.activeExternalEvent != null ||
                activeTask != null ||
                activeCourse != null ||
                state.activeSettingsDestination != null ||
                state.searchSession.isOpen
        ) {
            when {
                activeViewer != null -> {
                    if (activeViewer.requiresLockDownBrowser) {
                        state.viewerManager.requestClose(activeViewer.id)
                    } else {
                        state.viewerManager.minimizeActive()
                    }
                }
                state.activeExternalEvent != null -> state.dismissExternalEvent()
                activeTask != null -> state.closeTaskDetail()
                activeCourse != null -> state.navigateCourseBack()
                state.activeSettingsDestination != null -> state.closeSettingsDestination()
                state.searchSession.isOpen -> state.closeSearch()
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            if (activeTask != null) {
                val hasMinimizedBar = activeViewer == null && minimizedSessions.isNotEmpty()
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        TaskDetailScreen(
                            task = activeTask,
                            state = state,
                            hasMinimizedBar = hasMinimizedBar,
                            onBack = { state.closeTaskDetail() }
                        )
                    }
                    if (hasMinimizedBar) {
                        MinimizedViewerBar(
                            sessions = minimizedSessions,
                            onRestoreTop = {
                                minimizedSessions.firstOrNull()?.let { top ->
                                    if (top.kind == ViewerKind.DISCUSSION_DRAFT) {
                                        state.closeTaskDetail()
                                        state.restoreDiscussionViewerSession(top)
                                    } else {
                                        state.viewerManager.restore(top.id)
                                    }
                                }
                            },
                            onOpenSwitcher = { showViewerSwitcher = true },
                            onRequestCloseTop = {
                                minimizedSessions.firstOrNull()?.let { state.viewerManager.requestClose(it.id) }
                            },
                            modifier = Modifier
                                .windowInsetsPadding(
                                    WindowInsets.navigationBars.only(
                                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                                    )
                                )
                                .windowInsetsPadding(
                                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                                )
                        )
                    }
                }
            } else {
                val unreadCount = state.unreadNotificationCount()
                val hideBottomNav = state.activeDiscussionThreadId != null
                val hasBottomDock = activeViewer == null && minimizedSessions.isNotEmpty()
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!hideBottomNav || hasBottomDock) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .windowInsetsPadding(
                                        WindowInsets.navigationBars.only(
                                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                                        )
                                    )
                                    .windowInsetsPadding(
                                        WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                                    )
                            ) {
                                // Dock is placed strictly ABOVE the NavigationBar
                                AnimatedVisibility(
                                    visible = hasBottomDock,
                                    enter = if (reducedMotion) fadeIn() else (fadeIn() + slideInVertically { it / 2 }),
                                    exit = if (reducedMotion) fadeOut() else (fadeOut() + slideOutVertically { it / 2 })
                                ) {
                                    MinimizedViewerBar(
                                            sessions = minimizedSessions,
                                            onRestoreTop = {
                                                minimizedSessions.firstOrNull()?.let { top ->
                                                    if (top.kind == ViewerKind.DISCUSSION_DRAFT) {
                                                        state.restoreDiscussionViewerSession(top)
                                                    } else {
                                                        state.viewerManager.restore(top.id)
                                                    }
                                                }
                                            },
                                            onOpenSwitcher = { showViewerSwitcher = true },
                                            onRequestCloseTop = {
                                                minimizedSessions.firstOrNull()?.let {
                                                    state.viewerManager.requestClose(it.id)
                                                }
                                            }
                                        )
                                }

                                if (!hideBottomNav) {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        windowInsets = WindowInsets(0, 0, 0, 0)
                                    ) {
                                        AppTab.entries.forEach { tab ->
                                            val selected = state.selectedTab == tab
                                            val iconVector = when (tab) {
                                                AppTab.HOME -> Icons.Filled.Home
                                                AppTab.COURSES -> NikuIcons.Book
                                                AppTab.PLANNER -> Icons.Filled.DateRange
                                                AppTab.UPDATES -> Icons.Filled.Notifications
                                                AppTab.SETTINGS -> Icons.Filled.Settings
                                            }
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = {
                                                    if (tab == AppTab.COURSES && selected && state.selectedCourseId != null) {
                                                        state.closeCourse()
                                                    } else {
                                                        state.selectTab(tab)
                                                    }
                                                },
                                                icon = {
                                                    if (tab == AppTab.UPDATES && unreadCount > 0) {
                                                        BadgedBox(
                                                            badge = {
                                                                Badge {
                                                                    Text(
                                                                        text = if (unreadCount > 99) "99+" else unreadCount.toString()
                                                                    )
                                                                }
                                                            }
                                                        ) {
                                                            Icon(
                                                                imageVector = iconVector,
                                                                contentDescription = "${tab.label}, $unreadCount unread"
                                                            )
                                                        }
                                                    } else {
                                                        Icon(
                                                            imageVector = iconVector,
                                                            contentDescription = tab.label
                                                        )
                                                    }
                                                },
                                                label = { Text(tab.label, maxLines = 1) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (state.selectedTab) {
                            AppTab.HOME -> HomeScreen(state = state)
                            AppTab.COURSES -> {
                                val selectedCourse = state.courseById(state.selectedCourseId)
                                if (selectedCourse != null) {
                                    CourseDetailScreen(course = selectedCourse, state = state)
                                } else {
                                    CoursesScreen(state = state)
                                }
                            }
                            AppTab.PLANNER -> PlannerScreen(state = state)
                            AppTab.UPDATES -> UpdatesScreen(state = state)
                            AppTab.SETTINGS -> SettingsScreen(state = state)
                        }
                    }
                }
            }

            // Full-Screen Search Overlay: sits ABOVE tabs/dock, BELOW pushed Task/Course/Viewer/Event overlays
            if (state.searchSession.isOpen && activeTask == null && activeCourse == null) {
                SearchScreen(state = state)
            }

            AnimatedVisibility(
                visible = activeViewer != null,
                enter = if (reducedMotion) {
                    fadeIn()
                } else {
                    slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + fadeIn()
                },
                exit = if (reducedMotion) {
                    fadeOut()
                } else {
                    slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + fadeOut()
                }
            ) {
                if (activeViewer != null) {
                    ViewerOverlay(
                        viewer = activeViewer,
                        state = state
                    )
                }
            }
        }

        val preview = state.activeReminderPreview
        if (preview != null) {
            DemoReminderPreviewDialog(
                preview = preview,
                onDismiss = { state.dismissReminderPreview() }
            )
        }

        val extEvent = state.activeExternalEvent
        if (extEvent != null) {
            ExternalEventDetailSheet(
                event = extEvent,
                timeZone = state.timeZone,
                onDismiss = { state.dismissExternalEvent() }
            )
        }

        if (showViewerSwitcher && minimizedSessions.isNotEmpty()) {
            MinimizedViewerSwitcherSheet(
                sessions = minimizedSessions,
                onRestore = { id ->
                    showViewerSwitcher = false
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
                onDismiss = { showViewerSwitcher = false }
            )
        }

        val pendingClose = state.viewerManager.pendingCloseConfirmationSession
        if (pendingClose != null) {
            if (pendingClose.kind == ViewerKind.DISCUSSION_DRAFT) {
                DiscardDraftConfirmDialog(
                    session = pendingClose,
                    onConfirmDiscard = {
                        state.discardDiscussionDraft(pendingClose.id)
                    },
                    onKeepEditing = {
                        state.viewerManager.dismissClosePending()
                    }
                )
            } else {
                CloseActiveQuizConfirmDialog(
                    session = pendingClose,
                    onConfirmClose = { state.viewerManager.confirmClosePending() },
                    onKeepOpen = { state.viewerManager.dismissClosePending() }
                )
            }
        }
    }
}

/**
 * Telegram-style dock entry below the 5 main tabs for unsent discussion drafts.
 * Tapping restores the exact discussion thread & reply target.
 * Dismissing prompts a confirmation dialog so drafts are never lost accidentally.
 */
@Composable
private fun DiscussionDraftsDock(
    drafts: List<DiscussionDraft>,
    state: NikuStateHolder,
    modifier: Modifier = Modifier
) {
    var draftToDiscard by remember { mutableStateOf<DiscussionDraft?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        drafts.forEach { draft ->
            val course = state.courseById(draft.courseId)
            val courseCode = course?.code ?: draft.courseId.uppercase()
            val colorToken = course?.defaultColorToken ?: CourseColorToken.COBALT
            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
            val accentInk = colorToken.accessibleInk(isDark)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { state.restoreDiscussionDraft(draft) },
                color = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colorToken.softTint(isDark),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = NikuIcons.Chat,
                                    contentDescription = null,
                                    tint = accentInk,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reply draft - $courseCode",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val snippet = if (draft.replyTargetAuthor != null) {
                                "To ${draft.replyTargetAuthor}: ${draft.text.trim().replace("\n", " ")}"
                            } else {
                                draft.text.trim().replace("\n", " ")
                            }
                            Text(
                                text = snippet,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { draftToDiscard = draft },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Discard draft for $courseCode",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (draftToDiscard != null) {
        val targetDraft = draftToDiscard!!
        val course = state.courseById(targetDraft.courseId)
        val courseCode = course?.code ?: targetDraft.courseId.uppercase()

        AlertDialog(
            onDismissRequest = { draftToDiscard = null },
            title = { Text("Discard Draft?") },
            text = {
                Text("Are you sure you want to discard your unsent reply draft for $courseCode? Your text will be lost.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.discardDiscussionDraft(targetDraft.key)
                        draftToDiscard = null
                    }
                ) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { draftToDiscard = null }) {
                    Text("Keep Editing")
                }
            }
        )
    }
}
