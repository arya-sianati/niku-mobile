package com.niku.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.niku.app.state.AppTab
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.DemoReminderPreviewDialog
import com.niku.app.ui.screens.CourseDetailScreen
import com.niku.app.ui.screens.CoursesScreen
import com.niku.app.ui.screens.HomeScreen
import com.niku.app.ui.screens.PlannerScreen
import com.niku.app.ui.screens.SettingsScreen
import com.niku.app.ui.screens.TaskDetailScreen
import com.niku.app.ui.screens.UpdatesScreen
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.NikuTheme
import com.niku.app.ui.viewers.CloseActiveQuizConfirmDialog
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

        LaunchedEffect(minimizedSessions.size) {
            if (minimizedSessions.isEmpty()) {
                showViewerSwitcher = false
            }
        }

        BackHandler(
            enabled = activeViewer != null ||
                activeTask != null ||
                activeCourse != null
        ) {
            when {
                activeViewer != null -> {
                    if (activeViewer.requiresLockDownBrowser) {
                        state.viewerManager.requestClose(activeViewer.id)
                    } else {
                        state.viewerManager.minimizeActive()
                    }
                }
                activeTask != null -> state.closeTaskDetail()
                activeCourse != null -> state.navigateCourseBack()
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
                                minimizedSessions.firstOrNull()?.let { state.viewerManager.restore(it.id) }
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
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!hideBottomNav || (activeViewer == null && minimizedSessions.isNotEmpty())) {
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
                                if (activeViewer == null && minimizedSessions.isNotEmpty()) {
                                    MinimizedViewerBar(
                                        sessions = minimizedSessions,
                                        onRestoreTop = {
                                            minimizedSessions.firstOrNull()?.let {
                                                state.viewerManager.restore(it.id)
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

            if (activeViewer != null) {
                ViewerOverlay(
                    viewer = activeViewer,
                    state = state
                )
            }
        }

        val preview = state.activeReminderPreview
        if (preview != null) {
            DemoReminderPreviewDialog(
                preview = preview,
                onDismiss = { state.dismissReminderPreview() }
            )
        }

        if (showViewerSwitcher && minimizedSessions.isNotEmpty()) {
            MinimizedViewerSwitcherSheet(
                sessions = minimizedSessions,
                onRestore = { id ->
                    showViewerSwitcher = false
                    state.viewerManager.restore(id)
                },
                onRequestClose = { id ->
                    state.viewerManager.requestClose(id)
                },
                onDismiss = { showViewerSwitcher = false }
            )
        }

        val pendingClose = state.viewerManager.pendingCloseConfirmationSession
        if (pendingClose != null) {
            CloseActiveQuizConfirmDialog(
                session = pendingClose,
                onConfirmClose = { state.viewerManager.confirmClosePending() },
                onKeepOpen = { state.viewerManager.dismissClosePending() }
            )
        }
    }
}
