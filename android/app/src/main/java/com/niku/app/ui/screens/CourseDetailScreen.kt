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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.model.Announcement
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.state.CourseSection
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.CompactTaskRow
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.SectionHeader
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor
import com.niku.app.util.DateMath

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailScreen(
    course: Course,
    state: NikuStateHolder
) {
    if (state.showingCourseInfo) {
        CourseInfoScreen(
            course = course,
            state = state,
            onBack = { state.closeCourseInfo() }
        )
        return
    }

    val colorToken = state.courseColor(course.id)
    val accent = colorToken.toColor()
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val isFavorite = state.isCourseFavorite(course.id)
    val announcements = state.announcementsForCourse(course.id)
    val term = state.terms().firstOrNull { it.id == course.termId }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(onClick = { state.closeCourse() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Back to courses",
                            modifier = Modifier.size(28.dp)
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = course.code,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        Text(
                            text = course.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { state.toggleCourseFavorite(course.id) }) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Star else NikuIcons.StarOutline,
                            contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                            tint = if (isFavorite) accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { state.openCourseInfo() }) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = "Course Information"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // SINGLE Apple Mail-inspired horizontal category pill bar (NO second bar below!)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 0.dp
            ) {
                Column {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(CourseSection.entries) { section ->
                            val selected = state.selectedCourseSection == section
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { state.selectCourseSection(section) },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) accent else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (selected) null else BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }

            when (state.selectedCourseSection) {
                CourseSection.OVERVIEW -> CourseOverviewBody(
                    course = course,
                    termName = term?.name ?: "Fall 2026",
                    colorToken = colorToken,
                    isDark = isDark,
                    announcements = announcements,
                    state = state
                )
                CourseSection.CONTENT -> CoursePlaceholderSection(
                    title = "Course Content",
                    summary = "${state.modulesForCourse(course.id).size} modules • ${
                        state.modulesForCourse(course.id).sumOf { it.items.size }
                    } items (PDFs, slides, videos, web links)",
                    phaseNote = "Full interactive Content tree and PDF/Video/Web viewers will arrive in Phase C.",
                    highlightedContentTitle = state.highlightedContentItemId?.let { targetId ->
                        state.modulesForCourse(course.id)
                            .flatMap { it.items }
                            .firstOrNull { it.id == targetId }
                            ?.title
                    },
                    onDismissHighlight = { state.clearHighlightedContentItem() }
                )
                CourseSection.ACTIVITIES -> CoursePlaceholderSection(
                    title = "Course Activities",
                    summary = "${
                        state.allTasks().count { it.courseId == course.id }
                    } activities (Assignments, Discussions, Quizzes, Exams)",
                    phaseNote = "Dedicated course Activities workspace will arrive in Phase C. Tap any upcoming item in Overview or Planner for full Task Detail."
                )
                CourseSection.GRADES -> CoursePlaceholderSection(
                    title = "Grades & Class Stats",
                    summary = "Current Grade: ${String.format(java.util.Locale.US, "%.1f", course.currentGradePercent)}% (${course.letterGrade}) • ${
                        state.gradeWeightsForCourse(course.id).size
                    } weighted categories",
                    phaseNote = buildString {
                        append("Detailed grade weights, item scores, and charts will arrive in Phase C.")
                        if (course.classStats == null) {
                            append("\n\nNote: ${course.statsRestrictionNote ?: "Class statistics are unavailable for this course."}")
                        }
                    }
                )
                CourseSection.MORE -> CoursePlaceholderSection(
                    title = "More Course Tools",
                    summary = "Announcements, syllabus notes, and instructor office hours",
                    phaseNote = "Additional course tools will arrive in Phase C. Use Course Information or Overview announcements meanwhile.",
                    actionLabel = "Open Course Information",
                    onAction = { state.openCourseInfo() }
                )
            }
        }
    }

    if (state.showingAnnouncementsSheet) {
        AnnouncementsBottomSheet(
            courseCode = course.code,
            announcements = announcements,
            nowMillis = state.nowMillis(),
            state = state,
            onDismiss = { state.closeAnnouncementsSheet() }
        )
    }
}

@Composable
private fun CourseOverviewBody(
    course: Course,
    termName: String,
    colorToken: CourseColorToken,
    isDark: Boolean,
    announcements: List<Announcement>,
    state: NikuStateHolder
) {
    val accent = colorToken.toColor()
    val now = state.nowMillis()
    val nextActivities = state.nextUnfinishedActivitiesForCourse(course.id, limit = 3)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Course Header Card
        item(key = "course-header") {
            GroupedSectionCard {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(accent)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$termName • ${course.credits} Credits",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colorToken.softTint(isDark)
                        ) {
                            Text(
                                text = "${String.format(java.util.Locale.US, "%.1f", course.currentGradePercent)}% • ${course.letterGrade}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = "${course.code}: ${course.title}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${course.instructor} • ${course.meetingSummary}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { state.openCourseInfo() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Course Information & Syllabus")
                    }
                }
            }
        }

        // 2. Latest Announcement + See All sheet
        item(key = "latest-announcement") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "Latest Announcement",
                    trailing = {
                        if (announcements.isNotEmpty()) {
                            TextButton(onClick = { state.openAnnouncementsSheet() }) {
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
                                .clickable { state.openAnnouncementsSheet() }
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = latest.author,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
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
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = latest.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 3. Next 3 unfinished activities
        item(key = "next-activities") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "Next Unfinished Activities")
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
                                onToggleManualComplete = { state.toggleManualTaskCompletion(task.id) },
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
private fun CoursePlaceholderSection(
    title: String,
    summary: String,
    phaseNote: String,
    highlightedContentTitle: String? = null,
    onDismissHighlight: (() -> Unit)? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (highlightedContentTitle != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Deep-linked Content Item",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = highlightedContentTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (onDismissHighlight != null) {
                        IconButton(onClick = onDismissHighlight) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss highlight",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        GroupedSectionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = phaseNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (actionLabel != null && onAction != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(onClick = onAction) {
                        Text(actionLabel)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnouncementsBottomSheet(
    courseCode: String,
    announcements: List<Announcement>,
    nowMillis: Long,
    state: NikuStateHolder,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                    text = "$courseCode Announcements",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close announcements")
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(announcements, key = { it.id }) { ann ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (ann.isPinned) "Pinned • ${ann.author}" else ann.author,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = DateMath.formatRelativeTimestamp(
                                        ann.postedAtMillis,
                                        nowMillis,
                                        state.timeZone
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = ann.title,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = ann.body,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseInfoScreen(
    course: Course,
    state: NikuStateHolder,
    onBack: () -> Unit
) {
    val accent = state.courseColor(course.id).toColor()
    val term = state.terms().firstOrNull { it.id == course.termId }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Back",
                            modifier = Modifier.size(28.dp)
                        )
                    }
                },
                title = {
                    Text(
                        text = "${course.code} Information",
                        style = MaterialTheme.typography.titleMedium
                    )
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
            item(key = "info-overview") {
                GroupedSectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = course.code,
                            style = MaterialTheme.typography.titleSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = course.title,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${term?.name ?: "Fall 2026"} • ${course.credits} Credit Hours • ${state.institution.shortName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item(key = "info-instructor") {
                GroupedSectionCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        InfoDetailRow(label = "Instructor", value = course.instructor)
                        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        InfoDetailRow(label = "Email", value = course.instructorEmail)
                        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        InfoDetailRow(label = "Office", value = course.officeLocation)
                        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        InfoDetailRow(label = "Office Hours", value = course.officeHours)
                        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        InfoDetailRow(label = "Schedule & Room", value = "${course.meetingSummary}\n${course.room}")
                    }
                }
            }

            item(key = "info-syllabus") {
                GroupedSectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Syllabus Summary",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = course.syllabusSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Grading Policy",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = course.gradingPolicyNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Class Statistics",
                            style = MaterialTheme.typography.titleSmall
                        )
                        val stats = course.classStats
                        if (stats != null) {
                            Text(
                                text = "Class Mean: ${stats.classAveragePercent}% • Median: ${stats.classMedianPercent ?: "—"}%",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = course.statsRestrictionNote ?: "Class statistics are restricted and not reported.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(110.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
