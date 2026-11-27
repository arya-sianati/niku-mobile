package com.niku.app.data

import com.niku.app.model.AcademicTask
import com.niku.app.model.AppearanceMode
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.CourseNotificationPreference
import com.niku.app.model.DiscussionDraft
import com.niku.app.model.DiscussionPostReply
import com.niku.app.model.DiscussionReply
import com.niku.app.model.DiscussionThread
import com.niku.app.model.NotificationFilterMode
import com.niku.app.model.NotificationSettings
import com.niku.app.model.PersistedAppState
import com.niku.app.model.PlannerSegment
import com.niku.app.model.SnoozedReminderRecord
import com.niku.app.model.TaskKind
import com.niku.app.model.TaskReminderOverride
import com.niku.app.model.TaskSubmissionRecord
import com.niku.app.model.TodoGrouping
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.DataStorageSettings
import com.niku.app.model.MaxCacheTier
import com.niku.app.model.ResourceCategory
import com.niku.app.search.RecentSearchEntry
import com.niku.app.search.RecentlyOpenedEntry
import com.niku.app.search.SearchEntityKind
import com.niku.app.search.SearchRouteTarget
import com.niku.app.search.SearchSettingsDestination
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
                "manualCompletedAtMs" to encodeLongMap(state.manualCompletedAtMs),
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
                "cacheClearedAtMillis" to (state.cacheClearedAtMillis?.let { JsonNumber(it) } ?: JsonNull),
                "spotlightIndexingEnabled" to JsonBool(state.spotlightIndexingEnabled),
                "systemShortcutsEnabled" to JsonBool(state.systemShortcutsEnabled),
                "recentSearchQueries" to encodeRecentSearches(state.recentSearchQueries),
                "recentlyOpenedItems" to encodeRecentlyOpened(state.recentlyOpenedItems),
                "taskReminderOverrides" to encodeTaskReminderOverrides(state.taskReminderOverrides),
                "courseNotificationPreferences" to encodeCourseNotificationPreferences(state.courseNotificationPreferences),
                "snoozedReminders" to encodeSnoozedReminders(state.snoozedReminders),
                "hapticsEnabled" to JsonBool(state.hapticsEnabled),
                "deliveredUpdateIds" to encodeStringSet(state.deliveredUpdateIds),
                "deliveredUpdateIdsInitialized" to JsonBool(state.deliveredUpdateIdsInitialized),
                "dataStorageSettings" to encodeDataStorageSettings(state.dataStorageSettings)
            )
        )
        return root.toJsonString()
    }

    fun decode(json: String?): PersistedAppState {
        val obj = JsonCodec.parseObjectOrNull(json) ?: return PersistedAppState()
        val showCompleted = obj.boolOrNull("showCompletedInPlanner")
            ?: obj.boolOrNull("showCompletedInTodo")
            ?: false
        val hasDeliveredKey = obj.fields.containsKey("deliveredUpdateIds")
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
            manualCompletedAtMs = decodeLongMap(obj.objectOrNull("manualCompletedAtMs")),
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
            cacheClearedAtMillis = obj.longOrNull("cacheClearedAtMillis"),
            spotlightIndexingEnabled = obj.boolOrNull("spotlightIndexingEnabled") ?: true,
            systemShortcutsEnabled = obj.boolOrNull("systemShortcutsEnabled") ?: true,
            recentSearchQueries = decodeRecentSearches(obj.arrayOrNull("recentSearchQueries")),
            recentlyOpenedItems = decodeRecentlyOpened(obj.arrayOrNull("recentlyOpenedItems")),
            taskReminderOverrides = decodeTaskReminderOverrides(obj.objectOrNull("taskReminderOverrides")),
            courseNotificationPreferences = decodeCourseNotificationPreferences(obj.objectOrNull("courseNotificationPreferences")),
            snoozedReminders = decodeSnoozedReminders(obj.arrayOrNull("snoozedReminders")),
            hapticsEnabled = obj.boolOrNull("hapticsEnabled") ?: true,
            deliveredUpdateIds = decodeStringSet(obj.arrayOrNull("deliveredUpdateIds")),
            deliveredUpdateIdsInitialized = obj.boolOrNull("deliveredUpdateIdsInitialized") ?: hasDeliveredKey,
            dataStorageSettings = decodeDataStorageSettings(obj.objectOrNull("dataStorageSettings"))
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

    private fun encodeLongMap(map: Map<String, Long>): JsonObject =
        JsonObject(map.mapValues { JsonNumber(it.value) })

    private fun decodeLongMap(obj: JsonObject?): Map<String, Long> {
        if (obj == null) return emptyMap()
        return buildMap {
            for ((k, v) in obj.fields) {
                val l = (v as? JsonNumber)?.value?.toLong()
                if (l != null) put(k, l)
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
            "quietHoursEndMinute" to JsonNumber(settings.quietHoursEndMinute),
            "morningSummaryEnabled" to JsonBool(settings.morningSummaryEnabled),
            "morningSummaryHour" to JsonNumber(settings.morningSummaryHour),
            "morningSummaryMinute" to JsonNumber(settings.morningSummaryMinute),
            "typeOffsetsMinutes" to encodeTypeOffsets(settings.typeOffsetsMinutes),
            "groupSimultaneousReminders" to JsonBool(settings.groupSimultaneousReminders),
            "classRemindersEnabled" to JsonBool(settings.classRemindersEnabled),
            "classReminderOffsetMinutes" to JsonNumber(settings.classReminderOffsetMinutes),
            "updatesGradesEnabled" to JsonBool(settings.updatesGradesEnabled),
            "updatesAnnouncementsEnabled" to JsonBool(settings.updatesAnnouncementsEnabled),
            "updatesContentEnabled" to JsonBool(settings.updatesContentEnabled),
            "hideSensitiveLockScreenDetails" to JsonBool(settings.hideSensitiveLockScreenDetails)
        )
    )

    private fun decodeNotificationSettings(obj: JsonObject?): NotificationSettings {
        if (obj == null) return NotificationSettings()
        val prefHour = (obj.intOrNull("preferredReminderHour") ?: 8).coerceIn(0, 23)
        val prefMinute = (obj.intOrNull("preferredReminderMinute") ?: 0).coerceIn(0, 59)
        return NotificationSettings(
            enabled = obj.boolOrNull("enabled") ?: true,
            filterMode = enumOrDefault(obj.stringOrNull("filterMode"), NotificationFilterMode.ALL),
            deadlineRemindersEnabled = obj.boolOrNull("deadlineRemindersEnabled") ?: true,
            preferredReminderHour = prefHour,
            preferredReminderMinute = prefMinute,
            quietHoursEnabled = obj.boolOrNull("quietHoursEnabled") ?: true,
            quietHoursStartHour = (obj.intOrNull("quietHoursStartHour") ?: 22).coerceIn(0, 23),
            quietHoursStartMinute = (obj.intOrNull("quietHoursStartMinute") ?: 0).coerceIn(0, 59),
            quietHoursEndHour = (obj.intOrNull("quietHoursEndHour") ?: 7).coerceIn(0, 23),
            quietHoursEndMinute = (obj.intOrNull("quietHoursEndMinute") ?: 0).coerceIn(0, 59),
            morningSummaryEnabled = obj.boolOrNull("morningSummaryEnabled") ?: true,
            morningSummaryHour = (obj.intOrNull("morningSummaryHour") ?: prefHour).coerceIn(0, 23),
            morningSummaryMinute = (obj.intOrNull("morningSummaryMinute") ?: prefMinute).coerceIn(0, 59),
            typeOffsetsMinutes = decodeTypeOffsets(obj.objectOrNull("typeOffsetsMinutes")),
            groupSimultaneousReminders = obj.boolOrNull("groupSimultaneousReminders") ?: true,
            classRemindersEnabled = obj.boolOrNull("classRemindersEnabled") ?: false,
            classReminderOffsetMinutes = (obj.intOrNull("classReminderOffsetMinutes") ?: 15).coerceIn(1, 240),
            updatesGradesEnabled = obj.boolOrNull("updatesGradesEnabled") ?: true,
            updatesAnnouncementsEnabled = obj.boolOrNull("updatesAnnouncementsEnabled") ?: true,
            updatesContentEnabled = obj.boolOrNull("updatesContentEnabled") ?: true,
            hideSensitiveLockScreenDetails = obj.boolOrNull("hideSensitiveLockScreenDetails") ?: true
        )
    }

    private fun encodeTypeOffsets(map: Map<TaskKind, List<Int>>): JsonObject {
        val fields = linkedMapOf<String, com.niku.app.util.JsonValue>()
        for ((kind, offsets) in map) {
            fields[kind.name] = JsonArray(offsets.map { JsonNumber(it) })
        }
        return JsonObject(fields)
    }

    private fun decodeTypeOffsets(obj: JsonObject?): Map<TaskKind, List<Int>> {
        val defaults = NotificationSettings.defaultTypeOffsetsMinutes()
        if (obj == null) return defaults
        val result = defaults.toMutableMap()
        for ((key, value) in obj.fields) {
            val kind = TaskKind.entries.firstOrNull { it.name == key } ?: continue
            val arr = value as? JsonArray ?: continue
            val offsets = arr.items.mapNotNull { (it as? JsonNumber)?.value?.toInt() }
                .filter { it > 0 }
                .distinct()
                .sortedDescending()
            result[kind] = offsets
        }
        return result
    }

    private fun encodeTaskReminderOverrides(map: Map<String, TaskReminderOverride>): JsonObject {
        val fields = linkedMapOf<String, com.niku.app.util.JsonValue>()
        for ((taskId, override) in map) {
            fields[taskId] = JsonObject(
                linkedMapOf(
                    "isMuted" to JsonBool(override.isMuted),
                    "customOffsetsMinutes" to (override.customOffsetsMinutes?.let { list ->
                        JsonArray(list.map { JsonNumber(it) })
                    } ?: JsonNull),
                    "exactReminderAtMillis" to (override.exactReminderAtMillis?.let { JsonNumber(it) } ?: JsonNull)
                )
            )
        }
        return JsonObject(fields)
    }

    private fun decodeTaskReminderOverrides(obj: JsonObject?): Map<String, TaskReminderOverride> {
        if (obj == null) return emptyMap()
        return buildMap {
            for ((taskId, value) in obj.fields) {
                val item = value as? JsonObject ?: continue
                val offsets = item.arrayOrNull("customOffsetsMinutes")?.items
                    ?.mapNotNull { (it as? JsonNumber)?.value?.toInt() }
                    ?.filter { it > 0 }
                    ?.distinct()
                    ?.sortedDescending()
                put(
                    taskId,
                    TaskReminderOverride(
                        isMuted = item.boolOrNull("isMuted") ?: false,
                        customOffsetsMinutes = offsets,
                        exactReminderAtMillis = item.longOrNull("exactReminderAtMillis")
                    )
                )
            }
        }
    }

    private fun encodeCourseNotificationPreferences(map: Map<String, CourseNotificationPreference>): JsonObject {
        val fields = linkedMapOf<String, com.niku.app.util.JsonValue>()
        for ((courseId, pref) in map) {
            fields[courseId] = JsonObject(
                linkedMapOf(
                    "isMuted" to JsonBool(pref.isMuted),
                    "updatesEnabled" to JsonBool(pref.updatesEnabled),
                    "deadlinesEnabled" to JsonBool(pref.deadlinesEnabled)
                )
            )
        }
        return JsonObject(fields)
    }

    private fun decodeCourseNotificationPreferences(obj: JsonObject?): Map<String, CourseNotificationPreference> {
        if (obj == null) return emptyMap()
        return buildMap {
            for ((courseId, value) in obj.fields) {
                val item = value as? JsonObject ?: continue
                put(
                    courseId,
                    CourseNotificationPreference(
                        isMuted = item.boolOrNull("isMuted") ?: false,
                        updatesEnabled = item.boolOrNull("updatesEnabled") ?: true,
                        deadlinesEnabled = item.boolOrNull("deadlinesEnabled") ?: true
                    )
                )
            }
        }
    }

    private fun encodeSnoozedReminders(list: List<SnoozedReminderRecord>): JsonArray {
        return JsonArray(
            list.map { rec ->
                JsonObject(
                    linkedMapOf(
                        "id" to JsonString(rec.id),
                        "taskId" to JsonString(rec.taskId),
                        "fireAtMillis" to JsonNumber(rec.fireAtMillis),
                        "dueAtMillis" to JsonNumber(rec.dueAtMillis)
                    )
                )
            }
        )
    }

    private fun decodeSnoozedReminders(arr: JsonArray?): List<SnoozedReminderRecord> {
        if (arr == null) return emptyList()
        return arr.items.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val id = obj.stringOrNull("id") ?: return@mapNotNull null
            val taskId = obj.stringOrNull("taskId") ?: return@mapNotNull null
            val fireAt = obj.longOrNull("fireAtMillis") ?: return@mapNotNull null
            val dueAt = obj.longOrNull("dueAtMillis") ?: return@mapNotNull null
            SnoozedReminderRecord(id = id, taskId = taskId, fireAtMillis = fireAt, dueAtMillis = dueAt)
        }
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

    private fun encodeRecentSearches(items: List<RecentSearchEntry>): JsonArray = JsonArray(
        items.take(10).map { entry ->
            JsonObject(
                linkedMapOf(
                    "query" to JsonString(entry.query),
                    "timestampMillis" to JsonNumber(entry.timestampMillis)
                )
            )
        }
    )

    private fun decodeRecentSearches(arr: JsonArray?): List<RecentSearchEntry> {
        if (arr == null) return emptyList()
        return arr.items.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val q = obj.stringOrNull("query")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            RecentSearchEntry(
                query = q,
                timestampMillis = obj.longOrNull("timestampMillis") ?: 0L
            )
        }.take(10)
    }

    private fun encodeRecentlyOpened(items: List<RecentlyOpenedEntry>): JsonArray = JsonArray(
        items.take(10).map { entry ->
            JsonObject(
                linkedMapOf(
                    "canonicalKey" to JsonString(entry.canonicalKey),
                    "entityKind" to JsonString(entry.entityKind.name),
                    "canonicalId" to JsonString(entry.canonicalId),
                    "title" to JsonString(entry.title),
                    "subtitle" to JsonString(entry.subtitle),
                    "courseId" to (entry.courseId?.let { JsonString(it) } ?: JsonNull),
                    "courseCode" to (entry.courseCode?.let { JsonString(it) } ?: JsonNull),
                    "badgeLabel" to (entry.badgeLabel?.let { JsonString(it) } ?: JsonNull),
                    "routeTarget" to encodeRouteTarget(entry.routeTarget),
                    "timestampMillis" to JsonNumber(entry.timestampMillis)
                )
            )
        }
    )

    private fun decodeRecentlyOpened(arr: JsonArray?): List<RecentlyOpenedEntry> {
        if (arr == null) return emptyList()
        return arr.items.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val key = obj.stringOrNull("canonicalKey") ?: return@mapNotNull null
            val kindName = obj.stringOrNull("entityKind") ?: return@mapNotNull null
            val kind = SearchEntityKind.entries.firstOrNull { it.name == kindName } ?: return@mapNotNull null
            val canonicalId = obj.stringOrNull("canonicalId") ?: return@mapNotNull null
            val title = obj.stringOrNull("title") ?: return@mapNotNull null
            val route = decodeRouteTarget(obj.objectOrNull("routeTarget")) ?: return@mapNotNull null
            RecentlyOpenedEntry(
                canonicalKey = key,
                entityKind = kind,
                canonicalId = canonicalId,
                title = title,
                subtitle = obj.stringOrNull("subtitle") ?: "",
                courseId = obj.stringOrNull("courseId"),
                courseCode = obj.stringOrNull("courseCode"),
                badgeLabel = obj.stringOrNull("badgeLabel"),
                routeTarget = route,
                timestampMillis = obj.longOrNull("timestampMillis") ?: 0L
            )
        }.take(10)
    }

    private fun encodeRouteTarget(target: SearchRouteTarget): JsonObject {
        val fields = linkedMapOf<String, com.niku.app.util.JsonValue>()
        when (target) {
            is SearchRouteTarget.CourseOverview -> {
                fields["type"] = JsonString("CourseOverview")
                fields["courseId"] = JsonString(target.courseId)
            }
            is SearchRouteTarget.CourseInfo -> {
                fields["type"] = JsonString("CourseInfo")
                fields["courseId"] = JsonString(target.courseId)
            }
            is SearchRouteTarget.CourseContent -> {
                fields["type"] = JsonString("CourseContent")
                fields["courseId"] = JsonString(target.courseId)
                fields["contentItemId"] = JsonString(target.contentItemId)
            }
            is SearchRouteTarget.PdfDocument -> {
                fields["type"] = JsonString("PdfDocument")
                fields["viewerItemId"] = JsonString(target.viewerItemId)
                fields["courseId"] = target.courseId?.let { JsonString(it) } ?: JsonNull
                fields["contentItemId"] = target.contentItemId?.let { JsonString(it) } ?: JsonNull
                fields["taskId"] = target.taskId?.let { JsonString(it) } ?: JsonNull
                fields["attachmentId"] = target.attachmentId?.let { JsonString(it) } ?: JsonNull
                fields["announcementId"] = target.announcementId?.let { JsonString(it) } ?: JsonNull
                fields["pageIndex"] = JsonNumber(target.pageIndex)
                fields["searchQuery"] = target.searchQuery?.let { JsonString(it) } ?: JsonNull
            }
            is SearchRouteTarget.CourseActivities -> {
                fields["type"] = JsonString("CourseActivities")
                fields["courseId"] = JsonString(target.courseId)
                fields["activityId"] = target.activityId?.let { JsonString(it) } ?: JsonNull
            }
            is SearchRouteTarget.CourseGrades -> {
                fields["type"] = JsonString("CourseGrades")
                fields["courseId"] = JsonString(target.courseId)
                fields["activityId"] = target.activityId?.let { JsonString(it) } ?: JsonNull
            }
            is SearchRouteTarget.CourseAnnouncements -> {
                fields["type"] = JsonString("CourseAnnouncements")
                fields["courseId"] = JsonString(target.courseId)
                fields["announcementId"] = target.announcementId?.let { JsonString(it) } ?: JsonNull
            }
            is SearchRouteTarget.CourseDiscussionTopic -> {
                fields["type"] = JsonString("CourseDiscussionTopic")
                fields["courseId"] = JsonString(target.courseId)
                fields["topicId"] = JsonString(target.topicId)
            }
            is SearchRouteTarget.CourseDiscussionThread -> {
                fields["type"] = JsonString("CourseDiscussionThread")
                fields["courseId"] = JsonString(target.courseId)
                fields["topicId"] = JsonString(target.topicId)
                fields["threadId"] = JsonString(target.threadId)
                fields["highlightedPostId"] = target.highlightedPostId?.let { JsonString(it) } ?: JsonNull
            }
            is SearchRouteTarget.CourseMoreTool -> {
                fields["type"] = JsonString("CourseMoreTool")
                fields["courseId"] = JsonString(target.courseId)
                fields["toolKind"] = JsonString(target.toolKind.name)
            }
            is SearchRouteTarget.TaskDetail -> {
                fields["type"] = JsonString("TaskDetail")
                fields["taskId"] = JsonString(target.taskId)
            }
            is SearchRouteTarget.ExternalEvent -> {
                fields["type"] = JsonString("ExternalEvent")
                fields["eventId"] = JsonString(target.eventId)
            }
            is SearchRouteTarget.SettingsDestination -> {
                fields["type"] = JsonString("SettingsDestination")
                fields["destination"] = JsonString(target.destination.name)
            }
        }
        return JsonObject(fields)
    }

    private fun decodeRouteTarget(obj: JsonObject?): SearchRouteTarget? {
        if (obj == null) return null
        return when (obj.stringOrNull("type")) {
            "CourseOverview" -> obj.stringOrNull("courseId")?.let { SearchRouteTarget.CourseOverview(it) }
            "CourseInfo" -> obj.stringOrNull("courseId")?.let { SearchRouteTarget.CourseInfo(it) }
            "CourseContent" -> {
                val c = obj.stringOrNull("courseId") ?: return null
                val item = obj.stringOrNull("contentItemId") ?: return null
                SearchRouteTarget.CourseContent(c, item)
            }
            "PdfDocument" -> {
                val vid = obj.stringOrNull("viewerItemId") ?: return null
                SearchRouteTarget.PdfDocument(
                    viewerItemId = vid,
                    courseId = obj.stringOrNull("courseId"),
                    contentItemId = obj.stringOrNull("contentItemId"),
                    taskId = obj.stringOrNull("taskId"),
                    attachmentId = obj.stringOrNull("attachmentId"),
                    announcementId = obj.stringOrNull("announcementId"),
                    pageIndex = obj.intOrNull("pageIndex") ?: 0,
                    searchQuery = obj.stringOrNull("searchQuery")
                )
            }
            "CourseActivities" -> obj.stringOrNull("courseId")?.let {
                SearchRouteTarget.CourseActivities(it, obj.stringOrNull("activityId"))
            }
            "CourseGrades" -> obj.stringOrNull("courseId")?.let {
                SearchRouteTarget.CourseGrades(it, obj.stringOrNull("activityId"))
            }
            "CourseAnnouncements" -> obj.stringOrNull("courseId")?.let {
                SearchRouteTarget.CourseAnnouncements(it, obj.stringOrNull("announcementId"))
            }
            "CourseDiscussionTopic" -> {
                val c = obj.stringOrNull("courseId") ?: return null
                val t = obj.stringOrNull("topicId") ?: return null
                SearchRouteTarget.CourseDiscussionTopic(c, t)
            }
            "CourseDiscussionThread" -> {
                val c = obj.stringOrNull("courseId") ?: return null
                val top = obj.stringOrNull("topicId") ?: return null
                val thr = obj.stringOrNull("threadId") ?: return null
                SearchRouteTarget.CourseDiscussionThread(c, top, thr, obj.stringOrNull("highlightedPostId"))
            }
            "CourseMoreTool" -> {
                val c = obj.stringOrNull("courseId") ?: return null
                val k = obj.stringOrNull("toolKind")?.let { n ->
                    CourseMoreToolKind.entries.firstOrNull { it.name == n }
                } ?: return null
                SearchRouteTarget.CourseMoreTool(c, k)
            }
            "TaskDetail" -> obj.stringOrNull("taskId")?.let { SearchRouteTarget.TaskDetail(it) }
            "ExternalEvent" -> obj.stringOrNull("eventId")?.let { SearchRouteTarget.ExternalEvent(it) }
            "SettingsDestination" -> obj.stringOrNull("destination")?.let { n ->
                SearchSettingsDestination.entries.firstOrNull { it.name == n }?.let {
                    SearchRouteTarget.SettingsDestination(it)
                }
            }
            else -> null
        }
    }

    private fun encodeDataStorageSettings(settings: DataStorageSettings): JsonObject =
        JsonObject(
            linkedMapOf(
                "wifiAutoDownloadEnabled" to JsonBool(settings.wifiAutoDownloadEnabled),
                "mobileAutoDownloadEnabled" to JsonBool(settings.mobileAutoDownloadEnabled),
                "wifiLimitsMB" to encodeCategoryLimits(settings.wifiLimitsMB),
                "mobileLimitsMB" to encodeCategoryLimits(settings.mobileLimitsMB),
                "maxCacheTier" to JsonString(settings.maxCacheTier.name)
            )
        )

    private fun decodeDataStorageSettings(obj: JsonObject?): DataStorageSettings {
        if (obj == null) return DataStorageSettings()
        val defaults = DataStorageSettings()
        return DataStorageSettings(
            wifiAutoDownloadEnabled = obj.boolOrNull("wifiAutoDownloadEnabled") ?: defaults.wifiAutoDownloadEnabled,
            mobileAutoDownloadEnabled = obj.boolOrNull("mobileAutoDownloadEnabled") ?: defaults.mobileAutoDownloadEnabled,
            wifiLimitsMB = decodeCategoryLimits(obj.objectOrNull("wifiLimitsMB"), defaults.wifiLimitsMB),
            mobileLimitsMB = decodeCategoryLimits(obj.objectOrNull("mobileLimitsMB"), defaults.mobileLimitsMB),
            maxCacheTier = enumOrDefault(obj.stringOrNull("maxCacheTier"), defaults.maxCacheTier)
        )
    }

    private fun encodeCategoryLimits(limits: Map<ResourceCategory, Int>): JsonObject =
        JsonObject(limits.entries.associate { (cat, mb) -> cat.name to JsonNumber(mb.coerceAtLeast(0)) })

    private fun decodeCategoryLimits(
        obj: JsonObject?,
        fallback: Map<ResourceCategory, Int>
    ): Map<ResourceCategory, Int> {
        if (obj == null) return fallback
        return ResourceCategory.entries.associateWith { cat ->
            (obj.intOrNull(cat.name) ?: fallback[cat] ?: 0).coerceAtLeast(0)
        }
    }
}
