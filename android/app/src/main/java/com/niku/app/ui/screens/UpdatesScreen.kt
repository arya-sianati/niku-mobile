package com.niku.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.data.ReminderPlanResult
import com.niku.app.model.NotificationGroup
import com.niku.app.model.UpdatesFilter
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.CourseBadgePill
import com.niku.app.ui.components.ReminderScheduleSheet
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.util.DateMath

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    state: NikuStateHolder,
    modifier: Modifier = Modifier
) {
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val now = state.nowMillis()
    val groups = state.groupedNotifications()
    val unreadCount = state.unreadNotificationCount()
    val scheduledRemindersCount = state.scheduledReminders().count { it is ReminderPlanResult.Scheduled }
    var showReminderSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Updates",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() }
            )
            TextButton(
                onClick = { state.markAllNotificationsRead() },
                enabled = unreadCount > 0
            ) {
                Text("Mark All as Read")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Filter starts on Unread on fresh launch, persists in session
        val filterOrder = listOf(UpdatesFilter.UNREAD, UpdatesFilter.ALL)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            filterOrder.forEachIndexed { index, filter ->
                SegmentedButton(
                    selected = state.updatesFilter == filter,
                    onClick = { state.selectUpdatesFilter(filter) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = filterOrder.size
                    )
                ) {
                    Text(
                        if (filter == UpdatesFilter.UNREAD && unreadCount > 0) {
                            "${filter.label} ($unreadCount)"
                        } else {
                            filter.label
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Compact Reminder Scheduler & Interactive Local Preview Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showReminderSheet = true },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Deadline Reminders ($scheduledRemindersCount scheduled)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        val settings = state.persisted.notificationSettings
                        Text(
                            text = if (!settings.enabled || !settings.deadlineRemindersEnabled) {
                                "Reminders paused in Settings"
                            } else {
                                "Preferred ${DateMath.formatTime(settings.preferredReminderHour, settings.preferredReminderMinute)} • Quiet hours respected"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = "Preview",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (groups.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (state.updatesFilter == UpdatesFilter.UNREAD) {
                            "No unread updates"
                        } else {
                            "No updates yet"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (state.updatesFilter == UpdatesFilter.UNREAD) {
                        TextButton(onClick = { state.selectUpdatesFilter(UpdatesFilter.ALL) }) {
                            Text("View All Updates")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(groups, key = { it.contentKey }) { group ->
                    NotificationGroupCard(
                        group = group,
                        isDark = isDark,
                        nowMillis = now,
                        state = state,
                        onOpen = { state.openNotificationGroup(group) }
                    )
                }
            }
        }
    }

    if (showReminderSheet) {
        ReminderScheduleSheet(
            state = state,
            onDismiss = { showReminderSheet = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationGroupCard(
    group: NotificationGroup,
    isDark: Boolean,
    nowMillis: Long,
    state: NikuStateHolder,
    onOpen: () -> Unit
) {
    val latest = group.latest
    val colorToken = state.courseColor(latest.courseId)
    var expandedHistory by remember(group.contentKey) { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .alpha(if (group.hasUnread) 1f else 0.78f),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (group.hasUnread) 1.25.dp else 1.dp,
            color = if (group.hasUnread) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (group.hasUnread) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .align(Alignment.CenterVertically)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    CourseBadgePill(
                        label = latest.courseCode,
                        colorToken = colorToken,
                        isDark = isDark,
                        greyed = !group.hasUnread
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = latest.category.displayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = DateMath.formatRelativeTimestamp(
                        latest.createdAtMillis,
                        nowMillis,
                        state.timeZone
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Text(
                text = latest.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (group.hasUnread) FontWeight.Bold else FontWeight.Medium
            )
            Text(
                text = latest.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (group.items.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedHistory = !expandedHistory }
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${group.items.size} grouped updates for this item",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Icon(
                        imageVector = if (expandedHistory) {
                            Icons.Filled.KeyboardArrowUp
                        } else {
                            Icons.Filled.KeyboardArrowDown
                        },
                        contentDescription = if (expandedHistory) "Hide grouped updates" else "Show grouped updates",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(visible = expandedHistory) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        group.items.drop(1).forEach { older ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${older.title} • ${
                                        DateMath.formatRelativeTimestamp(
                                            older.createdAtMillis,
                                            nowMillis,
                                            state.timeZone
                                        )
                                    }",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = older.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
