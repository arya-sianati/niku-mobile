package com.niku.app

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
}
