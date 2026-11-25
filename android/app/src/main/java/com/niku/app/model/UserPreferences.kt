package com.niku.app.model

import com.niku.app.search.RecentSearchEntry
import com.niku.app.search.RecentlyOpenedEntry

enum class PlannerSegment(val label: String) {
    TODO("To-Do"),
    CALENDAR("Calendar")
}

enum class TodoGrouping(val label: String) {
    DUE_DATE("Due Date"),
    COURSE("Course")
}

enum class AppearanceMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class UpdatesFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread")
}

enum class NotificationFilterMode(val label: String) {
    ALL("All Updates"),
    IMPORTANT_ONLY("Important Only")
}

data class NotificationSettings(
    val enabled: Boolean = true,
    val filterMode: NotificationFilterMode = NotificationFilterMode.ALL,
    val deadlineRemindersEnabled: Boolean = true,
    val preferredReminderHour: Int = 8,
    val preferredReminderMinute: Int = 0,
    val quietHoursEnabled: Boolean = true,
    val quietHoursStartHour: Int = 22,
    val quietHoursStartMinute: Int = 0,
    val quietHoursEndHour: Int = 7,
    val quietHoursEndMinute: Int = 0
)

data class PersistedAppState(
    val plannerLastSegment: PlannerSegment = PlannerSegment.TODO,
    val todoGrouping: TodoGrouping = TodoGrouping.DUE_DATE,
    val showCompletedInPlanner: Boolean = false,
    val autoHideFinishedClassesToday: Boolean = true,
    val calendarShowWeekends: Boolean = true,
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val selectedTermId: String? = null,
    val courseColorOverrides: Map<String, String> = emptyMap(),
    val courseFavoriteOverrides: Map<String, Boolean> = emptyMap(),
    val personalTasks: List<AcademicTask> = emptyList(),
    /** Kept strictly distinct from Brightspace submission status. */
    val manualCompletedTaskIds: Set<String> = emptySet(),
    val completedContentItemIds: Set<String> = emptySet(),
    val completedChecklistItemIds: Set<String> = emptySet(),
    val submittedSurveyResponses: Map<String, String> = emptyMap(),
    val taskSubmissions: Map<String, TaskSubmissionRecord> = emptyMap(),
    val discussionReplies: Map<String, List<DiscussionReply>> = emptyMap(),
    val userCreatedThreads: List<DiscussionThread> = emptyList(),
    val userPostReplies: List<DiscussionPostReply> = emptyList(),
    val discussionDrafts: Map<String, String> = emptyMap(),
    val discussionDraftRecords: Map<String, DiscussionDraft> = emptyMap(),
    val readAnnouncementIds: Set<String> = emptySet(),
    val readNotificationIds: Set<String> = emptySet(),
    val notificationSettings: NotificationSettings = NotificationSettings(),
    val cacheClearedAtMillis: Long? = null,
    val spotlightIndexingEnabled: Boolean = true,
    val recentSearchQueries: List<RecentSearchEntry> = emptyList(),
    val recentlyOpenedItems: List<RecentlyOpenedEntry> = emptyList()
) {
    val showCompletedInTodo: Boolean get() = showCompletedInPlanner
}
