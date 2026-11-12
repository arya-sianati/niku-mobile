package com.niku.app.data

import com.niku.app.model.AcademicTask
import com.niku.app.model.NotificationSettings
import com.niku.app.util.DateMath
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
    val quietHoursNote: String?
)

/**
 * Computes deadline reminder schedules with two hard safety invariants:
 * 1. A reminder is NEVER scheduled at or after a task's deadline.
 * 2. When quiet hours are enabled, reminders NEVER fall inside the quiet window.
 */
object ReminderScheduler {

    private const val ONE_MINUTE_MS = 60L * 1000L
    private const val FIVE_MINUTES_MS = 5L * ONE_MINUTE_MS
    private const val TWO_HOURS_MS = 2L * 60L * ONE_MINUTE_MS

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
            val forward = nextNonQuietAfter(candidate, settings, timeZone)
            val backward = previousNonQuietBefore(candidate, settings, timeZone)
            candidate = when {
                forward != null && forward < task.dueAtMillis && forward >= nowMillis -> {
                    note = "Moved to ${DateMath.formatTimeMillis(forward, timeZone)} to avoid quiet hours"
                    forward
                }
                backward != null && backward >= nowMillis && backward < task.dueAtMillis -> {
                    note = "Moved earlier to ${DateMath.formatTimeMillis(backward, timeZone)} (before quiet hours & deadline)"
                    backward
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
