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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.model.Announcement
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.state.CourseSection
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.onSolidColor
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor
import com.niku.app.util.DateMath
import kotlin.math.roundToInt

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
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val ink = colorToken.accessibleInk(isDark)
    val accent = colorToken.toColor()
    val isFavorite = state.isCourseFavorite(course.id)
    val announcements = state.announcementsForCourse(course.id)
    val isDiscussionActive = state.activeDiscussionThreadId != null || state.activeDiscussionTopicId != null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (!isDiscussionActive) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(onClick = { state.navigateCourseBack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Back",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Subtle course color accent dot/pill
                            Box(
                                modifier = Modifier
                                    .size(width = 8.dp, height = 20.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accent)
                            )
                            Column {
                                Text(
                                    text = course.code,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = course.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { state.toggleCourseFavorite(course.id) }) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Filled.Star else NikuIcons.StarOutline,
                                contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                                tint = if (isFavorite) ink else MaterialTheme.colorScheme.onSurfaceVariant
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
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Category Navigation: Apple Mail-inspired adaptive horizontal bar
            // Selected category: icon + text label. Unselected categories: compact icons. ONE horizontal bar only.
            if (!isDiscussionActive) {
                CategoryNavigationBar(
                    selectedSection = state.selectedCourseSection,
                    colorToken = colorToken,
                    isDark = isDark,
                    onSelectSection = { state.selectCourseSection(it) }
                )
            }

            // Category Tab Content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (state.selectedCourseSection) {
                    CourseSection.OVERVIEW -> CourseOverviewTab(
                        course = course,
                        state = state
                    )
                    CourseSection.CONTENT -> CourseContentTab(
                        course = course,
                        state = state
                    )
                    CourseSection.ACTIVITIES -> CourseActivitiesTab(
                        course = course,
                        state = state
                    )
                    CourseSection.GRADES -> CourseGradesTab(
                        course = course,
                        state = state
                    )
                    CourseSection.MORE -> CourseMoreTab(
                        course = course,
                        state = state
                    )
                }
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

/**
 * Apple Mail-inspired adaptive horizontal bar (Overview, Content, Activities, Grades, More).
 * Selected category: icon + text label. Unselected categories: compact icons. ONE horizontal bar only.
 */
@Composable
private fun CategoryNavigationBar(
    selectedSection: CourseSection,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onSelectSection: (CourseSection) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = colorToken.toColor()
    val onAccent = colorToken.onSolidColor()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CourseSection.entries.forEach { section ->
                    val isSelected = section == selectedSection
                    val icon = when (section) {
                        CourseSection.OVERVIEW -> Icons.Filled.Home
                        CourseSection.CONTENT -> NikuIcons.Document
                        CourseSection.ACTIVITIES -> NikuIcons.Checklist
                        CourseSection.GRADES -> NikuIcons.Layers
                        CourseSection.MORE -> NikuIcons.FilterSliders
                    }

                    if (isSelected) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectSection(section) }
                                .semantics {
                                    contentDescription = "${section.label} tab, selected"
                                },
                            shape = RoundedCornerShape(999.dp),
                            color = accent
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = onAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = onAccent,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onSelectSection(section) }
                                .semantics {
                                    contentDescription = "${section.label} tab"
                                },
                            shape = CircleShape,
                            color = Color.Transparent
                        ) {
                            Box(
                                modifier = Modifier.size(38.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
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
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$courseCode Announcements",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close announcements")
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 440.dp),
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
    val colorToken = state.courseColor(course.id)
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val accent = colorToken.accessibleInk(isDark)
    val term = state.terms().firstOrNull { it.id == course.termId }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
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
                        if (!course.startDate.isNullOrBlank() && !course.endDate.isNullOrBlank()) {
                            Text(
                                text = "Term Dates: ${course.startDate} – ${course.endDate}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (course.description.isNotBlank()) {
                            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "Description",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = course.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "info-instructor") {
                GroupedSectionCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        InfoDetailRow(label = "Instructor", value = course.instructor)
                        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        InfoDetailRow(label = "Email", value = course.instructorEmail)
                    }
                }
            }

            if (state.hasValidSyllabus(course.id)) {
                item(key = "info-syllabus-viewer") {
                    GroupedSectionCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    state.closeCourseInfo()
                                    state.openCourseSyllabus(course.id)
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Icon(
                                    imageVector = NikuIcons.Document,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Course Syllabus (PDF)",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "View official syllabus in continuous PDF viewer",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Open course syllabus",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "info-grading-policy") {
                GroupedSectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                        val stats = if (course.classStatsPermitted) course.classStats else null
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
