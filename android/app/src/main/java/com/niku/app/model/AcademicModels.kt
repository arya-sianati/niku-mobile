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
    val officeLocation: String,
    val officeHours: String,
    val meetingSummary: String,
    val room: String,
    val credits: Int,
    val currentGradePercent: Double,
    val letterGrade: String,
    val defaultColorToken: CourseColorToken,
    val defaultFavorite: Boolean,
    val syllabusSummary: String,
    val gradingPolicyNote: String,
    /** Explicit null when instructor disables/restricts class statistics; never fabricated. */
    val classStats: GradeClassStats?,
    val statsRestrictionNote: String? = null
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

data class Announcement(
    val id: String,
    val courseId: String,
    val title: String,
    val body: String,
    val author: String,
    val postedAtMillis: Long,
    val isPinned: Boolean = false,
    val isImportant: Boolean = false
)

enum class ContentType(val label: String) {
    PDF("PDF"),
    DOCUMENT("Document"),
    VIDEO("Video"),
    WEB_LINK("Web Link"),
    READING("Reading")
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
    val estimatedCacheBytes: Long
)

data class CourseModule(
    val id: String,
    val courseId: String,
    val title: String,
    val description: String,
    val orderIndex: Int,
    val items: List<ContentItem>
)

enum class TaskKind(val displayLabel: String) {
    ASSIGNMENT("Assignment"),
    DISCUSSION("Discussion"),
    QUIZ("Quiz"),
    EXAM("Exam"),
    PROJECT("Project"),
    PERSONAL("Personal")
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
    val submissionHint: String? = null
)

data class TaskSubmissionRecord(
    val taskId: String,
    val draftText: String,
    val submittedText: String?,
    val attachmentName: String?,
    val status: BrightspaceSubmissionStatus,
    val updatedAtMillis: Long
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

data class GradeItem(
    val id: String,
    val courseId: String,
    val categoryName: String,
    val title: String,
    val pointsEarned: Double?,
    val pointsPossible: Double,
    val gradedAtMillis: Long?,
    val feedback: String?,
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
    data class CourseActivities(val courseId: String) : DeepLinkTarget()
    data class CourseGrades(val courseId: String) : DeepLinkTarget()
    data class CourseAnnouncements(val courseId: String) : DeepLinkTarget()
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
