package com.niku.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.state.CourseSection
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.CompactTaskRow
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.SectionHeader
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor
import com.niku.app.util.DateMath

@Composable
fun CourseOverviewTab(
    course: Course,
    state: NikuStateHolder,
    modifier: Modifier = Modifier
) {
    val colorToken = state.courseColor(course.id)
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val ink = colorToken.accessibleInk(isDark)
    val now = state.nowMillis()
    val announcements = state.announcementsForCourse(course.id)
    val nextActivities = state.nextUnfinishedActivitiesForCourse(course.id, limit = 3)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Current Grade: small elegant published-grade indicator (e.g. 94.2% A), tap opens Grades.
        item(key = "current-grade-indicator") {
            CurrentGradeIndicator(
                course = course,
                colorToken = colorToken,
                isDark = isDark,
                onClick = { state.selectCourseSection(CourseSection.GRADES) }
            )
        }

        // 2. Latest Announcement: one prominent card with readable typography, "See All" action.
        item(key = "latest-announcement") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "Latest Announcement",
                    trailing = {
                        if (announcements.isNotEmpty()) {
                            TextButton(onClick = { state.openCourseAnnouncements(course.id) }) {
                                Text("See All (${announcements.size})")
                            }
                        }
                    }
                )
                val latest = announcements.firstOrNull()
                if (latest == null) {
                    GroupedSectionCard {
                        Text(
                            text = "No announcements posted for this course.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    GroupedSectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { state.openCourseAnnouncementDetail(course.id, latest.id) }
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (latest.isPinned) "Pinned • ${latest.author}" else latest.author,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ink,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = DateMath.formatRelativeTimestamp(
                                        latest.postedAtMillis,
                                        now,
                                        state.timeZone
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = latest.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = latest.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 3. Next Up: 3 unfinished activities in compact list opening Task Detail.
        item(key = "next-up-activities") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "Next Up",
                    trailing = {
                        TextButton(onClick = { state.selectCourseSection(CourseSection.ACTIVITIES) }) {
                            Text("Activities")
                        }
                    }
                )
                if (nextActivities.isEmpty()) {
                    GroupedSectionCard {
                        Text(
                            text = "No unfinished activities remaining in ${course.code}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    GroupedSectionCard {
                        nextActivities.forEachIndexed { idx, task ->
                            CompactTaskRow(
                                task = task,
                                courseColorToken = colorToken,
                                courseLabel = course.code,
                                isDark = isDark,
                                isManuallyCompleted = state.isManuallyCompleted(task.id),
                                brightspaceStatus = state.effectiveBrightspaceStatus(task),
                                nowMillis = now,
                                greyOutIfFinished = false,
                                showCompletionToggle = false,
                                onClick = { state.openTaskDetail(task.id) }
                            )
                            if (idx < nextActivities.lastIndex) {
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
    }
}

@Composable
private fun CurrentGradeIndicator(
    course: Course,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val ink = colorToken.accessibleInk(isDark)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "Current grade: ${String.format(java.util.Locale.US, "%.1f", course.currentGradePercent)}% ${course.letterGrade}. Tap to view full grades."
            },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Current Grade",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Published by instructor",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colorToken.softTint(isDark)
                ) {
                    Text(
                        text = "${String.format(java.util.Locale.US, "%.1f", course.currentGradePercent)}% ${course.letterGrade}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
