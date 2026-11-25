package com.niku.app.search

import com.niku.app.data.AcademicSnapshot
import com.niku.app.model.PersistedAppState

/**
 * Validates internal search routes, AppSearch / Spotlight URIs, and dynamic shortcut launches
 * against current authorization, existence, and post-first discussion rules.
 */
object SearchDeepLinkValidator {

    private const val URI_PREFIX = "niku://search/"

    fun buildUri(entityKind: SearchEntityKind, canonicalId: String): String {
        return "$URI_PREFIX${entityKind.name}/$canonicalId"
    }

    fun parseUri(uri: String): Pair<SearchEntityKind, String>? {
        if (!uri.startsWith(URI_PREFIX)) return null
        val rest = uri.removePrefix(URI_PREFIX)
        val slash = rest.indexOf('/')
        if (slash <= 0 || slash >= rest.lastIndex) return null
        val kindName = rest.substring(0, slash)
        val id = rest.substring(slash + 1)
        val kind = SearchEntityKind.entries.firstOrNull { it.name == kindName } ?: return null
        return kind to id
    }

    fun validateUri(
        uri: String,
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState
    ): DeepLinkValidationResult {
        val parsed = parseUri(uri) ?: return DeepLinkValidationResult.Unavailable("This search link is invalid.")
        return validateTargetByEntity(parsed.first, parsed.second, snapshot, persisted, suggestedTarget = null)
    }

    fun validateResult(
        result: SearchResult,
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState
    ): DeepLinkValidationResult {
        return validateTargetByEntity(
            entityKind = result.entityKind,
            canonicalId = result.canonicalId,
            snapshot = snapshot,
            persisted = persisted,
            suggestedTarget = result.routeTarget
        )
    }

    fun validateRecentlyOpened(
        entry: RecentlyOpenedEntry,
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState
    ): DeepLinkValidationResult {
        return validateTargetByEntity(
            entityKind = entry.entityKind,
            canonicalId = entry.canonicalId,
            snapshot = snapshot,
            persisted = persisted,
            suggestedTarget = entry.routeTarget
        )
    }

    fun validateTargetByEntity(
        entityKind: SearchEntityKind,
        canonicalId: String,
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState,
        suggestedTarget: SearchRouteTarget? = null
    ): DeepLinkValidationResult {
        return when (entityKind) {
            SearchEntityKind.COURSE -> {
                val course = snapshot.courses.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("Course is no longer available.")
                DeepLinkValidationResult.Valid(suggestedTarget ?: SearchRouteTarget.CourseOverview(course.id))
            }
            SearchEntityKind.COURSE_INFO -> {
                val course = snapshot.courses.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("Course information is no longer available.")
                DeepLinkValidationResult.Valid(suggestedTarget ?: SearchRouteTarget.CourseInfo(course.id))
            }
            SearchEntityKind.ACTIVITY -> {
                val task = snapshot.tasks.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("This activity is no longer available.")
                DeepLinkValidationResult.Valid(suggestedTarget ?: SearchRouteTarget.TaskDetail(task.id))
            }
            SearchEntityKind.PERSONAL_TASK -> {
                val task = persisted.personalTasks.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("This personal task was deleted.")
                DeepLinkValidationResult.Valid(suggestedTarget ?: SearchRouteTarget.TaskDetail(task.id))
            }
            SearchEntityKind.EXTERNAL_EVENT -> {
                val event = snapshot.externalEvents.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("This calendar event is no longer available.")
                DeepLinkValidationResult.Valid(suggestedTarget ?: SearchRouteTarget.ExternalEvent(event.id))
            }
            SearchEntityKind.CONTENT_MODULE -> {
                val mod = snapshot.modules.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("Course module is no longer available.")
                val firstItemId = mod.items.firstOrNull()?.id ?: mod.id
                DeepLinkValidationResult.Valid(suggestedTarget ?: SearchRouteTarget.CourseContent(mod.courseId, firstItemId))
            }
            SearchEntityKind.CONTENT_ITEM -> {
                val item = snapshot.modules.flatMap { it.items }.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("Course content item is no longer available.")
                DeepLinkValidationResult.Valid(suggestedTarget ?: SearchRouteTarget.CourseContent(item.courseId, item.id))
            }
            SearchEntityKind.PDF_DOCUMENT -> {
                if (canonicalId.startsWith("content:")) {
                    val contentId = canonicalId.removePrefix("content:")
                    val item = snapshot.modules.flatMap { it.items }.firstOrNull { it.id == contentId }
                        ?: return DeepLinkValidationResult.Unavailable("PDF document is no longer available.")
                    DeepLinkValidationResult.Valid(
                        suggestedTarget ?: SearchRouteTarget.PdfDocument(
                            viewerItemId = canonicalId,
                            courseId = item.courseId,
                            contentItemId = item.id
                        )
                    )
                } else {
                    if (suggestedTarget != null) {
                        DeepLinkValidationResult.Valid(suggestedTarget)
                    } else {
                        DeepLinkValidationResult.Unavailable("PDF document is no longer available.")
                    }
                }
            }
            SearchEntityKind.ATTACHMENT_RESOURCE -> {
                if (suggestedTarget != null) {
                    DeepLinkValidationResult.Valid(suggestedTarget)
                } else {
                    DeepLinkValidationResult.Unavailable("Attachment resource is no longer available.")
                }
            }
            SearchEntityKind.ANNOUNCEMENT -> {
                val ann = snapshot.announcements.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("Announcement is no longer available.")
                DeepLinkValidationResult.Valid(suggestedTarget ?: SearchRouteTarget.CourseAnnouncements(ann.courseId, ann.id))
            }
            SearchEntityKind.DISCUSSION_TOPIC -> {
                val topic = snapshot.discussionTopics.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("Discussion topic is no longer available.")
                DeepLinkValidationResult.Valid(suggestedTarget ?: SearchRouteTarget.CourseDiscussionTopic(topic.courseId, topic.id))
            }
            SearchEntityKind.DISCUSSION_THREAD -> {
                val thread = (persisted.userCreatedThreads + snapshot.discussionThreads).firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("Discussion thread is no longer available.")
                val topic = snapshot.discussionTopics.firstOrNull { it.id == thread.topicId }
                if (topic != null && topic.mustPostFirst && !hasUserPostedInTopic(topic.id, snapshot, persisted) && !thread.isOwnThread) {
                    return DeepLinkValidationResult.Restricted(
                        reason = "You must start a thread or post in this topic before viewing classmate posts.",
                        fallbackTarget = SearchRouteTarget.CourseDiscussionTopic(topic.courseId, topic.id)
                    )
                }
                DeepLinkValidationResult.Valid(
                    suggestedTarget ?: SearchRouteTarget.CourseDiscussionThread(
                        courseId = thread.courseId,
                        topicId = thread.topicId,
                        threadId = thread.id
                    )
                )
            }
            SearchEntityKind.DISCUSSION_POST -> {
                val reply = (persisted.userPostReplies + snapshot.discussionPostReplies).firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("Discussion reply is no longer available.")
                val thread = (persisted.userCreatedThreads + snapshot.discussionThreads).firstOrNull { it.id == reply.threadId }
                    ?: return DeepLinkValidationResult.Unavailable("Parent thread is no longer available.")
                val topic = snapshot.discussionTopics.firstOrNull { it.id == thread.topicId }
                if (topic != null && topic.mustPostFirst && !hasUserPostedInTopic(topic.id, snapshot, persisted) && !reply.isOwnReply && !thread.isOwnThread) {
                    return DeepLinkValidationResult.Restricted(
                        reason = "You must post in this topic before viewing classmate replies.",
                        fallbackTarget = SearchRouteTarget.CourseDiscussionTopic(topic.courseId, topic.id)
                    )
                }
                DeepLinkValidationResult.Valid(
                    suggestedTarget ?: SearchRouteTarget.CourseDiscussionThread(
                        courseId = thread.courseId,
                        topicId = thread.topicId,
                        threadId = thread.id,
                        highlightedPostId = reply.id
                    )
                )
            }
            SearchEntityKind.GRADE_ITEM -> {
                val grade = snapshot.gradeItems.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("Grade item is no longer available.")
                DeepLinkValidationResult.Valid(suggestedTarget ?: SearchRouteTarget.CourseGrades(grade.courseId, grade.taskId))
            }
            SearchEntityKind.NOTIFICATION -> {
                val notif = snapshot.notifications.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("Notification is no longer available.")
                if (suggestedTarget != null) {
                    DeepLinkValidationResult.Valid(suggestedTarget)
                } else {
                    DeepLinkValidationResult.Valid(SearchRouteTarget.CourseOverview(notif.courseId))
                }
            }
            SearchEntityKind.COURSE_MORE_TOOL -> {
                if (suggestedTarget is SearchRouteTarget.CourseMoreTool) {
                    val bundle = snapshot.moreTools.firstOrNull { it.courseId == suggestedTarget.courseId }
                    if (bundle != null && suggestedTarget.toolKind in bundle.enabledTools) {
                        DeepLinkValidationResult.Valid(suggestedTarget)
                    } else {
                        DeepLinkValidationResult.Unavailable("This course tool is not enabled.")
                    }
                } else {
                    val parts = canonicalId.split(":")
                    val cId = parts.getOrNull(0)
                    val kind = parts.getOrNull(1)?.let { name ->
                        com.niku.app.model.CourseMoreToolKind.entries.firstOrNull { it.name == name }
                    }
                    if (cId != null && kind != null) {
                        DeepLinkValidationResult.Valid(SearchRouteTarget.CourseMoreTool(cId, kind))
                    } else {
                        DeepLinkValidationResult.Unavailable("Course tool is unavailable.")
                    }
                }
            }
            SearchEntityKind.SETTINGS_DESTINATION -> {
                val dest = SearchSettingsDestination.entries.firstOrNull { it.id == canonicalId }
                    ?: return DeepLinkValidationResult.Unavailable("Settings destination unavailable.")
                DeepLinkValidationResult.Valid(suggestedTarget ?: SearchRouteTarget.SettingsDestination(dest))
            }
        }
    }

    fun hasUserPostedInTopic(
        topicId: String,
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState
    ): Boolean {
        if (persisted.userCreatedThreads.any { it.topicId == topicId }) return true
        val topicThreadIds = (snapshot.discussionThreads + persisted.userCreatedThreads)
            .filter { it.topicId == topicId }
            .map { it.id }
            .toSet()
        return persisted.userPostReplies.any { it.threadId in topicThreadIds }
    }
}
