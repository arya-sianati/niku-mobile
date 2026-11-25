package com.niku.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.data.NikuCacheManager
import com.niku.app.model.AppearanceMode
import com.niku.app.model.CourseColorToken
import com.niku.app.model.NotificationFilterMode
import com.niku.app.model.TodoGrouping
import com.niku.app.search.SearchSettingsDestination
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.DemoBadgeChip
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.ReminderScheduleSheet
import com.niku.app.ui.components.SettingsDivider
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.onSolidColor
import com.niku.app.ui.theme.toColor
import com.niku.app.ui.viewers.WebViewPool
import com.niku.app.util.DateMath

private enum class ActiveTimePickerTarget {
    PREFERRED_REMINDER,
    QUIET_START,
    QUIET_END
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: NikuStateHolder,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profile = state.institution.demoProfile
    val notifSettings = state.persisted.notificationSettings

    var showCourseEditor by remember { mutableStateOf(false) }
    var showReminderSheet by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var activeTimePicker by remember { mutableStateOf<ActiveTimePickerTarget?>(null) }
    var diskCacheBytes by remember {
        mutableLongStateOf(NikuCacheManager.computeLocalCacheBytes(context))
    }
    val listState = rememberLazyListState()

    LaunchedEffect(state.persisted.cacheClearedAtMillis, state.viewerManager.sessions.size) {
        diskCacheBytes = NikuCacheManager.computeLocalCacheBytes(context)
    }

    LaunchedEffect(state.activeSettingsDestination) {
        when (state.activeSettingsDestination) {
            SearchSettingsDestination.APPEARANCE -> listState.animateScrollToItem(3)
            SearchSettingsDestination.COURSE_COLORS -> {
                listState.animateScrollToItem(3)
                showCourseEditor = true
            }
            SearchSettingsDestination.REMINDERS -> {
                listState.animateScrollToItem(5)
                showReminderSheet = true
            }
            SearchSettingsDestination.CLEAR_CACHE -> {
                listState.animateScrollToItem(7)
                showClearCacheConfirm = true
            }
            SearchSettingsDestination.SPOTLIGHT_INDEXING -> listState.animateScrollToItem(8)
            SearchSettingsDestination.DEMO_MODE -> listState.animateScrollToItem(9)
            null -> Unit
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item(key = "settings-header") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.activeSettingsDestination != null) {
                    TextButton(
                        onClick = { state.closeSettingsDestination() },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Back to Search")
                    }
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() }
                )
            }
        }

        // 1. Student / Demo Profile
        item(key = "section-profile") {
            SettingsSection(title = "Student Profile") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile.initials,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.titleMedium
                            )
                            DemoBadgeChip(label = profile.sampleBadge)
                        }
                        Text(
                            text = profile.degreeProgram,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${state.institution.shortName} • ${profile.classification} • ${profile.currentTermLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. Brightspace Connection Status
        item(key = "section-brightspace") {
            SettingsSection(title = "Brightspace Connection") {
                SettingsValueRow(
                    title = "Institution",
                    value = state.institution.name
                )
                SettingsDivider()
                SettingsValueRow(
                    title = "LMS Platform",
                    value = state.institution.lmsName
                )
                SettingsDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Connection Status",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = state.institution.status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 3. Appearance (System / Light / Dark & Course Appearance)
        item(key = "section-appearance") {
            SettingsSection(title = "Appearance") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Theme",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AppearanceMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = state.persisted.appearanceMode == mode,
                                onClick = { state.setAppearanceMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = AppearanceMode.entries.size
                                )
                            ) {
                                Text(
                                    text = mode.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                SettingsDivider()
                SettingsActionRow(
                    title = "Course Appearance",
                    subtitle = "Customize favorites and course colors",
                    onClick = { showCourseEditor = true }
                )
            }
        }

        // 5. Planner Preferences
        item(key = "section-planner") {
            SettingsSection(title = "Planner Preferences") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Default To-Do Grouping",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        TodoGrouping.entries.forEachIndexed { index, grouping ->
                            SegmentedButton(
                                selected = state.persisted.todoGrouping == grouping,
                                onClick = { state.setTodoGrouping(grouping) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = TodoGrouping.entries.size
                                )
                            ) {
                                Text(
                                    text = grouping.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Show Completed Tasks",
                    subtitle = "Include finished activities in To-Do and Calendar",
                    checked = state.persisted.showCompletedInPlanner,
                    onCheckedChange = { state.setShowCompletedInPlanner(it) }
                )
            }
        }

        // 6. Notifications & Reminders
        item(key = "section-notifications") {
            SettingsSection(title = "Notifications & Reminders") {
                SettingsSwitchRow(
                    title = "Notifications",
                    subtitle = "Master switch for all academic notifications",
                    checked = notifSettings.enabled,
                    onCheckedChange = { enabled ->
                        state.updateNotificationSettings { it.copy(enabled = enabled) }
                    }
                )
                SettingsDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (notifSettings.enabled) 1f else 0.45f)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Updates Priority",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        NotificationFilterMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = notifSettings.filterMode == mode,
                                enabled = notifSettings.enabled,
                                onClick = {
                                    state.updateNotificationSettings { it.copy(filterMode = mode) }
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = NotificationFilterMode.entries.size
                                )
                            ) {
                                Text(
                                    text = mode.label,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Deadline Reminders",
                    subtitle = "Never scheduled after a task's deadline",
                    checked = notifSettings.deadlineRemindersEnabled,
                    enabled = notifSettings.enabled,
                    onCheckedChange = { enabled ->
                        state.updateNotificationSettings { it.copy(deadlineRemindersEnabled = enabled) }
                    }
                )
                SettingsDivider()
                SettingsActionRow(
                    title = "Preferred Reminder Time",
                    subtitle = DateMath.formatTime(
                        notifSettings.preferredReminderHour,
                        notifSettings.preferredReminderMinute
                    ),
                    enabled = notifSettings.enabled,
                    onClick = { activeTimePicker = ActiveTimePickerTarget.PREFERRED_REMINDER }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Quiet Hours",
                    subtitle = "Avoid delivering reminders during overnight hours",
                    checked = notifSettings.quietHoursEnabled,
                    enabled = notifSettings.enabled,
                    onCheckedChange = { enabled ->
                        state.updateNotificationSettings { it.copy(quietHoursEnabled = enabled) }
                    }
                )
                if (notifSettings.quietHoursEnabled) {
                    SettingsDivider()
                    SettingsActionRow(
                        title = "Quiet Hours Start",
                        subtitle = DateMath.formatTime(
                            notifSettings.quietHoursStartHour,
                            notifSettings.quietHoursStartMinute
                        ),
                        enabled = notifSettings.enabled,
                        onClick = { activeTimePicker = ActiveTimePickerTarget.QUIET_START }
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        title = "Quiet Hours End",
                        subtitle = DateMath.formatTime(
                            notifSettings.quietHoursEndHour,
                            notifSettings.quietHoursEndMinute
                        ),
                        enabled = notifSettings.enabled,
                        onClick = { activeTimePicker = ActiveTimePickerTarget.QUIET_END }
                    )
                }
                SettingsDivider()
                SettingsActionRow(
                    title = "Preview Reminder Schedule",
                    subtitle = "Inspect scheduled slots & trigger demo preview",
                    onClick = { showReminderSheet = true }
                )
            }
        }

        // 7. Calendar Settings
        item(key = "section-calendar") {
            SettingsSection(title = "Calendar Settings") {
                SettingsSwitchRow(
                    title = "Auto-hide Finished Classes Today",
                    subtitle = "Hide earlier classes on today's agenda and Home",
                    checked = state.persisted.autoHideFinishedClassesToday,
                    onCheckedChange = { state.setAutoHideFinishedClassesToday(it) }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Show Weekends in Weekly Strip",
                    subtitle = "Include Saturday and Sunday on the Calendar strip",
                    checked = state.persisted.calendarShowWeekends,
                    onCheckedChange = { state.setCalendarShowWeekends(it) }
                )
            }
        }

        // 8. Downloads & Cache
        item(key = "section-cache") {
            val totalCache = state.estimatedDemoCacheBytes(diskCacheBytes)
            SettingsSection(title = "Downloads & Cache") {
                SettingsValueRow(
                    title = "Offline Sample Cache",
                    value = NikuCacheManager.formatByteCount(totalCache)
                )
                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showClearCacheConfirm = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Clear Cache",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // 9. Privacy & Security
        item(key = "section-privacy") {
            SettingsSection(title = "Privacy & Security") {
                SettingsSwitchRow(
                    title = "Device Search Indexing",
                    subtitle = "Index course titles and activities for Android AppSearch & shortcuts",
                    checked = state.persisted.spotlightIndexingEnabled,
                    onCheckedChange = { state.setSpotlightIndexingEnabled(it) }
                )
                SettingsDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Local Demo Storage Only",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = state.institution.privacySummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 10. About Niku (UCM only)
        item(key = "section-about") {
            SettingsSection(title = "About Niku") {
                SettingsValueRow(
                    title = "Institution Scope",
                    value = "${state.institution.shortName} Only"
                )
                SettingsDivider()
                SettingsValueRow(
                    title = "Version",
                    value = "1.0.0 (Demo Mode)"
                )
                SettingsDivider()
                SettingsValueRow(
                    title = "Platform",
                    value = "Android • Jetpack Compose"
                )
            }
        }
    }

    if (showCourseEditor) {
        CourseColorsAndFavoritesSheet(
            state = state,
            onDismiss = { showCourseEditor = false }
        )
    }

    if (showReminderSheet) {
        ReminderScheduleSheet(
            state = state,
            onDismiss = { showReminderSheet = false }
        )
    }

    if (showClearCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            title = { Text("Clear Local Cache?") },
            text = {
                Text("This clears cached sample document previews and temporary cache files without deleting your tasks or preferences.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.clearCachedState {
                            NikuCacheManager.clearLocalCache(context)
                            WebViewPool.clearHttpDiskCache(context)
                            diskCacheBytes = NikuCacheManager.computeLocalCacheBytes(context)
                        }
                        showClearCacheConfirm = false
                    }
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (activeTimePicker != null) {
        val target = activeTimePicker!!
        val (initialHour, initialMinute, dialogTitle) = when (target) {
            ActiveTimePickerTarget.PREFERRED_REMINDER -> Triple(
                notifSettings.preferredReminderHour,
                notifSettings.preferredReminderMinute,
                "Preferred Reminder Time"
            )
            ActiveTimePickerTarget.QUIET_START -> Triple(
                notifSettings.quietHoursStartHour,
                notifSettings.quietHoursStartMinute,
                "Quiet Hours Start"
            )
            ActiveTimePickerTarget.QUIET_END -> Triple(
                notifSettings.quietHoursEndHour,
                notifSettings.quietHoursEndMinute,
                "Quiet Hours End"
            )
        }
        val pickerState = rememberTimePickerState(
            initialHour = initialHour,
            initialMinute = initialMinute
        )
        AlertDialog(
            onDismissRequest = { activeTimePicker = null },
            title = { Text(dialogTitle) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    TimePicker(state = pickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.updateNotificationSettings { current ->
                            when (target) {
                                ActiveTimePickerTarget.PREFERRED_REMINDER -> current.copy(
                                    preferredReminderHour = pickerState.hour,
                                    preferredReminderMinute = pickerState.minute
                                )
                                ActiveTimePickerTarget.QUIET_START -> current.copy(
                                    quietHoursStartHour = pickerState.hour,
                                    quietHoursStartMinute = pickerState.minute
                                )
                                ActiveTimePickerTarget.QUIET_END -> current.copy(
                                    quietHoursEndHour = pickerState.hour,
                                    quietHoursEndMinute = pickerState.minute
                                )
                            }
                        }
                        activeTimePicker = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeTimePicker = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .semantics { heading() }
        )
        GroupedSectionCard {
            content()
        }
    }
}

@Composable
private fun SettingsValueRow(title: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CourseColorsAndFavoritesSheet(
    state: NikuStateHolder,
    onDismiss: () -> Unit
) {
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val allCourses = state.snapshot.courses

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Course Appearance",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close editor")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Favorites Section
                item(key = "section-favorites-header") {
                    Text(
                        text = "FAVORITES",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                items(allCourses, key = { "fav-${it.id}" }) { course ->
                    val isFav = state.isCourseFavorite(course.id)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = course.code,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = course.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isFav,
                                onCheckedChange = { state.toggleCourseFavorite(course.id) }
                            )
                        }
                    }
                }

                // 2. Course Colors Section
                item(key = "section-colors-header") {
                    Text(
                        text = "COURSE COLORS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .semantics { heading() }
                    )
                }

                items(allCourses, key = { "color-${it.id}" }) { course ->
                    val currentToken = state.courseColor(course.id)
                    val ink = currentToken.accessibleInk(isDark)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(currentToken.toColor())
                                )
                                Text(
                                    text = course.code,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ink
                                )
                                Text(
                                    text = course.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CourseColorToken.entries.forEach { token ->
                                    val selected = token == currentToken
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable { state.setCourseColor(course.id, token) }
                                            .semantics {
                                                contentDescription = "${course.code} color ${token.displayName}"
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(token.toColor())
                                                .then(
                                                    if (selected) {
                                                        Modifier.border(
                                                            2.dp,
                                                            MaterialTheme.colorScheme.onSurface,
                                                            CircleShape
                                                        )
                                                    } else {
                                                        Modifier
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = token.onSolidColor(),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
