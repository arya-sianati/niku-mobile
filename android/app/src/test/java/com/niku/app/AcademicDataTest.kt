package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.data.PersistedStateCodec
import com.niku.app.model.AppearanceMode
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.CourseColorToken
import com.niku.app.model.DiscussionReply
import com.niku.app.model.InstitutionConfig
import com.niku.app.model.NotificationFilterMode
import com.niku.app.model.NotificationSettings
import com.niku.app.model.PersistedAppState
import com.niku.app.model.PlannerSegment
import com.niku.app.model.TaskKind
import com.niku.app.model.TaskSubmissionRecord
import com.niku.app.model.TodoGrouping
import com.niku.app.model.UpdatesFilter
import com.niku.app.state.AppTab
import com.niku.app.state.NikuStateHolder
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import com.niku.app.util.FixedClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class AcademicDataTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val wednesdayMidday: Long = DateMath.atTimeMillis(DayKey(2026, 11, 11), 13, 0, timeZone = tz)

    @Test
    fun repositoryProvidesUcmInstitutionAndDemoTermsAndCourses() {
        val repo = DemoAcademicRepository(timeZone = tz)
        val snapshot = repo.loadSnapshot(wednesdayMidday)

        assertEquals("University of Central Missouri (UCM)", snapshot.institution.name)
        assertEquals("Brightspace", snapshot.institution.lmsName)
        assertEquals("Demo Mode — Official Brightspace API Authorization Pending", snapshot.institution.status)
        assertEquals("Jordan Patel", snapshot.institution.demoProfile.name)
        assertEquals("jordan.patel@ucmo.edu", snapshot.institution.demoProfile.email)
        assertEquals("B.S. Computer Science & Mathematics", snapshot.institution.demoProfile.degreeProgram)

        assertEquals(2, snapshot.terms.size)
        val fallCourses = snapshot.courses.filter { it.termId == "term-fall-2026" }
        val springCourses = snapshot.courses.filter { it.termId == "term-spring-2026" }
        assertEquals(4, fallCourses.size)
        assertEquals(2, springCourses.size)

        val cs3500 = springCourses.first { it.code == "CS 3500" }
        assertEquals("Software Engineering", cs3500.title)
        assertEquals("Dr. Priya Nair", cs3500.instructor)
        assertEquals(93.5, cs3500.currentGradePercent, 0.001)
        assertEquals("A", cs3500.letterGrade)
        assertTrue(cs3500.classStatsPermitted)

        val math2410 = springCourses.first { it.code == "MATH 2410" }
        assertEquals("Discrete Structures", math2410.title)
        assertEquals("Dr. Robert Hayes", math2410.instructor)
        assertEquals(90.0, math2410.currentGradePercent, 0.001)
        assertEquals("A-", math2410.letterGrade)
        assertFalse(math2410.classStatsPermitted)
        assertNull(math2410.classStats)

        val cs4120 = fallCourses.first { it.code == "CS 4120" }
        assertEquals("Mobile Application Development", cs4120.title)
        assertEquals("Dr. Elena Vance", cs4120.instructor)
        assertEquals(94.2, cs4120.currentGradePercent, 0.001)
        assertEquals("A", cs4120.letterGrade)
        assertEquals(CourseColorToken.COBALT, cs4120.defaultColorToken)
        assertTrue(cs4120.defaultFavorite)

        // At least one course and grade item explicitly omit restricted class stats.
        val math3010 = fallCourses.first { it.code == "MATH 3010" }
        assertNull(math3010.classStats)
        assertTrue(snapshot.gradeItems.any { it.classStats == null })
    }

    @Test
    fun freshLaunchLaunchesOnHomeAndResetsSessionFiltersWhilePersistingPlannerSegment() {
        val store = InMemoryPersistenceStore()
        val clock = FixedClock(wednesdayMidday)
        val repo = DemoAcademicRepository(timeZone = tz)

        val firstSession = NikuStateHolder(repo, store, clock, tz)
        assertEquals(AppTab.HOME, firstSession.selectedTab)
        assertEquals(PlannerSegment.TODO, firstSession.plannerSegment)
        assertEquals(DayKey(2026, 11, 11), firstSession.calendarSelectedDate)
        assertEquals(UpdatesFilter.UNREAD, firstSession.updatesFilter)

        // Mutate Planner segment (persisted), Calendar date (in-session only), Updates filter (in-session only)
        firstSession.selectPlannerSegment(PlannerSegment.CALENDAR)
        firstSession.selectCalendarDate(DayKey(2026, 11, 14))
        firstSession.selectUpdatesFilter(UpdatesFilter.ALL)

        // Switching tabs within the same session keeps Calendar date & Updates filter
        firstSession.selectTab(AppTab.COURSES)
        firstSession.selectTab(AppTab.PLANNER)
        assertEquals(DayKey(2026, 11, 14), firstSession.calendarSelectedDate)
        assertEquals(UpdatesFilter.ALL, firstSession.updatesFilter)

        // Fresh launch with the same PersistenceStore
        val freshLaunch = NikuStateHolder(repo, store, clock, tz)
        assertEquals(AppTab.HOME, freshLaunch.selectedTab)
        assertEquals(PlannerSegment.CALENDAR, freshLaunch.plannerSegment)
        assertEquals(DayKey(2026, 11, 11), freshLaunch.calendarSelectedDate)
        assertEquals(UpdatesFilter.UNREAD, freshLaunch.updatesFilter)
    }

    @Test
    fun jsonPersistenceRoundTripPreservesAllUserState() {
        val original = PersistedAppState(
            plannerLastSegment = PlannerSegment.CALENDAR,
            todoGrouping = TodoGrouping.COURSE,
            showCompletedInPlanner = true,
            autoHideFinishedClassesToday = false,
            calendarShowWeekends = false,
            appearanceMode = AppearanceMode.DARK,
            selectedTermId = "term-spring-2026",
            courseColorOverrides = mapOf("cs-4120" to CourseColorToken.ROSE.id),
            courseFavoriteOverrides = mapOf("math-3010" to true, "cs-4120" to false),
            personalTasks = listOf(
                com.niku.app.model.AcademicTask(
                    id = "personal-1",
                    courseId = null,
                    courseCode = null,
                    title = "Pick up lab badge\nRoom 218",
                    description = "With \"quoted\" notes & unicode \u2713",
                    kind = TaskKind.PERSONAL,
                    dueAtMillis = wednesdayMidday + 86_400_000L,
                    brightspaceStatus = BrightspaceSubmissionStatus.NONE,
                    isPersonal = true,
                    createdAtMillis = wednesdayMidday
                )
            ),
            manualCompletedTaskIds = setOf("task-cs4120-today"),
            completedContentItemIds = setOf("item-cs4120-slides"),
            taskSubmissions = mapOf(
                "task-engl2100-tomorrow" to TaskSubmissionRecord(
                    taskId = "task-engl2100-tomorrow",
                    draftText = "Draft paragraph",
                    submittedText = null,
                    attachmentName = "api_draft.md",
                    status = BrightspaceSubmissionStatus.DRAFT_SAVED,
                    updatedAtMillis = wednesdayMidday
                )
            ),
            discussionReplies = mapOf(
                "task-cs4120-tomorrow" to listOf(
                    DiscussionReply("r1", "task-cs4120-tomorrow", "Jordan Patel", "Great point on offline sync!", wednesdayMidday, true)
                )
            ),
            readNotificationIds = setOf("notif-1", "notif-2"),
            notificationSettings = NotificationSettings(
                enabled = false,
                filterMode = NotificationFilterMode.IMPORTANT_ONLY,
                deadlineRemindersEnabled = true,
                preferredReminderHour = 9,
                preferredReminderMinute = 30,
                quietHoursEnabled = true,
                quietHoursStartHour = 21,
                quietHoursStartMinute = 45,
                quietHoursEndHour = 6,
                quietHoursEndMinute = 30
            ),
            cacheClearedAtMillis = wednesdayMidday
        )

        val encoded = PersistedStateCodec.encode(original)
        val decoded = PersistedStateCodec.decode(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun manualCompletionRemainsStrictlyDistinctFromBrightspaceSubmissionStatus() {
        val store = InMemoryPersistenceStore()
        val clock = FixedClock(wednesdayMidday)
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, clock, tz)

        val task = state.taskById("task-cs4120-today")
        assertNotNull(task)
        assertEquals(BrightspaceSubmissionStatus.NOT_SUBMITTED, state.effectiveBrightspaceStatus(task!!))
        assertFalse(state.isManuallyCompleted(task.id))

        // Toggling manual completion does NOT alter Brightspace submission status
        state.toggleManualTaskCompletion(task.id)
        assertTrue(state.isManuallyCompleted(task.id))
        assertEquals(BrightspaceSubmissionStatus.NOT_SUBMITTED, state.effectiveBrightspaceStatus(task))

        // Saving draft / submitting in Brightspace updates submission state independently
        state.toggleManualTaskCompletion(task.id)
        assertFalse(state.isManuallyCompleted(task.id))
        state.saveTaskDraft(task.id, "WIP navigation code")
        assertEquals(BrightspaceSubmissionStatus.DRAFT_SAVED, state.effectiveBrightspaceStatus(task))
        assertFalse(state.isManuallyCompleted(task.id))

        state.submitTaskToBrightspace(task.id, "Final submission text", "nav_lab.zip")
        assertEquals(BrightspaceSubmissionStatus.SUBMITTED, state.effectiveBrightspaceStatus(task))
        assertFalse(state.isManuallyCompleted(task.id))
    }

    @Test
    fun awardDatesAdaptToReferenceDateAndUnsupportedAttachmentPropagatesFallbackFlag() {
        val repo = DemoAcademicRepository(timeZone = tz)
        val baselineAwards = repo.loadSnapshot(wednesdayMidday).moreTools
            .first { it.courseId == "cs-4120" }.awards.map { it.earnedLabel }

        val shiftedMidday = DateMath.atTimeMillis(DayKey(2026, 12, 1), 13, 0, timeZone = tz)
        val shiftedAwards = repo.loadSnapshot(shiftedMidday).moreTools
            .first { it.courseId == "cs-4120" }.awards.map { it.earnedLabel }

        assertFalse(baselineAwards == shiftedAwards)

        val state = NikuStateHolder(repo, InMemoryPersistenceStore(), FixedClock(wednesdayMidday), tz)
        val navTask = state.taskById("task-cs4120-today")!!
        val zipAttachment = navTask.attachments.first { it.id == "att-cs4120-nav-starter-archive" }
        assertTrue(zipAttachment.simulateUnsupportedFormat)

        state.openAttachmentInViewer(navTask, zipAttachment)
        assertTrue(state.viewerManager.activeViewer?.simulateUnsupportedFormat == true)
    }
}
