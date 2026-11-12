package com.niku.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.niku.app.model.AcademicTask
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.ContentType
import com.niku.app.model.CourseColorToken
import com.niku.app.model.TaskKind
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.BrightspaceStatusPill
import com.niku.app.ui.components.CourseBadgePill
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.TaskKindBadge
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import com.niku.app.util.DateMath
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(
    task: AcademicTask,
    state: NikuStateHolder,
    hasMinimizedBar: Boolean = false,
    onBack: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val colorToken = if (task.isPersonal) {
        CourseColorToken.INDIGO
    } else {
        state.courseColor(task.courseId)
    }
    val accent = colorToken.accessibleInk(isDark)
    val now = state.nowMillis()
    val isManualDone = state.isManuallyCompleted(task.id)
    val brightspaceStatus = state.effectiveBrightspaceStatus(task)
    val submissionRecord = state.submissionRecordFor(task.id)
    val course = state.courseById(task.courseId)
    val linkedGradeItem = state.gradeItemForTask(task.id)

    var draftInput by remember(task.id, submissionRecord?.draftText) {
        mutableStateOf(submissionRecord?.draftText ?: "")
    }
    var selectedSampleFile by remember(task.id, submissionRecord?.attachmentName) {
        mutableStateOf(submissionRecord?.attachmentName)
    }
    var replyInput by remember(task.id) { mutableStateOf("") }
    var feedbackNote by remember(task.id) { mutableStateOf<String?>(null) }
    var showSubmitConfirmDialog by remember(task.id) { mutableStateOf(false) }

    if (showSubmitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showSubmitConfirmDialog = false },
            title = { Text("Submit Demo Work?") },
            text = {
                Text(
                    "Demo Mode only — Official UCM Brightspace API authorization is pending. " +
                        "Confirming marks \"${task.title}\" as Submitted locally in Niku without uploading to Brightspace."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val content = draftInput.ifBlank {
                            selectedSampleFile?.let { "Submitted file: $it" }
                                ?: "Demo submission recorded in Niku"
                        }
                        state.submitTaskToBrightspace(task.id, content, selectedSampleFile)
                        focusManager.clearFocus()
                        showSubmitConfirmDialog = false
                        feedbackNote = "Demo submission recorded locally (not sent to Brightspace)."
                    }
                ) {
                    Text("Submit (Demo)")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (hasMinimizedBar) {
            ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        } else {
            ScaffoldDefaults.contentWindowInsets
        },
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
                        text = task.courseCode ?: "Personal Task",
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                actions = {
                    if (task.isPersonal) {
                        IconButton(onClick = { state.deletePersonalTask(task.id) }) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Delete personal task",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Summary Card
            item(key = "task-summary") {
                GroupedSectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CourseBadgePill(
                                label = task.courseCode ?: "Personal",
                                colorToken = colorToken,
                                isDark = isDark
                            )
                            if (!task.isPersonal) {
                                TaskKindBadge(kind = task.kind)
                                BrightspaceStatusPill(brightspaceStatus)
                            }
                        }
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Due ${DateMath.formatDateTime(task.dueAtMillis, state.timeZone)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (!isManualDone && !brightspaceStatus.isSubmittedOrGraded && task.dueAtMillis < now) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = FontWeight.Medium
                        )
                        if (task.pointsPossible != null) {
                            Text(
                                text = "Points Possible: ${task.pointsPossible.toInt()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (task.quizTimeLimitMinutes != null || task.quizAttemptsAllowed != null) {
                            val parts = buildList {
                                task.quizTimeLimitMinutes?.let { add("$it min time limit") }
                                task.quizAttemptsAllowed?.let { add("$it attempt(s)") }
                            }
                            Text(
                                text = parts.joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (course != null) {
                            OutlinedButton(
                                onClick = { state.openCourse(course.id) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Open ${course.code}: ${course.title}")
                            }
                        }
                    }
                }
            }

            // 2. Instructions & Reference Attachments
            if (task.description.isNotBlank() || task.attachments.isNotEmpty()) {
                item(key = "task-desc") {
                    GroupedSectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Instructions & Materials",
                                style = MaterialTheme.typography.titleSmall,
                                color = accent
                            )
                            if (task.description.isNotBlank()) {
                                Text(
                                    text = task.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (!task.submissionHint.isNullOrBlank()) {
                                Text(
                                    text = "Format: ${task.submissionHint}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (task.attachments.isNotEmpty()) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                Text(
                                    text = "Attached Reference Materials",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                task.attachments.forEach { attachment ->
                                    val attIcon = when (attachment.type) {
                                        ContentType.VIDEO -> Icons.Filled.PlayArrow
                                        else -> NikuIcons.Document
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { state.openAttachmentInViewer(task, attachment) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = attIcon,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = attachment.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = "${attachment.type.label} • ${attachment.pagesOrDuration}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = "Open ${attachment.title}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Personal Planner Checklist — strictly distinct from Brightspace status
            item(key = "manual-checklist") {
                GroupedSectionCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Personal Planner Checklist",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (task.isPersonal) {
                                    "Mark this personal task as finished."
                                } else {
                                    "Tracks your personal To-Do progress only — never alters Brightspace submission status."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = isManualDone,
                            onCheckedChange = { state.toggleManualTaskCompletion(task.id) }
                        )
                    }
                }
            }

            // 4. Grade, Feedback, Rubric & Permitted Class Stats
            val hasGradeSection = linkedGradeItem != null ||
                task.rubric.isNotEmpty() ||
                brightspaceStatus == BrightspaceSubmissionStatus.GRADED
            if (!task.isPersonal && hasGradeSection) {
                item(key = "grade-rubric-stats") {
                    GroupedSectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Grade, Rubric & Class Comparison",
                                style = MaterialTheme.typography.titleSmall,
                                color = accent
                            )

                            if (linkedGradeItem?.pointsEarned != null) {
                                val pct = (linkedGradeItem.pointsEarned / linkedGradeItem.pointsPossible) * 100.0
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colorToken.softTint(isDark)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Your Score",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = accent
                                        )
                                        Text(
                                            text = "${linkedGradeItem.pointsEarned} / ${linkedGradeItem.pointsPossible} " +
                                                "(${String.format(Locale.US, "%.1f", pct)}%)",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                    }
                                }
                            }

                            if (!linkedGradeItem?.feedback.isNullOrBlank()) {
                                Text(
                                    text = "Instructor Feedback",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = linkedGradeItem!!.feedback!!,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            if (task.rubric.isNotEmpty()) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                Text(
                                    text = "Rubric Breakdown",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                task.rubric.forEach { criterion ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = criterion.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = if (criterion.pointsEarned != null) {
                                                    "${criterion.pointsEarned}/${criterion.pointsPossible}"
                                                } else {
                                                    "—/${criterion.pointsPossible} pts"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = accent
                                            )
                                        }
                                        Text(
                                            text = criterion.comment,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            val courseStatsPermitted = course?.classStatsPermitted != false
                            val isExplicitlyRestricted = !courseStatsPermitted ||
                                (linkedGradeItem != null && !linkedGradeItem.classStatsPermitted) ||
                                !task.classStatsPermitted
                            val effectiveStats = when {
                                !courseStatsPermitted -> null
                                linkedGradeItem != null && linkedGradeItem.classStatsPermitted -> linkedGradeItem.classStats
                                task.classStatsPermitted -> task.classStats
                                else -> null
                            }
                            if (effectiveStats != null) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                Text(
                                    text = "Permitted Class Stats: Mean ${
                                        String.format(Locale.US, "%.1f", effectiveStats.classAveragePercent)
                                    }% • High ${
                                        effectiveStats.highPercent?.toInt() ?: "—"
                                    }% • Low ${effectiveStats.lowPercent?.toInt() ?: "—"}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else if (isExplicitlyRestricted) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = "Restricted stats",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = linkedGradeItem?.statsRestrictionNote
                                            ?: task.statsRestrictionNote
                                            ?: course?.statsRestrictionNote
                                            ?: "Class statistics are omitted or restricted by the instructor.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Interactive Course Activity Flow (Submission / Discussion / Quiz Web)
            if (!task.isPersonal) {
                item(key = "brightspace-activity-flow") {
                    GroupedSectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when (task.kind) {
                                        TaskKind.DISCUSSION -> "Brightspace Discussion"
                                        TaskKind.QUIZ, TaskKind.EXAM -> "Brightspace ${task.kind.displayLabel}"
                                        else -> "Brightspace Submission"
                                    },
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = brightspaceStatus.displayLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            when (task.kind) {
                                TaskKind.DISCUSSION -> {
                                    val thread = state.fullDiscussionThreadFor(task)
                                    if (thread.isNotEmpty()) {
                                        thread.forEach { reply ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (reply.isOwnReply) {
                                                    colorToken.softTint(isDark)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant
                                                }
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = "${reply.authorName} • ${
                                                            DateMath.formatRelativeTimestamp(
                                                                reply.postedAtMillis,
                                                                now,
                                                                state.timeZone
                                                            )
                                                        }",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (reply.isOwnReply) {
                                                            accent
                                                        } else {
                                                            MaterialTheme.colorScheme.primary
                                                        },
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = reply.body,
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = replyInput,
                                        onValueChange = { replyInput = it },
                                        label = { Text("Add discussion reply (Demo)") },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 2
                                    )
                                    Button(
                                        onClick = {
                                            if (replyInput.isNotBlank()) {
                                                state.addDiscussionReply(task.id, replyInput)
                                                state.submitTaskToBrightspace(task.id, replyInput)
                                                replyInput = ""
                                                focusManager.clearFocus()
                                                feedbackNote = "Discussion reply saved locally in Demo Mode (not posted to Brightspace)."
                                            }
                                        },
                                        enabled = replyInput.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Post Reply (Demo)")
                                    }
                                }

                                TaskKind.QUIZ, TaskKind.EXAM -> {
                                    if (task.requiresLockDownBrowser) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.errorContainer
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Warning,
                                                    contentDescription = "LockDown Browser Required",
                                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(
                                                        text = "Respondus LockDown Browser Required",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                    Text(
                                                        text = "This assessment requires desktop Respondus LockDown Browser and cannot be started inside mobile WebView.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                }
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { state.openQuizWebInViewer(task) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("View Brightspace Restriction Notice in Web Viewer")
                                        }
                                    } else {
                                        Text(
                                            text = "Brightspace quizzes open in the integrated Web Viewer so session forms stay intact while you reference course notes.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = { state.openQuizWebInViewer(task) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Open in Brightspace Web Viewer")
                                        }
                                    }
                                }

                                else -> {
                                    if (submissionRecord?.submittedText != null || submissionRecord?.attachmentName != null) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = colorToken.softTint(isDark)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "Latest Recorded Submission (Local Demo)",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = accent,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                submissionRecord.attachmentName?.let { file ->
                                                    Text(
                                                        text = "Attached file: $file",
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                }
                                                submissionRecord.submittedText?.let { txt ->
                                                    Text(
                                                        text = txt,
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (task.sampleSubmissionFiles.isNotEmpty()) {
                                        Text(
                                            text = "Sample Deliverable File (Demo Picker)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            task.sampleSubmissionFiles.forEach { fileName ->
                                                val chosen = selectedSampleFile == fileName
                                                FilterChip(
                                                    selected = chosen,
                                                    onClick = {
                                                        selectedSampleFile = if (chosen) null else fileName
                                                    },
                                                    label = { Text(fileName, maxLines = 1) },
                                                    leadingIcon = if (chosen) {
                                                        {
                                                            Icon(
                                                                imageVector = Icons.Filled.Check,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    } else null
                                                )
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = draftInput,
                                        onValueChange = { draftInput = it },
                                        label = { Text("Submission notes or comments") },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 3
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                state.saveTaskDraft(task.id, draftInput, selectedSampleFile)
                                                focusManager.clearFocus()
                                                feedbackNote = "Draft saved locally in Demo Mode."
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Save Draft")
                                        }
                                        Button(
                                            onClick = { showSubmitConfirmDialog = true },
                                            enabled = draftInput.isNotBlank() || selectedSampleFile != null,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Submit (Demo)")
                                        }
                                    }

                                    Text(
                                        text = "Demo submission stays strictly on this device until UCM Brightspace API access is approved.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (feedbackNote != null) {
                                Text(
                                    text = feedbackNote!!,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
