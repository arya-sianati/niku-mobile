package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.DeepLinkTarget
import com.niku.app.model.TodoGrouping
import com.niku.app.model.UpdatesFilter
import com.niku.app.state.AppTab
import com.niku.app.state.CourseSection
import com.niku.app.state.NikuStateHolder
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import com.niku.app.util.FixedClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

class Phase110Test {

    private lateinit var state: NikuStateHolder
    private val tz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val testClockMillis: Long = DateMath.atTimeMillis(DayKey(2026, 11, 18), 10, 0, timeZone = tz)

    @Before
    fun setUp() {
        state = NikuStateHolder(
            dataProvider = DemoAcademicRepository(timeZone = tz),
            persistenceStore = InMemoryPersistenceStore(),
            clock = FixedClock(testClockMillis),
            timeZone = tz
        )
    }

    @Test
    fun testDiscussionReplyParticipationAndAutoCompletion() {
        val topicId = "top-4120-1"
        val threadId = "thr-4120-1"

        // Initial state: not participated, not finished
        assertFalse("User should not have posted initially in topic", state.hasUserPostedInTopic(topicId))
        val matchingTask = state.matchingDiscussionTask(topicId)
        assertNotNull("Matching task should be found for topic", matchingTask)
        assertFalse("Discussion task should initially be unfinished", state.isDiscussionTaskFinished(topicId))

        // Student submits a reply to the thread
        val reply = state.addDiscussionPostReply(
            threadId = threadId,
            parentReplyId = null,
            body = "My draft is ready for review with system diagrams."
        )

        assertNotNull(reply)
        assertTrue("User should now be marked as posted in topic", state.hasUserPostedInTopic(topicId))
        assertTrue("Discussion task should now be auto-completed in planner", state.isDiscussionTaskFinished(topicId))

        // Toggle manual completion off and on
        state.toggleDiscussionTaskFinished(topicId)
        assertFalse("Discussion task should be toggled to incomplete", state.isDiscussionTaskFinished(topicId))
        state.toggleDiscussionTaskFinished(topicId)
        assertTrue("Discussion task should be toggled back to completed", state.isDiscussionTaskFinished(topicId))
    }

    @Test
    fun testDeepLinkNavigationForAnnouncementsAndDiscussions() {
        // Deep link to Course Announcement
        val annTarget = DeepLinkTarget.CourseAnnouncements("math-3010", "ann-math3010-1")
        state.navigateDeepLink(annTarget)

        assertEquals(AppTab.COURSES, state.selectedTab)
        assertEquals("math-3010", state.selectedCourseId)
        assertEquals(CourseSection.MORE, state.selectedCourseSection)
        assertEquals(CourseMoreToolKind.ANNOUNCEMENTS, state.activeMoreToolKind)
        assertEquals("ann-math3010-1", state.activeAnnouncementId)

        // Deep link to Course Discussion Thread
        val discTarget = DeepLinkTarget.CourseDiscussion("engl-2100", "top-2100-1", "thr-2100-1")
        state.navigateDeepLink(discTarget)

        assertEquals(AppTab.COURSES, state.selectedTab)
        assertEquals("engl-2100", state.selectedCourseId)
        assertEquals(CourseSection.MORE, state.selectedCourseSection)
        assertEquals(CourseMoreToolKind.DISCUSSIONS, state.activeMoreToolKind)
        assertEquals("top-2100-1", state.activeDiscussionTopicId)
        assertEquals("thr-2100-1", state.activeDiscussionThreadId)
    }

    @Test
    fun testPlannerAndUpdatesFilters() {
        // Planner grouping
        state.setTodoGrouping(TodoGrouping.COURSE)
        assertEquals(TodoGrouping.COURSE, state.persisted.todoGrouping)
        state.setTodoGrouping(TodoGrouping.DUE_DATE)
        assertEquals(TodoGrouping.DUE_DATE, state.persisted.todoGrouping)

        // Show completed toggle
        val initialShow = state.persisted.showCompletedInTodo
        state.setShowCompletedInTodo(!initialShow)
        assertEquals(!initialShow, state.persisted.showCompletedInTodo)

        // Updates filters order
        state.selectUpdatesFilter(UpdatesFilter.ALL)
        assertEquals(UpdatesFilter.ALL, state.updatesFilter)
        state.selectUpdatesFilter(UpdatesFilter.UNREAD)
        assertEquals(UpdatesFilter.UNREAD, state.updatesFilter)
    }
}
