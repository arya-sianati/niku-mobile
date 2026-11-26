package com.niku.app.shortcuts

import com.niku.app.data.AcademicSnapshot
import com.niku.app.model.AcademicTask
import com.niku.app.model.Course
import com.niku.app.model.PersistedAppState
import com.niku.app.util.DateMath
import java.util.TimeZone
import java.util.UUID

enum class ForbiddenSystemActionKind {
    GRADE_QUERY,
    FEEDBACK_QUERY,
    COMPLETE_TASK,
    SUBMIT_ASSIGNMENT,
    PROTECTED_QUIZ_ACTION,
    LIVE_ACTIVITY,
    TIMER
}

data class ShortcutTaskSummary(
    val id: String,
    val title: String,
    val courseCode: String?,
    val dueAtMillis: Long,
    val isPersonal: Boolean
)

data class ShortcutCourseCandidate(
    val id: String,
    val code: String,
    val title: String
)

sealed interface SystemActionOutcome {
    data class TaskListResult(
        val count: Int,
        val items: List<ShortcutTaskSummary>,
        val summaryText: String,
        val isPrivacyRedacted: Boolean = false
    ) : SystemActionOutcome

    data class NextDeadlineResult(
        val item: ShortcutTaskSummary?,
        val summaryText: String,
        val isPrivacyRedacted: Boolean = false
    ) : SystemActionOutcome

    data class UnreadUpdatesResult(
        val unreadCount: Int,
        val summaryText: String,
        val isPrivacyRedacted: Boolean = false
    ) : SystemActionOutcome

    data class Navigate(val deepLinkUri: String) : SystemActionOutcome

    data class DisambiguateCourses(
        val candidates: List<ShortcutCourseCandidate>,
        val promptText: String
    ) : SystemActionOutcome

    data class NeedsInput(val promptText: String) : SystemActionOutcome
    data class Unavailable(val reason: String) : SystemActionOutcome
    data class Disabled(val reason: String = "System Shortcuts are disabled in Niku Settings.") : SystemActionOutcome
    data class RequiresAuthentication(val reason: String = "Unlock your device to use this Niku shortcut.") : SystemActionOutcome
    data class Forbidden(val reason: String) : SystemActionOutcome
}

data class PersonalTaskCreateRequest(
    val title: String,
    val description: String,
    val dueAtMillis: Long
)

sealed interface PreparePersonalTaskOutcome {
    data class PendingConfirmation(
        val request: PersonalTaskCreateRequest,
        val idempotencyToken: String,
        val confirmationPrompt: String
    ) : PreparePersonalTaskOutcome

    data class NeedsInput(val promptText: String) : PreparePersonalTaskOutcome
    data class Disabled(val reason: String) : PreparePersonalTaskOutcome
    data class RequiresAuthentication(val reason: String) : PreparePersonalTaskOutcome
}

sealed interface ConfirmPersonalTaskOutcome {
    data class Created(val task: AcademicTask, val summaryText: String) : ConfirmPersonalTaskOutcome
    data class DuplicateIgnored(val existingTaskId: String) : ConfirmPersonalTaskOutcome
    data class Cancelled(val reason: String = "Personal task creation cancelled.") : ConfirmPersonalTaskOutcome
    data class Disabled(val reason: String) : ConfirmPersonalTaskOutcome
    data class RequiresAuthentication(val reason: String) : ConfirmPersonalTaskOutcome
}

/**
 * Pure, deterministic, fake-clock injectable engine for NIKU v0.2.4 System Shortcuts & App Actions.
 * Separates privacy/permission policy, academic queries, navigation actions, and confirmed personal task creation.
 */
class SystemActionEngine(
    private val maxCommittedTokens: Int = 64
) {
    private val committedTokens = LinkedHashMap<String, String>()

    fun isTaskCompleted(task: AcademicTask, persisted: PersistedAppState): Boolean {
        if (task.id in persisted.manualCompletedTaskIds) return true
        if (task.isPersonal) return false
        val effectiveStatus = persisted.taskSubmissions[task.id]?.status ?: task.brightspaceStatus
        return effectiveStatus.isSubmittedOrGraded
    }

    private fun allUnfinishedTasks(
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState
    ): List<AcademicTask> {
        return (snapshot.tasks + persisted.personalTasks)
            .filterNot { isTaskCompleted(it, persisted) }
            .sortedWith(compareBy<AcademicTask> { it.dueAtMillis }.thenBy { it.id })
    }

    private fun checkPolicy(
        persisted: PersistedAppState,
        isDeviceLocked: Boolean,
        requiresUnlock: Boolean
    ): SystemActionOutcome? {
        if (!persisted.systemShortcutsEnabled) {
            return SystemActionOutcome.Disabled()
        }
        if (requiresUnlock && isDeviceLocked && persisted.notificationSettings.hideSensitiveLockScreenDetails) {
            return SystemActionOutcome.RequiresAuthentication()
        }
        return null
    }

    private fun shouldRedactDetails(
        persisted: PersistedAppState,
        isDeviceLocked: Boolean
    ): Boolean = isDeviceLocked && persisted.notificationSettings.hideSensitiveLockScreenDetails

    private fun toSummary(task: AcademicTask): ShortcutTaskSummary = ShortcutTaskSummary(
        id = task.id,
        title = task.title,
        courseCode = task.courseCode,
        dueAtMillis = task.dueAtMillis,
        isPersonal = task.isPersonal
    )

    // 1. Due today
    fun queryDueToday(
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState,
        nowMillis: Long,
        timeZone: TimeZone,
        isDeviceLocked: Boolean = false
    ): SystemActionOutcome {
        checkPolicy(persisted, isDeviceLocked, requiresUnlock = false)?.let { return it }
        val today = DateMath.dayKeyFor(nowMillis, timeZone)
        val matching = allUnfinishedTasks(snapshot, persisted)
            .filter { DateMath.dayKeyFor(it.dueAtMillis, timeZone) == today }

        if (shouldRedactDetails(persisted, isDeviceLocked)) {
            val summary = if (matching.isEmpty()) {
                "You have no items due today."
            } else {
                "You have ${matching.size} item(s) due today. Unlock your device for details."
            }
            return SystemActionOutcome.TaskListResult(
                count = matching.size,
                items = emptyList(),
                summaryText = summary,
                isPrivacyRedacted = true
            )
        }

        val summaries = matching.map(::toSummary)
        val text = if (summaries.isEmpty()) {
            "Nothing due today."
        } else {
            "${summaries.size} due today: ${summaries.joinToString(", ") { it.title }}."
        }
        return SystemActionOutcome.TaskListResult(
            count = summaries.size,
            items = summaries,
            summaryText = text
        )
    }

    // 2. Due tomorrow
    fun queryDueTomorrow(
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState,
        nowMillis: Long,
        timeZone: TimeZone,
        isDeviceLocked: Boolean = false
    ): SystemActionOutcome {
        checkPolicy(persisted, isDeviceLocked, requiresUnlock = false)?.let { return it }
        val tomorrow = DateMath.addDays(DateMath.dayKeyFor(nowMillis, timeZone), 1, timeZone)
        val matching = allUnfinishedTasks(snapshot, persisted)
            .filter { DateMath.dayKeyFor(it.dueAtMillis, timeZone) == tomorrow }

        if (shouldRedactDetails(persisted, isDeviceLocked)) {
            val summary = if (matching.isEmpty()) {
                "You have no items due tomorrow."
            } else {
                "You have ${matching.size} item(s) due tomorrow. Unlock your device for details."
            }
            return SystemActionOutcome.TaskListResult(
                count = matching.size,
                items = emptyList(),
                summaryText = summary,
                isPrivacyRedacted = true
            )
        }

        val summaries = matching.map(::toSummary)
        val text = if (summaries.isEmpty()) {
            "Nothing due tomorrow."
        } else {
            "${summaries.size} due tomorrow: ${summaries.joinToString(", ") { it.title }}."
        }
        return SystemActionOutcome.TaskListResult(
            count = summaries.size,
            items = summaries,
            summaryText = text
        )
    }

    // 3. Next deadline
    fun queryNextDeadline(
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState,
        nowMillis: Long,
        isDeviceLocked: Boolean = false
    ): SystemActionOutcome {
        checkPolicy(persisted, isDeviceLocked, requiresUnlock = false)?.let { return it }
        val next = allUnfinishedTasks(snapshot, persisted)
            .firstOrNull { it.dueAtMillis >= nowMillis }

        if (shouldRedactDetails(persisted, isDeviceLocked)) {
            val text = if (next == null) {
                "All caught up."
            } else {
                "You have an upcoming deadline. Unlock your device for details."
            }
            return SystemActionOutcome.NextDeadlineResult(
                item = null,
                summaryText = text,
                isPrivacyRedacted = next != null
            )
        }

        return if (next == null) {
            SystemActionOutcome.NextDeadlineResult(item = null, summaryText = "All caught up.")
        } else {
            val summary = toSummary(next)
            SystemActionOutcome.NextDeadlineResult(
                item = summary,
                summaryText = "Next deadline: ${summary.title}."
            )
        }
    }

    // 4. Overdue assignments
    fun queryOverdueAssignments(
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState,
        nowMillis: Long,
        isDeviceLocked: Boolean = false
    ): SystemActionOutcome {
        checkPolicy(persisted, isDeviceLocked, requiresUnlock = false)?.let { return it }
        val overdue = allUnfinishedTasks(snapshot, persisted)
            .filter { it.dueAtMillis < nowMillis }

        if (shouldRedactDetails(persisted, isDeviceLocked)) {
            val text = if (overdue.isEmpty()) {
                "No overdue assignments."
            } else {
                "You have ${overdue.size} overdue item(s). Unlock your device for details."
            }
            return SystemActionOutcome.TaskListResult(
                count = overdue.size,
                items = emptyList(),
                summaryText = text,
                isPrivacyRedacted = true
            )
        }

        val summaries = overdue.map(::toSummary)
        val text = if (summaries.isEmpty()) {
            "No overdue assignments."
        } else {
            "${summaries.size} overdue: ${summaries.joinToString(", ") { it.title }}."
        }
        return SystemActionOutcome.TaskListResult(
            count = summaries.size,
            items = summaries,
            summaryText = text
        )
    }

    // 5. Open course by name or code
    fun openCourse(
        query: String?,
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState,
        isDeviceLocked: Boolean = false
    ): SystemActionOutcome {
        checkPolicy(persisted, isDeviceLocked, requiresUnlock = true)?.let { return it }
        val trimmed = query?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return SystemActionOutcome.NeedsInput("Which course would you like to open?")
        }

        val normalizedQuery = normalizeCourseToken(trimmed)
        val exactMatches = snapshot.courses.filter { course ->
            course.id.equals(trimmed, ignoreCase = true) ||
                normalizeCourseToken(course.code) == normalizedQuery ||
                course.title.equals(trimmed, ignoreCase = true)
        }

        val candidates = if (exactMatches.isNotEmpty()) {
            exactMatches
        } else {
            snapshot.courses.filter { course ->
                normalizeCourseToken(course.code).contains(normalizedQuery) ||
                    course.title.contains(trimmed, ignoreCase = true)
            }
        }.sortedWith(compareBy<Course> { it.code }.thenBy { it.id })

        return when (candidates.size) {
            0 -> SystemActionOutcome.Unavailable("No course found matching \"$trimmed\".")
            1 -> SystemActionOutcome.Navigate(SystemShortcutDeepLink.buildCourseUri(candidates.first().id))
            else -> SystemActionOutcome.DisambiguateCourses(
                candidates = candidates.map { ShortcutCourseCandidate(it.id, it.code, it.title) },
                promptText = "Multiple courses match \"$trimmed\". Which one?"
            )
        }
    }

    private fun normalizeCourseToken(value: String): String =
        value.lowercase().replace(Regex("[^a-z0-9]"), "")

    // 6. Search Niku
    fun searchNiku(
        query: String?,
        persisted: PersistedAppState,
        isDeviceLocked: Boolean = false
    ): SystemActionOutcome {
        checkPolicy(persisted, isDeviceLocked, requiresUnlock = true)?.let { return it }
        return SystemActionOutcome.Navigate(SystemShortcutDeepLink.buildSearchUri(query))
    }

    // 7. Add personal task with confirmation & idempotency
    fun defaultPersonalTaskDueMillis(nowMillis: Long, timeZone: TimeZone): Long {
        val tomorrow = DateMath.addDays(DateMath.dayKeyFor(nowMillis, timeZone), 1, timeZone)
        return DateMath.atTimeMillis(tomorrow, 17, 0, timeZone = timeZone)
    }

    fun preparePersonalTask(
        title: String?,
        description: String? = null,
        dueAtMillis: Long? = null,
        persisted: PersistedAppState,
        nowMillis: Long,
        timeZone: TimeZone,
        isDeviceLocked: Boolean = false,
        idempotencyToken: String = UUID.randomUUID().toString()
    ): PreparePersonalTaskOutcome {
        if (!persisted.systemShortcutsEnabled) {
            return PreparePersonalTaskOutcome.Disabled("System Shortcuts are disabled in Niku Settings.")
        }
        if (isDeviceLocked && persisted.notificationSettings.hideSensitiveLockScreenDetails) {
            return PreparePersonalTaskOutcome.RequiresAuthentication("Unlock your device to add a personal task.")
        }
        val trimmedTitle = title?.trim().orEmpty()
        if (trimmedTitle.isEmpty()) {
            return PreparePersonalTaskOutcome.NeedsInput("What should the personal task be titled?")
        }
        val resolvedDue = dueAtMillis ?: defaultPersonalTaskDueMillis(nowMillis, timeZone)
        val request = PersonalTaskCreateRequest(
            title = trimmedTitle,
            description = description?.trim().orEmpty(),
            dueAtMillis = resolvedDue
        )
        return PreparePersonalTaskOutcome.PendingConfirmation(
            request = request,
            idempotencyToken = idempotencyToken,
            confirmationPrompt = "Add personal task \"${request.title}\"?"
        )
    }

    fun confirmPersonalTask(
        request: PersonalTaskCreateRequest,
        idempotencyToken: String,
        confirmed: Boolean,
        persisted: PersistedAppState,
        isDeviceLocked: Boolean = false,
        onCreateTask: (title: String, description: String, dueAtMillis: Long) -> AcademicTask
    ): ConfirmPersonalTaskOutcome {
        if (!persisted.systemShortcutsEnabled) {
            return ConfirmPersonalTaskOutcome.Disabled("System Shortcuts are disabled in Niku Settings.")
        }
        if (isDeviceLocked && persisted.notificationSettings.hideSensitiveLockScreenDetails) {
            return ConfirmPersonalTaskOutcome.RequiresAuthentication("Unlock your device to add a personal task.")
        }
        if (!confirmed) {
            return ConfirmPersonalTaskOutcome.Cancelled()
        }
        committedTokens[idempotencyToken]?.let { existingId ->
            return ConfirmPersonalTaskOutcome.DuplicateIgnored(existingId)
        }
        val created = onCreateTask(request.title, request.description, request.dueAtMillis)
        recordCommittedToken(idempotencyToken, created.id)
        return ConfirmPersonalTaskOutcome.Created(
            task = created,
            summaryText = "Added personal task \"${created.title}\"."
        )
    }

    private fun recordCommittedToken(token: String, taskId: String) {
        if (committedTokens.size >= maxCommittedTokens) {
            val oldest = committedTokens.keys.firstOrNull()
            if (oldest != null) {
                committedTokens.remove(oldest)
            }
        }
        committedTokens[token] = taskId
    }

    // 8. Unread academic updates count
    fun queryUnreadUpdatesCount(
        unreadCount: Int,
        persisted: PersistedAppState,
        isDeviceLocked: Boolean = false
    ): SystemActionOutcome {
        checkPolicy(persisted, isDeviceLocked, requiresUnlock = false)?.let { return it }
        val safeCount = unreadCount.coerceAtLeast(0)
        val redacted = shouldRedactDetails(persisted, isDeviceLocked)
        val text = when {
            redacted && safeCount > 0 -> "You have $safeCount unread academic update(s). Unlock your device for details."
            safeCount == 0 -> "No unread academic updates."
            safeCount == 1 -> "1 unread academic update."
            else -> "$safeCount unread academic updates."
        }
        return SystemActionOutcome.UnreadUpdatesResult(
            unreadCount = safeCount,
            summaryText = text,
            isPrivacyRedacted = redacted
        )
    }

    // Forbidden actions (hard-blocked)
    fun executeForbiddenAction(kind: ForbiddenSystemActionKind): SystemActionOutcome.Forbidden {
        val reason = when (kind) {
            ForbiddenSystemActionKind.GRADE_QUERY,
            ForbiddenSystemActionKind.FEEDBACK_QUERY ->
                "Grade and feedback queries are not available via System Shortcuts."
            ForbiddenSystemActionKind.COMPLETE_TASK ->
                "Tasks cannot be marked complete via System Shortcuts."
            ForbiddenSystemActionKind.SUBMIT_ASSIGNMENT ->
                "Assignments cannot be submitted via System Shortcuts."
            ForbiddenSystemActionKind.PROTECTED_QUIZ_ACTION ->
                "Protected quiz actions are not available via System Shortcuts."
            ForbiddenSystemActionKind.LIVE_ACTIVITY,
            ForbiddenSystemActionKind.TIMER ->
                "Timers and Live Activities are not supported."
        }
        return SystemActionOutcome.Forbidden(reason)
    }
}
