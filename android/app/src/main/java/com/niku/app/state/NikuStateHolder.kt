package com.niku.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.niku.app.data.AcademicDataProvider
import com.niku.app.data.AcademicSnapshot
import com.niku.app.data.LocalReminderPreview
import com.niku.app.data.PersistedStateCodec
import com.niku.app.data.PersistenceStore
import com.niku.app.data.ReminderPlanResult
import com.niku.app.data.ReminderScheduler
import com.niku.app.model.AcademicNotification
import com.niku.app.model.AcademicTask
import com.niku.app.model.Announcement
import com.niku.app.model.AppearanceMode
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.CourseModule
import com.niku.app.model.DeepLinkTarget
import com.niku.app.model.DiscussionReply
import com.niku.app.model.ExternalEvent
import com.niku.app.model.GradeCategoryWeight
import com.niku.app.model.GradeItem
import com.niku.app.model.InstitutionConfig
import com.niku.app.model.NotificationFilterMode
import com.niku.app.model.NotificationGroup
import com.niku.app.model.NotificationSettings
import com.niku.app.model.PersistedAppState
import com.niku.app.model.PlannerSegment
import com.niku.app.model.ResolvedClassSession
import com.niku.app.model.TaskKind
import com.niku.app.model.TaskSubmissionRecord
import com.niku.app.model.Term
import com.niku.app.model.TodoGrouping
import com.niku.app.model.UpdatesFilter
import com.niku.app.util.Clock
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import com.niku.app.util.SystemClock
import java.util.TimeZone
import java.util.UUID

enum class AppTab(val label: String) {
    HOME("Home"),
    COURSES("Courses"),
    PLANNER("Planner"),
    UPDATES("Updates"),
    SETTINGS("Settings")
}

enum class CourseSection(val label: String) {
    OVERVIEW("Overview"),
    CONTENT("Content"),
    ACTIVITIES("Activities"),
    GRADES("Grades"),
    MORE("More")
}

data class TodoGroupSection(
    val title: String,
    val accentColorToken: CourseColorToken?,
    val tasks: List<AcademicTask>
)

data class TodaySummary(
    val dueTodayCount: Int,
    val overdueCount: Int,
    val remainingClassesCount: Int,
    val unreadUpdatesCount: Int
)

/**
 * Unidirectional state holder separating all academic logic, filtering, grouping,
 * scheduling, and JSON persistence from Jetpack Compose UI.
 */
class NikuStateHolder(
    private val dataProvider: AcademicDataProvider,
    private val persistenceStore: PersistenceStore,
    private val clock: Clock = SystemClock,
    val timeZone: TimeZone = DateMath.defaultTimeZone()
) {
    private val launchMillis: Long = clock.nowMillis()
    val launchToday: DayKey = DateMath.dayKeyFor(launchMillis, timeZone)
    val calendarWeekAnchorStart: DayKey = DateMath.weekStartSunday(launchToday, timeZone)

    val snapshot: AcademicSnapshot = dataProvider.loadSnapshot(launchMillis)
    val institution: InstitutionConfig get() = snapshot.institution

    var persisted by mutableStateOf(
        PersistedStateCodec.decode(persistenceStore.readString(PersistedStateCodec.STORAGE_KEY))
    )
        private set

    // --- Session-scoped navigation & transient states ---
    // Launches directly into Home in Demo Mode.
    var selectedTab by mutableStateOf(AppTab.HOME)
        private set

    // Calendar selected date persists within session across tabs, RESETS to Today on fresh launch.
    var calendarSelectedDate by mutableStateOf(launchToday)
        private set

    // Updates filter persists within session across tabs, RESETS to Unread on fresh launch.
    var updatesFilter by mutableStateOf(UpdatesFilter.UNREAD)
        private set

    // Planner selected segment comes from persisted state (PERSISTS across launches!).
    val plannerSegment: PlannerSegment
        get() = persisted.plannerLastSegment

    var selectedCourseId by mutableStateOf<String?>(null)
        private set

    var selectedCourseSection by mutableStateOf(CourseSection.OVERVIEW)
        private set

    var showingCourseInfo by mutableStateOf(false)
        private set

    var showingAnnouncementsSheet by mutableStateOf(false)
        private set

    var activeTaskId by mutableStateOf<String?>(null)
        private set

    var highlightedContentItemId by mutableStateOf<String?>(null)
        private set

    var activeReminderPreview by mutableStateOf<LocalReminderPreview?>(null)
        private set

    var statusBannerMessage by mutableStateOf<String?>(null)
        private set

    fun nowMillis(): Long = clock.nowMillis()

    fun currentToday(): DayKey = DateMath.dayKeyFor(nowMillis(), timeZone)

    // --- Navigation ---

    fun selectTab(tab: AppTab) {
        selectedTab = tab
    }

    fun openCourse(
        courseId: String,
        section: CourseSection = CourseSection.OVERVIEW,
        contentItemId: String? = null
    ) {
        selectedCourseId = courseId
        selectedCourseSection = section
        highlightedContentItemId = contentItemId
        showingCourseInfo = false
        showingAnnouncementsSheet = false
        activeTaskId = null
        selectedTab = AppTab.COURSES
    }

    fun closeCourse() {
        selectedCourseId = null
        showingCourseInfo = false
        showingAnnouncementsSheet = false
        highlightedContentItemId = null
    }

    fun selectCourseSection(section: CourseSection) {
        selectedCourseSection = section
        if (section != CourseSection.CONTENT) {
            highlightedContentItemId = null
        }
    }

    fun openCourseInfo() {
        showingCourseInfo = true
    }

    fun closeCourseInfo() {
        showingCourseInfo = false
    }

    fun openAnnouncementsSheet() {
        showingAnnouncementsSheet = true
    }

    fun closeAnnouncementsSheet() {
        showingAnnouncementsSheet = false
    }

    fun openTaskDetail(taskId: String) {
        activeTaskId = taskId
    }

    fun closeTaskDetail() {
        activeTaskId = null
    }

    fun clearHighlightedContentItem() {
        highlightedContentItemId = null
    }

    fun dismissReminderPreview() {
        activeReminderPreview = null
    }

    fun clearStatusBanner() {
        statusBannerMessage = null
    }

    fun navigateDeepLink(target: DeepLinkTarget) {
        when (target) {
            is DeepLinkTarget.Home -> {
                activeTaskId = null
                selectedCourseId = null
                selectedTab = AppTab.HOME
            }
            is DeepLinkTarget.CourseOverview -> openCourse(target.courseId, CourseSection.OVERVIEW)
            is DeepLinkTarget.CourseContent -> openCourse(target.courseId, CourseSection.CONTENT, target.contentItemId)
            is DeepLinkTarget.CourseActivities -> openCourse(target.courseId, CourseSection.ACTIVITIES)
            is DeepLinkTarget.CourseGrades -> openCourse(target.courseId, CourseSection.GRADES)
            is DeepLinkTarget.CourseAnnouncements -> {
                openCourse(target.courseId, CourseSection.OVERVIEW)
                showingAnnouncementsSheet = true
            }
            is DeepLinkTarget.TaskDetail -> {
                activeTaskId = target.taskId
            }
        }
    }

    // --- Terms & Courses ---

    fun terms(): List<Term> = snapshot.terms

    fun selectedTerm(): Term {
        val persistedId = persisted.selectedTermId
        return snapshot.terms.firstOrNull { it.id == persistedId }
            ?: snapshot.terms.firstOrNull { it.isCurrent }
            ?: snapshot.terms.first()
    }

    fun selectTerm(termId: String) {
        updatePersisted { copy(selectedTermId = termId) }
    }

    fun courseById(courseId: String?): Course? =
        courseId?.let { id -> snapshot.courses.firstOrNull { it.id == id } }

    fun courseColor(courseId: String?): CourseColorToken {
        if (courseId == null) return CourseColorToken.INDIGO
        val overrideId = persisted.courseColorOverrides[courseId]
        if (overrideId != null) return CourseColorToken.fromId(overrideId)
        return courseById(courseId)?.defaultColorToken ?: CourseColorToken.COBALT
    }

    fun isCourseFavorite(courseId: String): Boolean {
        return persisted.courseFavoriteOverrides[courseId]
            ?: courseById(courseId)?.defaultFavorite
            ?: false
    }

    fun setCourseColor(courseId: String, token: CourseColorToken) {
        val updated = persisted.courseColorOverrides.toMutableMap().apply {
            put(courseId, token.id)
        }
        updatePersisted { copy(courseColorOverrides = updated) }
    }

    fun toggleCourseFavorite(courseId: String) {
        val next = !isCourseFavorite(courseId)
        val updated = persisted.courseFavoriteOverrides.toMutableMap().apply {
            put(courseId, next)
        }
        updatePersisted { copy(courseFavoriteOverrides = updated) }
    }

    fun coursesForTerm(termId: String): List<Course> {
        return snapshot.courses
            .filter { it.termId == termId }
            .sortedWith(
                compareByDescending<Course> { isCourseFavorite(it.id) }
                    .thenBy { it.code }
            )
    }

    fun currentTermCourses(): List<Course> {
        val currentTermId = snapshot.terms.firstOrNull { it.isCurrent }?.id ?: "term-fall-2026"
        return coursesForTerm(currentTermId)
    }

    // --- Announcements, Modules & Grades ---

    fun announcementsForCourse(courseId: String): List<Announcement> {
        return snapshot.announcements
            .filter { it.courseId == courseId }
            .sortedWith(
                compareByDescending<Announcement> { it.isPinned }
                    .thenByDescending { it.postedAtMillis }
            )
    }

    fun modulesForCourse(courseId: String): List<CourseModule> {
        return snapshot.modules
            .filter { it.courseId == courseId }
            .sortedBy { it.orderIndex }
    }

    fun isContentCompleted(itemId: String): Boolean = itemId in persisted.completedContentItemIds

    fun toggleContentCompleted(itemId: String) {
        val updated = persisted.completedContentItemIds.toMutableSet().apply {
            if (!add(itemId)) remove(itemId)
        }
        updatePersisted { copy(completedContentItemIds = updated) }
    }

    fun gradeWeightsForCourse(courseId: String): List<GradeCategoryWeight> {
        return snapshot.gradeWeights.filter { it.courseId == courseId }
    }

    fun gradeItemsForCourse(courseId: String): List<GradeItem> {
        return snapshot.gradeItems
            .filter { it.courseId == courseId }
            .sortedByDescending { it.gradedAtMillis ?: 0L }
    }

    // --- Tasks, Submissions & Manual Completion ---

    fun allTasks(): List<AcademicTask> {
        return snapshot.tasks + persisted.personalTasks
    }

    fun taskById(taskId: String?): AcademicTask? {
        if (taskId == null) return null
        return allTasks().firstOrNull { it.id == taskId }
    }

    /** Manual completion state is strictly separate from Brightspace submission status. */
    fun isManuallyCompleted(taskId: String): Boolean = taskId in persisted.manualCompletedTaskIds

    fun submissionRecordFor(taskId: String): TaskSubmissionRecord? = persisted.taskSubmissions[taskId]

    fun effectiveBrightspaceStatus(task: AcademicTask): BrightspaceSubmissionStatus {
        if (task.isPersonal) return BrightspaceSubmissionStatus.NONE
        return persisted.taskSubmissions[task.id]?.status ?: task.brightspaceStatus
    }

    fun isTaskFinishedInPlanner(task: AcademicTask): Boolean {
        return isManuallyCompleted(task.id) || effectiveBrightspaceStatus(task).isSubmittedOrGraded
    }

    fun toggleManualTaskCompletion(taskId: String) {
        val updated = persisted.manualCompletedTaskIds.toMutableSet().apply {
            if (!add(taskId)) remove(taskId)
        }
        updatePersisted { copy(manualCompletedTaskIds = updated) }
    }

    fun saveTaskDraft(taskId: String, draftText: String, attachmentName: String? = null) {
        val task = taskById(taskId) ?: return
        if (task.isPersonal) return
        val existing = persisted.taskSubmissions[taskId]
        val nextStatus = if (existing?.status?.isSubmittedOrGraded == true || task.brightspaceStatus.isSubmittedOrGraded) {
            existing?.status ?: task.brightspaceStatus
        } else {
            BrightspaceSubmissionStatus.DRAFT_SAVED
        }
        val record = TaskSubmissionRecord(
            taskId = taskId,
            draftText = draftText,
            submittedText = existing?.submittedText,
            attachmentName = attachmentName ?: existing?.attachmentName,
            status = nextStatus,
            updatedAtMillis = nowMillis()
        )
        val updatedMap = persisted.taskSubmissions.toMutableMap().apply { put(taskId, record) }
        updatePersisted { copy(taskSubmissions = updatedMap) }
    }

    fun submitTaskToBrightspace(taskId: String, submissionText: String, attachmentName: String? = null) {
        val task = taskById(taskId) ?: return
        if (task.isPersonal) return
        val record = TaskSubmissionRecord(
            taskId = taskId,
            draftText = submissionText,
            submittedText = submissionText,
            attachmentName = attachmentName ?: persisted.taskSubmissions[taskId]?.attachmentName,
            status = BrightspaceSubmissionStatus.SUBMITTED,
            updatedAtMillis = nowMillis()
        )
        val updatedMap = persisted.taskSubmissions.toMutableMap().apply { put(taskId, record) }
        updatePersisted { copy(taskSubmissions = updatedMap) }
    }

    fun discussionRepliesFor(taskId: String): List<DiscussionReply> {
        return persisted.discussionReplies[taskId].orEmpty()
    }

    fun addDiscussionReply(taskId: String, body: String) {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return
        val reply = DiscussionReply(
            id = "reply-${UUID.randomUUID()}",
            taskId = taskId,
            authorName = institution.demoProfile.name,
            body = trimmed,
            postedAtMillis = nowMillis(),
            isOwnReply = true
        )
        val current = persisted.discussionReplies[taskId].orEmpty()
        val updatedMap = persisted.discussionReplies.toMutableMap().apply {
            put(taskId, current + reply)
        }
        updatePersisted { copy(discussionReplies = updatedMap) }
    }

    fun defaultNewPersonalTaskDueMillis(): Long {
        val tomorrow = DateMath.addDays(currentToday(), 1, timeZone)
        return DateMath.atTimeMillis(tomorrow, 17, 0, timeZone = timeZone)
    }

    fun createPersonalTask(
        title: String,
        description: String,
        dueAtMillis: Long
    ): AcademicTask? {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return null
        val task = AcademicTask(
            id = "personal-${UUID.randomUUID()}",
            courseId = null,
            courseCode = null,
            title = trimmed,
            description = description.trim(),
            kind = TaskKind.PERSONAL,
            dueAtMillis = dueAtMillis,
            pointsPossible = null,
            brightspaceStatus = BrightspaceSubmissionStatus.NONE,
            submittedAtMillis = null,
            isPersonal = true,
            createdAtMillis = nowMillis()
        )
        updatePersisted { copy(personalTasks = personalTasks + task) }
        return task
    }

    fun deletePersonalTask(taskId: String) {
        updatePersisted {
            copy(
                personalTasks = personalTasks.filterNot { it.id == taskId },
                manualCompletedTaskIds = manualCompletedTaskIds - taskId
            )
        }
        if (activeTaskId == taskId) {
            activeTaskId = null
        }
    }

    // --- Home & Course Overview Queries ---

    fun homeUpcomingTasks(limit: Int = 5): List<AcademicTask> {
        val now = nowMillis()
        return allTasks()
            .filter { !isTaskFinishedInPlanner(it) }
            .sortedWith(
                compareByDescending<AcademicTask> { it.dueAtMillis < now }
                    .thenBy { it.dueAtMillis }
            )
            .take(limit)
    }

    fun nextUnfinishedActivitiesForCourse(courseId: String, limit: Int = 3): List<AcademicTask> {
        val now = nowMillis()
        return allTasks()
            .filter { it.courseId == courseId && !isTaskFinishedInPlanner(it) }
            .sortedWith(
                compareByDescending<AcademicTask> { it.dueAtMillis < now }
                    .thenBy { it.dueAtMillis }
            )
            .take(limit)
    }

    fun remainingClassesToday(): List<ResolvedClassSession> {
        val today = currentToday()
        return resolveClassesForDay(today).filter { !it.isFinished }
    }

    fun todaySummary(): TodaySummary {
        val now = nowMillis()
        val today = DateMath.dayKeyFor(now, timeZone)
        val unfinished = allTasks().filter { !isTaskFinishedInPlanner(it) }
        val dueToday = unfinished.count { DateMath.dayKeyFor(it.dueAtMillis, timeZone) == today }
        val overdue = unfinished.count { it.dueAtMillis < now }
        return TodaySummary(
            dueTodayCount = dueToday,
            overdueCount = overdue,
            remainingClassesCount = remainingClassesToday().size,
            unreadUpdatesCount = unreadNotificationCount()
        )
    }

    // --- Planner Queries & Preferences ---

    fun selectPlannerSegment(segment: PlannerSegment) {
        updatePersisted { copy(plannerLastSegment = segment) }
    }

    fun setTodoGrouping(grouping: TodoGrouping) {
        updatePersisted { copy(todoGrouping = grouping) }
    }

    fun setShowCompletedInTodo(show: Boolean) {
        updatePersisted { copy(showCompletedInTodo = show) }
    }

    fun setAutoHideFinishedClassesToday(autoHide: Boolean) {
        updatePersisted { copy(autoHideFinishedClassesToday = autoHide) }
    }

    fun todoTasksGrouped(): List<TodoGroupSection> {
        val now = nowMillis()
        val today = DateMath.dayKeyFor(now, timeZone)
        val visibleTasks = allTasks()
            .filter { persisted.showCompletedInTodo || !isTaskFinishedInPlanner(it) }
            .sortedWith(
                compareBy<AcademicTask> { isTaskFinishedInPlanner(it) }
                    .thenByDescending { !isTaskFinishedInPlanner(it) && it.dueAtMillis < now }
                    .thenBy { it.dueAtMillis }
            )

        return when (persisted.todoGrouping) {
            TodoGrouping.DUE_DATE -> groupTodoByDueDate(visibleTasks, now, today)
            TodoGrouping.COURSE -> groupTodoByCourse(visibleTasks)
        }
    }

    private fun groupTodoByDueDate(
        tasks: List<AcademicTask>,
        now: Long,
        today: DayKey
    ): List<TodoGroupSection> {
        val buckets = linkedMapOf<String, MutableList<AcademicTask>>()
        for (task in tasks) {
            val done = isTaskFinishedInPlanner(task)
            val dueDay = DateMath.dayKeyFor(task.dueAtMillis, timeZone)
            val label = when {
                done -> "Completed"
                task.dueAtMillis < now -> "Overdue"
                else -> when (DateMath.daysBetween(today, dueDay, timeZone)) {
                    0 -> "Today"
                    1 -> "Tomorrow"
                    in 2..7 -> "This Week"
                    else -> "Later"
                }
            }
            buckets.getOrPut(label) { mutableListOf() }.add(task)
        }
        val order = listOf("Overdue", "Today", "Tomorrow", "This Week", "Later", "Completed")
        return order.mapNotNull { key ->
            val list = buckets[key]
            if (list.isNullOrEmpty()) null else TodoGroupSection(key, null, list)
        }
    }

    private fun groupTodoByCourse(tasks: List<AcademicTask>): List<TodoGroupSection> {
        val byCourse = linkedMapOf<String, MutableList<AcademicTask>>()
        for (task in tasks) {
            val key = task.courseId ?: "__personal__"
            byCourse.getOrPut(key) { mutableListOf() }.add(task)
        }
        val sections = mutableListOf<TodoGroupSection>()
        val orderedCourses = currentTermCourses()
        for (course in orderedCourses) {
            val list = byCourse.remove(course.id)
            if (!list.isNullOrEmpty()) {
                sections.add(
                    TodoGroupSection(
                        title = "${course.code} — ${course.title}",
                        accentColorToken = courseColor(course.id),
                        tasks = list
                    )
                )
            }
        }
        for ((remainingKey, list) in byCourse) {
            if (remainingKey == "__personal__") continue
            val course = courseById(remainingKey)
            sections.add(
                TodoGroupSection(
                    title = course?.let { "${it.code} — ${it.title}" } ?: remainingKey,
                    accentColorToken = courseColor(remainingKey),
                    tasks = list
                )
            )
        }
        val personal = byCourse["__personal__"]
        if (!personal.isNullOrEmpty()) {
            sections.add(
                TodoGroupSection(
                    title = "Personal Tasks",
                    accentColorToken = CourseColorToken.INDIGO,
                    tasks = personal
                )
            )
        }
        return sections
    }

    // --- Calendar Queries ---

    fun selectCalendarDate(dayKey: DayKey) {
        calendarSelectedDate = dayKey
    }

    fun jumpCalendarToToday() {
        calendarSelectedDate = currentToday()
    }

    fun weekDaysForOffset(weekOffset: Int): List<DayKey> {
        return DateMath.weekDaysFor(calendarWeekAnchorStart, weekOffset, timeZone)
    }

    fun weekOffsetForSelectedDate(): Int {
        return DateMath.weekOffsetBetween(calendarWeekAnchorStart, calendarSelectedDate, timeZone)
    }

    fun deadlineCountForDay(dayKey: DayKey): Int {
        return allTasks().count { task ->
            !isTaskFinishedInPlanner(task) &&
                DateMath.dayKeyFor(task.dueAtMillis, timeZone) == dayKey
        }
    }

    fun resolveClassesForDay(dayKey: DayKey): List<ResolvedClassSession> {
        val now = nowMillis()
        val today = DateMath.dayKeyFor(now, timeZone)
        val dow = DateMath.dayOfWeek(dayKey, timeZone)
        return snapshot.classSessions
            .filter { it.dayOfWeek == dow }
            .map { session ->
                val startMillis = DateMath.atTimeMillis(dayKey, session.startHour, session.startMinute, timeZone = timeZone)
                val endMillis = DateMath.atTimeMillis(dayKey, session.endHour, session.endMinute, timeZone = timeZone)
                val isFinished = when {
                    dayKey < today -> true
                    dayKey > today -> false
                    else -> endMillis <= now
                }
                val isInProgress = dayKey == today && now in startMillis until endMillis
                ResolvedClassSession(
                    session = session,
                    startAtMillis = startMillis,
                    endAtMillis = endMillis,
                    isFinished = isFinished,
                    isInProgress = isInProgress
                )
            }
            .sortedBy { it.startAtMillis }
    }

    fun classesForCalendarDay(dayKey: DayKey): List<ResolvedClassSession> {
        val today = currentToday()
        val resolved = resolveClassesForDay(dayKey)
        return if (dayKey == today && persisted.autoHideFinishedClassesToday) {
            resolved.filter { !it.isFinished }
        } else {
            resolved
        }
    }

    fun tasksForCalendarDay(dayKey: DayKey): List<AcademicTask> {
        return allTasks()
            .filter { DateMath.dayKeyFor(it.dueAtMillis, timeZone) == dayKey }
            .sortedWith(
                compareBy<AcademicTask> { isTaskFinishedInPlanner(it) }
                    .thenBy { it.dueAtMillis }
            )
    }

    fun eventsForCalendarDay(dayKey: DayKey): List<ExternalEvent> {
        return snapshot.externalEvents
            .filter { DateMath.dayKeyFor(it.startAtMillis, timeZone) == dayKey }
            .sortedBy { it.startAtMillis }
    }

    // --- Updates & Notifications ---

    fun selectUpdatesFilter(filter: UpdatesFilter) {
        updatesFilter = filter
    }

    fun isNotificationRead(notificationId: String): Boolean =
        notificationId in persisted.readNotificationIds

    fun unreadNotificationCount(): Int {
        return visibleBaseNotifications().count { it.id !in persisted.readNotificationIds }
    }

    private fun visibleBaseNotifications(): List<AcademicNotification> {
        val settings = persisted.notificationSettings
        return snapshot.notifications
            .filter { notif ->
                settings.filterMode == NotificationFilterMode.ALL || notif.isImportant
            }
            .sortedByDescending { it.createdAtMillis }
    }

    /**
     * Groups duplicate updates sharing the same contentKey, sorted newest first.
     */
    fun groupedNotifications(): List<NotificationGroup> {
        val ordered = visibleBaseNotifications()
        val grouped = linkedMapOf<String, MutableList<AcademicNotification>>()
        for (item in ordered) {
            grouped.getOrPut(item.contentKey) { mutableListOf() }.add(item)
        }
        val groups = grouped.map { (contentKey, items) ->
            val sortedItems = items.sortedByDescending { it.createdAtMillis }
            val unread = sortedItems.count { it.id !in persisted.readNotificationIds }
            NotificationGroup(
                contentKey = contentKey,
                latest = sortedItems.first(),
                items = sortedItems,
                hasUnread = unread > 0,
                unreadCount = unread
            )
        }.sortedByDescending { it.latest.createdAtMillis }

        return when (updatesFilter) {
            UpdatesFilter.ALL -> groups
            UpdatesFilter.UNREAD -> groups.filter { it.hasUnread }
        }
    }

    /**
     * Marks notifications read ONLY when opened by the user, then routes to deep link.
     */
    fun openNotificationGroup(group: NotificationGroup) {
        val idsToMark = group.items.map { it.id }.toSet()
        if (!idsToMark.all { it in persisted.readNotificationIds }) {
            updatePersisted { copy(readNotificationIds = readNotificationIds + idsToMark) }
        }
        navigateDeepLink(group.latest.deepLinkTarget)
    }

    fun markAllNotificationsRead() {
        val allIds = snapshot.notifications.map { it.id }.toSet()
        updatePersisted { copy(readNotificationIds = readNotificationIds + allIds) }
    }

    // --- Settings, Appearance, Reminders & Cache ---

    fun setAppearanceMode(mode: AppearanceMode) {
        updatePersisted { copy(appearanceMode = mode) }
    }

    fun updateNotificationSettings(transform: (NotificationSettings) -> NotificationSettings) {
        updatePersisted { copy(notificationSettings = transform(notificationSettings)) }
    }

    fun scheduledReminders(): List<ReminderPlanResult> {
        return ReminderScheduler.planAllReminders(
            tasks = allTasks(),
            settings = persisted.notificationSettings,
            nowMillis = nowMillis(),
            isTaskCompleted = ::isTaskFinishedInPlanner,
            timeZone = timeZone
        )
    }

    fun triggerDemoReminderPreview(taskId: String? = null): LocalReminderPreview? {
        val plans = scheduledReminders()
        val scheduled = plans.filterIsInstance<ReminderPlanResult.Scheduled>()
        val target = if (taskId != null) {
            scheduled.firstOrNull { it.taskId == taskId }
        } else {
            scheduled.firstOrNull()
        }
        if (target == null) {
            statusBannerMessage = if (!persisted.notificationSettings.enabled || !persisted.notificationSettings.deadlineRemindersEnabled) {
                "Enable Notifications & Deadline Reminders to preview a reminder."
            } else {
                "No upcoming uncompleted deadlines qualify for a reminder right now."
            }
            return null
        }
        val preview = ReminderScheduler.buildPreview(target, nowMillis(), timeZone)
        activeReminderPreview = preview
        return preview
    }

    fun estimatedDemoCacheBytes(extraDeviceBytes: Long = 0L): Long {
        val contentBytes = if (persisted.cacheClearedAtMillis != null) {
            0L
        } else {
            snapshot.modules.flatMap { it.items }.sumOf { it.estimatedCacheBytes }
        }
        return contentBytes + extraDeviceBytes
    }

    fun clearCachedState(onClearDiskCache: () -> Unit = {}) {
        onClearDiskCache()
        updatePersisted { copy(cacheClearedAtMillis = nowMillis()) }
        statusBannerMessage = "Local demo cache cleared."
    }

    private inline fun updatePersisted(transform: PersistedAppState.() -> PersistedAppState) {
        val next = persisted.transform()
        persisted = next
        persistenceStore.writeString(PersistedStateCodec.STORAGE_KEY, PersistedStateCodec.encode(next))
    }
}
