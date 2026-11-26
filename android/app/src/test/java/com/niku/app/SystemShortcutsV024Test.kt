package com.niku.app

import com.niku.app.data.AcademicDataProvider
import com.niku.app.data.AcademicSnapshot
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.data.PersistedStateCodec
import com.niku.app.model.AcademicTask
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.InstitutionConfig
import com.niku.app.model.NotificationSettings
import com.niku.app.model.PersistedAppState
import com.niku.app.model.TaskKind
import com.niku.app.model.Term
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.shortcuts.ConfirmPersonalTaskOutcome
import com.niku.app.shortcuts.ForbiddenSystemActionKind
import com.niku.app.shortcuts.PreparePersonalTaskOutcome
import com.niku.app.shortcuts.SystemActionEngine
import com.niku.app.shortcuts.SystemActionOutcome
import com.niku.app.shortcuts.SystemShortcutDeepLink
import com.niku.app.shortcuts.SystemShortcutRoute
import com.niku.app.state.AppTab
import com.niku.app.state.NikuStateHolder
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import com.niku.app.util.FixedClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class SystemShortcutsV024Test {

    private val utc = TimeZone.getTimeZone("UTC")
    private val baseDay = DayKey(2026, 11, 26)
    private val baseNow = DateMath.atTimeMillis(baseDay, 10, 0, timeZone = utc)

    private fun makeCourse(
        id: String,
        code: String,
        title: String
    ) = Course(
        id = id,
        termId = "term-1",
        code = code,
        title = title,
        instructor = "Dr. Test",
        instructorEmail = "test@ucmo.edu",
        credits = 3,
        currentGradePercent = 92.0,
        letterGrade = "A-",
        defaultColorToken = CourseColorToken.COBALT,
        defaultFavorite = true,
        gradingPolicyNote = "Standard",
        classStatsPermitted = true,
        classStats = null
    )

    private fun makeTask(
        id: String,
        title: String,
        dueAtMillis: Long,
        courseId: String? = "c-1",
        courseCode: String? = "CS 4120",
        status: BrightspaceSubmissionStatus = BrightspaceSubmissionStatus.NONE,
        isPersonal: Boolean = false
    ) = AcademicTask(
        id = id,
        courseId = courseId,
        courseCode = courseCode,
        title = title,
        description = "Test description for $title",
        kind = if (isPersonal) TaskKind.PERSONAL else TaskKind.ASSIGNMENT,
        dueAtMillis = dueAtMillis,
        pointsPossible = if (isPersonal) null else 100.0,
        brightspaceStatus = status,
        submittedAtMillis = null,
        isPersonal = isPersonal,
        createdAtMillis = baseNow - 86_400_000L
    )

    private fun makeSnapshot(
        courses: List<Course> = listOf(
            makeCourse("c-1", "CS 4120", "Operating Systems"),
            makeCourse("c-2", "CS 4300", "Database Systems"),
            makeCourse("c-3", "MATH 2410", "Discrete Mathematics")
        ),
        tasks: List<AcademicTask> = emptyList()
    ) = AcademicSnapshot(
        institution = InstitutionConfig.UCM,
        terms = listOf(Term("term-1", "Fall 2026", isCurrent = true, isArchived = false)),
        courses = courses,
        classSessions = emptyList(),
        announcements = emptyList(),
        modules = emptyList(),
        tasks = tasks,
        gradeWeights = emptyList(),
        gradeItems = emptyList(),
        externalEvents = emptyList(),
        notifications = emptyList(),
        moreTools = emptyList()
    )

    private fun makeStateHolder(
        snapshot: AcademicSnapshot = makeSnapshot(),
        persisted: PersistedAppState = PersistedAppState()
    ): NikuStateHolder {
        val store = InMemoryPersistenceStore()
        store.writeString(PersistedStateCodec.STORAGE_KEY, PersistedStateCodec.encode(persisted))
        val provider = object : AcademicDataProvider {
            override fun loadSnapshot(nowMillis: Long): AcademicSnapshot = snapshot
        }
        return NikuStateHolder(
            dataProvider = provider,
            persistenceStore = store,
            clock = FixedClock(baseNow),
            timeZone = utc,
            coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )
    }

    @Test
    fun dueTodayCountAndItemsRespectCompletionRules() {
        val engine = SystemActionEngine()
        val dueTodayOpen = makeTask("t1", "OS Lab 4", DateMath.atTimeMillis(baseDay, 23, 59, timeZone = utc))
        val dueTodayManualDone = makeTask("t2", "Manual Done", DateMath.atTimeMillis(baseDay, 18, 0, timeZone = utc))
        val dueTodaySubmitted = makeTask(
            "t3",
            "Submitted Quiz",
            DateMath.atTimeMillis(baseDay, 15, 0, timeZone = utc),
            status = BrightspaceSubmissionStatus.SUBMITTED
        )
        val personalToday = makeTask(
            "p1",
            "Buy Textbook",
            DateMath.atTimeMillis(baseDay, 17, 0, timeZone = utc),
            courseId = null,
            courseCode = null,
            isPersonal = true
        )
        val dueTomorrow = makeTask(
            "t4",
            "Tomorrow HW",
            DateMath.atTimeMillis(DateMath.addDays(baseDay, 1, utc), 12, 0, timeZone = utc)
        )

        val snapshot = makeSnapshot(tasks = listOf(dueTodayOpen, dueTodayManualDone, dueTodaySubmitted, dueTomorrow))
        val persisted = PersistedAppState(
            personalTasks = listOf(personalToday),
            manualCompletedTaskIds = setOf("t2")
        )

        val outcome = engine.queryDueToday(snapshot, persisted, baseNow, utc)
        assertTrue(outcome is SystemActionOutcome.TaskListResult)
        val res = outcome as SystemActionOutcome.TaskListResult
        assertEquals(2, res.count)
        assertEquals(listOf("p1", "t1"), res.items.map { it.id })
    }

    @Test
    fun dueTomorrowCountAndItemsUseFakeClockTimezone() {
        val engine = SystemActionEngine()
        val tomorrow = DateMath.addDays(baseDay, 1, utc)
        val dueTomorrow = makeTask("t-tmr", "DB Project", DateMath.atTimeMillis(tomorrow, 23, 59, timeZone = utc))
        val dueToday = makeTask("t-today", "Today Task", DateMath.atTimeMillis(baseDay, 20, 0, timeZone = utc))

        val snapshot = makeSnapshot(tasks = listOf(dueToday, dueTomorrow))
        val outcome = engine.queryDueTomorrow(snapshot, PersistedAppState(), baseNow, utc)
        val res = outcome as SystemActionOutcome.TaskListResult
        assertEquals(1, res.count)
        assertEquals("t-tmr", res.items.single().id)
    }

    @Test
    fun nextDeadlineReturnsEarliestUnfinishedOrAllCaughtUp() {
        val engine = SystemActionEngine()
        val pastOverdue = makeTask("t-past", "Overdue", baseNow - 3_600_000L)
        val doneNext = makeTask("t-done", "Done Next", baseNow + 3_600_000L, status = BrightspaceSubmissionStatus.GRADED)
        val futureEarliest = makeTask("t-next", "Earliest Future", baseNow + 7_200_000L)
        val futureLater = makeTask("t-later", "Later Future", baseNow + 14_400_000L)

        val snapshot = makeSnapshot(tasks = listOf(pastOverdue, doneNext, futureLater, futureEarliest))
        val res = engine.queryNextDeadline(snapshot, PersistedAppState(), baseNow) as SystemActionOutcome.NextDeadlineResult
        assertEquals("t-next", res.item?.id)

        val emptyRes = engine.queryNextDeadline(makeSnapshot(tasks = listOf(doneNext)), PersistedAppState(), baseNow)
            as SystemActionOutcome.NextDeadlineResult
        assertNull(emptyRes.item)
        assertEquals("All caught up.", emptyRes.summaryText)
    }

    @Test
    fun overdueAssignmentsExcludesCompletedAndFuture() {
        val engine = SystemActionEngine()
        val overdueOpen = makeTask("t-ov1", "Overdue Lab", baseNow - 7_200_000L)
        val overdueDone = makeTask("t-ov2", "Overdue Done", baseNow - 3_600_000L)
        val futureTask = makeTask("t-fut", "Future Task", baseNow + 3_600_000L)

        val snapshot = makeSnapshot(tasks = listOf(overdueOpen, overdueDone, futureTask))
        val persisted = PersistedAppState(manualCompletedTaskIds = setOf("t-ov2"))
        val res = engine.queryOverdueAssignments(snapshot, persisted, baseNow) as SystemActionOutcome.TaskListResult
        assertEquals(1, res.count)
        assertEquals("t-ov1", res.items.single().id)
    }

    @Test
    fun openCourseExactCodeAndNameMatch() {
        val engine = SystemActionEngine()
        val snapshot = makeSnapshot()
        val persisted = PersistedAppState()

        val byCode = engine.openCourse("cs4120", snapshot, persisted) as SystemActionOutcome.Navigate
        assertEquals("niku://course/c-1", byCode.deepLinkUri)

        val byTitle = engine.openCourse("Database Systems", snapshot, persisted) as SystemActionOutcome.Navigate
        assertEquals("niku://course/c-2", byTitle.deepLinkUri)
    }

    @Test
    fun openCourseAmbiguousDisambiguationAndEmptyUnavailable() {
        val engine = SystemActionEngine()
        val snapshot = makeSnapshot()
        val persisted = PersistedAppState()

        val empty = engine.openCourse("   ", snapshot, persisted)
        assertTrue(empty is SystemActionOutcome.NeedsInput)

        val missing = engine.openCourse("BIO 9999", snapshot, persisted)
        assertTrue(missing is SystemActionOutcome.Unavailable)

        val ambiguous = engine.openCourse("CS 4", snapshot, persisted) as SystemActionOutcome.DisambiguateCourses
        assertEquals(listOf("c-1", "c-2"), ambiguous.candidates.map { it.id })
    }

    @Test
    fun searchNikuDeepLinkWithAndWithoutQuery() {
        val engine = SystemActionEngine()
        val persisted = PersistedAppState()

        val blank = engine.searchNiku("  ", persisted) as SystemActionOutcome.Navigate
        assertEquals("niku://search", blank.deepLinkUri)
        assertEquals(SystemShortcutRoute.Search(null), SystemShortcutDeepLink.parse(blank.deepLinkUri))

        val withQuery = engine.searchNiku("syllabus midterm", persisted) as SystemActionOutcome.Navigate
        assertEquals("niku://search?q=syllabus%20midterm", withQuery.deepLinkUri)
        assertEquals(SystemShortcutRoute.Search("syllabus midterm"), SystemShortcutDeepLink.parse(withQuery.deepLinkUri))
    }

    @Test
    fun addPersonalTaskDefaultsTomorrow5PMAndValidatesTitle() {
        val engine = SystemActionEngine()
        val persisted = PersistedAppState()

        val blank = engine.preparePersonalTask("   ", null, null, persisted, baseNow, utc)
        assertTrue(blank is PreparePersonalTaskOutcome.NeedsInput)

        val prepared = engine.preparePersonalTask("Review notes", "Ch 3", null, persisted, baseNow, utc)
            as PreparePersonalTaskOutcome.PendingConfirmation
        val expectedDue = DateMath.atTimeMillis(DateMath.addDays(baseDay, 1, utc), 17, 0, timeZone = utc)
        assertEquals("Review notes", prepared.request.title)
        assertEquals("Ch 3", prepared.request.description)
        assertEquals(expectedDue, prepared.request.dueAtMillis)
    }

    @Test
    fun addPersonalTaskConfirmationCancelAndIdempotency() {
        val engine = SystemActionEngine()
        val holder = makeStateHolder()
        val prepared = engine.preparePersonalTask(
            title = "Submit Ethics Form",
            description = "Before 5pm",
            dueAtMillis = null,
            persisted = holder.persisted,
            nowMillis = baseNow,
            timeZone = utc,
            idempotencyToken = "tok-1"
        ) as PreparePersonalTaskOutcome.PendingConfirmation

        val cancelled = engine.confirmPersonalTask(
            request = prepared.request,
            idempotencyToken = prepared.idempotencyToken,
            confirmed = false,
            persisted = holder.persisted
        ) { title, desc, due -> holder.createPersonalTask(title, desc, due)!! }
        assertTrue(cancelled is ConfirmPersonalTaskOutcome.Cancelled)
        assertTrue(holder.persisted.personalTasks.isEmpty())

        val created = engine.confirmPersonalTask(
            request = prepared.request,
            idempotencyToken = prepared.idempotencyToken,
            confirmed = true,
            persisted = holder.persisted
        ) { title, desc, due -> holder.createPersonalTask(title, desc, due)!! }
        assertTrue(created is ConfirmPersonalTaskOutcome.Created)
        assertEquals(1, holder.persisted.personalTasks.size)

        val duplicate = engine.confirmPersonalTask(
            request = prepared.request,
            idempotencyToken = prepared.idempotencyToken,
            confirmed = true,
            persisted = holder.persisted
        ) { title, desc, due -> holder.createPersonalTask(title, desc, due)!! }
        assertTrue(duplicate is ConfirmPersonalTaskOutcome.DuplicateIgnored)
        assertEquals(1, holder.persisted.personalTasks.size)
    }

    @Test
    fun unreadUpdatesCountReflectsReadState() {
        val engine = SystemActionEngine()
        val persisted = PersistedAppState()

        val zero = engine.queryUnreadUpdatesCount(0, persisted) as SystemActionOutcome.UnreadUpdatesResult
        assertEquals(0, zero.unreadCount)
        assertEquals("No unread academic updates.", zero.summaryText)

        val three = engine.queryUnreadUpdatesCount(3, persisted) as SystemActionOutcome.UnreadUpdatesResult
        assertEquals(3, three.unreadCount)
        assertEquals("3 unread academic updates.", three.summaryText)
    }

    @Test
    fun forbiddenActionsNeverSupportedOrExecuted() {
        val engine = SystemActionEngine()
        for (kind in ForbiddenSystemActionKind.entries) {
            val outcome = engine.executeForbiddenAction(kind)
            assertTrue(outcome.reason.isNotBlank())
        }
    }

    @Test
    fun lockScreenPrivacyRedactsSensitiveDetailsWhenLocked() {
        val engine = SystemActionEngine()
        val secretTask = makeTask("t-sec", "Confidential Exam Prep", DateMath.atTimeMillis(baseDay, 18, 0, timeZone = utc))
        val snapshot = makeSnapshot(tasks = listOf(secretTask))
        val persisted = PersistedAppState(
            notificationSettings = NotificationSettings(hideSensitiveLockScreenDetails = true)
        )

        val dueToday = engine.queryDueToday(snapshot, persisted, baseNow, utc, isDeviceLocked = true)
            as SystemActionOutcome.TaskListResult
        assertTrue(dueToday.isPrivacyRedacted)
        assertEquals(1, dueToday.count)
        assertTrue(dueToday.items.isEmpty())
        assertFalse(dueToday.summaryText.contains("Confidential Exam Prep"))

        val openCourse = engine.openCourse("CS 4120", snapshot, persisted, isDeviceLocked = true)
        assertTrue(openCourse is SystemActionOutcome.RequiresAuthentication)

        val prepare = engine.preparePersonalTask("Secret", null, null, persisted, baseNow, utc, isDeviceLocked = true)
        assertTrue(prepare is PreparePersonalTaskOutcome.RequiresAuthentication)
    }

    @Test
    fun settingsDisabledBlocksAllHandlersEvenSavedShortcuts() {
        val engine = SystemActionEngine()
        val snapshot = makeSnapshot()
        val disabledPersisted = PersistedAppState(systemShortcutsEnabled = false)

        assertTrue(engine.queryDueToday(snapshot, disabledPersisted, baseNow, utc) is SystemActionOutcome.Disabled)
        assertTrue(engine.queryDueTomorrow(snapshot, disabledPersisted, baseNow, utc) is SystemActionOutcome.Disabled)
        assertTrue(engine.queryNextDeadline(snapshot, disabledPersisted, baseNow) is SystemActionOutcome.Disabled)
        assertTrue(engine.queryOverdueAssignments(snapshot, disabledPersisted, baseNow) is SystemActionOutcome.Disabled)
        assertTrue(engine.openCourse("CS 4120", snapshot, disabledPersisted) is SystemActionOutcome.Disabled)
        assertTrue(engine.searchNiku("exam", disabledPersisted) is SystemActionOutcome.Disabled)
        assertTrue(engine.queryUnreadUpdatesCount(2, disabledPersisted) is SystemActionOutcome.Disabled)
        assertTrue(
            engine.preparePersonalTask("Task", null, null, disabledPersisted, baseNow, utc)
                is PreparePersonalTaskOutcome.Disabled
        )

        val holder = makeStateHolder(snapshot = snapshot, persisted = disabledPersisted)
        assertFalse(holder.handleSystemShortcutUri("niku://planner"))
        assertEquals("System Shortcuts are disabled in Settings.", holder.statusBannerMessage)
    }

    @Test
    fun settingsPersistenceBackwardCompatibleMigration() {
        val legacyJson = """{"spotlightIndexingEnabled":false}"""
        val decodedLegacy = PersistedStateCodec.decode(legacyJson)
        assertFalse(decodedLegacy.spotlightIndexingEnabled)
        assertTrue(decodedLegacy.systemShortcutsEnabled)

        val disabled = decodedLegacy.copy(systemShortcutsEnabled = false)
        val roundTrip = PersistedStateCodec.decode(PersistedStateCodec.encode(disabled))
        assertFalse(roundTrip.systemShortcutsEnabled)
    }

    @Test
    fun deepLinkColdWarmLaunchAndSafeguards() {
        val holder = makeStateHolder()
        holder.saveDiscussionDraft("topic-1", "Unsaved draft reply")

        // Warm launch to search with query flushes drafts and opens Search
        assertTrue(holder.handleSystemShortcutUri("niku://search?q=midterm"))
        assertTrue(holder.searchSession.isOpen)
        assertEquals("midterm", holder.searchSession.query)
        assertEquals("Unsaved draft reply", holder.persisted.discussionDrafts["topic-1"])

        // New task route opens Planner + New Task sheet
        assertTrue(holder.handleSystemShortcutUri("niku://new-task"))
        assertEquals(AppTab.PLANNER, holder.selectedTab)
        assertTrue(holder.showAddPersonalTaskSheet)

        // Updates route
        assertTrue(holder.handleSystemShortcutUri("niku://updates"))
        assertEquals(AppTab.UPDATES, holder.selectedTab)
        assertFalse(holder.showAddPersonalTaskSheet)

        // Active lockdown quiz blocks external shortcut navigation
        holder.viewerManager.open(
            ViewerItem(
                id = "quiz-1",
                title = "Midterm Quiz",
                subtitle = "CS 4120",
                kind = ViewerKind.WEB,
                courseColorToken = CourseColorToken.COBALT,
                sourceReference = "https://ucmo.edu/quiz/1",
                requiresLockDownBrowser = true
            )
        )
        assertNotNull(holder.viewerManager.activeViewer)
        assertFalse(holder.handleSystemShortcutUri("niku://planner"))
        assertEquals(AppTab.UPDATES, holder.selectedTab)
    }
}
