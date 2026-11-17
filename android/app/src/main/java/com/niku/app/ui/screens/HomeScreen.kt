package com.niku.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.PlannerSegment
import com.niku.app.model.ResolvedClassSession
import com.niku.app.state.AppTab
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.CompactTaskRow
import com.niku.app.ui.components.DemoBadgeChip
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.SectionHeader
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor
import com.niku.app.util.DateMath

@Composable
fun HomeScreen(
    state: NikuStateHolder,
    modifier: Modifier = Modifier
) {
    val now = state.nowMillis()
    val today = DateMath.dayKeyFor(now, state.timeZone)
    val tod = DateMath.timeOfDayFor(now, state.timeZone)
    val greeting = "${DateMath.greetingForHour(tod.hour)}, ${state.institution.demoProfile.name.substringBefore(" ")}"
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)

    val summary = state.todaySummary()
    val upcomingTasks = state.homeUpcomingTasks(limit = 5)
    val remainingClasses = state.remainingClassesToday()
    val shortcutCourses = state.currentTermCourses()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. Welcome Hero Card: ONLY greeting, date, and current time. Clean surface, elegant typography.
        item(key = "welcome-hero") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        DemoBadgeChip(label = state.institution.demoIndicatorLabel)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${DateMath.formatFullHeaderDate(today, state.timeZone)} • ${state.institution.shortName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = DateMath.formatTime(tod.hour, tod.minute),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. 4 Metric Cards under hero: Overdue, Due Today, Classes Left, Completed Today
        item(key = "today-metrics") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricCardTile(
                    value = "${summary.overdueCount}",
                    label = "Overdue",
                    accentColor = if (summary.overdueCount > 0) MaterialTheme.colorScheme.error else null,
                    modifier = Modifier.weight(1f),
                    onClick = { state.openPlanner(PlannerSegment.TODO) }
                )
                MetricCardTile(
                    value = "${summary.dueTodayCount}",
                    label = "Due Today",
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    onClick = { state.openPlanner(PlannerSegment.TODO) }
                )
                MetricCardTile(
                    value = "${summary.remainingClassesCount}",
                    label = "Classes Left",
                    accentColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f),
                    onClick = { state.openPlanner(PlannerSegment.CALENDAR) }
                )
                MetricCardTile(
                    value = "${summary.completedTodayCount}",
                    label = "Completed Today",
                    accentColor = androidx.compose.ui.graphics.Color(0xFF10B981),
                    modifier = Modifier.weight(1f),
                    onClick = { state.openPlanner(PlannerSegment.TODO) }
                )
            }
        }

        // 3. Compact upcoming unfinished tasks prioritizing overdue & earliest deadlines
        item(key = "upcoming-tasks") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "Upcoming Deadlines",
                    trailing = {
                        TextButton(onClick = { state.openPlanner(PlannerSegment.TODO) }) {
                            Text("Planner")
                        }
                    }
                )
                if (upcomingTasks.isEmpty()) {
                    GroupedSectionCard {
                        Text(
                            text = "You're all caught up on upcoming deadlines.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    GroupedSectionCard {
                        upcomingTasks.forEachIndexed { index, task ->
                            val token = if (task.isPersonal) {
                                CourseColorToken.INDIGO
                            } else {
                                state.courseColor(task.courseId)
                            }
                            val courseLabel = task.courseCode ?: "Personal"
                            CompactTaskRow(
                                task = task,
                                courseColorToken = token,
                                courseLabel = courseLabel,
                                isDark = isDark,
                                isManuallyCompleted = state.isManuallyCompleted(task.id),
                                brightspaceStatus = state.effectiveBrightspaceStatus(task),
                                nowMillis = now,
                                greyOutIfFinished = false,
                                showCompletionToggle = false,
                                onClick = { state.openTaskDetail(task.id) }
                            )
                            if (index < upcomingTasks.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Remaining classes today — hides ENTIRE section when 0 remain!
        if (remainingClasses.isNotEmpty()) {
            item(key = "remaining-classes") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(title = "Remaining Classes Today")
                    GroupedSectionCard {
                        remainingClasses.forEachIndexed { index, resolved ->
                            RemainingClassRow(
                                resolved = resolved,
                                colorToken = state.courseColor(resolved.session.courseId),
                                isDark = isDark,
                                onClick = { state.openCourse(resolved.session.courseId) }
                            )
                            if (index < remainingClasses.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Course shortcuts (compact colored cards, favorites first)
        item(key = "course-shortcuts") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "Courses",
                    trailing = {
                        TextButton(onClick = { state.selectTab(AppTab.COURSES) }) {
                            Text("See All")
                        }
                    }
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    shortcutCourses.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { course ->
                                CourseShortcutCard(
                                    course = course,
                                    colorToken = state.courseColor(course.id),
                                    isFavorite = state.isCourseFavorite(course.id),
                                    isDark = isDark,
                                    modifier = Modifier.weight(1f),
                                    onClick = { state.openCourse(course.id) }
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCardTile(
    value: String,
    label: String,
    accentColor: androidx.compose.ui.graphics.Color?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor ?: MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RemainingClassRow(
    resolved: ResolvedClassSession,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val session = resolved.session
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(colorToken.toColor())
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = session.courseCode,
                    style = MaterialTheme.typography.titleSmall,
                    color = colorToken.accessibleInk(isDark)
                )
                if (resolved.isInProgress) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colorToken.softTint(isDark)
                    ) {
                        Text(
                            text = "In Progress",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorToken.accessibleInk(isDark),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = session.courseTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${session.location} • ${session.sessionType}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = NikuIcons.Clock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = DateMath.formatTime(session.startHour, session.startMinute),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CourseShortcutCard(
    course: Course,
    colorToken: CourseColorToken,
    isFavorite: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = colorToken.toColor()
    val ink = colorToken.accessibleInk(isDark)
    Surface(
        modifier = modifier
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "${course.code} ${course.title}, grade ${course.letterGrade}"
            },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(accent)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = course.code,
                        style = MaterialTheme.typography.titleSmall,
                        color = ink,
                        fontWeight = FontWeight.Bold
                    )
                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "Favorite course",
                            tint = ink,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = course.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colorToken.softTint(isDark)
                ) {
                    Text(
                        text = "${String.format(java.util.Locale.US, "%.1f", course.currentGradePercent)}% • ${course.letterGrade}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ink,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
