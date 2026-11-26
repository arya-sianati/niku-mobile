import Foundation
import Testing
@testable import Niku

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

private func makeUTCCalendar(_ identifier: String = "UTC") -> Calendar {
    var cal = Calendar(identifier: .gregorian)
    cal.timeZone = TimeZone(identifier: identifier) ?? TimeZone(identifier: "UTC")!
    return cal
}

private func makeCourse(
    id: String,
    termId: String = "term-fall-2026",
    code: String,
    title: String,
    percent: Double = 91.5,
    letter: String = "A-",
    classStatsPermitted: Bool = true
) -> Course {
    Course(
        id: id,
        termId: termId,
        code: code,
        title: title,
        section: "01",
        instructorName: "Dr. Test",
        instructorEmail: "test@ucm.edu",
        credits: 3,
        currentPercentage: percent,
        letterGrade: letter,
        defaultColor: .cobalt,
        defaultFavorite: true,
        brightspaceCourseCode: code,
        classStatsPermitted: classStatsPermitted
    )
}

private func makeActivity(
    id: String,
    courseId: String,
    title: String,
    type: ActivityType = .assignment,
    dueDate: Date
) -> Activity {
    Activity(
        id: id,
        courseId: courseId,
        title: title,
        type: type,
        dueDate: dueDate,
        instructions: "Details",
        pointsPossible: 100,
        locationOrMode: "Online"
    )
}

private func makeSnapshot(
    courses: [Course] = [
        makeCourse(id: "c1", code: "CS 4120", title: "Distributed Systems", percent: 93.2, letter: "A", classStatsPermitted: true),
        makeCourse(id: "c2", code: "MATH 3100", title: "Linear Optimization", percent: 84.0, letter: "B", classStatsPermitted: false),
    ],
    activities: [Activity] = [],
    notifications: [NotificationItem] = [],
    terms: [AcademicTerm] = [
        AcademicTerm(
            id: "term-fall-2026",
            name: "Fall 2026",
            isCurrent: true,
            startDate: makeUTCDate(year: 2026, month: 8, day: 20),
            endDate: makeUTCDate(year: 2026, month: 12, day: 18)
        )
    ]
) -> AcademicSnapshot {
    AcademicSnapshot(
        config: .ucmDefault,
        terms: terms,
        courses: courses,
        announcements: [],
        modules: [],
        contentItems: [],
        activities: activities,
        gradeCategoryWeights: [],
        gradeItems: [],
        classSessions: [],
        externalEvents: [],
        notifications: notifications,
        moreDataByCourseId: [:]
    )
}

@Suite("v0.2.3 Home & Lock Screen Widgets")
struct WidgetTests {

    @Test("1. widgetSnapshot_codecRoundTrip_andVersionValidation")
    func testCodecRoundTripAndVersionValidation() throws {
        let now = makeUTCDate()
        let cal = makeUTCCalendar()
        let snapshot = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: [],
            persistedState: NikuPersistedState(),
            referenceDate: now,
            calendar: cal
        )
        let data = try WidgetSnapshotCodec.encode(snapshot)
        let decoded = WidgetSnapshotCodec.decode(data)
        #expect(decoded == .success(snapshot))

        let future = WidgetSnapshot(
            version: 99,
            generatedAt: now,
            dayKey: "2026-11-11",
            timeZoneId: "UTC",
            dailySummary: snapshot.dailySummary,
            nextDeadline: nil,
            exactSameDueCount: 0,
            upcomingDeadlines: [],
            courses: [],
            updates: WidgetUpdatesSnapshot(unreadCount: 0, recentItems: []),
            nextAgendaItem: nil,
            privacySettings: WidgetPrivacySettings()
        )
        let futureData = try WidgetSnapshotCodec.encode(future)
        #expect(WidgetSnapshotCodec.decode(futureData) == .failure(.incompatibleVersion(99)))
        #expect(WidgetSnapshotCodec.decode(Data("not-json".utf8)) == .failure(.corruptedPayload))
    }

    @Test("2. widgetSnapshot_completionRule_manualOrSubmitted_excludesFromUnfinished")
    func testCompletionRuleExcludesManualAndSubmitted() {
        let now = makeUTCDate()
        let cal = makeUTCCalendar()
        let tasks = [
            PlannerTaskItem(
                id: "t-manual", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed Systems", courseColor: .cobalt, title: "Manual Done",
                details: "", type: .assignment, dueDate: now.addingTimeInterval(3600),
                isManuallyCompleted: true, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "t-submitted", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed Systems", courseColor: .cobalt, title: "Submitted Done",
                details: "", type: .assignment, dueDate: now.addingTimeInterval(7200),
                isManuallyCompleted: false, brightspaceStatus: .submitted(submittedAt: now, attachmentName: nil)
            ),
            PlannerTaskItem(
                id: "t-open", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed Systems", courseColor: .cobalt, title: "Open Task",
                details: "", type: .assignment, dueDate: now.addingTimeInterval(10800),
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
        ]
        let widget = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: tasks,
            persistedState: NikuPersistedState(manualCompletedAt: ["t-manual": now]),
            referenceDate: now,
            calendar: cal
        )
        #expect(widget.nextDeadline?.id == "t-open")
        #expect(widget.dailySummary.dueTodayCount == 1)
        #expect(widget.dailySummary.completedTodayCount == 2)
    }

    @Test("3. widgetSnapshot_dailySummary_countsOverdueTodayWeekAndCompletedToday")
    func testDailySummaryCounts() {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 12, minute: 0)
        let cal = makeUTCCalendar()
        let tasks = [
            PlannerTaskItem(
                id: "overdue", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Overdue",
                details: "", type: .assignment, dueDate: makeUTCDate(day: 10, hour: 23),
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "today-open", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Today Open",
                details: "", type: .quiz, dueDate: makeUTCDate(day: 11, hour: 23),
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "today-done", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Today Done",
                details: "", type: .assignment, dueDate: makeUTCDate(day: 11, hour: 18),
                isManuallyCompleted: true, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "week-open", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Week Open",
                details: "", type: .project, dueDate: makeUTCDate(day: 15, hour: 17),
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "later-open", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Later Open",
                details: "", type: .exam, dueDate: makeUTCDate(day: 25, hour: 10),
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
        ]
        let widget = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: tasks,
            persistedState: NikuPersistedState(manualCompletedAt: ["today-done": now]),
            referenceDate: now,
            calendar: cal
        )
        #expect(widget.dailySummary.overdueCount == 1)
        #expect(widget.dailySummary.dueTodayCount == 1)
        #expect(widget.dailySummary.dueThisWeekCount == 1)
        #expect(widget.dailySummary.completedTodayCount == 1)
    }

    @Test("4. widgetSnapshot_nextDeadline_selectsNearestAndCountsExactSameDueTimestamp")
    func testNextDeadlineAndExactSameDueCount() {
        let now = makeUTCDate(hour: 10)
        let cal = makeUTCCalendar()
        let sameDue = makeUTCDate(hour: 18)
        let tasks = [
            PlannerTaskItem(
                id: "a", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Alpha",
                details: "", type: .assignment, dueDate: sameDue,
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "b", isPersonal: false, courseId: "c2", courseCode: "MATH 3100",
                courseName: "Opt", courseColor: .emerald, title: "Beta",
                details: "", type: .quiz, dueDate: sameDue,
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "c", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Later",
                details: "", type: .assignment, dueDate: makeUTCDate(day: 12, hour: 12),
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
        ]
        let widget = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: tasks,
            persistedState: NikuPersistedState(manualCompletedAt: ["t-manual": now]),
            referenceDate: now,
            calendar: cal
        )
        #expect(widget.nextDeadline?.id == "a")
        #expect(widget.exactSameDueCount == 1)
    }

    @Test("5. widgetSnapshot_upcomingDeadlines_hidesCompletedByDefault_andShowsWhenConfigured")
    func testUpcomingDeadlinesIncludeCompletedToggle() {
        let now = makeUTCDate()
        let cal = makeUTCCalendar()
        let tasks = [
            PlannerTaskItem(
                id: "done-1", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Done",
                details: "", type: .assignment, dueDate: now.addingTimeInterval(3600),
                isManuallyCompleted: true, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "open-1", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Open",
                details: "", type: .assignment, dueDate: now.addingTimeInterval(7200),
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
        ]
        let widget = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: tasks,
            persistedState: NikuPersistedState(manualCompletedAt: ["t-manual": now]),
            referenceDate: now,
            calendar: cal
        )
        let defaultView = WidgetProjection.upcomingDeadlines(
            snapshot: widget,
            options: WidgetConfigurationOptions(),
            context: WidgetRenderContext(now: now)
        )
        #expect(defaultView.items.map(\.id) == ["open-1"])

        let withCompleted = WidgetProjection.upcomingDeadlines(
            snapshot: widget,
            options: WidgetConfigurationOptions(includeCompleted: true),
            context: WidgetRenderContext(now: now)
        )
        #expect(withCompleted.items.map(\.id) == ["done-1", "open-1"])
    }

    @Test("6. widgetSnapshot_courseFilter_scopesSummaryDeadlinesAndUpdates")
    func testCourseFilterScopesWidgets() {
        let now = makeUTCDate()
        let cal = makeUTCCalendar()
        let tasks = [
            PlannerTaskItem(
                id: "t1", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "CS Task",
                details: "", type: .assignment, dueDate: now.addingTimeInterval(3600),
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "t2", isPersonal: false, courseId: "c2", courseCode: "MATH 3100",
                courseName: "Opt", courseColor: .emerald, title: "Math Task",
                details: "", type: .assignment, dueDate: now.addingTimeInterval(7200),
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
        ]
        let notifs = [
            NotificationItem(
                id: "n1", courseId: "c1", contentKey: "k1", title: "CS Update",
                message: "msg", category: .announcement, timestamp: now,
                isImportant: false, defaultRead: false, target: .courseOverview(courseId: "c1")
            ),
            NotificationItem(
                id: "n2", courseId: "c2", contentKey: "k2", title: "Math Update",
                message: "msg", category: .announcement, timestamp: now,
                isImportant: false, defaultRead: false, target: .courseOverview(courseId: "c2")
            ),
        ]
        let widget = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(notifications: notifs),
            plannerTasks: tasks,
            persistedState: NikuPersistedState(),
            referenceDate: now,
            calendar: cal
        )

        let summaryC2 = WidgetProjection.dailySummary(
            snapshot: widget,
            options: WidgetConfigurationOptions(courseId: "c2"),
            context: WidgetRenderContext(now: now)
        )
        #expect(summaryC2.summary?.dueTodayCount == 1)
        #expect(summaryC2.scopedCourseCode == "MATH 3100")

        let nextC2 = WidgetProjection.nextDeadline(
            snapshot: widget,
            options: WidgetConfigurationOptions(courseId: "c2"),
            context: WidgetRenderContext(now: now)
        )
        #expect(nextC2.item?.id == "t2")

        let updatesC1 = WidgetProjection.updates(
            snapshot: widget,
            options: WidgetConfigurationOptions(courseId: "c1"),
            context: WidgetRenderContext(now: now)
        )
        #expect(updatesC1.items.map(\.id) == ["n1"])
        #expect(updatesC1.unreadCount == 1)
    }

    @Test("7. widgetSnapshot_individualCourse_requiresValidCourse_andHandlesUnavailableCourse")
    func testIndividualCourseSelectionAndUnavailable() {
        let now = makeUTCDate()
        let cal = makeUTCCalendar()
        let widget = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: [],
            persistedState: NikuPersistedState(),
            referenceDate: now,
            calendar: cal
        )

        let unconfigured = WidgetProjection.individualCourse(
            snapshot: widget,
            options: WidgetConfigurationOptions(courseId: nil),
            context: WidgetRenderContext(now: now)
        )
        #expect(unconfigured.emptyState == .unavailableSelectedCourse)

        let missing = WidgetProjection.individualCourse(
            snapshot: widget,
            options: WidgetConfigurationOptions(courseId: "deleted-course"),
            context: WidgetRenderContext(now: now)
        )
        #expect(missing.emptyState == .unavailableSelectedCourse)

        let valid = WidgetProjection.individualCourse(
            snapshot: widget,
            options: WidgetConfigurationOptions(courseId: "c1"),
            context: WidgetRenderContext(now: now)
        )
        #expect(valid.emptyState == nil)
        #expect(valid.course?.code == "CS 4120")
        #expect(valid.displayGradeText == "93.2% (A)")
    }

    @Test("8. widgetSnapshot_gradePrivacy_respectsRestrictedAndNullGrades")
    func testGradePrivacyRestrictedCourse() {
        let now = makeUTCDate()
        let cal = makeUTCCalendar()
        let widget = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: [],
            persistedState: NikuPersistedState(),
            referenceDate: now,
            calendar: cal
        )
        let restricted = WidgetProjection.individualCourse(
            snapshot: widget,
            options: WidgetConfigurationOptions(courseId: "c2"),
            context: WidgetRenderContext(now: now)
        )
        #expect(restricted.displayGradeText == nil)
        #expect(restricted.gradeEmptyState == .noAvailableGrade)
    }

    @Test("9. widgetSnapshot_lockScreenPrivacy_redactsSensitiveGradesAndUpdateDetails")
    func testLockScreenPrivacyRedaction() {
        let now = makeUTCDate()
        let cal = makeUTCCalendar()
        let notifs = [
            NotificationItem(
                id: "g1", courseId: "c1", contentKey: "g1", title: "Midterm Grade Posted: 96/100",
                message: "Score details", category: .grade, timestamp: now,
                isImportant: true, defaultRead: false, target: .courseGrades(courseId: "c1", activityId: "gi-1")
            )
        ]
        var state = NikuPersistedState()
        state.notificationSettings.hideSensitiveLockScreenDetails = true
        let widget = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(notifications: notifs),
            plannerTasks: [],
            persistedState: state,
            referenceDate: now,
            calendar: cal
        )

        let lockScreenUpdates = WidgetProjection.updates(
            snapshot: widget,
            options: WidgetConfigurationOptions(),
            context: WidgetRenderContext(isLockScreen: true, now: now)
        )
        #expect(lockScreenUpdates.items.first?.isRedacted == true)
        #expect(lockScreenUpdates.items.first?.displayTitle == "New grade update")

        let lockScreenCourse = WidgetProjection.individualCourse(
            snapshot: widget,
            options: WidgetConfigurationOptions(courseId: "c1"),
            context: WidgetRenderContext(isLockScreen: true, now: now)
        )
        #expect(lockScreenCourse.displayGradeText == nil)
        #expect(lockScreenCourse.gradeEmptyState == .noAvailableGrade)
    }

    @Test("10. widgetSnapshot_emptyStates_allCaughtUp_noDeadlines_noUpdates_noCourses")
    func testAllEmptyStates() {
        let now = makeUTCDate()
        let cal = makeUTCCalendar()
        let emptyCatalogWidget = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(courses: [], activities: [], notifications: []),
            plannerTasks: [],
            persistedState: NikuPersistedState(),
            referenceDate: now,
            calendar: cal
        )

        #expect(WidgetProjection.dailySummary(snapshot: emptyCatalogWidget, context: WidgetRenderContext(now: now)).emptyState == .allCaughtUp)
        #expect(WidgetProjection.nextDeadline(snapshot: emptyCatalogWidget, context: WidgetRenderContext(now: now)).emptyState == .noUpcomingDeadlines)
        #expect(WidgetProjection.upcomingDeadlines(snapshot: emptyCatalogWidget, context: WidgetRenderContext(now: now)).emptyState == .noUpcomingDeadlines)
        #expect(WidgetProjection.updates(snapshot: emptyCatalogWidget, context: WidgetRenderContext(now: now)).emptyState == .noUnreadUpdates)
        #expect(WidgetProjection.individualCourse(snapshot: emptyCatalogWidget, options: WidgetConfigurationOptions(courseId: "c1"), context: WidgetRenderContext(now: now)).emptyState == .noAvailableCourses)
    }

    @Test("11. widgetSnapshot_staleOrMissingSnapshot_returnsMissingOrOutdatedState")
    func testStaleOrMissingSnapshot() {
        let now = makeUTCDate()
        let cal = makeUTCCalendar()
        #expect(WidgetProjection.dailySummary(snapshot: nil, context: WidgetRenderContext(now: now)).emptyState == .missingOrOutdatedSnapshot)

        let oldDate = now.addingTimeInterval(-90_000)
        let staleWidget = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: [],
            persistedState: NikuPersistedState(),
            referenceDate: oldDate,
            calendar: cal
        )
        #expect(WidgetProjection.nextDeadline(snapshot: staleWidget, context: WidgetRenderContext(now: now)).emptyState == .missingOrOutdatedSnapshot)
    }

    @Test("12. widgetSnapshot_timezoneAndMidnightRollover_recomputesDayKeyAndCounts")
    func testTimezoneAndMidnightRollover() {
        let tokyoCal = makeUTCCalendar("Asia/Tokyo")
        let beforeMidnight = makeUTCDate(year: 2026, month: 11, day: 11, hour: 14, minute: 50) // 23:50 JST on Nov 11
        let afterMidnight = makeUTCDate(year: 2026, month: 11, day: 11, hour: 15, minute: 10)  // 00:10 JST on Nov 12

        let s1 = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: [],
            persistedState: NikuPersistedState(),
            referenceDate: beforeMidnight,
            calendar: tokyoCal
        )
        let s2 = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: [],
            persistedState: NikuPersistedState(),
            referenceDate: afterMidnight,
            calendar: tokyoCal
        )
        #expect(s1.dayKey == "2026-11-11")
        #expect(s2.dayKey == "2026-11-12")
        #expect(s1.timeZoneId == "Asia/Tokyo")
    }

    @Test("13. widgetDeepLink_routesAllFiveWidgets_andRejectsMissingOrRestrictedTargets")
    func testWidgetDeepLinkRoutingAndValidation() {
        let now = makeUTCDate()
        let act = makeActivity(id: "act-1", courseId: "c1", title: "Lab 1", dueDate: now.addingTimeInterval(3600))
        let snapshot = makeSnapshot(activities: [act])

        #expect(DeepLinkValidator.resolve(identifierOrURL: "niku://planner", snapshot: snapshot, topicsByCourseId: [:], hasUserPostedInTopic: { _ in false }) == .tab(.planner))
        #expect(DeepLinkValidator.resolve(identifierOrURL: "niku://updates", snapshot: snapshot, topicsByCourseId: [:], hasUserPostedInTopic: { _ in false }) == .tab(.updates))
        #expect(DeepLinkValidator.resolve(identifierOrURL: "niku://courses", snapshot: snapshot, topicsByCourseId: [:], hasUserPostedInTopic: { _ in false }) == .tab(.courses))
        #expect(DeepLinkValidator.resolve(identifierOrURL: "niku://course/c1", snapshot: snapshot, topicsByCourseId: [:], hasUserPostedInTopic: { _ in false }) == .route(tab: .courses, route: .course(courseId: "c1", initialCategory: .overview)))
        #expect(DeepLinkValidator.resolve(identifierOrURL: "niku://task/act-1", snapshot: snapshot, topicsByCourseId: [:], hasUserPostedInTopic: { _ in false }) == .route(tab: .planner, route: .taskDetail(taskId: "act-1")))

        let missing = DeepLinkValidator.resolve(identifierOrURL: "niku://task/missing-id", snapshot: snapshot, topicsByCourseId: [:], hasUserPostedInTopic: { _ in false })
        if case .unavailable = missing { } else { Issue.record("Expected unavailable for missing task") }
    }

    @Test("14. widgetFormatting_urgentCountdown_vs_normalDateTime")
    func testUrgentCountdownVsNormalDateTime() {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 12, minute: 0)
        let utc = TimeZone(identifier: "UTC")!

        let overdue = WidgetFormatting.deadlineText(dueAt: now.addingTimeInterval(-3600), now: now, isCompleted: false, timeZone: utc)
        #expect(overdue == "Overdue 1h")

        let soon = WidgetFormatting.deadlineText(dueAt: now.addingTimeInterval(2 * 3600 + 15 * 60), now: now, isCompleted: false, timeZone: utc)
        #expect(soon == "In 2h 15m")

        let later = WidgetFormatting.deadlineText(dueAt: now.addingTimeInterval(3 * 86_400), now: now, isCompleted: false, timeZone: utc)
        #expect(later.contains("Nov 14"))
    }

    @Test("15. widgetSnapshot_completedToday_usesCompletionTimestamp_notDueDate_andIgnoresLegacyNilTimestamp")
    @MainActor
    func testCompletedTodayTimestampAccuracyAndLegacyCompatibility() throws {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 15, minute: 0)
        let yesterday = makeUTCDate(year: 2026, month: 11, day: 10, hour: 18, minute: 0)
        let tomorrow = makeUTCDate(year: 2026, month: 11, day: 12, hour: 18, minute: 0)
        let cal = makeUTCCalendar()

        let tasks = [
            // Due tomorrow, manually completed TODAY -> should count
            PlannerTaskItem(
                id: "manual-today-due-tomorrow", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Manual Today",
                details: "", type: .assignment, dueDate: tomorrow,
                isManuallyCompleted: true, brightspaceStatus: .notSubmitted
            ),
            // Due today, manually completed YESTERDAY -> should NOT count
            PlannerTaskItem(
                id: "manual-yesterday-due-today", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Manual Yesterday",
                details: "", type: .assignment, dueDate: now,
                isManuallyCompleted: true, brightspaceStatus: .notSubmitted
            ),
            // Legacy v0.2.2/v0.2.1 manual completion (no timestamp), even if due today -> should NOT count
            PlannerTaskItem(
                id: "legacy-nil-timestamp", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Legacy Done",
                details: "", type: .assignment, dueDate: now,
                isManuallyCompleted: true, brightspaceStatus: .notSubmitted
            ),
            // Brightspace submitted TODAY, due tomorrow -> should count
            PlannerTaskItem(
                id: "bs-submitted-today", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "BS Submitted Today",
                details: "", type: .assignment, dueDate: tomorrow,
                isManuallyCompleted: false, brightspaceStatus: .submitted(submittedAt: now, attachmentName: "hw.pdf")
            ),
            // Brightspace graded with submittedAt YESTERDAY, due today -> should NOT count
            PlannerTaskItem(
                id: "bs-graded-yesterday", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "BS Graded Yesterday",
                details: "", type: .assignment, dueDate: now,
                isManuallyCompleted: false, brightspaceStatus: .graded(submittedAt: yesterday, score: 95, maxScore: 100, feedback: nil)
            ),
        ]

        let state = NikuPersistedState(
            manualCompletionItemIds: ["manual-today-due-tomorrow", "manual-yesterday-due-today", "legacy-nil-timestamp"],
            manualCompletedAt: [
                "manual-today-due-tomorrow": now,
                "manual-yesterday-due-today": yesterday,
            ]
        )

        let widget = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: tasks,
            persistedState: state,
            referenceDate: now,
            calendar: cal
        )
        #expect(widget.dailySummary.completedTodayCount == 2)

        // Legacy JSON without manualCompletedAt decodes safely to [:] without inventing dates
        let legacyJSON = Data("{\"manualCompletionItemIds\":[\"legacy-nil-timestamp\"]}".utf8)
        let decodedLegacy = try StateSerializer.decode(legacyJSON)
        #expect(decodedLegacy.manualCompletionItemIds == ["legacy-nil-timestamp"])
        #expect(decodedLegacy.manualCompletedAt.isEmpty)

        // NikuStore records manualCompletedAt on toggle ON and removes on toggle OFF
        let actDueTomorrow = makeActivity(id: "act-tomorrow", courseId: "c1", title: "Tomorrow HW", dueDate: tomorrow)
        let store = NikuStore(
            persistence: InMemoryPersistenceBackend(),
            referenceDate: now,
            calendar: cal,
            preloadedSnapshot: makeSnapshot(activities: [actDueTomorrow])
        )
        #expect(store.completedTodayTasksCount == 0)
        store.toggleManualCompletion(itemId: "act-tomorrow")
        #expect(store.persistedState.manualCompletedAt["act-tomorrow"] == now)
        #expect(store.completedTodayTasksCount == 1)
        #expect(store.latestWidgetSnapshot?.dailySummary.completedTodayCount == 1)

        store.toggleManualCompletion(itemId: "act-tomorrow")
        #expect(store.persistedState.manualCompletedAt["act-tomorrow"] == nil)
        #expect(store.completedTodayTasksCount == 0)
        #expect(store.latestWidgetSnapshot?.dailySummary.completedTodayCount == 0)
    }

    @Test("16. widgetProjection_nextDeadline_exactSameDueCount_andMidnightBoundarySchedule")
    func testNextDeadlineProjectionAndBoundarySchedule() {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 12, minute: 0)
        let cal = makeUTCCalendar()
        let sameDue = makeUTCDate(year: 2026, month: 11, day: 13, hour: 18, minute: 0) // >24h from now
        let tasks = [
            PlannerTaskItem(
                id: "d1", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Alpha",
                details: "", type: .assignment, dueDate: sameDue,
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "d2", isPersonal: false, courseId: "c2", courseCode: "MATH 3100",
                courseName: "Opt", courseColor: .emerald, title: "Beta",
                details: "", type: .quiz, dueDate: sameDue,
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "done-today", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Done Today",
                details: "", type: .assignment, dueDate: now,
                isManuallyCompleted: true, brightspaceStatus: .notSubmitted
            ),
        ]
        let snapshot = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: tasks,
            persistedState: NikuPersistedState(manualCompletedAt: ["done-today": now]),
            referenceDate: now,
            calendar: cal
        )

        // NextDeadlineViewState carries exactSameDueCount == 1 for both Small and Medium
        let nextState = WidgetProjection.nextDeadline(
            snapshot: snapshot,
            options: WidgetConfigurationOptions(),
            context: WidgetRenderContext(isLockScreen: false, now: now, timeZone: cal.timeZone)
        )
        #expect(nextState.item?.id == "d1")
        #expect(nextState.exactSameDueCount == 1)

        // Boundary dates include midnight rollover, dueAt - 24h, and dueAt
        let boundaries = WidgetTimelineSchedule.boundaryDates(for: snapshot, now: now, calendar: cal)
        let expectedMidnight = makeUTCDate(year: 2026, month: 11, day: 12, hour: 0, minute: 0)
        let expected24hBefore = sameDue.addingTimeInterval(-86_400)
        #expect(boundaries == [expectedMidnight, expected24hBefore, sameDue].sorted())

        // Crossing midnight resets completedTodayCount in DailySummary projection
        let afterMidnight = makeUTCDate(year: 2026, month: 11, day: 12, hour: 0, minute: 5)
        let nextDaySummary = WidgetProjection.dailySummary(
            snapshot: snapshot,
            options: WidgetConfigurationOptions(),
            context: WidgetRenderContext(isLockScreen: false, now: afterMidnight, timeZone: cal.timeZone)
        )
        #expect(nextDaySummary.summary?.completedTodayCount == 0)
    }

    @Test("17. nikuStore_syncWidgetSnapshot_updatesOnCompletionPersonalTaskAndSignificantTimeChange")
    @MainActor
    func testNikuStoreSyncsWidgetSnapshotOnAllTriggers() async {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 23, minute: 50)
        let cal = makeUTCCalendar("UTC")
        let widgetStore = InMemoryWidgetSnapshotStore()
        let act = makeActivity(id: "act-1", courseId: "c1", title: "Lab 1", dueDate: now.addingTimeInterval(3600))

        let store = NikuStore(
            persistence: InMemoryPersistenceBackend(),
            referenceDate: now,
            calendar: cal,
            preloadedSnapshot: makeSnapshot(activities: [act]),
            widgetSnapshotStore: widgetStore
        )
        #expect(widgetStore.loadSnapshot()?.dayKey == "2026-11-11")

        // Personal task change syncs snapshot
        let created = store.addPersonalTask(title: "Study", description: nil, dueDate: now.addingTimeInterval(7200))
        #expect(created != nil)
        #expect(widgetStore.loadSnapshot()?.upcomingDeadlines.contains(where: { $0.id == created?.id }) == true)

        // Completion change syncs snapshot
        store.toggleManualCompletion(itemId: "act-1")
        #expect(widgetStore.loadSnapshot()?.dailySummary.completedTodayCount == 1)

        // Significant time / timezone change syncs snapshot with new dayKey and timeZoneId.
        // Note: 2026-11-11 23:50 UTC is 2026-11-12 08:50 JST, so 2026-11-12 16:05 UTC (2026-11-13 01:05 JST)
        // is a new local calendar day in both UTC and Asia/Tokyo.
        let nextDayInTokyo = makeUTCDate(year: 2026, month: 11, day: 12, hour: 16, minute: 5)
        let tokyo = TimeZone(identifier: "Asia/Tokyo")!
        store.handleSignificantTimeChange(now: nextDayInTokyo, newTimeZone: tokyo)
        let synced = widgetStore.loadSnapshot()
        #expect(synced?.dayKey == "2026-11-13")
        #expect(synced?.timeZoneId == "Asia/Tokyo")
        #expect(synced?.dailySummary.completedTodayCount == 0)
    }

    @Test("18. widgetProjection_courseFilteredOverdueAndPastDeadlineCompletedToday_andDeadlinePassing")
    func testCourseFilteredOverdueAndDeadlinePassing() {
        let now = makeUTCDate(year: 2026, month: 11, day: 11, hour: 12, minute: 0)
        let cal = makeUTCCalendar("UTC")
        let pastDue = now.addingTimeInterval(-7_200)       // 10:00 AM (overdue)
        let soonDue = now.addingTimeInterval(3_600)        // 13:00 PM (upcoming today)
        let laterDue = now.addingTimeInterval(10_800)      // 15:00 PM (upcoming today)

        let tasks = [
            PlannerTaskItem(
                id: "c1-overdue", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Overdue C1",
                details: "", type: .assignment, dueDate: pastDue,
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "c1-past-done-today", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Past Due Done Today",
                details: "", type: .assignment, dueDate: pastDue,
                isManuallyCompleted: true, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "c1-soon", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Soon C1",
                details: "", type: .quiz, dueDate: soonDue,
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
            PlannerTaskItem(
                id: "c1-later", isPersonal: false, courseId: "c1", courseCode: "CS 4120",
                courseName: "Distributed", courseColor: .cobalt, title: "Later C1",
                details: "", type: .assignment, dueDate: laterDue,
                isManuallyCompleted: false, brightspaceStatus: .notSubmitted
            ),
        ]

        let snapshot = WidgetSnapshotBuilder.build(
            snapshot: makeSnapshot(),
            plannerTasks: tasks,
            persistedState: NikuPersistedState(manualCompletedAt: ["c1-past-done-today": now.addingTimeInterval(-600)]),
            referenceDate: now,
            calendar: cal
        )

        // Course-filtered summary counts overdue task AND past-deadline activity completed today
        let courseSummary = WidgetProjection.dailySummary(
            snapshot: snapshot,
            options: WidgetConfigurationOptions(courseId: "c1"),
            context: WidgetRenderContext(isLockScreen: false, now: now, timeZone: cal.timeZone)
        )
        #expect(courseSummary.summary?.overdueCount == 1)
        #expect(courseSummary.summary?.completedTodayCount == 1)
        #expect(courseSummary.summary?.dueTodayCount == 3)

        // Advance clock past soonDue (13:30 PM same day) without rebuilding snapshot
        let afterSoon = now.addingTimeInterval(5_400)
        let globalAfterSoon = WidgetProjection.dailySummary(
            snapshot: snapshot,
            options: WidgetConfigurationOptions(),
            context: WidgetRenderContext(isLockScreen: false, now: afterSoon, timeZone: cal.timeZone)
        )
        #expect(globalAfterSoon.summary?.overdueCount == 2)

        let upcomingAfterSoon = WidgetProjection.upcomingDeadlines(
            snapshot: snapshot,
            options: WidgetConfigurationOptions(courseId: "c1"),
            context: WidgetRenderContext(isLockScreen: false, now: afterSoon, timeZone: cal.timeZone)
        )
        #expect(upcomingAfterSoon.items.map(\.id) == ["c1-later"])
    }
}
