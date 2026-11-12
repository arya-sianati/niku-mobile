package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.data.ReminderPlanResult
import com.niku.app.data.ReminderScheduler
import com.niku.app.model.AcademicTask
import com.niku.app.model.DeepLinkTarget
import com.niku.app.model.NotificationFilterMode
import com.niku.app.model.NotificationSettings
import com.niku.app.model.TaskKind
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
import org.junit.Test
import java.util.TimeZone

class UpdatesAndReminderTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val wednesday1000: Long = DateMath.atTimeMillis(DayKey(2026, 11, 11), 10, 0, timeZone = tz)

    @Test
    fun notificationsGroupDuplicatesNewestFirstAndMarkReadOnlyWhenOpened() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1000), tz)

        // Fresh launch starts on UNREAD
        assertEquals(UpdatesFilter.UNREAD, state.updatesFilter)
        val initialUnread = state.unreadNotificationCount()
        assertEquals(8, initialUnread)

        // Viewing grouped notifications does NOT mark anything read
        val groups = state.groupedNotifications()
        // 8 notifications -> 2 duplicate pairs -> 6 grouped entries
        assertEquals(6, groups.size)
        assertEquals(initialUnread, state.unreadNotificationCount())

        // Verify newest-first ordering
        for (i in 0 until groups.lastIndex) {
            assertTrue(groups[i].latest.createdAtMillis >= groups[i + 1].latest.createdAtMillis)
        }

        // Verify duplicate CS 4120 Week 9 Slides group contains 2 items
        val slidesGroup = groups.first { it.contentKey == "content:cs4120:week9-slides" }
        assertEquals(2, slidesGroup.items.size)
        assertTrue(slidesGroup.hasUnread)

        // Opening that group marks BOTH grouped notifications read and deep-links to Course Content
        state.openNotificationGroup(slidesGroup)
        assertEquals(6, state.unreadNotificationCount())
        assertEquals(AppTab.COURSES, state.selectedTab)
        assertEquals("cs-4120", state.selectedCourseId)
        assertEquals(CourseSection.CONTENT, state.selectedCourseSection)
        assertEquals("item-cs4120-slides", state.highlightedContentItemId)

        // In UNREAD filter, opened group is removed; switching to ALL shows it as read
        assertFalse(state.groupedNotifications().any { it.contentKey == "content:cs4120:week9-slides" })
        state.selectUpdatesFilter(UpdatesFilter.ALL)
        val inAll = state.groupedNotifications().first { it.contentKey == "content:cs4120:week9-slides" }
        assertFalse(inAll.hasUnread)

        // Task deep link opens Task Detail
        val benchGroup = state.groupedNotifications().first { it.contentKey == "task:cs4300:bench" }
        state.openNotificationGroup(benchGroup)
        assertEquals("task-cs4300-bench", state.activeTaskId)
        assertTrue(benchGroup.latest.deepLinkTarget is DeepLinkTarget.TaskDetail)

        // Mark All as Read zeroes unread badge
        state.markAllNotificationsRead()
        assertEquals(0, state.unreadNotificationCount())

        // Important-only filter mode hides non-important groups
        state.updateNotificationSettings { it.copy(filterMode = NotificationFilterMode.IMPORTANT_ONLY) }
        assertTrue(state.groupedNotifications().all { it.latest.isImportant })
    }

    @Test
    fun reminderSchedulerNeverSchedulesAfterDeadlineAndAvoidsQuietHours() {
        val defaultSettings = NotificationSettings() // 8:00 AM preferred, 22:00-07:00 quiet hours
        assertEquals(8, defaultSettings.preferredReminderHour)
        assertEquals(0, defaultSettings.preferredReminderMinute)
        assertEquals(22, defaultSettings.quietHoursStartHour)
        assertEquals(7, defaultSettings.quietHoursEndHour)

        // 1. Past deadline -> Skipped (NEVER after deadline)
        val pastTask = AcademicTask(
            id = "t-past",
            courseId = "cs-4120",
            courseCode = "CS 4120",
            title = "Past Task",
            description = "",
            kind = TaskKind.ASSIGNMENT,
            dueAtMillis = wednesday1000 - 60_000L
        )
        val pastResult = ReminderScheduler.planReminderForTask(pastTask, defaultSettings, wednesday1000, false, tz)
        assertTrue(pastResult is ReminderPlanResult.Skipped)

        // 2. Future evening deadline (Nov 13, 11:59 PM) -> Scheduled at 8:00 AM Nov 13 (< deadline)
        val futureDue = DateMath.atTimeMillis(DayKey(2026, 11, 13), 23, 59, timeZone = tz)
        val futureTask = pastTask.copy(id = "t-future", title = "Future Lab", dueAtMillis = futureDue)
        val futureResult = ReminderScheduler.planReminderForTask(futureTask, defaultSettings, wednesday1000, false, tz)
        assertTrue(futureResult is ReminderPlanResult.Scheduled)
        val scheduledFuture = futureResult as ReminderPlanResult.Scheduled
        assertTrue(scheduledFuture.triggerAtMillis < futureDue)
        assertEquals(DayKey(2026, 11, 13), DateMath.dayKeyFor(scheduledFuture.triggerAtMillis, tz))
        assertEquals(8, DateMath.timeOfDayFor(scheduledFuture.triggerAtMillis, tz).hour)
        assertFalse(ReminderScheduler.isInQuietHours(scheduledFuture.triggerAtMillis, defaultSettings, tz))

        // 3. Early morning deadline (Nov 13, 6:30 AM) -> 8 AM Nov 13 would be AFTER deadline, so schedules Nov 12 at 8:00 AM!
        val earlyMorningDue = DateMath.atTimeMillis(DayKey(2026, 11, 13), 6, 30, timeZone = tz)
        val earlyTask = pastTask.copy(id = "t-early", title = "Early Quiz", dueAtMillis = earlyMorningDue)
        val earlyResult = ReminderScheduler.planReminderForTask(earlyTask, defaultSettings, wednesday1000, false, tz)
        assertTrue(earlyResult is ReminderPlanResult.Scheduled)
        val scheduledEarly = earlyResult as ReminderPlanResult.Scheduled
        assertTrue(scheduledEarly.triggerAtMillis < earlyMorningDue)
        assertEquals(DayKey(2026, 11, 12), DateMath.dayKeyFor(scheduledEarly.triggerAtMillis, tz))

        // 4. Preferred time inside quiet hours (23:30) with same-night 23:55 deadline -> shifts BEFORE quiet hours (21:55), NEVER after deadline!
        val lateNightSettings = defaultSettings.copy(preferredReminderHour = 23, preferredReminderMinute = 30)
        val tonightDue = DateMath.atTimeMillis(DayKey(2026, 11, 11), 23, 55, timeZone = tz)
        val tonightTask = pastTask.copy(id = "t-tonight", title = "Tonight Submission", dueAtMillis = tonightDue)
        val tonightResult = ReminderScheduler.planReminderForTask(tonightTask, lateNightSettings, wednesday1000, false, tz)
        assertTrue(tonightResult is ReminderPlanResult.Scheduled)
        val scheduledTonight = tonightResult as ReminderPlanResult.Scheduled
        assertTrue(scheduledTonight.adjustedForQuietHours)
        assertTrue(scheduledTonight.triggerAtMillis < tonightDue)
        assertFalse(ReminderScheduler.isInQuietHours(scheduledTonight.triggerAtMillis, lateNightSettings, tz))
        assertEquals(21, DateMath.timeOfDayFor(scheduledTonight.triggerAtMillis, tz).hour)

        // 5. Window completely inside quiet hours (now = 22:30, due = 02:00 next day) -> Skipped cleanly
        val lateNow = DateMath.atTimeMillis(DayKey(2026, 11, 11), 22, 30, timeZone = tz)
        val twoAmDue = DateMath.atTimeMillis(DayKey(2026, 11, 12), 2, 0, timeZone = tz)
        val midnightTask = pastTask.copy(id = "t-midnight", title = "2 AM Window", dueAtMillis = twoAmDue)
        val impossibleResult = ReminderScheduler.planReminderForTask(midnightTask, defaultSettings, lateNow, false, tz)
        assertTrue(impossibleResult is ReminderPlanResult.Skipped)

        // 6. Demo preview builds clean LocalReminderPreview from state holder
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), InMemoryPersistenceStore(), FixedClock(wednesday1000), tz)
        val preview = state.triggerDemoReminderPreview()
        assertNotNull(preview)
        assertNotNull(state.activeReminderPreview)
    }
}
