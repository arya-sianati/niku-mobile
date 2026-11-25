package com.niku.app.model

enum class CourseColorToken(
    val id: String,
    val displayName: String,
    val hex: String,
    val argb: Long
) {
    COBALT("cobalt", "Cobalt", "#2563EB", 0xFF2563EB),
    EMERALD("emerald", "Emerald", "#059669", 0xFF059669),
    VIOLET("violet", "Violet", "#7C3AED", 0xFF7C3AED),
    AMBER("amber", "Amber", "#D97706", 0xFFD97706),
    ROSE("rose", "Rose", "#E11D48", 0xFFE11D48),
    TEAL("teal", "Teal", "#0D9488", 0xFF0D9488),
    INDIGO("indigo", "Indigo", "#4F46E5", 0xFF4F46E5),
    CYAN("cyan", "Cyan", "#0891B2", 0xFF0891B2);

    companion object {
        fun fromId(id: String?): CourseColorToken {
            return entries.firstOrNull { it.id == id } ?: COBALT
        }
    }
}

data class Term(
    val id: String,
    val name: String,
    val isCurrent: Boolean,
    val isArchived: Boolean
)

data class Course(
    val id: String,
    val termId: String,
    val code: String,
    val title: String,
    val instructor: String,
    val instructorEmail: String,
    val description: String = "",
    val startDate: String? = null,
    val endDate: String? = null,
    val credits: Int,
    val currentGradePercent: Double,
    val letterGrade: String,
    val defaultColorToken: CourseColorToken,
    val defaultFavorite: Boolean,
    val gradingPolicyNote: String,
    val syllabusContentItemId: String? = null,
    val classStatsPermitted: Boolean = true,
    /** Explicit null when instructor disables/restricts class statistics; never fabricated. */
    val classStats: GradeClassStats?,
    val statsRestrictionNote: String? = null,
    val officeLocation: String = "",
    val officeHours: String = "",
    val meetingSummary: String = "",
    val room: String = "",
    val syllabusSummary: String = ""
)

data class ClassSession(
    val id: String,
    val courseId: String,
    val courseCode: String,
    val courseTitle: String,
    /** Calendar.SUNDAY (1) .. Calendar.SATURDAY (7) */
    val dayOfWeek: Int,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val location: String,
    val instructor: String,
    val sessionType: String = "Lecture"
)

data class ResolvedClassSession(
    val session: ClassSession,
    val startAtMillis: Long,
    val endAtMillis: Long,
    val isFinished: Boolean,
    val isInProgress: Boolean
)

data class AnnouncementAttachment(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val type: String,
    val url: String
) {
    val formattedSize: String
        get() {
            if (sizeBytes <= 0) return ""
            val kb = sizeBytes / 1024.0
            val mb = kb / 1024.0
            return if (mb >= 1.0) {
                String.format(java.util.Locale.US, "%.1f MB", mb)
            } else {
                String.format(java.util.Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
            }
        }
}

data class Announcement(
    val id: String,
    val courseId: String,
    val title: String,
    val body: String,
    val author: String,
    val postedAtMillis: Long,
    val isPinned: Boolean = false,
    val isImportant: Boolean = false,
    val bodyHtml: String? = null,
    val attachments: List<AnnouncementAttachment> = emptyList(),
    val authorRole: String? = null,
    val isRead: Boolean = true
)

enum class ContentType(val label: String) {
    PDF("PDF"),
    DOCUMENT("Document"),
    VIDEO("Video"),
    WEB_LINK("Web Resource"),
    READING("Reading"),
    QUIZ_LINK("Quiz Link")
}

data class ContentItem(
    val id: String,
    val courseId: String,
    val moduleId: String,
    val submoduleTitle: String?,
    val title: String,
    val type: ContentType,
    val summary: String,
    val urlOrReference: String,
    val durationOrPages: String,
    val updatedAtMillis: Long,
    val estimatedCacheBytes: Long,
    val bodyText: String = "",
    val pdfPages: List<String> = emptyList(),
    val linkedTaskId: String? = null,
    val simulateUnsupportedFormat: Boolean = false
)

data class CourseSubmodule(
    val id: String,
    val title: String,
    val description: String,
    val items: List<ContentItem>
)

data class CourseModule(
    val id: String,
    val courseId: String,
    val title: String,
    val description: String,
    val orderIndex: Int,
    val submodules: List<CourseSubmodule> = emptyList(),
    val directItems: List<ContentItem> = emptyList()
) {
    val items: List<ContentItem>
        get() = directItems + submodules.flatMap { it.items }
}

enum class TaskKind(val displayLabel: String) {
    ASSIGNMENT("Assignment"),
    DISCUSSION("Discussion"),
    QUIZ("Quiz"),
    EXAM("Exam"),
    PROJECT("Project"),
    PERSONAL("Personal")
}

enum class SubmissionType(val displayLabel: String) {
    FILE("File Upload"),
    FILE_OR_TEXT("File or Text"),
    TEXT_ONLY("Text Only"),
    ON_PAPER("In Person / On Paper"),
    OBSERVED_IN_PERSON("Observed in Person");

    val allowsFileUpload: Boolean
        get() = this == FILE || this == FILE_OR_TEXT
}

data class SelectedSubmissionFile(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val sizeBytes: Long,
    val uriString: String? = null,
    val mimeType: String = "application/octet-stream",
    val localCachePath: String? = null
) {
    val formattedSize: String
        get() {
            if (sizeBytes < 1024) return "$sizeBytes B"
            val kb = sizeBytes / 1024.0
            if (kb < 1024) return String.format(java.util.Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            return String.format(java.util.Locale.US, "%.1f MB", mb)
        }
}

/**
 * Brightspace LMS submission state — strictly distinct from manual Planner completion!
 */
enum class BrightspaceSubmissionStatus(val displayLabel: String) {
    NONE("Personal Task"),
    NOT_SUBMITTED("Not Submitted"),
    DRAFT_SAVED("Draft Saved"),
    SUBMITTED("Submitted"),
    GRADED("Graded");

    val isSubmittedOrGraded: Boolean
        get() = this == SUBMITTED || this == GRADED
}

data class TaskAttachment(
    val id: String,
    val title: String,
    val type: ContentType,
    val reference: String,
    val pagesOrDuration: String,
    val summary: String,
    val bodyText: String = "",
    val pdfPages: List<String> = emptyList(),
    val simulateUnsupportedFormat: Boolean = false
)

data class RubricCriterion(
    val id: String,
    val title: String,
    val pointsEarned: Double?,
    val pointsPossible: Double,
    val comment: String
)

data class AcademicTask(
    val id: String,
    val courseId: String?,
    val courseCode: String?,
    val title: String,
    val description: String,
    val kind: TaskKind,
    val dueAtMillis: Long,
    val pointsPossible: Double? = null,
    val brightspaceStatus: BrightspaceSubmissionStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
    val submittedAtMillis: Long? = null,
    val isPersonal: Boolean = false,
    val createdAtMillis: Long = 0L,
    val submissionHint: String? = null,
    val attachments: List<TaskAttachment> = emptyList(),
    val rubric: List<RubricCriterion> = emptyList(),
    val sampleSubmissionFiles: List<String> = emptyList(),
    val classStatsPermitted: Boolean = true,
    val classStats: GradeClassStats? = null,
    val statsRestrictionNote: String? = null,
    val requiresLockDownBrowser: Boolean = false,
    val quizTimeLimitMinutes: Int? = null,
    val quizAttemptsAllowed: Int? = null,
    val seedDiscussionPosts: List<DiscussionReply> = emptyList(),
    val submissionType: SubmissionType = SubmissionType.FILE_OR_TEXT,
    val dropboxFolderId: String? = null,
    val allowsResubmission: Boolean = true,
    val resubmissionPolicyNote: String? = null
)

data class TaskSubmissionRecord(
    val taskId: String,
    val draftText: String,
    val submittedText: String?,
    val attachmentName: String?,
    val status: BrightspaceSubmissionStatus,
    val updatedAtMillis: Long,
    val submittedFiles: List<SelectedSubmissionFile> = emptyList(),
    val submissionComments: String? = null
)

data class DiscussionReply(
    val id: String,
    val taskId: String,
    val authorName: String,
    val body: String,
    val postedAtMillis: Long,
    val isOwnReply: Boolean
)

data class GradeCategoryWeight(
    val id: String,
    val courseId: String,
    val categoryName: String,
    val weightPercent: Double,
    val earnedPercent: Double?
)

data class GradeClassStats(
    val classAveragePercent: Double,
    val classMedianPercent: Double? = null,
    val highPercent: Double? = null,
    val lowPercent: Double? = null
)

enum class GradableActivityStatus(val displayLabel: String) {
    GRADED("Graded"),
    SUBMITTED_AWAITING_GRADE("Submitted — Awaiting Grade"),
    NOT_SUBMITTED("Not Submitted"),
    OVERDUE("Overdue")
}

data class GradeItem(
    val id: String,
    val courseId: String,
    val taskId: String? = null,
    val categoryName: String,
    val title: String,
    val pointsEarned: Double?,
    val pointsPossible: Double,
    val gradedAtMillis: Long?,
    val feedback: String?,
    val classStatsPermitted: Boolean = true,
    /** Null whenever Brightspace restricts/omits class statistics. */
    val classStats: GradeClassStats?,
    val statsRestrictionNote: String? = null
)

data class ExternalEvent(
    val id: String,
    val title: String,
    val category: String,
    val location: String,
    val organizer: String,
    val description: String,
    val startAtMillis: Long,
    val endAtMillis: Long
)

enum class NotificationCategory(val displayLabel: String) {
    GRADE("Grade"),
    ANNOUNCEMENT("Announcement"),
    CONTENT("Content"),
    ASSIGNMENT("Assignment"),
    DISCUSSION("Discussion"),
    QUIZ("Quiz"),
    REMINDER("Reminder")
}

sealed class DeepLinkTarget {
    data object Home : DeepLinkTarget()
    data class CourseOverview(val courseId: String) : DeepLinkTarget()
    data class CourseContent(val courseId: String, val contentItemId: String? = null) : DeepLinkTarget()
    data class CourseActivities(val courseId: String, val activityId: String? = null) : DeepLinkTarget()
    data class CourseGrades(val courseId: String, val activityId: String? = null) : DeepLinkTarget()
    data class CourseAnnouncements(val courseId: String, val announcementId: String? = null) : DeepLinkTarget()
    data class CourseDiscussion(val courseId: String, val topicId: String, val threadId: String? = null) : DeepLinkTarget()
    data class TaskDetail(val taskId: String) : DeepLinkTarget()
}

data class AcademicNotification(
    val id: String,
    val courseId: String,
    val courseCode: String,
    val title: String,
    val message: String,
    val category: NotificationCategory,
    val isImportant: Boolean,
    val createdAtMillis: Long,
    /** Updates sharing the same contentKey are grouped together to avoid noisy duplicates. */
    val contentKey: String,
    val deepLinkTarget: DeepLinkTarget
)

data class NotificationGroup(
    val contentKey: String,
    val latest: AcademicNotification,
    val items: List<AcademicNotification>,
    val hasUnread: Boolean,
    val unreadCount: Int
)

// --- Course Adaptive More Tools ---

enum class CourseMoreToolKind {
    ANNOUNCEMENTS,
    DISCUSSIONS,
    GROUPS,
    CHECKLISTS,
    SURVEYS,
    AWARDS,
    PEOPLE,
    COURSE_SPECIFIC
}

typealias MoreToolKind = CourseMoreToolKind

data class DiscussionDraft(
    val accountId: String = "ucm",
    val courseId: String,
    val topicId: String,
    val threadId: String,
    val replyTargetId: String? = null,
    val replyTargetAuthor: String? = null,
    val text: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val key: String
        get() = buildKey(accountId, courseId, topicId, threadId, replyTargetId)

    companion object {
        fun buildKey(
            accountId: String,
            courseId: String,
            topicId: String,
            threadId: String,
            replyTargetId: String?
        ): String {
            val target = if (replyTargetId.isNullOrBlank()) "root" else replyTargetId
            return "draft:$accountId:$courseId:$topicId:$threadId:$target"
        }
    }
}

data class DiscussionTopic(
    val id: String,
    val courseId: String,
    val title: String,
    val description: String,
    val mustPostFirst: Boolean = false,
    val isLocked: Boolean = false,
    val isModerated: Boolean = false,
    val linkedTaskId: String? = null
)

data class DiscussionThread(
    val id: String,
    val topicId: String,
    val courseId: String,
    val title: String,
    val authorName: String,
    val authorRole: String = "Student",
    val body: String,
    val bodyHtml: String? = null,
    val postedAtMillis: Long,
    val isOwnThread: Boolean = false,
    val attachments: List<String> = emptyList()
)

data class DiscussionPostReply(
    val id: String,
    val threadId: String,
    val parentReplyId: String? = null,
    val authorName: String,
    val authorRole: String = "Student",
    val body: String,
    val bodyHtml: String? = null,
    val postedAtMillis: Long,
    val isOwnReply: Boolean = false
)

data class CourseGroupInfo(
    val id: String,
    val groupName: String,
    val projectTopic: String,
    val members: List<String>
)

data class CourseChecklistItem(
    val id: String,
    val title: String,
    val subtitle: String
)

data class CourseSurvey(
    val id: String,
    val title: String,
    val prompt: String,
    val options: List<String>
)

data class CourseAward(
    val id: String,
    val title: String,
    val criteria: String,
    val isEarned: Boolean,
    val earnedLabel: String
)

data class CoursePerson(
    val id: String,
    val name: String,
    val role: String,
    val email: String
)

data class CourseSpecificTool(
    val id: String,
    val title: String,
    val subtitle: String,
    val entries: List<Pair<String, String>>
)

data class CourseMoreToolsBundle(
    val courseId: String,
    val enabledTools: Set<CourseMoreToolKind>,
    val groups: List<CourseGroupInfo> = emptyList(),
    val checklistItems: List<CourseChecklistItem> = emptyList(),
    val surveys: List<CourseSurvey> = emptyList(),
    val awards: List<CourseAward> = emptyList(),
    val people: List<CoursePerson> = emptyList(),
    val specificTool: CourseSpecificTool? = null
)

// --- Native Viewer Models (Phase C hook + Phase D Full Viewer Stack) ---

enum class ViewerKind(val label: String) {
    PDF("PDF"),
    DOCUMENT("Document"),
    VIDEO("Video"),
    WEB("Web"),
    DISCUSSION_DRAFT("Discussion Draft")
}

data class ViewerItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val kind: ViewerKind,
    val courseColorToken: CourseColorToken,
    val sourceReference: String,
    val summary: String = "",
    val documentBody: String = "",
    val pdfPages: List<String> = emptyList(),
    val quizHtmlPayload: String? = null,
    val requiresLockDownBrowser: Boolean = false,
    val hasActiveQuizOrForm: Boolean = false,
    val simulateUnsupportedFormat: Boolean = false,
    val pdfPageIndex: Int = 0,
    val pdfZoomScale: Float = 1.0f,
    val scrollOffsetPx: Int = 0,
    val videoPositionMs: Int = 0,
    val videoWasPlaying: Boolean = false,
    val webCurrentUrl: String? = null,
    val webTitle: String? = null,
    val webCanGoBack: Boolean = false,
    val webCanGoForward: Boolean = false,
    val courseId: String? = null,
    val topicId: String? = null,
    val threadId: String? = null,
    val replyTargetId: String? = null,
    val replyTargetAuthor: String? = null,
    val draftText: String = "",
    val pdfSearchQuery: String? = null,
    val pdfSearchJumpTrigger: Int = 0
)
