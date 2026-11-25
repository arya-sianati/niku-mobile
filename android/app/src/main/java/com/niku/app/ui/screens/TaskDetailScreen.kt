package com.niku.app.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.niku.app.model.AcademicTask
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.ContentType
import com.niku.app.model.CourseColorToken
import com.niku.app.model.SelectedSubmissionFile
import com.niku.app.model.SubmissionType
import com.niku.app.model.TaskKind
import com.niku.app.model.TaskReminderOverride
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.platform.NikuHapticEvent
import com.niku.app.platform.rememberNikuHaptics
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
import com.niku.app.util.QuizBrowserAdapter
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(
    task: AcademicTask,
    state: NikuStateHolder,
    hasMinimizedBar: Boolean = false,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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

    val draftFiles = state.getDraftFiles(task.id)

    var draftInput by remember(task.id, submissionRecord?.draftText) {
        mutableStateOf(submissionRecord?.draftText ?: "")
    }
    var replyInput by remember(task.id) { mutableStateOf("") }
    var feedbackNote by remember(task.id) { mutableStateOf<String?>(null) }
    var submissionErrorMessage by remember(task.id) { mutableStateOf<String?>(null) }
    var isSubmitting by remember(task.id) { mutableStateOf(false) }
    var uploadProgress by remember(task.id) { mutableStateOf(0f) }
    var uploadStatusText by remember(task.id) { mutableStateOf("") }
    var showSubmitConfirmDialog by remember(task.id) { mutableStateOf(false) }
    var showLockDownDialog by remember(task.id) { mutableStateOf(false) }
    var showReminderOverrideDialog by remember(task.id) { mutableStateOf(false) }
    var previewFile by remember(task.id) { mutableStateOf<SelectedSubmissionFile?>(null) }
    val haptics = rememberNikuHaptics(state.persisted.hapticsEnabled)

    var cameraTempUri by remember { mutableStateOf<Uri?>(null) }
    var cameraTempFile by remember { mutableStateOf<File?>(null) }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val (name, size) = resolveFileInfo(context, uri)
            state.addDraftFile(
                task.id,
                SelectedSubmissionFile(
                    name = name,
                    sizeBytes = size,
                    uriString = uri.toString(),
                    mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
                )
            )
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris: List<Uri> ->
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val (name, size) = resolveFileInfo(context, uri)
            state.addDraftFile(
                task.id,
                SelectedSubmissionFile(
                    name = name.ifBlank { "Photo_${System.currentTimeMillis()}.jpg" },
                    sizeBytes = size.coerceAtLeast(1024L),
                    uriString = uri.toString(),
                    mimeType = "image/jpeg"
                )
            )
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        if (success && cameraTempFile != null) {
            val file = cameraTempFile!!
            state.addDraftFile(
                task.id,
                SelectedSubmissionFile(
                    name = file.name,
                    sizeBytes = file.length().coerceAtLeast(1024L),
                    uriString = cameraTempUri?.toString(),
                    mimeType = "image/jpeg",
                    localCachePath = file.absolutePath
                )
            )
        }
    }

    fun launchCamera() {
        try {
            val temp = File.createTempFile("niku_cam_${System.currentTimeMillis()}_", ".jpg", context.cacheDir)
            cameraTempFile = temp
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                temp
            )
            cameraTempUri = uri
            cameraLauncher.launch(uri)
        } catch (_: Exception) {
            val fallback = SelectedSubmissionFile(
                name = "Captured_Work_${System.currentTimeMillis()}.jpg",
                sizeBytes = 1_850_000L,
                mimeType = "image/jpeg"
            )
            state.addDraftFile(task.id, fallback)
        }
    }

    fun executeSubmission() {
        scope.launch {
            isSubmitting = true
            submissionErrorMessage = null
            uploadProgress = 0.1f
            uploadStatusText = "Connecting to Brightspace Dropbox..."

            val result = state.submitAssignmentFiles(
                taskId = task.id,
                comments = draftInput,
                files = draftFiles,
                onProgress = { progress, status ->
                    uploadProgress = progress
                    uploadStatusText = status
                }
            )

            isSubmitting = false
            if (result.isSuccess) {
                val response = result.getOrThrow()
                feedbackNote = response.feedbackMessage
                showSubmitConfirmDialog = false
                focusManager.clearFocus()
            } else {
                submissionErrorMessage = result.exceptionOrNull()?.message ?: "Submission failed. Tap retry."
            }
        }
    }

    if (showLockDownDialog) {
        AlertDialog(
            onDismissRequest = { showLockDownDialog = false },
            title = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text("LockDown Browser Required")
                }
            },
            text = {
                Text(
                    "This assessment requires Respondus LockDown Browser and cannot be taken inside mobile or standard system browsers.\n\nPlease open this quiz on a lab computer or desktop system with Respondus LockDown Browser installed."
                )
            },
            confirmButton = {
                Button(onClick = { showLockDownDialog = false }) {
                    Text("Understood")
                }
            }
        )
    }

    if (previewFile != null) {
        val file = previewFile!!
        val isImage = file.mimeType.startsWith("image/") ||
            file.name.endsWith(".jpg", ignoreCase = true) ||
            file.name.endsWith(".jpeg", ignoreCase = true) ||
            file.name.endsWith(".png", ignoreCase = true) ||
            file.name.endsWith(".webp", ignoreCase = true) ||
            file.name.endsWith(".bmp", ignoreCase = true) ||
            file.name.endsWith(".heic", ignoreCase = true)

        if (isImage) {
            ImageAttachmentPreviewDialog(
                file = file,
                onDismiss = { previewFile = null }
            )
        } else {
            OtherAttachmentPreviewDialog(
                file = file,
                context = context,
                onDismiss = { previewFile = null }
            )
        }
    }

    if (showReminderOverrideDialog) {
        val currentOverride = state.persisted.taskReminderOverrides[task.id] ?: TaskReminderOverride()
        val currentOffsets = currentOverride.customOffsetsMinutes
            ?: state.persisted.notificationSettings.offsetsFor(task.kind)
        AlertDialog(
            onDismissRequest = { showReminderOverrideDialog = false },
            title = { Text("Reminder Override") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mute this activity", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = currentOverride.isMuted,
                            onCheckedChange = { muted ->
                                haptics(NikuHapticEvent.SELECTION)
                                state.setTaskReminderOverride(
                                    task.id,
                                    currentOverride.copy(isMuted = muted)
                                )
                            }
                        )
                    }
                    if (!currentOverride.isMuted) {
                        Text(
                            "Lead-time reminders:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(15 to "15m", 30 to "30m", 60 to "1h", 120 to "2h", 1440 to "24h", 10080 to "7d")
                                .forEach { (minutes, label) ->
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
                                            state.setTaskReminderOverride(
                                                task.id,
                                                currentOverride.copy(customOffsetsMinutes = updated)
                                            )
                                        },
                                        label = { Text("$label before") }
                                    )
                                }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    haptics(NikuHapticEvent.SUCCESS)
                    showReminderOverrideDialog = false
                }) { Text("Done") }
            },
            dismissButton = {
                TextButton(onClick = {
                    haptics(NikuHapticEvent.LIGHT_INTERACTION)
                    state.setTaskReminderOverride(task.id, null)
                    showReminderOverrideDialog = false
                }) { Text("Reset Default") }
            }
        )
    }

    if (showSubmitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showSubmitConfirmDialog = false },
            title = { Text("Submit Assignment?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "You are submitting ${if (draftFiles.isNotEmpty()) "${draftFiles.size} attached file(s)" else "your submission comments"} for \"${task.title}\"."
                    )
                    Text(
                        "Target: POST /d2l/api/le/1.67/${task.courseId ?: "org"}/dropbox/folders/${task.dropboxFolderId ?: task.id}/submissions/mysubmissions/",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Demo Mode: This simulates submission cleanly without claiming real upload to Brightspace.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { executeSubmission() },
                    enabled = !isSubmitting
                ) {
                    Text(if (isSubmitting) "Submitting..." else "Confirm & Submit (Demo)")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSubmitConfirmDialog = false },
                    enabled = !isSubmitting
                ) {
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

            // 1b. Reminder Override
            item(key = "task-reminder-override") {
                val override = state.persisted.taskReminderOverrides[task.id]
                val effectiveOffsets = override?.customOffsetsMinutes
                    ?: state.persisted.notificationSettings.offsetsFor(task.kind)
                GroupedSectionCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reminders",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = when {
                                    override?.isMuted == true -> "Muted for this activity"
                                    override?.customOffsetsMinutes != null ->
                                        "Custom: ${effectiveOffsets.joinToString(", ") { formatMinutesLabel(it) }}"
                                    else ->
                                        "Default: ${effectiveOffsets.joinToString(", ") { formatMinutesLabel(it) }}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { showReminderOverrideDialog = true }) {
                            Text("Customize")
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
                                                    .padding(14.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Warning,
                                                    contentDescription = "LockDown Browser Required",
                                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(
                                                        text = "Respondus LockDown Browser Required",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = "This assessment requires desktop Respondus LockDown Browser and cannot be started inside mobile or standard system browsers.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                }
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { showLockDownDialog = true },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Launch Quiz (Guard Active)")
                                        }
                                    } else {
                                        val launchUrl = QuizBrowserAdapter.buildQuizLaunchUrl(
                                            state.institution.host,
                                            task.courseId,
                                            task.id
                                        )
                                        Text(
                                            text = "Assessment launches in Niku's dockable browser with session persistence.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = {
                                                state.openQuizWebInViewer(task)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Launch In-App Assessment")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                QuizBrowserAdapter.launchQuizInBrowser(
                                                    context = context,
                                                    url = launchUrl,
                                                    toolbarColorArgb = colorToken.argb.toInt()
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Open External Browser")
                                        }
                                    }
                                }

                                else -> {
                                    if (submissionRecord != null) {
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
                                                if (submissionRecord.submittedFiles.isNotEmpty()) {
                                                    Text(
                                                        text = "Submitted Files (${submissionRecord.submittedFiles.size}):",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                    submissionRecord.submittedFiles.forEach { file ->
                                                        Text(
                                                            text = "• ${file.name} (${file.formattedSize})",
                                                            style = MaterialTheme.typography.bodySmall
                                                        )
                                                    }
                                                } else if (submissionRecord.attachmentName != null) {
                                                    Text(
                                                        text = "Attached file: ${submissionRecord.attachmentName}",
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                }
                                                val textContent = submissionRecord.submissionComments ?: submissionRecord.submittedText
                                                if (!textContent.isNullOrBlank()) {
                                                    Text(
                                                        text = "Comments: $textContent",
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    when (task.submissionType) {
                                        SubmissionType.ON_PAPER -> {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(14.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = "On-Paper Submission",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "This assignment must be handed in physically (in class or at the instructor's office). Online file upload is not accepted for this deliverable.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }

                                        SubmissionType.OBSERVED_IN_PERSON -> {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(14.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = "Observed in Person",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "This assignment is evaluated directly during your scheduled lab or seminar presentation. No file upload is required.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }

                                        else -> {
                                            if (submissionRecord != null && !task.allowsResubmission) {
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(14.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Lock,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            Text(
                                                                text = "Resubmission Restricted",
                                                                style = MaterialTheme.typography.labelLarge,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                            Text(
                                                                text = task.resubmissionPolicyNote ?: "This deliverable permits a single submission only. Further uploads are restricted by course policy.",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                            } else {
                                                val allowsFiles = task.submissionType.allowsFileUpload

                                                if (allowsFiles) {
                                                    Text(
                                                        text = if (submissionRecord != null) "Resubmit Assignment" else "Native File Upload",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (submissionRecord != null) {
                                                        Text(
                                                            text = task.resubmissionPolicyNote ?: "Resubmission permitted prior to deadline. Uploading revised files replaces your earlier submission.",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }

                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                    color = MaterialTheme.colorScheme.surface
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(12.dp),
                                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Text(
                                                            text = "Choose submission files via system file picker, photos, or camera capture:",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )

                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            OutlinedButton(
                                                                onClick = {
                                                                    documentPicker.launch(arrayOf("*/*"))
                                                                },
                                                                modifier = Modifier.weight(1f),
                                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                                            ) {
                                                                Text("Browse Files", style = MaterialTheme.typography.labelSmall)
                                                            }

                                                            OutlinedButton(
                                                                onClick = {
                                                                    photoPicker.launch(
                                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                                                    )
                                                                },
                                                                modifier = Modifier.weight(1f),
                                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = NikuIcons.Photo,
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                                Spacer(Modifier.width(4.dp))
                                                                Text("Photos", style = MaterialTheme.typography.labelSmall)
                                                            }

                                                            OutlinedButton(
                                                                onClick = {
                                                                    launchCamera()
                                                                },
                                                                modifier = Modifier.weight(1f),
                                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = NikuIcons.Camera,
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                                Spacer(Modifier.width(4.dp))
                                                                Text("Camera", style = MaterialTheme.typography.labelSmall)
                                                            }
                                                        }

                                                        if (task.sampleSubmissionFiles.isNotEmpty()) {
                                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                Text(
                                                                    text = "Sample Deliverables (Tap to stage):",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                                FlowRow(
                                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                                ) {
                                                                    task.sampleSubmissionFiles.forEach { fileName ->
                                                                        val alreadyStaged = draftFiles.any { it.name == fileName }
                                                                        FilterChip(
                                                                            selected = alreadyStaged,
                                                                            onClick = {
                                                                                if (alreadyStaged) {
                                                                                    val match = draftFiles.firstOrNull { it.name == fileName }
                                                                                    if (match != null) {
                                                                                        state.removeDraftFile(task.id, match.id)
                                                                                    }
                                                                                } else {
                                                                                    state.addDraftFile(
                                                                                        task.id,
                                                                                        SelectedSubmissionFile(
                                                                                            name = fileName,
                                                                                            sizeBytes = 245_000L,
                                                                                            mimeType = if (fileName.endsWith(".pdf")) "application/pdf" else "application/octet-stream"
                                                                                        )
                                                                                    )
                                                                                }
                                                                            },
                                                                            label = { Text(fileName, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                                                                            leadingIcon = if (alreadyStaged) {
                                                                                {
                                                                                    Icon(
                                                                                        imageVector = Icons.Filled.Check,
                                                                                        contentDescription = null,
                                                                                        modifier = Modifier.size(14.dp)
                                                                                    )
                                                                                }
                                                                            } else null
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                if (draftFiles.isNotEmpty()) {
                                                    Text(
                                                        text = "Staged Files (${draftFiles.size})",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                    )

                                                    draftFiles.forEach { file ->
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                            color = MaterialTheme.colorScheme.surfaceVariant
                                                        ) {
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Text(
                                                                        text = file.name,
                                                                        style = MaterialTheme.typography.bodyMedium,
                                                                        fontWeight = FontWeight.Medium,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                    Text(
                                                                        text = "${file.formattedSize} • ${file.mimeType.substringAfterLast('/')}",
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                    )
                                                                }
                                                                val isPdf = file.mimeType == "application/pdf" || file.name.endsWith(".pdf", ignoreCase = true)
                                                                IconButton(onClick = {
                                                                    if (isPdf) {
                                                                        state.viewerManager.open(
                                                                            ViewerItem(
                                                                                id = "task-preview-${file.id}",
                                                                                title = file.name,
                                                                                subtitle = "Staged Attachment (${file.formattedSize})",
                                                                                kind = ViewerKind.PDF,
                                                                                courseColorToken = course?.defaultColorToken ?: CourseColorToken.COBALT,
                                                                                sourceReference = file.uriString ?: file.localCachePath ?: file.name,
                                                                                summary = "Staged assignment attachment for ${task.title}",
                                                                                pdfPages = listOf(
                                                                                    "Staged Submission Document: ${file.name}\nSize: ${file.formattedSize}\nAssignment: ${task.title}\nCourse: ${task.courseCode ?: "Niku"}\n\nContinuous PDF Viewer active."
                                                                                )
                                                                            )
                                                                        )
                                                                    } else {
                                                                        previewFile = file
                                                                    }
                                                                }) {
                                                                    Icon(
                                                                        imageVector = Icons.Filled.PlayArrow,
                                                                        contentDescription = "Preview ${file.name}",
                                                                        tint = MaterialTheme.colorScheme.primary
                                                                    )
                                                                }
                                                                IconButton(onClick = { state.removeDraftFile(task.id, file.id) }) {
                                                                    Icon(
                                                                        imageVector = Icons.Filled.Delete,
                                                                        contentDescription = "Remove",
                                                                        tint = MaterialTheme.colorScheme.error
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            } else {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.surfaceVariant
                                                ) {
                                                    Text(
                                                        text = "Text-Only Submission: Online text responses or comments are accepted. File uploads are disabled for this assignment.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(12.dp)
                                                    )
                                                }
                                            }

                                            OutlinedTextField(
                                                value = draftInput,
                                                onValueChange = { draftInput = it },
                                                label = { Text(if (allowsFiles) "Optional submission notes or comments" else "Enter your submission text") },
                                                modifier = Modifier.fillMaxWidth(),
                                                minLines = 3
                                            )

                                            if (isSubmitting) {
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    LinearProgressIndicator(
                                                        progress = { uploadProgress },
                                                        modifier = Modifier.fillMaxWidth()
                                                    )
                                                    Text(
                                                        text = uploadStatusText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }

                                            if (submissionErrorMessage != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.errorContainer
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Text(
                                                            text = submissionErrorMessage!!,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Button(
                                                            onClick = { executeSubmission() }
                                                        ) {
                                                            Text("Retry")
                                                        }
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        state.saveTaskDraft(task.id, draftInput, null)
                                                        focusManager.clearFocus()
                                                        feedbackNote = "Draft saved locally."
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                    enabled = !isSubmitting
                                                ) {
                                                    Text("Save Draft")
                                                }
                                                Button(
                                                    onClick = { showSubmitConfirmDialog = true },
                                                    enabled = !isSubmitting && (draftFiles.isNotEmpty() || draftInput.isNotBlank()),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(if (isSubmitting) "Submitting..." else if (submissionRecord != null) "Upload Revised Work (Demo)" else "Submit (Demo)")
                                                }
                                            }

                                            Text(
                                                text = "Local demo simulates Brightspace submission and stores records locally in Niku.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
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

private fun resolveFileInfo(context: Context, uri: Uri): Pair<String, Long> {
    var name = "attachment"
    var size = 0L
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIndex != -1 && !cursor.isNull(nameIndex)) {
                    name = cursor.getString(nameIndex)
                }
                if (sizeIndex != -1 && !cursor.isNull(sizeIndex)) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }
    } catch (_: Exception) {
    }
    if (name == "attachment") {
        name = uri.lastPathSegment ?: "attachment"
    }
    return Pair(name, size)
}

@Composable
private fun ImageAttachmentPreviewDialog(
    file: SelectedSubmissionFile,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var panOffsetY by remember { mutableFloatStateOf(0f) }

    val decodedBitmap = remember(file) {
        runCatching {
            val uri = file.uriString?.let { Uri.parse(it) }
            val inputStream = when {
                uri != null -> context.contentResolver.openInputStream(uri)
                file.localCachePath != null -> java.io.FileInputStream(java.io.File(file.localCachePath))
                else -> null
            }
            inputStream?.use { stream ->
                val bytes = stream.readBytes()
                val orientation = runCatching {
                    java.io.ByteArrayInputStream(bytes).use { bais ->
                        val exif = ExifInterface(bais)
                        exif.getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    }
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp != null) {
                    val matrix = Matrix()
                    when (orientation) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                    }
                    if (!matrix.isIdentity) {
                        Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                    } else {
                        bmp
                    }
                } else null
            }
        }.getOrNull()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top control bar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${file.formattedSize} • ${if (decodedBitmap != null) "${decodedBitmap.width} × ${decodedBitmap.height}" else file.mimeType}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { zoomScale = (zoomScale - 0.25f).coerceAtLeast(0.5f) }) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Zoom out")
                            }
                            Text(
                                text = "${(zoomScale * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            IconButton(onClick = { zoomScale = (zoomScale + 0.25f).coerceAtMost(3.0f) }) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Zoom in")
                            }
                            TextButton(onClick = {
                                zoomScale = 1f
                                panOffsetX = 0f
                                panOffsetY = 0f
                            }) {
                                Text("Reset")
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.Close, contentDescription = "Close preview")
                            }
                        }
                    }
                }

                // Image display container
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.9f))
                        .clipToBounds(),
                    contentAlignment = Alignment.Center
                ) {
                    if (decodedBitmap != null) {
                        Image(
                            bitmap = decodedBitmap.asImageBitmap(),
                            contentDescription = file.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = zoomScale,
                                    scaleY = zoomScale,
                                    translationX = panOffsetX,
                                    translationY = panOffsetY
                                )
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Unable to decode image preview directly.",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(onClick = {
                                val uri = file.uriString?.let { Uri.parse(it) }
                                if (uri != null) {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, file.mimeType)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching { context.startActivity(intent) }
                                }
                            }) {
                                Text("Open in External Viewer")
                            }
                        }
                    }
                }

                // Bottom bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Staged for assignment submission",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onDismiss) {
                        Text("Dismiss")
                    }
                }
            }
        }
    }
}

@Composable
private fun OtherAttachmentPreviewDialog(
    file: SelectedSubmissionFile,
    context: Context,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Size: ${file.formattedSize}", style = MaterialTheme.typography.bodyMedium)
                Text("MIME Type: ${file.mimeType}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (file.localCachePath != null) {
                    Text("Local path: ${file.localCachePath}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "Staged assignment submission file. Tap \"Open in External App\" to view with your device's default application.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val uri = file.uriString?.let { Uri.parse(it) }
                    if (uri != null) {
                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, file.mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(viewIntent, "Open ${file.name}"))
                        }
                    }
                    onDismiss()
                }
            ) {
                Text("Open in External App")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
