package com.niku.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.niku.app.state.AppTab
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.DemoReminderPreviewDialog
import com.niku.app.ui.components.PhaseCViewerDialog
import com.niku.app.ui.screens.CourseDetailScreen
import com.niku.app.ui.screens.CoursesScreen
import com.niku.app.ui.screens.HomeScreen
import com.niku.app.ui.screens.PlannerScreen
import com.niku.app.ui.screens.SettingsScreen
import com.niku.app.ui.screens.TaskDetailScreen
import com.niku.app.ui.screens.UpdatesScreen
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.NikuTheme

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

        BackHandler(
            enabled = state.viewerManager.activeViewer != null ||
                activeTask != null ||
                state.showingCourseInfo ||
                state.activeMoreToolKind != null ||
                activeCourse != null
        ) {
            when {
                state.viewerManager.activeViewer != null -> state.viewerManager.minimizeActive()
                activeTask != null -> state.closeTaskDetail()
                state.showingCourseInfo -> state.closeCourseInfo()
                state.activeMoreToolKind != null -> state.closeMoreTool()
                activeCourse != null -> state.closeCourse()
            }
        }

        if (activeTask != null) {
            TaskDetailScreen(
                task = activeTask,
                state = state,
                onBack = { state.closeTaskDetail() }
            )
        } else {
            val unreadCount = state.unreadNotificationCount()
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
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

        val preview = state.activeReminderPreview
        if (preview != null) {
            DemoReminderPreviewDialog(
                preview = preview,
                onDismiss = { state.dismissReminderPreview() }
            )
        }

        val activeViewer = state.viewerManager.activeViewer
        if (activeViewer != null) {
            PhaseCViewerDialog(
                viewer = activeViewer,
                state = state
            )
        }
    }
}
