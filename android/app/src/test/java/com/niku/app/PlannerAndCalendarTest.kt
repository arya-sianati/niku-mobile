package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.model.CourseColorToken
import com.niku.app.model.PlannerSegment
import com.niku.app.model.TodoGrouping
import com.niku.app.state.AppTab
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

class PlannerAndCalendarTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val wednesday1300: Long = DateMath.atTimeMillis(DayKey(2026, 11, 11), 13, 0, timeZone = tz)
    private val wednesday2230: Long = DateMath.atTimeMillis(DayKey(2026, 11, 11), 22, 30, timeZone = tz)

    @Test
    fun homePrioritizesOverdueThenEarliestAndSortsFavoriteCoursesFirst() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        val upcoming = state.homeUpcomingTasks(limit = 5)
        assertEquals(5, upcoming.size)
        // First items must be overdue tasks (< wednesday1300)
        assertTrue(upcoming[0].dueAtMillis < wednesday1300)
        assertTrue(upcoming[1].dueAtMillis < wednesday1300)
        // Overdue tasks sorted earliest deadline first, then upcoming tasks sorted earliest first
        val nonOverdue = upcoming.filter { it.dueAtMillis >= wednesday1300 }
        assertEquals(nonOverdue.sortedBy { it.dueAtMillis }, nonOverdue)

        // Opening task detail from Home and toggling completion from Task Detail / Planner updates Home tasks
        val targetTask = upcoming.first()
        state.openTaskDetail(targetTask.id)
        assertEquals(targetTask.id, state.activeTaskId)
        state.toggleManualTaskCompletion(targetTask.id)
        assertTrue(state.isManuallyCompleted(targetTask.id))
        assertFalse(state.homeUpcomingTasks(limit = 5).any { it.id == targetTask.id })
        state.toggleManualTaskCompletion(targetTask.id)
        state.closeTaskDetail()

        // Favorites first: CS 4120 & CS 4300 are default favorites
        val courses = state.currentTermCourses()
        assertEquals(listOf("CS 4120", "CS 4300", "ENGL 2100", "MATH 3010"), courses.map { it.code })

        // Toggling MATH 3010 as favorite & changing color persists and re-orders
        state.toggleCourseFavorite("math-3010")
        state.setCourseColor("math-3010", CourseColorToken.CYAN)
        val reloaded = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)
        assertTrue(reloaded.isCourseFavorite("math-3010"))
        assertEquals(CourseColorToken.CYAN, reloaded.courseColor("math-3010"))
        assertEquals(listOf("CS 4120", "CS 4300", "MATH 3010", "ENGL 2100"), reloaded.currentTermCourses().map { it.code })
    }

    @Test
    fun todoGroupingAndShowCompletedFilteringAndPersonalTaskDefaultTomorrow() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)

        // Default grouping is DUE_DATE and showCompleted is false
        assertEquals(TodoGrouping.DUE_DATE, state.persisted.todoGrouping)
        assertFalse(state.persisted.showCompletedInTodo)

        val dueBuckets = state.todoTasksGrouped()
        assertEquals("Overdue", dueBuckets.first().title)
        assertFalse(dueBuckets.any { it.title == "Completed" })
        // Pre-graded items should be excluded while showCompleted is false
        val allVisibleIds = dueBuckets.flatMap { it.tasks }.map { it.id }
        assertFalse(allVisibleIds.contains("task-cs4120-graded-1"))

        // Turn Show Completed ON
        state.setShowCompletedInTodo(true)
        val withCompleted = state.todoTasksGrouped()
        assertTrue(withCompleted.any { it.title == "Completed" })
        assertTrue(withCompleted.flatMap { it.tasks }.any { it.id == "task-cs4120-graded-1" })

        // Switch grouping to COURSE
        state.setTodoGrouping(TodoGrouping.COURSE)
        val byCourse = state.todoTasksGrouped()
        assertTrue(byCourse.any { it.title.startsWith("CS 4120") })
        assertTrue(byCourse.any { it.title.startsWith("CS 4300") })

        // Personal task defaults to Tomorrow
        val defaultDue = state.defaultNewPersonalTaskDueMillis()
        assertEquals(DayKey(2026, 11, 12), DateMath.dayKeyFor(defaultDue, tz))

        val created = state.createPersonalTask("Pick up textbook", "Library reserve desk", defaultDue)
        assertNotNull(created)
        assertTrue(created!!.isPersonal)

        // Personal task appears in Personal Tasks group & persists across launches
        val withPersonal = state.todoTasksGrouped()
        assertTrue(withPersonal.any { it.title == "Personal Tasks" && it.tasks.any { t -> t.id == created.id } })

        val fresh = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)
        assertEquals(TodoGrouping.COURSE, fresh.persisted.todoGrouping)
        assertTrue(fresh.persisted.showCompletedInTodo)
        assertTrue(fresh.allTasks().any { it.id == created.id })
    }

    @Test
    fun calendarHidesFinishedClassesTodayAndExposesZeroRemainingAndShowsPastGreyed() {
        val store = InMemoryPersistenceStore()
        val today = DayKey(2026, 11, 11) // Wednesday

        // At 1:00 PM Wednesday: 9:00 AM MATH 3010 & 11:00 AM ENGL 2100 are finished; 2:00 PM CS 4300 & 8:00 PM CS 4120 remain
        val middayState = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)
        val remainingMidday = middayState.remainingClassesToday()
        assertEquals(2, remainingMidday.size)
        assertEquals(listOf("CS 4300", "CS 4120"), remainingMidday.map { it.session.courseCode })

        // Calendar respects autoHideFinishedClassesToday = true by default
        assertEquals(2, middayState.classesForCalendarDay(today).size)

        // Turning autoHideFinishedClassesToday OFF shows all 4 Wednesday classes (2 finished + 2 remaining)
        middayState.setAutoHideFinishedClassesToday(false)
        val allWednesdayClasses = middayState.classesForCalendarDay(today)
        assertEquals(4, allWednesdayClasses.size)
        assertEquals(2, allWednesdayClasses.count { it.isFinished })

        // Past date (Tuesday Nov 10): all classes marked finished even when auto-hide is ON
        middayState.setAutoHideFinishedClassesToday(true)
        val tuesdayClasses = middayState.classesForCalendarDay(DayKey(2026, 11, 10))
        assertEquals(4, tuesdayClasses.size)
        assertTrue(tuesdayClasses.all { it.isFinished })

        // Late at night (10:30 PM Wednesday): 0 remaining classes -> remainingClassesToday() is empty (hides Home section)
        val nightState = NikuStateHolder(DemoAcademicRepository(timeZone = tz), InMemoryPersistenceStore(), FixedClock(wednesday2230), tz)
        assertTrue(nightState.remainingClassesToday().isEmpty())
        assertTrue(nightState.classesForCalendarDay(today).isEmpty())
    }

    @Test
    fun calendarDeadlineCountsUpdateAndCompletedTasksStayVisibleOnDay() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)
        val today = DayKey(2026, 11, 11)

        // Today has 2 unfinished tasks: task-cs4120-today & task-cs4300-today
        assertEquals(2, state.deadlineCountForDay(today))
        assertEquals(2, state.tasksForCalendarDay(today).size)

        // Completing one task manually drops numeric deadline count to 1, but task stays visible in tasksForCalendarDay
        state.toggleManualTaskCompletion("task-cs4120-today")
        assertEquals(1, state.deadlineCountForDay(today))
        assertEquals(2, state.tasksForCalendarDay(today).size)

        // 7-day week strip always returns 7 consecutive days starting Sunday
        val weekDays = state.weekDaysForOffset(0)
        assertEquals(7, weekDays.size)
        assertEquals(DayKey(2026, 11, 8), weekDays.first())
        assertEquals(DayKey(2026, 11, 14), weekDays.last())

        // Course deep overview next 3 activities
        state.openCourse("cs-4120", CourseSection.OVERVIEW)
        assertTrue(state.nextUnfinishedActivitiesForCourse("cs-4120", 3).size <= 3)
    }

    @Test
    fun homeSummarySeparatesOverdueAndDueTodayAndRoutesPlannerSegments() {
        val state = NikuStateHolder(
            DemoAcademicRepository(timeZone = tz),
            InMemoryPersistenceStore(),
            FixedClock(wednesday1300),
            tz
        )

        val summary = state.todaySummary()
        assertTrue(summary.overdueCount > 0)
        assertTrue(summary.dueTodayCount > 0)

        state.openPlanner(PlannerSegment.CALENDAR)
        assertEquals(AppTab.PLANNER, state.selectedTab)
        assertEquals(PlannerSegment.CALENDAR, state.plannerSegment)

        state.openPlanner(PlannerSegment.TODO)
        assertEquals(AppTab.PLANNER, state.selectedTab)
        assertEquals(PlannerSegment.TODO, state.plannerSegment)
    }

    @Test
    fun calendarShowWeekendsFiltersVisibleWeekStripWhilePreservingFullWeekHelper() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(
            DemoAcademicRepository(timeZone = tz),
            store,
            FixedClock(wednesday1300),
            tz
        )

        assertTrue(state.persisted.calendarShowWeekends)
        assertEquals(7, state.visibleWeekDaysForOffset(0).size)

        state.setCalendarShowWeekends(false)
        val weekdayStrip = state.visibleWeekDaysForOffset(0)
        assertEquals(5, weekdayStrip.size)
        assertEquals(DayKey(2026, 11, 9), weekdayStrip.first())
        assertEquals(DayKey(2026, 11, 13), weekdayStrip.last())
        assertEquals(7, state.weekDaysForOffset(0).size)

        val reloaded = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(wednesday1300), tz)
        assertFalse(reloaded.persisted.calendarShowWeekends)
        assertEquals(5, reloaded.visibleWeekDaysForOffset(0).size)
    }

    @Test
    fun calendarShowWeekendsFalseClampsWeekendSelectionAndJumpTodayToWeekdays() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(
            DemoAcademicRepository(timeZone = tz),
            store,
            FixedClock(wednesday1300),
            tz
        )

        // Selecting Saturday then hiding weekends clamps back to Friday
        state.selectCalendarDate(DayKey(2026, 11, 14))
        state.setCalendarShowWeekends(false)
        assertEquals(DayKey(2026, 11, 13), state.calendarSelectedDate)

        // Selecting Sunday with weekends enabled, then disabling weekends, clamps forward to Monday
        state.setCalendarShowWeekends(true)
        state.selectCalendarDate(DayKey(2026, 11, 8))
        state.setCalendarShowWeekends(false)
        assertEquals(DayKey(2026, 11, 9), state.calendarSelectedDate)

        // Jumping to today on a weekend when weekends are hidden lands on nearest weekday in the same week
        val saturdayState = NikuStateHolder(
            DemoAcademicRepository(timeZone = tz),
            store,
            FixedClock(DateMath.atTimeMillis(DayKey(2026, 11, 14), 10, 0, timeZone = tz)),
            tz
        )
        assertEquals(DayKey(2026, 11, 13), saturdayState.calendarSelectedDate)
        saturdayState.selectCalendarDate(DayKey(2026, 11, 10))
        saturdayState.jumpCalendarToToday()
        assertEquals(DayKey(2026, 11, 13), saturdayState.calendarSelectedDate)
    }

    @Test
    fun calendarSeparatesAcademicTasksAndRoutesPersonalTasksToExternalEvents() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(
            DemoAcademicRepository(timeZone = tz),
            store,
            FixedClock(wednesday1300),
            tz
        )
        val today = DayKey(2026, 11, 11)

        // Create a personal task due today
        val todayDueMillis = DateMath.atTimeMillis(today, 16, 0, timeZone = tz)
        val personalTask = state.createPersonalTask("Buy groceries", "Milk and coffee", todayDueMillis)!!
        assertTrue(personalTask.isPersonal)
        assertNull(personalTask.courseId)

        // Academic tasks contains ONLY course-related tasks (courseId != null)
        val academicTasks = state.academicTasksForCalendarDay(today)
        assertTrue(academicTasks.isNotEmpty())
        assertTrue(academicTasks.all { it.courseId != null })
        assertFalse(academicTasks.any { it.id == personalTask.id })

        // Personal tasks for day contains personal task (courseId == null)
        val personalTasks = state.personalTasksForCalendarDay(today)
        assertTrue(personalTasks.any { it.id == personalTask.id })
        assertTrue(personalTasks.all { it.courseId == null })

        // External events list is distinct
        val events = state.eventsForCalendarDay(today)
        assertNotNull(events)
    }

    @Test
    fun calendarExpansionStateIsIndependentPerDateAndPersistsWithinSession() {
        val state = NikuStateHolder(
            DemoAcademicRepository(timeZone = tz),
            InMemoryPersistenceStore(),
            FixedClock(wednesday1300),
            tz
        )
        val nov11 = DayKey(2026, 11, 11)
        val nov12 = DayKey(2026, 11, 12)

        // Default: Classes on Nov 11 (midday, 2 remaining) is expanded
        val nov11Classes = state.classesForCalendarDay(nov11)
        val nov11Default = nov11Classes.isNotEmpty() && !nov11Classes.all { it.isFinished }
        assertTrue(nov11Default)
        assertTrue(state.isCalendarSectionExpanded(nov11, "classes", nov11Default))

        // Default: External events is collapsed by default
        assertFalse(state.isCalendarSectionExpanded(nov11, "external-events", false))
        assertFalse(state.isCalendarSectionExpanded(nov12, "external-events", false))

        // Collapse classes on Nov 11
        state.toggleCalendarSection(nov11, "classes", nov11Default)
        assertFalse(state.isCalendarSectionExpanded(nov11, "classes", nov11Default))

        // Nov 12 classes expansion is independent and unaffected!
        val nov12Classes = state.classesForCalendarDay(nov12)
        val nov12Default = nov12Classes.isNotEmpty() && !nov12Classes.all { it.isFinished }
        assertTrue(state.isCalendarSectionExpanded(nov12, "classes", nov12Default))

        // Expand external events on Nov 11
        state.toggleCalendarSection(nov11, "external-events", false)
        assertTrue(state.isCalendarSectionExpanded(nov11, "external-events", false))
        // Nov 12 external events remains collapsed
        assertFalse(state.isCalendarSectionExpanded(nov12, "external-events", false))
    }
}
