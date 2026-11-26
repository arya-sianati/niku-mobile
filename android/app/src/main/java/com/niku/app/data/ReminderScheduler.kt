package com.niku.app.data

import com.niku.app.model.AcademicNotification
import com.niku.app.model.AcademicTask
import com.niku.app.model.ClassSession
import com.niku.app.model.CourseNotificationPreference
import com.niku.app.model.DeepLinkTarget
import com.niku.app.model.NotificationCategory
import com.niku.app.model.NotificationFilterMode
import com.niku.app.model.NotificationSettings
import com.niku.app.model.SnoozedReminderRecord
import com.niku.app.model.TaskKind
import com.niku.app.model.TaskReminderOverride
import com.niku.app.util.DateMath
import java.util.Calendar
import java.util.TimeZone

sealed class ReminderPlanResult {
    abstract val taskId: String
    abstract val taskTitle: String
    abstract val courseCode: String?
    abstract val dueAtMillis: Long

    data class Scheduled(
        override val taskId: String,
        override val taskTitle: String,
        override val courseCode: String?,
        override val dueAtMillis: Long,
        val triggerAtMillis: Long,
        val adjustedForQuietHours: Boolean,
        val note: String
    ) : ReminderPlanResult()

    data class Skipped(
        override val taskId: String,
        override val taskTitle: String,
        override val courseCode: String?,
        override val dueAtMillis: Long,
        val reason: String
    ) : ReminderPlanResult()
}

data class LocalReminderPreview(
    val title: String,
    val body: String,
    val courseCode: String?,
    val scheduledLabel: String,
    val dueLabel: String,
    val quietHoursNote: String?,
    val publicTitle: String = "Academic Reminder",
    val publicBody: String = "Open Niku to view details."
)

enum class ScheduledReminderKind {
    MORNING_SUMMARY,
    DEADLINE_OFFSET,
    GROUPED_DEADLINE,
    SNOOZED,
    CLASS_SESSION
}

data class ScheduledNotificationSpec(
    val id: String,
    val kind: ScheduledReminderKind,
    val fireAtMillis: Long,
    val dueAtMillis: Long?,
    val taskIds: List<String>,
    val courseCode: String?,
    val title: String,
    val body: String,
    val publicTitle: String,
    val publicBody: String,
    val isImportant: Boolean,
    val adjustedForQuietHours: Boolean,
    val note: String,
    val deepLinkRoute: String,
    val supportsSnooze: Boolean
)

data class ReconciledReminderSchedule(
    val specs: List<ScheduledNotificationSpec>,
    val skippedReasons: Map<String, String> = emptyMap()
)

sealed class SnoozeEvaluation {
    data class Valid(val record: SnoozedReminderRecord) : SnoozeEvaluation()
    data class Rejected(val reason: String) : SnoozeEvaluation()
}

data class DeliveryRequest(
    val specId: String,
    val kind: ScheduledReminderKind,
    val scheduledFireAtMillis: Long,
    val scheduledDueAtMillis: Long?,
    val taskIds: List<String> = emptyList()
)

sealed class DeliveryValidationResult {
    data class Deliver(val spec: ScheduledNotificationSpec) : DeliveryValidationResult()
    data class Suppress(val reason: String) : DeliveryValidationResult()
}

data class AcademicUpdateDeliverySpec(
    val notificationId: String,
    val courseId: String,
    val courseCode: String,
    val title: String,
    val body: String,
    val publicTitle: String,
    val publicBody: String,
    val hideSensitiveLockScreenDetails: Boolean,
    val isImportant: Boolean,
    val deepLinkRoute: String
)

data class AcademicUpdateDeliveryPlan(
    val deliveredUpdateIds: Set<String>,
    val initialized: Boolean,
    val deliveries: List<AcademicUpdateDeliverySpec>
)

private data class CandidateDeadlineItem(
    val task: AcademicTask,
    val fireAtMillis: Long,
    val offsetLabel: String,
    val adjustedForQuietHours: Boolean,
    val note: String,
    val isImportant: Boolean
)

/**
 * Pure-Kotlin deterministic reminder planning, quiet-hours, grouping, snooze, and reconciliation engine.
 * Hard safety invariants:
 * 1. A reminder is NEVER scheduled at or after a task's deadline.
 * 2. A reminder is NEVER scheduled in the past (no retroactive floods).
 * 3. When quiet hours are enabled, reminders NEVER fall inside the quiet window.
 */
object ReminderScheduler {

    private const val ONE_MINUTE_MS = 60L * 1000L
    private const val FIVE_MINUTES_MS = 5L * ONE_MINUTE_MS
    private const val TWO_HOURS_MS = 2L * 60L * ONE_MINUTE_MS
    private const val SEVEN_DAYS_MS = 7L * 24L * 60L * ONE_MINUTE_MS

    fun isInQuietHours(
        timestampMillis: Long,
        settings: NotificationSettings,
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): Boolean {
        if (!settings.quietHoursEnabled) return false
        val tod = DateMath.timeOfDayFor(timestampMillis, timeZone)
        val minuteOfDay = tod.minutesSinceMidnight
        val start = settings.quietHoursStartHour * 60 + settings.quietHoursStartMinute
        val end = settings.quietHoursEndHour * 60 + settings.quietHoursEndMinute
        if (start == end) return false
        return if (start < end) {
            minuteOfDay in start until end
        } else {
            // Overnight window such as 22:00 -> 07:00
            minuteOfDay >= start || minuteOfDay < end
        }
    }

    /**
     * Full v0.2.2 deterministic reconciliation across:
     * - Morning Academic Summary (overdue, due today, next 7 days)
     * - Multi-offset Deadline & Personal Task reminders (with grouping & overrides)
     * - Snoozed reminders
     * - Optional Class Session reminders
     */
    fun reconcileSchedule(
        tasks: List<AcademicTask>,
        settings: NotificationSettings,
        nowMillis: Long,
        isTaskCompleted: (AcademicTask) -> Boolean,
        taskOverrides: Map<String, TaskReminderOverride> = emptyMap(),
        coursePreferences: Map<String, CourseNotificationPreference> = emptyMap(),
        snoozedReminders: List<SnoozedReminderRecord> = emptyList(),
        classSessions: List<ClassSession> = emptyList(),
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): ReconciledReminderSchedule {
        if (!settings.enabled) {
            return ReconciledReminderSchedule(specs = emptyList())
        }

        val specs = mutableListOf<ScheduledNotificationSpec>()
        val skipped = linkedMapOf<String, String>()

        // 1. Morning Academic Summary
        if (settings.morningSummaryEnabled) {
            planMorningSummary(
                tasks = tasks,
                settings = settings,
                nowMillis = nowMillis,
                isTaskCompleted = isTaskCompleted,
                taskOverrides = taskOverrides,
                coursePreferences = coursePreferences,
                timeZone = timeZone
            )?.let { specs.add(it) }
        }

        // 2. Academic & Personal Deadline Reminders
        if (settings.deadlineRemindersEnabled) {
            val candidates = mutableListOf<CandidateDeadlineItem>()
            for (task in tasks.sortedBy { it.dueAtMillis }) {
                if (isTaskCompleted(task)) {
                    skipped[task.id] = "Task is completed or submitted"
                    continue
                }
                if (task.dueAtMillis <= nowMillis) {
                    // Overdue items appear only in morning summary, never as daytime deadline nags.
                    skipped[task.id] = "Deadline has passed (covered by Morning Summary)"
                    continue
                }
                val coursePref = task.courseId?.let { coursePreferences[it] }
                if (coursePref != null && (coursePref.isMuted || !coursePref.deadlinesEnabled)) {
                    skipped[task.id] = "Course notifications are muted"
                    continue
                }
                val taskOverride = taskOverrides[task.id]
                if (taskOverride?.isMuted == true) {
                    skipped[task.id] = "Task reminders are muted"
                    continue
                }

                val rawCandidates: List<Pair<Long, String>> = when {
                    taskOverride?.exactReminderAtMillis != null -> {
                        listOf(taskOverride.exactReminderAtMillis to "custom")
                    }
                    taskOverride?.customOffsetsMinutes != null -> {
                        taskOverride.customOffsetsMinutes
                            .filter { it > 0 }
                            .distinct()
                            .sortedDescending()
                            .map { min -> (task.dueAtMillis - min * ONE_MINUTE_MS) to formatOffsetLabel(min) }
                    }
                    else -> {
                        settings.offsetsFor(task.kind)
                            .filter { it > 0 }
                            .distinct()
                            .sortedDescending()
                            .map { min -> (task.dueAtMillis - min * ONE_MINUTE_MS) to formatOffsetLabel(min) }
                    }
                }

                val seenFireTimes = hashSetOf<Long>()
                for ((rawFireAt, offsetLabel) in rawCandidates) {
                    if (rawFireAt <= nowMillis || rawFireAt >= task.dueAtMillis) continue
                    val resolved = resolveQuietHours(
                        candidateMillis = rawFireAt,
                        dueAtMillis = task.dueAtMillis,
                        nowMillis = nowMillis,
                        settings = settings,
                        timeZone = timeZone
                    ) ?: continue

                    val (effectiveFireAt, adjusted, note) = resolved
                    if (!seenFireTimes.add(effectiveFireAt)) continue

                    candidates.add(
                        CandidateDeadlineItem(
                            task = task,
                            fireAtMillis = effectiveFireAt,
                            offsetLabel = offsetLabel,
                            adjustedForQuietHours = adjusted,
                            note = note,
                            isImportant = task.kind == TaskKind.EXAM || task.kind == TaskKind.PROJECT
                        )
                    )
                }
            }

            if (settings.groupSimultaneousReminders) {
                val grouped = candidates.groupBy { it.task.dueAtMillis to it.fireAtMillis }
                for ((key, items) in grouped) {
                    val (dueAt, fireAt) = key
                    if (items.size == 1) {
                        specs.add(buildSingleDeadlineSpec(items.first()))
                    } else {
                        specs.add(buildGroupedDeadlineSpec(dueAt, fireAt, items, timeZone))
                    }
                }
            } else {
                for (item in candidates) {
                    specs.add(buildSingleDeadlineSpec(item))
                }
            }
        }

        // 3. Active Snoozed Reminders
        val tasksById = tasks.associateBy { it.id }
        for (snooze in snoozedReminders) {
            val task = tasksById[snooze.taskId] ?: continue
            if (isTaskCompleted(task)) continue
            val coursePref = task.courseId?.let { coursePreferences[it] }
            if (coursePref != null && (coursePref.isMuted || !coursePref.deadlinesEnabled)) continue
            if (taskOverrides[task.id]?.isMuted == true) continue
            if (snooze.dueAtMillis != task.dueAtMillis) continue
            if (snooze.fireAtMillis <= nowMillis || snooze.fireAtMillis >= task.dueAtMillis) continue
            if (isInQuietHours(snooze.fireAtMillis, settings, timeZone)) continue

            specs.add(buildSnoozedSpec(snooze, task, timeZone))
        }

        // 4. Optional Class Reminders (disabled by default)
        if (settings.classRemindersEnabled && classSessions.isNotEmpty()) {
            val todayKey = DateMath.dayKeyFor(nowMillis, timeZone)
            for (dayOffset in 0..1) {
                val targetDay = DateMath.addDays(todayKey, dayOffset, timeZone)
                val targetDow = DateMath.dayOfWeek(targetDay, timeZone)
                for (session in classSessions) {
                    if (session.dayOfWeek != targetDow) continue
                    val coursePref = coursePreferences[session.courseId]
                    if (coursePref?.isMuted == true) continue
                    val startMillis = DateMath.atTimeMillis(
                        targetDay,
                        session.startHour,
                        session.startMinute,
                        timeZone = timeZone
                    )
                    val rawFireAt = startMillis - settings.classReminderOffsetMinutes * ONE_MINUTE_MS
                    if (rawFireAt <= nowMillis || rawFireAt >= startMillis) continue
                    val resolved = resolveQuietHours(
                        candidateMillis = rawFireAt,
                        dueAtMillis = startMillis,
                        nowMillis = nowMillis,
                        settings = settings,
                        timeZone = timeZone
                    ) ?: continue
                    val (fireAt, adjusted, note) = resolved
                    specs.add(
                        ScheduledNotificationSpec(
                            id = "class:${session.id}:$startMillis",
                            kind = ScheduledReminderKind.CLASS_SESSION,
                            fireAtMillis = fireAt,
                            dueAtMillis = startMillis,
                            taskIds = emptyList(),
                            courseCode = session.courseCode,
                            title = "${session.courseCode} ${session.sessionType} in ${settings.classReminderOffsetMinutes}m",
                            body = "${session.courseTitle} • ${session.location}",
                            publicTitle = "Upcoming Class",
                            publicBody = "Open Niku to view your class schedule.",
                            isImportant = false,
                            adjustedForQuietHours = adjusted,
                            note = note,
                            deepLinkRoute = "course:${session.courseId}",
                            supportsSnooze = false
                        )
                    )
                }
            }
        }

        val deduped = specs
            .distinctBy { it.id }
            .sortedBy { it.fireAtMillis }

        return ReconciledReminderSchedule(specs = deduped, skippedReasons = skipped)
    }

    fun evaluateSnooze(
        task: AcademicTask,
        snoozeMinutes: Int,
        nowMillis: Long,
        settings: NotificationSettings,
        isTaskCompleted: Boolean,
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): SnoozeEvaluation {
        if (!settings.enabled) {
            return SnoozeEvaluation.Rejected("Notifications are disabled")
        }
        if (isTaskCompleted) {
            return SnoozeEvaluation.Rejected("Task is already completed")
        }
        if (snoozeMinutes <= 0) {
            return SnoozeEvaluation.Rejected("Invalid snooze duration")
        }
        val fireAt = nowMillis + snoozeMinutes * ONE_MINUTE_MS
        if (fireAt <= nowMillis) {
            return SnoozeEvaluation.Rejected("Snooze time is not in the future")
        }
        if (fireAt >= task.dueAtMillis) {
            return SnoozeEvaluation.Rejected("Cannot snooze past the deadline")
        }
        if (isInQuietHours(fireAt, settings, timeZone)) {
            return SnoozeEvaluation.Rejected("Snooze time falls inside quiet hours")
        }
        return SnoozeEvaluation.Valid(
            SnoozedReminderRecord(
                id = "${task.id}:$fireAt",
                taskId = task.id,
                fireAtMillis = fireAt,
                dueAtMillis = task.dueAtMillis
            )
        )
    }

    /**
     * Pure JVM-testable delivery-time validation against latest persisted state.
     * Recomputes Morning Summary and Grouped Deadline content from latest state,
     * suppresses delayed deliveries in Quiet Hours or past deadline, and suppresses
     * completed, removed, muted, obsolete-deadline, or superseded reminders.
     */
    fun validateDelivery(
        request: DeliveryRequest,
        tasks: List<AcademicTask>,
        settings: NotificationSettings,
        nowMillis: Long,
        isTaskCompleted: (AcademicTask) -> Boolean,
        taskOverrides: Map<String, TaskReminderOverride> = emptyMap(),
        coursePreferences: Map<String, CourseNotificationPreference> = emptyMap(),
        snoozedReminders: List<SnoozedReminderRecord> = emptyList(),
        classSessions: List<ClassSession> = emptyList(),
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): DeliveryValidationResult {
        if (!settings.enabled) {
            return DeliveryValidationResult.Suppress("Master notifications toggle is off")
        }
        if (isInQuietHours(nowMillis, settings, timeZone)) {
            return DeliveryValidationResult.Suppress("Suppressed during active quiet hours")
        }

        when (request.kind) {
            ScheduledReminderKind.MORNING_SUMMARY -> {
                if (!settings.morningSummaryEnabled) {
                    return DeliveryValidationResult.Suppress("Morning summary is disabled")
                }
                val today = DateMath.dayKeyFor(nowMillis, timeZone)
                if (request.scheduledFireAtMillis > 0L) {
                    val scheduledDay = DateMath.dayKeyFor(request.scheduledFireAtMillis, timeZone)
                    if (scheduledDay != today) {
                        return DeliveryValidationResult.Suppress("Stale morning summary from a previous day")
                    }
                }
                val freshSummary = buildMorningSummarySpecForDay(
                    targetDay = today,
                    fireAtMillis = nowMillis,
                    adjusted = false,
                    note = "Morning summary at ${DateMath.formatTimeMillis(nowMillis, timeZone)}",
                    tasks = tasks,
                    isTaskCompleted = isTaskCompleted,
                    taskOverrides = taskOverrides,
                    coursePreferences = coursePreferences,
                    timeZone = timeZone
                ) ?: return DeliveryValidationResult.Suppress("No unfinished items remain for morning summary")
                return DeliveryValidationResult.Deliver(freshSummary)
            }

            ScheduledReminderKind.DEADLINE_OFFSET -> {
                if (!settings.deadlineRemindersEnabled) {
                    return DeliveryValidationResult.Suppress("Deadline reminders are disabled")
                }
                val taskId = request.taskIds.firstOrNull()
                    ?: return DeliveryValidationResult.Suppress("Missing task identifier")
                val task = tasks.firstOrNull { it.id == taskId }
                    ?: return DeliveryValidationResult.Suppress("Task was removed")
                if (isTaskCompleted(task)) {
                    return DeliveryValidationResult.Suppress("Task is completed or submitted")
                }
                if (request.scheduledDueAtMillis != null && request.scheduledDueAtMillis > 0L && task.dueAtMillis != request.scheduledDueAtMillis) {
                    return DeliveryValidationResult.Suppress("Task deadline changed (obsolete deadline)")
                }
                if (nowMillis >= task.dueAtMillis) {
                    return DeliveryValidationResult.Suppress("Task deadline has already passed")
                }
                val coursePref = task.courseId?.let { coursePreferences[it] }
                if (coursePref != null && (coursePref.isMuted || !coursePref.deadlinesEnabled)) {
                    return DeliveryValidationResult.Suppress("Course notifications are muted")
                }
                if (taskOverrides[task.id]?.isMuted == true) {
                    return DeliveryValidationResult.Suppress("Task reminders are muted")
                }

                val checkNow = (request.scheduledFireAtMillis - 1L).coerceAtMost(nowMillis - 1L)
                val validPlan = reconcileSchedule(
                    tasks = tasks,
                    settings = settings.copy(morningSummaryEnabled = false, classRemindersEnabled = false),
                    nowMillis = checkNow,
                    isTaskCompleted = isTaskCompleted,
                    taskOverrides = taskOverrides,
                    coursePreferences = coursePreferences,
                    snoozedReminders = emptyList(),
                    classSessions = emptyList(),
                    timeZone = timeZone
                )
                val matchingSpec = validPlan.specs.firstOrNull { spec ->
                    spec.id == request.specId ||
                        (spec.kind == ScheduledReminderKind.GROUPED_DEADLINE &&
                            spec.fireAtMillis == request.scheduledFireAtMillis &&
                            task.id in spec.taskIds)
                } ?: return DeliveryValidationResult.Suppress("Reminder was superseded by updated schedule")
                return DeliveryValidationResult.Deliver(matchingSpec)
            }

            ScheduledReminderKind.GROUPED_DEADLINE -> {
                if (!settings.deadlineRemindersEnabled) {
                    return DeliveryValidationResult.Suppress("Deadline reminders are disabled")
                }
                val scheduledDue = request.scheduledDueAtMillis
                if (scheduledDue != null && scheduledDue > 0L && nowMillis >= scheduledDue) {
                    return DeliveryValidationResult.Suppress("Grouped deadline has already passed")
                }
                val checkNow = (request.scheduledFireAtMillis - 1L).coerceAtMost(nowMillis - 1L)
                val validPlan = reconcileSchedule(
                    tasks = tasks,
                    settings = settings.copy(morningSummaryEnabled = false, classRemindersEnabled = false),
                    nowMillis = checkNow,
                    isTaskCompleted = isTaskCompleted,
                    taskOverrides = taskOverrides,
                    coursePreferences = coursePreferences,
                    snoozedReminders = emptyList(),
                    classSessions = emptyList(),
                    timeZone = timeZone
                )
                val matching = validPlan.specs.firstOrNull { spec ->
                    (spec.kind == ScheduledReminderKind.GROUPED_DEADLINE || spec.kind == ScheduledReminderKind.DEADLINE_OFFSET) &&
                        spec.fireAtMillis == request.scheduledFireAtMillis &&
                        (scheduledDue == null || scheduledDue <= 0L || spec.dueAtMillis == scheduledDue)
                } ?: return DeliveryValidationResult.Suppress("No eligible tasks remain for grouped deadline")
                return DeliveryValidationResult.Deliver(matching)
            }

            ScheduledReminderKind.SNOOZED -> {
                if (!settings.deadlineRemindersEnabled) {
                    return DeliveryValidationResult.Suppress("Deadline reminders are disabled")
                }
                val taskId = request.taskIds.firstOrNull()
                    ?: return DeliveryValidationResult.Suppress("Missing snoozed task identifier")
                val snooze = snoozedReminders.firstOrNull {
                    "snooze:${it.id}" == request.specId ||
                        (it.taskId == taskId && it.fireAtMillis == request.scheduledFireAtMillis)
                } ?: return DeliveryValidationResult.Suppress("Snoozed reminder is no longer active")

                val task = tasks.firstOrNull { it.id == taskId }
                    ?: return DeliveryValidationResult.Suppress("Snoozed task was removed")
                if (isTaskCompleted(task)) {
                    return DeliveryValidationResult.Suppress("Snoozed task is completed or submitted")
                }
                if (snooze.dueAtMillis != task.dueAtMillis ||
                    (request.scheduledDueAtMillis != null && request.scheduledDueAtMillis > 0L && task.dueAtMillis != request.scheduledDueAtMillis)
                ) {
                    return DeliveryValidationResult.Suppress("Snoozed task deadline changed")
                }
                if (nowMillis >= task.dueAtMillis) {
                    return DeliveryValidationResult.Suppress("Snoozed task deadline has already passed")
                }
                val coursePref = task.courseId?.let { coursePreferences[it] }
                if (coursePref != null && (coursePref.isMuted || !coursePref.deadlinesEnabled)) {
                    return DeliveryValidationResult.Suppress("Course notifications are muted")
                }
                if (taskOverrides[task.id]?.isMuted == true) {
                    return DeliveryValidationResult.Suppress("Task reminders are muted")
                }
                if (isInQuietHours(snooze.fireAtMillis, settings, timeZone)) {
                    return DeliveryValidationResult.Suppress("Snooze time falls in quiet hours")
                }
                return DeliveryValidationResult.Deliver(buildSnoozedSpec(snooze, task, timeZone))
            }

            ScheduledReminderKind.CLASS_SESSION -> {
                if (!settings.classRemindersEnabled) {
                    return DeliveryValidationResult.Suppress("Class reminders are disabled")
                }
                val scheduledDue = request.scheduledDueAtMillis
                if (scheduledDue != null && scheduledDue > 0L && nowMillis >= scheduledDue) {
                    return DeliveryValidationResult.Suppress("Class session has already started")
                }
                val checkNow = (request.scheduledFireAtMillis - 1L).coerceAtMost(nowMillis - 1L)
                val validPlan = reconcileSchedule(
                    tasks = emptyList(),
                    settings = settings.copy(morningSummaryEnabled = false, deadlineRemindersEnabled = false),
                    nowMillis = checkNow,
                    isTaskCompleted = { false },
                    coursePreferences = coursePreferences,
                    classSessions = classSessions,
                    timeZone = timeZone
                )
                val matching = validPlan.specs.firstOrNull { it.id == request.specId }
                    ?: return DeliveryValidationResult.Suppress("Class reminder is no longer in schedule")
                return DeliveryValidationResult.Deliver(matching)
            }
        }
    }

    /**
     * Prunes invalid, expired, or superseded snoozed reminder records against latest state.
     */
    fun pruneInvalidSnoozes(
        snoozedReminders: List<SnoozedReminderRecord>,
        tasks: List<AcademicTask>,
        settings: NotificationSettings,
        nowMillis: Long,
        isTaskCompleted: (AcademicTask) -> Boolean,
        taskOverrides: Map<String, TaskReminderOverride> = emptyMap(),
        coursePreferences: Map<String, CourseNotificationPreference> = emptyMap(),
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): List<SnoozedReminderRecord> {
        if (snoozedReminders.isEmpty()) return emptyList()
        if (!settings.enabled || !settings.deadlineRemindersEnabled) return emptyList()
        val tasksById = tasks.associateBy { it.id }
        return snoozedReminders.filter { snooze ->
            val task = tasksById[snooze.taskId] ?: return@filter false
            if (isTaskCompleted(task)) return@filter false
            if (snooze.dueAtMillis != task.dueAtMillis) return@filter false
            if (snooze.fireAtMillis <= nowMillis || snooze.fireAtMillis >= task.dueAtMillis) return@filter false
            if (isInQuietHours(snooze.fireAtMillis, settings, timeZone)) return@filter false
            val coursePref = task.courseId?.let { coursePreferences[it] }
            if (coursePref != null && (coursePref.isMuted || !coursePref.deadlinesEnabled)) return@filter false
            if (taskOverrides[task.id]?.isMuted == true) return@filter false
            true
        }
    }

    /**
     * Plans the next Morning Summary after [afterMillis] (rolling daily continuity).
     */
    fun planNextMorningSummary(
        tasks: List<AcademicTask>,
        settings: NotificationSettings,
        afterMillis: Long,
        isTaskCompleted: (AcademicTask) -> Boolean,
        taskOverrides: Map<String, TaskReminderOverride> = emptyMap(),
        coursePreferences: Map<String, CourseNotificationPreference> = emptyMap(),
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): ScheduledNotificationSpec? {
        if (!settings.enabled || !settings.morningSummaryEnabled) return null
        return planMorningSummary(
            tasks = tasks,
            settings = settings,
            nowMillis = afterMillis,
            isTaskCompleted = isTaskCompleted,
            taskOverrides = taskOverrides,
            coursePreferences = coursePreferences,
            timeZone = timeZone
        )
    }

    /**
     * Evaluates newly received synthetic academic updates for local notification delivery
     * without replaying existing historical updates.
     */
    fun evaluateNewAcademicUpdates(
        notifications: List<AcademicNotification>,
        deliveredUpdateIds: Set<String>,
        deliveredUpdateIdsInitialized: Boolean,
        settings: NotificationSettings,
        coursePreferences: Map<String, CourseNotificationPreference> = emptyMap(),
        nowMillis: Long,
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): AcademicUpdateDeliveryPlan {
        if (!deliveredUpdateIdsInitialized) {
            return AcademicUpdateDeliveryPlan(
                deliveredUpdateIds = deliveredUpdateIds + notifications.map { it.id },
                initialized = true,
                deliveries = emptyList()
            )
        }
        val newNotifications = notifications.filter { it.id !in deliveredUpdateIds }
        if (newNotifications.isEmpty()) {
            return AcademicUpdateDeliveryPlan(
                deliveredUpdateIds = deliveredUpdateIds,
                initialized = true,
                deliveries = emptyList()
            )
        }
        val updatedIds = deliveredUpdateIds + newNotifications.map { it.id }
        if (!settings.enabled || isInQuietHours(nowMillis, settings, timeZone)) {
            return AcademicUpdateDeliveryPlan(
                deliveredUpdateIds = updatedIds,
                initialized = true,
                deliveries = emptyList()
            )
        }
        val deliveries = newNotifications
            .filter { shouldSurfaceUpdate(it, settings, coursePreferences) }
            .map { notif ->
                val (publicTitle, publicBody) = redactUpdateForLockScreen(notif, hideSensitiveDetails = true)
                AcademicUpdateDeliverySpec(
                    notificationId = notif.id,
                    courseId = notif.courseId,
                    courseCode = notif.courseCode,
                    title = "${notif.courseCode} • ${notif.title}",
                    body = notif.message,
                    publicTitle = publicTitle,
                    publicBody = publicBody,
                    hideSensitiveLockScreenDetails = settings.hideSensitiveLockScreenDetails,
                    isImportant = notif.isImportant,
                    deepLinkRoute = deepLinkRouteForUpdate(notif)
                )
            }
        return AcademicUpdateDeliveryPlan(
            deliveredUpdateIds = updatedIds,
            initialized = true,
            deliveries = deliveries
        )
    }

    private fun deepLinkRouteForUpdate(notification: AcademicNotification): String {
        return when (val target = notification.deepLinkTarget) {
            is DeepLinkTarget.TaskDetail -> "task:${target.taskId}"
            is DeepLinkTarget.CourseOverview -> "course:${target.courseId}"
            is DeepLinkTarget.CourseContent -> "course:${target.courseId}"
            is DeepLinkTarget.CourseActivities -> "course:${target.courseId}"
            is DeepLinkTarget.CourseGrades -> "course:${target.courseId}"
            is DeepLinkTarget.CourseAnnouncements -> "course:${target.courseId}"
            is DeepLinkTarget.CourseDiscussion -> "course:${target.courseId}"
            is DeepLinkTarget.Home -> "home"
        }
    }

    fun shouldSurfaceUpdate(
        notification: AcademicNotification,
        settings: NotificationSettings,
        coursePreferences: Map<String, CourseNotificationPreference> = emptyMap()
    ): Boolean {
        if (!settings.enabled) return false
        if (settings.filterMode == NotificationFilterMode.IMPORTANT_ONLY && !notification.isImportant) {
            return false
        }
        val coursePref = coursePreferences[notification.courseId]
        if (coursePref != null && (coursePref.isMuted || !coursePref.updatesEnabled)) {
            return false
        }
        return when (notification.category) {
            NotificationCategory.GRADE -> settings.updatesGradesEnabled
            NotificationCategory.ANNOUNCEMENT -> settings.updatesAnnouncementsEnabled
            NotificationCategory.CONTENT -> settings.updatesContentEnabled
            else -> true
        }
    }

    fun redactUpdateForLockScreen(
        notification: AcademicNotification,
        hideSensitiveDetails: Boolean
    ): Pair<String, String> {
        if (!hideSensitiveDetails) {
            return "${notification.courseCode} • ${notification.title}" to notification.message
        }
        return when (notification.category) {
            NotificationCategory.GRADE -> "New Grade Update" to "Open Niku to view your grade and feedback."
            NotificationCategory.ANNOUNCEMENT -> "New Course Announcement" to "Open Niku to read the announcement."
            NotificationCategory.CONTENT -> "New Course Content" to "Open Niku to view updated materials."
            else -> "Academic Update" to "Open Niku to view details."
        }
    }

    private fun buildSnoozedSpec(
        snooze: SnoozedReminderRecord,
        task: AcademicTask,
        timeZone: TimeZone
    ): ScheduledNotificationSpec {
        val prefix = task.courseCode?.let { "$it • " } ?: ""
        return ScheduledNotificationSpec(
            id = "snooze:${snooze.id}",
            kind = ScheduledReminderKind.SNOOZED,
            fireAtMillis = snooze.fireAtMillis,
            dueAtMillis = task.dueAtMillis,
            taskIds = listOf(task.id),
            courseCode = task.courseCode,
            title = "${prefix}Snoozed Reminder: ${task.title}",
            body = "Due ${DateMath.formatDateTime(task.dueAtMillis, timeZone)}",
            publicTitle = "Upcoming Academic Activity",
            publicBody = "Open Niku to view your reminder.",
            isImportant = task.kind == TaskKind.EXAM || task.kind == TaskKind.PROJECT,
            adjustedForQuietHours = false,
            note = "Snoozed until ${DateMath.formatTimeMillis(snooze.fireAtMillis, timeZone)}",
            deepLinkRoute = "task:${task.id}",
            supportsSnooze = true
        )
    }

    private fun planMorningSummary(
        tasks: List<AcademicTask>,
        settings: NotificationSettings,
        nowMillis: Long,
        isTaskCompleted: (AcademicTask) -> Boolean,
        taskOverrides: Map<String, TaskReminderOverride>,
        coursePreferences: Map<String, CourseNotificationPreference>,
        timeZone: TimeZone
    ): ScheduledNotificationSpec? {
        val today = DateMath.dayKeyFor(nowMillis, timeZone)
        val todayAtSummary = DateMath.atTimeMillis(
            today,
            settings.morningSummaryHour,
            settings.morningSummaryMinute,
            timeZone = timeZone
        )
        val targetDay = if (todayAtSummary > nowMillis) today else DateMath.addDays(today, 1, timeZone)
        val rawFireAt = DateMath.atTimeMillis(
            targetDay,
            settings.morningSummaryHour,
            settings.morningSummaryMinute,
            timeZone = timeZone
        )

        val resolved = resolveQuietHours(
            candidateMillis = rawFireAt,
            dueAtMillis = Long.MAX_VALUE,
            nowMillis = nowMillis,
            settings = settings,
            timeZone = timeZone
        ) ?: return null
        val (fireAt, adjusted, note) = resolved

        return buildMorningSummarySpecForDay(
            targetDay = targetDay,
            fireAtMillis = fireAt,
            adjusted = adjusted,
            note = note,
            tasks = tasks,
            isTaskCompleted = isTaskCompleted,
            taskOverrides = taskOverrides,
            coursePreferences = coursePreferences,
            timeZone = timeZone
        )
    }

    private fun buildMorningSummarySpecForDay(
        targetDay: com.niku.app.util.DayKey,
        fireAtMillis: Long,
        adjusted: Boolean,
        note: String,
        tasks: List<AcademicTask>,
        isTaskCompleted: (AcademicTask) -> Boolean,
        taskOverrides: Map<String, TaskReminderOverride>,
        coursePreferences: Map<String, CourseNotificationPreference>,
        timeZone: TimeZone
    ): ScheduledNotificationSpec? {
        val summaryDayStart = DateMath.startOfDayMillis(targetDay, timeZone)
        val summaryDayEnd = DateMath.endOfDayMillis(targetDay, timeZone)
        val weekHorizonEnd = summaryDayEnd + SEVEN_DAYS_MS

        var overdueCount = 0
        var dueTodayCount = 0
        var upcomingWeekCount = 0
        val qualifyingIds = mutableListOf<String>()

        for (task in tasks) {
            if (isTaskCompleted(task)) continue
            val coursePref = task.courseId?.let { coursePreferences[it] }
            if (coursePref != null && (coursePref.isMuted || !coursePref.deadlinesEnabled)) continue
            if (taskOverrides[task.id]?.isMuted == true) continue

            when {
                task.dueAtMillis < summaryDayStart -> {
                    overdueCount++
                    qualifyingIds.add(task.id)
                }
                task.dueAtMillis <= summaryDayEnd -> {
                    dueTodayCount++
                    qualifyingIds.add(task.id)
                }
                task.dueAtMillis <= weekHorizonEnd -> {
                    upcomingWeekCount++
                    qualifyingIds.add(task.id)
                }
            }
        }

        if (qualifyingIds.isEmpty()) return null

        val parts = mutableListOf<String>()
        if (overdueCount > 0) parts.add("$overdueCount overdue")
        if (dueTodayCount > 0) parts.add("$dueTodayCount due today")
        if (upcomingWeekCount > 0) parts.add("$upcomingWeekCount due in next 7 days")

        return ScheduledNotificationSpec(
            id = "summary:${targetDay.toStorageString()}",
            kind = ScheduledReminderKind.MORNING_SUMMARY,
            fireAtMillis = fireAtMillis,
            dueAtMillis = null,
            taskIds = qualifyingIds,
            courseCode = null,
            title = "Morning Academic Summary",
            body = parts.joinToString(" • "),
            publicTitle = "Morning Academic Summary",
            publicBody = "Open Niku to review your upcoming schedule.",
            isImportant = false,
            adjustedForQuietHours = adjusted,
            note = note,
            deepLinkRoute = "planner:todo",
            supportsSnooze = false
        )
    }

    private fun buildSingleDeadlineSpec(item: CandidateDeadlineItem): ScheduledNotificationSpec {
        val task = item.task
        val prefix = task.courseCode?.let { "$it • " } ?: ""
        return ScheduledNotificationSpec(
            id = "deadline:${task.id}:${item.fireAtMillis}",
            kind = ScheduledReminderKind.DEADLINE_OFFSET,
            fireAtMillis = item.fireAtMillis,
            dueAtMillis = task.dueAtMillis,
            taskIds = listOf(task.id),
            courseCode = task.courseCode,
            title = "${prefix}${task.title}",
            body = "Due in ${item.offsetLabel}",
            publicTitle = "Upcoming Academic Activity",
            publicBody = "Open Niku to view deadline details.",
            isImportant = item.isImportant,
            adjustedForQuietHours = item.adjustedForQuietHours,
            note = item.note,
            deepLinkRoute = "task:${task.id}",
            supportsSnooze = true
        )
    }

    private fun buildGroupedDeadlineSpec(
        dueAtMillis: Long,
        fireAtMillis: Long,
        items: List<CandidateDeadlineItem>,
        timeZone: TimeZone
    ): ScheduledNotificationSpec {
        val sorted = items.sortedBy { it.task.title }
        val previewNames = sorted.take(2).joinToString(", ") { item ->
            val code = item.task.courseCode?.let { "$it " } ?: ""
            "$code${item.task.title}"
        }
        val extra = if (sorted.size > 2) " +${sorted.size - 2} more" else ""
        return ScheduledNotificationSpec(
            id = "group:$dueAtMillis:$fireAtMillis",
            kind = ScheduledReminderKind.GROUPED_DEADLINE,
            fireAtMillis = fireAtMillis,
            dueAtMillis = dueAtMillis,
            taskIds = sorted.map { it.task.id },
            courseCode = null,
            title = "${sorted.size} activities due at ${DateMath.formatTimeMillis(dueAtMillis, timeZone)}",
            body = "$previewNames$extra",
            publicTitle = "Upcoming Academic Deadlines",
            publicBody = "Open Niku to view your upcoming tasks.",
            isImportant = sorted.any { it.isImportant },
            adjustedForQuietHours = sorted.any { it.adjustedForQuietHours },
            note = sorted.first().note,
            deepLinkRoute = "planner:todo",
            supportsSnooze = true
        )
    }

    private fun resolveQuietHours(
        candidateMillis: Long,
        dueAtMillis: Long,
        nowMillis: Long,
        settings: NotificationSettings,
        timeZone: TimeZone
    ): Triple<Long, Boolean, String>? {
        if (candidateMillis <= nowMillis || candidateMillis >= dueAtMillis) return null
        if (!settings.quietHoursEnabled || !isInQuietHours(candidateMillis, settings, timeZone)) {
            return Triple(
                candidateMillis,
                false,
                "Scheduled at ${DateMath.formatTimeMillis(candidateMillis, timeZone)}"
            )
        }
        val shifted = previousNonQuietBefore(candidateMillis, settings, timeZone) ?: return null
        if (shifted <= nowMillis || shifted >= dueAtMillis || isInQuietHours(shifted, settings, timeZone)) {
            return null
        }
        return Triple(
            shifted,
            true,
            "Moved earlier to ${DateMath.formatTimeMillis(shifted, timeZone)} (before quiet hours)"
        )
    }

    private fun formatOffsetLabel(minutes: Int): String = when {
        minutes >= 1440 && minutes % 1440 == 0 -> "${minutes / 1440}d"
        minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60}h"
        else -> "${minutes}m"
    }

    /**
     * Legacy single-reminder planner preserved for backward compatibility with existing tests/callers.
     */
    fun planReminderForTask(
        task: AcademicTask,
        settings: NotificationSettings,
        nowMillis: Long,
        isCompleted: Boolean = false,
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): ReminderPlanResult {
        if (!settings.enabled) {
            return ReminderPlanResult.Skipped(
                task.id, task.title, task.courseCode, task.dueAtMillis,
                "Master notifications toggle is off"
            )
        }
        if (!settings.deadlineRemindersEnabled) {
            return ReminderPlanResult.Skipped(
                task.id, task.title, task.courseCode, task.dueAtMillis,
                "Deadline reminders are turned off"
            )
        }
        if (isCompleted) {
            return ReminderPlanResult.Skipped(
                task.id, task.title, task.courseCode, task.dueAtMillis,
                "Task is already completed"
            )
        }
        if (task.dueAtMillis <= nowMillis) {
            return ReminderPlanResult.Skipped(
                task.id, task.title, task.courseCode, task.dueAtMillis,
                "Deadline has already passed"
            )
        }

        val dueDay = DateMath.dayKeyFor(task.dueAtMillis, timeZone)
        val dueDayAtPref = DateMath.atTimeMillis(
            dueDay,
            settings.preferredReminderHour,
            settings.preferredReminderMinute,
            timeZone = timeZone
        )
        val dayBefore = DateMath.addDays(dueDay, -1, timeZone)
        val dayBeforeAtPref = DateMath.atTimeMillis(
            dayBefore,
            settings.preferredReminderHour,
            settings.preferredReminderMinute,
            timeZone = timeZone
        )

        var candidate: Long = when {
            dueDayAtPref < task.dueAtMillis && dueDayAtPref >= nowMillis -> dueDayAtPref
            dayBeforeAtPref < task.dueAtMillis && dayBeforeAtPref >= nowMillis -> dayBeforeAtPref
            else -> {
                val twoHoursBefore = task.dueAtMillis - TWO_HOURS_MS
                val earliest = nowMillis + FIVE_MINUTES_MS
                when {
                    twoHoursBefore >= earliest -> twoHoursBefore
                    earliest < task.dueAtMillis -> earliest
                    else -> task.dueAtMillis - ONE_MINUTE_MS
                }
            }
        }

        if (candidate < nowMillis || candidate >= task.dueAtMillis) {
            return ReminderPlanResult.Skipped(
                task.id, task.title, task.courseCode, task.dueAtMillis,
                "Insufficient lead time before deadline"
            )
        }

        var adjusted = false
        var note = "Scheduled at preferred time (${DateMath.formatTime(settings.preferredReminderHour, settings.preferredReminderMinute)})"

        if (settings.quietHoursEnabled && isInQuietHours(candidate, settings, timeZone)) {
            adjusted = true
            val backward = previousNonQuietBefore(candidate, settings, timeZone)
            val forward = nextNonQuietAfter(candidate, settings, timeZone)
            candidate = when {
                backward != null && backward >= nowMillis && backward < task.dueAtMillis -> {
                    note = "Moved earlier to ${DateMath.formatTimeMillis(backward, timeZone)} (before quiet hours & deadline)"
                    backward
                }
                forward != null && forward < task.dueAtMillis && forward >= nowMillis -> {
                    note = "Moved to ${DateMath.formatTimeMillis(forward, timeZone)} to avoid quiet hours"
                    forward
                }
                else -> {
                    return ReminderPlanResult.Skipped(
                        task.id, task.title, task.courseCode, task.dueAtMillis,
                        "No non-quiet window available before deadline"
                    )
                }
            }
        }

        // Hard safety guard: never schedule at/after deadline or in quiet hours.
        if (candidate >= task.dueAtMillis || candidate < nowMillis || isInQuietHours(candidate, settings, timeZone)) {
            return ReminderPlanResult.Skipped(
                task.id, task.title, task.courseCode, task.dueAtMillis,
                "Could not satisfy quiet-hours and pre-deadline constraints"
            )
        }

        return ReminderPlanResult.Scheduled(
            taskId = task.id,
            taskTitle = task.title,
            courseCode = task.courseCode,
            dueAtMillis = task.dueAtMillis,
            triggerAtMillis = candidate,
            adjustedForQuietHours = adjusted,
            note = note
        )
    }

    fun planAllReminders(
        tasks: List<AcademicTask>,
        settings: NotificationSettings,
        nowMillis: Long,
        isTaskCompleted: (AcademicTask) -> Boolean,
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): List<ReminderPlanResult> {
        return tasks
            .sortedBy { it.dueAtMillis }
            .map { task ->
                planReminderForTask(
                    task = task,
                    settings = settings,
                    nowMillis = nowMillis,
                    isCompleted = isTaskCompleted(task),
                    timeZone = timeZone
                )
            }
    }

    fun buildPreview(
        plan: ReminderPlanResult.Scheduled,
        nowMillis: Long,
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): LocalReminderPreview {
        val prefix = plan.courseCode?.let { "$it • " } ?: ""
        return LocalReminderPreview(
            title = "${prefix}Upcoming Deadline: ${plan.taskTitle}",
            body = "Due ${DateMath.formatRelativeDue(plan.dueAtMillis, nowMillis, isCompleted = false, timeZone = timeZone)}",
            courseCode = plan.courseCode,
            scheduledLabel = DateMath.formatDateTime(plan.triggerAtMillis, timeZone),
            dueLabel = DateMath.formatDateTime(plan.dueAtMillis, timeZone),
            quietHoursNote = if (plan.adjustedForQuietHours) plan.note else null
        )
    }

    fun buildPreview(
        spec: ScheduledNotificationSpec,
        hideSensitiveLockScreenDetails: Boolean,
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): LocalReminderPreview {
        return LocalReminderPreview(
            title = spec.title,
            body = spec.body,
            courseCode = spec.courseCode,
            scheduledLabel = DateMath.formatDateTime(spec.fireAtMillis, timeZone),
            dueLabel = spec.dueAtMillis?.let { DateMath.formatDateTime(it, timeZone) } ?: "Daily Summary",
            quietHoursNote = if (spec.adjustedForQuietHours) spec.note else null,
            publicTitle = if (hideSensitiveLockScreenDetails) spec.publicTitle else spec.title,
            publicBody = if (hideSensitiveLockScreenDetails) spec.publicBody else spec.body
        )
    }

    private fun nextNonQuietAfter(
        timestampMillis: Long,
        settings: NotificationSettings,
        timeZone: TimeZone
    ): Long? {
        val day = DateMath.dayKeyFor(timestampMillis, timeZone)
        val tod = DateMath.timeOfDayFor(timestampMillis, timeZone)
        val startMin = settings.quietHoursStartHour * 60 + settings.quietHoursStartMinute
        val endMin = settings.quietHoursEndHour * 60 + settings.quietHoursEndMinute
        val targetDay = if (startMin > endMin && tod.minutesSinceMidnight >= startMin) {
            DateMath.addDays(day, 1, timeZone)
        } else {
            day
        }
        val endMillis = DateMath.atTimeMillis(
            targetDay,
            settings.quietHoursEndHour,
            settings.quietHoursEndMinute,
            timeZone = timeZone
        )
        return if (!isInQuietHours(endMillis, settings, timeZone)) endMillis else null
    }

    private fun previousNonQuietBefore(
        timestampMillis: Long,
        settings: NotificationSettings,
        timeZone: TimeZone
    ): Long? {
        val day = DateMath.dayKeyFor(timestampMillis, timeZone)
        val tod = DateMath.timeOfDayFor(timestampMillis, timeZone)
        val startMin = settings.quietHoursStartHour * 60 + settings.quietHoursStartMinute
        val endMin = settings.quietHoursEndHour * 60 + settings.quietHoursEndMinute
        val targetDay = if (startMin > endMin && tod.minutesSinceMidnight < endMin) {
            DateMath.addDays(day, -1, timeZone)
        } else {
            day
        }
        // 5 minutes before quiet hours start keeps a clean margin outside the quiet window
        val startMillis = DateMath.atTimeMillis(
            targetDay,
            settings.quietHoursStartHour,
            settings.quietHoursStartMinute,
            timeZone = timeZone
        ) - FIVE_MINUTES_MS
        return if (!isInQuietHours(startMillis, settings, timeZone)) startMillis else null
    }
}
