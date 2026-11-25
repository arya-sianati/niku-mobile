import Foundation
import Testing
@testable import Niku

@MainActor
private final class RecordingHapticDriver: HapticFeedbackDriver {
    var events: [HapticEvent] = []
    func perform(_ event: HapticEvent) {
        events.append(event)
    }
}

private actor MockNotificationCenterClient: NotificationCenterClient {
    var reconciledBatches: [[PlannedNotificationRequest]] = []
    var cancelCount: Int = 0
    var lastHideSensitive: Bool?
    var lastBadgeCount: Int?

    func reconcile(requests: [PlannedNotificationRequest], hideSensitiveLockScreenDetails: Bool, badgeCount: Int) async {
        reconciledBatches.append(requests)
        lastHideSensitive = hideSensitiveLockScreenDetails
        lastBadgeCount = badgeCount
    }

    func cancelAllManagedNotifications() async {
        cancelCount += 1
    }

    func authorizationStatus() async -> NotificationAuthorizationState { .authorized }
    func requestAuthorization() async -> Bool { true }
}

@Suite("v0.2.2 Advanced Reminders & Native Haptics Foundation")
@MainActor
struct AdvancedRemindersTests {

    private func makeCalendar(identifier: String = "America/Los_Angeles") -> Calendar {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: identifier)!
        return cal
    }

    private func makeDate(
        year: Int = 2026,
        month: Int = 11,
        day: Int = 10,
        hour: Int,
        minute: Int = 0,
        calendar: Calendar
    ) -> Date {
        var comps = DateComponents()
        comps.year = year
        comps.month = month
        comps.day = day
        comps.hour = hour
        comps.minute = minute
        comps.second = 0
        return calendar.date(from: comps)!
    }

    private func makeTask(
        id: String,
        courseId: String? = "cs4120",
        courseCode: String = "CS 4120",
        title: String = "Task",
        type: ActivityType = .assignment,
        dueDate: Date,
        isManuallyCompleted: Bool = false,
        brightspaceStatus: BrightspaceSubmissionStatus = .notSubmitted
    ) -> PlannerTaskItem {
        PlannerTaskItem(
            id: id,
            isPersonal: type == .personal,
            courseId: courseId,
            courseCode: courseCode,
            courseName: "Course",
            courseColor: .cobalt,
            title: title,
            details: "",
            type: type,
            dueDate: dueDate,
            isManuallyCompleted: isManuallyCompleted,
            brightspaceStatus: brightspaceStatus
        )
    }

    @Test("1. Default offsets per activity type (assignment 2h, discussion 2h, quiz 24h/2h, exam 7d/24h/2h, project 7d/24h/2h)")
    func test01DefaultOffsetsPerActivityType() {
        let cal = makeCalendar()
        let now = makeDate(day: 1, hour: 12, calendar: cal)
        let due = makeDate(day: 15, hour: 14, calendar: cal)
        var settings = NotificationSettings.default
        settings.morningSummaryEnabled = false
        settings.groupSimultaneousReminders = false
        let state = NikuPersistedState(notificationSettings: settings)

        let tasks = [
            makeTask(id: "a", type: .assignment, dueDate: due),
            makeTask(id: "d", type: .discussion, dueDate: due),
            makeTask(id: "q", type: .quiz, dueDate: due),
            makeTask(id: "e", type: .exam, dueDate: due),
            makeTask(id: "p", type: .project, dueDate: due),
        ]

        let planned = ReminderEngine.planNotifications(tasks: tasks, persistedState: state, now: now, calendar: cal)

        func offsets(for taskId: String) -> [Int] {
            planned.compactMap { req in
                if case .deadlineReminder(let id, _, let offset) = req.kind, id == taskId {
                    return offset
                }
                return nil
            }.sorted(by: >)
        }

        #expect(offsets(for: "a") == [120])
        #expect(offsets(for: "d") == [120])
        #expect(offsets(for: "q") == [1440, 120])
        #expect(offsets(for: "e") == [10080, 1440, 120])
        #expect(offsets(for: "p") == [10080, 1440, 120])

        let examImportant = planned.filter { $0.taskIds == ["e"] }.allSatisfy(\.isImportant)
        let assignImportant = planned.filter { $0.taskIds == ["a"] }.allSatisfy { !$0.isImportant }
        #expect(examImportant)
        #expect(assignImportant)
    }

    @Test("2. Customizing per-type offsets (add/remove/edit) updates planned reminders deterministically")
    func test02CustomPerTypeOffsets() {
        let cal = makeCalendar()
        let now = makeDate(day: 1, hour: 12, calendar: cal)
        let due = makeDate(day: 5, hour: 15, calendar: cal)
        var settings = NotificationSettings.default
        settings.morningSummaryEnabled = false
        settings.setOffsets([2880, 60, 30], for: .assignment)

        let state = NikuPersistedState(notificationSettings: settings)
        let tasks = [makeTask(id: "a1", type: .assignment, dueDate: due)]
        let planned = ReminderEngine.planNotifications(tasks: tasks, persistedState: state, now: now, calendar: cal)

        let offsets = planned.compactMap { req -> Int? in
            if case .deadlineReminder(_, _, let offset) = req.kind { return offset }
            return nil
        }.sorted(by: >)
        #expect(offsets == [2880, 60, 30])
    }

    @Test("3. Morning summary schedules at 8:00 AM default and custom time when unfinished items exist")
    func test03MorningSummarySchedulesAtDefaultAndCustomTime() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 7, minute: 0, calendar: cal)
        let dueToday = makeDate(day: 10, hour: 18, calendar: cal)
        let overdue = makeDate(day: 9, hour: 18, calendar: cal)
        let nextWeek = makeDate(day: 14, hour: 18, calendar: cal)

        var settings = NotificationSettings.default
        settings.deadlineRemindersEnabled = false
        let state = NikuPersistedState(notificationSettings: settings)
        let tasks = [
            makeTask(id: "ov", dueDate: overdue),
            makeTask(id: "td", dueDate: dueToday),
            makeTask(id: "wk", dueDate: nextWeek),
        ]

        let plannedDefault = ReminderEngine.planNotifications(tasks: tasks, persistedState: state, now: now, calendar: cal)
        #expect(plannedDefault.count == 1)
        #expect(cal.component(.hour, from: plannedDefault[0].fireDate) == 8)
        #expect(cal.component(.minute, from: plannedDefault[0].fireDate) == 0)
        if case .morningSummary(let ov, let td, let wk) = plannedDefault[0].kind {
            #expect(ov == 1)
            #expect(td == 1)
            #expect(wk == 1)
        } else {
            Issue.record("Expected morningSummary")
        }

        // Custom time 9:15 AM
        var customSettings = settings
        customSettings.morningSummaryHour = 9
        customSettings.morningSummaryMinute = 15
        let plannedCustom = ReminderEngine.planNotifications(
            tasks: tasks,
            persistedState: NikuPersistedState(notificationSettings: customSettings),
            now: now,
            calendar: cal
        )
        #expect(cal.component(.hour, from: plannedCustom[0].fireDate) == 9)
        #expect(cal.component(.minute, from: plannedCustom[0].fireDate) == 15)
    }

    @Test("4. Morning summary is suppressed when 0 unfinished items need attention")
    func test04MorningSummarySuppressedWhenEmpty() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 7, calendar: cal)
        let dueToday = makeDate(day: 10, hour: 18, calendar: cal)
        let farFuture = makeDate(day: 25, hour: 18, calendar: cal)

        let tasks = [
            makeTask(id: "done", dueDate: dueToday, isManuallyCompleted: true),
            makeTask(id: "sub", dueDate: dueToday, brightspaceStatus: .submitted(submittedAt: now, attachmentName: nil)),
            makeTask(id: "far", dueDate: farFuture),
        ]
        var settings = NotificationSettings.default
        settings.deadlineRemindersEnabled = false
        let planned = ReminderEngine.planNotifications(
            tasks: tasks,
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: now,
            calendar: cal
        )
        #expect(planned.isEmpty)
    }

    @Test("5. Overdue tasks appear only in morning summary, never as daytime deadline nags")
    func test05OverdueTasksOnlyInMorningSummary() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 14, calendar: cal)
        let overdue = makeDate(day: 9, hour: 23, calendar: cal)

        let planned = ReminderEngine.planNotifications(
            tasks: [makeTask(id: "ov", dueDate: overdue)],
            persistedState: NikuPersistedState(),
            now: now,
            calendar: cal
        )
        #expect(planned.count == 1)
        if case .morningSummary(let ov, _, _) = planned[0].kind {
            #expect(ov == 1)
        } else {
            Issue.record("Expected only morningSummary for overdue task")
        }
    }

    @Test("6. Manual local completion suppresses task reminders without mutating official Brightspace status")
    func test06ManualCompletionSuppressesWithoutMutatingBrightspace() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 10, calendar: cal)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: now, calendar: cal)
        let target = store.allPlannerTasks(includeArchivedTerms: false).first { !$0.isCompletedForPlanner && $0.dueDate > now && !$0.isPersonal }!
        let originalBS = target.brightspaceStatus

        store.toggleManualCompletion(itemId: target.id)
        let updated = store.plannerTaskItem(id: target.id)!
        #expect(updated.isManuallyCompleted == true)
        #expect(updated.brightspaceStatus == originalBS)
        #expect(!store.lastPlannedNotifications.contains { $0.taskIds.contains(target.id) })
    }

    @Test("7. Official Brightspace submission suppresses reminders; completion reversal restores eligible future reminders")
    func test07BrightspaceSubmissionSuppressesAndReversalRestores() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 10, calendar: cal)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: now, calendar: cal)
        let target = store.allPlannerTasks(includeArchivedTerms: false).first {
            !$0.isCompletedForPlanner && $0.dueDate > now.addingTimeInterval(4 * 3600) && !$0.isPersonal
        }!

        // Toggle manual completion ON then OFF -> restores reminder
        store.toggleManualCompletion(itemId: target.id)
        #expect(!store.lastPlannedNotifications.contains { $0.taskIds.contains(target.id) })
        store.toggleManualCompletion(itemId: target.id)
        #expect(store.lastPlannedNotifications.contains { $0.taskIds.contains(target.id) })

        // Official Brightspace submission -> suppresses reminder
        store.submitDemoActivity(activityId: target.id, text: "Submitted")
        #expect(!store.lastPlannedNotifications.contains { $0.taskIds.contains(target.id) })
    }

    @Test("8. Past-deadline tasks and already-past offsets are skipped (no retroactive floods)")
    func test08PastOffsetsSkippedNoRetroactiveFloods() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 12, calendar: cal)
        let dueIn5Hours = makeDate(day: 10, hour: 17, calendar: cal) // 7d and 24h already passed; only 2h (15:00) is future
        var settings = NotificationSettings.default
        settings.morningSummaryEnabled = false

        let planned = ReminderEngine.planNotifications(
            tasks: [makeTask(id: "ex1", type: .exam, dueDate: dueIn5Hours)],
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: now,
            calendar: cal
        )
        #expect(planned.count == 1)
        #expect(cal.component(.hour, from: planned[0].fireDate) == 15)
    }

    @Test("9. Reminder is never scheduled at or after dueAt")
    func test09NeverScheduledAtOrAfterDeadline() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 10, calendar: cal)
        let due = makeDate(day: 10, hour: 15, calendar: cal)
        var settings = NotificationSettings.default
        settings.morningSummaryEnabled = false

        var state = NikuPersistedState(notificationSettings: settings)
        state.taskReminderOverrides["t1"] = TaskReminderOverride(exactReminderAt: due) // exact == dueAt -> invalid

        let planned = ReminderEngine.planNotifications(
            tasks: [makeTask(id: "t1", dueDate: due)],
            persistedState: state,
            now: now,
            calendar: cal
        )
        #expect(planned.isEmpty)
    }

    @Test("10. Quiet hours overnight (22:00-07:00) shifts affected reminder earlier (21:55) while staying < dueAt")
    func test10QuietHoursShiftsEarlier() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 14, calendar: cal)
        let dueAt1AM = makeDate(day: 11, hour: 1, minute: 0, calendar: cal) // 2h before is 23:00 (quiet) -> shifts to 21:55
        var settings = NotificationSettings.default
        settings.morningSummaryEnabled = false

        let planned = ReminderEngine.planNotifications(
            tasks: [makeTask(id: "t1", dueDate: dueAt1AM)],
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: now,
            calendar: cal
        )
        #expect(planned.count == 1)
        #expect(cal.component(.day, from: planned[0].fireDate) == 10)
        #expect(cal.component(.hour, from: planned[0].fireDate) == 21)
        #expect(cal.component(.minute, from: planned[0].fireDate) == 55)
        #expect(planned[0].adjustedForQuietHours == true)
        #expect(planned[0].fireDate < dueAt1AM)
    }

    @Test("11. Quiet hours skips reminder when shifted time would be <= now")
    func test11QuietHoursSkipsWhenShiftedIsInPast() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 22, minute: 30, calendar: cal)
        let dueAt6AM = makeDate(day: 11, hour: 6, minute: 0, calendar: cal) // 2h before is 04:00; shift to 21:55 <= now -> skip
        var settings = NotificationSettings.default
        settings.morningSummaryEnabled = false

        let planned = ReminderEngine.planNotifications(
            tasks: [makeTask(id: "t1", dueDate: dueAt6AM)],
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: now,
            calendar: cal
        )
        #expect(planned.isEmpty)
    }

    @Test("12. Quiet hours disabled allows scheduling during 22:00-07:00")
    func test12QuietHoursDisabledAllowsOvernight() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 14, calendar: cal)
        let dueAt1AM = makeDate(day: 11, hour: 1, minute: 0, calendar: cal)
        var settings = NotificationSettings.default
        settings.morningSummaryEnabled = false
        settings.quietHoursEnabled = false

        let planned = ReminderEngine.planNotifications(
            tasks: [makeTask(id: "t1", dueDate: dueAt1AM)],
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: now,
            calendar: cal
        )
        #expect(planned.count == 1)
        #expect(cal.component(.hour, from: planned[0].fireDate) == 23)
        #expect(planned[0].adjustedForQuietHours == false)
    }

    @Test("13. DST spring-forward and fall-back transitions preserve local wall-clock morning summary & quiet hours")
    func test13DstTransitionsPreserveWallClock() {
        let cal = makeCalendar(identifier: "America/Los_Angeles")
        // Spring forward 2026-03-08 (2:00 AM -> 3:00 AM)
        let springNow = makeDate(year: 2026, month: 3, day: 8, hour: 1, minute: 30, calendar: cal)
        let springTaskDue = makeDate(year: 2026, month: 3, day: 8, hour: 18, minute: 0, calendar: cal)
        var settings = NotificationSettings.default
        settings.deadlineRemindersEnabled = false

        let springPlanned = ReminderEngine.planNotifications(
            tasks: [makeTask(id: "s1", dueDate: springTaskDue)],
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: springNow,
            calendar: cal
        )
        #expect(springPlanned.count == 1)
        #expect(cal.component(.hour, from: springPlanned[0].fireDate) == 8)

        // Fall back 2026-11-01 (2:00 AM repeated)
        let fallNow = makeDate(year: 2026, month: 11, day: 1, hour: 1, minute: 30, calendar: cal)
        let fallTaskDue = makeDate(year: 2026, month: 11, day: 1, hour: 18, minute: 0, calendar: cal)
        let fallPlanned = ReminderEngine.planNotifications(
            tasks: [makeTask(id: "f1", dueDate: fallTaskDue)],
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: fallNow,
            calendar: cal
        )
        #expect(fallPlanned.count == 1)
        #expect(cal.component(.hour, from: fallPlanned[0].fireDate) == 8)
    }

    @Test("14. Timezone change reconciliation shifts pending schedules to the new timezone")
    func test14TimezoneChangeReconciliation() {
        let nyCal = makeCalendar(identifier: "America/New_York")
        let now = makeDate(day: 10, hour: 6, calendar: nyCal)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: now, calendar: nyCal)
        store.updateNotificationSettings { $0.deadlineRemindersEnabled = false }

        let beforeHour = nyCal.component(.hour, from: store.lastPlannedNotifications.first!.fireDate)
        #expect(beforeHour == 8) // 8:00 AM EST

        // Switch to Pacific Time (3 hours earlier -> 8:00 AM EST was 5:00 AM PST, new 8:00 AM PST is 3h later)
        let laTZ = TimeZone(identifier: "America/Los_Angeles")!
        store.updateTimeZone(laTZ)
        let laCal = makeCalendar(identifier: "America/Los_Angeles")
        let afterHour = laCal.component(.hour, from: store.lastPlannedNotifications.first!.fireDate)
        #expect(afterHour == 8)
    }

    @Test("15. Grouping ON coalesces tasks with identical dueAt and identical effective fireAt")
    func test15GroupingOnCoalescesIdenticalDueAndFire() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 10, calendar: cal)
        let due = makeDate(day: 10, hour: 20, calendar: cal) // both fire at 18:00
        var settings = NotificationSettings.default
        settings.morningSummaryEnabled = false
        settings.groupSimultaneousReminders = true

        let tasks = [
            makeTask(id: "t1", title: "Lab 3", dueDate: due),
            makeTask(id: "t2", courseCode: "MATH 3010", title: "Quiz 2", dueDate: due),
        ]
        let planned = ReminderEngine.planNotifications(
            tasks: tasks,
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: now,
            calendar: cal
        )
        #expect(planned.count == 1)
        if case .groupedDeadline(let ids, _) = planned[0].kind {
            #expect(ids.count == 2)
            #expect(planned[0].title.contains("2 activities due"))
        } else {
            Issue.record("Expected groupedDeadline")
        }
    }

    @Test("16. Grouping OFF emits separate individual notifications for identical dueAt tasks")
    func test16GroupingOffEmitsSeparateNotifications() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 10, calendar: cal)
        let due = makeDate(day: 10, hour: 20, calendar: cal)
        var settings = NotificationSettings.default
        settings.morningSummaryEnabled = false
        settings.groupSimultaneousReminders = false

        let tasks = [
            makeTask(id: "t1", title: "Lab 3", dueDate: due),
            makeTask(id: "t2", courseCode: "MATH 3010", title: "Quiz 2", dueDate: due),
        ]
        let planned = ReminderEngine.planNotifications(
            tasks: tasks,
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: now,
            calendar: cal
        )
        #expect(planned.count == 2)
        #expect(planned.allSatisfy {
            if case .deadlineReminder = $0.kind { return true }
            return false
        })
    }

    @Test("17. Group reconciliation updates count or ungroups to single TaskDetail reminder on completion")
    func test17GroupReconciliationOnCompletion() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 10, calendar: cal)
        let due = makeDate(day: 10, hour: 20, calendar: cal)
        var settings = NotificationSettings.default
        settings.morningSummaryEnabled = false
        settings.groupSimultaneousReminders = true

        let t1 = makeTask(id: "t1", title: "Lab 3", dueDate: due)
        let t2 = makeTask(id: "t2", title: "HW 4", dueDate: due)
        let t3 = makeTask(id: "t3", title: "Reading", dueDate: due)

        let planned3 = ReminderEngine.planNotifications(
            tasks: [t1, t2, t3],
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: now,
            calendar: cal
        )
        #expect(planned3.count == 1)
        #expect(planned3[0].taskIds.count == 3)

        // Complete t1 -> 2 remain in group
        let t1Done = makeTask(id: "t1", title: "Lab 3", dueDate: due, isManuallyCompleted: true)
        let planned2 = ReminderEngine.planNotifications(
            tasks: [t1Done, t2, t3],
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: now,
            calendar: cal
        )
        #expect(planned2.count == 1)
        #expect(planned2[0].taskIds.count == 2)

        // Complete t2 -> ungroups to single TaskDetail reminder for t3
        let t2Done = makeTask(id: "t2", title: "HW 4", dueDate: due, isManuallyCompleted: true)
        let planned1 = ReminderEngine.planNotifications(
            tasks: [t1Done, t2Done, t3],
            persistedState: NikuPersistedState(notificationSettings: settings),
            now: now,
            calendar: cal
        )
        #expect(planned1.count == 1)
        if case .deadlineReminder(let id, _, _) = planned1[0].kind {
            #expect(id == "t3")
            #expect(planned1[0].deepLinkIdentifier == "task:t3")
        } else {
            Issue.record("Expected ungrouped single deadlineReminder")
        }
    }

    @Test("18. Snooze (15m/30m/1h) succeeds when < dueAt and outside quiet hours, rejected otherwise")
    func test18SnoozeValidation() {
        let cal = makeCalendar()
        let settings = NotificationSettings.default

        let nowDay = makeDate(day: 10, hour: 15, minute: 0, calendar: cal)
        let dueEvening = makeDate(day: 10, hour: 18, minute: 0, calendar: cal)
        let task = makeTask(id: "t1", dueDate: dueEvening)

        let ok15 = ReminderEngine.validateAndCreateSnooze(task: task, durationMinutes: 15, now: nowDay, settings: settings, calendar: cal)
        if case .scheduled(let rec) = ok15 {
            #expect(rec.fireAt == nowDay.addingTimeInterval(15 * 60))
        } else {
            Issue.record("Expected 15m snooze to succeed")
        }

        // Too close to deadline (17:45 + 30m = 18:15 > 18:00)
        let nearDue = makeDate(day: 10, hour: 17, minute: 45, calendar: cal)
        let tooLate = ReminderEngine.validateAndCreateSnooze(task: task, durationMinutes: 30, now: nearDue, settings: settings, calendar: cal)
        if case .rejected = tooLate {} else { Issue.record("Expected snooze past deadline to be rejected") }

        // Into quiet hours (21:45 + 30m = 22:15)
        let lateTask = makeTask(id: "t2", dueDate: makeDate(day: 11, hour: 12, calendar: cal))
        let beforeQuiet = makeDate(day: 10, hour: 21, minute: 45, calendar: cal)
        let inQuiet = ReminderEngine.validateAndCreateSnooze(task: lateTask, durationMinutes: 30, now: beforeQuiet, settings: settings, calendar: cal)
        if case .rejected = inQuiet {} else { Issue.record("Expected snooze into quiet hours to be rejected") }
    }

    @Test("19. Per-course mute suppresses deadlines & updates; per-task override overrides type defaults")
    func test19PerCourseMuteAndPerTaskOverride() {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 10, calendar: cal)
        let due = makeDate(day: 12, hour: 15, calendar: cal)
        var settings = NotificationSettings.default
        settings.morningSummaryEnabled = false

        var state = NikuPersistedState(notificationSettings: settings)
        state.courseNotificationPreferences["cs4120"] = CourseNotificationPreference(isMuted: true)
        state.taskReminderOverrides["math-t"] = TaskReminderOverride(isMuted: false, customOffsetsMinutes: [45])

        let tasks = [
            makeTask(id: "cs-t", courseId: "cs4120", dueDate: due),
            makeTask(id: "math-t", courseId: "math3010", dueDate: due),
        ]
        let planned = ReminderEngine.planNotifications(tasks: tasks, persistedState: state, now: now, calendar: cal)
        #expect(planned.count == 1)
        #expect(planned[0].taskIds == ["math-t"])
        if case .deadlineReminder(_, _, let offset) = planned[0].kind {
            #expect(offset == 45)
        } else {
            Issue.record("Expected custom 45m offset")
        }

        // Academic updates filtering
        let updates = [
            NotificationItem(id: "n1", courseId: "cs4120", contentKey: "k1", title: "A", message: "M", category: .announcement, timestamp: now, isImportant: true, defaultRead: false, target: .courseOverview(courseId: "cs4120")),
            NotificationItem(id: "n2", courseId: "math3010", contentKey: "k2", title: "B", message: "M", category: .grade, timestamp: now, isImportant: true, defaultRead: false, target: .courseGrades(courseId: "math3010")),
        ]
        let filtered = ReminderEngine.filteredAcademicUpdates(notifications: updates, settings: settings, coursePrefs: state.courseNotificationPreferences)
        #expect(filtered.map(\.id) == ["n2"])
    }

    @Test("20. Master toggle OFF cancels all; Lock Screen privacy redacts details; missing deep-link falls back safely")
    func test20MasterOffPrivacyAndSafeDeepLinks() async {
        let cal = makeCalendar()
        let now = makeDate(day: 10, hour: 10, calendar: cal)
        let mockClient = MockNotificationCenterClient()
        let store = NikuStore(
            persistence: InMemoryPersistenceBackend(),
            referenceDate: now,
            calendar: cal,
            notificationClient: mockClient
        )

        // Master OFF cancels
        store.updateNotificationSettings { $0.masterEnabled = false }
        try? await Task.sleep(for: .milliseconds(30))
        #expect(store.lastPlannedNotifications.isEmpty)
        let cancelCount = await mockClient.cancelCount
        #expect(cancelCount >= 1)

        // Lock Screen Privacy redacts sensitive details
        let req = PlannedNotificationRequest(
            id: "niku-test",
            kind: .deadlineReminder(taskId: "t1", activityType: .exam, offsetMinutes: 120),
            title: "Important Exam: Midterm 2 (95/100)",
            body: "CS 4120 feedback details",
            redactedTitle: "Upcoming Niku Deadline",
            redactedBody: "You have an upcoming activity deadline.",
            fireDate: now.addingTimeInterval(3600),
            dueDate: now.addingTimeInterval(7200),
            isImportant: true,
            categoryIdentifier: ReminderEngine.CategoryID.deadline,
            deepLinkIdentifier: "task:t1",
            threadIdentifier: "task-t1",
            courseId: "cs4120",
            taskIds: ["t1"]
        )
        let redacted = ReminderEngine.lockScreenContent(for: req, hideSensitive: true)
        #expect(!redacted.title.contains("Midterm"))
        #expect(!redacted.body.contains("CS 4120"))

        // Missing deep-link target falls back safely without crashing
        let missing = store.resolveDeepLink("task:does-not-exist")
        if case .unavailable = missing {} else {
            Issue.record("Expected .unavailable for deleted/missing task")
        }
        let plannerLink = store.resolveDeepLink("niku://planner")
        #expect(plannerLink == .tab(.planner))
    }

    @Test("21. Backward-compatible v0.2.1 persistence migration & hapticsEnabled default/toggle")
    func test21PersistenceMigrationAndHapticsPolicy() throws {
        // Legacy v0.2.1 JSON without v0.2.2 fields
        let legacyJSON = """
        {
          "appearanceMode": "dark",
          "notificationSettings": {
            "masterEnabled": true,
            "importanceFilter": "importantOnly",
            "deadlineRemindersEnabled": true,
            "preferredReminderHour": 9,
            "preferredReminderMinute": 45,
            "quietHoursEnabled": true,
            "quietHoursStartHour": 22,
            "quietHoursStartMinute": 0,
            "quietHoursEndHour": 7,
            "quietHoursEndMinute": 0
          }
        }
        """.data(using: .utf8)!

        let decoded = try StateSerializer.decode(legacyJSON)
        #expect(decoded.appearanceMode == .dark)
        #expect(decoded.notificationSettings.importanceFilter == .importantOnly)
        #expect(decoded.notificationSettings.morningSummaryHour == 9)
        #expect(decoded.notificationSettings.morningSummaryMinute == 45)
        #expect(decoded.notificationSettings.morningSummaryEnabled == true)
        #expect(decoded.notificationSettings.groupSimultaneousReminders == true)
        #expect(decoded.notificationSettings.classRemindersEnabled == false)
        #expect(decoded.notificationSettings.hideSensitiveLockScreenDetails == true)
        #expect(decoded.hapticsEnabled == true)

        // Haptics policy & persistence
        let driver = RecordingHapticDriver()
        let backend = InMemoryPersistenceBackend()
        let store = NikuStore(persistence: backend, hapticDriver: driver)
        #expect(store.persistedState.hapticsEnabled == true)
        #expect(store.triggerHaptic(.success) == true)
        #expect(driver.events == [.success])

        store.setHapticsEnabled(false)
        #expect(store.persistedState.hapticsEnabled == false)
        #expect(store.triggerHaptic(.warning) == false)
        #expect(driver.events == [.success])
    }
}
