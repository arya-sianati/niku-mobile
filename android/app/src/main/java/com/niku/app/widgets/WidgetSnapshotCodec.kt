package com.niku.app.widgets

import com.niku.app.model.CourseColorToken
import com.niku.app.model.NotificationCategory
import com.niku.app.util.JsonArray
import com.niku.app.util.JsonBool
import com.niku.app.util.JsonCodec
import com.niku.app.util.JsonNull
import com.niku.app.util.JsonNumber
import com.niku.app.util.JsonObject
import com.niku.app.util.JsonString

object WidgetSnapshotCodec {

    const val STORAGE_KEY = "niku_widget_snapshot_v1"

    fun encode(snapshot: WidgetSnapshot): String {
        val root = JsonObject(
            linkedMapOf(
                "version" to JsonNumber(snapshot.version),
                "generatedAtMillis" to JsonNumber(snapshot.generatedAtMillis),
                "dayKey" to JsonString(snapshot.dayKey),
                "timeZoneId" to JsonString(snapshot.timeZoneId),
                "dailySummary" to encodeDailySummary(snapshot.dailySummary),
                "nextDeadline" to (snapshot.nextDeadline?.let(::encodeDeadline) ?: JsonNull),
                "exactSameDueCount" to JsonNumber(snapshot.exactSameDueCount),
                "upcomingDeadlines" to JsonArray(snapshot.upcomingDeadlines.map(::encodeDeadline)),
                "courses" to JsonArray(snapshot.courses.map(::encodeCourse)),
                "updates" to encodeUpdates(snapshot.updates),
                "nextAgendaItem" to (snapshot.nextAgendaItem?.let(::encodeAgendaItem) ?: JsonNull),
                "privacySettings" to encodePrivacy(snapshot.privacySettings)
            )
        )
        return root.toJsonString()
    }

    fun decode(json: String?): WidgetSnapshot? {
        val obj = JsonCodec.parseObjectOrNull(json) ?: return null
        val version = obj.intOrNull("version") ?: return null
        if (version != WidgetSnapshot.CURRENT_VERSION) return null
        val generatedAtMillis = obj.longOrNull("generatedAtMillis") ?: return null
        val dayKey = obj.stringOrNull("dayKey") ?: return null
        val timeZoneId = obj.stringOrNull("timeZoneId") ?: return null
        val dailySummary = decodeDailySummary(obj.objectOrNull("dailySummary")) ?: return null
        val nextDeadline = obj.objectOrNull("nextDeadline")?.let(::decodeDeadline)
        val exactSameDueCount = obj.intOrNull("exactSameDueCount") ?: 0
        val upcomingDeadlines = obj.arrayOrNull("upcomingDeadlines")
            ?.items
            ?.mapNotNull { decodeDeadline(it as? JsonObject) }
            ?: emptyList()
        val courses = obj.arrayOrNull("courses")
            ?.items
            ?.mapNotNull { decodeCourse(it as? JsonObject) }
            ?: emptyList()
        val updates = decodeUpdates(obj.objectOrNull("updates")) ?: WidgetUpdatesSnapshot(0, emptyList())
        val nextAgendaItem = obj.objectOrNull("nextAgendaItem")?.let(::decodeAgendaItem)
        val privacySettings = decodePrivacy(obj.objectOrNull("privacySettings"))

        return WidgetSnapshot(
            version = version,
            generatedAtMillis = generatedAtMillis,
            dayKey = dayKey,
            timeZoneId = timeZoneId,
            dailySummary = dailySummary,
            nextDeadline = nextDeadline,
            exactSameDueCount = exactSameDueCount,
            upcomingDeadlines = upcomingDeadlines,
            courses = courses,
            updates = updates,
            nextAgendaItem = nextAgendaItem,
            privacySettings = privacySettings
        )
    }

    fun encodeConfig(config: WidgetConfig): String {
        val obj = JsonObject(
            linkedMapOf(
                "widgetId" to JsonNumber(config.widgetId),
                "kind" to JsonString(config.kind.id),
                "courseId" to (config.courseId?.let { JsonString(it) } ?: JsonNull),
                "includeCompleted" to JsonBool(config.includeCompleted),
                "unreadOnly" to JsonBool(config.unreadOnly)
            )
        )
        return obj.toJsonString()
    }

    fun decodeConfig(json: String?): WidgetConfig? {
        val obj = JsonCodec.parseObjectOrNull(json) ?: return null
        val widgetId = obj.intOrNull("widgetId") ?: return null
        val kind = WidgetKind.fromId(obj.stringOrNull("kind")) ?: return null
        return WidgetConfig(
            widgetId = widgetId,
            kind = kind,
            courseId = obj.stringOrNull("courseId"),
            includeCompleted = obj.boolOrNull("includeCompleted") ?: false,
            unreadOnly = obj.boolOrNull("unreadOnly") ?: false
        )
    }

    private fun encodeDailySummary(summary: WidgetDailySummary): JsonObject = JsonObject(
        linkedMapOf(
            "overdueCount" to JsonNumber(summary.overdueCount),
            "dueTodayCount" to JsonNumber(summary.dueTodayCount),
            "dueThisWeekCount" to JsonNumber(summary.dueThisWeekCount),
            "completedTodayCount" to JsonNumber(summary.completedTodayCount)
        )
    )

    private fun decodeDailySummary(obj: JsonObject?): WidgetDailySummary? {
        if (obj == null) return null
        return WidgetDailySummary(
            overdueCount = obj.intOrNull("overdueCount") ?: 0,
            dueTodayCount = obj.intOrNull("dueTodayCount") ?: 0,
            dueThisWeekCount = obj.intOrNull("dueThisWeekCount") ?: 0,
            completedTodayCount = obj.intOrNull("completedTodayCount") ?: 0
        )
    }

    private fun encodeDeadline(item: WidgetDeadlineItem): JsonObject = JsonObject(
        linkedMapOf(
            "id" to JsonString(item.id),
            "title" to JsonString(item.title),
            "courseId" to JsonString(item.courseId),
            "courseCode" to JsonString(item.courseCode),
            "courseName" to JsonString(item.courseName),
            "courseColor" to JsonString(item.courseColor.id),
            "dueAtMillis" to JsonNumber(item.dueAtMillis),
            "isCompleted" to JsonBool(item.isCompleted),
            "isImportant" to JsonBool(item.isImportant),
            "isPersonal" to JsonBool(item.isPersonal),
            "completedAtMillis" to (item.completedAtMillis?.let { JsonNumber(it) } ?: JsonNull)
        )
    )

    private fun decodeDeadline(obj: JsonObject?): WidgetDeadlineItem? {
        if (obj == null) return null
        val id = obj.stringOrNull("id") ?: return null
        val title = obj.stringOrNull("title") ?: return null
        val courseId = obj.stringOrNull("courseId") ?: return null
        val courseCode = obj.stringOrNull("courseCode") ?: ""
        val courseName = obj.stringOrNull("courseName") ?: ""
        val dueAtMillis = obj.longOrNull("dueAtMillis") ?: return null
        return WidgetDeadlineItem(
            id = id,
            title = title,
            courseId = courseId,
            courseCode = courseCode,
            courseName = courseName,
            courseColor = CourseColorToken.fromId(obj.stringOrNull("courseColor")),
            dueAtMillis = dueAtMillis,
            isCompleted = obj.boolOrNull("isCompleted") ?: false,
            isImportant = obj.boolOrNull("isImportant") ?: false,
            isPersonal = obj.boolOrNull("isPersonal") ?: false,
            completedAtMillis = obj.longOrNull("completedAtMillis")
        )
    }

    private fun encodeCourse(course: WidgetCourseItem): JsonObject = JsonObject(
        linkedMapOf(
            "id" to JsonString(course.id),
            "code" to JsonString(course.code),
            "name" to JsonString(course.name),
            "color" to JsonString(course.color.id),
            "publishedGradePercent" to (course.publishedGradePercent?.let { JsonNumber(it) } ?: JsonNull),
            "letterGrade" to (course.letterGrade?.let { JsonString(it) } ?: JsonNull),
            "isGradeRestricted" to JsonBool(course.isGradeRestricted),
            "upcomingDeadlines" to JsonArray(course.upcomingDeadlines.map(::encodeDeadline))
        )
    )

    private fun decodeCourse(obj: JsonObject?): WidgetCourseItem? {
        if (obj == null) return null
        val id = obj.stringOrNull("id") ?: return null
        val code = obj.stringOrNull("code") ?: ""
        val name = obj.stringOrNull("name") ?: ""
        return WidgetCourseItem(
            id = id,
            code = code,
            name = name,
            color = CourseColorToken.fromId(obj.stringOrNull("color")),
            publishedGradePercent = obj.doubleOrNull("publishedGradePercent"),
            letterGrade = obj.stringOrNull("letterGrade"),
            isGradeRestricted = obj.boolOrNull("isGradeRestricted") ?: false,
            upcomingDeadlines = obj.arrayOrNull("upcomingDeadlines")
                ?.items
                ?.mapNotNull { decodeDeadline(it as? JsonObject) }
                ?: emptyList()
        )
    }

    private fun encodeUpdates(updates: WidgetUpdatesSnapshot): JsonObject = JsonObject(
        linkedMapOf(
            "unreadCount" to JsonNumber(updates.unreadCount),
            "items" to JsonArray(updates.items.map(::encodeUpdateItem))
        )
    )

    private fun decodeUpdates(obj: JsonObject?): WidgetUpdatesSnapshot? {
        if (obj == null) return null
        return WidgetUpdatesSnapshot(
            unreadCount = obj.intOrNull("unreadCount") ?: 0,
            items = obj.arrayOrNull("items")
                ?.items
                ?.mapNotNull { decodeUpdateItem(it as? JsonObject) }
                ?: emptyList()
        )
    }

    private fun encodeUpdateItem(item: WidgetUpdateItem): JsonObject = JsonObject(
        linkedMapOf(
            "id" to JsonString(item.id),
            "courseId" to JsonString(item.courseId),
            "courseCode" to JsonString(item.courseCode),
            "title" to JsonString(item.title),
            "message" to JsonString(item.message),
            "category" to JsonString(item.category.name),
            "isUnread" to JsonBool(item.isUnread),
            "isImportant" to JsonBool(item.isImportant),
            "createdAtMillis" to JsonNumber(item.createdAtMillis),
            "deepLinkUri" to JsonString(item.deepLinkUri)
        )
    )

    private fun decodeUpdateItem(obj: JsonObject?): WidgetUpdateItem? {
        if (obj == null) return null
        val id = obj.stringOrNull("id") ?: return null
        val title = obj.stringOrNull("title") ?: return null
        val categoryName = obj.stringOrNull("category")
        val category = NotificationCategory.entries.firstOrNull { it.name == categoryName }
            ?: NotificationCategory.ANNOUNCEMENT
        return WidgetUpdateItem(
            id = id,
            courseId = obj.stringOrNull("courseId") ?: "",
            courseCode = obj.stringOrNull("courseCode") ?: "",
            title = title,
            message = obj.stringOrNull("message") ?: "",
            category = category,
            isUnread = obj.boolOrNull("isUnread") ?: false,
            isImportant = obj.boolOrNull("isImportant") ?: false,
            createdAtMillis = obj.longOrNull("createdAtMillis") ?: 0L,
            deepLinkUri = obj.stringOrNull("deepLinkUri") ?: "niku://updates"
        )
    }

    private fun encodeAgendaItem(item: WidgetAgendaItem): JsonObject = JsonObject(
        linkedMapOf(
            "id" to JsonString(item.id),
            "title" to JsonString(item.title),
            "subtitle" to JsonString(item.subtitle),
            "startAtMillis" to JsonNumber(item.startAtMillis),
            "endAtMillis" to JsonNumber(item.endAtMillis),
            "isClassSession" to JsonBool(item.isClassSession),
            "courseId" to (item.courseId?.let { JsonString(it) } ?: JsonNull)
        )
    )

    private fun decodeAgendaItem(obj: JsonObject?): WidgetAgendaItem? {
        if (obj == null) return null
        val id = obj.stringOrNull("id") ?: return null
        val title = obj.stringOrNull("title") ?: return null
        return WidgetAgendaItem(
            id = id,
            title = title,
            subtitle = obj.stringOrNull("subtitle") ?: "",
            startAtMillis = obj.longOrNull("startAtMillis") ?: 0L,
            endAtMillis = obj.longOrNull("endAtMillis") ?: 0L,
            isClassSession = obj.boolOrNull("isClassSession") ?: false,
            courseId = obj.stringOrNull("courseId")
        )
    }

    private fun encodePrivacy(privacy: WidgetPrivacySettings): JsonObject = JsonObject(
        linkedMapOf(
            "hideSensitiveOnLockScreen" to JsonBool(privacy.hideSensitiveOnLockScreen),
            "hideGradesOnWidgets" to JsonBool(privacy.hideGradesOnWidgets)
        )
    )

    private fun decodePrivacy(obj: JsonObject?): WidgetPrivacySettings {
        if (obj == null) return WidgetPrivacySettings()
        return WidgetPrivacySettings(
            hideSensitiveOnLockScreen = obj.boolOrNull("hideSensitiveOnLockScreen") ?: true,
            hideGradesOnWidgets = obj.boolOrNull("hideGradesOnWidgets") ?: false
        )
    }
}
