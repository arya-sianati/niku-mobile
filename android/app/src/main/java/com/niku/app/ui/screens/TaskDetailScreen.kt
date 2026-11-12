package com.niku.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.niku.app.model.AcademicTask
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.CourseColorToken
import com.niku.app.model.TaskKind
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.BrightspaceStatusPill
import com.niku.app.ui.components.CourseBadgePill
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.TaskKindBadge
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.toColor
import com.niku.app.util.DateMath

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailScreen(
    task: AcademicTask,
    state: NikuStateHolder,
    onBack: () -> Unit
) {
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val colorToken = if (task.isPersonal) {
        CourseColorToken.INDIGO
    } else {
        state.courseColor(task.courseId)
    }
    val now = state.nowMillis()
    val isManualDone = state.isManuallyCompleted(task.id)
    val brightspaceStatus = state.effectiveBrightspaceStatus(task)
    val submissionRecord = state.submissionRecordFor(task.id)
    val course = state.courseById(task.courseId)

    var draftInput by remember(task.id, submissionRecord?.draftText) {
        mutableStateOf(submissionRecord?.draftText ?: "")
    }
    var replyInput by remember(task.id) { mutableStateOf("") }
    var feedbackNote by remember(task.id) { mutableStateOf<String?>(null) }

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
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "task-summary") {
                GroupedSectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CourseBadgePill(
                                label = task.courseCode ?: "Personal",
                                colorToken = colorToken,
                                isDark = isDark
                            )
                            TaskKindBadge(kind = task.kind)
                            if (!task.isPersonal) {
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
                                text = "Points: ${task.pointsPossible.toInt()}",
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

            if (task.description.isNotBlank()) {
                item(key = "task-desc") {
                    GroupedSectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Instructions & Notes",
                                style = MaterialTheme.typography.titleSmall,
                                color = colorToken.toColor()
                            )
                            Text(
                                text = task.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!task.submissionHint.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Format: ${task.submissionHint}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Personal Planner Manual Checklist — strictly separate from Brightspace status!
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

            // Brightspace Submission / Discussion Section (for course tasks only)
            if (!task.isPersonal) {
                item(key = "brightspace-submission") {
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
                                    text = if (task.kind == TaskKind.DISCUSSION) {
                                        "Brightspace Discussion"
                                    } else {
                                        "Brightspace Submission"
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

                            if (task.kind == TaskKind.DISCUSSION) {
                                val replies = state.discussionRepliesFor(task.id)
                                if (replies.isNotEmpty()) {
                                    replies.forEach { reply ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "${reply.authorName} • ${DateMath.formatRelativeTimestamp(reply.postedAtMillis, now, state.timeZone)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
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
                                            feedbackNote = "Demo reply posted locally."
                                        }
                                    },
                                    enabled = replyInput.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Post Reply")
                                }
                            } else if (brightspaceStatus == BrightspaceSubmissionStatus.GRADED) {
                                Text(
                                    text = "This activity has already been graded in Brightspace.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                OutlinedTextField(
                                    value = draftInput,
                                    onValueChange = { draftInput = it },
                                    label = { Text("Submission notes / draft (Demo)") },
                                    modifier = Modifier.fillMaxWidth(),
                                    minLines = 3
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            state.saveTaskDraft(task.id, draftInput)
                                            feedbackNote = "Draft saved locally."
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Save Draft")
                                    }
                                    Button(
                                        onClick = {
                                            state.submitTaskToBrightspace(
                                                task.id,
                                                draftInput.ifBlank { "Submitted via Niku Demo Mode" }
                                            )
                                            feedbackNote = "Demo submission recorded (official API pending)."
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Submit Demo")
                                    }
                                }
                            }

                            if (feedbackNote != null) {
                                Text(
                                    text = feedbackNote!!,
                                    style = MaterialTheme.typography.bodySmall,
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
