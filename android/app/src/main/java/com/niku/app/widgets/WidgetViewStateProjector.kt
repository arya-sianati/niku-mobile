package com.niku.app.widgets

import com.niku.app.util.DateMath
import java.util.TimeZone

data class DailySummaryViewState(
    val emptyState: WidgetEmptyState?,
    val overdueCount: Int,
    val dueTodayCount: Int,
    val dueThisWeekCount: Int,
    val completedTodayCount: Int,
    val filterCourseCode: String?,
    val headerDeepLinkUri: String = "niku://planner"
)

data class NextDeadlineViewState(
    val emptyState: WidgetEmptyState?,
    val deadline: WidgetDeadlineItem?,
    val exactSameDueCount: Int,
    val formattedDueLabel: String?,
    val deepLinkUri: String
)

data class UpcomingDeadlinesViewState(
    val emptyState: WidgetEmptyState?,
    val items: List<WidgetDeadlineItem>,
    val filterCourseCode: String?,
    val headerDeepLinkUri: String = "niku://planner"
)

data class IndividualCourseViewState(
    val emptyState: WidgetEmptyState?,
    val course: WidgetCourseItem?,
    val gradeDisplayText: String?,
    val gradeEmptyState: WidgetEmptyState?,
    val deadlines: List<WidgetDeadlineItem>,
    val headerDeepLinkUri: String
)

data class UpdatesViewState(
    val emptyState: WidgetEmptyState?,
    val unreadCount: Int,
    val items: List<WidgetUpdateItem>,
    val isRedacted: Boolean,
    val headerDeepLinkUri: String = "niku://updates"
)

object WidgetViewStateProjector {

    fun projectDailySummary(
        snapshot: WidgetSnapshot?,
        config: WidgetConfig,
        nowMillis: Long,
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): DailySummaryViewState {
        if (snapshot == null || snapshot.isStale(nowMillis)) {
            return DailySummaryViewState(
                emptyState = WidgetEmptyState.MISSING_OR_OUTDATED_SNAPSHOT,
                overdueCount = 0,
                dueTodayCount = 0,
                dueThisWeekCount = 0,
                completedTodayCount = 0,
                filterCourseCode = null
            )
        }

        val courseId = config.courseId
        val filterCourse = courseId?.let { id -> snapshot.courses.firstOrNull { it.id == id } }

        val (overdue, dueToday, dueThisWeek, completedToday) = if (courseId == null) {
            listOf(
                snapshot.dailySummary.overdueCount,
                snapshot.dailySummary.dueTodayCount,
                snapshot.dailySummary.dueThisWeekCount,
                snapshot.dailySummary.completedTodayCount
            )
        } else {
            val today = DateMath.dayKeyFor(nowMillis, timeZone)
            val weekEnd = DateMath.addDays(today, 7, timeZone)
            val scoped = snapshot.upcomingDeadlines.filter { it.courseId == courseId }
            val unfinished = scoped.filter { !it.isCompleted }
            val od = unfinished.count { it.dueAtMillis < nowMillis }
            val dt = unfinished.count { DateMath.dayKeyFor(it.dueAtMillis, timeZone) == today }
            val dw = unfinished.count {
                val d = DateMath.dayKeyFor(it.dueAtMillis, timeZone)
                d > today && d <= weekEnd
            }
            val ct = scoped.count {
                it.isCompleted &&
                    it.completedAtMillis != null &&
                    DateMath.dayKeyFor(it.completedAtMillis, timeZone) == today
            }
            listOf(od, dt, dw, ct)
        }

        val empty = if (overdue == 0 && dueToday == 0 && dueThisWeek == 0) {
            WidgetEmptyState.ALL_CAUGHT_UP
        } else {
            null
        }

        return DailySummaryViewState(
            emptyState = empty,
            overdueCount = overdue,
            dueTodayCount = dueToday,
            dueThisWeekCount = dueThisWeek,
            completedTodayCount = completedToday,
            filterCourseCode = filterCourse?.code
        )
    }

    fun projectNextDeadline(
        snapshot: WidgetSnapshot?,
        config: WidgetConfig,
        nowMillis: Long,
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): NextDeadlineViewState {
        if (snapshot == null || snapshot.isStale(nowMillis)) {
            return NextDeadlineViewState(
                emptyState = WidgetEmptyState.MISSING_OR_OUTDATED_SNAPSHOT,
                deadline = null,
                exactSameDueCount = 0,
                formattedDueLabel = null,
                deepLinkUri = "niku://planner"
            )
        }

        val courseId = config.courseId
        val candidateList = if (courseId == null) {
            snapshot.upcomingDeadlines.filter { !it.isCompleted }
        } else {
            snapshot.upcomingDeadlines.filter { !it.isCompleted && it.courseId == courseId }
        }

        val first = if (courseId == null) snapshot.nextDeadline else candidateList.firstOrNull()
        if (first == null) {
            return NextDeadlineViewState(
                emptyState = WidgetEmptyState.NO_UPCOMING_DEADLINES,
                deadline = null,
                exactSameDueCount = 0,
                formattedDueLabel = null,
                deepLinkUri = "niku://planner"
            )
        }

        val sameCount = if (courseId == null) {
            snapshot.exactSameDueCount
        } else {
            (candidateList.count { it.dueAtMillis == first.dueAtMillis } - 1).coerceAtLeast(0)
        }

        return NextDeadlineViewState(
            emptyState = null,
            deadline = first,
            exactSameDueCount = sameCount,
            formattedDueLabel = WidgetFormatting.formatDueLabel(first.dueAtMillis, nowMillis, timeZone),
            deepLinkUri = first.deepLinkUri
        )
    }

    fun projectUpcomingDeadlines(
        snapshot: WidgetSnapshot?,
        config: WidgetConfig,
        nowMillis: Long
    ): UpcomingDeadlinesViewState {
        if (snapshot == null || snapshot.isStale(nowMillis)) {
            return UpcomingDeadlinesViewState(
                emptyState = WidgetEmptyState.MISSING_OR_OUTDATED_SNAPSHOT,
                items = emptyList(),
                filterCourseCode = null
            )
        }

        val courseId = config.courseId
        val filterCourse = courseId?.let { id -> snapshot.courses.firstOrNull { it.id == id } }
        val filtered = snapshot.upcomingDeadlines
            .filter { courseId == null || it.courseId == courseId }
            .filter { config.includeCompleted || !it.isCompleted }

        val empty = if (filtered.isEmpty()) WidgetEmptyState.NO_UPCOMING_DEADLINES else null
        return UpcomingDeadlinesViewState(
            emptyState = empty,
            items = filtered,
            filterCourseCode = filterCourse?.code
        )
    }

    fun projectIndividualCourse(
        snapshot: WidgetSnapshot?,
        config: WidgetConfig,
        nowMillis: Long,
        isLockScreen: Boolean = false
    ): IndividualCourseViewState {
        if (snapshot == null || snapshot.isStale(nowMillis)) {
            return IndividualCourseViewState(
                emptyState = WidgetEmptyState.MISSING_OR_OUTDATED_SNAPSHOT,
                course = null,
                gradeDisplayText = null,
                gradeEmptyState = null,
                deadlines = emptyList(),
                headerDeepLinkUri = "niku://planner"
            )
        }

        if (snapshot.courses.isEmpty()) {
            return IndividualCourseViewState(
                emptyState = WidgetEmptyState.NO_AVAILABLE_COURSES,
                course = null,
                gradeDisplayText = null,
                gradeEmptyState = null,
                deadlines = emptyList(),
                headerDeepLinkUri = "niku://planner"
            )
        }

        val courseId = config.courseId
        val course = courseId?.let { id -> snapshot.courses.firstOrNull { it.id == id } }
        if (course == null) {
            return IndividualCourseViewState(
                emptyState = WidgetEmptyState.UNAVAILABLE_SELECTED_COURSE,
                course = null,
                gradeDisplayText = null,
                gradeEmptyState = null,
                deadlines = emptyList(),
                headerDeepLinkUri = "niku://planner"
            )
        }

        val redactGrade = snapshot.privacySettings.hideGradesOnWidgets ||
            (isLockScreen && snapshot.privacySettings.hideSensitiveOnLockScreen)
        val gradeAvailable = !redactGrade && !course.isGradeRestricted && course.publishedGradePercent != null
        val gradeDisplay = if (gradeAvailable) {
            WidgetFormatting.formatGrade(course.publishedGradePercent, course.letterGrade)
        } else {
            null
        }
        val gradeEmpty = if (!gradeAvailable) WidgetEmptyState.NO_AVAILABLE_GRADE else null

        val deadlines = course.upcomingDeadlines.filter { config.includeCompleted || !it.isCompleted }

        return IndividualCourseViewState(
            emptyState = null,
            course = course,
            gradeDisplayText = gradeDisplay,
            gradeEmptyState = gradeEmpty,
            deadlines = deadlines,
            headerDeepLinkUri = course.deepLinkUri
        )
    }

    fun projectUpdates(
        snapshot: WidgetSnapshot?,
        config: WidgetConfig,
        nowMillis: Long,
        isLockScreen: Boolean = false
    ): UpdatesViewState {
        if (snapshot == null || snapshot.isStale(nowMillis)) {
            return UpdatesViewState(
                emptyState = WidgetEmptyState.MISSING_OR_OUTDATED_SNAPSHOT,
                unreadCount = 0,
                items = emptyList(),
                isRedacted = false
            )
        }

        val redact = isLockScreen && snapshot.privacySettings.hideSensitiveOnLockScreen
        val courseId = config.courseId
        val baseItems = snapshot.updates.items
            .filter { courseId == null || it.courseId == courseId }
            .filter { !config.unreadOnly || it.isUnread }

        val unreadCount = if (courseId == null) {
            snapshot.updates.unreadCount
        } else {
            baseItems.count { it.isUnread }
        }

        val projectedItems = if (redact) {
            baseItems.map { item ->
                item.copy(
                    title = "${item.courseCode} Update",
                    message = "Open Niku to view details"
                )
            }
        } else {
            baseItems
        }

        val empty = if (projectedItems.isEmpty() || (config.unreadOnly && unreadCount == 0)) {
            WidgetEmptyState.NO_UNREAD_UPDATES
        } else {
            null
        }

        return UpdatesViewState(
            emptyState = empty,
            unreadCount = unreadCount,
            items = projectedItems,
            isRedacted = redact
        )
    }
}
