package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.DemoBrightspaceDropboxService
import com.niku.app.data.DropboxSubmissionRequest
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.SelectedSubmissionFile
import com.niku.app.model.SubmissionType
import com.niku.app.model.TaskKind
import com.niku.app.model.ViewerKind
import com.niku.app.state.AppTab
import com.niku.app.state.CourseSection
import com.niku.app.state.NikuStateHolder
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import com.niku.app.util.FixedClock
import com.niku.app.util.QuizBrowserAdapter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class Phase17AndroidTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val testClockMillis: Long = DateMath.atTimeMillis(DayKey(2026, 11, 11), 13, 0, timeZone = tz)

    private fun createTestState(): NikuStateHolder {
        return NikuStateHolder(
            dataProvider = DemoAcademicRepository(timeZone = tz),
            persistenceStore = InMemoryPersistenceStore(),
            clock = FixedClock(testClockMillis),
            timeZone = tz
        )
    }

    @Test
    fun test1_coursesDecoupledAndClassSchedulesRemovedFromHomeAndPlanner() {
        val state = createTestState()
        val today = DayKey(2026, 11, 11)

        // 1. Courses decoupled from required class schedules
        val courses = state.currentTermCourses()
        assertTrue(courses.isNotEmpty())
        courses.forEach { course ->
            // Supported metadata present
            assertNotNull(course.title)
            assertNotNull(course.code)
            assertNotNull(course.description)
            // Invented room/office hours removed or empty
            assertTrue(course.room.isNullOrEmpty())
            assertTrue(course.meetingSummary.isNullOrEmpty())
            assertTrue(course.officeHours.isNullOrEmpty())
            assertTrue(course.officeLocation.isNullOrEmpty())
        }

        // 2. Class schedules are decoupled: remainingClassesToday is 0 / empty
        assertTrue(state.remainingClassesToday().isEmpty())
        assertTrue(state.classesForCalendarDay(today).isEmpty())

        // 3. Home summary: 3 metrics (Overdue, Due Today, Completed Today), classes left is decoupled
        val summary = state.todaySummary()
        assertTrue(summary.overdueCount >= 0)
        assertTrue(summary.dueTodayCount >= 0)
        assertTrue(summary.completedTodayCount >= 0)
        // remainingClassesCount is 0 because courses are decoupled
        assertEquals(0, summary.remainingClassesCount)

        // 4. Planner Calendar retains only tasks and external events
        val calendarTasks = state.tasksForCalendarDay(today)
        val externalEvents = state.eventsForCalendarDay(today)
        assertTrue(calendarTasks.isNotEmpty() || externalEvents.isNotEmpty())
        assertTrue(state.classesForCalendarDay(today).isEmpty())
    }

    @Test
    fun test2_assignmentSubmissionNativeUploadAndDraftPreservation() = runBlocking {
        val state = createTestState()
        val taskId = "task-cs4120-today"
        val task = state.taskById(taskId)
        assertNotNull(task)
        assertEquals(SubmissionType.FILE_OR_TEXT, task!!.submissionType)
        assertTrue(task.submissionType.allowsFileUpload)

        // Initial staged draft files are empty
        assertTrue(state.getDraftFiles(taskId).isEmpty())

        // Stage file 1
        val file1 = SelectedSubmissionFile(
            name = "CS4120_ProblemSet4_Solutions.pdf",
            sizeBytes = 1_250_000L,
            mimeType = "application/pdf"
        )
        state.addDraftFile(taskId, file1)
        assertEquals(1, state.getDraftFiles(taskId).size)
        assertEquals("CS4120_ProblemSet4_Solutions.pdf", state.getDraftFiles(taskId)[0].name)
        assertEquals("1.2 MB", state.getDraftFiles(taskId)[0].formattedSize)

        // Stage file 2
        val file2 = SelectedSubmissionFile(
            name = "GraphProof.png",
            sizeBytes = 450_000L,
            mimeType = "image/png"
        )
        state.addDraftFile(taskId, file2)
        assertEquals(2, state.getDraftFiles(taskId).size)

        // Draft files PRESERVED ACROSS NAVIGATION:
        // Navigate away to Home, Planner, Courses, and back
        state.selectTab(AppTab.HOME)
        state.selectTab(AppTab.COURSES)
        state.openCourse("cs-4120", CourseSection.ACTIVITIES)
        state.openTaskDetail(taskId)

        val preservedDraftFiles = state.getDraftFiles(taskId)
        assertEquals(2, preservedDraftFiles.size)
        assertEquals("CS4120_ProblemSet4_Solutions.pdf", preservedDraftFiles[0].name)
        assertEquals("GraphProof.png", preservedDraftFiles[1].name)

        // Test removing a draft file
        state.removeDraftFile(taskId, file2.id)
        assertEquals(1, state.getDraftFiles(taskId).size)
        assertEquals(file1.id, state.getDraftFiles(taskId)[0].id)

        // Submit assignment via state (Brightspace Valence abstraction)
        var progressReported = false
        val result = state.submitAssignmentFiles(
            taskId = taskId,
            comments = "Final submission with detailed proofs.",
            files = state.getDraftFiles(taskId),
            onProgress = { p, status ->
                if (p > 0f && status.isNotBlank()) {
                    progressReported = true
                }
            }
        )

        assertTrue(result.isSuccess)
        assertTrue(progressReported)
        val response = result.getOrThrow()
        assertTrue(response.isSimulatedDemo)
        assertTrue(response.feedbackMessage.contains("Demo Mode"))

        // Submission state updated
        val updatedTask = state.taskById(taskId)
        assertEquals(BrightspaceSubmissionStatus.SUBMITTED, updatedTask!!.brightspaceStatus)
        assertEquals(BrightspaceSubmissionStatus.SUBMITTED, state.effectiveBrightspaceStatus(updatedTask))

        // Staged draft files cleared post-submission
        assertTrue(state.getDraftFiles(taskId).isEmpty())

        // Submission record contains the submitted files and comments
        val record = state.submissionRecordFor(taskId)
        assertNotNull(record)
        assertEquals(1, record!!.submittedFiles.size)
        assertEquals("CS4120_ProblemSet4_Solutions.pdf", record.submittedFiles[0].name)
        assertEquals("Final submission with detailed proofs.", record.submissionComments)
    }

    @Test
    fun test3_brightspaceDropboxApiAbstraction() = runBlocking {
        val service = DemoBrightspaceDropboxService()
        val file = SelectedSubmissionFile(
            name = "Homework.pdf",
            sizeBytes = 200_000L,
            mimeType = "application/pdf"
        )
        val request = DropboxSubmissionRequest(
            orgUnitId = "cs-4120",
            folderId = "folder-cs4120-ps4",
            comments = "Testing valence dropbox upload",
            files = listOf(file)
        )

        assertEquals("/d2l/api/le/1.67/cs-4120/dropbox/folders/folder-cs4120-ps4/submissions/mysubmissions/", request.endpoint)

        val statusLog = mutableListOf<String>()
        val result = service.submitToDropbox(request, isDemoMode = true) { progress, status ->
            statusLog.add("$progress: $status")
        }

        assertTrue(result.isSuccess)
        val response = result.getOrThrow()
        assertTrue(response.submissionId.startsWith("sub-demo-"))
        assertEquals("folder-cs4120-ps4", response.folderId)
        assertTrue(response.feedbackMessage.contains("Demo Mode"))
        assertTrue(statusLog.isNotEmpty())
    }

    @Test
    fun test4_onPaperAndTextOnlySubmissionGuards() {
        val state = createTestState()

        // 1. On-Paper assignment: MATH 3010 Problem Set 6
        val onPaperTask = state.taskById("task-math3010-ps6")
        assertNotNull(onPaperTask)
        assertEquals(SubmissionType.ON_PAPER, onPaperTask!!.submissionType)
        assertFalse(onPaperTask.submissionType.allowsFileUpload)

        // 2. Text-only assignment: ENGL 2100 Weekly Reflection
        val textOnlyTask = state.taskById("task-engl2100-reflection")
        assertNotNull(textOnlyTask)
        assertEquals(SubmissionType.TEXT_ONLY, textOnlyTask!!.submissionType)
        assertFalse(textOnlyTask.submissionType.allowsFileUpload)

        // 3. File assignment: CS 4120 Navigation Lab
        val fileTask = state.taskById("task-cs4120-today")
        assertNotNull(fileTask)
        assertTrue(fileTask!!.submissionType.allowsFileUpload)
    }

    @Test
    fun test5_staleWhileRevalidateFreshnessAndTriggers() {
        val state = createTestState()

        // Freshness label at start
        assertEquals("Updated just now", state.freshnessLabel())

        // Freshness window is 90 seconds (1.5 minutes)
        assertEquals(90_000L, state.freshnessWindowMillis)

        // Initially not revalidating
        assertFalse(state.isRevalidating)

        // Triggering sync within freshness window does not perform redundant refresh
        state.triggerSyncIfStale("NAVIGATION", force = false)
        assertFalse(state.isRevalidating)

        // Force manual refresh triggers revalidation
        state.manualRefresh()
        assertEquals("Updated just now", state.freshnessLabel())

        // Simulated foreground event with force = true
        state.onAppForeground()
        assertEquals("Updated just now", state.freshnessLabel())
    }

    @Test
    fun test6_deterministicDueDatePropagationAcrossAllScreens() {
        val state = createTestState()
        val taskId = "task-cs4120-today"
        val originalTask = state.taskById(taskId)
        assertNotNull(originalTask)

        val originalDueDayKey = DateMath.dayKeyFor(originalTask!!.dueAtMillis, tz)
        assertEquals(DayKey(2026, 11, 11), originalDueDayKey)

        // Original deadline count for today
        val originalDueCount = state.todaySummary().dueTodayCount

        // Simulate moving deadline from Today (Nov 11) to Next Week (Nov 18, 17:00)
        val newDueMillis = DateMath.atTimeMillis(DayKey(2026, 11, 18), 17, 0, timeZone = tz)
        state.simulateDueDateChange(taskId, newDueMillis)

        // 1. Task Detail reflects new due date immediately
        val updatedTask = state.taskById(taskId)
        assertNotNull(updatedTask)
        assertEquals(newDueMillis, updatedTask!!.dueAtMillis)

        // 2. Home metrics update immediately: dueTodayCount decreases
        val updatedSummary = state.todaySummary()
        assertEquals(originalDueCount - 1, updatedSummary.dueTodayCount)

        // 3. Calendar for Nov 11 no longer has task-cs4120-today
        val todayTasks = state.tasksForCalendarDay(DayKey(2026, 11, 11))
        assertFalse(todayTasks.any { it.id == taskId })

        // 4. Calendar for Nov 18 now contains task-cs4120-today
        val nov18Tasks = state.tasksForCalendarDay(DayKey(2026, 11, 18))
        assertTrue(nov18Tasks.any { it.id == taskId })

        // 5. Planner To-Do groups reflect new deadline
        val todoGroups = state.todoTasksGrouped()
        val allTodoTasks = todoGroups.flatMap { it.tasks }
        val foundInTodo = allTodoTasks.firstOrNull { it.id == taskId }
        assertNotNull(foundInTodo)
        assertEquals(newDueMillis, foundInTodo!!.dueAtMillis)

        // 6. Course activities reflect new deadline
        val courseActivities = state.activitiesForCourse("cs-4120")
        val foundInCourse = courseActivities.firstOrNull { it.id == taskId }
        assertNotNull(foundInCourse)
        assertEquals(newDueMillis, foundInCourse!!.dueAtMillis)
    }

    @Test
    fun test7_discussionDirectNavigationToTopic() {
        val state = createTestState()

        // Opening a task with TaskKind.DISCUSSION routes directly to native discussion topic
        val discussionTask = state.allTasks().firstOrNull { it.kind == TaskKind.DISCUSSION }
        if (discussionTask != null) {
            state.openTaskDetail(discussionTask.id)
            // Routed to course discussions
            assertEquals(discussionTask.courseId, state.selectedCourseId)
            assertEquals(CourseSection.MORE, state.selectedCourseSection)
            assertEquals(CourseMoreToolKind.DISCUSSIONS, state.activeMoreToolKind)
            assertNotNull(state.activeDiscussionTopicId)
        }
    }

    @Test
    fun test8_courseInfoAndValidSyllabusContinuousPdfViewer() {
        val state = createTestState()

        // CS 4120 has valid syllabus in demo repository
        assertTrue(state.hasValidSyllabus("cs-4120"))

        // Opening syllabus opens PDF viewer directly
        val opened = state.openCourseSyllabus("cs-4120")
        assertTrue(opened)
        val activeItem = state.viewerManager.activeViewer
        assertNotNull(activeItem)
        assertEquals(ViewerKind.PDF, activeItem!!.kind)
        assertEquals("content:item-cs4120-syllabus", activeItem.id)

        // Course without syllabus returns false
        assertFalse(state.hasValidSyllabus("math-3010"))
    }

    @Test
    fun test9_quizzesAuthenticatedBrowserAdapterAndLockDownGuard() {
        val state = createTestState()

        // Quiz that requires LockDown Browser: task-cs4300-exam
        val examTask = state.taskById("task-cs4300-exam")
        if (examTask != null) {
            assertTrue(examTask.requiresLockDownBrowser)
            // Cannot launch in mobile browser
            assertFalse(QuizBrowserAdapter.canLaunchInMobileBrowser(examTask))
        }

        // Standard quiz: task-cs4120-quiz
        val standardQuizTask = state.taskById("task-cs4120-quiz")
        if (standardQuizTask != null) {
            assertFalse(standardQuizTask.requiresLockDownBrowser)
            assertTrue(QuizBrowserAdapter.canLaunchInMobileBrowser(standardQuizTask))

            val launchUrl = QuizBrowserAdapter.buildQuizLaunchUrl(
                institutionHost = "ucm.brightspace.com",
                courseId = standardQuizTask.courseId,
                taskId = standardQuizTask.id
            )
            assertTrue(launchUrl.startsWith("https://ucm.brightspace.com/d2l/lms/quizzing/user/quiz_summary.d2l"))
            assertTrue(launchUrl.contains("ou=cs-4120"))
            assertTrue(launchUrl.contains("qi=task-cs4120-quiz"))
        }
    }
}
