package com.niku.app.data

import com.niku.app.model.AcademicTask
import com.niku.app.model.AppearanceMode
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.DiscussionDraft
import com.niku.app.model.DiscussionPostReply
import com.niku.app.model.DiscussionReply
import com.niku.app.model.DiscussionThread
import com.niku.app.model.NotificationFilterMode
import com.niku.app.model.NotificationSettings
import com.niku.app.model.PersistedAppState
import com.niku.app.model.PlannerSegment
import com.niku.app.model.TaskKind
import com.niku.app.model.TaskSubmissionRecord
import com.niku.app.model.TodoGrouping
import com.niku.app.util.JsonArray
import com.niku.app.util.JsonBool
import com.niku.app.util.JsonCodec
import com.niku.app.util.JsonNull
import com.niku.app.util.JsonNumber
import com.niku.app.util.JsonObject
import com.niku.app.util.JsonString

object PersistedStateCodec {

    const val STORAGE_KEY = "niku_persisted_state_v1"

    fun encode(state: PersistedAppState): String {
        val root = JsonObject(
            linkedMapOf(
                "plannerLastSegment" to JsonString(state.plannerLastSegment.name),
                "todoGrouping" to JsonString(state.todoGrouping.name),
                "showCompletedInPlanner" to JsonBool(state.showCompletedInPlanner),
                "showCompletedInTodo" to JsonBool(state.showCompletedInPlanner),
                "autoHideFinishedClassesToday" to JsonBool(state.autoHideFinishedClassesToday),
                "calendarShowWeekends" to JsonBool(state.calendarShowWeekends),
                "appearanceMode" to JsonString(state.appearanceMode.name),
                "selectedTermId" to (state.selectedTermId?.let { JsonString(it) } ?: JsonNull),
                "courseColorOverrides" to encodeStringMap(state.courseColorOverrides),
                "courseFavoriteOverrides" to encodeBoolMap(state.courseFavoriteOverrides),
                "personalTasks" to JsonArray(state.personalTasks.map(::encodeTask)),
                "manualCompletedTaskIds" to encodeStringSet(state.manualCompletedTaskIds),
                "completedContentItemIds" to encodeStringSet(state.completedContentItemIds),
                "completedChecklistItemIds" to encodeStringSet(state.completedChecklistItemIds),
                "submittedSurveyResponses" to encodeStringMap(state.submittedSurveyResponses),
                "taskSubmissions" to encodeSubmissions(state.taskSubmissions),
                "discussionReplies" to encodeDiscussionReplies(state.discussionReplies),
                "userCreatedThreads" to encodeThreads(state.userCreatedThreads),
                "userPostReplies" to encodeReplies(state.userPostReplies),
                "discussionDrafts" to encodeStringMap(state.discussionDrafts),
                "discussionDraftRecords" to encodeDraftRecords(state.discussionDraftRecords),
                "readAnnouncementIds" to encodeStringSet(state.readAnnouncementIds),
                "readNotificationIds" to encodeStringSet(state.readNotificationIds),
                "notificationSettings" to encodeNotificationSettings(state.notificationSettings),
                "cacheClearedAtMillis" to (state.cacheClearedAtMillis?.let { JsonNumber(it) } ?: JsonNull)
            )
        )
        return root.toJsonString()
    }

    fun decode(json: String?): PersistedAppState {
        val obj = JsonCodec.parseObjectOrNull(json) ?: return PersistedAppState()
        val showCompleted = obj.boolOrNull("showCompletedInPlanner")
            ?: obj.boolOrNull("showCompletedInTodo")
            ?: false
        return PersistedAppState(
            plannerLastSegment = enumOrDefault(obj.stringOrNull("plannerLastSegment"), PlannerSegment.TODO),
            todoGrouping = enumOrDefault(obj.stringOrNull("todoGrouping"), TodoGrouping.DUE_DATE),
            showCompletedInPlanner = showCompleted,
            autoHideFinishedClassesToday = obj.boolOrNull("autoHideFinishedClassesToday") ?: true,
            calendarShowWeekends = obj.boolOrNull("calendarShowWeekends") ?: true,
            appearanceMode = enumOrDefault(obj.stringOrNull("appearanceMode"), AppearanceMode.SYSTEM),
            selectedTermId = obj.stringOrNull("selectedTermId"),
            courseColorOverrides = decodeStringMap(obj.objectOrNull("courseColorOverrides")),
            courseFavoriteOverrides = decodeBoolMap(obj.objectOrNull("courseFavoriteOverrides")),
            personalTasks = obj.arrayOrNull("personalTasks")
                ?.items
                ?.mapNotNull { decodeTask(it as? JsonObject) }
                ?: emptyList(),
            manualCompletedTaskIds = decodeStringSet(obj.arrayOrNull("manualCompletedTaskIds")),
            completedContentItemIds = decodeStringSet(obj.arrayOrNull("completedContentItemIds")),
            completedChecklistItemIds = decodeStringSet(obj.arrayOrNull("completedChecklistItemIds")),
            submittedSurveyResponses = decodeStringMap(obj.objectOrNull("submittedSurveyResponses")),
            taskSubmissions = decodeSubmissions(obj.objectOrNull("taskSubmissions")),
            discussionReplies = decodeDiscussionReplies(obj.objectOrNull("discussionReplies")),
            userCreatedThreads = decodeThreads(obj.arrayOrNull("userCreatedThreads")),
            userPostReplies = decodeReplies(obj.arrayOrNull("userPostReplies")),
            discussionDrafts = decodeStringMap(obj.objectOrNull("discussionDrafts")),
            discussionDraftRecords = decodeDraftRecords(obj.objectOrNull("discussionDraftRecords")),
            readAnnouncementIds = decodeStringSet(obj.arrayOrNull("readAnnouncementIds")),
            readNotificationIds = decodeStringSet(obj.arrayOrNull("readNotificationIds")),
            notificationSettings = decodeNotificationSettings(obj.objectOrNull("notificationSettings")),
            cacheClearedAtMillis = obj.longOrNull("cacheClearedAtMillis")
        )
    }

    private fun encodeStringMap(map: Map<String, String>): JsonObject =
        JsonObject(map.mapValues { JsonString(it.value) })

    private fun decodeStringMap(obj: JsonObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        return buildMap {
            for ((k, v) in obj.fields) {
                val s = (v as? JsonString)?.value
                if (s != null) put(k, s)
            }
        }
    }

    private fun encodeBoolMap(map: Map<String, Boolean>): JsonObject =
        JsonObject(map.mapValues { JsonBool(it.value) })

    private fun decodeBoolMap(obj: JsonObject?): Map<String, Boolean> {
        if (obj == null) return emptyMap()
        return buildMap {
            for ((k, v) in obj.fields) {
                val b = (v as? JsonBool)?.value
                if (b != null) put(k, b)
            }
        }
    }

    private fun encodeStringSet(set: Set<String>): JsonArray =
        JsonArray(set.sorted().map { JsonString(it) })

    private fun decodeStringSet(arr: JsonArray?): Set<String> {
        if (arr == null) return emptySet()
        return arr.items.mapNotNull { (it as? JsonString)?.value }.toSet()
    }

    private fun encodeTask(task: AcademicTask): JsonObject = JsonObject(
        linkedMapOf(
            "id" to JsonString(task.id),
            "title" to JsonString(task.title),
            "description" to JsonString(task.description),
            "dueAtMillis" to JsonNumber(task.dueAtMillis),
            "createdAtMillis" to JsonNumber(task.createdAtMillis),
            "kind" to JsonString(task.kind.name),
            "isPersonal" to JsonBool(task.isPersonal)
        )
    )

    private fun decodeTask(obj: JsonObject?): AcademicTask? {
        if (obj == null) return null
        val id = obj.stringOrNull("id") ?: return null
        val title = obj.stringOrNull("title") ?: return null
        val dueAtMillis = obj.longOrNull("dueAtMillis") ?: return null
        return AcademicTask(
            id = id,
            courseId = null,
            courseCode = null,
            title = title,
            description = obj.stringOrNull("description") ?: "",
            kind = enumOrDefault(obj.stringOrNull("kind"), TaskKind.PERSONAL),
            dueAtMillis = dueAtMillis,
            pointsPossible = null,
            brightspaceStatus = BrightspaceSubmissionStatus.NONE,
            submittedAtMillis = null,
            isPersonal = obj.boolOrNull("isPersonal") ?: true,
            createdAtMillis = obj.longOrNull("createdAtMillis") ?: dueAtMillis
        )
    }

    private fun encodeSubmissions(map: Map<String, TaskSubmissionRecord>): JsonObject {
        return JsonObject(
            map.mapValues { (_, record) ->
                JsonObject(
                    linkedMapOf(
                        "taskId" to JsonString(record.taskId),
                        "draftText" to JsonString(record.draftText),
                        "submittedText" to (record.submittedText?.let { JsonString(it) } ?: JsonNull),
                        "attachmentName" to (record.attachmentName?.let { JsonString(it) } ?: JsonNull),
                        "status" to JsonString(record.status.name),
                        "updatedAtMillis" to JsonNumber(record.updatedAtMillis)
                    )
                )
            }
        )
    }

    private fun decodeSubmissions(obj: JsonObject?): Map<String, TaskSubmissionRecord> {
        if (obj == null) return emptyMap()
        return buildMap {
            for ((key, value) in obj.fields) {
                val item = value as? JsonObject ?: continue
                val taskId = item.stringOrNull("taskId") ?: key
                put(
                    key,
                    TaskSubmissionRecord(
                        taskId = taskId,
                        draftText = item.stringOrNull("draftText") ?: "",
                        submittedText = item.stringOrNull("submittedText"),
                        attachmentName = item.stringOrNull("attachmentName"),
                        status = enumOrDefault(
                            item.stringOrNull("status"),
                            BrightspaceSubmissionStatus.NOT_SUBMITTED
                        ),
                        updatedAtMillis = item.longOrNull("updatedAtMillis") ?: 0L
                    )
                )
            }
        }
    }

    private fun encodeDiscussionReplies(map: Map<String, List<DiscussionReply>>): JsonObject {
        return JsonObject(
            map.mapValues { (_, list) ->
                JsonArray(
                    list.map { reply ->
                        JsonObject(
                            linkedMapOf(
                                "id" to JsonString(reply.id),
                                "taskId" to JsonString(reply.taskId),
                                "authorName" to JsonString(reply.authorName),
                                "body" to JsonString(reply.body),
                                "postedAtMillis" to JsonNumber(reply.postedAtMillis),
                                "isOwnReply" to JsonBool(reply.isOwnReply)
                            )
                        )
                    }
                )
            }
        )
    }

    private fun decodeDiscussionReplies(obj: JsonObject?): Map<String, List<DiscussionReply>> {
        if (obj == null) return emptyMap()
        return buildMap {
            for ((taskId, value) in obj.fields) {
                val arr = value as? JsonArray ?: continue
                val list = arr.items.mapNotNull { item ->
                    val ro = item as? JsonObject ?: return@mapNotNull null
                    val id = ro.stringOrNull("id") ?: return@mapNotNull null
                    val body = ro.stringOrNull("body") ?: return@mapNotNull null
                    DiscussionReply(
                        id = id,
                        taskId = ro.stringOrNull("taskId") ?: taskId,
                        authorName = ro.stringOrNull("authorName") ?: "Jordan Patel",
                        body = body,
                        postedAtMillis = ro.longOrNull("postedAtMillis") ?: 0L,
                        isOwnReply = ro.boolOrNull("isOwnReply") ?: true
                    )
                }
                put(taskId, list)
            }
        }
    }

    private fun encodeNotificationSettings(settings: NotificationSettings): JsonObject = JsonObject(
        linkedMapOf(
            "enabled" to JsonBool(settings.enabled),
            "filterMode" to JsonString(settings.filterMode.name),
            "deadlineRemindersEnabled" to JsonBool(settings.deadlineRemindersEnabled),
            "preferredReminderHour" to JsonNumber(settings.preferredReminderHour),
            "preferredReminderMinute" to JsonNumber(settings.preferredReminderMinute),
            "quietHoursEnabled" to JsonBool(settings.quietHoursEnabled),
            "quietHoursStartHour" to JsonNumber(settings.quietHoursStartHour),
            "quietHoursStartMinute" to JsonNumber(settings.quietHoursStartMinute),
            "quietHoursEndHour" to JsonNumber(settings.quietHoursEndHour),
            "quietHoursEndMinute" to JsonNumber(settings.quietHoursEndMinute)
        )
    )

    private fun decodeNotificationSettings(obj: JsonObject?): NotificationSettings {
        if (obj == null) return NotificationSettings()
        return NotificationSettings(
            enabled = obj.boolOrNull("enabled") ?: true,
            filterMode = enumOrDefault(obj.stringOrNull("filterMode"), NotificationFilterMode.ALL),
            deadlineRemindersEnabled = obj.boolOrNull("deadlineRemindersEnabled") ?: true,
            preferredReminderHour = (obj.intOrNull("preferredReminderHour") ?: 8).coerceIn(0, 23),
            preferredReminderMinute = (obj.intOrNull("preferredReminderMinute") ?: 0).coerceIn(0, 59),
            quietHoursEnabled = obj.boolOrNull("quietHoursEnabled") ?: true,
            quietHoursStartHour = (obj.intOrNull("quietHoursStartHour") ?: 22).coerceIn(0, 23),
            quietHoursStartMinute = (obj.intOrNull("quietHoursStartMinute") ?: 0).coerceIn(0, 59),
            quietHoursEndHour = (obj.intOrNull("quietHoursEndHour") ?: 7).coerceIn(0, 23),
            quietHoursEndMinute = (obj.intOrNull("quietHoursEndMinute") ?: 0).coerceIn(0, 59)
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return enumValues<T>().firstOrNull { it.name == raw } ?: default
    }

    private fun encodeThreads(threads: List<DiscussionThread>): JsonArray {
        return JsonArray(
            threads.map { t ->
                JsonObject(
                    linkedMapOf(
                        "id" to JsonString(t.id),
                        "topicId" to JsonString(t.topicId),
                        "courseId" to JsonString(t.courseId),
                        "title" to JsonString(t.title),
                        "authorName" to JsonString(t.authorName),
                        "authorRole" to JsonString(t.authorRole),
                        "body" to JsonString(t.body),
                        "postedAtMillis" to JsonNumber(t.postedAtMillis),
                        "isOwnThread" to JsonBool(t.isOwnThread)
                    )
                )
            }
        )
    }

    private fun decodeThreads(arr: JsonArray?): List<DiscussionThread> {
        if (arr == null) return emptyList()
        return arr.items.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            DiscussionThread(
                id = obj.stringOrNull("id") ?: return@mapNotNull null,
                topicId = obj.stringOrNull("topicId") ?: return@mapNotNull null,
                courseId = obj.stringOrNull("courseId") ?: return@mapNotNull null,
                title = obj.stringOrNull("title") ?: "",
                authorName = obj.stringOrNull("authorName") ?: "Student",
                authorRole = obj.stringOrNull("authorRole") ?: "Student",
                body = obj.stringOrNull("body") ?: "",
                postedAtMillis = obj.longOrNull("postedAtMillis") ?: 0L,
                isOwnThread = obj.boolOrNull("isOwnThread") ?: true
            )
        }
    }

    private fun encodeReplies(replies: List<DiscussionPostReply>): JsonArray {
        return JsonArray(
            replies.map { r ->
                JsonObject(
                    linkedMapOf(
                        "id" to JsonString(r.id),
                        "threadId" to JsonString(r.threadId),
                        "parentReplyId" to (r.parentReplyId?.let { JsonString(it) } ?: JsonNull),
                        "authorName" to JsonString(r.authorName),
                        "authorRole" to JsonString(r.authorRole),
                        "body" to JsonString(r.body),
                        "postedAtMillis" to JsonNumber(r.postedAtMillis),
                        "isOwnReply" to JsonBool(r.isOwnReply)
                    )
                )
            }
        )
    }

    private fun decodeReplies(arr: JsonArray?): List<DiscussionPostReply> {
        if (arr == null) return emptyList()
        return arr.items.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            DiscussionPostReply(
                id = obj.stringOrNull("id") ?: return@mapNotNull null,
                threadId = obj.stringOrNull("threadId") ?: return@mapNotNull null,
                parentReplyId = obj.stringOrNull("parentReplyId"),
                authorName = obj.stringOrNull("authorName") ?: "Student",
                authorRole = obj.stringOrNull("authorRole") ?: "Student",
                body = obj.stringOrNull("body") ?: "",
                postedAtMillis = obj.longOrNull("postedAtMillis") ?: 0L,
                isOwnReply = obj.boolOrNull("isOwnReply") ?: true
            )
        }
    }

    private fun encodeDraftRecords(drafts: Map<String, DiscussionDraft>): JsonObject {
        val map = linkedMapOf<String, com.niku.app.util.JsonValue>()
        for ((k, d) in drafts) {
            map[k] = JsonObject(
                linkedMapOf(
                    "accountId" to JsonString(d.accountId),
                    "courseId" to JsonString(d.courseId),
                    "topicId" to JsonString(d.topicId),
                    "threadId" to JsonString(d.threadId),
                    "replyTargetId" to (d.replyTargetId?.let { JsonString(it) } ?: JsonNull),
                    "replyTargetAuthor" to (d.replyTargetAuthor?.let { JsonString(it) } ?: JsonNull),
                    "text" to JsonString(d.text),
                    "updatedAtMillis" to JsonNumber(d.updatedAtMillis)
                )
            )
        }
        return JsonObject(map)
    }

    private fun decodeDraftRecords(obj: JsonObject?): Map<String, DiscussionDraft> {
        if (obj == null) return emptyMap()
        return buildMap {
            for ((k, v) in obj.fields) {
                val dObj = v as? JsonObject ?: continue
                val draft = DiscussionDraft(
                    accountId = dObj.stringOrNull("accountId") ?: "ucm",
                    courseId = dObj.stringOrNull("courseId") ?: "",
                    topicId = dObj.stringOrNull("topicId") ?: "",
                    threadId = dObj.stringOrNull("threadId") ?: "",
                    replyTargetId = dObj.stringOrNull("replyTargetId"),
                    replyTargetAuthor = dObj.stringOrNull("replyTargetAuthor"),
                    text = dObj.stringOrNull("text") ?: "",
                    updatedAtMillis = dObj.longOrNull("updatedAtMillis") ?: 0L
                )
                put(k, draft)
            }
        }
    }
}
