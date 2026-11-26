package com.niku.app

import com.niku.app.data.AcademicUpdateDeliverySpec
import com.niku.app.data.DeliveryRequest
import com.niku.app.data.DeliveryValidationResult
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.data.PersistedStateCodec
import com.niku.app.data.ReminderScheduler
import com.niku.app.data.ScheduledReminderKind
import com.niku.app.data.SnoozeEvaluation
import com.niku.app.model.AcademicNotification
import com.niku.app.model.AcademicTask
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.CourseNotificationPreference
import com.niku.app.model.DeepLinkTarget
import com.niku.app.model.NotificationCategory
import com.niku.app.model.NotificationSettings
import com.niku.app.model.PersistedAppState
import com.niku.app.model.TaskKind
import com.niku.app.model.TaskReminderOverride
import com.niku.app.platform.HapticPolicy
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

class AdvancedRemindersV022Test {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val baseNow: Long = DateMath.atTimeMillis(DayKey(2026, 11, 11), 10, 0, timeZone = tz)

    private fun makeTask(
        id: String,
        kind: TaskKind = TaskKind.ASSIGNMENT,
        dueAtMillis: Long,
        courseId: String? = "cs-4120",
        courseCode: String? = "CS 4120",
        title: String = "Task $id",
        brightspaceStatus: BrightspaceSubmissionStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED
    ) = AcademicTask(
        id = id,
        courseId = courseId,
        courseCode = courseCode,
        title = title,
        description = "",
        kind = kind,
        dueAtMillis = dueAtMillis,
        brightspaceStatus = brightspaceStatus
    )

    @Test
    fun test01_defaultOffsetsPerActivityType() {
        val settings = NotificationSettings(morningSummaryEnabled = false)
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 20), 14, 0, timeZone = tz)

        fun offsetsFor(kind: TaskKind): List<Long> {
            val task = makeTask("t-${kind.name}", kind = kind, dueAtMillis = due)
            val schedule = ReminderScheduler.reconcileSchedule(
                tasks = listOf(task),
                settings = settings,
                nowMillis = baseNow,
                isTaskCompleted = { false },
                timeZone = tz
            )
            return schedule.specs.map { (due - it.fireAtMillis) / 60_000L }
        }

        assertEquals(listOf(120L), offsetsFor(TaskKind.ASSIGNMENT))
        assertEquals(listOf(120L), offsetsFor(TaskKind.DISCUSSION))
        assertEquals(listOf(1440L, 120L), offsetsFor(TaskKind.QUIZ))
        assertEquals(listOf(10080L, 1440L, 120L), offsetsFor(TaskKind.EXAM))
        assertEquals(listOf(10080L, 1440L, 120L), offsetsFor(TaskKind.PROJECT))
    }

    @Test
    fun test02_customizingPerTypeOffsetsUpdatesScheduleDeterministically() {
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 20), 14, 0, timeZone = tz)
        val task = makeTask("t-custom-type", kind = TaskKind.ASSIGNMENT, dueAtMillis = due)
        val customMap = NotificationSettings.defaultTypeOffsetsMinutes().toMutableMap().apply {
            put(TaskKind.ASSIGNMENT, listOf(1440, 360, 60))
        }
        val settings = NotificationSettings(
            morningSummaryEnabled = false,
            typeOffsetsMinutes = customMap
        )
        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(task),
            settings = settings,
            nowMillis = baseNow,
            isTaskCompleted = { false },
            timeZone = tz
        )
        val offsets = schedule.specs.map { (due - it.fireAtMillis) / 60_000L }
        assertEquals(listOf(1440L, 360L, 60L), offsets)
    }

    @Test
    fun test03_morningSummarySchedulesAtDefaultAndCustomTimeWhenUnfinishedExist() {
        val nowMorning = DateMath.atTimeMillis(DayKey(2026, 11, 11), 7, 0, timeZone = tz)
        val dueToday = DateMath.atTimeMillis(DayKey(2026, 11, 11), 17, 0, timeZone = tz)
        val task = makeTask("t-today", dueAtMillis = dueToday)

        val defaultSettings = NotificationSettings(deadlineRemindersEnabled = false)
        val defaultSchedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(task),
            settings = defaultSettings,
            nowMillis = nowMorning,
            isTaskCompleted = { false },
            timeZone = tz
        )
        val summary = defaultSchedule.specs.single { it.kind == ScheduledReminderKind.MORNING_SUMMARY }
        assertEquals(8, DateMath.timeOfDayFor(summary.fireAtMillis, tz).hour)
        assertEquals(0, DateMath.timeOfDayFor(summary.fireAtMillis, tz).minute)

        val customSettings = defaultSettings.copy(morningSummaryHour = 9, morningSummaryMinute = 15)
        val customSchedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(task),
            settings = customSettings,
            nowMillis = nowMorning,
            isTaskCompleted = { false },
            timeZone = tz
        )
        val customSummary = customSchedule.specs.single { it.kind == ScheduledReminderKind.MORNING_SUMMARY }
        assertEquals(9, DateMath.timeOfDayFor(customSummary.fireAtMillis, tz).hour)
        assertEquals(15, DateMath.timeOfDayFor(customSummary.fireAtMillis, tz).minute)
    }

    @Test
    fun test04_morningSummarySuppressedWhenZeroUnfinishedItemsNeedAttention() {
        val nowMorning = DateMath.atTimeMillis(DayKey(2026, 11, 11), 7, 0, timeZone = tz)
        val dueToday = DateMath.atTimeMillis(DayKey(2026, 11, 11), 17, 0, timeZone = tz)
        val farFuture = DateMath.atTimeMillis(DayKey(2026, 12, 10), 17, 0, timeZone = tz)

        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(
                makeTask("t-done", dueAtMillis = dueToday),
                makeTask("t-far", dueAtMillis = farFuture)
            ),
            settings = NotificationSettings(deadlineRemindersEnabled = false),
            nowMillis = nowMorning,
            isTaskCompleted = { it.id == "t-done" },
            timeZone = tz
        )
        assertTrue(schedule.specs.none { it.kind == ScheduledReminderKind.MORNING_SUMMARY })
    }

    @Test
    fun test05_overdueTasksAppearOnlyInMorningSummaryNeverAsDaytimeNags() {
        val nowMorning = DateMath.atTimeMillis(DayKey(2026, 11, 11), 7, 0, timeZone = tz)
        val overdueDue = DateMath.atTimeMillis(DayKey(2026, 11, 10), 17, 0, timeZone = tz)
        val overdueTask = makeTask("t-overdue", dueAtMillis = overdueDue)

        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(overdueTask),
            settings = NotificationSettings(),
            nowMillis = nowMorning,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertEquals(1, schedule.specs.size)
        assertEquals(ScheduledReminderKind.MORNING_SUMMARY, schedule.specs.single().kind)
        assertTrue(schedule.specs.single().body.contains("1 overdue"))
    }

    @Test
    fun test06_manualCompletionSuppressesRemindersWithoutMutatingBrightspaceStatus() {
        val clock = FixedClock(baseNow)
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), InMemoryPersistenceStore(), clock, tz)
        val target = state.allTasks().first { !it.isPersonal && it.dueAtMillis > baseNow && !state.isTaskFinishedInPlanner(it) }
        val beforeStatus = state.effectiveBrightspaceStatus(target)

        assertTrue(state.scheduledNotificationSpecs().any { target.id in it.taskIds })
        state.toggleManualTaskCompletion(target.id)

        assertFalse(state.scheduledNotificationSpecs().any {
            it.kind != ScheduledReminderKind.MORNING_SUMMARY && target.id in it.taskIds
        })
        assertEquals(beforeStatus, state.effectiveBrightspaceStatus(target))
    }

    @Test
    fun test07_officialSubmissionSuppressesAndCompletionReversalRestores() {
        val clock = FixedClock(baseNow)
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), InMemoryPersistenceStore(), clock, tz)
        val target = state.allTasks().first { !it.isPersonal && it.dueAtMillis > baseNow + 3 * 3_600_000L && !state.isTaskFinishedInPlanner(it) }

        // Manual toggle off & on restores
        state.toggleManualTaskCompletion(target.id)
        assertFalse(state.scheduledNotificationSpecs().any {
            it.kind != ScheduledReminderKind.MORNING_SUMMARY && target.id in it.taskIds
        })
        state.toggleManualTaskCompletion(target.id)
        assertTrue(state.scheduledNotificationSpecs().any {
            it.kind != ScheduledReminderKind.MORNING_SUMMARY && target.id in it.taskIds
        })

        // Official submission suppresses
        state.submitTaskToBrightspace(target.id, "Final PDF")
        assertEquals(BrightspaceSubmissionStatus.SUBMITTED, state.effectiveBrightspaceStatus(target))
        assertFalse(state.scheduledNotificationSpecs().any {
            it.kind != ScheduledReminderKind.MORNING_SUMMARY && target.id in it.taskIds
        })
    }

    @Test
    fun test08_pastDeadlineAndAlreadyPastOffsetsAreSkipped() {
        val dueInOneHour = baseNow + 60 * 60_000L
        val quiz = makeTask("t-quiz-soon", kind = TaskKind.QUIZ, dueAtMillis = dueInOneHour)
        val past = makeTask("t-past", kind = TaskKind.ASSIGNMENT, dueAtMillis = baseNow - 60_000L)

        // Quiz has 24h & 2h offsets; both are in the past relative to baseNow -> no deadline reminders
        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(quiz, past),
            settings = NotificationSettings(morningSummaryEnabled = false),
            nowMillis = baseNow,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertTrue(schedule.specs.isEmpty())
    }

    @Test
    fun test09_reminderNeverScheduledAtOrAfterDeadline() {
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 15), 14, 0, timeZone = tz)
        val task = makeTask("t-exact-guard", dueAtMillis = due)
        val override = TaskReminderOverride(exactReminderAtMillis = due) // exact == dueAt -> must be rejected
        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(task),
            settings = NotificationSettings(morningSummaryEnabled = false),
            nowMillis = baseNow,
            isTaskCompleted = { false },
            taskOverrides = mapOf(task.id to override),
            timeZone = tz
        )
        assertTrue(schedule.specs.isEmpty())
    }

    @Test
    fun test10_quietHoursOvernightShiftsReminderEarlierWhileStayingBeforeDueAt() {
        // Due at 01:30 AM -> 2h before is 23:30 (inside 22:00-07:00) -> shifts to 21:55
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 12), 1, 30, timeZone = tz)
        val task = makeTask("t-quiet", dueAtMillis = due)
        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(task),
            settings = NotificationSettings(morningSummaryEnabled = false),
            nowMillis = baseNow,
            isTaskCompleted = { false },
            timeZone = tz
        )
        val spec = schedule.specs.single()
        assertTrue(spec.adjustedForQuietHours)
        assertTrue(spec.fireAtMillis < due)
        assertFalse(ReminderScheduler.isInQuietHours(spec.fireAtMillis, NotificationSettings(), tz))
        val tod = DateMath.timeOfDayFor(spec.fireAtMillis, tz)
        assertEquals(21, tod.hour)
        assertEquals(55, tod.minute)
    }

    @Test
    fun test11_quietHoursSkipsWhenShiftedTimeIsInPast() {
        val lateNow = DateMath.atTimeMillis(DayKey(2026, 11, 11), 22, 10, timeZone = tz)
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 12), 1, 30, timeZone = tz)
        val task = makeTask("t-quiet-past", dueAtMillis = due)
        // 2h before = 23:30 -> shifted = 21:55 which is <= lateNow (22:10) -> skipped!
        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(task),
            settings = NotificationSettings(morningSummaryEnabled = false),
            nowMillis = lateNow,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertTrue(schedule.specs.isEmpty())
    }

    @Test
    fun test12_quietHoursDisabledAllowsSchedulingDuring2200To0700() {
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 12), 1, 30, timeZone = tz)
        val task = makeTask("t-quiet-off", dueAtMillis = due)
        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(task),
            settings = NotificationSettings(morningSummaryEnabled = false, quietHoursEnabled = false),
            nowMillis = baseNow,
            isTaskCompleted = { false },
            timeZone = tz
        )
        val spec = schedule.specs.single()
        assertFalse(spec.adjustedForQuietHours)
        assertEquals(23, DateMath.timeOfDayFor(spec.fireAtMillis, tz).hour)
        assertEquals(30, DateMath.timeOfDayFor(spec.fireAtMillis, tz).minute)
    }

    @Test
    fun test13_dstSpringForwardAndFallBackPreserveWallClockMorningSummaryAndQuietHours() {
        // America/Chicago spring-forward: 2026-03-08 02:00 -> 03:00
        val beforeSpring = DateMath.atTimeMillis(DayKey(2026, 3, 7), 18, 0, timeZone = tz)
        val afterSpringDue = DateMath.atTimeMillis(DayKey(2026, 3, 8), 18, 0, timeZone = tz)
        val springTask = makeTask("t-spring", dueAtMillis = afterSpringDue)
        val springSchedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(springTask),
            settings = NotificationSettings(deadlineRemindersEnabled = false),
            nowMillis = beforeSpring,
            isTaskCompleted = { false },
            timeZone = tz
        )
        val springSummary = springSchedule.specs.single()
        assertEquals(DayKey(2026, 3, 8), DateMath.dayKeyFor(springSummary.fireAtMillis, tz))
        assertEquals(8, DateMath.timeOfDayFor(springSummary.fireAtMillis, tz).hour)

        // America/Chicago fall-back: 2026-11-01 02:00 -> 01:00
        val beforeFall = DateMath.atTimeMillis(DayKey(2026, 10, 31), 18, 0, timeZone = tz)
        val afterFallDue = DateMath.atTimeMillis(DayKey(2026, 11, 1), 18, 0, timeZone = tz)
        val fallTask = makeTask("t-fall", dueAtMillis = afterFallDue)
        val fallSchedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(fallTask),
            settings = NotificationSettings(deadlineRemindersEnabled = false),
            nowMillis = beforeFall,
            isTaskCompleted = { false },
            timeZone = tz
        )
        val fallSummary = fallSchedule.specs.single()
        assertEquals(DayKey(2026, 11, 1), DateMath.dayKeyFor(fallSummary.fireAtMillis, tz))
        assertEquals(8, DateMath.timeOfDayFor(fallSummary.fireAtMillis, tz).hour)
    }

    @Test
    fun test14_timezoneChangeReconciliationShiftsSchedulesToNewTimezone() {
        val clock = FixedClock(baseNow)
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), InMemoryPersistenceStore(), clock, tz)
        val chicagoSummary = state.scheduledNotificationSpecs()
            .first { it.kind == ScheduledReminderKind.MORNING_SUMMARY }

        val pacific = TimeZone.getTimeZone("America/Los_Angeles")
        state.updateTimeZone(pacific)
        val pacificSummary = state.scheduledNotificationSpecs()
            .first { it.kind == ScheduledReminderKind.MORNING_SUMMARY }

        assertEquals(8, DateMath.timeOfDayFor(pacificSummary.fireAtMillis, pacific).hour)
        assertTrue(pacificSummary.fireAtMillis > chicagoSummary.fireAtMillis)
    }

    @Test
    fun test15_groupingOnCoalescesIdenticalDueAtAndFireAt() {
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 15), 18, 0, timeZone = tz)
        val t1 = makeTask("t1", dueAtMillis = due, courseCode = "CS 4120", title = "Lab 3")
        val t2 = makeTask("t2", dueAtMillis = due, courseCode = "MATH 3010", title = "Homework 4")
        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(t1, t2),
            settings = NotificationSettings(morningSummaryEnabled = false, groupSimultaneousReminders = true),
            nowMillis = baseNow,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertEquals(1, schedule.specs.size)
        val grouped = schedule.specs.single()
        assertEquals(ScheduledReminderKind.GROUPED_DEADLINE, grouped.kind)
        assertTrue(grouped.title.contains("2 activities due"))
        assertEquals("planner:todo", grouped.deepLinkRoute)
    }

    @Test
    fun test16_groupingOffEmitsSeparateNotificationsForIdenticalDueAt() {
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 15), 18, 0, timeZone = tz)
        val t1 = makeTask("t1", dueAtMillis = due, courseCode = "CS 4120", title = "Lab 3")
        val t2 = makeTask("t2", dueAtMillis = due, courseCode = "MATH 3010", title = "Homework 4")
        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(t1, t2),
            settings = NotificationSettings(morningSummaryEnabled = false, groupSimultaneousReminders = false),
            nowMillis = baseNow,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertEquals(2, schedule.specs.size)
        assertTrue(schedule.specs.all { it.kind == ScheduledReminderKind.DEADLINE_OFFSET })
    }

    @Test
    fun test17_groupReconciliationUpdatesCountOrUngroupsToSingleTaskDetail() {
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 15), 18, 0, timeZone = tz)
        val t1 = makeTask("t1", dueAtMillis = due, title = "Lab 3")
        val t2 = makeTask("t2", dueAtMillis = due, title = "Quiz 2")
        val t3 = makeTask("t3", dueAtMillis = due, title = "Essay 1")
        val settings = NotificationSettings(morningSummaryEnabled = false, groupSimultaneousReminders = true)

        val three = ReminderScheduler.reconcileSchedule(
            tasks = listOf(t1, t2, t3),
            settings = settings,
            nowMillis = baseNow,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertEquals(ScheduledReminderKind.GROUPED_DEADLINE, three.specs.single().kind)
        assertTrue(three.specs.single().title.startsWith("3 activities due"))

        val two = ReminderScheduler.reconcileSchedule(
            tasks = listOf(t1, t2, t3),
            settings = settings,
            nowMillis = baseNow,
            isTaskCompleted = { it.id == "t3" },
            timeZone = tz
        )
        assertEquals(ScheduledReminderKind.GROUPED_DEADLINE, two.specs.single().kind)
        assertTrue(two.specs.single().title.startsWith("2 activities due"))

        val one = ReminderScheduler.reconcileSchedule(
            tasks = listOf(t1, t2, t3),
            settings = settings,
            nowMillis = baseNow,
            isTaskCompleted = { it.id == "t2" || it.id == "t3" },
            timeZone = tz
        )
        assertEquals(ScheduledReminderKind.DEADLINE_OFFSET, one.specs.single().kind)
        assertEquals("task:t1", one.specs.single().deepLinkRoute)
    }

    @Test
    fun test18_snoozeSucceedsWhenValidAndRejectsPastDeadlineOrQuietHours() {
        val settings = NotificationSettings()
        val dueLater = DateMath.atTimeMillis(DayKey(2026, 11, 11), 15, 0, timeZone = tz)
        val task = makeTask("t-snooze", dueAtMillis = dueLater)

        val valid15 = ReminderScheduler.evaluateSnooze(task, 15, baseNow, settings, false, tz)
        assertTrue(valid15 is SnoozeEvaluation.Valid)

        val dueSoon = baseNow + 20 * 60_000L
        val soonTask = makeTask("t-soon", dueAtMillis = dueSoon)
        val rejectedPastDue = ReminderScheduler.evaluateSnooze(soonTask, 30, baseNow, settings, false, tz)
        assertTrue(rejectedPastDue is SnoozeEvaluation.Rejected)

        val lateNow = DateMath.atTimeMillis(DayKey(2026, 11, 11), 21, 50, timeZone = tz)
        val midnightTask = makeTask("t-night", dueAtMillis = DateMath.atTimeMillis(DayKey(2026, 11, 12), 2, 0, timeZone = tz))
        val rejectedQuiet = ReminderScheduler.evaluateSnooze(midnightTask, 30, lateNow, settings, false, tz)
        assertTrue(rejectedQuiet is SnoozeEvaluation.Rejected)
    }

    @Test
    fun test19_perCourseMuteAndPerTaskOverrideBehavior() {
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 15), 18, 0, timeZone = tz)
        val mutedCourseTask = makeTask("t-muted-course", courseId = "cs-4120", dueAtMillis = due)
        val otherTask = makeTask("t-other", courseId = "math-3010", dueAtMillis = due)

        val coursePrefs = mapOf("cs-4120" to CourseNotificationPreference(isMuted = true))
        val taskOverrides = mapOf("t-other" to TaskReminderOverride(customOffsetsMinutes = listOf(180)))

        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(mutedCourseTask, otherTask),
            settings = NotificationSettings(morningSummaryEnabled = false),
            nowMillis = baseNow,
            isTaskCompleted = { false },
            taskOverrides = taskOverrides,
            coursePreferences = coursePrefs,
            timeZone = tz
        )
        assertEquals(1, schedule.specs.size)
        assertEquals(listOf("t-other"), schedule.specs.single().taskIds)
        assertEquals(due - 180 * 60_000L, schedule.specs.single().fireAtMillis)

        // Muted course also suppresses academic updates
        val notif = AcademicNotification(
            id = "n1",
            courseId = "cs-4120",
            courseCode = "CS 4120",
            title = "Grade Posted",
            message = "95/100",
            category = NotificationCategory.GRADE,
            isImportant = true,
            createdAtMillis = baseNow,
            contentKey = "grade:1",
            deepLinkTarget = DeepLinkTarget.CourseGrades("cs-4120")
        )
        assertFalse(ReminderScheduler.shouldSurfaceUpdate(notif, NotificationSettings(), coursePrefs))
    }

    @Test
    fun test20_masterToggleOffLockScreenPrivacyAndSafeDeepLinkFallback() {
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 15), 18, 0, timeZone = tz)
        val task = makeTask("t-master", dueAtMillis = due)
        val offSchedule = ReminderScheduler.reconcileSchedule(
            tasks = listOf(task),
            settings = NotificationSettings(enabled = false),
            nowMillis = baseNow,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertTrue(offSchedule.specs.isEmpty())

        // Lock Screen privacy redacts grade score & feedback
        val gradeNotif = AcademicNotification(
            id = "n-grade",
            courseId = "cs-4120",
            courseCode = "CS 4120",
            title = "Midterm Grade: 94/100",
            message = "Strong proof on Q3.",
            category = NotificationCategory.GRADE,
            isImportant = true,
            createdAtMillis = baseNow,
            contentKey = "grade:midterm",
            deepLinkTarget = DeepLinkTarget.CourseGrades("cs-4120")
        )
        val (pubTitle, pubBody) = ReminderScheduler.redactUpdateForLockScreen(gradeNotif, hideSensitiveDetails = true)
        assertFalse(pubTitle.contains("94"))
        assertFalse(pubBody.contains("Strong proof"))

        // Missing deep-link target falls back safely without crashing
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), InMemoryPersistenceStore(), FixedClock(baseNow), tz)
        state.handleNotificationDeepLinkRoute("task:non-existent-id-999")
        assertNull(state.activeTaskId)
        assertEquals(AppTab.PLANNER, state.selectedTab)
        assertNotNull(state.statusBannerMessage)
    }

    @Test
    fun test21_v021PersistenceMigrationAndHapticsToggle() {
        // Legacy v0.2.1 JSON without any v0.2.2 keys
        val legacyJson = """
            {
              "plannerLastSegment": "CALENDAR",
              "notificationSettings": {
                "enabled": true,
                "filterMode": "IMPORTANT_ONLY",
                "deadlineRemindersEnabled": true,
                "preferredReminderHour": 9,
                "preferredReminderMinute": 30,
                "quietHoursEnabled": true,
                "quietHoursStartHour": 22,
                "quietHoursStartMinute": 0,
                "quietHoursEndHour": 7,
                "quietHoursEndMinute": 0
              }
            }
        """.trimIndent()

        val decoded = PersistedStateCodec.decode(legacyJson)
        assertTrue(decoded.hapticsEnabled)
        assertEquals(9, decoded.notificationSettings.morningSummaryHour)
        assertEquals(30, decoded.notificationSettings.morningSummaryMinute)
        assertTrue(decoded.notificationSettings.groupSimultaneousReminders)
        assertTrue(decoded.notificationSettings.hideSensitiveLockScreenDetails)
        assertFalse(decoded.notificationSettings.classRemindersEnabled)

        // Round-trip hapticsEnabled = false
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), store, FixedClock(baseNow), tz)
        assertTrue(HapticPolicy.shouldTrigger(state.persisted.hapticsEnabled))
        state.setHapticsEnabled(false)
        assertFalse(HapticPolicy.shouldTrigger(state.persisted.hapticsEnabled))

        val reloaded = PersistedStateCodec.decode(store.readString(PersistedStateCodec.STORAGE_KEY))
        assertFalse(reloaded.hapticsEnabled)
    }

    @Test
    fun test22_deliveryValidationSuppressesInvalidOrDelayedReminders() {
        val due = DateMath.atTimeMillis(DayKey(2026, 11, 15), 14, 0, timeZone = tz)
        val task = makeTask("t-val", dueAtMillis = due)
        val settings = NotificationSettings(morningSummaryEnabled = false)
        val spec = ReminderScheduler.reconcileSchedule(
            tasks = listOf(task),
            settings = settings,
            nowMillis = baseNow,
            isTaskCompleted = { false },
            timeZone = tz
        ).specs.single()

        val request = DeliveryRequest(
            specId = spec.id,
            kind = spec.kind,
            scheduledFireAtMillis = spec.fireAtMillis,
            scheduledDueAtMillis = spec.dueAtMillis,
            taskIds = spec.taskIds
        )

        // Valid at fire time
        val valid = ReminderScheduler.validateDelivery(
            request = request,
            tasks = listOf(task),
            settings = settings,
            nowMillis = spec.fireAtMillis,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertTrue(valid is DeliveryValidationResult.Deliver)

        // Suppressed when task manually completed or submitted
        val completed = ReminderScheduler.validateDelivery(
            request = request,
            tasks = listOf(task),
            settings = settings,
            nowMillis = spec.fireAtMillis,
            isTaskCompleted = { true },
            timeZone = tz
        )
        assertTrue(completed is DeliveryValidationResult.Suppress)

        // Suppressed when task removed
        val removed = ReminderScheduler.validateDelivery(
            request = request,
            tasks = emptyList(),
            settings = settings,
            nowMillis = spec.fireAtMillis,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertTrue(removed is DeliveryValidationResult.Suppress)

        // Suppressed when dueAt changed (obsolete deadline)
        val movedTask = task.copy(dueAtMillis = due + 3_600_000L)
        val obsolete = ReminderScheduler.validateDelivery(
            request = request,
            tasks = listOf(movedTask),
            settings = settings,
            nowMillis = spec.fireAtMillis,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertTrue(obsolete is DeliveryValidationResult.Suppress)

        // Suppressed when course muted
        val mutedCourse = ReminderScheduler.validateDelivery(
            request = request,
            tasks = listOf(task),
            settings = settings,
            nowMillis = spec.fireAtMillis,
            isTaskCompleted = { false },
            coursePreferences = mapOf("cs-4120" to CourseNotificationPreference(isMuted = true)),
            timeZone = tz
        )
        assertTrue(mutedCourse is DeliveryValidationResult.Suppress)

        // Suppressed when deadline category disabled or master disabled
        val disabledCategory = ReminderScheduler.validateDelivery(
            request = request,
            tasks = listOf(task),
            settings = settings.copy(deadlineRemindersEnabled = false),
            nowMillis = spec.fireAtMillis,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertTrue(disabledCategory is DeliveryValidationResult.Suppress)

        // Suppressed when OS delivers late past deadline
        val pastDeadline = ReminderScheduler.validateDelivery(
            request = request,
            tasks = listOf(task),
            settings = settings,
            nowMillis = due + 60_000L,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertTrue(pastDeadline is DeliveryValidationResult.Suppress)

        // Suppressed when OS delivers late during active Quiet Hours (e.g. 22:30)
        val nightDue = DateMath.atTimeMillis(DayKey(2026, 11, 16), 2, 0, timeZone = tz)
        val nightTask = makeTask("t-night-delay", dueAtMillis = nightDue)
        val nightSpec = ReminderScheduler.reconcileSchedule(
            tasks = listOf(nightTask),
            settings = settings,
            nowMillis = baseNow,
            isTaskCompleted = { false },
            timeZone = tz
        ).specs.single()
        val nightReq = DeliveryRequest(
            specId = nightSpec.id,
            kind = nightSpec.kind,
            scheduledFireAtMillis = nightSpec.fireAtMillis,
            scheduledDueAtMillis = nightSpec.dueAtMillis,
            taskIds = nightSpec.taskIds
        )
        val delayedIntoQuiet = DateMath.atTimeMillis(DayKey(2026, 11, 15), 22, 30, timeZone = tz)
        val quietSuppressed = ReminderScheduler.validateDelivery(
            request = nightReq,
            tasks = listOf(nightTask),
            settings = settings,
            nowMillis = delayedIntoQuiet,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertTrue(quietSuppressed is DeliveryValidationResult.Suppress)
    }

    @Test
    fun test23_deliveryRecomputesFreshMorningSummaryAndGroupedContent() {
        // 1. Morning Summary recomputes fresh counts & suppresses when 0 remain
        val morningNow = DateMath.atTimeMillis(DayKey(2026, 11, 11), 8, 0, timeZone = tz)
        val dueToday = DateMath.atTimeMillis(DayKey(2026, 11, 11), 17, 0, timeZone = tz)
        val t1 = makeTask("t-m1", dueAtMillis = dueToday, title = "Lab 1")
        val t2 = makeTask("t-m2", dueAtMillis = dueToday, title = "Lab 2")
        val summaryReq = DeliveryRequest(
            specId = "summary:2026-11-11",
            kind = ScheduledReminderKind.MORNING_SUMMARY,
            scheduledFireAtMillis = morningNow,
            scheduledDueAtMillis = null,
            taskIds = listOf("t-m1", "t-m2")
        )
        val oneDone = ReminderScheduler.validateDelivery(
            request = summaryReq,
            tasks = listOf(t1, t2),
            settings = NotificationSettings(deadlineRemindersEnabled = false),
            nowMillis = morningNow,
            isTaskCompleted = { it.id == "t-m1" },
            timeZone = tz
        )
        assertTrue(oneDone is DeliveryValidationResult.Deliver)
        val deliveredSummary = (oneDone as DeliveryValidationResult.Deliver).spec
        assertEquals(listOf("t-m2"), deliveredSummary.taskIds)
        assertTrue(deliveredSummary.body.contains("1 due today"))

        val allDone = ReminderScheduler.validateDelivery(
            request = summaryReq,
            tasks = listOf(t1, t2),
            settings = NotificationSettings(deadlineRemindersEnabled = false),
            nowMillis = morningNow,
            isTaskCompleted = { true },
            timeZone = tz
        )
        assertTrue(allDone is DeliveryValidationResult.Suppress)

        // 2. Grouped deadline recomputes fresh count and ungroups to single item when 1 remains
        val groupDue = DateMath.atTimeMillis(DayKey(2026, 11, 15), 18, 0, timeZone = tz)
        val g1 = makeTask("g1", dueAtMillis = groupDue, title = "Essay")
        val g2 = makeTask("g2", dueAtMillis = groupDue, title = "Quiz")
        val g3 = makeTask("g3", dueAtMillis = groupDue, title = "Lab")
        val groupSettings = NotificationSettings(morningSummaryEnabled = false, groupSimultaneousReminders = true)
        val groupSpec = ReminderScheduler.reconcileSchedule(
            tasks = listOf(g1, g2, g3),
            settings = groupSettings,
            nowMillis = baseNow,
            isTaskCompleted = { false },
            timeZone = tz
        ).specs.single()
        val groupReq = DeliveryRequest(
            specId = groupSpec.id,
            kind = groupSpec.kind,
            scheduledFireAtMillis = groupSpec.fireAtMillis,
            scheduledDueAtMillis = groupSpec.dueAtMillis,
            taskIds = groupSpec.taskIds
        )

        val twoRemain = ReminderScheduler.validateDelivery(
            request = groupReq,
            tasks = listOf(g1, g2, g3),
            settings = groupSettings,
            nowMillis = groupSpec.fireAtMillis,
            isTaskCompleted = { it.id == "g3" },
            timeZone = tz
        )
        assertTrue(twoRemain is DeliveryValidationResult.Deliver)
        val twoSpec = (twoRemain as DeliveryValidationResult.Deliver).spec
        assertEquals(ScheduledReminderKind.GROUPED_DEADLINE, twoSpec.kind)
        assertTrue(twoSpec.title.startsWith("2 activities due"))

        val oneRemains = ReminderScheduler.validateDelivery(
            request = groupReq,
            tasks = listOf(g1, g2, g3),
            settings = groupSettings,
            nowMillis = groupSpec.fireAtMillis,
            isTaskCompleted = { it.id == "g2" || it.id == "g3" },
            timeZone = tz
        )
        assertTrue(oneRemains is DeliveryValidationResult.Deliver)
        val singleSpec = (oneRemains as DeliveryValidationResult.Deliver).spec
        assertEquals(ScheduledReminderKind.DEADLINE_OFFSET, singleSpec.kind)
        assertEquals("task:g1", singleSpec.deepLinkRoute)
    }

    @Test
    fun test24_rollingMorningSummarySchedulesNextDayAfterDelivery() {
        val day1Morning = DateMath.atTimeMillis(DayKey(2026, 11, 11), 8, 0, timeZone = tz)
        val dueFuture = DateMath.atTimeMillis(DayKey(2026, 11, 14), 17, 0, timeZone = tz)
        val task = makeTask("t-roll", dueAtMillis = dueFuture)
        val settings = NotificationSettings(deadlineRemindersEnabled = false)

        val nextSummary = ReminderScheduler.planNextMorningSummary(
            tasks = listOf(task),
            settings = settings,
            afterMillis = day1Morning + 1L,
            isTaskCompleted = { false },
            timeZone = tz
        )
        assertNotNull(nextSummary)
        assertEquals(DayKey(2026, 11, 12), DateMath.dayKeyFor(nextSummary!!.fireAtMillis, tz))
        assertEquals("summary:2026-11-12", nextSummary.id)
    }

    @Test
    fun test25_snoozeRevalidationAndPruningOnLifecycleChanges() {
        val clock = FixedClock(baseNow)
        val state = NikuStateHolder(DemoAcademicRepository(timeZone = tz), InMemoryPersistenceStore(), clock, tz)
        val target = state.allTasks().first { !it.isPersonal && it.dueAtMillis > baseNow + 4 * 3_600_000L && !state.isTaskFinishedInPlanner(it) }

        // 1. Snooze task
        val eval = state.snoozeReminder(target.id, 30)
        assertTrue(eval is SnoozeEvaluation.Valid)
        assertEquals(1, state.persisted.snoozedReminders.size)

        // 2. Completing task prunes snooze
        state.toggleManualTaskCompletion(target.id)
        assertTrue(state.persisted.snoozedReminders.isEmpty())

        // 3. Re-snooze after uncompleting, then move dueAt earlier than snooze fireAt -> prunes snooze
        state.toggleManualTaskCompletion(target.id)
        assertTrue(state.snoozeReminder(target.id, 30) is SnoozeEvaluation.Valid)
        assertEquals(1, state.persisted.snoozedReminders.size)
        state.simulateDueDateChange(target.id, baseNow + 10 * 60_000L)
        assertTrue(state.persisted.snoozedReminders.isEmpty())

        // 4. Course mute prunes snooze
        val other = state.allTasks().first { it.id != target.id && it.courseId != null && it.dueAtMillis > baseNow + 4 * 3_600_000L && !state.isTaskFinishedInPlanner(it) }
        assertTrue(state.snoozeReminder(other.id, 15) is SnoozeEvaluation.Valid)
        assertEquals(1, state.persisted.snoozedReminders.size)
        state.setCourseNotificationPreference(other.courseId!!, CourseNotificationPreference(isMuted = true))
        assertTrue(state.persisted.snoozedReminders.isEmpty())

        // 5. Task override mute prunes snooze
        state.setCourseNotificationPreference(other.courseId!!, null)
        assertTrue(state.snoozeReminder(other.id, 15) is SnoozeEvaluation.Valid)
        assertEquals(1, state.persisted.snoozedReminders.size)
        state.setTaskReminderOverride(other.id, TaskReminderOverride(isMuted = true))
        assertTrue(state.persisted.snoozedReminders.isEmpty())

        // 6. Personal task removal & settings disable prune snooze
        val personal = state.createPersonalTask("Personal Study", "", baseNow + 4 * 3_600_000L)!!
        assertTrue(state.snoozeReminder(personal.id, 15) is SnoozeEvaluation.Valid)
        assertEquals(1, state.persisted.snoozedReminders.size)
        state.deletePersonalTask(personal.id)
        assertTrue(state.persisted.snoozedReminders.isEmpty())

        state.setTaskReminderOverride(other.id, null)
        assertTrue(state.snoozeReminder(other.id, 15) is SnoozeEvaluation.Valid)
        state.updateNotificationSettings { it.copy(deadlineRemindersEnabled = false) }
        assertTrue(state.persisted.snoozedReminders.isEmpty())
    }

    @Test
    fun test26_syntheticNewAcademicUpdateDeliveredWithoutReplayingHistory() {
        val delivered = mutableListOf<AcademicUpdateDeliverySpec>()
        val clock = FixedClock(baseNow)
        val state = NikuStateHolder(
            dataProvider = DemoAcademicRepository(timeZone = tz),
            persistenceStore = InMemoryPersistenceStore(),
            clock = clock,
            timeZone = tz,
            onAcademicUpdatesToDeliver = { delivered.addAll(it) }
        )

        // Historical catalog must NOT be replayed on startup/refresh
        assertTrue(state.persisted.deliveredUpdateIdsInitialized)
        assertTrue(state.persisted.deliveredUpdateIds.containsAll(state.snapshot.notifications.map { it.id }))
        state.refreshSnapshotFromProvider()
        assertTrue(delivered.isEmpty())

        val initialUnread = state.unreadNotificationCount()

        // New synthetic grade update arrives -> delivered & increments unread count
        val newGrade = AcademicNotification(
            id = "synth-grade-1",
            courseId = "cs-4120",
            courseCode = "CS 4120",
            title = "Lab 4 Graded: 98/100",
            message = "Clean concurrency proof.",
            category = NotificationCategory.GRADE,
            isImportant = true,
            createdAtMillis = baseNow + 1_000L,
            contentKey = "synth:grade:1",
            deepLinkTarget = DeepLinkTarget.CourseGrades("cs-4120")
        )
        state.simulateIncomingAcademicUpdate(newGrade)
        assertEquals(1, delivered.size)
        assertEquals("synth-grade-1", delivered.single().notificationId)
        assertTrue(delivered.single().hideSensitiveLockScreenDetails)
        assertFalse(delivered.single().publicTitle.contains("98"))
        assertEquals(initialUnread + 1, state.unreadNotificationCount())

        // Refreshing again does NOT replay synth-grade-1
        state.refreshSnapshotFromProvider()
        assertEquals(1, delivered.size)

        // Muted course update is NOT delivered
        state.setCourseNotificationPreference("cs-4120", CourseNotificationPreference(isMuted = true))
        state.simulateIncomingAcademicUpdate(
            newGrade.copy(id = "synth-grade-muted", createdAtMillis = baseNow + 2_000L)
        )
        assertEquals(1, delivered.size)
    }
}
