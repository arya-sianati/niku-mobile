package com.niku.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.niku.app.model.CourseNotificationPreference
import com.niku.app.model.NotificationFilterMode
import com.niku.app.model.TaskKind
import com.niku.app.platform.NikuHapticEvent
import com.niku.app.platform.ReminderNotificationManager
import com.niku.app.platform.rememberNikuHaptics
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.SettingsDivider
import com.niku.app.util.DateMath

private enum class SubpageTimePickerTarget {
    MORNING_SUMMARY,
    QUIET_START,
    QUIET_END
}

private val PRESET_OFFSETS_MINUTES = listOf(
    15 to "15m",
    30 to "30m",
    60 to "1h",
    120 to "2h",
    720 to "12h",
    1440 to "24h",
    4320 to "3d",
    10080 to "7d"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotificationsSettingsDialog(
    state: NikuStateHolder,
    onOpenSchedulePreview: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val settings = state.persisted.notificationSettings
    val haptics = rememberNikuHaptics(state.persisted.hapticsEnabled)

    var hasOsPermission by remember {
        mutableStateOf(ReminderNotificationManager.hasNotificationPermission(context))
    }
    var activeTimePicker by remember { mutableStateOf<SubpageTimePickerTarget?>(null) }
    var editingOffsetsKind by remember { mutableStateOf<TaskKind?>(null) }
    var showCoursePrefs by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasOsPermission = granted || ReminderNotificationManager.hasNotificationPermission(context)
        haptics(if (hasOsPermission) NikuHapticEvent.SUCCESS else NikuHapticEvent.WARNING)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Back to Settings"
                            )
                        }
                    },
                    title = {
                        Text("Notifications & Reminders")
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Master & OS Permission
                item(key = "notif-master") {
                    GroupedSectionCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Notifications", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Master switch for all reminders and updates",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.enabled,
                                onCheckedChange = { enabled ->
                                    haptics(NikuHapticEvent.LIGHT_INTERACTION)
                                    state.updateNotificationSettings { it.copy(enabled = enabled) }
                                }
                            )
                        }
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Android Permission", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (hasOsPermission) "Allowed by system" else "Permission needed for system alerts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (hasOsPermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                            if (!hasOsPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                TextButton(onClick = {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }) {
                                    Text("Allow")
                                }
                            }
                            TextButton(onClick = {
                                ReminderNotificationManager.openSystemNotificationSettings(context)
                            }) {
                                Text("System Settings")
                            }
                        }
                    }
                }

                // Morning Summary
                item(key = "notif-summary") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "MORNING ACADEMIC SUMMARY",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        GroupedSectionCard {
                            Column(modifier = Modifier.alpha(if (settings.enabled) 1f else 0.45f)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Daily Morning Summary", style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "Overdue, due today, and next 7 days (skipped when empty)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = settings.morningSummaryEnabled,
                                        enabled = settings.enabled,
                                        onCheckedChange = { checked ->
                                            haptics(NikuHapticEvent.SELECTION)
                                            state.updateNotificationSettings { it.copy(morningSummaryEnabled = checked) }
                                        }
                                    )
                                }
                                if (settings.morningSummaryEnabled) {
                                    SettingsDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Summary Time", style = MaterialTheme.typography.bodyLarge)
                                        TextButton(
                                            enabled = settings.enabled,
                                            onClick = { activeTimePicker = SubpageTimePickerTarget.MORNING_SUMMARY }
                                        ) {
                                            Text(DateMath.formatTime(settings.morningSummaryHour, settings.morningSummaryMinute))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Deadline Reminders & Offsets
                item(key = "notif-deadlines") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "DEADLINE & PERSONAL REMINDERS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        GroupedSectionCard {
                            Column(modifier = Modifier.alpha(if (settings.enabled) 1f else 0.45f)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Deadline Reminders", style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "Never scheduled at or after a deadline",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = settings.deadlineRemindersEnabled,
                                        enabled = settings.enabled,
                                        onCheckedChange = { checked ->
                                            haptics(NikuHapticEvent.SELECTION)
                                            state.updateNotificationSettings { it.copy(deadlineRemindersEnabled = checked) }
                                        }
                                    )
                                }
                                SettingsDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Group Simultaneous Reminders", style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "Combine reminders sharing the same due & delivery time",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = settings.groupSimultaneousReminders,
                                        enabled = settings.enabled && settings.deadlineRemindersEnabled,
                                        onCheckedChange = { checked ->
                                            haptics(NikuHapticEvent.SELECTION)
                                            state.updateNotificationSettings { it.copy(groupSimultaneousReminders = checked) }
                                        }
                                    )
                                }
                                if (settings.deadlineRemindersEnabled) {
                                    for (kind in TaskKind.entries) {
                                        SettingsDivider()
                                        val offsets = settings.offsetsFor(kind)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(kind.displayLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                                Text(
                                                    if (offsets.isEmpty()) "No lead-time reminders" else offsets.joinToString(", ") { formatMinutesLabel(it) },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            TextButton(
                                                enabled = settings.enabled,
                                                onClick = { editingOffsetsKind = kind }
                                            ) {
                                                Text("Edit")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Academic Updates & Per-Course
                item(key = "notif-updates") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "ACADEMIC UPDATES & COURSES",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        GroupedSectionCard {
                            Column(modifier = Modifier.alpha(if (settings.enabled) 1f else 0.45f)) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Updates Priority", style = MaterialTheme.typography.bodyMedium)
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        NotificationFilterMode.entries.forEachIndexed { index, mode ->
                                            SegmentedButton(
                                                selected = settings.filterMode == mode,
                                                enabled = settings.enabled,
                                                onClick = {
                                                    haptics(NikuHapticEvent.SELECTION)
                                                    state.updateNotificationSettings { it.copy(filterMode = mode) }
                                                },
                                                shape = SegmentedButtonDefaults.itemShape(
                                                    index = index,
                                                    count = NotificationFilterMode.entries.size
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
                                ToggleRow(
                                    title = "Grades & Feedback",
                                    checked = settings.updatesGradesEnabled,
                                    enabled = settings.enabled,
                                    onCheckedChange = { c ->
                                        haptics(NikuHapticEvent.SELECTION)
                                        state.updateNotificationSettings { it.copy(updatesGradesEnabled = c) }
                                    }
                                )
                                SettingsDivider()
                                ToggleRow(
                                    title = "Course Announcements",
                                    checked = settings.updatesAnnouncementsEnabled,
                                    enabled = settings.enabled,
                                    onCheckedChange = { c ->
                                        haptics(NikuHapticEvent.SELECTION)
                                        state.updateNotificationSettings { it.copy(updatesAnnouncementsEnabled = c) }
                                    }
                                )
                                SettingsDivider()
                                ToggleRow(
                                    title = "New Course Content",
                                    checked = settings.updatesContentEnabled,
                                    enabled = settings.enabled,
                                    onCheckedChange = { c ->
                                        haptics(NikuHapticEvent.SELECTION)
                                        state.updateNotificationSettings { it.copy(updatesContentEnabled = c) }
                                    }
                                )
                                SettingsDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Per-Course Preferences", style = MaterialTheme.typography.bodyLarge)
                                        val mutedCount = state.persisted.courseNotificationPreferences.values.count { it.isMuted }
                                        Text(
                                            if (mutedCount == 0) "All courses active" else "$mutedCount course(s) muted",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(enabled = settings.enabled, onClick = { showCoursePrefs = true }) {
                                        Text("Manage")
                                    }
                                }
                            }
                        }
                    }
                }

                // Class Reminders, Quiet Hours & Privacy
                item(key = "notif-quiet-privacy") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "QUIET HOURS, CLASSES & PRIVACY",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        GroupedSectionCard {
                            Column(modifier = Modifier.alpha(if (settings.enabled) 1f else 0.45f)) {
                                ToggleRow(
                                    title = "Class Reminders (${settings.classReminderOffsetMinutes}m before)",
                                    subtitle = "Optional reminders before scheduled lectures",
                                    checked = settings.classRemindersEnabled,
                                    enabled = settings.enabled,
                                    onCheckedChange = { c ->
                                        haptics(NikuHapticEvent.SELECTION)
                                        state.updateNotificationSettings { it.copy(classRemindersEnabled = c) }
                                    }
                                )
                                SettingsDivider()
                                ToggleRow(
                                    title = "Quiet Hours",
                                    subtitle = "Shifts affected reminders earlier outside quiet hours",
                                    checked = settings.quietHoursEnabled,
                                    enabled = settings.enabled,
                                    onCheckedChange = { c ->
                                        haptics(NikuHapticEvent.SELECTION)
                                        state.updateNotificationSettings { it.copy(quietHoursEnabled = c) }
                                    }
                                )
                                if (settings.quietHoursEnabled) {
                                    SettingsDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Quiet Window", style = MaterialTheme.typography.bodyMedium)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(
                                                enabled = settings.enabled,
                                                onClick = { activeTimePicker = SubpageTimePickerTarget.QUIET_START }
                                            ) {
                                                Text(DateMath.formatTime(settings.quietHoursStartHour, settings.quietHoursStartMinute))
                                            }
                                            Text("–", modifier = Modifier.align(Alignment.CenterVertically))
                                            TextButton(
                                                enabled = settings.enabled,
                                                onClick = { activeTimePicker = SubpageTimePickerTarget.QUIET_END }
                                            ) {
                                                Text(DateMath.formatTime(settings.quietHoursEndHour, settings.quietHoursEndMinute))
                                            }
                                        }
                                    }
                                }
                                SettingsDivider()
                                ToggleRow(
                                    title = "Hide Sensitive Lock Screen Details",
                                    subtitle = "Redacts grades, feedback, and activity details when locked",
                                    checked = settings.hideSensitiveLockScreenDetails,
                                    enabled = settings.enabled,
                                    onCheckedChange = { c ->
                                        haptics(NikuHapticEvent.SELECTION)
                                        state.updateNotificationSettings { it.copy(hideSensitiveLockScreenDetails = c) }
                                    }
                                )
                            }
                        }
                    }
                }

                // Haptics & Preview
                item(key = "notif-haptics-preview") {
                    GroupedSectionCard {
                        ToggleRow(
                            title = "Haptic Feedback",
                            subtitle = "Subtle tactile confirmation on key actions",
                            checked = state.persisted.hapticsEnabled,
                            enabled = true,
                            onCheckedChange = { enabled ->
                                state.setHapticsEnabled(enabled)
                                if (enabled) {
                                    haptics(NikuHapticEvent.SUCCESS)
                                }
                            }
                        )
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Scheduled Reminder Preview", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Notification sounds follow your Android system channel settings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = onOpenSchedulePreview) {
                                Text("Inspect")
                            }
                        }
                    }
                }
            }
        }
    }

    if (activeTimePicker != null) {
        val target = activeTimePicker!!
        val (h, m, title) = when (target) {
            SubpageTimePickerTarget.MORNING_SUMMARY -> Triple(
                settings.morningSummaryHour,
                settings.morningSummaryMinute,
                "Morning Summary Time"
            )
            SubpageTimePickerTarget.QUIET_START -> Triple(
                settings.quietHoursStartHour,
                settings.quietHoursStartMinute,
                "Quiet Hours Start"
            )
            SubpageTimePickerTarget.QUIET_END -> Triple(
                settings.quietHoursEndHour,
                settings.quietHoursEndMinute,
                "Quiet Hours End"
            )
        }
        val pickerState = rememberTimePickerState(initialHour = h, initialMinute = m)
        AlertDialog(
            onDismissRequest = { activeTimePicker = null },
            title = { Text(title) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    TimePicker(state = pickerState)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    haptics(NikuHapticEvent.SUCCESS)
                    state.updateNotificationSettings { current ->
                        when (target) {
                            SubpageTimePickerTarget.MORNING_SUMMARY -> current.copy(
                                morningSummaryHour = pickerState.hour,
                                morningSummaryMinute = pickerState.minute,
                                preferredReminderHour = pickerState.hour,
                                preferredReminderMinute = pickerState.minute
                            )
                            SubpageTimePickerTarget.QUIET_START -> current.copy(
                                quietHoursStartHour = pickerState.hour,
                                quietHoursStartMinute = pickerState.minute
                            )
                            SubpageTimePickerTarget.QUIET_END -> current.copy(
                                quietHoursEndHour = pickerState.hour,
                                quietHoursEndMinute = pickerState.minute
                            )
                        }
                    }
                    activeTimePicker = null
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeTimePicker = null }) { Text("Cancel") }
            }
        )
    }

    if (editingOffsetsKind != null) {
        val kind = editingOffsetsKind!!
        val currentOffsets = settings.offsetsFor(kind)
        AlertDialog(
            onDismissRequest = { editingOffsetsKind = null },
            title = { Text("${kind.displayLabel} Reminder Offsets") },
            text = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PRESET_OFFSETS_MINUTES.forEach { (minutes, label) ->
                        val selected = minutes in currentOffsets
                        FilterChip(
                            selected = selected,
                            onClick = {
                                haptics(NikuHapticEvent.SELECTION)
                                val updated = if (selected) {
                                    currentOffsets - minutes
                                } else {
                                    (currentOffsets + minutes).distinct().sortedDescending()
                                }
                                state.updateNotificationSettings { s ->
                                    s.copy(typeOffsetsMinutes = s.typeOffsetsMinutes + (kind to updated))
                                }
                            },
                            label = { Text("$label before") },
                            leadingIcon = if (selected) null else {
                                { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingOffsetsKind = null }) { Text("Done") }
            }
        )
    }

    if (showCoursePrefs) {
        AlertDialog(
            onDismissRequest = { showCoursePrefs = false },
            title = { Text("Per-Course Notifications") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    state.currentTermCourses().forEach { course ->
                        val pref = state.persisted.courseNotificationPreferences[course.id] ?: CourseNotificationPreference()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(course.code, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (pref.isMuted) "Muted" else "Active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = !pref.isMuted,
                                onCheckedChange = { active ->
                                    haptics(NikuHapticEvent.SELECTION)
                                    state.setCourseNotificationPreference(
                                        course.id,
                                        pref.copy(isMuted = !active)
                                    )
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCoursePrefs = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

fun formatMinutesLabel(minutes: Int): String = when {
    minutes >= 1440 && minutes % 1440 == 0 -> "${minutes / 1440}d before"
    minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60}h before"
    else -> "${minutes}m before"
}
