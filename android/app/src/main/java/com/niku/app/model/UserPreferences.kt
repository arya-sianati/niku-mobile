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

enum class ResourceCategory(val label: String, val dirName: String) {
    DOCUMENTS("Documents", "documents"),
    VIDEOS("Videos", "videos"),
    IMAGES("Images", "images"),
    OTHER("Other", "other")
}

enum class MaxCacheTier(val label: String, val maxBytes: Long?) {
    GB_1("1 GB", 1L * 1024L * 1024L * 1024L),
    GB_2("2 GB", 2L * 1024L * 1024L * 1024L),
    GB_5("5 GB", 5L * 1024L * 1024L * 1024L),
    GB_10("10 GB", 10L * 1024L * 1024L * 1024L),
    UNLIMITED("Unlimited", null)
}

data class DataStorageSettings(
    val wifiAutoDownloadEnabled: Boolean = true,
    val mobileAutoDownloadEnabled: Boolean = false,
    val wifiLimitsMB: Map<ResourceCategory, Int> = defaultWifiLimitsMB(),
    val mobileLimitsMB: Map<ResourceCategory, Int> = defaultMobileLimitsMB(),
    val maxCacheTier: MaxCacheTier = MaxCacheTier.GB_5
) {
    fun limitMBFor(category: ResourceCategory, onWifi: Boolean): Int {
        val map = if (onWifi) wifiLimitsMB else mobileLimitsMB
        val fallback = if (onWifi) defaultWifiLimitsMB() else defaultMobileLimitsMB()
        return (map[category] ?: fallback[category] ?: 0).coerceAtLeast(0)
    }

    fun limitBytesFor(category: ResourceCategory, onWifi: Boolean): Long =
        limitMBFor(category, onWifi).toLong() * 1024L * 1024L

    companion object {
        fun defaultWifiLimitsMB(): Map<ResourceCategory, Int> = mapOf(
            ResourceCategory.DOCUMENTS to 20,
            ResourceCategory.VIDEOS to 100,
            ResourceCategory.IMAGES to 10,
            ResourceCategory.OTHER to 10
        )

        fun defaultMobileLimitsMB(): Map<ResourceCategory, Int> = mapOf(
            ResourceCategory.DOCUMENTS to 5,
            ResourceCategory.VIDEOS to 20,
            ResourceCategory.IMAGES to 5,
            ResourceCategory.OTHER to 5
        )
    }
}

data class TaskReminderOverride(
    val isMuted: Boolean = false,
    val customOffsetsMinutes: List<Int>? = null,
    val exactReminderAtMillis: Long? = null
)

data class CourseNotificationPreference(
    val isMuted: Boolean = false,
    val updatesEnabled: Boolean = true,
    val deadlinesEnabled: Boolean = true
)

data class SnoozedReminderRecord(
    val id: String,
    val taskId: String,
    val fireAtMillis: Long,
    val dueAtMillis: Long
)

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
    val quietHoursEndMinute: Int = 0,
    val morningSummaryEnabled: Boolean = true,
    val morningSummaryHour: Int = 8,
    val morningSummaryMinute: Int = 0,
    val typeOffsetsMinutes: Map<TaskKind, List<Int>> = defaultTypeOffsetsMinutes(),
    val groupSimultaneousReminders: Boolean = true,
    val classRemindersEnabled: Boolean = false,
    val classReminderOffsetMinutes: Int = 15,
    val updatesGradesEnabled: Boolean = true,
    val updatesAnnouncementsEnabled: Boolean = true,
    val updatesContentEnabled: Boolean = true,
    val hideSensitiveLockScreenDetails: Boolean = true
) {
    fun offsetsFor(kind: TaskKind): List<Int> =
        typeOffsetsMinutes[kind] ?: defaultTypeOffsetsMinutes()[kind] ?: listOf(120)

    companion object {
        fun defaultTypeOffsetsMinutes(): Map<TaskKind, List<Int>> = mapOf(
            TaskKind.ASSIGNMENT to listOf(120),
            TaskKind.DISCUSSION to listOf(120),
            TaskKind.QUIZ to listOf(1440, 120),
            TaskKind.EXAM to listOf(10080, 1440, 120),
            TaskKind.PROJECT to listOf(10080, 1440, 120),
            TaskKind.PERSONAL to listOf(120)
        )
    }
}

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
    /** Epoch millis when a task was manually marked complete; null for legacy entries. */
    val manualCompletedAtMs: Map<String, Long> = emptyMap(),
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
    val systemShortcutsEnabled: Boolean = true,
    val recentSearchQueries: List<RecentSearchEntry> = emptyList(),
    val recentlyOpenedItems: List<RecentlyOpenedEntry> = emptyList(),
    val taskReminderOverrides: Map<String, TaskReminderOverride> = emptyMap(),
    val courseNotificationPreferences: Map<String, CourseNotificationPreference> = emptyMap(),
    val snoozedReminders: List<SnoozedReminderRecord> = emptyList(),
    val hapticsEnabled: Boolean = true,
    val deliveredUpdateIds: Set<String> = emptySet(),
    val deliveredUpdateIdsInitialized: Boolean = false,
    val dataStorageSettings: DataStorageSettings = DataStorageSettings()
) {
    val showCompletedInTodo: Boolean get() = showCompletedInPlanner
}
