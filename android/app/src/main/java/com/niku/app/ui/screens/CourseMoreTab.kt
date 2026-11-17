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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.CourseMoreToolsBundle
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.SectionHeader
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint

@Composable
fun CourseMoreTab(
    course: Course,
    state: NikuStateHolder
) {
    val bundle = state.moreToolsForCourse(course.id)
    val colorToken = state.courseColor(course.id)
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val selectedTool = state.activeMoreToolKind

    if (bundle != null && selectedTool != null && selectedTool in bundle.enabledTools) {
        CourseMoreToolSubscreen(
            course = course,
            bundle = bundle,
            kind = selectedTool,
            colorToken = colorToken,
            isDark = isDark,
            state = state
        )
        return
    }

    val orderedKinds = listOf(
        CourseMoreToolKind.ANNOUNCEMENTS,
        CourseMoreToolKind.DISCUSSIONS,
        CourseMoreToolKind.GROUPS,
        CourseMoreToolKind.CHECKLISTS,
        CourseMoreToolKind.SURVEYS,
        CourseMoreToolKind.AWARDS,
        CourseMoreToolKind.PEOPLE,
        CourseMoreToolKind.COURSE_SPECIFIC
    ).filter { bundle != null && it in bundle.enabledTools }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "more-adaptive-note") {
            Text(
                text = "Tools enabled in Brightspace for ${course.code}. Unavailable tools are hidden automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (orderedKinds.isEmpty()) {
            item(key = "more-empty") {
                GroupedSectionCard {
                    Text(
                        text = "No extra Brightspace tools are enabled for this course.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            item(key = "more-tools-list") {
                GroupedSectionCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        orderedKinds.forEachIndexed { index, kind ->
                            val (label, subtitle, icon) = describeMoreTool(kind, bundle)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { state.openMoreTool(kind) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colorToken.softTint(isDark)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = colorToken.accessibleInk(isDark),
                                        modifier = Modifier
                                            .padding(8.dp)
                                            .size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Open $label",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (index < orderedKinds.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.hasValidSyllabus(course.id)) {
            item(key = "more-syllabus-link") {
                GroupedSectionCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { state.openCourseSyllabus(course.id) }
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
                                text = "Course Syllabus",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Open verified course syllabus in continuous PDF viewer",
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
    }
}

private fun describeMoreTool(
    kind: CourseMoreToolKind,
    bundle: CourseMoreToolsBundle?
): Triple<String, String, androidx.compose.ui.graphics.vector.ImageVector> {
    return when (kind) {
        CourseMoreToolKind.ANNOUNCEMENTS -> Triple(
            "Announcements",
            "Official course updates & instructor notices",
            NikuIcons.Bell
        )
        CourseMoreToolKind.DISCUSSIONS -> Triple(
            "Discussions",
            "Course forums, threads & nested replies",
            NikuIcons.Chat
        )
        CourseMoreToolKind.GROUPS -> Triple(
            "Groups",
            "${bundle?.groups?.size ?: 0} project team(s) assigned",
            Icons.Filled.Person
        )
        CourseMoreToolKind.CHECKLISTS -> Triple(
            "Checklists",
            "${bundle?.checklistItems?.size ?: 0} module milestone items",
            NikuIcons.Checklist
        )
        CourseMoreToolKind.SURVEYS -> Triple(
            "Surveys",
            "${bundle?.surveys?.size ?: 0} feedback / pulse survey(s)",
            NikuIcons.Document
        )
        CourseMoreToolKind.AWARDS -> Triple(
            "Awards & Certificates",
            "${bundle?.awards?.count { it.isEarned } ?: 0} of ${bundle?.awards?.size ?: 0} earned",
            Icons.Filled.Star
        )
        CourseMoreToolKind.PEOPLE -> Triple(
            "People",
            "${bundle?.people?.size ?: 0} instructor, TA & classmates",
            Icons.Filled.Person
        )
        CourseMoreToolKind.COURSE_SPECIFIC -> Triple(
            bundle?.specificTool?.title ?: "Course Resource Tool",
            bundle?.specificTool?.subtitle ?: "Specialized course workspace",
            NikuIcons.Book
        )
    }
}

@Composable
private fun CourseMoreToolSubscreen(
    course: Course,
    bundle: CourseMoreToolsBundle,
    kind: CourseMoreToolKind,
    colorToken: CourseColorToken,
    isDark: Boolean,
    state: NikuStateHolder
) {
    if (kind == CourseMoreToolKind.ANNOUNCEMENTS) {
        CourseAnnouncementsScreen(
            course = course,
            state = state,
            colorToken = colorToken,
            isDark = isDark,
            onBackToMore = { state.closeMoreTool() }
        )
        return
    }

    if (kind == CourseMoreToolKind.DISCUSSIONS) {
        CourseDiscussionsTool(
            course = course,
            state = state,
            colorToken = colorToken,
            isDark = isDark,
            onBackToMore = { state.closeMoreTool() }
        )
        return
    }

    val accent = colorToken.accessibleInk(isDark)
    val (title, _, _) = describeMoreTool(kind, bundle)

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { state.closeMoreTool() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = accent
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("More Tools", color = accent)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (kind) {
                CourseMoreToolKind.ANNOUNCEMENTS -> {
                    // Handled above by CourseAnnouncementsScreen
                }
                CourseMoreToolKind.DISCUSSIONS -> {
                    // Handled above by CourseDiscussionsTool
                }
                CourseMoreToolKind.GROUPS -> {
                    items(bundle.groups, key = { it.id }) { group ->
                        GroupedSectionCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = group.groupName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = accent
                                )
                                Text(
                                    text = group.projectTopic,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                Text(
                                    text = "Members",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                group.members.forEach { member ->
                                    Text(
                                        text = "• $member",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }

                CourseMoreToolKind.CHECKLISTS -> {
                    val completedCount = bundle.checklistItems.count { state.isChecklistItemCompleted(it.id) }
                    item(key = "checklist-progress") {
                        SectionHeader(
                            title = "${course.code} Checklist",
                            trailing = {
                                Text(
                                    text = "$completedCount/${bundle.checklistItems.size} • Saved locally",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                    item(key = "checklist-card") {
                        GroupedSectionCard {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                bundle.checklistItems.forEachIndexed { index, item ->
                                    val checked = state.isChecklistItemCompleted(item.id)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { state.toggleChecklistItem(item.id) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { state.toggleChecklistItem(item.id) }
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                textDecoration = if (checked) TextDecoration.LineThrough else null,
                                                color = if (checked) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                            Text(
                                                text = item.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (index < bundle.checklistItems.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            thickness = 0.75.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                CourseMoreToolKind.SURVEYS -> {
                    items(bundle.surveys, key = { it.id }) { survey ->
                        val savedOption = state.surveyResponseFor(survey.id)
                        var draftSelection by remember(survey.id, savedOption) {
                            mutableStateOf(savedOption ?: survey.options.firstOrNull().orEmpty())
                        }
                        GroupedSectionCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = survey.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = accent
                                )
                                Text(
                                    text = survey.prompt,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                survey.options.forEach { option ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { draftSelection = option }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = draftSelection == option,
                                            onClick = { draftSelection = option }
                                        )
                                        Text(
                                            text = option,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                                if (savedOption != null) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = colorToken.softTint(isDark)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = accent
                                            )
                                            Text(
                                                text = "Recorded locally (Demo): $savedOption",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = accent
                                            )
                                        }
                                    }
                                }
                                Button(
                                    onClick = {
                                        if (draftSelection.isNotBlank()) {
                                            state.submitSurveyResponse(survey.id, draftSelection)
                                        }
                                    },
                                    enabled = draftSelection.isNotBlank() && draftSelection != savedOption,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(if (savedOption == null) "Submit Survey (Demo)" else "Update Survey Choice")
                                }
                            }
                        }
                    }
                }

                CourseMoreToolKind.AWARDS -> {
                    items(bundle.awards, key = { it.id }) { award ->
                        GroupedSectionCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (award.isEarned) {
                                        colorToken.softTint(isDark)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (award.isEarned) Icons.Filled.CheckCircle else Icons.Filled.Star,
                                        contentDescription = null,
                                        tint = if (award.isEarned) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(10.dp)
                                            .size(22.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = award.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = award.criteria,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = award.earnedLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (award.isEarned) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                CourseMoreToolKind.PEOPLE -> {
                    item(key = "people-card") {
                        GroupedSectionCard {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                bundle.people.forEachIndexed { index, person ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = person.name,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = person.email,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (person.role == "Instructor") {
                                                colorToken.softTint(isDark)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            }
                                        ) {
                                            Text(
                                                text = person.role,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (person.role == "Instructor") {
                                                    accent
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    if (index < bundle.people.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            thickness = 0.75.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                CourseMoreToolKind.COURSE_SPECIFIC -> {
                    val tool = bundle.specificTool
                    if (tool != null) {
                        item(key = "specific-header") {
                            GroupedSectionCard {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = tool.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = accent
                                    )
                                    Text(
                                        text = tool.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    HorizontalDivider(
                                        thickness = 0.75.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                    tool.entries.forEachIndexed { index, (entryTitle, entryDetail) ->
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = entryTitle,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = entryDetail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (index < tool.entries.lastIndex) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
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


        }
    }
}
