package com.niku.app

import com.niku.app.data.AcademicDataProvider
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.GradableActivityStatus
import com.niku.app.model.GradeClassStats
import com.niku.app.model.TaskKind
import com.niku.app.state.ActivityFilter
import com.niku.app.state.CourseGradesSection
import com.niku.app.state.CourseSection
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

class CourseDetailsAndMoreTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val wednesday1300: Long = DateMath.atTimeMillis(DayKey(2026, 11, 11), 13, 0, timeZone = tz)

    @Test
    fun contentModulesHaveSubmodulesAndCompletionPersistsLocally() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        val cs4120Modules = state.modulesForCourse("cs-4120")
        assertTrue(cs4120Modules.size >= 2)
        assertTrue(cs4120Modules.first().submodules.size >= 2)

        val slidesItem = cs4120Modules.flatMap { it.items }.first { it.id == "item-cs4120-slides" }
        assertTrue(slidesItem.pdfPages.size >= 2)
        assertFalse(state.isContentCompleted(slidesItem.id))

        state.toggleContentCompleted(slidesItem.id)
        assertTrue(state.isContentCompleted(slidesItem.id))

        val reloaded = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)
        assertTrue(reloaded.isContentCompleted(slidesItem.id))
    }

    @Test
    fun activitiesFilterSupportsAllTypesAndIncompleteOnly() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        val all4120 = state.activitiesForCourse("cs-4120", ActivityFilter.ALL)
        val incomplete4120 = state.activitiesForCourse("cs-4120", ActivityFilter.INCOMPLETE)
        val assignments4120 = state.activitiesForCourse("cs-4120", ActivityFilter.ASSIGNMENTS)
        val discussions4120 = state.activitiesForCourse("cs-4120", ActivityFilter.DISCUSSIONS)

        assertTrue(all4120.size > incomplete4120.size)
        assertTrue(assignments4120.all { it.kind == TaskKind.ASSIGNMENT })
        assertTrue(discussions4120.all { it.kind == TaskKind.DISCUSSION })
        assertTrue(incomplete4120.none { state.isTaskFinishedInPlanner(it) })
    }

    @Test
    fun courseActivitiesFilterMenuSupportsAllSevenFilters() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        assertEquals(7, ActivityFilter.entries.size)

        val all = state.activitiesForCourse("cs-4120", ActivityFilter.ALL)
        assertTrue(all.isNotEmpty())

        val incomplete = state.activitiesForCourse("cs-4120", ActivityFilter.INCOMPLETE)
        assertTrue(incomplete.all { !state.isTaskFinishedInPlanner(it) })

        val assignments = state.activitiesForCourse("cs-4120", ActivityFilter.ASSIGNMENTS)
        assertTrue(assignments.all { it.kind == TaskKind.ASSIGNMENT })

        val discussions = state.activitiesForCourse("cs-4120", ActivityFilter.DISCUSSIONS)
        assertTrue(discussions.all { it.kind == TaskKind.DISCUSSION })

        val quizzes = state.activitiesForCourse("cs-4300", ActivityFilter.QUIZZES)
        assertTrue(quizzes.all { it.kind == TaskKind.QUIZ })

        val exams = state.activitiesForCourse("math-3010", ActivityFilter.EXAMS)
        assertTrue(exams.all { it.kind == TaskKind.EXAM })

        val projects = state.activitiesForCourse("cs-4120", ActivityFilter.PROJECTS)
        assertTrue(projects.all { it.kind == TaskKind.PROJECT })
    }

    @Test
    fun gradesShowAllGradableStatusesAndEnforceRestrictedClassStats() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        // CS 4120: Graded items have stats, unsubmitted future/due items exist
        val cs4120Rows = state.gradableActivitiesForCourse("cs-4120")
        assertTrue(cs4120Rows.any { it.status == GradableActivityStatus.GRADED })
        assertTrue(cs4120Rows.any { it.status == GradableActivityStatus.NOT_SUBMITTED })
        val cs4120Course = state.courseById("cs-4120")!!
        assertTrue(cs4120Course.classStatsPermitted)
        assertNotNull(cs4120Course.classStats)

        // MATH 3010: Instructor disables class statistics -> never fabricated!
        val math3010Course = state.courseById("math-3010")!!
        assertFalse(math3010Course.classStatsPermitted)
        assertNull(math3010Course.classStats)
        val math3010Rows = state.gradableActivitiesForCourse("math-3010")
        assertTrue(math3010Rows.any { it.status == GradableActivityStatus.OVERDUE })
        assertTrue(math3010Rows.all { !it.classStatsPermitted && it.classStats == null })

        // Submitting a previously Not Submitted CS 4120 assignment transitions it to Submitted — Awaiting Grade
        state.submitTaskToBrightspace("task-cs4120-today", "Attached APK", "CS4120_ComposeNavLab_Patel.zip")
        val updatedRow = state.gradableActivitiesForCourse("cs-4120").first { it.taskId == "task-cs4120-today" }
        assertEquals(GradableActivityStatus.SUBMITTED_AWAITING_GRADE, updatedRow.status)
    }

    @Test
    fun moreToolsAreAdaptiveAcrossCoursesAndPersistChecklistAndSurveyState() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        val cs4120Tools = state.moreToolsForCourse("cs-4120")!!
        val cs4300Tools = state.moreToolsForCourse("cs-4300")!!
        val math3010Tools = state.moreToolsForCourse("math-3010")!!
        val engl2100Tools = state.moreToolsForCourse("engl-2100")!!

        assertFalse(CourseMoreToolKind.SURVEYS in cs4120Tools.enabledTools)
        assertFalse(CourseMoreToolKind.CHECKLISTS in cs4300Tools.enabledTools)
        assertFalse(CourseMoreToolKind.AWARDS in cs4300Tools.enabledTools)
        assertFalse(CourseMoreToolKind.GROUPS in math3010Tools.enabledTools)
        assertFalse(CourseMoreToolKind.PEOPLE in math3010Tools.enabledTools)
        assertFalse(CourseMoreToolKind.AWARDS in engl2100Tools.enabledTools)

        // Checklist persistence
        assertFalse(state.isChecklistItemCompleted("chk-4120-2"))
        state.toggleChecklistItem("chk-4120-2")
        assertTrue(state.isChecklistItemCompleted("chk-4120-2"))

        // Survey response persistence
        state.submitSurveyResponse("surv-4300-1", "Just right")
        assertEquals("Just right", state.surveyResponseFor("surv-4300-1"))

        val reloaded = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)
        assertTrue(reloaded.isChecklistItemCompleted("chk-4120-2"))
        assertEquals("Just right", reloaded.surveyResponseFor("surv-4300-1"))
    }

    @Test
    fun taskDetailDraftSubmissionDiscussionAndLockDownQuizFlags() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        // Assignment draft -> submit flow with attachment filename
        state.saveTaskDraft("task-cs4120-today", "WIP nav bar", "Navigation_Commit_Summary.md")
        assertEquals(BrightspaceSubmissionStatus.DRAFT_SAVED, state.effectiveBrightspaceStatus(state.taskById("task-cs4120-today")!!))

        // Discussion includes classmate seed posts + persisted user reply
        val discTask = state.taskById("task-engl2100-overdue")!!
        val initialThread = state.fullDiscussionThreadFor(discTask)
        assertTrue(initialThread.any { !it.isOwnReply })
        state.addDiscussionReply(discTask.id, "Agree on adding curl examples.")
        val afterReply = state.fullDiscussionThreadFor(discTask)
        assertEquals(initialThread.size + 1, afterReply.size)
        assertTrue(afterReply.last().isOwnReply)

        // MATH 3010 Exam 2 enforces LockDown Browser notice; CS 4300 Quiz 3 opens cleanly in Web Viewer
        assertTrue(state.taskById("task-math3010-exam2")!!.requiresLockDownBrowser)
        assertFalse(state.taskById("task-cs4300-today")!!.requiresLockDownBrowser)
    }

    @Test
    fun discussionsSupportTopicsThreadsPostFirstHidingAndNestedReplies() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        // 1. Discussions tool is enabled in More for CS 4120
        val cs4120Tools = state.moreToolsForCourse("cs-4120")!!
        assertTrue(CourseMoreToolKind.DISCUSSIONS in cs4120Tools.enabledTools)

        // 2. CS 4120 has multiple discussion topics
        val topics = state.discussionTopicsForCourse("cs-4120")
        assertTrue(topics.size >= 2)
        val postFirstTopic = topics.first { it.id == "top-4120-1" }
        assertTrue(postFirstTopic.mustPostFirst)

        // 3. Brightspace Post-First: User has not posted yet -> classmate threads are hidden!
        assertFalse(state.hasUserPostedInTopic(postFirstTopic.id))
        val initialVisible = state.visibleThreadsForTopic(postFirstTopic)
        assertTrue(initialVisible.isEmpty())

        // 4. User publishes their own thread in top-4120-1
        state.saveDiscussionDraft("topic:${postFirstTopic.id}", "Draft thought on Room")
        assertEquals("Draft thought on Room", state.discussionDraft("topic:${postFirstTopic.id}"))

        val createdThread = state.createDiscussionThread(
            topicId = postFirstTopic.id,
            courseId = "cs-4120",
            title = "My Thoughts on Local Persistence",
            body = "I prefer JSON snapshots for simple preference stores and Room for relational queries."
        )
        assertNotNull(createdThread)
        assertTrue(createdThread.isOwnThread)

        // Draft was cleared on publishing
        assertEquals("", state.discussionDraft("topic:${postFirstTopic.id}"))

        // 5. Post-First requirement now fulfilled -> classmate threads unlocked and visible!
        assertTrue(state.hasUserPostedInTopic(postFirstTopic.id))
        val unlockedThreads = state.visibleThreadsForTopic(postFirstTopic)
        assertTrue(unlockedThreads.size >= 3)
        assertTrue(unlockedThreads.any { it.id == createdThread.id })
        assertTrue(unlockedThreads.any { !it.isOwnThread && it.authorName == "Noah Alvarez" })

        // 6. Nested replies on a thread
        val targetThread = unlockedThreads.first { it.id == "thr-4120-1" }
        val initialReplies = state.repliesForThread(targetThread.id)
        assertTrue(initialReplies.isNotEmpty())
        // Top-level reply to thread
        val topLevel = initialReplies.first { it.parentReplyId == null }
        // Nested reply to specific post
        val nested = initialReplies.firstOrNull { it.parentReplyId == topLevel.id }
        assertNotNull(nested)

        // Add a nested reply replying directly to nested reply
        val userReply = state.addDiscussionPostReply(
            threadId = targetThread.id,
            parentReplyId = nested!!.id,
            body = "Testing nested reply hierarchy depth."
        )
        assertTrue(userReply.isOwnReply)
        assertEquals(nested.id, userReply.parentReplyId)

        val updatedReplies = state.repliesForThread(targetThread.id)
        assertTrue(updatedReplies.any { it.id == userReply.id })

        // 7. ENGL 2100 has locked topic
        val englTopics = state.discussionTopicsForCourse("engl-2100")
        val lockedTopic = englTopics.first { it.id == "top-2100-1" }
        assertTrue(lockedTopic.isLocked)
        assertTrue(lockedTopic.isModerated)

        // 8. Persistence across reload
        val reloaded = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)
        assertTrue(reloaded.hasUserPostedInTopic(postFirstTopic.id))
        assertTrue(reloaded.repliesForThread(targetThread.id).any { it.id == userReply.id })
    }

    @Test
    fun engl2100PermitsClassStatsAndCourseRestrictionOverridesItemStats() {
        val repo = DemoAcademicRepository(timeZone = tz)
        val state = NikuStateHolder(repo, InMemoryPersistenceStore(), FixedClock(wednesday1300), tz)

        val engl2100 = state.courseById("engl-2100")!!
        assertTrue(engl2100.classStatsPermitted)
        assertNotNull(engl2100.classStats)

        val englRows = state.gradableActivitiesForCourse("engl-2100")
        val rhetoricRow = englRows.first { it.id == "gi-2100-1" }
        assertTrue(rhetoricRow.classStatsPermitted)
        assertNotNull(rhetoricRow.classStats)

        // Course-level classStatsPermitted == false must suppress graded item classStats even if item itself had stats
        val restrictedProvider = object : AcademicDataProvider {
            override fun loadSnapshot(referenceNowMillis: Long) = repo.loadSnapshot(referenceNowMillis).let { base ->
                val restrictedCourses = base.courses.map { c ->
                    if (c.id == "cs-4120") c.copy(classStatsPermitted = false, classStats = null) else c
                }
                val boostedItems = base.gradeItems.map { item ->
                    if (item.courseId == "cs-4120") {
                        item.copy(
                            classStatsPermitted = true,
                            classStats = GradeClassStats(
                                classAveragePercent = 82.0,
                                classMedianPercent = 84.0,
                                highPercent = 98.0,
                                lowPercent = 65.0
                            )
                        )
                    } else {
                        item
                    }
                }
                base.copy(courses = restrictedCourses, gradeItems = boostedItems)
            }
        }
        val restrictedState = NikuStateHolder(restrictedProvider, InMemoryPersistenceStore(), FixedClock(wednesday1300), tz)
        val csRows = restrictedState.gradableActivitiesForCourse("cs-4120")
        assertTrue(csRows.isNotEmpty())
        assertTrue(csRows.all { !it.classStatsPermitted && it.classStats == null })
    }

    @Test
    fun courseContentMultiLevelBackStackUnwindsCleanly() {
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), InMemoryPersistenceStore(), FixedClock(wednesday1300), tz)
        assertFalse(state.navigateCourseBack())

        val mod = state.modulesForCourse("cs-4120").first()
        val sub = mod.submodules.first()

        state.openCourse("cs-4120", CourseSection.CONTENT)
        state.openContentModule(mod.id)
        state.openContentSubmodule(mod.id, sub.id)
        state.openCourseInfo()
        assertTrue(state.showingCourseInfo)

        // Step 1: Course info closes first
        assertTrue(state.navigateCourseBack())
        assertFalse(state.showingCourseInfo)
        assertEquals(sub.id, state.activeContentSubmoduleId)

        // Step 2: Submodule -> Module
        assertTrue(state.navigateCourseBack())
        assertNull(state.activeContentSubmoduleId)
        assertEquals(mod.id, state.activeContentModuleId)

        // Step 3: Module -> Module root list
        assertTrue(state.navigateCourseBack())
        assertNull(state.activeContentModuleId)
        assertEquals("cs-4120", state.selectedCourseId)

        // Step 4: Course root -> Courses list
        assertTrue(state.navigateCourseBack())
        assertNull(state.selectedCourseId)
        assertFalse(state.navigateCourseBack())
    }

    @Test
    fun gradesSectionOrderAndAnalysisRespectPrivacyGating() {
        val repo = DemoAcademicRepository(timeZone = tz)
        val state = NikuStateHolder(repo, InMemoryPersistenceStore(), FixedClock(wednesday1300), tz)

        assertEquals(
            listOf(
                CourseGradesSection.OVERALL_GRADE,
                CourseGradesSection.GRADABLE_ACTIVITIES,
                CourseGradesSection.CLASS_STATISTICS,
                CourseGradesSection.ANALYSIS
            ),
            state.gradesSectionOrder()
        )

        // CS 4120: permitted class statistics and complete category breakdown
        val csStats = state.permittedCourseClassStats("cs-4120")
        assertNotNull(csStats)
        assertEquals(86.5, csStats!!.classAveragePercent, 0.001)

        val csAnalysis = state.gradeAnalysisForCourse("cs-4120")
        assertEquals(4, csAnalysis.weights.size)
        assertEquals(70.0, csAnalysis.assessedWeightPercent, 0.001)
        assertEquals(30.0, csAnalysis.remainingWeightPercent, 0.001)
        assertEquals(listOf("Capstone Project"), csAnalysis.pendingCategories)
        assertEquals("Labs & Assignments", csAnalysis.strongestCategory?.categoryName)
        assertEquals("Quizzes", csAnalysis.lowestCategory?.categoryName)
        assertEquals(3, csAnalysis.gradedRows.size)
        assertEquals(86.5, csAnalysis.permittedClassAveragePercent!!, 0.001)

        // MATH 3010 & MATH 2410: restricted class statistics are never exposed or fabricated
        assertNull(state.permittedCourseClassStats("math-3010"))
        assertNull(state.permittedCourseClassStats("math-2410"))

        val mathAnalysis = state.gradeAnalysisForCourse("math-3010")
        assertEquals(4, mathAnalysis.weights.size)
        assertEquals(75.0, mathAnalysis.assessedWeightPercent, 0.001)
        assertEquals(25.0, mathAnalysis.remainingWeightPercent, 0.001)
        assertEquals(listOf("Final Exam"), mathAnalysis.pendingCategories)
        assertEquals("Problem Sets", mathAnalysis.strongestCategory?.categoryName)
        assertEquals("Quizzes", mathAnalysis.lowestCategory?.categoryName)
        assertNull(mathAnalysis.permittedClassAveragePercent)

        // Even if a provider attaches course.classStats while classStatsPermitted == false,
        // both classStats and analysis must suppress it.
        val suppressedProvider = object : AcademicDataProvider {
            override fun loadSnapshot(referenceNowMillis: Long) = repo.loadSnapshot(referenceNowMillis).let { base ->
                base.copy(
                    courses = base.courses.map { c ->
                        if (c.id == "cs-4120") c.copy(classStatsPermitted = false) else c
                    }
                )
            }
        }
        val suppressedState = NikuStateHolder(suppressedProvider, InMemoryPersistenceStore(), FixedClock(wednesday1300), tz)
        assertNull(suppressedState.permittedCourseClassStats("cs-4120"))
        assertNull(suppressedState.gradeAnalysisForCourse("cs-4120").permittedClassAveragePercent)
    }

    @Test
    fun nativeRedesignPhase1CourseOverviewAndHeaderRequirements() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        // 1. Open Course -> defaults or routes to OVERVIEW
        state.openCourse("cs-4120", CourseSection.OVERVIEW)
        assertEquals(CourseSection.OVERVIEW, state.selectedCourseSection)
        val cs4120 = state.courseById("cs-4120")!!
        assertEquals("CS 4120", cs4120.code)
        assertEquals(94.2, cs4120.currentGradePercent, 0.001)
        assertEquals("A", cs4120.letterGrade)

        // 2. Next up activities query in Course Overview returns <= 3 unfinished activities
        val nextUp = state.nextUnfinishedActivitiesForCourse("cs-4120", limit = 3)
        assertTrue(nextUp.isNotEmpty() && nextUp.size <= 3)
        assertTrue(nextUp.all { it.courseId == "cs-4120" })
        assertTrue(nextUp.none { state.isTaskFinishedInPlanner(it) })

        // 3. Course announcements query
        val announcements = state.announcementsForCourse("cs-4120")
        assertTrue(announcements.isNotEmpty())
        val latest = announcements.first()
        assertTrue(latest.title.isNotBlank())
        assertTrue(latest.author.isNotBlank())

        // 4. Header controls: Info opens CourseInfoScreen, Favorite toggles
        assertFalse(state.showingCourseInfo)
        state.openCourseInfo()
        assertTrue(state.showingCourseInfo)
        state.closeCourseInfo()
        assertFalse(state.showingCourseInfo)

        val initialFav = state.isCourseFavorite("cs-4120")
        state.toggleCourseFavorite("cs-4120")
        assertEquals(!initialFav, state.isCourseFavorite("cs-4120"))
        state.toggleCourseFavorite("cs-4120")
        assertEquals(initialFav, state.isCourseFavorite("cs-4120"))

        // 5. Home 4 metrics: Overdue, Due Today, Classes Left, Completed Today
        val summary = state.todaySummary()
        assertTrue(summary.overdueCount >= 0)
        assertTrue(summary.dueTodayCount >= 0)
        assertTrue(summary.remainingClassesCount >= 0)
        assertTrue(summary.completedTodayCount >= 0)

        // Completing a task updates completedTodayCount
        val taskToFinish = state.homeUpcomingTasks(limit = 1).first()
        val beforeCompleted = state.todaySummary().completedTodayCount
        state.toggleManualTaskCompletion(taskToFinish.id)
        val afterCompleted = state.todaySummary().completedTodayCount
        assertEquals(beforeCompleted + 1, afterCompleted)
    }

    @Test
    fun discussionNavigationBackHierarchyAndToolbarState() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        // Open course discussions deep-linked to thread
        state.openCourseDiscussions("cs-4120", topicId = "top-4120-1", threadId = "thr-4120-1")
        assertEquals("cs-4120", state.selectedCourseId)
        assertEquals(CourseMoreToolKind.DISCUSSIONS, state.activeMoreToolKind)
        assertEquals("top-4120-1", state.activeDiscussionTopicId)
        assertEquals("thr-4120-1", state.activeDiscussionThreadId)

        // 1. Thread -> Topic
        assertTrue(state.navigateCourseBack())
        assertNull(state.activeDiscussionThreadId)
        assertEquals("top-4120-1", state.activeDiscussionTopicId)
        assertEquals(CourseMoreToolKind.DISCUSSIONS, state.activeMoreToolKind)

        // 2. Topic -> Topics list / More tool
        assertTrue(state.navigateCourseBack())
        assertNull(state.activeDiscussionThreadId)
        assertNull(state.activeDiscussionTopicId)
        assertEquals(CourseMoreToolKind.DISCUSSIONS, state.activeMoreToolKind)

        // 3. More tool -> Course sections
        assertTrue(state.navigateCourseBack())
        assertNull(state.activeMoreToolKind)
        assertEquals("cs-4120", state.selectedCourseId)

        // 4. Course -> Closed
        assertTrue(state.navigateCourseBack())
        assertNull(state.selectedCourseId)

        // 5. Already at top level
        assertFalse(state.navigateCourseBack())
    }

    @Test
    fun discussionDraftsPreservationAndAutoClearOnPost() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        val threadDraftKey = "thread:thr-4120-1"
        val replyTargetDraftKey = "reply:thr-4120-1:rep-child-1"

        // Preserve drafts in state
        state.saveDiscussionDraft(threadDraftKey, "Draft reply to thread")
        state.saveDiscussionDraft(replyTargetDraftKey, "Draft reply to specific post")

        assertEquals("Draft reply to thread", state.discussionDraft(threadDraftKey))
        assertEquals("Draft reply to specific post", state.discussionDraft(replyTargetDraftKey))

        // Ensure persistence across state reload
        state.flushPendingDrafts()
        val reloaded = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)
        assertEquals("Draft reply to thread", reloaded.discussionDraft(threadDraftKey))
        assertEquals("Draft reply to specific post", reloaded.discussionDraft(replyTargetDraftKey))

        // Posting a reply to the specific post clears its draft but preserves the thread draft
        val newReply = state.addDiscussionPostReply("thr-4120-1", "rep-child-1", "Published reply to child")
        assertNotNull(newReply)
        assertEquals("", state.discussionDraft(replyTargetDraftKey))
        assertEquals("Draft reply to thread", state.discussionDraft(threadDraftKey))
    }

    @Test
    fun discussionThreadAttachmentsAndAcademicModelDetails() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        // thr-4120-1 has attachment
        val threadWithAtt = state.discussionThreadById("thr-4120-1")
        assertNotNull(threadWithAtt)
        assertEquals(1, threadWithAtt!!.attachments.size)
        assertEquals("LocalPersistenceBenchmark.pdf", threadWithAtt.attachments.first())
        assertEquals("Student", threadWithAtt.authorRole)

        // Graduate TA role thread
        val taThread = state.discussionThreadById("thr-4120-3")
        assertNotNull(taThread)
        assertEquals("Graduate TA", taThread!!.authorRole)

        // Creating thread with attachments
        val created = state.createDiscussionThread(
            topicId = "top-4120-2",
            courseId = "cs-4120",
            title = "Benchmarking Adaptive Layouts",
            body = "Attached benchmark numbers for NavigationRail vs BottomBar on tablet.",
            attachments = listOf("layout_benchmark.csv")
        )
        assertNotNull(created)
        assertTrue(created.isOwnThread)
        assertEquals(listOf("layout_benchmark.csv"), created.attachments)
    }
}
