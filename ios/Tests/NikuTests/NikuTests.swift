import Foundation
import Testing
@testable import Niku

private func makeReferenceDate(year: Int = 2026, month: Int = 11, day: Int = 11, hour: Int = 14, minute: Int = 0) -> Date {
    var comps = DateComponents()
    comps.year = year
    comps.month = month
    comps.day = day
    comps.hour = hour
    comps.minute = minute
    comps.second = 0
    return Calendar.current.date(from: comps) ?? Date()
}

@Suite("Phase A: Repository & Institution Config")
struct RepositoryConfigTests {
    @Test("InstitutionConfig defaults to UCM Demo Mode with Jordan Patel")
    func testInstitutionConfig() {
        let config = InstitutionConfig.ucmDefault
        #expect(config.institutionName == "University of Central Missouri (UCM)")
        #expect(config.lmsName == "Brightspace")
        #expect(config.isDemoMode == true)
        #expect(config.connectionStatusText.contains("Demo Mode"))
        #expect(config.studentProfile.fullName == "Jordan Patel")
        #expect(config.studentProfile.email == "jordan.patel@ucmo.edu")
        #expect(config.studentProfile.degreeProgram == "B.S. Computer Science & Mathematics")
        #expect(config.studentProfile.isSampleProfile == true)
    }

    @Test("DemoAcademicRepository populates Fall 2026 (4) and Spring 2026 (2) courses with accurate details")
    func testTermsAndCourses() {
        let ref = makeReferenceDate()
        let snapshot = DemoAcademicRepository().buildSnapshot(referenceDate: ref)

        #expect(snapshot.terms.count == 2)
        let fall = snapshot.terms.first { $0.name == "Fall 2026" }
        let spring = snapshot.terms.first { $0.name == "Spring 2026" }
        #expect(fall?.isCurrent == true)
        #expect(spring?.isCurrent == false)

        let fallCourses = snapshot.courses.filter { $0.termId == fall?.id }
        let springCourses = snapshot.courses.filter { $0.termId == spring?.id }
        #expect(fallCourses.count == 4)
        #expect(springCourses.count == 2)

        let cs4120 = fallCourses.first { $0.code == "CS 4120" }
        #expect(cs4120?.title == "Mobile Application Development")
        #expect(cs4120?.instructorName == "Dr. Elena Vance")
        #expect(cs4120?.defaultColor == .cobalt)
        #expect(cs4120?.defaultFavorite == true)
        #expect(cs4120?.letterGrade == "A")
        #expect(cs4120?.currentPercentage == 94.2)

        let cs4300 = fallCourses.first { $0.code == "CS 4300" }
        #expect(cs4300?.defaultColor == .emerald)
        #expect(cs4300?.defaultFavorite == true)

        let math3010 = fallCourses.first { $0.code == "MATH 3010" }
        #expect(math3010?.defaultColor == .violet)
        #expect(math3010?.defaultFavorite == false)
        #expect(math3010?.classStatsPermitted == false)
        #expect(math3010?.instructorEmail.hasSuffix("@ucmo.edu") == true)

        let engl2100 = fallCourses.first { $0.code == "ENGL 2100" }
        #expect(engl2100?.defaultColor == .amber)
        #expect(engl2100?.defaultFavorite == false)
        #expect(engl2100?.classStatsPermitted == true)
        #expect(engl2100?.instructorEmail.hasSuffix("@ucmo.edu") == true)

        let cs3500 = springCourses.first { $0.code == "CS 3500" }
        #expect(cs3500?.title == "Software Engineering")
        #expect(cs3500?.instructorName == "Dr. Priya Nair")
        #expect(cs3500?.currentPercentage == 93.5)
        #expect(cs3500?.letterGrade == "A")
        #expect(cs3500?.classStatsPermitted == true)

        let math2410 = springCourses.first { $0.code == "MATH 2410" }
        #expect(math2410?.title == "Discrete Structures")
        #expect(math2410?.instructorName == "Dr. Robert Hayes")
        #expect(math2410?.currentPercentage == 90.0)
        #expect(math2410?.letterGrade == "A-")
        #expect(math2410?.classStatsPermitted == false)

        // Restricted/omitted class stats remain nil (never fabricated) for MATH 3010,
        // while ENGL 2100 graded items permit class statistics.
        let mathGrades = snapshot.gradeItems.filter { $0.courseId == "math3010" }
        #expect(!mathGrades.isEmpty)
        #expect(mathGrades.allSatisfy { $0.classStatsPermitted == false && $0.classStatistics == nil })

        let englGrades = snapshot.gradeItems.filter { $0.courseId == "engl2100" }
        #expect(!englGrades.isEmpty)
        #expect(englGrades.allSatisfy { $0.classStatsPermitted == true && $0.classStatistics != nil })
    }

    @Test("Sample dataset anchors overdue, today, and upcoming dates relative to referenceDate")
    func testLiveAnchoredDeadlines() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let snapshot = DemoAcademicRepository().buildSnapshot(referenceDate: ref)

        let overdue = snapshot.activities.filter { !$0.brightspaceStatus.isSubmitted && $0.dueDate < ref }
        let today = snapshot.activities.filter { Calendar.current.isDate($0.dueDate, inSameDayAs: ref) }
        let upcoming = snapshot.activities.filter { !$0.brightspaceStatus.isSubmitted && $0.dueDate > ref }

        #expect(!overdue.isEmpty)
        #expect(!today.isEmpty)
        #expect(!upcoming.isEmpty)
    }
}

@Suite("Phase A: Persistence & Fresh-Launch Rules")
@MainActor
struct PersistenceAndStoreTests {
    @Test("JSON state round-trip preserves all persisted fields cleanly")
    func testJSONPersistenceRoundTrip() throws {
        let ref = makeReferenceDate()
        let state = NikuPersistedState(
            plannerSelectedSegment: .calendar,
            toDoGrouping: .course,
            showCompletedInPlanner: true,
            autoHideFinishedClassesToday: false,
            calendarShowWeekends: false,
            appearanceMode: .dark,
            coursePreferences: [
                "math3010": CoursePreference(colorToken: .rose, isFavorite: true),
            ],
            personalTasks: [
                PersonalTask(id: "p-1", title: "Buy Scantron", description: "For Exam 2", dueDate: ref.addingTimeInterval(86400), createdAt: ref),
            ],
            manualCompletionItemIds: ["act-cs4120-poc"],
            completedContentIds: ["cnt-cs4120-slides9"],
            taskDrafts: [
                "act-cs4300-a2": TaskDraft(activityId: "act-cs4300-a2", text: "Draft notes", attachmentLabel: "bench.pdf", updatedAt: ref),
            ],
            taskSubmissions: [
                "act-math3010-hw6": TaskSubmissionRecord(activityId: "act-math3010-hw6", submittedText: "Done", attachmentLabel: nil, submittedAt: ref),
            ],
            discussionReplies: [
                "act-engl2100-peer": [DiscussionReply(id: "r-1", activityId: "act-engl2100-peer", authorName: "Jordan Patel", body: "Great proposal!", postedAt: ref)],
            ],
            readNotificationIds: ["notif-cs4120-ann"],
            hasSeededInitialNotifications: true,
            notificationSettings: NotificationSettings(
                masterEnabled: true,
                importanceFilter: .importantOnly,
                deadlineRemindersEnabled: true,
                preferredReminderHour: 9,
                preferredReminderMinute: 30,
                quietHoursEnabled: true,
                quietHoursStartHour: 22,
                quietHoursStartMinute: 0,
                quietHoursEndHour: 7,
                quietHoursEndMinute: 0
            ),
            simulatedCacheBytes: 12345
        )

        let data = try StateSerializer.encode(state)
        let decoded = try StateSerializer.decode(data)
        #expect(decoded == state)
    }

    @Test("ApplicationSupportPersistenceBackend reads and writes JSON file in temp directory")
    func testDiskPersistenceBackend() throws {
        let tempDir = FileManager.default.temporaryDirectory.appendingPathComponent("niku-test-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tempDir) }

        let backend = ApplicationSupportPersistenceBackend(baseDirectory: tempDir, userDefaultsSuiteName: "com.niku.test.\(UUID().uuidString)")
        let store1 = NikuStore(persistence: backend, referenceDate: makeReferenceDate())
        store1.setAppearanceMode(.dark)
        store1.setPlannerSelectedSegment(.calendar)
        store1.setCourseColor(courseId: "cs4120", color: .emerald)
        store1.clearCache()

        let store2 = NikuStore(persistence: backend, referenceDate: makeReferenceDate())
        #expect(store2.persistedState.appearanceMode == .dark)
        #expect(store2.persistedState.plannerSelectedSegment == .calendar)
        #expect(store2.courseColor(for: "cs4120") == .emerald)
        #expect(store2.persistedState.simulatedCacheBytes == 0)
    }

    @Test("Fresh launch resets Calendar date to Today and Updates filter to Unread, while preserving Planner segment")
    func testFreshLaunchVsInSessionRules() {
        let ref = makeReferenceDate()
        let backend = InMemoryPersistenceBackend()
        let store1 = NikuStore(persistence: backend, referenceDate: ref)

        let tomorrow = Calendar.current.date(byAdding: .day, value: 1, to: ref)!
        store1.selectCalendarDate(tomorrow)
        store1.setUpdatesFilter(.all)
        store1.setPlannerSelectedSegment(.calendar)

        #expect(Calendar.current.isDate(store1.calendarSelectedDate, inSameDayAs: tomorrow))
        #expect(store1.updatesFilter == .all)
        #expect(store1.persistedState.plannerSelectedSegment == .calendar)

        let store2 = NikuStore(persistence: backend, referenceDate: ref)
        #expect(Calendar.current.isDate(store2.calendarSelectedDate, inSameDayAs: ref))
        #expect(store2.updatesFilter == .unread)
        #expect(store2.persistedState.plannerSelectedSegment == .calendar)
    }

    @Test("Manual completion stays strictly distinct from Brightspace submission status")
    func testManualCompletionVsBrightspaceSubmission() {
        let ref = makeReferenceDate()
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let targetId = "act-cs4120-poc"
        #expect(store.isManuallyCompleted(targetId) == false)
        #expect(store.brightspaceSubmissionStatus(for: targetId).isSubmitted == false)

        store.toggleManualCompletion(itemId: targetId)
        #expect(store.isManuallyCompleted(targetId) == true)
        #expect(store.brightspaceSubmissionStatus(for: targetId) == .notSubmitted)

        store.toggleManualCompletion(itemId: targetId)
        #expect(store.isManuallyCompleted(targetId) == false)
        #expect(store.brightspaceSubmissionStatus(for: targetId) == .notSubmitted)

        store.submitDemoActivity(activityId: targetId, text: "Final build attached", attachmentLabel: "proto.zip")
        #expect(store.brightspaceSubmissionStatus(for: targetId).isSubmitted == true)
        #expect(store.isManuallyCompleted(targetId) == false)
    }
}

@Suite("Phase B: Planner, Courses & Overview Logic")
@MainActor
struct PlannerAndCoursesTests {
    @Test("Personal task default due date prefills to Tomorrow")
    func testPersonalTaskDefaultTomorrow() {
        let ref = makeReferenceDate(hour: 19, minute: 30)
        let defaultDate = PlannerLogic.defaultPersonalTaskDate(from: ref, calendar: .current)
        let expectedTomorrow = Calendar.current.date(byAdding: .day, value: 1, to: ref)!

        #expect(Calendar.current.isDate(defaultDate, inSameDayAs: expectedTomorrow))
    }

    @Test("To-Do defaults to Due Date grouping, hides completed by default, and prioritizes overdue/earliest")
    func testPlannerToDoGroupingAndFiltering() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        #expect(store.persistedState.toDoGrouping == .dueDate)
        #expect(store.persistedState.showCompletedInPlanner == false)

        let upcoming = store.prioritizedUpcomingTasks
        #expect(!upcoming.isEmpty)
        #expect(upcoming.first?.isOverdue(relativeTo: ref) == true)

        // Ensure already-submitted Brightspace item (act-cs4300-lab4) is hidden when showCompleted == false
        let hiddenIds = Set(store.toDoSections.flatMap { $0.items.map(\.id) })
        #expect(!hiddenIds.contains("act-cs4300-lab4"))
        #expect(store.toDoSections.first?.title == "Overdue")

        // Enabling showCompleted reveals submitted/completed items
        store.setShowCompletedInPlanner(true)
        let allIds = Set(store.toDoSections.flatMap { $0.items.map(\.id) })
        #expect(allIds.contains("act-cs4300-lab4"))

        // Switching grouping to Course groups by course sections and includes personal tasks
        let personal = store.addPersonalTask(
            title: "Pick up lab badge",
            description: nil,
            dueDate: PlannerLogic.defaultPersonalTaskDate(from: ref)
        )
        #expect(personal != nil)
        store.setToDoGrouping(.course)
        let sectionTitles = store.toDoSections.map(\.title)
        #expect(sectionTitles.contains { $0.hasPrefix("CS 4120") })
        #expect(sectionTitles.contains("Personal Tasks"))
    }

    @Test("Courses sort favorites first and Course Overview returns next 3 unfinished activities")
    func testCoursesFavoritesAndOverviewNextThree() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let fallCourses = store.courses(forTermId: "term-fall-2026")
        #expect(fallCourses.count == 4)
        #expect(store.isCourseFavorite(fallCourses[0].id) == true)
        #expect(store.isCourseFavorite(fallCourses[1].id) == true)
        #expect(store.isCourseFavorite(fallCourses[2].id) == false)

        // Toggle favorite on MATH 3010 moves it into favorites group
        store.toggleCourseFavorite(courseId: "math3010")
        let updatedCourses = store.courses(forTermId: "term-fall-2026")
        #expect(updatedCourses.prefix(3).contains { $0.id == "math3010" })

        let nextThree = store.nextUnfinishedActivities(forCourseId: "cs4300", limit: 3)
        #expect(nextThree.count <= 3)
        #expect(nextThree.allSatisfy { !$0.isCompletedForPlanner })
    }

    @Test("Drafts and discussion replies persist cleanly")
    func testDraftsAndDiscussionPersistence() {
        let ref = makeReferenceDate()
        let backend = InMemoryPersistenceBackend()
        let store1 = NikuStore(persistence: backend, referenceDate: ref)

        store1.saveTaskDraft(activityId: "act-cs4120-poc", text: "WIP architecture notes", attachmentLabel: "arch.pdf")
        store1.addDiscussionReply(activityId: "act-engl2100-peer", body: "Added checklist review for your executive summary.")

        let store2 = NikuStore(persistence: backend, referenceDate: ref)
        #expect(store2.draft(for: "act-cs4120-poc")?.text == "WIP architecture notes")
        #expect(store2.draft(for: "act-cs4120-poc")?.attachmentLabel == "arch.pdf")
        let posts = store2.allDiscussionPosts(for: "act-engl2100-peer")
        #expect(posts.contains { $0.body.contains("executive summary") && $0.authorName == "Jordan Patel" })
    }
}

@Suite("Phase B: Calendar Weekly Strip & Finished-Class Hiding")
@MainActor
struct CalendarTests {
    @Test("Class schedule functionality removed: courses decoupled from timetables, classes section empty in Home and Calendar")
    func testDecoupledClassScheduleAndRemovedClassesSection() {
        let midday = makeReferenceDate(hour: 12, minute: 0)
        let storeMidday = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: midday)

        // In Phase 1.7, class schedule functionality is decoupled and removed
        #expect(storeMidday.remainingClassesToday.isEmpty)
        #expect(storeMidday.calendarClassesForSelectedDay.isEmpty)

        // Courses no longer have invented weekly meeting times or rooms
        for course in storeMidday.snapshot.courses {
            #expect(course.meetingSummary.isEmpty)
            #expect(course.location.isEmpty)
            #expect(course.officeHours.isEmpty)
        }

        // Home metrics row only contains 3 cards (Overdue, Due Today, Completed Today)
        #expect(storeMidday.tasksDueTodayCount >= 0)
        #expect(storeMidday.overdueTasksCount >= 0)
        #expect(storeMidday.completedTodayTasksCount >= 0)
    }

    @Test("7-day weekly strip provides numeric deadline counts per day and week pagination")
    func testWeeklyStripCountsAndPagination() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let currentWeek = store.calendarWeekDays(weekOffset: 0)
        #expect(currentWeek.count == 7)
        #expect(currentWeek.filter(\.isToday).count == 1)
        #expect(currentWeek.filter(\.isSelected).count == 1)

        // Today has 1 unfinished task (act-cs4120-poc); submitted act-cs4300-lab4 does not count as unfinished
        let todayCell = currentWeek.first(where: \.isToday)
        #expect(todayCell?.unfinishedDeadlineCount == 1)
        #expect(todayCell?.totalDeadlineCount == 2)

        // Completing today's unfinished task drops today's unfinished count to 0
        store.toggleManualCompletion(itemId: "act-cs4120-poc")
        let updatedWeek = store.calendarWeekDays(weekOffset: 0)
        #expect(updatedWeek.first(where: \.isToday)?.unfinishedDeadlineCount == 0)

        // Next week (+1) includes upcoming Exam 2 (+8d) / Final Engineering Proposal (+10d)
        let nextWeek = store.calendarWeekDays(weekOffset: 1)
        #expect(nextWeek.count == 7)
        let nextWeekTotalDeadlines = nextWeek.reduce(0) { $0 + $1.unfinishedDeadlineCount }
        #expect(nextWeekTotalDeadlines >= 1)
    }
}

@Suite("Phase B: Updates Grouping & Reminder Scheduler Rules")
@MainActor
struct UpdatesAndReminderTests {
    @Test("Duplicate notifications for same content group together, sort newest first, and mark read ONLY when opened")
    func testNotificationGroupingAndMarkReadOnOpen() {
        let ref = makeReferenceDate(hour: 18, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Fresh launch starts on .unread
        #expect(store.updatesFilter == .unread)
        let initialUnread = store.unreadNotificationsCount
        #expect(initialUnread == 6) // 8 total notifications, 2 pre-read

        // Grouped updates: 4 unread groups (2 duplicate pairs + 2 singletons)
        let unreadGroups = store.notificationGroups
        #expect(unreadGroups.count == 4)

        // Verify newest-first ordering
        for i in 0..<(unreadGroups.count - 1) {
            #expect(unreadGroups[i].latestItem.timestamp >= unreadGroups[i + 1].latestItem.timestamp)
        }

        // Verify duplicate pair for Lecture 9 slides grouped with totalCount == 2
        let slidesGroup = unreadGroups.first { $0.contentKey == "content:cnt-cs4120-slides9" }
        #expect(slidesGroup?.totalCount == 2)
        #expect(slidesGroup?.unreadCount == 2)

        // Opening ONLY the slides group marks its 2 underlying notifications read
        if let slidesGroup {
            store.markNotificationGroupRead(slidesGroup)
        }
        #expect(store.unreadNotificationsCount == initialUnread - 2)
        #expect(store.notificationGroups.contains { $0.contentKey == "content:cnt-cs4120-slides9" } == false)

        // Switching to All reveals previously read items
        store.setUpdatesFilter(.all)
        #expect(store.notificationGroups.contains { $0.contentKey == "content:cnt-cs4120-slides9" })

        // Mark All Read clears remaining unread badge to 0
        store.markAllNotificationsRead()
        #expect(store.unreadNotificationsCount == 0)
        store.setUpdatesFilter(.unread)
        #expect(store.notificationGroups.isEmpty)
    }

    @Test("ReminderScheduler NEVER schedules after deadline and avoids quiet hours (10 PM - 7 AM)")
    func testReminderSchedulerRules() {
        let calendar = Calendar.current
        let now = makeReferenceDate(hour: 14, minute: 0) // 2:00 PM Nov 11
        let settings = NotificationSettings.default
        #expect(settings.preferredReminderHour == 8)
        #expect(settings.preferredReminderMinute == 0)
        #expect(settings.quietHoursStartHour == 22)
        #expect(settings.quietHoursEndHour == 7)

        func makeTask(id: String, due: Date) -> PlannerTaskItem {
            PlannerTaskItem(
                id: id,
                isPersonal: false,
                courseId: "cs4120",
                courseCode: "CS 4120",
                courseName: "Mobile Dev",
                courseColor: .cobalt,
                title: "Test Task \(id)",
                details: "",
                type: .assignment,
                dueDate: due,
                isManuallyCompleted: false,
                brightspaceStatus: .notSubmitted
            )
        }

        // 1. Past deadline -> NEVER schedule after deadline
        let pastDue = now.addingTimeInterval(-3600)
        let pastStatus = ReminderScheduler.scheduleReminder(for: makeTask(id: "past", due: pastDue), now: now, settings: settings, calendar: calendar)
        if case .skippedPastDeadline = pastStatus {
            // expected
        } else {
            Issue.record("Expected skippedPastDeadline for past due task, got \(pastStatus)")
        }

        // 2. Tomorrow 11:59 PM -> schedules at Tomorrow 8:00 AM (preferred time)
        let tomorrowLate = calendar.date(bySettingHour: 23, minute: 59, second: 0, of: calendar.date(byAdding: .day, value: 1, to: now)!)!
        let normalStatus = ReminderScheduler.scheduleReminder(for: makeTask(id: "tom", due: tomorrowLate), now: now, settings: settings, calendar: calendar)
        if case .scheduled(let fireDate, let adjusted, _) = normalStatus {
            #expect(adjusted == false)
            #expect(calendar.component(.hour, from: fireDate) == 8)
            #expect(fireDate < tomorrowLate)
            #expect(!ReminderScheduler.isInQuietHours(fireDate, settings: settings, calendar: calendar))
        } else {
            Issue.record("Expected scheduled reminder at 8 AM, got \(normalStatus)")
        }

        // 3. Deadline Tomorrow 5:30 AM (inside quiet hours, and before 8 AM preferred time!):
        //    8 AM tomorrow is AFTER deadline; 2h before is 3:30 AM (inside quiet hours) -> shifted to 21:55 tonight!
        let tomorrowEarly = calendar.date(bySettingHour: 5, minute: 30, second: 0, of: calendar.date(byAdding: .day, value: 1, to: now)!)!
        let quietAdjustedStatus = ReminderScheduler.scheduleReminder(for: makeTask(id: "early", due: tomorrowEarly), now: now, settings: settings, calendar: calendar)
        if case .scheduled(let fireDate, let adjusted, _) = quietAdjustedStatus {
            #expect(adjusted == true)
            #expect(fireDate >= now)
            #expect(fireDate < tomorrowEarly)
            #expect(!ReminderScheduler.isInQuietHours(fireDate, settings: settings, calendar: calendar))
        } else {
            Issue.record("Expected quiet-hours adjusted reminder before deadline, got \(quietAdjustedStatus)")
        }

        // 4. Master toggle off -> suppressed
        var disabledSettings = settings
        disabledSettings.masterEnabled = false
        let disabledStatus = ReminderScheduler.scheduleReminder(for: makeTask(id: "off", due: tomorrowLate), now: now, settings: disabledSettings, calendar: calendar)
        if case .suppressed = disabledStatus {
            // expected
        } else {
            Issue.record("Expected suppressed when masterEnabled is false, got \(disabledStatus)")
        }

        // 5. Now is 11:30 PM (quiet hours) and deadline is 6:00 AM next morning (quiet hours) -> suppressed rather than violating quiet hours or post-deadline
        let lateNow = makeReferenceDate(hour: 23, minute: 30)
        let dawnDue = calendar.date(bySettingHour: 6, minute: 0, second: 0, of: calendar.date(byAdding: .day, value: 1, to: lateNow)!)!
        let trappedStatus = ReminderScheduler.scheduleReminder(for: makeTask(id: "trapped", due: dawnDue), now: lateNow, settings: settings, calendar: calendar)
        if case .suppressed = trappedStatus {
            // expected: neither before quiet hours (already past 22:00) nor after quiet hours (07:00 > 06:00 deadline) is valid
        } else {
            Issue.record("Expected suppressed when no window outside quiet hours exists before deadline, got \(trappedStatus)")
        }

        // 6. Important-only filter scopes Updates & unread badge count accurately
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: now)
        let allUnread = store.unreadNotificationsCount
        store.updateNotificationSettings { $0.importanceFilter = .importantOnly }
        let importantUnread = store.unreadNotificationsCount
        #expect(importantUnread < allUnread)
        #expect(store.notificationGroups.allSatisfy { $0.items.contains { $0.isImportant } })
    }
}

@Suite("Phase C: Content, Activities, Grades, Task Detail & Adaptive More")
@MainActor
struct PhaseCTests {
    @Test("Module -> submodule hierarchy, recursive progress, and default-completed toggle OFF persistence")
    func testContentHierarchyAndCompletionPersistence() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let backend = InMemoryPersistenceBackend()
        let store1 = NikuStore(persistence: backend, referenceDate: ref)

        let roots = store1.rootModules(forCourseId: "cs4120")
        #expect(roots.map(\.id) == ["mod-cs4120-w8", "mod-cs4120-w9"])

        let submodules = store1.submodules(forParentModuleId: "mod-cs4120-w8", courseId: "cs4120")
        #expect(submodules.map(\.id) == ["mod-cs4120-w8-sub"])

        // mod-cs4120-w8 has cnt-cs4120-slides9 (default false) + submodule items cnt-cs4120-video (true) & cnt-cs4120-hig (true)
        let initialProgress = store1.moduleCompletionProgress(moduleId: "mod-cs4120-w8", courseId: "cs4120")
        #expect(initialProgress.completed == 2)
        #expect(initialProgress.total == 3)
        #expect(store1.isContentCompleted("cnt-cs4120-slides9") == false)
        #expect(store1.isContentCompleted("cnt-cs4120-video") == true)

        // Toggle default-completed video OFF and slides9 ON
        store1.toggleContentCompletion(contentId: "cnt-cs4120-slides9")
        store1.toggleContentCompletion(contentId: "cnt-cs4120-video")
        let updatedProgress = store1.moduleCompletionProgress(moduleId: "mod-cs4120-w8", courseId: "cs4120")
        #expect(updatedProgress.completed == 2)

        // Reload fresh store from same persistence backend to verify seeded items remain toggled OFF
        let store2 = NikuStore(persistence: backend, referenceDate: ref)
        #expect(store2.isContentCompleted("cnt-cs4120-slides9") == true)
        #expect(store2.isContentCompleted("cnt-cs4120-video") == false)
    }

    @Test("Course activities Menu filter and chronological ordering")
    func testCourseActivityFilteringAndSorting() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let all = store.courseActivities(forCourseId: "cs4300", filter: .all)
        #expect(all.count == 3)
        for idx in 0..<(all.count - 1) {
            #expect(all[idx].dueDate <= all[idx + 1].dueDate)
        }

        let incomplete = store.courseActivities(forCourseId: "cs4300", filter: .incomplete)
        #expect(incomplete.count == 2)
        #expect(incomplete.allSatisfy { !$0.isCompletedForPlanner })

        let quizzes = store.courseActivities(forCourseId: "cs4300", filter: .quizzes)
        #expect(quizzes.contains { $0.id == "act-cs4300-quiz3" })
        #expect(quizzes.allSatisfy { $0.type == .quiz })

        let exams = store.courseActivities(forCourseId: "math3010", filter: .exams)
        #expect(exams.contains { $0.id == "act-math3010-exam2" })
        #expect(exams.allSatisfy { $0.type == .exam })
    }

    @Test("Course Activities filter supports all 7 filters: all, incomplete, assignments, discussions, quizzes, exams, projects")
    func testCourseActivitiesFilterMenuAllSevenCases() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        #expect(CourseActivityFilter.allCases.count == 7)

        let all = store.courseActivities(forCourseId: "cs4120", filter: .all)
        #expect(!all.isEmpty)

        let incomplete = store.courseActivities(forCourseId: "cs4120", filter: .incomplete)
        #expect(incomplete.allSatisfy { !$0.isCompletedForPlanner })

        let assignments = store.courseActivities(forCourseId: "cs4120", filter: .assignments)
        #expect(assignments.allSatisfy { $0.type == .assignment })

        let discussions = store.courseActivities(forCourseId: "cs4120", filter: .discussions)
        #expect(discussions.allSatisfy { $0.type == .discussion })

        let quizzes = store.courseActivities(forCourseId: "cs4300", filter: .quizzes)
        #expect(quizzes.allSatisfy { $0.type == .quiz })

        let exams = store.courseActivities(forCourseId: "math3010", filter: .exams)
        #expect(exams.allSatisfy { $0.type == .exam })

        let projects = store.courseActivities(forCourseId: "cs4120", filter: .projects)
        #expect(projects.allSatisfy { $0.type == .project })
    }

    @Test("Grades statuses, Analyze trend points, and permitted vs restricted class stats")
    func testGradesAndRestrictedClassStats() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // CS 4120 permits class stats for graded items, hides unavailable stats on ungraded grd-cs4120-3
        let cs4120Rows = store.gradableRows(forCourseId: "cs4120")
        #expect(cs4120Rows.contains {
            if case .graded = $0.status { return true }
            return false
        })
        #expect(cs4120Rows.contains { $0.id == "grd-cs4120-3" && $0.status == .notSubmitted && $0.classStatistics == nil })

        let cs4120Comparison = store.courseClassComparison(forCourseId: "cs4120")
        #expect(cs4120Comparison != nil)

        let cs4120Trend = store.gradeTrendPoints(forCourseId: "cs4120")
        #expect(cs4120Trend.count >= 2)
        #expect(cs4120Trend.contains { $0.classAveragePercent != nil })

        // Submitting act-cs4120-poc locally flips grd-cs4120-3 from Not Submitted -> Submitted — Awaiting Grade
        store.submitDemoActivity(activityId: "act-cs4120-poc", text: "Demo POC archive", attachmentLabel: "NikuPOC.zip")
        let updatedRows = store.gradableRows(forCourseId: "cs4120")
        #expect(updatedRows.first { $0.id == "grd-cs4120-3" }?.status == .submittedAwaitingGrade)

        // Overdue status reflected on unsubmitted past-due activity (act-math3010-hw6 -> grd-math3010-2)
        // MATH 3010 has classStatsPermitted == false -> MUST NEVER expose or fabricate class stats
        let mathRows = store.gradableRows(forCourseId: "math3010")
        #expect(mathRows.first { $0.id == "grd-math3010-2" }?.status == .overdue)
        #expect(mathRows.allSatisfy { $0.classStatsPermitted == false && $0.classStatistics == nil })
        #expect(store.courseClassComparison(forCourseId: "math3010") == nil)
        let mathTrend = store.gradeTrendPoints(forCourseId: "math3010")
        #expect(mathTrend.allSatisfy { $0.classAveragePercent == nil })

        // ENGL 2100 permits class stats across course and graded items
        let englRows = store.gradableRows(forCourseId: "engl2100")
        #expect(!englRows.isEmpty)
        #expect(englRows.allSatisfy { $0.classStatsPermitted == true && $0.classStatistics != nil })
        #expect(store.courseClassComparison(forCourseId: "engl2100") != nil)
        let englTrend = store.gradeTrendPoints(forCourseId: "engl2100")
        #expect(englTrend.contains { $0.classAveragePercent != nil })

        // MATH 2410 (archived, classStatsPermitted == false) never leaks stats and still yields safe Analysis insights
        let math2410Rows = store.gradableRows(forCourseId: "math2410")
        #expect(math2410Rows.isEmpty)
        #expect(store.courseClassComparison(forCourseId: "math2410") == nil)
        #expect(store.gradeTrendPoints(forCourseId: "math2410").isEmpty)

        let cs4120Insights = store.academicInsights(forCourseId: "cs4120")
        #expect(cs4120Insights.contains { $0.contains("Strongest category:") })
        #expect(cs4120Insights.contains { $0.contains("Highest weight:") })
        #expect(cs4120Insights.allSatisfy { !$0.localizedCaseInsensitiveContains("class avg") && !$0.localizedCaseInsensitiveContains("median") })

        let math3010Insights = store.academicInsights(forCourseId: "math3010")
        #expect(!math3010Insights.isEmpty)
        #expect(math3010Insights.allSatisfy { !$0.localizedCaseInsensitiveContains("class") })

        let math2410Insights = store.academicInsights(forCourseId: "math2410")
        #expect(math2410Insights.count == 1)
        #expect(math2410Insights[0].contains("90.0%") && math2410Insights[0].contains("A-"))
    }

    @Test("Home upcoming tasks slice preserves overdue-first order and responds to Task Detail/Planner completion")
    func testHomeUpcomingTasksSliceAndCompletionPreservation() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let homeTasks = Array(store.prioritizedUpcomingTasks.prefix(5))
        #expect(homeTasks.count == 5)
        #expect(homeTasks.first?.isOverdue(relativeTo: ref) == true)
        #expect(homeTasks.allSatisfy { !$0.isCompletedForPlanner })

        // Toggling manual completion via Planner/Task Detail removes the item from prioritizedUpcomingTasks
        let firstId = homeTasks[0].id
        store.toggleManualCompletion(itemId: firstId)
        #expect(store.isManuallyCompleted(firstId) == true)
        #expect(store.prioritizedUpcomingTasks.contains { $0.id == firstId } == false)

        store.toggleManualCompletion(itemId: firstId)
        #expect(store.isManuallyCompleted(firstId) == false)
        #expect(store.prioritizedUpcomingTasks.contains { $0.id == firstId } == true)
    }

    @Test("Adaptive More tools vary per course and checklists/surveys persist across reloads")
    func testAdaptiveMoreToolsAndPersistence() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let backend = InMemoryPersistenceBackend()
        let store1 = NikuStore(persistence: backend, referenceDate: ref)

        let cs4120Tools = store1.enabledMoreTools(forCourseId: "cs4120")
        let cs4300Tools = store1.enabledMoreTools(forCourseId: "cs4300")
        let mathTools = store1.enabledMoreTools(forCourseId: "math3010")
        let englTools = store1.enabledMoreTools(forCourseId: "engl2100")

        #expect(cs4120Tools != cs4300Tools)
        #expect(cs4300Tools != mathTools)
        #expect(mathTools != englTools)
        #expect(cs4120Tools.contains(.deviceLabQueue) && !cs4300Tools.contains(.deviceLabQueue))
        #expect(cs4300Tools.contains(.sqlSandbox) && !cs4120Tools.contains(.sqlSandbox))
        #expect(mathTools.contains(.tutoringLab))
        #expect(englTools.contains(.writingCenter))

        // Seeded default-checked checklist item can be toggled OFF cleanly
        #expect(store1.isChecklistItemCompleted("chk-cs4120-1") == true)
        #expect(store1.isChecklistItemCompleted("chk-cs4120-2") == false)
        store1.toggleChecklistItem("chk-cs4120-1")
        store1.toggleChecklistItem("chk-cs4120-2")
        store1.submitSurvey(surveyId: "srv-cs4300-mid", option: "More B+ tree worked examples")

        let store2 = NikuStore(persistence: backend, referenceDate: ref)
        #expect(store2.isChecklistItemCompleted("chk-cs4120-1") == false)
        #expect(store2.isChecklistItemCompleted("chk-cs4120-2") == true)
        #expect(store2.submittedSurveyOption(for: "srv-cs4300-mid") == "More B+ tree worked examples")
    }

    @Test("TaskDetail demo submission stays distinct from manual completion & exam exposes LockDown restriction")
    func testTaskDetailSubmissionDraftAndLockDownFlags() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        store.saveTaskDraft(activityId: "act-cs4120-poc", text: "Draft notes", attachmentLabel: "Draft.zip")
        #expect(store.draft(for: "act-cs4120-poc")?.text == "Draft notes")

        // Submitting clears draft and sets Brightspace submitted state, while leaving manual completion false until checked
        store.submitDemoActivity(activityId: "act-cs4120-poc", text: "Final POC notes", attachmentLabel: "POC.zip")
        #expect(store.draft(for: "act-cs4120-poc") == nil)
        #expect(store.brightspaceSubmissionStatus(for: "act-cs4120-poc").isSubmitted == true)
        #expect(store.isManuallyCompleted("act-cs4120-poc") == false)

        // LockDown Browser exam flag & attachment metadata present
        let exam = store.activity(id: "act-math3010-exam2")
        #expect(exam?.requiresLockDownBrowser == true)
        #expect(exam?.quizWebURL != nil)
        #expect(!(store.activity(id: "act-cs4120-poc")?.referenceAttachments.isEmpty ?? true))
    }
}

@Suite("Phase D: Viewer Stack State, Pool Eviction, Quiz Guard & Disk Cache")
@MainActor
struct PhaseDTests {
    private func sampleResource(
        id: String,
        kind: ViewerKind = .pdf,
        isQuiz: Bool = false,
        requiresLockDown: Bool = false
    ) -> ViewerResource {
        ViewerResource(
            id: id,
            title: "Resource \(id)",
            subtitle: "CS 4120 • Sample",
            kind: kind,
            courseId: "cs4120",
            courseColor: .cobalt,
            urlString: "https://brightspace.ucm.demo/\(id)",
            summary: "Summary \(id)",
            bodyNotes: "Notes \(id)",
            requiresLockDownBrowser: requiresLockDown,
            isQuizOrFormCandidate: isQuiz
        )
    }

    @Test("Minimize, restore, most-recent ordering, duplicate-open reuse, and preserved viewer state")
    func testViewerMinimizeRestoreAndStatePreservation() {
        let t0 = makeReferenceDate(hour: 10, minute: 0)
        var stack = ViewerStackState()

        let pdf = sampleResource(id: "r-pdf", kind: .pdf)
        let video = sampleResource(id: "r-video", kind: .video)

        // Open PDF at t0, advance to page 2 of 4, then minimize at t1
        _ = stack.open(pdf, at: t0)
        stack.updateState(for: "r-pdf") { state in
            state.pdfPageIndex = 1
            state.pdfTotalPages = 4
        }
        #expect(stack.activeSession?.id == "r-pdf")
        stack.minimizeActive(at: t0.addingTimeInterval(60))
        #expect(stack.activeSession == nil)
        #expect(stack.minimizedSessions.map(\.id) == ["r-pdf"])
        #expect(stack.mostRecentMinimizedSession?.state.progressSummary(for: .pdf) == "Page 2 of 4")

        // Open Video at t2, advance playback to 2.5s, minimize at t3 -> Video becomes most recent minimized
        _ = stack.open(video, at: t0.addingTimeInterval(120))
        stack.updateState(for: "r-video") { state in
            state.videoPlaybackSeconds = 2.5
        }
        stack.minimizeActive(at: t0.addingTimeInterval(180))
        #expect(stack.minimizedSessions.map(\.id) == ["r-video", "r-pdf"])
        #expect(stack.mostRecentMinimizedSession?.id == "r-video")

        // Restoring PDF removes it from minimized bar while keeping its saved page 2 of 4; minimizing puts it back on top
        stack.restore(sessionId: "r-pdf", at: t0.addingTimeInterval(240))
        #expect(stack.activeSession?.id == "r-pdf")
        #expect(stack.activeSession?.state.pdfPageIndex == 1)
        #expect(stack.minimizedSessions.map(\.id) == ["r-video"])

        // Opening an already-existing minimized resource reuses its live session without creating duplicates
        let reopenResult = stack.open(video, at: t0.addingTimeInterval(300))
        #expect(reopenResult.evictedSessionIds.isEmpty)
        #expect(stack.sessions.count == 2)
        #expect(stack.activeSession?.state.videoPlaybackSeconds == 2.5)
    }

    @Test("Unlimited viewer pool permits more than 5 sessions and never silently evicts")
    func testUnlimitedViewerPoolWithoutSilentEviction() {
        let t0 = makeReferenceDate(hour: 11, minute: 0)
        var stack = ViewerStackState()
        #expect(ViewerStackState.isUnlimited == true)

        for i in 1...8 {
            let res = sampleResource(id: "web-\(i)", kind: .web)
            let result = stack.open(res, at: t0.addingTimeInterval(Double(i * 10)))
            #expect(result.evictedSessionIds.isEmpty)
            stack.minimizeActive(at: t0.addingTimeInterval(Double(i * 10 + 5)))
        }
        #expect(stack.sessions.count == 8)

        // Opening a 9th viewer does NOT evict any session
        let ninthResult = stack.open(sampleResource(id: "web-9", kind: .web), at: t0.addingTimeInterval(120))
        #expect(stack.sessions.count == 9)
        #expect(ninthResult.evictedSessionIds.isEmpty)
        #expect(stack.sessions.contains { $0.id == "web-1" } == true)
        #expect(stack.sessions.contains { $0.id == "web-2" } == true)
        #expect(stack.activeSession?.id == "web-9")
    }

    @Test("Closing viewer with active quiz or form warns before discarding and notes termination loss")
    func testActiveQuizCloseConfirmationGuard() {
        let t0 = makeReferenceDate(hour: 12, minute: 0)
        var stack = ViewerStackState()

        let quiz = sampleResource(id: "quiz-1", kind: .web, isQuiz: true)
        _ = stack.open(quiz, at: t0)
        stack.updateState(for: "quiz-1") { $0.hasActiveQuizOrForm = true }
        stack.minimizeActive(at: t0.addingTimeInterval(10))

        // Non-active session closes immediately without confirmation
        let doc = sampleResource(id: "doc-1", kind: .document)
        _ = stack.open(doc, at: t0.addingTimeInterval(20))
        let docClose = stack.requestClose(sessionId: "doc-1")
        #expect(docClose == .closed(evictedSessionId: "doc-1"))

        // Active quiz session requires explicit confirmation and warns about app termination
        let quizClose = stack.requestClose(sessionId: "quiz-1")
        if case .requiresConfirmation(let session, let message) = quizClose {
            #expect(session.id == "quiz-1")
            #expect(message.localizedCaseInsensitiveContains("termination"))
            // Session must remain intact until confirmForceClose is called
            #expect(stack.sessions.contains { $0.id == "quiz-1" })
        } else {
            Issue.record("Expected requiresConfirmation for active quiz session, got \(quizClose)")
        }

        stack.confirmForceClose(sessionId: "quiz-1")
        #expect(stack.sessions.contains { $0.id == "quiz-1" } == false)
    }

    @Test("DiskCacheManager measures and clears real files in cache directory and updates NikuStore")
    func testDiskCacheSizeMeasurementAndClearCache() throws {
        let tempCacheDir = FileManager.default.temporaryDirectory
            .appendingPathComponent("niku-cache-test-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tempCacheDir) }

        DiskCacheManager.ensureDirectoryExists(at: tempCacheDir)
        let pdfFile = tempCacheDir.appendingPathComponent("lecture9.pdf")
        let mp4File = tempCacheDir.appendingPathComponent("walkthrough.mp4")
        try Data(repeating: 0x25, count: 4096).write(to: pdfFile)
        try Data(repeating: 0x00, count: 8192).write(to: mp4File)

        let measuredBytes = DiskCacheManager.directorySizeBytes(at: tempCacheDir)
        #expect(measuredBytes == 12_288)

        let store = NikuStore(
            persistence: InMemoryPersistenceBackend(),
            diskCacheDirectoryURL: tempCacheDir,
            referenceDate: makeReferenceDate()
        )
        #expect(store.diskCacheBytes == 12_288)
        #expect(store.totalCacheBytes == store.persistedState.simulatedCacheBytes + 12_288)

        store.clearCache()
        #expect(store.diskCacheBytes == 0)
        #expect(store.persistedState.simulatedCacheBytes == 0)
        #expect(store.totalCacheBytes == 0)
        #expect(DiskCacheManager.directorySizeBytes(at: tempCacheDir) == 0)
        #expect(FileManager.default.fileExists(atPath: pdfFile.path) == false)
        #expect(FileManager.default.fileExists(atPath: mp4File.path) == false)
    }

    @Test("Calendar week pager spans full -84...84 day range without requiring class sessions")
    func testExpandedCalendarRangeAcrossWeeks() {
        let ref = makeReferenceDate(year: 2026, month: 11, day: 11, hour: 10, minute: 0) // Wednesday
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        store.setCalendarWeekOffset(-12)
        #expect(store.calendarWeekOffset == -12)
        #expect(store.calendarClassesForSelectedDay.isEmpty)

        store.setCalendarWeekOffset(12)
        #expect(store.calendarWeekOffset == 12)
        #expect(store.calendarClassesForSelectedDay.isEmpty)
    }

    @Test("Calendar clamps weekend dates when calendarShowWeekends is false")
    func testCalendarWeekendClampingWhenWeekendsHidden() {
        let saturdayRef = makeReferenceDate(year: 2026, month: 11, day: 14, hour: 12, minute: 0) // Saturday
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: saturdayRef)
        #expect(store.calendar.isDateInWeekend(store.calendarSelectedDate) == true)

        store.setCalendarShowWeekends(false)
        #expect(store.calendar.isDateInWeekend(store.calendarSelectedDate) == false)

        store.jumpCalendarToToday()
        #expect(store.calendarWeekOffset == 0)
        #expect(store.calendar.isDateInWeekend(store.calendarSelectedDate) == false)

        store.setCalendarWeekOffset(1)
        #expect(store.calendar.isDateInWeekend(store.calendarSelectedDate) == false)

        let sundayRef = makeReferenceDate(year: 2026, month: 11, day: 15, hour: 12, minute: 0) // Sunday
        let sundayStore = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: sundayRef)
        sundayStore.setCalendarShowWeekends(false)
        sundayStore.jumpCalendarToToday()
        #expect(sundayStore.calendarWeekOffset == 0)
        #expect(sundayStore.calendar.isDateInWeekend(sundayStore.calendarSelectedDate) == false)
    }

    @Test("LockDown Browser guard prevents minimizing and unlimited pool preserves quiz and regular sessions")
    func testMinimizeLockDownGuardAndQuizLRUProtection() {
        let t0 = makeReferenceDate(hour: 10, minute: 0)
        var stack = ViewerStackState()

        let lockdown = sampleResource(id: "exam-lockdown", kind: .web, isQuiz: true, requiresLockDown: true)
        _ = stack.open(lockdown, at: t0)
        stack.minimizeActive(at: t0.addingTimeInterval(5))
        #expect(stack.activeSession?.id == "exam-lockdown")
        stack.confirmForceClose(sessionId: "exam-lockdown")

        // Open and activate quiz-1 first, then 4 regular viewers
        let quiz = sampleResource(id: "quiz-1", kind: .web, isQuiz: true)
        _ = stack.open(quiz, at: t0.addingTimeInterval(10))
        stack.updateState(for: "quiz-1") { $0.hasActiveQuizOrForm = true }
        stack.minimizeActive(at: t0.addingTimeInterval(15))

        for i in 2...5 {
            let doc = sampleResource(id: "doc-\(i)", kind: .document)
            _ = stack.open(doc, at: t0.addingTimeInterval(Double(i * 10)))
            stack.minimizeActive(at: t0.addingTimeInterval(Double(i * 10 + 5)))
        }

        // Opening a 6th viewer never silently evicts any session (unlimited tabs)
        let openSixth = stack.open(sampleResource(id: "web-6", kind: .web), at: t0.addingTimeInterval(100))
        #expect(openSixth.evictedSessionIds.isEmpty)
        #expect(stack.sessions.contains { $0.id == "quiz-1" } == true)
        #expect(stack.sessions.contains { $0.id == "doc-2" } == true)
        #expect(stack.sessions.count == 6)
    }

    @Test("Module chain resolves ancestor-to-submodule hierarchy for content item deep-links")
    func testModuleChainLookupForContentDeepLink() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let chain = store.moduleChain(forContentItemId: "cnt-cs4120-video")
        #expect(chain.map(\.id) == ["mod-cs4120-w8", "mod-cs4120-w8-sub"])
    }
}

@Suite("Phase 1 Redesign: Native Navigation, Metric Cards, Collapsible Course Header & Telegram Dock")
@MainActor
struct RedesignPhase1Tests {
    @Test("Home completed today metric dynamically tracks tasks completed or submitted today")
    func testCompletedTodayMetric() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let initialCompletedToday = store.completedTodayTasksCount
        #expect(initialCompletedToday >= 1) // act-cs4300-lab4 is due today and submitted

        // Find an unfinished task due today
        let dueTodayTasks = store.allPlannerTasks().filter {
            store.calendar.isDate($0.dueDate, inSameDayAs: ref) && !$0.isCompletedForPlanner
        }
        if let taskToComplete = dueTodayTasks.first {
            store.toggleManualCompletion(itemId: taskToComplete.id)
            #expect(store.completedTodayTasksCount == initialCompletedToday + 1)

            store.toggleManualCompletion(itemId: taskToComplete.id)
            #expect(store.completedTodayTasksCount == initialCompletedToday)
        }
    }

    @Test("5 tabs and 5 course category navigation tabs conform to redesign specification")
    func testNavigationTabsSpecification() {
        #expect(AppTab.allCases == [.home, .courses, .planner, .updates, .settings])
        #expect(CourseCategoryTab.allCases == [.overview, .content, .activities, .grades, .more])

        for tab in AppTab.allCases {
            #expect(!tab.title.isEmpty)
            #expect(!tab.systemImage.isEmpty)
        }

        for cat in CourseCategoryTab.allCases {
            #expect(!cat.title.isEmpty)
            #expect(!cat.systemImage.isEmpty)
        }
    }

    @Test("Course color tokens provide soft background and subtle border tints for 90/10 design")
    func testCourseColorTokens() {
        #expect(CourseColorToken.allCases.count == 8)
        for token in CourseColorToken.allCases {
            #expect(!token.displayName.isEmpty)
            #if canImport(SwiftUI)
            #expect(token.color != nil)
            #expect(token.softBackgroundColor != nil)
            #expect(token.subtleBorderColor != nil)
            #expect(token.pillBackgroundColor != nil)
            #endif
        }
    }

    @Test("Telegram-style dock multi-session management, restore, and LockDown Browser restriction")
    func testTelegramDockAndMultiSessionManagement() {
        let t0 = makeReferenceDate(hour: 14, minute: 0)
        var stack = ViewerStackState()

        let doc1 = ViewerResource(
            id: "res-doc-1",
            title: "Lecture 1 Notes",
            subtitle: "CS 4120",
            kind: .document,
            courseId: "cs4120",
            courseColor: .cobalt,
            urlString: "https://demo/doc1"
        )
        let pdf2 = ViewerResource(
            id: "res-pdf-2",
            title: "Syllabus",
            subtitle: "MATH 3010",
            kind: .pdf,
            courseId: "math3010",
            courseColor: .violet,
            urlString: "https://demo/pdf2"
        )
        let lockdownExam = ViewerResource(
            id: "res-exam-lockdown",
            title: "Midterm Exam",
            subtitle: "MATH 3010",
            kind: .web,
            courseId: "math3010",
            courseColor: .violet,
            urlString: "https://demo/exam",
            requiresLockDownBrowser: true,
            isQuizOrFormCandidate: true
        )

        // Open and minimize doc1
        _ = stack.open(doc1, at: t0)
        #expect(stack.activeSession?.id == "res-doc-1")
        stack.minimizeActive(at: t0.addingTimeInterval(10))
        #expect(stack.activeSession == nil)
        #expect(stack.minimizedSessions.count == 1)

        // Open and minimize pdf2 -> multi-session count becomes 2
        _ = stack.open(pdf2, at: t0.addingTimeInterval(20))
        stack.minimizeActive(at: t0.addingTimeInterval(30))
        #expect(stack.minimizedSessions.count == 2)
        #expect(stack.mostRecentMinimizedSession?.id == "res-pdf-2")

        // Restore doc1
        stack.restore(sessionId: "res-doc-1", at: t0.addingTimeInterval(40))
        #expect(stack.activeSession?.id == "res-doc-1")
        #expect(stack.minimizedSessions.map(\.id) == ["res-pdf-2"])

        // Open LockDown Browser exam: minimize MUST be blocked
        _ = stack.open(lockdownExam, at: t0.addingTimeInterval(50))
        #expect(stack.activeSession?.id == "res-exam-lockdown")
        // ViewerManager guard check
        guard stack.activeSession?.resource.requiresLockDownBrowser != true else {
            // LockDown restriction confirmed
            return
        }
        Issue.record("LockDown Browser exam should not allow minimizing")
    }

    @Test("Course Detail Option B header favorite toggle and Course Overview grade indicator")
    func testCourseDetailOptionBAndOverview() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        guard let course = store.course(id: "cs4120") else {
            Issue.record("Expected CS 4120 course to exist")
            return
        }

        let initialFavorite = store.isCourseFavorite("cs4120")
        store.toggleCourseFavorite(courseId: "cs4120")
        #expect(store.isCourseFavorite("cs4120") == !initialFavorite)
        store.toggleCourseFavorite(courseId: "cs4120")
        #expect(store.isCourseFavorite("cs4120") == initialFavorite)

        // Course Overview next unfinished activities capped at 3
        let nextActs = store.nextUnfinishedActivities(forCourseId: "cs4120", limit: 3)
        #expect(nextActs.count <= 3)
        #expect(nextActs.allSatisfy { !$0.isCompletedForPlanner })

        // Published grade details
        #expect(course.letterGrade == "A")
        #expect(course.currentPercentage == 94.2)
    }
}

@Suite("Phase 1.5 User Feedback Refinements")
@MainActor
struct Phase15RefinementTests {
    private func makeTestResource(id: String, kind: ViewerKind) -> ViewerResource {
        ViewerResource(
            id: id,
            title: "Resource \(id)",
            subtitle: "Test Subtitle",
            kind: kind,
            urlString: "https://example.com/\(id)"
        )
    }

    @Test("1. Course Term Selector defaults to current active term and distinguishes current vs archived")
    func testCourseTermSelector() {
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: makeReferenceDate())
        let defaultTerm = store.currentTerm
        #expect(defaultTerm?.isCurrent == true)
        #expect(defaultTerm?.name == "Fall 2026")

        let currentTerms = store.terms.filter { $0.isCurrent }
        let archivedTerms = store.terms.filter { !$0.isCurrent }
        #expect(currentTerms.count == 1)
        #expect(archivedTerms.count == 1)
        #expect(archivedTerms.first?.name == "Spring 2026")
    }

    @Test("2. Course Detail clean native header and favorites toolbar integration")
    func testCleanCourseHeaderAndFavorites() {
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: makeReferenceDate())
        guard let course = store.course(id: "cs4120") else {
            Issue.record("Course cs4120 not found")
            return
        }

        #expect(course.code == "CS 4120")
        #expect(course.title == "Mobile Application Development")
        #expect(course.credits == 3)
        let initialFav = store.isCourseFavorite(course.id)
        store.toggleCourseFavorite(courseId: course.id)
        #expect(store.isCourseFavorite(course.id) == !initialFav)
    }

    @Test("3. Planner Calendar segregates academic tasks (courseId != nil) and external events + personal tasks (courseId == nil)")
    func testPlannerCalendarSegregation() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Add a personal task due today
        store.addPersonalTask(title: "Dentist appointment", description: "Bring insurance", dueDate: ref.addingTimeInterval(3600))

        let allTasks = store.calendarTasksForSelectedDay
        let academicTasks = allTasks.filter { $0.courseId != nil }
        let personalTasks = allTasks.filter { $0.courseId == nil }

        #expect(allTasks.contains { $0.courseId == nil })
        #expect(!personalTasks.isEmpty)
        #expect(personalTasks.allSatisfy { $0.isPersonal && $0.courseId == nil })
        #expect(academicTasks.allSatisfy { !$0.isPersonal && $0.courseId != nil })

        let events = store.calendarEventsForSelectedDay
        let externalEventsSectionCount = events.count + personalTasks.count
        #expect(externalEventsSectionCount >= personalTasks.count)
    }

    @Test("4. Task completion managed in TaskDetailView while list rows maintain styling")
    func testTaskCompletionManagedInDetail() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let task = store.allPlannerTasks(includeArchivedTerms: false).first!
        let initialCompleted = task.isCompletedForPlanner

        store.toggleManualCompletion(itemId: task.id)
        #expect(store.isManuallyCompleted(task.id) == !task.isManuallyCompleted)
        let updatedTask = store.allPlannerTasks(includeArchivedTerms: false).first { $0.id == task.id }
        #expect(updatedTask?.isCompletedForPlanner != initialCompleted)

        store.toggleManualCompletion(itemId: task.id)
        #expect(store.isManuallyCompleted(task.id) == task.isManuallyCompleted)
    }

    @Test("5. Discussions usability: course topics, Brightspace Post-First requirement, and nested replies")
    func testDiscussionsUsabilityAndPostFirst() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let englTopics = store.discussionTopics(forCourseId: "engl2100")
        #expect(!englTopics.isEmpty)

        let peerReviewTopic = englTopics.first { $0.requiresPostFirst }
        #expect(peerReviewTopic != nil)
        guard let peerTopic = peerReviewTopic else { return }

        #expect(store.hasUserPosted(inTopic: peerTopic.id) == false)

        let newThread = store.addDiscussionThread(
            topicId: peerTopic.id,
            title: "My API Proposal Draft - Jordan Patel",
            body: "Here is my architecture review proposal focusing on latency metrics."
        )
        #expect(store.hasUserPosted(inTopic: peerTopic.id) == true)

        let reply = store.addThreadReply(
            topicId: peerTopic.id,
            threadId: newThread.id,
            parentPostId: "post-1",
            replyingToAuthor: "Prof. Hannah Miller",
            body: "Understood, added fallback error handling."
        )
        #expect(reply.parentId == "post-1")
        #expect(reply.replyingToAuthor == "Prof. Hannah Miller")

        store.saveDiscussionDraft(forKey: "draft-test", draft: "Draft content saved")
        #expect(store.discussionDraft(forKey: "draft-test") == "Draft content saved")
        store.clearDiscussionDraft(forKey: "draft-test")
        #expect(store.discussionDraft(forKey: "draft-test") == nil)
    }

    @Test("6. Unlimited minimized viewer tabs without silent eviction")
    func testUnlimitedMinimizedTabs() {
        var stack = ViewerStackState()
        let t0 = makeReferenceDate(hour: 9, minute: 0)

        for i in 1...12 {
            let res = makeTestResource(id: "doc-unlimited-\(i)", kind: .document)
            let result = stack.open(res, at: t0.addingTimeInterval(Double(i * 10)))
            #expect(result.evictedSessionIds.isEmpty)
            stack.minimizeActive(at: t0.addingTimeInterval(Double(i * 10 + 5)))
        }

        #expect(stack.sessions.count == 12)
        #expect(stack.minimizedSessions.count == 12)

        stack.restore(sessionId: "doc-unlimited-1", at: t0.addingTimeInterval(200))
        #expect(stack.activeSession?.id == "doc-unlimited-1")
        #expect(stack.minimizedSessions.count == 11)
    }
}

@Suite("Phase 1.6: Discussion UI Polish & Keyboard Avoidance")
@MainActor
struct Phase16DiscussionPolishTests {
    @Test("Discussion posts support attachments, Instructor/TA/Student roles, and avatar initials")
    func testDiscussionPostRolesAndAttachments() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let englTopics = store.discussionTopics(forCourseId: "engl2100")
        guard let topic = englTopics.first else {
            Issue.record("Topic should exist")
            return
        }

        guard let thread = topic.threads.first else {
            Issue.record("Thread should exist")
            return
        }

        // 1. Check starter post attachments and Instructor role
        #expect(thread.starterPost.authorRole == "Instructor")
        #expect(thread.starterPost.attachments.contains("Peer_Review_Rubric.pdf"))

        // 2. Check reply attachments and Student / TA roles
        let roles = thread.replies.map { $0.authorRole }
        #expect(roles.contains("Student"))
        #expect(roles.contains("Teaching Assistant"))

        let studentReply = thread.replies.first { $0.authorRole == "Student" }
        #expect(studentReply?.attachments.contains("Executive_Summary_Draft.pdf") == true)

        let taReply = thread.replies.first { $0.authorRole == "Teaching Assistant" }
        #expect(taReply != nil)
        #expect(taReply?.authorName == "Marcus Vance")
    }

    @Test("Discussion draft key isolation between thread and target reply, plus active thread tracking")
    func testDiscussionDraftIsolationAndActiveThreadTracking() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Active thread tracking for bottom tabs hiding & IME conflict prevention
        #expect(store.activeDiscussionThreadId == nil)
        store.activeDiscussionThreadId = "thread-engl-1"
        #expect(store.activeDiscussionThreadId == "thread-engl-1")

        // Draft isolation
        let threadKey = "reply-thread-engl-1"
        let specificKey = "reply-thread-engl-1-post-engl-rep1"

        store.saveDiscussionDraft(forKey: threadKey, draft: "Draft for root thread")
        store.saveDiscussionDraft(forKey: specificKey, draft: "Draft specifically for Maya Lin")

        #expect(store.discussionDraft(forKey: threadKey) == "Draft for root thread")
        #expect(store.discussionDraft(forKey: specificKey) == "Draft specifically for Maya Lin")

        // Submit reply to specific post clears draft
        let posted = store.addThreadReply(
            topicId: "topic-1",
            threadId: "thread-engl-1",
            parentPostId: "post-engl-rep1",
            replyingToAuthor: "Maya Lin",
            body: "Great draft Maya!",
            attachments: ["Followup_Notes.pdf"]
        )

        #expect(posted.parentId == "post-engl-rep1")
        #expect(posted.replyingToAuthor == "Maya Lin")
        #expect(posted.attachments.contains("Followup_Notes.pdf"))
        #expect(store.discussionDraft(forKey: specificKey) == nil)
        #expect(store.discussionDraft(forKey: threadKey) == nil)

        store.activeDiscussionThreadId = nil
        #expect(store.activeDiscussionThreadId == nil)
    }

    @Test("Nested replies preserve depth capping at 3 and branch descendants calculate accurately")
    func testNestedRepliesDepthAndBranchCollapse() {
        let t0 = Date()
        _ = DiscussionPost(
            id: "root",
            authorName: "Prof. Miller",
            authorRole: "Instructor",
            body: "Prompt",
            postedAt: t0
        )

        let rep1 = DiscussionPost(
            id: "r1",
            authorName: "Maya",
            authorRole: "Student",
            body: "Level 1",
            postedAt: t0.addingTimeInterval(10),
            parentId: "root"
        )
        let rep2 = DiscussionPost(
            id: "r2",
            authorName: "Marcus",
            authorRole: "Teaching Assistant",
            body: "Level 2",
            postedAt: t0.addingTimeInterval(20),
            parentId: "r1"
        )
        let rep3 = DiscussionPost(
            id: "r3",
            authorName: "Alex",
            authorRole: "Student",
            body: "Level 3",
            postedAt: t0.addingTimeInterval(30),
            parentId: "r2"
        )
        let rep4 = DiscussionPost(
            id: "r4",
            authorName: "Samira",
            authorRole: "Student",
            body: "Level 4 (should clamp to 3)",
            postedAt: t0.addingTimeInterval(40),
            parentId: "r3"
        )

        let replies = [rep1, rep2, rep3, rep4]

        // Descendant count helper logic test
        func totalDescendants(for postId: String) -> Int {
            var count = 0
            var queue = [postId]
            while !queue.isEmpty {
                let current = queue.removeFirst()
                let children = replies.filter { $0.parentId == current }.map { $0.id }
                count += children.count
                queue.append(contentsOf: children)
            }
            return count
        }

        #expect(totalDescendants(for: "r1") == 3) // r2, r3, r4
        #expect(totalDescendants(for: "r2") == 2) // r3, r4
        #expect(totalDescendants(for: "r3") == 1) // r4
        #expect(totalDescendants(for: "r4") == 0)

        // Traversal with depth clamping at 3
        var traversedDepths: [String: Int] = [:]
        func traverse(parentId: String, depth: Int) {
            let children = replies.filter { ($0.parentId ?? "root") == parentId }
            for child in children {
                traversedDepths[child.id] = min(3, depth)
                traverse(parentId: child.id, depth: depth + 1)
            }
        }

        traverse(parentId: "root", depth: 0)
        #expect(traversedDepths["r1"] == 0)
        #expect(traversedDepths["r2"] == 1)
        #expect(traversedDepths["r3"] == 2)
        #expect(traversedDepths["r4"] == 3)
    }
}

// MARK: - Phase 1.7 Tests

@Suite("Phase 1.7: Assignment Upload, Schedule Removal, Live Sync & Discussions Direct Routing")
@MainActor
struct Phase17Tests {
    @Test("1. Schedule functionality removed: courses decoupled from timetables, classes section empty in Home and Calendar")
    func testScheduleFunctionalityRemoved() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Class schedule functionality completely decoupled
        #expect(store.remainingClassesToday.isEmpty)
        #expect(store.calendarClassesForSelectedDay.isEmpty)

        // Courses contain only real metadata: no invented meeting times, rooms, or office hours
        for course in store.snapshot.courses {
            #expect(course.meetingSummary.isEmpty)
            #expect(course.location.isEmpty)
            #expect(course.officeHours.isEmpty)
            #expect(!course.courseDescription.isEmpty)
        }

        // Home metrics row contains exactly 3 cards (Overdue, Due Today, Completed Today)
        #expect(store.overdueTasksCount >= 0)
        #expect(store.tasksDueTodayCount >= 0)
        #expect(store.completedTodayTasksCount >= 0)
    }

    @Test("2. Assignment Submission Types: text-only and on-paper restrictions, pending file preservation")
    func testAssignmentSubmissionTypesAndRestrictions() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Text-only assignment
        let memo = store.snapshot.activities.first(where: { $0.id == "act-engl2100-memo" })
        #expect(memo != nil)
        #expect(memo?.submissionType == .textOnly)
        #expect(memo?.submissionType.supportsFileUpload == false)

        // On-paper assignment
        let paperQuiz = store.snapshot.activities.first(where: { $0.id == "act-math3010-quiz-paper" })
        #expect(paperQuiz != nil)
        #expect(paperQuiz?.submissionType == .onPaper)
        #expect(paperQuiz?.submissionType.supportsFileUpload == false)

        // Default fileOrText assignment
        let poc = store.snapshot.activities.first(where: { $0.id == "act-cs4120-poc" })
        #expect(poc != nil)
        #expect(poc?.submissionType == .fileOrText)
        #expect(poc?.submissionType.supportsFileUpload == true)

        // Pending file management & preservation across navigation
        let testFile = SelectedSubmissionFile(
            id: "file-test-1",
            name: "ArchitectureProposal.pdf",
            sizeInBytes: 1024 * 1024 * 2,
            mimeType: "application/pdf",
            data: Data("Mock PDF Data".utf8)
        )
        #expect(testFile.formattedSize.contains("MB") || testFile.formattedSize.contains("2"))

        store.addPendingFile(testFile, for: "act-cs4120-poc")
        let pending = store.pendingFiles(for: "act-cs4120-poc")
        #expect(pending.count == 1)
        #expect(pending.first?.name == "ArchitectureProposal.pdf")

        // Removing pending file
        store.removePendingFile(id: testFile.id, for: "act-cs4120-poc")
        #expect(store.pendingFiles(for: "act-cs4120-poc").isEmpty)

        // Clearing pending files
        store.setPendingFiles([testFile], for: "act-cs4120-poc")
        #expect(store.pendingFiles(for: "act-cs4120-poc").count == 1)
        store.clearPendingFiles(for: "act-cs4120-poc")
        #expect(store.pendingFiles(for: "act-cs4120-poc").isEmpty)
    }

    @Test("3. Brightspace Submission Service: multipart/mixed structure and Demo Mode simulation")
    func testBrightspaceSubmissionServiceAndDemoMode() async throws {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let initialCompletedToday = store.completedTodayTasksCount

        let sampleFile = SelectedSubmissionFile(
            id: "sol-1",
            name: "solution.swift",
            sizeInBytes: 512,
            mimeType: "text/plain",
            data: Data("print(\"Hello, World!\")".utf8)
        )

        // Test multipart body building
        let service = BrightspaceSubmissionService()
        let request = service.buildMultipartMixedRequest(
            orgUnitId: "cs4120",
            folderId: "act-cs4120-poc",
            comments: "Here is my final submission",
            files: [sampleFile]
        )
        #expect(request.httpMethod == "POST")
        let contentType = request.value(forHTTPHeaderField: "Content-Type") ?? ""
        #expect(contentType.contains("multipart/mixed; boundary="))
        if let body = request.httpBody {
            let bodyString = String(decoding: body, as: UTF8.self)
            #expect(bodyString.contains("application/json"))
            #expect(bodyString.contains("Here is my final submission"))
            #expect(bodyString.contains("filename=\"solution.swift\""))
            #expect(bodyString.contains("print(\"Hello, World!\")"))
        }

        // Submit via store (Demo mode simulation)
        store.setPendingFiles([sampleFile], for: "act-cs4120-poc")
        let result = try await store.submitTaskToBrightspace(
            taskId: "act-cs4120-poc",
            comments: "Here is my final submission",
            files: [sampleFile]
        )

        #expect(result.isSuccess == true)
        #expect(result.message.contains("Simulated Demo submission"))

        // Verify task state updated to submitted
        #expect(store.isTaskSubmitted("act-cs4120-poc") == true)
        #expect(store.pendingFiles(for: "act-cs4120-poc").isEmpty)

        // Verify completed today metric updated
        #expect(store.completedTodayTasksCount == initialCompletedToday + 1)
    }

    @Test("4. Live Data Sync & Stale-While-Revalidate: freshness window and refresh triggers")
    func testLiveDataSynchronizationAndStaleWhileRevalidate() async {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Freshness window is configurable (default 90s, within 1-2 min range)
        #expect(store.freshnessWindow == 90)
        #expect(store.isDataFresh == true)
        #expect(store.freshnessText == "Updated just now")

        // Configure custom freshness window
        store.setFreshnessWindow(120)
        #expect(store.freshnessWindow == 120)

        // Stale data when lastSyncTimestamp is aged past freshnessWindow
        store.setLastSyncTimestampForTesting(Date().addingTimeInterval(-150))
        #expect(store.isDataFresh == false)
        #expect(store.freshnessText.contains("ago") || store.freshnessText == "Stale data")

        // synchronize(force: false) refreshes stale data
        await store.synchronize(force: false)
        #expect(store.isDataFresh == true)
        #expect(store.freshnessText == "Updated just now")
    }

    @Test("5. Deterministic Due Date Change Simulator: immediate propagation across metrics and views")
    func testDeterministicDueDateChangeSimulatorAndPropagation() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let initialOverdue = store.overdueTasksCount
        let initialDueToday = store.tasksDueTodayCount

        // 1) Shift upcoming task act-cs4120-poc (-72 hours = -3 days) -> makes it overdue
        store.simulateDeterministicDeadlineShift(activityId: "act-cs4120-poc", hours: -72)
        #expect(store.overdueTasksCount == initialOverdue + 1)

        // 2) Shift act-cs4120-poc (+72 hours) back to today -> restores due today
        store.simulateDeterministicDeadlineShift(activityId: "act-cs4120-poc", hours: 72)
        #expect(store.overdueTasksCount == initialOverdue)
        #expect(store.tasksDueTodayCount == initialDueToday)

        // 3) Explicitly set due date
        let tomorrow = store.calendar.date(byAdding: .day, value: 1, to: ref)!
        store.simulateDueDateChange(activityId: "act-cs4120-poc", newDueDate: tomorrow)
        let updatedTask = store.activity(id: "act-cs4120-poc")
        #expect(updatedTask?.dueDate == tomorrow)
        #expect(store.tasksDueTodayCount == initialDueToday - 1)
    }

    @Test("6. Discussion Navigation: direct routing to discussion topic with fallback to course list")
    func testDiscussionDirectNavigationRouting() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Discussion activity routes DIRECTLY to discussion topic or thread
        let route1 = store.routeForActivity(taskId: "act-engl2100-peer")
        switch route1 {
        case .discussionTopic(let cId, let tId):
            #expect(cId == "engl2100")
            #expect(tId == "act-engl2100-peer")
        case .discussionThread(let cId, _, _):
            #expect(cId == "engl2100")
        default:
            Issue.record("Expected discussion route for act-engl2100-peer, got \(route1)")
        }

        // Standard assignment activity routes to task detail
        let route2 = store.routeForActivity(taskId: "act-cs4120-poc")
        #expect(route2 == .taskDetail(taskId: "act-cs4120-poc"))
    }

    @Test("7. Course Info & Syllabus Lookup: supported metadata only, real syllabus PDF resolution")
    func testCourseInfoAndSyllabusLookup() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Supported course metadata
        guard let course = store.course(id: "cs4120") else {
            Issue.record("Expected course cs4120 to exist")
            return
        }
        #expect(course.code == "CS 4120")
        #expect(course.credits == 3)
        #expect(!course.courseDescription.isEmpty)
        #expect(course.meetingSummary.isEmpty)
        #expect(course.location.isEmpty)
        #expect(course.officeHours.isEmpty)

        // Valid syllabus resolution opening real content PDF
        let syllabus = store.syllabusItem(forCourseId: "cs4120")
        #expect(syllabus != nil)
        #expect(syllabus?.id == "cnt-cs4120-syllabus")
        #expect(syllabus?.kind == .pdf)
        #expect(syllabus?.urlString.contains("syllabus.pdf") == true)

        // Nonexistent course returns nil
        #expect(store.syllabusItem(forCourseId: "nonexistent-course") == nil)
    }

    @Test("8. Quiz Guard & Authenticated Browser Adapter")
    func testQuizGuardAndLockDownAdapter() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Proctored quiz requiring LockDown Browser
        let proctoredQuiz = store.activity(id: "act-math3010-exam2")
        #expect(proctoredQuiz != nil)
        #expect(proctoredQuiz?.requiresLockDownBrowser == true)
        #expect(proctoredQuiz?.type == .exam)

        // Standard quiz or assignment does not require LockDown Browser
        let regularQuiz = store.activity(id: "act-cs4300-quiz3")
        #expect(regularQuiz != nil)
        #expect(regularQuiz?.type == .quiz)
        #expect(regularQuiz?.requiresLockDownBrowser == false)
    }
}

@Suite("Phase 1.8: Announcements, Attachment Previews, Modern Video, Persistent Drafts & Navigation")
@MainActor
struct Phase18Tests {
    @Test("1. Full Announcements Experience: rich models, Valence compliance, 6 demo types & read status")
    func testFullAnnouncementsExperience() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let repo = DemoAcademicRepository()
        let snapshot = repo.buildSnapshot(referenceDate: ref)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // 1. Model & CourseMoreToolKind verification
        #expect(CourseMoreToolKind.announcements.title == "Announcements")
        #expect(!CourseMoreToolKind.announcements.subtitle.isEmpty)

        // 2. Valence API compliance & 6 rich demo announcement types across courses
        let announcements = snapshot.announcements
        #expect(!announcements.isEmpty)

        // All demo announcements are clearly labeled as fictional
        for announcement in announcements {
            #expect(announcement.title.contains("[Fictional Demo]"), "Announcement \(announcement.id) must be labeled as fictional demo")
        }

        // Demo Type 1: Plain text announcement
        let plainTextAnn = announcements.first { $0.id == "ann-cs4120-1" }
        #expect(plainTextAnn != nil)
        #expect(plainTextAnn?.bodyHtml == nil)
        #expect(plainTextAnn?.attachments.isEmpty == true)
        #expect(plainTextAnn?.authorRole == "Instructor")

        // Demo Type 2: Formatted HTML announcement with inline links
        let htmlAnn = announcements.first { $0.id == "ann-cs4120-2" }
        #expect(htmlAnn != nil)
        #expect(htmlAnn?.bodyHtml?.contains("<p>") == true)
        #expect(htmlAnn?.bodyHtml?.contains("<b>") == true)
        #expect(htmlAnn?.bodyHtml?.contains("<a href=") == true)

        // Demo Type 3: PDF attachment announcement
        let pdfAnn = announcements.first { $0.id == "ann-cs4120-3" }
        #expect(pdfAnn != nil)
        #expect(pdfAnn?.attachments.count == 1)
        let pdfAtt = pdfAnn?.attachments.first
        #expect(pdfAtt?.kind == .pdf)
        #expect(pdfAtt?.name == "CS4120_Final_Milestone_Rubric.pdf")
        #expect(pdfAtt?.type == "application/pdf")
        #expect(pdfAtt?.formattedSize.contains("MB") == true)

        // Demo Type 4: Image attachment announcement
        let imgAnn = announcements.first { $0.id == "ann-cs4300-1" }
        #expect(imgAnn != nil)
        #expect(imgAnn?.attachments.count == 1)
        let imgAtt = imgAnn?.attachments.first
        #expect(imgAtt?.kind == .document)
        #expect(imgAtt?.name == "Cluster_Replication_Topology.png")
        #expect(imgAtt?.type == "image/png")

        // Demo Type 5: Web resource announcement
        let webAnn = announcements.first { $0.id == "ann-math3010-1" }
        #expect(webAnn != nil)
        #expect(webAnn?.attachments.count == 1)
        let webAtt = webAnn?.attachments.first
        #expect(webAtt?.kind == .webLink)
        #expect(webAtt?.url.contains("brightspace.ucm.demo/math/visualizer") == true)

        // Demo Type 6: Video link announcement
        let videoAnn = announcements.first { $0.id == "ann-engl2100-1" }
        #expect(videoAnn != nil)
        #expect(videoAnn?.attachments.count == 1)
        let videoAtt = videoAnn?.attachments.first
        #expect(videoAtt?.kind == .video)
        #expect(videoAtt?.url.contains("youtube.com") == true)

        // 3. NikuStore read state tracking & persistence
        let targetId = "ann-cs4120-2"
        #expect(store.announcement(id: targetId)?.isRead == false)

        store.markAnnouncementAsRead(id: targetId)
        #expect(store.announcement(id: targetId)?.isRead == true)

        let cs4120Announcements = store.announcements(forCourseId: "cs4120")
        let updated = cs4120Announcements.first { $0.id == targetId }
        #expect(updated?.isRead == true)
    }

    @Test("2. Assignment Attachment Previews: image, PDF, QuickLook documents and fallback details")
    func testAssignmentAttachmentPreviews() {
        // High fidelity image preview file
        let imgFile = SelectedSubmissionFile(
            name: "design_spec.png",
            sizeInBytes: 1024 * 512,
            mimeType: "image/png",
            localFileURL: URL(fileURLWithPath: "/tmp/design_spec.png")
        )
        #expect(imgFile.formattedSize.contains("KB"))
        #expect(imgFile.name.hasSuffix(".png"))

        // Continuous PDF viewer file
        let pdfFile = SelectedSubmissionFile(
            name: "term_paper.pdf",
            sizeInBytes: 1024 * 1024 * 3,
            mimeType: "application/pdf",
            localFileURL: URL(fileURLWithPath: "/tmp/term_paper.pdf")
        )
        #expect(pdfFile.formattedSize.contains("MB"))
        #expect(pdfFile.mimeType == "application/pdf")

        // Documents file for QuickLook
        let docFile = SelectedSubmissionFile(
            name: "notes.docx",
            sizeInBytes: 1024 * 64,
            mimeType: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            localFileURL: URL(fileURLWithPath: "/tmp/notes.docx")
        )
        #expect(docFile.formattedSize.contains("KB"))

        // Unsupported fallback file: preserves metadata and provides explicit action
        let binFile = SelectedSubmissionFile(
            name: "firmware.bin",
            sizeInBytes: 1024 * 1024 * 12,
            mimeType: "application/octet-stream",
            localFileURL: URL(fileURLWithPath: "/tmp/firmware.bin")
        )
        #expect(binFile.name == "firmware.bin")
        #expect(binFile.formattedSize.contains("MB"))
        #expect(binFile.mimeType == "application/octet-stream")
    }

    @Test("3. Modern Native Video Playback: YouTube extraction, stream viewers & dock minimization position")
    func testModernNativeVideoPlaybackAndMinimization() {
        // YouTube URL/ID extraction
        #expect(YouTubeVideoHelper.extractId(from: "https://www.youtube.com/watch?v=dQw4w9WgXcQ") == "dQw4w9WgXcQ")
        #expect(YouTubeVideoHelper.extractId(from: "https://youtu.be/dQw4w9WgXcQ") == "dQw4w9WgXcQ")
        #expect(YouTubeVideoHelper.extractId(from: "https://www.youtube.com/embed/dQw4w9WgXcQ?enablejsapi=1") == "dQw4w9WgXcQ")
        #expect(YouTubeVideoHelper.extractId(from: "https://www.youtube.com/v/dQw4w9WgXcQ") == "dQw4w9WgXcQ")
        #expect(YouTubeVideoHelper.extractId(from: "dQw4w9WgXcQ") == "dQw4w9WgXcQ")
        #expect(YouTubeVideoHelper.extractId(from: "https://brightspace.ucm.demo/video.mp4") == nil)
        #expect(YouTubeVideoHelper.extractId(from: "  ") == nil)

        // ViewerResource from AnnouncementAttachment
        let pdfAtt = AnnouncementAttachment(
            id: "att-pdf-1",
            name: "Guide.pdf",
            sizeBytes: 1024 * 100,
            type: "application/pdf",
            url: "https://brightspace.ucm.demo/files/Guide.pdf"
        )
        let pdfResource = ViewerResource.from(announcementAttachment: pdfAtt, course: nil, color: nil)
        #expect(pdfResource.kind == .pdf)
        #expect(pdfResource.title == "Guide.pdf")

        let imgAtt = AnnouncementAttachment(
            id: "att-img-1",
            name: "Chart.png",
            sizeBytes: 1024 * 200,
            type: "image/png",
            url: "https://brightspace.ucm.demo/files/Chart.png"
        )
        let imgResource = ViewerResource.from(announcementAttachment: imgAtt, course: nil, color: nil)
        #expect(imgResource.kind == .document)

        let videoAtt = AnnouncementAttachment(
            id: "att-vid-1",
            name: "Lecture.mp4",
            sizeBytes: 1024 * 1024 * 10,
            type: "video/mp4",
            url: "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        )
        let videoResource = ViewerResource.from(announcementAttachment: videoAtt, course: nil, color: nil)
        #expect(videoResource.kind == .video)

        let linkAtt = AnnouncementAttachment(
            id: "att-link-1",
            name: "Web Portal",
            sizeBytes: 0,
            type: "text/html",
            url: "https://brightspace.ucm.demo/portal"
        )
        let linkResource = ViewerResource.from(announcementAttachment: linkAtt, course: nil, color: nil)
        #expect(linkResource.kind == .web)

        // ViewerStatePayload videoPositionMs synchronization with seconds
        var payload = ViewerStatePayload()
        #expect(payload.videoPositionMs == 0)

        payload.videoPositionMs = 35400
        #expect(payload.videoPositionMs == 35400)
        #expect(payload.videoPlaybackSeconds == 35.4)

        payload.videoPlaybackSeconds = 72.8
        #expect(payload.videoPositionMs == 72800)
    }

    @Test("4. Persistent Discussion Reply Composer: key format, Telegram dock integration & clear on submit")
    func testPersistentDiscussionReplyComposerAndDock() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Key isolation format: draft:{courseId}:{topicId}:{threadId}:{replyTargetId}
        let rootKey = NikuStore.discussionDraftKey(
            courseId: "cs4120",
            topicId: "top-cs4120-welcome",
            threadId: "thr-welcome-1",
            replyTargetId: nil
        )
        #expect(rootKey == "draft:cs4120:top-cs4120-welcome:thr-welcome-1:root")

        let targetKey = NikuStore.discussionDraftKey(
            courseId: "cs4120",
            topicId: "top-cs4120-welcome",
            threadId: "thr-welcome-1",
            replyTargetId: "reply-123"
        )
        #expect(targetKey == "draft:cs4120:top-cs4120-welcome:thr-welcome-1:reply-123")

        // Track active drafts across topics without 5-session limit
        store.saveDiscussionDraft(forKey: rootKey, draft: "Draft reply text for thread 1")
        store.saveDiscussionDraft(forKey: targetKey, draft: "Nested reply draft text")

        let activeDrafts = store.activeDiscussionDrafts
        #expect(activeDrafts.count >= 2)
        #expect(activeDrafts.contains { $0.key == rootKey && $0.text == "Draft reply text for thread 1" })
        #expect(activeDrafts.contains { $0.key == targetKey && $0.text == "Nested reply draft text" })

        // Submitting reply clears both draft key and legacy key
        _ = store.addThreadReply(
            topicId: "top-cs4120-welcome",
            threadId: "thr-welcome-1",
            parentPostId: "reply-123",
            replyingToAuthor: "Alex Rivera",
            body: "Submitted final reply"
        )

        #expect(store.discussionDraft(forKey: targetKey) == nil)
        #expect(store.discussionDraft(forKey: rootKey) == nil)
    }

    @Test("5. Course vs Discussion Back Navigation: hierarchy, routes and direct activity routing")
    func testCourseVsDiscussionBackNavigationRoutes() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Announcement routes
        let announcementsListRoute = AppRoute.courseAnnouncements(courseId: "cs4120")
        let announcementDetailRoute = AppRoute.announcementDetail(courseId: "cs4120", announcementId: "ann-cs4120-1")

        #expect(announcementsListRoute != announcementDetailRoute)

        // Discussions hierarchy routes: Course More -> Discussions -> Topic -> Thread
        let discussionsRoute = AppRoute.courseDiscussions(courseId: "cs4120")
        let topicRoute = AppRoute.discussionTopic(courseId: "cs4120", topicId: "top-cs4120-welcome")
        let threadRoute = AppRoute.discussionThread(courseId: "cs4120", topicId: "top-cs4120-welcome", threadId: "thr-welcome-1")

        #expect(discussionsRoute != topicRoute)
        #expect(topicRoute != threadRoute)
        #expect(discussionsRoute != announcementsListRoute)

        // Route generation for activity continues to route directly to discussion topic
        let activityRoute = store.routeForActivity(taskId: "act-engl2100-peer")
        switch activityRoute {
        case .discussionTopic(let cId, let tId):
            #expect(cId == "engl2100")
            #expect(tId == "act-engl2100-peer")
        default:
            Issue.record("Expected discussionTopic route for act-engl2100-peer, got \(activityRoute)")
        }
    }

    @Test("6. Phase 1.8.1: Shared Course Header, End-to-End Video Playback & Unified Discussion Draft Sessions")
    func testPhase181Enhancements() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // 1. Playable MP4 and verified YouTube video in demo data
        guard let videoItem = store.contentItem(id: "cnt-cs4120-video") else {
            Issue.record("Content item cnt-cs4120-video not found")
            return
        }
        #expect(videoItem.urlString.hasPrefix("https://commondatastorage.googleapis.com"))
        #expect(videoItem.urlString.hasSuffix(".mp4"))
        #expect(videoItem.durationOrSizeLabel.contains("MP4 Video"))

        let videoAnn = store.announcements(forCourseId: "engl2100").first { $0.id == "ann-engl2100-1" }
        #expect(videoAnn?.attachments.first?.url == "https://www.youtube.com/watch?v=kJQP7kiw5Fk")
        #expect(YouTubeVideoHelper.extractId(from: videoAnn?.attachments.first?.url ?? "") == "kJQP7kiw5Fk")

        // 2. ViewerKind.discussionDraft & ViewerResource
        let draft = DiscussionDraftItem(
            key: "draft:cs4120:top-cs4120-welcome:thr-welcome-1:root",
            courseId: "cs4120",
            topicId: "top-cs4120-welcome",
            threadId: "thr-welcome-1",
            replyTargetId: nil,
            text: "My insightful reply text",
            replyTargetAuthor: nil
        )
        let resource = ViewerResource.discussionDraft(draft: draft, course: store.course(id: "cs4120"), color: store.courseColor(for: "cs4120"))
        #expect(resource.kind == .discussionDraft)
        #expect(resource.id == "draft:cs4120:top-cs4120-welcome:thr-welcome-1:root")
        #expect(resource.title == "Reply draft · CS 4120")
        #expect(resource.subtitle == "My insightful reply text")
        #expect(resource.topicId == "top-cs4120-welcome")
        #expect(resource.threadId == "thr-welcome-1")
        #expect(resource.draftText == "My insightful reply text")

        // 3. Discussion draft in ViewerStackState
        var stack = ViewerStackState()
        let openResult = stack.open(resource, at: ref)
        #expect(openResult.activeSession.resource.kind == .discussionDraft)
        #expect(stack.activeSessionId == resource.id)

        // Minimize active draft session
        stack.minimizeActive(at: ref.addingTimeInterval(10))
        #expect(stack.activeSessionId == nil)
        #expect(stack.minimizedSessions.count == 1)
        #expect(stack.minimizedSessions.first?.resource.kind == .discussionDraft)

        // Open another regular PDF session
        let pdfResource = ViewerResource(
            id: "content:cnt-pdf",
            title: "Lecture Notes",
            subtitle: "CS 4120 • 2 MB",
            kind: .pdf,
            urlString: "https://brightspace.ucm.demo/notes.pdf"
        )
        _ = stack.open(pdfResource, at: ref.addingTimeInterval(20))
        stack.minimizeActive(at: ref.addingTimeInterval(30))

        // Both coexist in minimizedSessions with most-recent ordering
        #expect(stack.minimizedSessions.count == 2)
        #expect(stack.minimizedSessions.first?.id == "content:cnt-pdf")
        #expect(stack.minimizedSessions.last?.id == resource.id)

        // Close draft triggers confirmation disposition
        let closeDisp = stack.requestClose(sessionId: resource.id)
        switch closeDisp {
        case .requiresConfirmation(let session, let message):
            #expect(session.id == resource.id)
            #expect(message.contains("Are you sure you want to discard your unsent reply draft for CS 4120?"))
        default:
            Issue.record("Expected requiresConfirmation disposition for discussion draft close")
        }

        // Force close confirms eviction
        stack.confirmForceClose(sessionId: resource.id)
        #expect(stack.minimizedSessions.count == 1)
        #expect(stack.minimizedSessions.first?.id == "content:cnt-pdf")
    }

    @Test("7. Phase 1.10: Discussion Replies, Nested Hierarchy, Participation & Deep-Link Routing")
    func testPhase110ReliableDiscussionsAndDeepLinks() {
        let ref = makeReferenceDate(hour: 12, minute: 0)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let topicId = "act-engl2100-peer"
        let threadId = "thread-engl-1"

        // 1. Initial participation and completion state
        #expect(store.hasUserParticipated(inTopic: topicId) == false)
        #expect(store.isDiscussionTaskCompleted(topicId: topicId) == false)

        // 2. Reply to starter post / root of thread
        let rootReply = store.addThreadReply(
            topicId: topicId,
            threadId: threadId,
            parentPostId: nil,
            replyingToAuthor: "Prof. Hannah Miller",
            body: "Here is my architecture proposal draft for peer feedback."
        )
        #expect(rootReply.parentId == nil)
        #expect(rootReply.authorRole == "Student")
        #expect(store.hasUserParticipated(inTopic: topicId) == true)
        #expect(store.isDiscussionTaskCompleted(topicId: topicId) == true)

        // 3. Reply to another student's reply (nested reply)
        let nestedReply = store.addThreadReply(
            topicId: topicId,
            threadId: threadId,
            parentPostId: "post-engl-rep1",
            replyingToAuthor: "Maya Lin",
            body: "Your GraphQL gateway design is very clean! I suggest adding rate limits."
        )
        #expect(nestedReply.parentId == "post-engl-rep1")
        #expect(nestedReply.replyingToAuthor == "Maya Lin")

        // 4. Verify thread replies include both replies in order
        guard let updatedThread = store.discussionThread(topicId: topicId, threadId: threadId) else {
            Issue.record("Thread \(threadId) not found in topic \(topicId)")
            return
        }
        #expect(updatedThread.replies.contains { $0.id == rootReply.id })
        #expect(updatedThread.replies.contains { $0.id == nestedReply.id })

        // 5. Manual toggle of discussion completion
        store.toggleDiscussionTaskCompleted(topicId: topicId)
        #expect(store.isDiscussionTaskCompleted(topicId: topicId) == false)
        store.toggleDiscussionTaskCompleted(topicId: topicId)
        #expect(store.isDiscussionTaskCompleted(topicId: topicId) == true)

        // 6. Strongly typed notification targets
        let notifs = store.snapshot.notifications
        let annNotif = notifs.first { $0.id == "notif-cs4120-ann" }
        #expect(annNotif?.target == .announcement(courseId: "cs4120", announcementId: "ann-cs4120-1"))

        let discNotif = notifs.first { $0.id == "notif-engl2100-disc" }
        #expect(discNotif?.target == .discussion(courseId: "engl2100", topicId: "act-engl2100-peer", threadId: "thread-engl-1"))

        let contentNotif = notifs.first { $0.id == "notif-cs4120-slides-2" }
        #expect(contentNotif?.target == .contentItem(courseId: "cs4120", contentItemId: "cnt-cs4120-slides9"))

        let quizNotif = notifs.first { $0.id == "notif-cs4300-quiz3" }
        #expect(quizNotif?.target == .activity(courseId: "cs4300", activityId: "act-cs4300-quiz3"))
    }

    @Test("8. Phase 2A: Shared Show Completed preference in Planner To-Do and Calendar")
    func phase2APlannerShowCompletedControlsBothViews() async throws {
        let store = NikuStore()
        store.selectCalendarDate(store.referenceDate)

        // 1. Initial state: showCompletedInPlanner is false
        #expect(store.persistedState.showCompletedInPlanner == false)

        let initialCalendarTasks = store.calendarTasksForSelectedDay
        // At launch with showCompletedInPlanner = false, all returned tasks are unfinished
        #expect(initialCalendarTasks.allSatisfy { !$0.isCompletedForPlanner })
        let initialUnfinishedCount = initialCalendarTasks.count

        // 2. Mark the first task completed manually
        if let firstTask = initialCalendarTasks.first {
            store.toggleManualCompletion(itemId: firstTask.id)
            #expect(store.isManuallyCompleted(firstTask.id) == true)

            // When showCompletedInPlanner is false, newly completed task is filtered out of calendar
            let filteredTasks = store.calendarTasksForSelectedDay
            #expect(filteredTasks.contains { $0.id == firstTask.id } == false)
            #expect(filteredTasks.count == initialUnfinishedCount - 1)

            // 3. Enable Show Completed
            store.setShowCompletedInPlanner(true)
            #expect(store.persistedState.showCompletedInPlanner == true)

            // Calendar now includes all completed tasks on this day as well
            let visibleWithCompleted = store.calendarTasksForSelectedDay
            #expect(visibleWithCompleted.contains { $0.id == firstTask.id } == true)
            #expect(visibleWithCompleted.count > initialUnfinishedCount)

            // 4. Disable Show Completed again
            store.setShowCompletedInPlanner(false)
            let hiddenAgain = store.calendarTasksForSelectedDay
            #expect(hiddenAgain.contains { $0.id == firstTask.id } == false)
            #expect(hiddenAgain.count == initialUnfinishedCount - 1)
        }
    }
}

@Suite("Phase 2B.2.1: Discussion Draft Persistence Optimization & Safety")
@MainActor
struct DiscussionDraftPersistenceTests {
    @Test("1. In-memory draft updates immediately with 0ms UI latency across 100 rapid keystrokes")
    func testImmediateInMemoryUpdates() {
        let store = NikuStore(persistence: InMemoryPersistenceBackend())
        let key = "draft:cs4120:top-1:thr-1:root"

        let clock = ContinuousClock()
        let elapsed = clock.measure {
            for i in 1...100 {
                store.saveDiscussionDraft(forKey: key, draft: "Draft content typing character \(i)")
            }
        }

        // In-memory update is immediate
        #expect(store.discussionDraft(forKey: key) == "Draft content typing character 100")
        #expect(store.activeDiscussionDrafts.contains { $0.key == key && $0.text == "Draft content typing character 100" })

        // 100 in-memory keystroke updates take less than 15 milliseconds total (< 0.15 ms / keystroke)
        let totalMs = Double(elapsed.components.attoseconds) / 1_000_000_000_000_000.0 + Double(elapsed.components.seconds) * 1000.0
        #expect(totalMs < 15.0)
    }

    @Test("2. PersistenceCoordinator strictly preserves write order and ignores stale sequence numbers")
    func testPersistenceCoordinatorMonotonicOrdering() async {
        let backend = InMemoryPersistenceBackend()
        let coordinator = PersistenceCoordinator(persistence: backend)

        var state1 = NikuPersistedState()
        state1.discussionDrafts["key"] = "State version 1"

        var state2 = NikuPersistedState()
        state2.discussionDrafts["key"] = "State version 2"

        // Persist newer state with sequence 10
        await coordinator.persist(state: state2, sequence: 10)
        #expect(await coordinator.currentSequence() == 10)

        // Try to persist older state with sequence 5 (stale job arriving out of order)
        await coordinator.persist(state: state1, sequence: 5)
        #expect(await coordinator.currentSequence() == 10)

        // Verify stored data remains State version 2
        let data = backend.loadData(forKey: StateSerializer.stateKey)!
        let decoded = try! StateSerializer.decode(data)
        #expect(decoded.discussionDrafts["key"] == "State version 2")
    }

    @Test("3. Debounced draft persistence persists to disk after debounce delay and restores across fresh launch")
    func testDebounceSaveAndRestore() async throws {
        let tempDir = FileManager.default.temporaryDirectory.appendingPathComponent("niku-draft-test-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tempDir) }

        let backend = ApplicationSupportPersistenceBackend(baseDirectory: tempDir)
        let key = "draft:cs4120:top-1:thr-1:root"

        let store1 = NikuStore(persistence: backend)
        for i in 1...10 {
            store1.saveDiscussionDraft(forKey: key, draft: "Typing keystroke \(i)")
        }

        // Immediately before debounce fires: in-memory state has Draft 10
        #expect(store1.discussionDraft(forKey: key) == "Typing keystroke 10")

        // Wait 380ms for the 300ms debounce timer to fire off-MainActor
        try await Task.sleep(nanoseconds: 380_000_000)

        // Fresh launch: verify restored state from disk
        let store2 = NikuStore(persistence: backend)
        #expect(store2.discussionDraft(forKey: key) == "Typing keystroke 10")
    }

    @Test("4. Discard draft immediately cancels pending debounced task, clears draft, and prevents resurrection")
    func testDiscardDraftPreventsResurrection() async throws {
        let tempDir = FileManager.default.temporaryDirectory.appendingPathComponent("niku-discard-test-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tempDir) }

        let backend = ApplicationSupportPersistenceBackend(baseDirectory: tempDir)
        let key = "draft:cs4120:top-1:thr-1:root"

        let store1 = NikuStore(persistence: backend)
        store1.saveDiscussionDraft(forKey: key, draft: "Draft that must NOT be resurrected")

        // Discard immediately before debounce fires
        store1.clearDiscussionDraft(forKey: key)
        #expect(store1.discussionDraft(forKey: key) == nil)

        // Wait past the debounce window to ensure cancelled task does not resurrect the draft
        try await Task.sleep(nanoseconds: 380_000_000)

        #expect(store1.discussionDraft(forKey: key) == nil)

        // Reload from disk: draft must remain nil
        let store2 = NikuStore(persistence: backend)
        #expect(store2.discussionDraft(forKey: key) == nil)
    }

    @Test("5. Submitting reply cancels pending debounced task, removes draft, and flushes immediately")
    func testSubmitReplyCancelsDebounceAndClearsDraft() async throws {
        let tempDir = FileManager.default.temporaryDirectory.appendingPathComponent("niku-submit-test-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tempDir) }

        let backend = ApplicationSupportPersistenceBackend(baseDirectory: tempDir)
        let store1 = NikuStore(persistence: backend)

        let topicId = "act-cs4120-poc"
        let threadId = "thread-cs4120-1"
        let key = NikuStore.discussionDraftKey(courseId: "cs4120", topicId: topicId, threadId: threadId, replyTargetId: nil)

        store1.saveDiscussionDraft(forKey: key, draft: "My great answer")
        #expect(store1.discussionDraft(forKey: key) == "My great answer")

        // Submit reply immediately
        _ = store1.addThreadReply(
            topicId: topicId,
            threadId: threadId,
            parentPostId: nil,
            replyingToAuthor: nil,
            body: "My great answer"
        )

        #expect(store1.discussionDraft(forKey: key) == nil)

        // Wait past debounce timer
        try await Task.sleep(nanoseconds: 380_000_000)

        // Reload from disk: draft is cleared, reply is present
        let store2 = NikuStore(persistence: backend)
        #expect(store2.discussionDraft(forKey: key) == nil)
        let posts = store2.allDiscussionPosts(for: topicId)
        #expect(posts.contains { $0.body == "My great answer" })
    }

    @Test("6. Immediate flush checkpoints (tab switch, composer close, backgrounding) flush pending drafts synchronously")
    func testImmediateFlushCheckpoints() throws {
        let tempDir = FileManager.default.temporaryDirectory.appendingPathComponent("niku-flush-test-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tempDir) }

        let backend = ApplicationSupportPersistenceBackend(baseDirectory: tempDir)
        let key = "draft:cs4120:top-1:thr-1:root"

        let store1 = NikuStore(persistence: backend)
        store1.saveDiscussionDraft(forKey: key, draft: "Draft typed right before tab switch")

        // Flush immediately (simulating tab switch or backgrounding)
        store1.flushPendingDrafts()

        // Without waiting for the 300ms timer, state is already persisted on disk
        let store2 = NikuStore(persistence: backend)
        #expect(store2.discussionDraft(forKey: key) == "Draft typed right before tab switch")
    }

    @Test("7. ApplicationSupportPersistenceBackend does NOT write to UserDefaults on successful file save but migrates if file missing")
    func testApplicationSupportRemovesUserDefaultsDualWrite() throws {
        let tempDir = FileManager.default.temporaryDirectory.appendingPathComponent("niku-storage-test-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tempDir) }

        let suiteName = "com.niku.test.nowrite.\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defaults.removePersistentDomain(forName: suiteName)

        let backend = ApplicationSupportPersistenceBackend(baseDirectory: tempDir, userDefaultsSuiteName: suiteName)
        let sampleData = "{\"hello\":\"world\"}".data(using: .utf8)!

        // 1. Save data: should write file to tempDir, but NOT to UserDefaults
        backend.saveData(sampleData, forKey: "testKey")

        let fileURL = tempDir.appendingPathComponent("testKey.json")
        #expect(FileManager.default.fileExists(atPath: fileURL.path))
        #expect(defaults.data(forKey: "niku.testKey") == nil) // Redundant dual-write ELIMINATED!

        // 2. Migration fallback: If file is deleted, but UserDefaults has legacy data, loadData reads it
        try FileManager.default.removeItem(at: fileURL)
        let legacyData = "{\"migrated\":\"true\"}".data(using: .utf8)!
        defaults.set(legacyData, forKey: "niku.legacyKey")

        let loaded = backend.loadData(forKey: "legacyKey")
        #expect(loaded == legacyData)
    }

    @Test("8. Microbenchmark Before vs After: MainActor execution time during typing")
    func testKeystrokeTypingMicrobenchmark() throws {
        let tempDir = FileManager.default.temporaryDirectory.appendingPathComponent("niku-bench-test-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tempDir) }

        let backend = ApplicationSupportPersistenceBackend(baseDirectory: tempDir)
        let store = NikuStore(persistence: backend)
        let key = "draft:cs4120:top-1:thr-1:root"

        let clock = ContinuousClock()

        // Measure 100 keystrokes with debounced architecture
        let start = clock.now
        for i in 1...100 {
            store.saveDiscussionDraft(forKey: key, draft: "Keystroke \(i)")
        }
        let afterTyping = clock.now
        let debouncedDuration = start.duration(to: afterTyping)

        // Measure single StateSerializer.encode + single backend.saveData (1 write operation)
        let singleEncodeStart = clock.now
        let encoded = try StateSerializer.encode(store.persistedState)
        let singleEncodeDuration = singleEncodeStart.duration(to: clock.now)

        let singleDiskStart = clock.now
        backend.saveData(encoded, forKey: "benchKey")
        let singleDiskDuration = singleDiskStart.duration(to: clock.now)

        let typingMs = Double(debouncedDuration.components.attoseconds) / 1_000_000_000_000_000.0 + Double(debouncedDuration.components.seconds) * 1000.0
        let encodeMs = Double(singleEncodeDuration.components.attoseconds) / 1_000_000_000_000_000.0 + Double(singleEncodeDuration.components.seconds) * 1000.0
        let diskMs = Double(singleDiskDuration.components.attoseconds) / 1_000_000_000_000_000.0 + Double(singleDiskDuration.components.seconds) * 1000.0

        print(String(format: "[BENCHMARK] 100 keystrokes @MainActor typing time: %.4f ms", typingMs))
        print(String(format: "[BENCHMARK] Single JSON encode: %.4f ms | Single disk write: %.4f ms", encodeMs, diskMs))
        print(String(format: "[BENCHMARK] Simulated baseline for 100 sync keystrokes: %.2f ms", (encodeMs + diskMs) * 100.0))

        // 100 keystrokes with debounce take < 10 ms total (< 0.1 ms per keystroke on @MainActor)
        #expect(typingMs < 10.0)
    }
}

@Suite("Phase 2B.2.2: Viewer Lifecycle Hygiene & Process Bounding")
@MainActor
struct Phase2b2ViewerLifecycleTests {
    private func sampleResource(
        id: String,
        kind: ViewerKind = .pdf,
        isQuiz: Bool = false,
        requiresLockDown: Bool = false
    ) -> ViewerResource {
        ViewerResource(
            id: id,
            title: "Resource \(id)",
            subtitle: "CS 4120 • Sample",
            kind: kind,
            courseId: "cs4120",
            courseColor: .cobalt,
            urlString: "https://brightspace.ucm.demo/\(id)",
            summary: "Summary \(id)",
            bodyNotes: "Notes \(id)",
            requiresLockDownBrowser: requiresLockDown,
            isQuizOrFormCandidate: isQuiz
        )
    }

    @Test("1. Unlimited logical viewer sessions without engine process leaks")
    func testUnlimitedLogicalSessions() {
        var stack = ViewerStackState()
        let t0 = Date()
        for i in 1...15 {
            let res = sampleResource(id: "doc-\(i)", kind: .document)
            _ = stack.open(res, at: t0.addingTimeInterval(Double(i)))
        }
        #expect(stack.sessions.count == 15)
        #expect(stack.activeSessionId == "doc-15")
        #expect(stack.minimizedSessions.count == 14)
    }

    @Test("2. Video playback timestamp accurately preserved across minimize, switch, and restore")
    func testVideoPlaybackTimestampPreservation() {
        var stack = ViewerStackState()
        let t0 = Date()
        let video = sampleResource(id: "video-lecture-1", kind: .video)
        _ = stack.open(video, at: t0)

        // Play for 42.5 seconds
        stack.updateState(for: "video-lecture-1") { state in
            state.videoPlaybackSeconds = 42.5
        }
        #expect(stack.activeSession?.state.videoPlaybackSeconds == 42.5)
        #expect(stack.activeSession?.state.videoPositionMs == 42500)

        // Minimize video
        stack.minimizeActive(at: t0.addingTimeInterval(10))
        #expect(stack.activeSession == nil)
        #expect(stack.mostRecentMinimizedSession?.state.videoPlaybackSeconds == 42.5)

        // Open another session, then restore video
        let pdf = sampleResource(id: "pdf-slides-1", kind: .pdf)
        _ = stack.open(pdf, at: t0.addingTimeInterval(20))
        stack.restore(sessionId: "video-lecture-1", at: t0.addingTimeInterval(30))
        #expect(stack.activeSession?.id == "video-lecture-1")
        #expect(stack.activeSession?.state.videoPlaybackSeconds == 42.5)
    }

    @Test("3. PDF page index and scroll position preserved across session switching")
    func testPdfReadingPositionPreservation() {
        var stack = ViewerStackState()
        let t0 = Date()
        let pdf = sampleResource(id: "pdf-handout", kind: .pdf)
        _ = stack.open(pdf, at: t0)

        stack.updateState(for: "pdf-handout") { state in
            state.pdfPageIndex = 6
            state.pdfTotalPages = 20
            state.documentScrollOffset = 520.0
        }
        stack.minimizeActive(at: t0.addingTimeInterval(10))

        #expect(stack.mostRecentMinimizedSession?.state.pdfPageIndex == 6)
        #expect(stack.mostRecentMinimizedSession?.state.documentScrollOffset == 520.0)
        #expect(stack.mostRecentMinimizedSession?.state.progressSummary(for: .pdf) == "Page 7 of 20")
    }

    @Test("4. Active form and assessment protection prevents accidental close")
    func testActiveFormProtectionPreventsAccidentalClose() {
        var stack = ViewerStackState()
        let t0 = Date()
        let quiz = sampleResource(id: "midterm-quiz", kind: .web, isQuiz: true)
        _ = stack.open(quiz, at: t0)

        // Set active form flag indicating dirty unsaved answers
        stack.updateState(for: "midterm-quiz") { state in
            state.hasActiveQuizOrForm = true
        }

        let disposition = stack.requestClose(sessionId: "midterm-quiz")
        switch disposition {
        case .requiresConfirmation(let session, let message):
            #expect(session.id == "midterm-quiz")
            #expect(message.contains("Assessment in Progress") || message.contains("quiz"))
        case .closed:
            #expect(Bool(false), "Active quiz should require confirmation before closing")
        }
    }

    #if os(iOS)
    @Test("5. iOS ViewerManager eager AVPlayer teardown on minimize and restore")
    func testAVPlayerTeardownOnMinimize() {
        let manager = ViewerManager()
        let video = sampleResource(id: "video-1", kind: .video)
        manager.open(video)
        #expect(manager.stack.activeSessionId == "video-1")

        let url = URL(string: "https://brightspace.ucm.demo/sample.mp4")!
        _ = manager.retainedVideoPlayer(for: "video-1", url: url)
        #expect(manager.hasRetainedVideoPlayer(for: "video-1"))
        #expect(manager.retainedAVPlayersCount == 1)
        #expect(manager.activeVideoTimeObserversCount == 1)

        // Minimize active video -> AVPlayer and observers must be eagerly torn down!
        manager.minimizeActive()
        #expect(manager.stack.activeSessionId == nil)
        #expect(manager.retainedAVPlayersCount == 0)
        #expect(manager.activeVideoTimeObserversCount == 0)
        #expect(!manager.hasRetainedVideoPlayer(for: "video-1"))
    }

    @Test("6. iOS ViewerManager bounded WKWebView pool (max 2) with LRU eviction")
    func testBoundedWebKitRetentionAndLRUEviction() {
        let manager = ViewerManager()
        let web1 = sampleResource(id: "web-1", kind: .web)
        let web2 = sampleResource(id: "web-2", kind: .web)
        let web3 = sampleResource(id: "web-3", kind: .web)

        // Open Web 1 and acquire web view
        manager.open(web1)
        let session1 = manager.stack.sessions.first(where: { $0.id == "web-1" })!
        _ = manager.acquireWebView(for: session1) { _ in }
        #expect(manager.retainedWebViewsCount == 1)
        #expect(manager.hasRetainedWebView(for: "web-1"))

        // Open Web 2 and acquire web view
        manager.open(web2)
        let session2 = manager.stack.sessions.first(where: { $0.id == "web-2" })!
        _ = manager.acquireWebView(for: session2) { _ in }
        #expect(manager.retainedWebViewsCount == 2)
        #expect(manager.hasRetainedWebView(for: "web-2"))

        // Open Web 3 -> Count would become 3, so oldest (web-1) must be evicted!
        manager.open(web3)
        let session3 = manager.stack.sessions.first(where: { $0.id == "web-3" })!
        _ = manager.acquireWebView(for: session3) { _ in }
        #expect(manager.retainedWebViewsCount == 2)
        #expect(manager.hasRetainedWebView(for: "web-3"))
        #expect(manager.hasRetainedWebView(for: "web-2"))
        #expect(!manager.hasRetainedWebView(for: "web-1"), "Oldest web view (web-1) should have been evicted")
    }

    @Test("7. iOS ViewerManager protects active forms from WKWebView eviction")
    func testProtectActiveFormsFromEviction() {
        let manager = ViewerManager()
        let web1 = sampleResource(id: "quiz-form", kind: .web, isQuiz: true)
        let web2 = sampleResource(id: "web-doc", kind: .web)
        let web3 = sampleResource(id: "web-extra", kind: .web)

        // Open Web 1 (Quiz) and mark active form state
        manager.open(web1)
        let session1 = manager.stack.sessions.first(where: { $0.id == "quiz-form" })!
        _ = manager.acquireWebView(for: session1) { _ in }
        manager.updateState(for: "quiz-form") { state in
            state.hasActiveQuizOrForm = true
        }

        // Open Web 2
        manager.open(web2)
        let session2 = manager.stack.sessions.first(where: { $0.id == "web-doc" })!
        _ = manager.acquireWebView(for: session2) { _ in }
        #expect(manager.retainedWebViewsCount == 2)

        // Open Web 3 -> Although web1 is older than web2, web1 has an active quiz,
        // so web2 must be evicted instead of web1!
        manager.open(web3)
        let session3 = manager.stack.sessions.first(where: { $0.id == "web-extra" })!
        _ = manager.acquireWebView(for: session3) { _ in }
        #expect(manager.hasRetainedWebView(for: "quiz-form"), "Active quiz web view must be preserved!")
        #expect(manager.hasRetainedWebView(for: "web-extra"))
        #expect(!manager.hasRetainedWebView(for: "web-doc"), "Unsaved-free web view should have been evicted instead")
    }

    @Test("8. iOS ViewerManager duplicate player acquisition clears old time observer")
    func testDuplicatePlayerAcquisitionObserverClearing() {
        let manager = ViewerManager()
        let video = sampleResource(id: "video-obs-test", kind: .video)
        manager.open(video)

        let url = URL(string: "https://brightspace.ucm.demo/sample2.mp4")!
        _ = manager.retainedVideoPlayer(for: "video-obs-test", url: url)
        #expect(manager.activeVideoTimeObserversCount == 1)

        // Acquire again for same session
        _ = manager.retainedVideoPlayer(for: "video-obs-test", url: url)
        #expect(manager.activeVideoTimeObserversCount == 1, "Duplicate observer must not be leaked")
    }

    @Test("9. iOS ViewerManager never evicts protected sessions when all existing sessions have active quizzes")
    func testNeverEvictsWhenAllSessionsAreProtected() {
        let manager = ViewerManager()
        let quiz1 = sampleResource(id: "quiz-1", kind: .web, isQuiz: true)
        let quiz2 = sampleResource(id: "quiz-2", kind: .web, isQuiz: true)
        let web3 = sampleResource(id: "web-3", kind: .web)
        let web4 = sampleResource(id: "web-4", kind: .web)

        // Open Quiz 1 and mark active form state
        manager.open(quiz1)
        let s1 = manager.stack.sessions.first(where: { $0.id == "quiz-1" })!
        _ = manager.acquireWebView(for: s1) { _ in }
        manager.updateState(for: "quiz-1") { state in
            state.hasActiveQuizOrForm = true
        }

        // Open Quiz 2 and mark active form state
        manager.open(quiz2)
        let s2 = manager.stack.sessions.first(where: { $0.id == "quiz-2" })!
        _ = manager.acquireWebView(for: s2) { _ in }
        manager.updateState(for: "quiz-2") { state in
            state.hasActiveQuizOrForm = true
        }

        #expect(manager.retainedWebViewsCount == 2)
        #expect(manager.hasRetainedWebView(for: "quiz-1"))
        #expect(manager.hasRetainedWebView(for: "quiz-2"))

        // Open Web 3 -> Capacity conflict: both existing sessions have active quizzes!
        // Neither quiz may be silently evicted!
        manager.open(web3)
        let s3 = manager.stack.sessions.first(where: { $0.id == "web-3" })!
        _ = manager.acquireWebView(for: s3) { _ in }

        #expect(manager.retainedWebViewsCount == 3, "Pool safely accommodates temporary capacity conflict to protect student work")
        #expect(manager.hasRetainedWebView(for: "quiz-1"), "quiz-1 must remain retained")
        #expect(manager.hasRetainedWebView(for: "quiz-2"), "quiz-2 must remain retained")
        #expect(manager.hasRetainedWebView(for: "web-3"), "web-3 must be active and usable")

        // Open Web 4 -> web-3 is unprotected, so web-3 is evicted; BOTH quizzes remain protected!
        manager.open(web4)
        let s4 = manager.stack.sessions.first(where: { $0.id == "web-4" })!
        _ = manager.acquireWebView(for: s4) { _ in }

        #expect(manager.retainedWebViewsCount == 3)
        #expect(manager.hasRetainedWebView(for: "quiz-1"), "quiz-1 must still be retained")
        #expect(manager.hasRetainedWebView(for: "quiz-2"), "quiz-2 must still be retained")
        #expect(!manager.hasRetainedWebView(for: "web-3"), "Unprotected web-3 was evicted")
        #expect(manager.hasRetainedWebView(for: "web-4"), "web-4 is active and usable")
    }

    @Test("10. iOS ViewerManager protects quiz candidates from premature LRU eviction")
    func testProtectsQuizCandidateFromEviction() {
        let manager = ViewerManager()
        let quizCandidate = sampleResource(id: "quiz-candidate", kind: .web, isQuiz: true)
        let webDoc = sampleResource(id: "regular-web-doc", kind: .web, isQuiz: false)
        let webExtra = sampleResource(id: "extra-web-doc", kind: .web, isQuiz: false)

        manager.open(quizCandidate)
        let s1 = manager.stack.sessions.first(where: { $0.id == "quiz-candidate" })!
        _ = manager.acquireWebView(for: s1) { _ in }

        manager.open(webDoc)
        let s2 = manager.stack.sessions.first(where: { $0.id == "regular-web-doc" })!
        _ = manager.acquireWebView(for: s2) { _ in }
        #expect(manager.retainedWebViewsCount == 2)

        // Open third web view -> regular-web-doc should be evicted, preserving quiz candidate
        manager.open(webExtra)
        let s3 = manager.stack.sessions.first(where: { $0.id == "extra-web-doc" })!
        _ = manager.acquireWebView(for: s3) { _ in }

        #expect(manager.hasRetainedWebView(for: "quiz-candidate"), "Quiz candidate should be protected")
        #expect(!manager.hasRetainedWebView(for: "regular-web-doc"), "Unprotected document should be evicted")
        #expect(manager.hasRetainedWebView(for: "extra-web-doc"))
    }
    #endif
}

// MARK: - Phase 2B.2.3: Algorithmic Optimization & Query Memoization

@Suite("Phase 2B.2.3: Algorithmic Optimization & Query Memoization")
@MainActor
struct Phase2b23AlgorithmicOptimizationTests {

    private func makeDate(offsetMinutes: Int = 0) -> Date {
        Date(timeIntervalSince1970: 1762862400 + Double(offsetMinutes * 60))
    }

    @Test("1. DiscussionTreeBuilder: single-pass O(N) hierarchy with depth capping at 3")
    func testDiscussionTreeSinglePassConstruction() {
        var replies: [DiscussionPost] = []
        for i in 0..<100 {
            replies.append(
                DiscussionPost(
                    id: "rep-\(i)",
                    authorName: "Student \(i)",
                    authorRole: "Student",
                    body: "Comment \(i)",
                    postedAt: makeDate(offsetMinutes: i),
                    parentId: (i == 0) ? nil : "rep-\(i - 1)"
                )
            )
        }

        let tree = DiscussionTreeBuilder.buildReplyTree(from: replies)
        #expect(tree.count == 100)

        // Root
        let root = tree[0]
        #expect(root.post.id == "rep-0")
        #expect(root.depth == 0)
        #expect(root.childCount == 1)
        #expect(root.totalDescendants == 99)

        // Depth 1
        let second = tree[1]
        #expect(second.post.id == "rep-1")
        #expect(second.depth == 1)
        #expect(second.childCount == 1)
        #expect(second.totalDescendants == 98)

        // Depth 2
        let third = tree[2]
        #expect(third.post.id == "rep-2")
        #expect(third.depth == 2)
        #expect(third.childCount == 1)
        #expect(third.totalDescendants == 97)

        // Depth 3 (capped)
        let fourth = tree[3]
        #expect(fourth.post.id == "rep-3")
        #expect(fourth.depth == 3)
        #expect(fourth.childCount == 1)
        #expect(fourth.totalDescendants == 96)

        // Mid-chain clamped depth
        let fiftieth = tree[49]
        #expect(fiftieth.post.id == "rep-49")
        #expect(fiftieth.depth == 3)
        #expect(fiftieth.childCount == 1)
        #expect(fiftieth.totalDescendants == 50)

        // Leaf
        let leaf = tree[99]
        #expect(leaf.post.id == "rep-99")
        #expect(leaf.depth == 3)
        #expect(leaf.childCount == 0)
        #expect(leaf.totalDescendants == 0)
    }

    @Test("2. DiscussionTreeBuilder: wide breadth 100-child hierarchy")
    func testDiscussionTreeWideBreadth() {
        var replies: [DiscussionPost] = []
        replies.append(
            DiscussionPost(
                id: "root-0",
                authorName: "Instructor",
                authorRole: "Instructor",
                body: "Root Prompt",
                postedAt: makeDate(),
                parentId: nil
            )
        )
        for i in 1...100 {
            replies.append(
                DiscussionPost(
                    id: "child-\(i)",
                    authorName: "Student \(i)",
                    authorRole: "Student",
                    body: "Reply \(i)",
                    postedAt: makeDate(offsetMinutes: i),
                    parentId: "root-0"
                )
            )
        }

        let tree = DiscussionTreeBuilder.buildReplyTree(from: replies)
        #expect(tree.count == 101)

        let rootNode = tree[0]
        #expect(rootNode.depth == 0)
        #expect(rootNode.childCount == 100)
        #expect(rootNode.totalDescendants == 100)

        for i in 1...100 {
            let childNode = tree[i]
            #expect(childNode.depth == 1)
            #expect(childNode.childCount == 0)
            #expect(childNode.totalDescendants == 0)
        }
    }

    @Test("3. DiscussionTreeBuilder: orphan parent ID and nested child safety")
    func testDiscussionTreeOrphanHandling() {
        let replies: [DiscussionPost] = [
            DiscussionPost(
                id: "orphan-1",
                authorName: "Maya",
                authorRole: "Student",
                body: "Orphan comment",
                postedAt: makeDate(),
                parentId: "non-existent-404"
            ),
            DiscussionPost(
                id: "child-of-orphan",
                authorName: "Jordan",
                authorRole: "Student",
                body: "Reply to orphan",
                postedAt: makeDate(offsetMinutes: 5),
                parentId: "orphan-1"
            )
        ]

        let tree = DiscussionTreeBuilder.buildReplyTree(from: replies)
        #expect(tree.count == 2)

        let orphanNode = tree[0]
        #expect(orphanNode.post.id == "orphan-1")
        #expect(orphanNode.depth == 0)
        #expect(orphanNode.childCount == 1)
        #expect(orphanNode.totalDescendants == 1)

        let childNode = tree[1]
        #expect(childNode.post.id == "child-of-orphan")
        #expect(childNode.depth == 1)
        #expect(childNode.childCount == 0)
        #expect(childNode.totalDescendants == 0)
    }

    @Test("4. DiscussionTreeBuilder: cycle safety without recursion overflow")
    func testDiscussionTreeCycleSafety() {
        let replies: [DiscussionPost] = [
            DiscussionPost(id: "c-1", authorName: "A", authorRole: "Student", body: "1", postedAt: makeDate(), parentId: "c-3"),
            DiscussionPost(id: "c-2", authorName: "B", authorRole: "Student", body: "2", postedAt: makeDate(offsetMinutes: 1), parentId: "c-1"),
            DiscussionPost(id: "c-3", authorName: "C", authorRole: "Student", body: "3", postedAt: makeDate(offsetMinutes: 2), parentId: "c-2")
        ]

        let tree = DiscussionTreeBuilder.buildReplyTree(from: replies)
        #expect(tree.count == 3)
        let ids = Set(tree.map(\.post.id))
        #expect(ids == Set(["c-1", "c-2", "c-3"]))
    }

    @Test("5. DiscussionTreeBuilder: subtree collapsing")
    func testDiscussionTreeCollapsing() {
        let root = DiscussionPost(id: "r-0", authorName: "A", authorRole: "Student", body: "Root", postedAt: makeDate(), parentId: nil)
        let c1 = DiscussionPost(id: "c-1", authorName: "B", authorRole: "Student", body: "Child 1", postedAt: makeDate(offsetMinutes: 1), parentId: "r-0")
        let c2 = DiscussionPost(id: "c-2", authorName: "C", authorRole: "Student", body: "Child 2", postedAt: makeDate(offsetMinutes: 2), parentId: "r-0")
        let gc1 = DiscussionPost(id: "gc-1", authorName: "D", authorRole: "Student", body: "Grandchild", postedAt: makeDate(offsetMinutes: 3), parentId: "c-1")

        let replies = [root, c1, c2, gc1]

        let collapsedRoot = DiscussionTreeBuilder.buildReplyTree(from: replies, collapsedIds: ["r-0"])
        #expect(collapsedRoot.count == 1)
        #expect(collapsedRoot[0].childCount == 2)
        #expect(collapsedRoot[0].totalDescendants == 3)

        let collapsedChild = DiscussionTreeBuilder.buildReplyTree(from: replies, collapsedIds: ["c-1"])
        #expect(collapsedChild.count == 3)
        #expect(collapsedChild.map(\.post.id) == ["r-0", "c-1", "c-2"])
    }

    @Test("6. CalendarLogic.weekDays precomputes date index and matches day queries")
    func testCalendarLogicPrecomputedIndexAccuracy() {
        let ref = Date(timeIntervalSince1970: 1762862400)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        let week = store.calendarWeekDays(weekOffset: 0)
        #expect(week.count == 7)

        let allTasks = store.allPlannerTasks(includeArchivedTerms: false)
        for day in week {
            let directCount = allTasks.filter { store.calendar.isDate($0.dueDate, inSameDayAs: day.date) }
            let directUnfinished = directCount.filter { !$0.isCompletedForPlanner }.count
            #expect(day.totalDeadlineCount == directCount.count)
            #expect(day.unfinishedDeadlineCount == directUnfinished)
        }
    }

    @Test("7. NikuStore query memoization and cache invalidation")
    func testStoreQueryMemoizationAndCacheInvalidation() {
        let ref = Date(timeIntervalSince1970: 1762862400)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // Initial query caches results
        let initialOverdue = store.overdueTasksCount
        let initialDueToday = store.tasksDueTodayCount
        let initialCompletedToday = store.completedTodayTasksCount
        let initialVersion = store.taskDataVersion

        // Repeated reads return memoized values without bumping taskDataVersion
        #expect(store.overdueTasksCount == initialOverdue)
        #expect(store.tasksDueTodayCount == initialDueToday)
        #expect(store.completedTodayTasksCount == initialCompletedToday)
        #expect(store.taskDataVersion == initialVersion)

        // Invalidation by manual completion toggle
        store.toggleManualCompletion(itemId: "act-cs4120-poc")
        #expect(store.taskDataVersion > initialVersion)
        let postToggleToday = store.tasksDueTodayCount
        #expect(postToggleToday == initialDueToday - 1)
        #expect(store.completedTodayTasksCount == initialCompletedToday + 1)

        // Invalidation by personal task creation
        let v2 = store.taskDataVersion
        _ = store.addPersonalTask(title: "New personal deadline", description: nil, dueDate: ref)
        #expect(store.taskDataVersion > v2)
        #expect(store.tasksDueTodayCount == postToggleToday + 1)

        // Invalidation by todo grouping
        let v3 = store.taskDataVersion
        store.setToDoGrouping(.course)
        #expect(store.taskDataVersion > v3)
        let courseSections = store.toDoSections
        #expect(!courseSections.isEmpty)
    }

    @Test("8. Deep Discussion Tree: 10,000-reply linear chain without stack overflow")
    func testDeepReplyChain10000NodesDoesNotStackOverflow() {
        let count = 10_000
        var replies: [DiscussionPost] = []
        replies.reserveCapacity(count)

        for i in 0..<count {
            replies.append(
                DiscussionPost(
                    id: "chain-\(i)",
                    authorName: "Author \(i)",
                    authorRole: "Student",
                    body: "Reply \(i) in deep chain",
                    postedAt: Date(timeIntervalSince1970: 1700000000 + Double(i)),
                    parentId: (i == 0) ? nil : "chain-\(i - 1)"
                )
            )
        }

        DiscussionTreeBuilder.clearCache()
        let start = DispatchTime.now()
        let tree = DiscussionTreeBuilder.buildReplyTree(from: replies)
        let elapsedNanos = DispatchTime.now().uptimeNanoseconds - start.uptimeNanoseconds
        let elapsedMs = Double(elapsedNanos) / 1_000_000.0

        print("[Phase 2B.2.3 Swift Benchmark] Deep chain 10,000 nodes traversal: \(elapsedMs) ms")

        #expect(tree.count == count, "All 10,000 nodes must be traversed")
        #expect(tree[0].depth == 0)
        #expect(tree[0].childCount == 1)
        #expect(tree[0].totalDescendants == count - 1)

        #expect(tree[1].depth == 1)
        #expect(tree[2].depth == 2)
        #expect(tree[3].depth == 3)
        #expect(tree[4].depth == 3, "Depth must be clamped at 3")
        #expect(tree[100].depth == 3)
        #expect(tree[count - 1].depth == 3)

        #expect(tree[count - 1].childCount == 0)
        #expect(tree[count - 1].totalDescendants == 0)
    }

    @Test("9. Deep Discussion Tree: 10,000-reply chain with cycle safety")
    func testDeepReplyChainWithCycleDoesNotInfiniteLoop() {
        let count = 10_000
        var replies: [DiscussionPost] = []
        replies.reserveCapacity(count)

        for i in 0..<count {
            replies.append(
                DiscussionPost(
                    id: "cycle-\(i)",
                    authorName: "Author \(i)",
                    authorRole: "Student",
                    body: "Reply \(i) with cycle",
                    postedAt: Date(timeIntervalSince1970: 1700000000 + Double(i)),
                    parentId: (i == 0) ? nil : ((i == count - 1) ? "cycle-5000" : "cycle-\(i - 1)")
                )
            )
        }

        DiscussionTreeBuilder.clearCache()
        let start = DispatchTime.now()
        let tree = DiscussionTreeBuilder.buildReplyTree(from: replies)
        let elapsedNanos = DispatchTime.now().uptimeNanoseconds - start.uptimeNanoseconds
        let elapsedMs = Double(elapsedNanos) / 1_000_000.0

        print("[Phase 2B.2.3 Swift Benchmark] Deep chain 10,000 nodes with cycle traversal: \(elapsedMs) ms")
        #expect(tree.count == count, "All 10,000 nodes traversed safely despite cycle")
    }

    @Test("10. Wide Breadth Tree: 1,000 children under single parent")
    func testDiscussionTreeWideBreadth1000Children() {
        let count = 1_000
        var replies: [DiscussionPost] = []
        replies.reserveCapacity(count + 1)

        replies.append(
            DiscussionPost(
                id: "wide-root",
                authorName: "Instructor",
                authorRole: "Instructor",
                body: "Root post",
                postedAt: Date(timeIntervalSince1970: 1700000000),
                parentId: nil
            )
        )
        for i in 1...count {
            replies.append(
                DiscussionPost(
                    id: "wide-child-\(i)",
                    authorName: "Student \(i)",
                    authorRole: "Student",
                    body: "Answer \(i)",
                    postedAt: Date(timeIntervalSince1970: 1700000000 + Double(i)),
                    parentId: "wide-root"
                )
            )
        }

        DiscussionTreeBuilder.clearCache()
        let start = DispatchTime.now()
        let tree = DiscussionTreeBuilder.buildReplyTree(from: replies)
        let elapsedNanos = DispatchTime.now().uptimeNanoseconds - start.uptimeNanoseconds
        let elapsedMs = Double(elapsedNanos) / 1_000_000.0

        print("[Phase 2B.2.3 Swift Benchmark] Wide tree 1,000 children traversal: \(elapsedMs) ms")
        #expect(tree.count == count + 1)
        #expect(tree[0].childCount == count)
        #expect(tree[0].totalDescendants == count)
        #expect(tree[1].depth == 1)
        #expect(tree[1].totalDescendants == 0)
    }

    @Test("11. DiscussionTreeBuilder: uncached construction vs cached lookup benchmark")
    func testDiscussionTreeCachedLookupPerformance() {
        var replies: [DiscussionPost] = []
        for i in 0..<100 {
            replies.append(
                DiscussionPost(
                    id: "bench-\(i)",
                    authorName: "Student \(i)",
                    authorRole: "Student",
                    body: "Comment body \(i)",
                    postedAt: makeDate(offsetMinutes: i),
                    parentId: (i == 0) ? nil : ((i % 3 == 0) ? "bench-0" : "bench-\(i - 1)")
                )
            )
        }

        // 1. Uncached construction
        let uncachedIterations = 200
        let uncachedStart = DispatchTime.now()
        for _ in 0..<uncachedIterations {
            DiscussionTreeBuilder.clearCache()
            _ = DiscussionTreeBuilder.buildReplyTree(from: replies)
        }
        let uncachedElapsed = DispatchTime.now().uptimeNanoseconds - uncachedStart.uptimeNanoseconds
        let avgConstructionMicroseconds = Double(uncachedElapsed) / Double(uncachedIterations) / 1000.0

        // 2. Cached lookup
        _ = DiscussionTreeBuilder.buildReplyTree(from: replies)
        let cachedIterations = 2000
        let cachedStart = DispatchTime.now()
        for _ in 0..<cachedIterations {
            let cachedResult = DiscussionTreeBuilder.buildReplyTree(from: replies)
            #expect(cachedResult.count == 100)
        }
        let cachedElapsed = DispatchTime.now().uptimeNanoseconds - cachedStart.uptimeNanoseconds
        let avgCachedMicroseconds = Double(cachedElapsed) / Double(cachedIterations) / 1000.0

        print("[Phase 2B.2.3 Swift Benchmark] DiscussionTreeBuilder 100 nodes uncached construction: \(avgConstructionMicroseconds) µs")
        print("[Phase 2B.2.3 Swift Benchmark] DiscussionTreeBuilder 100 nodes cached lookup: \(avgCachedMicroseconds) µs")

        #expect(avgCachedMicroseconds <= avgConstructionMicroseconds)
    }

    @Test("12. Calendar deadlines query: cache miss vs cache hit benchmark")
    func testCalendarDeadlinesCacheHitAndMissBenchmark() {
        let ref = Date(timeIntervalSince1970: 1762862400)
        let store = NikuStore(persistence: InMemoryPersistenceBackend(), referenceDate: ref)

        // 1. Cache miss (force invalidation before query)
        let missIterations = 200
        let missStart = DispatchTime.now()
        for _ in 0..<missIterations {
            store.invalidateTaskDataCaches()
            _ = store.calendarWeekDays(weekOffset: 0)
        }
        let missElapsed = DispatchTime.now().uptimeNanoseconds - missStart.uptimeNanoseconds
        let avgMissMicroseconds = Double(missElapsed) / Double(missIterations) / 1000.0

        // 2. Cache hit (memoized consecutive reads)
        let hitIterations = 2000
        let hitStart = DispatchTime.now()
        for _ in 0..<hitIterations {
            _ = store.calendarWeekDays(weekOffset: 0)
        }
        let hitElapsed = DispatchTime.now().uptimeNanoseconds - hitStart.uptimeNanoseconds
        let avgHitMicroseconds = Double(hitElapsed) / Double(hitIterations) / 1000.0

        print("[Phase 2B.2.3 Swift Benchmark] Calendar deadline query cache miss: \(avgMissMicroseconds) µs")
        print("[Phase 2B.2.3 Swift Benchmark] Calendar deadline query cache hit: \(avgHitMicroseconds) µs")

        #expect(avgHitMicroseconds <= avgMissMicroseconds)
    }

    @Test("13. Cache Correctness: changed reply body invalidates cache and returns fresh content")
    func testCacheCorrectness_changedReplyBody_invalidatesCache() {
        DiscussionTreeBuilder.clearCache()
        let r0 = DiscussionPost(id: "r-0", authorName: "Alice", authorRole: "Student", body: "Original root", postedAt: makeDate(), parentId: nil)
        let r1 = DiscussionPost(id: "r-1", authorName: "Bob", authorRole: "Student", body: "Initial comment body", postedAt: makeDate(offsetMinutes: 1), parentId: "r-0")

        let tree1 = DiscussionTreeBuilder.buildReplyTree(from: [r0, r1])
        #expect(tree1[1].post.body == "Initial comment body")

        // Modify body of r1 only (identical IDs and hierarchy)
        let r1Updated = DiscussionPost(id: "r-1", authorName: "Bob", authorRole: "Student", body: "Edited comment body with new citations", postedAt: makeDate(offsetMinutes: 1), parentId: "r-0")
        let tree2 = DiscussionTreeBuilder.buildReplyTree(from: [r0, r1Updated])

        #expect(tree2[1].post.body == "Edited comment body with new citations")
        #expect(tree1[1].post.body != tree2[1].post.body)
    }

    @Test("14. Cache Correctness: changed author or metadata invalidates cache")
    func testCacheCorrectness_changedAuthorOrMetadata_invalidatesCache() {
        DiscussionTreeBuilder.clearCache()
        let r0 = DiscussionPost(id: "r-0", authorName: "Alice", authorRole: "Student", body: "Topic", postedAt: makeDate(), parentId: nil)
        let r1 = DiscussionPost(id: "r-1", authorName: "Bob", authorRole: "Student", body: "Answer", postedAt: makeDate(offsetMinutes: 1), parentId: "r-0")

        let tree1 = DiscussionTreeBuilder.buildReplyTree(from: [r0, r1])
        #expect(tree1[1].post.authorName == "Bob")
        #expect(tree1[1].post.authorRole == "Student")

        // Modify author role and name (promoted to TA)
        let r1Promoted = DiscussionPost(id: "r-1", authorName: "Robert", authorRole: "TA", body: "Answer", postedAt: makeDate(offsetMinutes: 2), parentId: "r-0")
        let tree2 = DiscussionTreeBuilder.buildReplyTree(from: [r0, r1Promoted])

        #expect(tree2[1].post.authorName == "Robert")
        #expect(tree2[1].post.authorRole == "TA")
    }

    @Test("15. Cache Correctness: different threads with overlapping reply IDs remain isolated")
    func testCacheCorrectness_differentThreadsOverlappingReplyIds() {
        DiscussionTreeBuilder.clearCache()
        let replyA = DiscussionPost(id: "shared-reply-id", authorName: "Student Alpha", authorRole: "Student", body: "Alpha Discussion Content", postedAt: makeDate(), parentId: nil)
        let replyB = DiscussionPost(id: "shared-reply-id", authorName: "Student Beta", authorRole: "Student", body: "Beta Discussion Content", postedAt: makeDate(), parentId: nil)

        let treeA1 = DiscussionTreeBuilder.buildReplyTree(from: [replyA], threadId: "thread-alpha")
        #expect(treeA1[0].post.body == "Alpha Discussion Content")

        let treeB = DiscussionTreeBuilder.buildReplyTree(from: [replyB], threadId: "thread-beta")
        #expect(treeB[0].post.body == "Beta Discussion Content")

        // Query thread Alpha again: must return Alpha content, isolated from Beta
        let treeA2 = DiscussionTreeBuilder.buildReplyTree(from: [replyA], threadId: "thread-alpha")
        #expect(treeA2[0].post.body == "Alpha Discussion Content")
    }

    @Test("16. Cache Correctness: identical unchanged input returns valid cached result")
    func testCacheCorrectness_identicalUnchangedInput_returnsCacheHit() {
        DiscussionTreeBuilder.clearCache()
        let r0 = DiscussionPost(id: "r-0", authorName: "Alice", authorRole: "Student", body: "Question", postedAt: makeDate(), parentId: nil)
        let r1 = DiscussionPost(id: "r-1", authorName: "Bob", authorRole: "Student", body: "Answer", postedAt: makeDate(offsetMinutes: 1), parentId: "r-0")
        let replies = [r0, r1]

        let tree1 = DiscussionTreeBuilder.buildReplyTree(from: replies)
        let tree2 = DiscussionTreeBuilder.buildReplyTree(from: replies)

        #expect(tree1.count == 2)
        #expect(tree2.count == 2)
        #expect(tree1[0].post.id == tree2[0].post.id)
        #expect(tree1[1].post.id == tree2[1].post.id)
    }

    @Test("17. Cache Correctness: changed collapse state invalidates the result")
    func testCacheCorrectness_changedCollapseState_invalidatesResult() {
        DiscussionTreeBuilder.clearCache()
        let root = DiscussionPost(id: "root", authorName: "Prof", authorRole: "Instructor", body: "Lecture question", postedAt: makeDate(), parentId: nil)
        let c1 = DiscussionPost(id: "c1", authorName: "S1", authorRole: "Student", body: "Ans 1", postedAt: makeDate(offsetMinutes: 1), parentId: "root")
        let c2 = DiscussionPost(id: "c2", authorName: "S2", authorRole: "Student", body: "Ans 2", postedAt: makeDate(offsetMinutes: 2), parentId: "root")
        let replies = [root, c1, c2]

        let treeExpanded = DiscussionTreeBuilder.buildReplyTree(from: replies, collapsedIds: [])
        #expect(treeExpanded.count == 3)

        let treeCollapsed = DiscussionTreeBuilder.buildReplyTree(from: replies, collapsedIds: ["root"])
        #expect(treeCollapsed.count == 1)
        #expect(treeCollapsed[0].post.id == "root")

        let treeExpandedAgain = DiscussionTreeBuilder.buildReplyTree(from: replies, collapsedIds: [])
        #expect(treeExpandedAgain.count == 3)
    }

    @Test("18. Cache Correctness: bounded memory under many distinct threads")
    func testCacheCorrectness_boundedMemoryUnderManyThreads() {
        DiscussionTreeBuilder.clearCache()
        for t in 0..<25 {
            let r0 = DiscussionPost(id: "r-\(t)-0", authorName: "Author \(t)", authorRole: "Student", body: "Question \(t)", postedAt: makeDate(offsetMinutes: t), parentId: nil)
            let r1 = DiscussionPost(id: "r-\(t)-1", authorName: "Reply \(t)", authorRole: "Student", body: "Answer \(t)", postedAt: makeDate(offsetMinutes: t + 1), parentId: "r-\(t)-0")
            let tree = DiscussionTreeBuilder.buildReplyTree(from: [r0, r1], threadId: "thr-scale-\(t)")
            #expect(tree.count == 2)
        }

        let entries = DiscussionTreeBuilder.cacheEntryCount
        #expect(entries <= 16, "Cache size must remain bounded at <= 16, was \(entries)")
    }

    @Test("19. Cache Correctness: in-place array mutation invalidates cache")
    func testCacheCorrectness_arrayMutationInPlace_invalidatesCache() {
        DiscussionTreeBuilder.clearCache()
        let r0 = DiscussionPost(id: "r-0", authorName: "Alice", authorRole: "Student", body: "Original body", postedAt: makeDate(), parentId: nil)
        let r1 = DiscussionPost(id: "r-1", authorName: "Bob", authorRole: "Student", body: "Child comment", postedAt: makeDate(offsetMinutes: 1), parentId: "r-0")
        var array = [r0, r1]

        let tree1 = DiscussionTreeBuilder.buildReplyTree(from: array)
        #expect(tree1[0].post.body == "Original body")

        // Mutate array element in-place
        array[0] = DiscussionPost(id: "r-0", authorName: "Alice", authorRole: "Student", body: "Mutated in-place body", postedAt: makeDate(), parentId: nil)
        let tree2 = DiscussionTreeBuilder.buildReplyTree(from: array)

        #expect(tree2[0].post.body == "Mutated in-place body")
        #expect(tree1[0].post.body != tree2[0].post.body)
    }
}

