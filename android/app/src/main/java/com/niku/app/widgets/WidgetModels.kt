package com.niku.app.widgets

import com.niku.app.model.CourseColorToken
import com.niku.app.model.NotificationCategory

enum class WidgetKind(val id: String, val displayName: String) {
    DAILY_SUMMARY("daily_summary", "Daily Summary"),
    NEXT_DEADLINE("next_deadline", "Next Deadline"),
    UPCOMING_DEADLINES("upcoming_deadlines", "Upcoming Deadlines"),
    INDIVIDUAL_COURSE("individual_course", "Individual Course"),
    UPDATES("updates", "Updates");

    companion object {
        fun fromId(id: String?): WidgetKind? = entries.firstOrNull { it.id == id }
    }
}

enum class WidgetSizeClass {
    SMALL,
    MEDIUM,
    LARGE
}

enum class WidgetEmptyState(val title: String, val subtitle: String) {
    ALL_CAUGHT_UP("All Caught Up", "No overdue or upcoming deadlines this week."),
    NO_UPCOMING_DEADLINES("No Upcoming Deadlines", "You have no upcoming deadlines."),
    NO_UNREAD_UPDATES("No Unread Updates", "You're up to date on course announcements and grades."),
    NO_AVAILABLE_GRADE("Grade Unavailable", "Published grade is currently hidden or unavailable."),
    NO_AVAILABLE_COURSES("No Courses", "No courses are available for the current term."),
    UNAVAILABLE_SELECTED_COURSE("Course Unavailable", "Select a valid course in widget settings."),
    MISSING_OR_OUTDATED_SNAPSHOT("Open Niku to Refresh", "Widget data needs a refresh from the app.")
}

data class WidgetConfig(
    val widgetId: Int,
    val kind: WidgetKind,
    val courseId: String? = null,
    val includeCompleted: Boolean = false,
    val unreadOnly: Boolean = false
)

data class WidgetDailySummary(
    val overdueCount: Int,
    val dueTodayCount: Int,
    val dueThisWeekCount: Int,
    val completedTodayCount: Int
)

data class WidgetDeadlineItem(
    val id: String,
    val title: String,
    val courseId: String,
    val courseCode: String,
    val courseName: String,
    val courseColor: CourseColorToken,
    val dueAtMillis: Long,
    val isCompleted: Boolean,
    val isImportant: Boolean,
    val isPersonal: Boolean,
    val completedAtMillis: Long? = null
) {
    val deepLinkUri: String
        get() = if (isPersonal) "niku://personal/$id" else "niku://task/$id"
}

data class WidgetCourseItem(
    val id: String,
    val code: String,
    val name: String,
    val color: CourseColorToken,
    val publishedGradePercent: Double?,
    val letterGrade: String?,
    val isGradeRestricted: Boolean,
    val upcomingDeadlines: List<WidgetDeadlineItem>
) {
    val deepLinkUri: String
        get() = "niku://course/$id"
}

data class WidgetUpdateItem(
    val id: String,
    val courseId: String,
    val courseCode: String,
    val title: String,
    val message: String,
    val category: NotificationCategory,
    val isUnread: Boolean,
    val isImportant: Boolean,
    val createdAtMillis: Long,
    val deepLinkUri: String
)

data class WidgetUpdatesSnapshot(
    val unreadCount: Int,
    val items: List<WidgetUpdateItem>
)

data class WidgetAgendaItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val startAtMillis: Long,
    val endAtMillis: Long,
    val isClassSession: Boolean,
    val courseId: String?
)

data class WidgetPrivacySettings(
    val hideSensitiveOnLockScreen: Boolean = true,
    val hideGradesOnWidgets: Boolean = false
)

data class WidgetSnapshot(
    val version: Int = CURRENT_VERSION,
    val generatedAtMillis: Long,
    val dayKey: String,
    val timeZoneId: String,
    val dailySummary: WidgetDailySummary,
    val nextDeadline: WidgetDeadlineItem?,
    val exactSameDueCount: Int,
    val upcomingDeadlines: List<WidgetDeadlineItem>,
    val courses: List<WidgetCourseItem>,
    val updates: WidgetUpdatesSnapshot,
    val nextAgendaItem: WidgetAgendaItem?,
    val privacySettings: WidgetPrivacySettings = WidgetPrivacySettings()
) {
    companion object {
        const val CURRENT_VERSION = 1
        const val DEFAULT_MAX_STALE_MILLIS = 36L * 60L * 60L * 1000L
    }

    fun isCompatibleVersion(): Boolean = version == CURRENT_VERSION

    fun isStale(nowMillis: Long, maxAgeMillis: Long = DEFAULT_MAX_STALE_MILLIS): Boolean {
        if (!isCompatibleVersion()) return true
        return nowMillis - generatedAtMillis > maxAgeMillis
    }
}
