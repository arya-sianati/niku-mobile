package com.niku.app.widgets

import com.niku.app.data.AcademicSnapshot
import com.niku.app.model.AcademicNotification
import com.niku.app.model.AcademicTask
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.DeepLinkTarget
import com.niku.app.model.PersistedAppState
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import java.util.TimeZone

object WidgetSnapshotBuilder {

    /**
     * Returns the completion timestamp (in epoch millis) for [task] if and only if
     * an explicit timestamp is recorded; never invents a historical completion date.
     */
    fun completedAtMillis(task: AcademicTask, persisted: PersistedAppState): Long? {
        val manualAt = if (persisted.manualCompletedTaskIds.contains(task.id)) {
            persisted.manualCompletedAtMs[task.id]
        } else {
            null
        }
        val effectiveStatus = persisted.taskSubmissions[task.id]?.status ?: task.brightspaceStatus
        val submittedAt = if (effectiveStatus.isSubmittedOrGraded) {
            task.submittedAtMillis
                ?: persisted.taskSubmissions[task.id]
                    ?.takeIf { it.status.isSubmittedOrGraded && it.updatedAtMillis > 0L }
                    ?.updatedAtMillis
        } else {
            null
        }
        return when {
            manualAt != null && submittedAt != null -> maxOf(manualAt, submittedAt)
            else -> manualAt ?: submittedAt
        }
    }

    /**
     * Returns true iff [task] has a recorded completion or submission timestamp on [dayKey]
     * in [timeZone]. Legacy completions without a timestamp return false.
     */
    fun wasCompletedOnDay(
        task: AcademicTask,
        persisted: PersistedAppState,
        dayKey: DayKey,
        timeZone: TimeZone
    ): Boolean {
        val manualAt = if (persisted.manualCompletedTaskIds.contains(task.id)) {
            persisted.manualCompletedAtMs[task.id]
        } else {
            null
        }
        val effectiveStatus = persisted.taskSubmissions[task.id]?.status ?: task.brightspaceStatus
        val submittedAt = if (effectiveStatus.isSubmittedOrGraded) {
            task.submittedAtMillis
                ?: persisted.taskSubmissions[task.id]
                    ?.takeIf { it.status.isSubmittedOrGraded && it.updatedAtMillis > 0L }
                    ?.updatedAtMillis
        } else {
            null
        }
        return (manualAt != null && DateMath.dayKeyFor(manualAt, timeZone) == dayKey) ||
            (submittedAt != null && DateMath.dayKeyFor(submittedAt, timeZone) == dayKey)
    }

    fun build(
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState,
        nowMillis: Long,
        timeZone: TimeZone = DateMath.defaultTimeZone(),
        isTaskCompleted: (AcademicTask) -> Boolean = { task ->
            persisted.manualCompletedTaskIds.contains(task.id) ||
                (persisted.taskSubmissions[task.id]?.status ?: task.brightspaceStatus).isSubmittedOrGraded
        },
        hideGradesOnWidgets: Boolean = false
    ): WidgetSnapshot {
        val today = DateMath.dayKeyFor(nowMillis, timeZone)
        val weekEnd = DateMath.addDays(today, 7, timeZone)

        val courseById = snapshot.courses.associateBy { it.id }
        val allTasks = snapshot.tasks + persisted.personalTasks

        var overdueCount = 0
        var dueTodayCount = 0
        var dueThisWeekCount = 0
        var completedTodayCount = 0

        val deadlineItems = mutableListOf<WidgetDeadlineItem>()

        for (task in allTasks) {
            val completed = isTaskCompleted(task)
            val dueDay = DateMath.dayKeyFor(task.dueAtMillis, timeZone)
            val resolvedCourseId = task.courseId ?: ""
            val course = task.courseId?.let { courseById[it] }
            val colorToken = courseColorToken(resolvedCourseId, course, persisted)

            if (!completed) {
                if (task.dueAtMillis < nowMillis) {
                    overdueCount++
                }
                if (dueDay == today) {
                    dueTodayCount++
                } else if (dueDay > today && dueDay <= weekEnd) {
                    dueThisWeekCount++
                }
            } else {
                if (wasCompletedOnDay(task, persisted, today, timeZone)) {
                    completedTodayCount++
                }
            }

            if (task.dueAtMillis >= nowMillis) {
                deadlineItems += WidgetDeadlineItem(
                    id = task.id,
                    title = task.title,
                    courseId = resolvedCourseId,
                    courseCode = course?.code ?: task.courseCode ?: if (task.isPersonal) "Personal" else resolvedCourseId,
                    courseName = course?.title ?: if (task.isPersonal) "Personal Task" else "",
                    courseColor = colorToken,
                    dueAtMillis = task.dueAtMillis,
                    isCompleted = completed,
                    isImportant = task.kind == com.niku.app.model.TaskKind.EXAM || task.kind == com.niku.app.model.TaskKind.PROJECT,
                    isPersonal = task.isPersonal,
                    completedAtMillis = if (completed) completedAtMillis(task, persisted) else null
                )
            }
        }

        val sortedDeadlines = deadlineItems.sortedWith(
            compareBy<WidgetDeadlineItem> { it.dueAtMillis }
                .thenBy { it.isCompleted }
                .thenBy { it.id }
        )

        val unfinishedUpcoming = sortedDeadlines.filter { !it.isCompleted }
        val nextDeadline = unfinishedUpcoming.firstOrNull()
        val exactSameDueCount = if (nextDeadline == null) {
            0
        } else {
            (unfinishedUpcoming.count { it.dueAtMillis == nextDeadline.dueAtMillis } - 1).coerceAtLeast(0)
        }

        val activeTermIds = snapshot.terms.filter { it.isCurrent }.map { it.id }.toSet()
        val activeCourses = if (activeTermIds.isEmpty()) {
            snapshot.courses
        } else {
            snapshot.courses.filter { it.termId in activeTermIds }
        }

        val widgetCourses = activeCourses.map { course ->
            val colorToken = courseColorToken(course.id, course, persisted)
            val courseDeadlines = sortedDeadlines.filter { it.courseId == course.id }
            WidgetCourseItem(
                id = course.id,
                code = course.code,
                name = course.title,
                color = colorToken,
                publishedGradePercent = course.currentGradePercent,
                letterGrade = course.letterGrade,
                isGradeRestricted = !course.classStatsPermitted,
                upcomingDeadlines = courseDeadlines
            )
        }

        val sortedNotifications = snapshot.notifications.sortedByDescending { it.createdAtMillis }
        val unreadCount = sortedNotifications.count { !persisted.readNotificationIds.contains(it.id) }
        val updateItems = sortedNotifications.map { notif ->
            WidgetUpdateItem(
                id = notif.id,
                courseId = notif.courseId,
                courseCode = notif.courseCode,
                title = notif.title,
                message = notif.message,
                category = notif.category,
                isUnread = !persisted.readNotificationIds.contains(notif.id),
                isImportant = notif.isImportant,
                createdAtMillis = notif.createdAtMillis,
                deepLinkUri = notificationDeepLinkUri(notif)
            )
        }

        val nextAgenda = resolveNextAgendaItem(snapshot, nowMillis, timeZone)

        return WidgetSnapshot(
            version = WidgetSnapshot.CURRENT_VERSION,
            generatedAtMillis = nowMillis,
            dayKey = today.toStorageString(),
            timeZoneId = timeZone.id,
            dailySummary = WidgetDailySummary(
                overdueCount = overdueCount,
                dueTodayCount = dueTodayCount,
                dueThisWeekCount = dueThisWeekCount,
                completedTodayCount = completedTodayCount
            ),
            nextDeadline = nextDeadline,
            exactSameDueCount = exactSameDueCount,
            upcomingDeadlines = sortedDeadlines,
            courses = widgetCourses,
            updates = WidgetUpdatesSnapshot(
                unreadCount = unreadCount,
                items = updateItems
            ),
            nextAgendaItem = nextAgenda,
            privacySettings = WidgetPrivacySettings(
                hideSensitiveOnLockScreen = persisted.notificationSettings.hideSensitiveLockScreenDetails,
                hideGradesOnWidgets = hideGradesOnWidgets
            )
        )
    }

    private fun courseColorToken(
        courseId: String,
        course: Course?,
        persisted: PersistedAppState
    ): CourseColorToken {
        val overrideId = persisted.courseColorOverrides[courseId]
        return if (overrideId != null) {
            CourseColorToken.fromId(overrideId)
        } else {
            course?.defaultColorToken ?: CourseColorToken.COBALT
        }
    }

    private fun notificationDeepLinkUri(notification: AcademicNotification): String {
        return when (val target = notification.deepLinkTarget) {
            is DeepLinkTarget.TaskDetail -> "niku://task/${target.taskId}"
            is DeepLinkTarget.CourseOverview -> "niku://course/${target.courseId}"
            is DeepLinkTarget.CourseGrades -> "niku://course/${target.courseId}"
            is DeepLinkTarget.CourseActivities -> "niku://course/${target.courseId}"
            is DeepLinkTarget.CourseContent -> "niku://course/${target.courseId}"
            is DeepLinkTarget.CourseAnnouncements -> "niku://course/${target.courseId}"
            is DeepLinkTarget.CourseDiscussion -> "niku://course/${target.courseId}"
            DeepLinkTarget.Home -> "niku://updates"
        }
    }

    private fun resolveNextAgendaItem(
        snapshot: AcademicSnapshot,
        nowMillis: Long,
        timeZone: TimeZone
    ): WidgetAgendaItem? {
        val today = DateMath.dayKeyFor(nowMillis, timeZone)
        val dow = DateMath.dayOfWeek(today, timeZone)

        val classAgenda = snapshot.classSessions
            .filter { it.dayOfWeek == dow }
            .map { session ->
                val start = DateMath.atTimeMillis(today, session.startHour, session.startMinute, timeZone = timeZone)
                val end = DateMath.atTimeMillis(today, session.endHour, session.endMinute, timeZone = timeZone)
                WidgetAgendaItem(
                    id = session.id,
                    title = "${session.courseCode} ${session.sessionType}",
                    subtitle = session.location.ifBlank { session.courseTitle },
                    startAtMillis = start,
                    endAtMillis = end,
                    isClassSession = true,
                    courseId = session.courseId
                )
            }
            .filter { it.endAtMillis > nowMillis }

        val eventAgenda = snapshot.externalEvents
            .filter { it.endAtMillis > nowMillis && DateMath.dayKeyFor(it.startAtMillis, timeZone) == today }
            .map { event ->
                WidgetAgendaItem(
                    id = event.id,
                    title = event.title,
                    subtitle = event.location.ifBlank { event.category },
                    startAtMillis = event.startAtMillis,
                    endAtMillis = event.endAtMillis,
                    isClassSession = false,
                    courseId = null
                )
            }

        return (classAgenda + eventAgenda).minByOrNull { it.startAtMillis }
    }
}
