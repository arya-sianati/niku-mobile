package com.niku.app.search

import com.niku.app.model.CourseMoreToolKind

/**
 * Canonical 7 category chips in binding display order.
 */
enum class SearchCategory(val id: String, val label: String) {
    ALL("all", "All"),
    COURSES("courses", "Courses"),
    ACTIVITIES("activities", "Activities"),
    CONTENT("content", "Content"),
    DISCUSSIONS("discussions", "Discussions"),
    UPDATES("updates", "Updates"),
    MORE("more", "More")
}

enum class SearchTermFilter(val label: String) {
    ALL("All Terms"),
    CURRENT("Current"),
    ARCHIVED("Archived")
}

enum class SearchCompletionFilter(val label: String) {
    ALL("All"),
    UNFINISHED("Unfinished"),
    COMPLETED("Completed")
}

/**
 * 17 authorized searchable entity types.
 */
enum class SearchEntityKind(val displayType: String, val typePriority: Int) {
    COURSE("Course", 1),
    COURSE_INFO("Course Info", 2),
    ACTIVITY("Activity", 3),
    PERSONAL_TASK("Personal Task", 4),
    EXTERNAL_EVENT("Event", 5),
    CONTENT_ITEM("Content", 6),
    PDF_DOCUMENT("PDF", 7),
    ATTACHMENT_RESOURCE("Attachment", 8),
    CONTENT_MODULE("Module", 9),
    ANNOUNCEMENT("Announcement", 10),
    DISCUSSION_TOPIC("Discussion Topic", 11),
    GRADE_ITEM("Grade", 12),
    NOTIFICATION("Update", 13),
    COURSE_MORE_TOOL("Course Tool", 14),
    SETTINGS_DESTINATION("Settings", 15),
    DISCUSSION_THREAD("Thread", 16),
    DISCUSSION_POST("Reply", 17)
}

enum class SearchSettingsDestination(
    val id: String,
    val title: String,
    val subtitle: String,
    val keywords: String
) {
    APPEARANCE(
        id = "appearance",
        title = "Appearance & Theme",
        subtitle = "System, Light, or Dark theme preference",
        keywords = "theme dark light system appearance mode"
    ),
    COURSE_COLORS(
        id = "course-colors",
        title = "Course Colors & Favorites",
        subtitle = "Customize course accent colors and favorites",
        keywords = "course colors favorites star customize palette"
    ),
    REMINDERS(
        id = "reminders",
        title = "Notifications & Reminders",
        subtitle = "Deadline reminders, quiet hours, and schedule preview",
        keywords = "notifications reminders quiet hours schedule alerts deadline"
    ),
    CLEAR_CACHE(
        id = "clear-cache",
        title = "Data & Storage",
        subtitle = "Cache breakdown, automatic downloads, per-course & clear storage",
        keywords = "clear cache storage offline pdf downloads disk space wifi mobile data"
    ),
    SPOTLIGHT_INDEXING(
        id = "spotlight-indexing",
        title = "Device Search Indexing",
        subtitle = "Control AppSearch and launcher shortcut indexing",
        keywords = "device search indexing spotlight appsearch shortcuts privacy"
    ),
    DEMO_MODE(
        id = "demo-mode",
        title = "Brightspace & Demo Mode",
        subtitle = "UCM Brightspace demo scope and privacy details",
        keywords = "demo mode brightspace ucm privacy connection status about"
    )
}

enum class PdfTextExtractionStatus {
    READY,
    ENCRYPTED,
    NO_EXTRACTABLE_TEXT
}

/**
 * Normalized bounding box [0..1] in page coordinate space for a contiguous character span on a PDF page.
 */
data class PdfWordBox(
    val charStart: Int,
    val charEnd: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class PdfPageTextRecord(
    val pageIndex: Int,
    val text: String,
    val wordBoxes: List<PdfWordBox> = emptyList()
)

data class PdfDocumentIndexEntry(
    val documentId: String,
    val filePath: String,
    val fileSize: Long,
    val modifiedAtMillis: Long,
    val status: PdfTextExtractionStatus,
    val pages: List<PdfPageTextRecord>
)

data class PdfPageHighlightMatch(
    val matchIndex: Int,
    val pageIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val boxes: List<PdfWordBox>
)

data class PdfSearchMatchSummary(
    val totalOccurrences: Int,
    val bestPageIndex: Int,
    val bestPageSnippet: String,
    val bestPageOccurrences: Int,
    val extractionStatus: PdfTextExtractionStatus
)

sealed class SearchRouteTarget {
    data class CourseOverview(val courseId: String) : SearchRouteTarget()
    data class CourseInfo(val courseId: String) : SearchRouteTarget()
    data class CourseContent(val courseId: String, val contentItemId: String) : SearchRouteTarget()
    data class PdfDocument(
        val viewerItemId: String,
        val courseId: String?,
        val contentItemId: String? = null,
        val taskId: String? = null,
        val attachmentId: String? = null,
        val announcementId: String? = null,
        val pageIndex: Int = 0,
        val searchQuery: String? = null
    ) : SearchRouteTarget()
    data class CourseActivities(val courseId: String, val activityId: String?) : SearchRouteTarget()
    data class CourseGrades(val courseId: String, val activityId: String? = null) : SearchRouteTarget()
    data class CourseAnnouncements(val courseId: String, val announcementId: String?) : SearchRouteTarget()
    data class CourseDiscussionTopic(val courseId: String, val topicId: String) : SearchRouteTarget()
    data class CourseDiscussionThread(
        val courseId: String,
        val topicId: String,
        val threadId: String,
        val highlightedPostId: String? = null
    ) : SearchRouteTarget()
    data class CourseMoreTool(val courseId: String, val toolKind: CourseMoreToolKind) : SearchRouteTarget()
    data class TaskDetail(val taskId: String) : SearchRouteTarget()
    data class ExternalEvent(val eventId: String) : SearchRouteTarget()
    data class SettingsDestination(val destination: SearchSettingsDestination) : SearchRouteTarget()
}

data class SearchSnippet(
    val text: String,
    val highlightRanges: List<IntRange> = emptyList()
)

data class SearchResult(
    val entityKind: SearchEntityKind,
    val canonicalId: String,
    val title: String,
    val subtitle: String,
    val badgeLabel: String? = null,
    val courseId: String? = null,
    val courseCode: String? = null,
    val termId: String? = null,
    val isCurrentTerm: Boolean = true,
    val snippet: SearchSnippet = SearchSnippet(""),
    val score: Double = 0.0,
    val category: SearchCategory,
    val routeTarget: SearchRouteTarget,
    val isCompleted: Boolean? = null,
    val isUnread: Boolean? = null,
    val dueAtMillis: Long? = null,
    val activityTimestampMillis: Long? = null,
    val pdfPageIndex: Int? = null,
    val pdfOccurrenceCount: Int? = null
) {
    val canonicalKey: String get() = "${entityKind.name}:$canonicalId"
}

data class RecentSearchEntry(
    val query: String,
    val timestampMillis: Long
)

data class RecentlyOpenedEntry(
    val canonicalKey: String,
    val entityKind: SearchEntityKind,
    val canonicalId: String,
    val title: String,
    val subtitle: String,
    val courseId: String? = null,
    val courseCode: String? = null,
    val badgeLabel: String? = null,
    val routeTarget: SearchRouteTarget,
    val timestampMillis: Long
)

enum class SearchOrigin {
    HOME,
    COURSES
}

data class SearchSessionState(
    val isOpen: Boolean = false,
    val origin: SearchOrigin = SearchOrigin.HOME,
    val query: String = "",
    val selectedCategory: SearchCategory = SearchCategory.ALL,
    val selectedCourseIds: Set<String> = emptySet(),
    val coursesInitialized: Boolean = false,
    val termFilter: SearchTermFilter = SearchTermFilter.ALL,
    val completionFilter: SearchCompletionFilter = SearchCompletionFilter.ALL,
    val results: List<SearchResult> = emptyList(),
    val activeNlLabels: List<String> = emptyList(),
    val zeroCoursesSelected: Boolean = false,
    val scrollIndex: Int = 0,
    val scrollOffsetPx: Int = 0
) {
    val hasActiveFilters: Boolean
        get() = selectedCategory != SearchCategory.ALL ||
            termFilter != SearchTermFilter.ALL ||
            completionFilter != SearchCompletionFilter.ALL ||
            zeroCoursesSelected
}

sealed class DeepLinkValidationResult {
    data class Valid(val target: SearchRouteTarget) : DeepLinkValidationResult()
    data class Restricted(val reason: String, val fallbackTarget: SearchRouteTarget? = null) : DeepLinkValidationResult()
    data class Unavailable(val reason: String) : DeepLinkValidationResult()
}

data class SpotlightAllowlistRecord(
    val uniqueId: String,
    val entityKind: SearchEntityKind,
    val title: String,
    val subtitle: String,
    val keywords: List<String>,
    val deepLinkUri: String
)
