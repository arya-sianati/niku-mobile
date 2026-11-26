import Foundation
import Testing
@testable import Niku

@MainActor
@Suite("v0.2.4 Siri & System Shortcuts")
struct SystemShortcutsTests {

    private func makeUTCDate(year: Int = 2026, month: Int = 11, day: Int = 11, hour: Int = 14, minute: Int = 0) -> Date {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: "UTC")!
        var comps = DateComponents()
        comps.year = year
        comps.month = month
        comps.day = day
        comps.hour = hour
        comps.minute = minute
        comps.second = 0
        return cal.date(from: comps)!
    }

    private func makeCalendar(_ identifier: String = "UTC") -> Calendar {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: identifier) ?? TimeZone(identifier: "UTC")!
        return cal
    }

    private func makeStore(referenceDate: Date, calendar: Calendar? = nil) -> NikuStore {
        let cal = calendar ?? makeCalendar("UTC")
        return NikuStore(
            persistence: InMemoryPersistenceBackend(),
            referenceDate: referenceDate,
            calendar: cal,
            widgetSnapshotStore: InMemoryWidgetSnapshotStore()
        )
    }

    @Test("1. dueTodayCountAndItemsRespectCompletionRules")
    func dueTodayCountAndItemsRespectCompletionRules() {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 10, minute: 0)
        let store = makeStore(referenceDate: now)

        let t1 = store.addPersonalTask(title: "Due Today Unfinished", description: nil, dueDate: makeUTCDate(year: 2026, month: 11, day: 11, hour: 18, minute: 0))!
        let t2 = store.addPersonalTask(title: "Due Today Completed", description: nil, dueDate: makeUTCDate(year: 2026, month: 11, day: 11, hour: 20, minute: 0))!
        store.toggleManualCompletion(itemId: t2.id)

        let result = store.queryDueToday()
        guard case .success(let kind, _, _, let count, let items, let redacted, _) = result else {
            Issue.record("Expected success for queryDueToday")
            return
        }
        #expect(kind == .dueToday)
        #expect(!redacted)
        #expect(items.contains(where: { $0.id == t1.id }))
        #expect(!items.contains(where: { $0.id == t2.id }))
        #expect(count == items.count)
    }

    @Test("2. dueTomorrowCountAndItemsUseFakeClockTimezone")
    func dueTomorrowCountAndItemsUseFakeClockTimezone() {
        let chicago = makeCalendar("America/Chicago")
        // 2026-11-11 22:00 CST = 2026-11-12 04:00 UTC
        let now = makeUTCDate(year: 2026, month: 11, day: 12, hour: 4, minute: 0)
        let store = makeStore(referenceDate: now, calendar: chicago)

        // Tomorrow in Chicago is 2026-11-12 17:00 CST = 2026-11-12 23:00 UTC
        let tomorrowTask = store.addPersonalTask(
            title: "Chicago Tomorrow Task",
            description: nil,
            dueDate: makeUTCDate(year: 2026, month: 11, day: 12, hour: 23, minute: 0)
        )!

        let result = store.queryDueTomorrow()
        guard case .success(let kind, _, _, _, let items, _, _) = result else {
            Issue.record("Expected success for queryDueTomorrow")
            return
        }
        #expect(kind == .dueTomorrow)
        #expect(items.contains(where: { $0.id == tomorrowTask.id }))
    }

    @Test("3. nextDeadlineReturnsEarliestUnfinishedOrAllCaughtUp")
    func nextDeadlineReturnsEarliestUnfinishedOrAllCaughtUp() {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 10, minute: 0)
        let store = makeStore(referenceDate: now)

        // Complete all existing upcoming tasks
        for task in store.allPlannerTasks(includeArchivedTerms: false) where !task.isCompletedForPlanner && task.dueDate >= now {
            store.toggleManualCompletion(itemId: task.id)
        }

        let caughtUp = store.queryNextDeadline()
        guard case .success(_, let emptyHeadline, _, let emptyCount, let emptyItems, _, _) = caughtUp else {
            Issue.record("Expected caught up success")
            return
        }
        #expect(emptyHeadline == "All Caught Up")
        #expect(emptyCount == 0)
        #expect(emptyItems.isEmpty)

        let later = store.addPersonalTask(title: "Later Task", description: nil, dueDate: makeUTCDate(year: 2026, month: 11, day: 14, hour: 17, minute: 0))!
        let earlier = store.addPersonalTask(title: "Earlier Task", description: nil, dueDate: makeUTCDate(year: 2026, month: 11, day: 12, hour: 12, minute: 0))!

        let next = store.queryNextDeadline()
        guard case .success(_, _, _, let count, let items, _, _) = next else {
            Issue.record("Expected next deadline success")
            return
        }
        #expect(count == 1)
        #expect(items.first?.id == earlier.id)
        #expect(items.first?.id != later.id)
    }

    @Test("4. overdueAssignmentsExcludesCompletedAndFuture")
    func overdueAssignmentsExcludesCompletedAndFuture() {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 10, minute: 0)
        let store = makeStore(referenceDate: now)

        let overdueOpen = store.addPersonalTask(title: "Overdue Open", description: nil, dueDate: makeUTCDate(year: 2026, month: 11, day: 10, hour: 17, minute: 0))!
        let overdueDone = store.addPersonalTask(title: "Overdue Done", description: nil, dueDate: makeUTCDate(year: 2026, month: 11, day: 10, hour: 16, minute: 0))!
        store.toggleManualCompletion(itemId: overdueDone.id)
        let futureTask = store.addPersonalTask(title: "Future Task", description: nil, dueDate: makeUTCDate(year: 2026, month: 11, day: 12, hour: 17, minute: 0))!

        let result = store.queryOverdueAssignments()
        guard case .success(let kind, _, _, _, let items, _, _) = result else {
            Issue.record("Expected overdue success")
            return
        }
        #expect(kind == .overdueAssignments)
        #expect(items.contains(where: { $0.id == overdueOpen.id }))
        #expect(!items.contains(where: { $0.id == overdueDone.id }))
        #expect(!items.contains(where: { $0.id == futureTask.id }))
    }

    @Test("5. openCourseExactCodeAndNameMatch")
    func openCourseExactCodeAndNameMatch() {
        let now = makeUTCDate()
        let store = makeStore(referenceDate: now)
        guard let firstCourse = store.currentTermCourses.first else {
            Issue.record("Expected demo courses")
            return
        }

        let byCode = store.resolveCourseForShortcut(firstCourse.code.lowercased())
        #expect(byCode == .resolved(course: firstCourse, deepLinkURL: "niku://course/\(firstCourse.id)"))

        let compactCode = firstCourse.code.replacingOccurrences(of: " ", with: "")
        let byCompact = store.resolveCourseForShortcut(compactCode)
        #expect(byCompact == .resolved(course: firstCourse, deepLinkURL: "niku://course/\(firstCourse.id)"))

        let byTitle = store.resolveCourseForShortcut(firstCourse.title)
        #expect(byTitle == .resolved(course: firstCourse, deepLinkURL: "niku://course/\(firstCourse.id)"))
    }

    @Test("6. openCourseAmbiguousDisambiguationAndEmptyUnavailable")
    func openCourseAmbiguousDisambiguationAndEmptyUnavailable() {
        let engine = SystemActionEngine()
        let c1 = Course(
            id: "c1", termId: "t1", code: "CS 4120", title: "Software Engineering",
            section: "01", instructorName: "Dr. A", instructorEmail: "a@ucm.edu",
            credits: 3, currentPercentage: 90, letterGrade: "A-",
            defaultColor: .cobalt, defaultFavorite: true,
            brightspaceCourseCode: "CS4120", classStatsPermitted: true, enabledMoreTools: []
        )
        let c2 = Course(
            id: "c2", termId: "t1", code: "CS 4150", title: "Software Security",
            section: "01", instructorName: "Dr. B", instructorEmail: "b@ucm.edu",
            credits: 3, currentPercentage: 88, letterGrade: "B+",
            defaultColor: .emerald, defaultFavorite: false,
            brightspaceCourseCode: "CS4150", classStatsPermitted: true, enabledMoreTools: []
        )
        let ctx = SystemActionContext(referenceDate: makeUTCDate())

        let ambiguous = engine.resolveCourse(query: "Software", courses: [c2, c1], context: ctx)
        #expect(ambiguous == .disambiguationRequired(query: "Software", candidates: [c1, c2]))

        let emptyRes = engine.resolveCourse(query: "   ", courses: [c1, c2], context: ctx)
        guard case .unavailable = emptyRes else {
            Issue.record("Expected unavailable for empty query")
            return
        }

        let noMatch = engine.resolveCourse(query: "BIO 9999", courses: [c1, c2], context: ctx)
        guard case .unavailable = noMatch else {
            Issue.record("Expected unavailable for missing course")
            return
        }
    }

    @Test("7. searchNikuDeepLinkWithAndWithoutQuery")
    func searchNikuDeepLinkWithAndWithoutQuery() {
        let store = makeStore(referenceDate: makeUTCDate())

        let blankPrep = store.prepareSearchFromShortcut(query: "   ")
        #expect(blankPrep == .openSearch(query: nil, deepLinkURL: "niku://search"))
        #expect(store.resolveSystemShortcutDeepLink("niku://search") == .search(query: nil))

        let queryPrep = store.prepareSearchFromShortcut(query: "syllabus")
        #expect(queryPrep == .openSearch(query: "syllabus", deepLinkURL: "niku://search?q=syllabus"))
        #expect(store.resolveSystemShortcutDeepLink("niku://search?q=midterm%20review") == .search(query: "midterm review"))
    }

    @Test("8. addPersonalTaskDefaultsTomorrow5PMAndValidatesTitle")
    func addPersonalTaskDefaultsTomorrow5PMAndValidatesTitle() {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 10, minute: 30)
        let store = makeStore(referenceDate: now)

        let invalid = store.preparePersonalTaskFromShortcut(title: "   ", description: nil, dueDate: nil)
        guard case .invalid = invalid else {
            Issue.record("Expected invalid for blank title")
            return
        }

        let prep = store.preparePersonalTaskFromShortcut(title: "Buy lab notebook", description: "Bookstore", dueDate: nil)
        guard case .needsConfirmation(let request) = prep else {
            Issue.record("Expected needsConfirmation")
            return
        }
        let expectedDue = makeUTCDate(year: 2026, month: 11, day: 12, hour: 17, minute: 0)
        #expect(request.title == "Buy lab notebook")
        #expect(request.description == "Bookstore")
        #expect(request.dueDate == expectedDue)
    }

    @Test("9. addPersonalTaskConfirmationCancelAndIdempotency")
    func addPersonalTaskConfirmationCancelAndIdempotency() {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 10, minute: 0)
        let store = makeStore(referenceDate: now)
        let initialCount = store.persistedState.personalTasks.count

        guard case .needsConfirmation(let request) = store.preparePersonalTaskFromShortcut(title: "Email TA") else {
            Issue.record("Expected needsConfirmation")
            return
        }

        // Cancel -> no mutation
        let cancelled = store.commitPersonalTaskFromShortcut(request: request, confirmed: false)
        guard case .cancelled = cancelled else {
            Issue.record("Expected cancelled")
            return
        }
        #expect(store.persistedState.personalTasks.count == initialCount)

        // Confirm -> creates once + syncs WidgetSnapshot
        let created = store.commitPersonalTaskFromShortcut(request: request, confirmed: true)
        guard case .created(let task, _, let deepLink) = created else {
            Issue.record("Expected created")
            return
        }
        #expect(deepLink == "niku://personal/\(task.id)")
        #expect(store.persistedState.personalTasks.count == initialCount + 1)
        #expect(store.latestWidgetSnapshot != nil)

        // Duplicate confirm with same idempotencyToken -> ignored, no duplicate
        let duplicate = store.commitPersonalTaskFromShortcut(request: request, confirmed: true)
        #expect(duplicate == .duplicateIgnored(existingTaskId: task.id, message: "This task was already added."))
        #expect(store.persistedState.personalTasks.count == initialCount + 1)
    }

    @Test("10. unreadUpdatesCountReflectsReadState")
    func unreadUpdatesCountReflectsReadState() {
        let store = makeStore(referenceDate: makeUTCDate())
        let initialUnread = store.unreadNotificationsCount

        let firstResult = store.queryUnreadUpdatesCount()
        guard case .success(let kind, _, _, let count, _, _, let deepLink) = firstResult else {
            Issue.record("Expected unread updates count success")
            return
        }
        #expect(kind == .unreadUpdatesCount)
        #expect(count == initialUnread)
        #expect(deepLink == "niku://updates")

        if let firstNotification = store.snapshot.notifications.first {
            store.markNotificationRead(id: firstNotification.id)
            let updatedResult = store.queryUnreadUpdatesCount()
            guard case .success(_, _, _, let updatedCount, _, _, _) = updatedResult else {
                Issue.record("Expected updated count")
                return
            }
            #expect(updatedCount == store.unreadNotificationsCount)
        }
    }

    @Test("11. forbiddenActionsNeverSupportedOrExecuted")
    func forbiddenActionsNeverSupportedOrExecuted() {
        let engine = SystemActionEngine()
        for action in ForbiddenSystemActionKind.allCases {
            let result = engine.evaluateForbiddenAction(action)
            guard case .blocked(let blockedAction, let message) = result else {
                Issue.record("Expected blocked result")
                return
            }
            #expect(blockedAction == action)
            #expect(!message.isEmpty)
        }
    }

    @Test("12. lockScreenPrivacyRedactsSensitiveDetailsWhenLocked")
    func lockScreenPrivacyRedactsSensitiveDetailsWhenLocked() {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 10, minute: 0)
        let store = makeStore(referenceDate: now)
        _ = store.addPersonalTask(title: "Secret Thesis Meeting", description: nil, dueDate: makeUTCDate(year: 2026, month: 11, day: 11, hour: 15, minute: 0))

        let lockedResult = store.queryDueToday(isDeviceLocked: true)
        guard case .success(_, _, let spoken, let count, let items, let isRedacted, _) = lockedResult else {
            Issue.record("Expected redacted success")
            return
        }
        #expect(isRedacted)
        #expect(count > 0)
        #expect(items.isEmpty)
        #expect(!spoken.contains("Secret Thesis Meeting"))
        #expect(spoken.contains("Unlock"))
    }

    @Test("13. settingsDisabledBlocksAllHandlersEvenSavedShortcuts")
    func settingsDisabledBlocksAllHandlersEvenSavedShortcuts() {
        let store = makeStore(referenceDate: makeUTCDate())
        var syncedStates: [Bool] = []
        store.onSyncSystemShortcuts = { syncedStates.append($0) }

        store.setSystemShortcutsEnabled(false)
        #expect(syncedStates.last == false)

        #expect(store.queryDueToday() == .disabled(message: SystemActionEngine.disabledMessage))
        #expect(store.queryDueTomorrow() == .disabled(message: SystemActionEngine.disabledMessage))
        #expect(store.queryNextDeadline() == .disabled(message: SystemActionEngine.disabledMessage))
        #expect(store.queryOverdueAssignments() == .disabled(message: SystemActionEngine.disabledMessage))
        #expect(store.queryUnreadUpdatesCount() == .disabled(message: SystemActionEngine.disabledMessage))
        #expect(store.resolveCourseForShortcut("CS") == .disabled(message: SystemActionEngine.disabledMessage))
        #expect(store.prepareSearchFromShortcut(query: "test") == .disabled(message: SystemActionEngine.disabledMessage))
        #expect(store.preparePersonalTaskFromShortcut(title: "Test") == .disabled(message: SystemActionEngine.disabledMessage))

        if case .unavailable = store.resolveSystemShortcutDeepLink("niku://search") {
            // Expected
        } else {
            Issue.record("Expected saved shortcut deep link to be blocked when disabled")
        }

        store.setSystemShortcutsEnabled(true)
        #expect(syncedStates.last == true)
    }

    @Test("14. settingsPersistenceBackwardCompatibleMigration")
    func settingsPersistenceBackwardCompatibleMigration() throws {
        // Simulate legacy v0.2.3 JSON missing `systemShortcutsEnabled`
        let legacyJSON = """
        {
          "spotlightIndexingEnabled": true,
          "hapticsEnabled": true
        }
        """.data(using: .utf8)!
        let decoded = try StateSerializer.decode(legacyJSON)
        #expect(decoded.systemShortcutsEnabled == true)

        // Round-trip false state
        let backend = InMemoryPersistenceBackend()
        let store = NikuStore(persistence: backend, widgetSnapshotStore: InMemoryWidgetSnapshotStore())
        store.setSystemShortcutsEnabled(false)
        store.persistImmediate()

        let reloaded = NikuStore(persistence: backend, widgetSnapshotStore: InMemoryWidgetSnapshotStore())
        #expect(reloaded.persistedState.systemShortcutsEnabled == false)
    }

    @Test("15. deepLinkColdWarmLaunchAndSafeguards")
    func deepLinkColdWarmLaunchAndSafeguards() {
        let store = makeStore(referenceDate: makeUTCDate())

        // New-task & search routes
        #expect(store.resolveSystemShortcutDeepLink("niku://new-task") == .newTask)
        #expect(store.resolveSystemShortcutDeepLink("niku://planner") == .tab(.planner))
        #expect(store.resolveSystemShortcutDeepLink("niku://updates") == .tab(.updates))

        // Active lockdown / quiz blocks external shortcut navigation
        store.hasActiveLockDownOrQuiz = true
        if case .unavailable = store.resolveSystemShortcutDeepLink("niku://search?q=notes") {
            // Expected
        } else {
            Issue.record("Expected lockdown guard to block shortcut navigation")
        }
        if case .blocked = store.prepareSearchFromShortcut(query: "notes") {
            // Expected
        } else {
            Issue.record("Expected lockdown guard to block search shortcut")
        }
    }
}
