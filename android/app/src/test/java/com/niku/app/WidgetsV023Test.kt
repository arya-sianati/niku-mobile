package com.niku.app

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import com.niku.app.data.AcademicSnapshot
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.data.PersistedStateCodec
import com.niku.app.model.AcademicNotification
import com.niku.app.model.AcademicTask
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.DeepLinkTarget
import com.niku.app.model.InstitutionConfig
import com.niku.app.model.NotificationCategory
import com.niku.app.model.NotificationSettings
import com.niku.app.model.PersistedAppState
import com.niku.app.model.TaskKind
import com.niku.app.model.TaskSubmissionRecord
import com.niku.app.model.Term
import com.niku.app.state.NikuStateHolder
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import com.niku.app.util.FixedClock
import com.niku.app.widgets.BaseNikuWidgetProvider
import com.niku.app.widgets.NikuWidgetRefreshReceiver
import com.niku.app.widgets.NikuWidgetRemoteViewsService
import com.niku.app.widgets.WidgetConfig
import com.niku.app.widgets.WidgetDeepLinkRouter
import com.niku.app.widgets.WidgetDeepLinkTarget
import com.niku.app.widgets.WidgetEmptyState
import com.niku.app.widgets.WidgetFormatting
import com.niku.app.widgets.WidgetKind
import com.niku.app.widgets.WidgetPrivacySettings
import com.niku.app.widgets.WidgetRouteValidationResult
import com.niku.app.widgets.WidgetSnapshot
import com.niku.app.widgets.WidgetSnapshotBuilder
import com.niku.app.widgets.WidgetSnapshotCodec
import com.niku.app.widgets.WidgetSyncCoordinator
import com.niku.app.widgets.WidgetViewStateProjector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class WidgetsV023Test {

    private val utc = TimeZone.getTimeZone("UTC")
    private val baseDay = DayKey(2026, 11, 25)
    private val baseNow = DateMath.atTimeMillis(baseDay, 10, 0, timeZone = utc)

    private fun makeCourse(
        id: String,
        code: String,
        grade: Double = 92.5,
        letter: String = "A-",
        classStatsPermitted: Boolean = true
    ) = Course(
        id = id,
        termId = "term-1",
        code = code,
        title = "Course $code",
        instructor = "Dr. Test",
        instructorEmail = "test@ucmo.edu",
        credits = 3,
        currentGradePercent = grade,
        letterGrade = letter,
        defaultColorToken = CourseColorToken.COBALT,
        defaultFavorite = true,
        gradingPolicyNote = "Standard",
        classStatsPermitted = classStatsPermitted,
        classStats = null
    )

    private fun makeTask(
        id: String,
        courseId: String,
        title: String,
        dueAtMillis: Long,
        status: BrightspaceSubmissionStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
        isPersonal: Boolean = false,
        submittedAtMillis: Long? = null
    ) = AcademicTask(
        id = id,
        courseId = courseId,
        courseCode = if (isPersonal) null else courseId.uppercase(),
        title = title,
        description = "",
        kind = if (isPersonal) TaskKind.PERSONAL else TaskKind.ASSIGNMENT,
        dueAtMillis = dueAtMillis,
        brightspaceStatus = status,
        submittedAtMillis = submittedAtMillis,
        isPersonal = isPersonal
    )

    private fun makeNotification(
        id: String,
        courseId: String,
        courseCode: String,
        title: String,
        message: String,
        createdAtMillis: Long = baseNow
    ) = AcademicNotification(
        id = id,
        courseId = courseId,
        courseCode = courseCode,
        title = title,
        message = message,
        category = NotificationCategory.GRADE,
        isImportant = true,
        createdAtMillis = createdAtMillis,
        contentKey = "ck-$id",
        deepLinkTarget = DeepLinkTarget.CourseGrades(courseId)
    )

    private fun baseSnapshot(
        courses: List<Course> = listOf(makeCourse("c1", "CS 4120"), makeCourse("c2", "CS 4300")),
        tasks: List<AcademicTask> = emptyList(),
        notifications: List<AcademicNotification> = emptyList()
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
        notifications = notifications,
        moreTools = emptyList()
    )

    @Test
    fun widgetSnapshot_codecRoundTrip_andVersionValidation() {
        val repo = DemoAcademicRepository(timeZone = utc)
        val snapshot = WidgetSnapshotBuilder.build(
            snapshot = repo.loadSnapshot(baseNow),
            persisted = PersistedAppState(),
            nowMillis = baseNow,
            timeZone = utc
        )
        val json = WidgetSnapshotCodec.encode(snapshot)
        val decoded = WidgetSnapshotCodec.decode(json)
        assertNotNull(decoded)
        assertEquals(snapshot.version, decoded!!.version)
        assertEquals(snapshot.dayKey, decoded.dayKey)
        assertEquals(snapshot.dailySummary, decoded.dailySummary)
        assertEquals(snapshot.courses.size, decoded.courses.size)
        assertEquals(snapshot.nextDeadline?.id, decoded.nextDeadline?.id)

        val wrongVersionJson = json.replace("\"version\":1", "\"version\":99")
        assertNull(WidgetSnapshotCodec.decode(wrongVersionJson))
        assertNull(WidgetSnapshotCodec.decode("not valid json"))
    }

    @Test
    fun widgetSnapshot_completionRule_manualOrSubmitted_excludesFromUnfinished() {
        val t1 = makeTask("t1", "c1", "Manual Done", baseNow + 3_600_000L)
        val t2 = makeTask("t2", "c1", "Submitted Done", baseNow + 7_200_000L)
        val t3 = makeTask("t3", "c1", "Still Open", baseNow + 10_800_000L)
        val persisted = PersistedAppState(
            manualCompletedTaskIds = setOf("t1"),
            taskSubmissions = mapOf(
                "t2" to TaskSubmissionRecord(
                    taskId = "t2",
                    draftText = "",
                    submittedText = "Done",
                    attachmentName = null,
                    status = BrightspaceSubmissionStatus.SUBMITTED,
                    updatedAtMillis = baseNow
                )
            )
        )
        val ws = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(tasks = listOf(t1, t2, t3)),
            persisted = persisted,
            nowMillis = baseNow,
            timeZone = utc
        )
        assertEquals("t3", ws.nextDeadline?.id)
        assertEquals(1, ws.dailySummary.dueTodayCount)
    }

    @Test
    fun widgetSnapshot_dailySummary_countsOverdueTodayWeekAndCompletedToday() {
        val overdue = makeTask("t-od", "c1", "Overdue", baseNow - 24L * 3_600_000L)
        val today = makeTask("t-td", "c1", "Today", baseNow + 3_600_000L)
        val week = makeTask("t-wk", "c1", "Next Week", DateMath.atTimeMillis(DateMath.addDays(baseDay, 3, utc), 12, 0, timeZone = utc))
        val later = makeTask("t-lt", "c1", "Far Future", DateMath.atTimeMillis(DateMath.addDays(baseDay, 15, utc), 12, 0, timeZone = utc))
        val doneToday = makeTask(
            "t-done",
            "c1",
            "Done Today",
            baseNow + 1_800_000L,
            status = BrightspaceSubmissionStatus.SUBMITTED,
            submittedAtMillis = baseNow - 600_000L
        )

        val ws = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(tasks = listOf(overdue, today, week, later, doneToday)),
            persisted = PersistedAppState(),
            nowMillis = baseNow,
            timeZone = utc
        )
        assertEquals(1, ws.dailySummary.overdueCount)
        assertEquals(1, ws.dailySummary.dueTodayCount)
        assertEquals(1, ws.dailySummary.dueThisWeekCount)
        assertEquals(1, ws.dailySummary.completedTodayCount)
    }

    @Test
    fun widgetSnapshot_nextDeadline_selectsNearestAndCountsExactSameDueTimestamp() {
        val dueA = baseNow + 3_600_000L
        val dueB = baseNow + 7_200_000L
        val t1 = makeTask("t1", "c1", "First", dueA)
        val t2 = makeTask("t2", "c2", "Second Same Time", dueA)
        val t3 = makeTask("t3", "c1", "Third Same Time", dueA)
        val t4 = makeTask("t4", "c1", "Later", dueB)

        val ws = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(tasks = listOf(t4, t2, t1, t3)),
            persisted = PersistedAppState(),
            nowMillis = baseNow,
            timeZone = utc
        )
        val viewState = WidgetViewStateProjector.projectNextDeadline(
            snapshot = ws,
            config = WidgetConfig(1, WidgetKind.NEXT_DEADLINE),
            nowMillis = baseNow,
            timeZone = utc
        )
        assertEquals("t1", viewState.deadline?.id)
        assertEquals(2, viewState.exactSameDueCount)
    }

    @Test
    fun widgetSnapshot_upcomingDeadlines_hidesCompletedByDefault_andShowsWhenConfigured() {
        val t1 = makeTask("t1", "c1", "Completed Task", baseNow + 3_600_000L, status = BrightspaceSubmissionStatus.SUBMITTED)
        val t2 = makeTask("t2", "c1", "Open Task", baseNow + 7_200_000L)

        val ws = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(tasks = listOf(t1, t2)),
            persisted = PersistedAppState(),
            nowMillis = baseNow,
            timeZone = utc
        )

        val defaultView = WidgetViewStateProjector.projectUpcomingDeadlines(
            snapshot = ws,
            config = WidgetConfig(1, WidgetKind.UPCOMING_DEADLINES, includeCompleted = false),
            nowMillis = baseNow
        )
        assertEquals(listOf("t2"), defaultView.items.map { it.id })

        val includeView = WidgetViewStateProjector.projectUpcomingDeadlines(
            snapshot = ws,
            config = WidgetConfig(1, WidgetKind.UPCOMING_DEADLINES, includeCompleted = true),
            nowMillis = baseNow
        )
        assertEquals(listOf("t1", "t2"), includeView.items.map { it.id })
    }

    @Test
    fun widgetSnapshot_courseFilter_scopesSummaryDeadlinesAndUpdates() {
        val t1 = makeTask("t1", "c1", "C1 Task", baseNow + 3_600_000L)
        val t2 = makeTask("t2", "c2", "C2 Task", baseNow + 7_200_000L)
        val n1 = makeNotification("n1", "c1", "CS 4120", "C1 Update", "Detail 1")
        val n2 = makeNotification("n2", "c2", "CS 4300", "C2 Update", "Detail 2")

        val ws = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(tasks = listOf(t1, t2), notifications = listOf(n1, n2)),
            persisted = PersistedAppState(),
            nowMillis = baseNow,
            timeZone = utc
        )

        val summaryC1 = WidgetViewStateProjector.projectDailySummary(
            ws,
            WidgetConfig(1, WidgetKind.DAILY_SUMMARY, courseId = "c1"),
            baseNow,
            utc
        )
        assertEquals(1, summaryC1.dueTodayCount)
        assertEquals("CS 4120", summaryC1.filterCourseCode)

        val deadlinesC2 = WidgetViewStateProjector.projectUpcomingDeadlines(
            ws,
            WidgetConfig(2, WidgetKind.UPCOMING_DEADLINES, courseId = "c2"),
            baseNow
        )
        assertEquals(listOf("t2"), deadlinesC2.items.map { it.id })

        val updatesC1 = WidgetViewStateProjector.projectUpdates(
            ws,
            WidgetConfig(3, WidgetKind.UPDATES, courseId = "c1"),
            baseNow
        )
        assertEquals(listOf("n1"), updatesC1.items.map { it.id })
    }

    @Test
    fun widgetSnapshot_individualCourse_requiresValidCourse_andHandlesUnavailableCourse() {
        val ws = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(),
            persisted = PersistedAppState(),
            nowMillis = baseNow,
            timeZone = utc
        )

        val unconfigured = WidgetViewStateProjector.projectIndividualCourse(
            ws,
            WidgetConfig(1, WidgetKind.INDIVIDUAL_COURSE, courseId = null),
            baseNow
        )
        assertEquals(WidgetEmptyState.UNAVAILABLE_SELECTED_COURSE, unconfigured.emptyState)

        val missing = WidgetViewStateProjector.projectIndividualCourse(
            ws,
            WidgetConfig(2, WidgetKind.INDIVIDUAL_COURSE, courseId = "does-not-exist"),
            baseNow
        )
        assertEquals(WidgetEmptyState.UNAVAILABLE_SELECTED_COURSE, missing.emptyState)

        val valid = WidgetViewStateProjector.projectIndividualCourse(
            ws,
            WidgetConfig(3, WidgetKind.INDIVIDUAL_COURSE, courseId = "c1"),
            baseNow
        )
        assertNull(valid.emptyState)
        assertEquals("c1", valid.course?.id)
        assertEquals("92.5% (A-)", valid.gradeDisplayText)
    }

    @Test
    fun widgetSnapshot_gradePrivacy_respectsRestrictedAndNullGrades() {
        val restrictedCourse = makeCourse("c-res", "CS 4990", classStatsPermitted = false)
        val ws = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(courses = listOf(restrictedCourse)),
            persisted = PersistedAppState(),
            nowMillis = baseNow,
            timeZone = utc
        )

        val restrictedView = WidgetViewStateProjector.projectIndividualCourse(
            ws,
            WidgetConfig(1, WidgetKind.INDIVIDUAL_COURSE, courseId = "c-res"),
            baseNow
        )
        assertNull(restrictedView.gradeDisplayText)
        assertEquals(WidgetEmptyState.NO_AVAILABLE_GRADE, restrictedView.gradeEmptyState)

        val nullGradeWs = ws.copy(
            courses = ws.courses.map { it.copy(isGradeRestricted = false, publishedGradePercent = null) }
        )
        val nullGradeView = WidgetViewStateProjector.projectIndividualCourse(
            nullGradeWs,
            WidgetConfig(2, WidgetKind.INDIVIDUAL_COURSE, courseId = "c-res"),
            baseNow
        )
        assertNull(nullGradeView.gradeDisplayText)
        assertEquals(WidgetEmptyState.NO_AVAILABLE_GRADE, nullGradeView.gradeEmptyState)
    }

    @Test
    fun widgetSnapshot_lockScreenPrivacy_redactsSensitiveGradesAndUpdateDetails() {
        val n1 = makeNotification("n1", "c1", "CS 4120", "Midterm Grade: 96%", "You scored 96/100")
        val ws = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(notifications = listOf(n1)),
            persisted = PersistedAppState(
                notificationSettings = NotificationSettings(hideSensitiveLockScreenDetails = true)
            ),
            nowMillis = baseNow,
            timeZone = utc
        )

        val lockCourse = WidgetViewStateProjector.projectIndividualCourse(
            ws,
            WidgetConfig(1, WidgetKind.INDIVIDUAL_COURSE, courseId = "c1"),
            baseNow,
            isLockScreen = true
        )
        assertNull(lockCourse.gradeDisplayText)
        assertEquals(WidgetEmptyState.NO_AVAILABLE_GRADE, lockCourse.gradeEmptyState)

        val lockUpdates = WidgetViewStateProjector.projectUpdates(
            ws,
            WidgetConfig(2, WidgetKind.UPDATES),
            baseNow,
            isLockScreen = true
        )
        assertTrue(lockUpdates.isRedacted)
        assertEquals("CS 4120 Update", lockUpdates.items.first().title)
        assertFalse(lockUpdates.items.first().message.contains("96/100"))
    }

    @Test
    fun widgetSnapshot_emptyStates_allCaughtUp_noDeadlines_noUpdates_noCourses() {
        val emptyWs = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(courses = emptyList(), tasks = emptyList(), notifications = emptyList()),
            persisted = PersistedAppState(),
            nowMillis = baseNow,
            timeZone = utc
        )

        assertEquals(
            WidgetEmptyState.ALL_CAUGHT_UP,
            WidgetViewStateProjector.projectDailySummary(emptyWs, WidgetConfig(1, WidgetKind.DAILY_SUMMARY), baseNow, utc).emptyState
        )
        assertEquals(
            WidgetEmptyState.NO_UPCOMING_DEADLINES,
            WidgetViewStateProjector.projectNextDeadline(emptyWs, WidgetConfig(2, WidgetKind.NEXT_DEADLINE), baseNow, utc).emptyState
        )
        assertEquals(
            WidgetEmptyState.NO_UNREAD_UPDATES,
            WidgetViewStateProjector.projectUpdates(emptyWs, WidgetConfig(3, WidgetKind.UPDATES), baseNow).emptyState
        )
        assertEquals(
            WidgetEmptyState.NO_AVAILABLE_COURSES,
            WidgetViewStateProjector.projectIndividualCourse(emptyWs, WidgetConfig(4, WidgetKind.INDIVIDUAL_COURSE, courseId = "c1"), baseNow).emptyState
        )
    }

    @Test
    fun widgetSnapshot_staleOrMissingSnapshot_returnsMissingOrOutdatedState() {
        assertEquals(
            WidgetEmptyState.MISSING_OR_OUTDATED_SNAPSHOT,
            WidgetViewStateProjector.projectDailySummary(null, WidgetConfig(1, WidgetKind.DAILY_SUMMARY), baseNow, utc).emptyState
        )

        val staleWs = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(),
            persisted = PersistedAppState(),
            nowMillis = baseNow - WidgetSnapshot.DEFAULT_MAX_STALE_MILLIS - 10_000L,
            timeZone = utc
        )
        assertEquals(
            WidgetEmptyState.MISSING_OR_OUTDATED_SNAPSHOT,
            WidgetViewStateProjector.projectNextDeadline(staleWs, WidgetConfig(2, WidgetKind.NEXT_DEADLINE), baseNow, utc).emptyState
        )
        assertEquals(
            WidgetEmptyState.MISSING_OR_OUTDATED_SNAPSHOT,
            WidgetViewStateProjector.projectUpcomingDeadlines(staleWs, WidgetConfig(3, WidgetKind.UPCOMING_DEADLINES), baseNow).emptyState
        )
        assertEquals(
            WidgetEmptyState.MISSING_OR_OUTDATED_SNAPSHOT,
            WidgetViewStateProjector.projectIndividualCourse(staleWs, WidgetConfig(4, WidgetKind.INDIVIDUAL_COURSE, courseId = "c1"), baseNow).emptyState
        )
        assertEquals(
            WidgetEmptyState.MISSING_OR_OUTDATED_SNAPSHOT,
            WidgetViewStateProjector.projectUpdates(staleWs, WidgetConfig(5, WidgetKind.UPDATES), baseNow).emptyState
        )
    }

    @Test
    fun widgetSnapshot_timezoneAndMidnightRollover_recomputesDayKeyAndCounts() {
        val chicago = TimeZone.getTimeZone("America/Chicago")
        // 2026-11-25 23:30 America/Chicago (still Nov 25 in Chicago, already Nov 26 in UTC)
        val lateNight = DateMath.atTimeMillis(DayKey(2026, 11, 25), 23, 30, timeZone = chicago)
        val dueNov26Morning = DateMath.atTimeMillis(DayKey(2026, 11, 26), 9, 0, timeZone = chicago)
        val task = makeTask("t1", "c1", "Morning Due", dueNov26Morning)

        val beforeMidnight = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(tasks = listOf(task)),
            persisted = PersistedAppState(),
            nowMillis = lateNight,
            timeZone = chicago
        )
        assertEquals("2026-11-25", beforeMidnight.dayKey)
        assertEquals(0, beforeMidnight.dailySummary.dueTodayCount)
        assertEquals(1, beforeMidnight.dailySummary.dueThisWeekCount)

        val afterMidnight = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(tasks = listOf(task)),
            persisted = PersistedAppState(),
            nowMillis = lateNight + 60L * 60L * 1000L, // 00:30 Nov 26
            timeZone = chicago
        )
        assertEquals("2026-11-26", afterMidnight.dayKey)
        assertEquals(1, afterMidnight.dailySummary.dueTodayCount)
        assertEquals(0, afterMidnight.dailySummary.dueThisWeekCount)
    }

    @Test
    fun widgetDeepLink_routesAllFiveWidgets_andRejectsMissingOrRestrictedTargets() {
        val personal = makeTask("p1", "personal", "Buy Scantron", baseNow + 3_600_000L, isPersonal = true)
        val task = makeTask("t1", "c1", "Lab 4", baseNow + 3_600_000L)
        val snap = baseSnapshot(tasks = listOf(task))
        val persisted = PersistedAppState(personalTasks = listOf(personal))

        assertEquals(
            WidgetRouteValidationResult.Valid(WidgetDeepLinkTarget.Planner),
            WidgetDeepLinkRouter.resolve("niku://planner", snap, persisted)
        )
        assertEquals(
            WidgetRouteValidationResult.Valid(WidgetDeepLinkTarget.Updates),
            WidgetDeepLinkRouter.resolve("niku://updates", snap, persisted)
        )
        assertEquals(
            WidgetRouteValidationResult.Valid(WidgetDeepLinkTarget.TaskDetail("t1")),
            WidgetDeepLinkRouter.resolve("niku://task/t1", snap, persisted)
        )
        assertEquals(
            WidgetRouteValidationResult.Valid(WidgetDeepLinkTarget.TaskDetail("p1")),
            WidgetDeepLinkRouter.resolve("niku://personal/p1", snap, persisted)
        )
        assertEquals(
            WidgetRouteValidationResult.Valid(WidgetDeepLinkTarget.CourseOverview("c1")),
            WidgetDeepLinkRouter.resolve("niku://course/c1", snap, persisted)
        )

        assertTrue(WidgetDeepLinkRouter.resolve("niku://task/missing", snap, persisted) is WidgetRouteValidationResult.Unavailable)
        assertTrue(WidgetDeepLinkRouter.resolve("niku://personal/deleted", snap, persisted) is WidgetRouteValidationResult.Unavailable)
        assertTrue(WidgetDeepLinkRouter.resolve("niku://course/missing", snap, persisted) is WidgetRouteValidationResult.Unavailable)
        assertTrue(WidgetDeepLinkRouter.resolve("https://bad.example.com", snap, persisted) is WidgetRouteValidationResult.Unavailable)
    }

    @Test
    fun widgetFormatting_urgentCountdown_vs_normalDateTime() {
        val overdue = WidgetFormatting.formatDueLabel(baseNow - 2L * 3_600_000L, baseNow, utc)
        assertEquals("Overdue 2h", overdue)

        val soon = WidgetFormatting.formatDueLabel(baseNow + (2L * 60L + 15L) * 60_000L, baseNow, utc)
        assertEquals("In 2h 15m", soon)

        val later = WidgetFormatting.formatDueLabel(
            DateMath.atTimeMillis(DayKey(2026, 11, 28), 23, 59, timeZone = utc),
            baseNow,
            utc
        )
        assertEquals("Nov 28, 11:59 PM", later)
    }

    @Test
    fun completedToday_countsOnlyCurrentDayTimestamps_andIgnoresLegacyOrYesterday() {
        val yesterday = baseNow - 24L * 3_600_000L
        val tManualToday = makeTask("t-mt", "c1", "Manual Today", baseNow + 3_600_000L)
        val tManualYesterday = makeTask("t-my", "c1", "Manual Yesterday Due Today", baseNow + 3_600_000L)
        val tManualLegacy = makeTask("t-ml", "c1", "Legacy Manual Due Today", baseNow + 3_600_000L)
        val tSubmittedToday = makeTask(
            "t-st",
            "c1",
            "Submitted Today",
            baseNow + 7_200_000L,
            status = BrightspaceSubmissionStatus.SUBMITTED,
            submittedAtMillis = baseNow - 1_800_000L
        )
        val tSubmittedYesterday = makeTask(
            "t-sy",
            "c1",
            "Submitted Yesterday",
            baseNow + 7_200_000L,
            status = BrightspaceSubmissionStatus.SUBMITTED,
            submittedAtMillis = yesterday
        )
        val tSubmittedMissingTs = makeTask(
            "t-sn",
            "c1",
            "Submitted Missing Timestamp",
            baseNow + 7_200_000L,
            status = BrightspaceSubmissionStatus.GRADED,
            submittedAtMillis = null
        )

        val persisted = PersistedAppState(
            manualCompletedTaskIds = setOf("t-mt", "t-my", "t-ml"),
            manualCompletedAtMs = mapOf(
                "t-mt" to baseNow - 60_000L,
                "t-my" to yesterday
                // t-ml intentionally omitted (legacy completion without timestamp)
            )
        )

        val ws = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(
                tasks = listOf(
                    tManualToday,
                    tManualYesterday,
                    tManualLegacy,
                    tSubmittedToday,
                    tSubmittedYesterday,
                    tSubmittedMissingTs
                )
            ),
            persisted = persisted,
            nowMillis = baseNow,
            timeZone = utc
        )

        assertEquals(2, ws.dailySummary.completedTodayCount)

        val courseScoped = WidgetViewStateProjector.projectDailySummary(
            snapshot = ws,
            config = WidgetConfig(1, WidgetKind.DAILY_SUMMARY, courseId = "c1"),
            nowMillis = baseNow,
            timeZone = utc
        )
        assertEquals(2, courseScoped.completedTodayCount)
    }

    @Test
    fun persistedStateCodec_roundTripsManualCompletedAtMs_andDecodesLegacyWithoutField() {
        val state = PersistedAppState(
            manualCompletedTaskIds = setOf("t1", "t2"),
            manualCompletedAtMs = mapOf("t1" to 1_700_000_000_000L)
        )
        val encoded = PersistedStateCodec.encode(state)
        val decoded = PersistedStateCodec.decode(encoded)
        assertEquals(mapOf("t1" to 1_700_000_000_000L), decoded.manualCompletedAtMs)

        val legacyJson = """{"manualCompletedTaskIds":["t1"]}"""
        val legacyDecoded = PersistedStateCodec.decode(legacyJson)
        assertEquals(setOf("t1"), legacyDecoded.manualCompletedTaskIds)
        assertTrue(legacyDecoded.manualCompletedAtMs.isEmpty())
    }

    @Test
    fun stateHolder_completionAndTodaySummary_trackTimestampsAndTriggerWidgetSync() {
        val clock = FixedClock(baseNow)
        val tToday = makeTask("t1", "c1", "Due Today", baseNow + 3_600_000L)
        val tTomorrow = makeTask("t2", "c1", "Due Tomorrow", baseNow + 24L * 3_600_000L)
        val repo = object : com.niku.app.data.AcademicDataProvider {
            override fun loadSnapshot(nowMillis: Long): AcademicSnapshot =
                baseSnapshot(tasks = listOf(tToday, tTomorrow))
        }
        var syncCount = 0
        val holder = NikuStateHolder(
            dataProvider = repo,
            persistenceStore = InMemoryPersistenceStore(),
            clock = clock,
            timeZone = utc,
            onWidgetSyncRequested = { _, _, _, _ -> syncCount++ }
        )

        holder.toggleManualTaskCompletion("t1")
        assertEquals(baseNow, holder.persisted.manualCompletedAtMs["t1"])
        assertEquals(1, holder.todaySummary().completedTodayCount)
        assertEquals(1, syncCount)

        // Advance to next day: t1 completed yesterday should no longer count as completed today
        clock.setNowMillis(baseNow + 24L * 3_600_000L)
        assertEquals(0, holder.todaySummary().completedTodayCount)

        // Complete t2 on the new day
        holder.setManualTaskCompletion("t2", true)
        assertEquals(1, holder.todaySummary().completedTodayCount)
        assertEquals(2, syncCount)

        // Unmark t2 removes timestamp
        holder.toggleManualTaskCompletion("t2")
        assertNull(holder.persisted.manualCompletedAtMs["t2"])
        assertEquals(0, holder.todaySummary().completedTodayCount)
        assertEquals(3, syncCount)

        // New academic data / update triggers widget sync
        val beforeUpdateSync = syncCount
        val newNotif = makeNotification("n-new", "c1", "CS 4120", "New Grade", "95%")
        holder.updateSnapshot(baseSnapshot(tasks = listOf(tToday, tTomorrow), notifications = listOf(newNotif)))
        assertTrue(syncCount > beforeUpdateSync)
    }

    @Test
    fun nextDeadline_moreBadgeLabel_formatsConsistentlyForSmallAndMedium() {
        assertNull(BaseNikuWidgetProvider.formatExactSameDueLabel(0))
        assertEquals("+1 more", BaseNikuWidgetProvider.formatExactSameDueLabel(1))
        assertEquals("+3 more", BaseNikuWidgetProvider.formatExactSameDueLabel(3))
    }

    @Test
    fun pendingIntentTemplateFlags_isMutableOnApi31Plus_andUpdateCurrentBefore() {
        val api31Flags = BaseNikuWidgetProvider.templatePendingIntentFlags(Build.VERSION_CODES.S)
        assertTrue((api31Flags and PendingIntent.FLAG_MUTABLE) != 0)
        assertTrue((api31Flags and PendingIntent.FLAG_UPDATE_CURRENT) != 0)
        assertEquals(0, api31Flags and PendingIntent.FLAG_IMMUTABLE)

        val api30Flags = BaseNikuWidgetProvider.templatePendingIntentFlags(Build.VERSION_CODES.R)
        assertEquals(0, api30Flags and PendingIntent.FLAG_MUTABLE)
        assertTrue((api30Flags and PendingIntent.FLAG_UPDATE_CURRENT) != 0)
        assertEquals("com.niku.app.widgets.EXTRA_FILL_IN_URI", NikuWidgetRemoteViewsService.EXTRA_FILL_IN_URI)
    }

    @Test
    fun widgetRefresh_boundaryAlarmAndReceiverActions_coverMidnightDeadlineAndSystemEvents() {
        val nextMidnight = DateMath.startOfDayMillis(DateMath.addDays(baseDay, 1, utc), utc)

        // Case 1: No deadline -> next midnight
        val noDeadlineWs = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(tasks = emptyList()),
            persisted = PersistedAppState(),
            nowMillis = baseNow,
            timeZone = utc
        )
        assertEquals(
            nextMidnight,
            WidgetSyncCoordinator.computeNextBoundaryRefreshAtMillis(noDeadlineWs, baseNow, utc)
        )

        // Case 2: Deadline in 3 hours (before midnight) -> deadline dueAtMillis
        val dueIn3h = baseNow + 3L * 3_600_000L
        val soonWs = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(tasks = listOf(makeTask("t-soon", "c1", "Soon", dueIn3h))),
            persisted = PersistedAppState(),
            nowMillis = baseNow,
            timeZone = utc
        )
        assertEquals(
            dueIn3h,
            WidgetSyncCoordinator.computeNextBoundaryRefreshAtMillis(soonWs, baseNow, utc)
        )

        // Case 3: Deadline in 28 hours -> dueAt - 24h (in 4 hours, before midnight)
        val dueIn28h = baseNow + 28L * 3_600_000L
        val urgentThreshold = dueIn28h - 24L * 3_600_000L
        val laterWs = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(tasks = listOf(makeTask("t-later", "c1", "Later", dueIn28h))),
            persisted = PersistedAppState(),
            nowMillis = baseNow,
            timeZone = utc
        )
        assertEquals(
            urgentThreshold,
            WidgetSyncCoordinator.computeNextBoundaryRefreshAtMillis(laterWs, baseNow, utc)
        )

        assertTrue(NikuWidgetRefreshReceiver.isHandledAction(Intent.ACTION_TIMEZONE_CHANGED))
        assertTrue(NikuWidgetRefreshReceiver.isHandledAction(Intent.ACTION_TIME_CHANGED))
        assertTrue(NikuWidgetRefreshReceiver.isHandledAction(Intent.ACTION_DATE_CHANGED))
        assertTrue(NikuWidgetRefreshReceiver.isHandledAction(Intent.ACTION_BOOT_COMPLETED))
        assertTrue(NikuWidgetRefreshReceiver.isHandledAction(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertTrue(NikuWidgetRefreshReceiver.isHandledAction(WidgetSyncCoordinator.ACTION_BOUNDARY_REFRESH))
        assertFalse(NikuWidgetRefreshReceiver.isHandledAction("com.example.UNRELATED"))
    }

    @Test
    fun courseFilteredSummary_countsOverdueAndPastDeadlineCompletedToday_andUpdatesWhenDeadlinePasses() {
        val pastDue = baseNow - 2L * 3_600_000L
        val soonDue = baseNow + 3_600_000L
        val laterDue = baseNow + 3L * 3_600_000L

        val tasks = listOf(
            makeTask("c1-overdue", "c1", "Overdue C1", pastDue),
            makeTask("c1-past-done", "c1", "Past Due Done Today", pastDue),
            makeTask("c1-soon", "c1", "Soon C1", soonDue),
            makeTask("c1-later", "c1", "Later C1", laterDue)
        )
        val persisted = PersistedAppState(
            manualCompletedTaskIds = setOf("c1-past-done"),
            manualCompletedAtMs = mapOf("c1-past-done" to baseNow - 600_000L)
        )
        val ws = WidgetSnapshotBuilder.build(
            snapshot = baseSnapshot(tasks = tasks),
            persisted = persisted,
            nowMillis = baseNow,
            timeZone = utc
        )

        val courseSummary = WidgetViewStateProjector.projectDailySummary(
            snapshot = ws,
            config = WidgetConfig(1, WidgetKind.DAILY_SUMMARY, courseId = "c1"),
            nowMillis = baseNow,
            timeZone = utc
        )
        assertEquals(1, courseSummary.overdueCount)
        assertEquals(1, courseSummary.completedTodayCount)
        assertEquals(3, courseSummary.dueTodayCount)

        // Advance clock past soonDue on the same day without rebuilding snapshot
        val afterSoon = baseNow + 5_400_000L
        val globalAfterSoon = WidgetViewStateProjector.projectDailySummary(
            snapshot = ws,
            config = WidgetConfig(2, WidgetKind.DAILY_SUMMARY),
            nowMillis = afterSoon,
            timeZone = utc
        )
        assertEquals(2, globalAfterSoon.overdueCount)

        val upcomingAfterSoon = WidgetViewStateProjector.projectUpcomingDeadlines(
            snapshot = ws,
            config = WidgetConfig(3, WidgetKind.UPCOMING_DEADLINES, courseId = "c1"),
            nowMillis = afterSoon
        )
        assertEquals(listOf("c1-later"), upcomingAfterSoon.items.map { it.id })
    }
}
