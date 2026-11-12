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
        #expect(config.studentProfile.degreeProgram == "B.S. Computer Science & Mathematics")
        #expect(config.studentProfile.isSampleProfile == true)
    }

    @Test("DemoAcademicRepository populates Fall 2026 (4) and Spring 2026 (2) courses with accurate details")
    func testTermsAndCourses() {
        let ref = makeReferenceDate()
        let repo = DemoAcademicRepository()
        let snapshot = repo.buildSnapshot(referenceDate: ref)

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

        // Verify restricted/unavailable class stats remain nil (never fabricated)
        let englGrades = snapshot.gradeItems.filter { $0.courseId == "engl2100" }
        #expect(!englGrades.isEmpty)
        #expect(englGrades.allSatisfy { $0.classStatistics == nil })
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
        var state = NikuPersistedState(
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
        state.simulatedCacheBytes = 0
        #expect(decoded.simulatedCacheBytes == 12345)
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

        // Mutate session-only & persisted selections
        let tomorrow = Calendar.current.date(byAdding: .day, value: 1, to: ref)!
        store1.selectCalendarDate(tomorrow)
        store1.setUpdatesFilter(.all)
        store1.setPlannerSelectedSegment(.calendar)

        #expect(Calendar.current.isDate(store1.calendarSelectedDate, inSameDayAs: tomorrow))
        #expect(store1.updatesFilter == .all)
        #expect(store1.persistedState.plannerSelectedSegment == .calendar)

        // Re-launch on same backend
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

        // Toggle manual Planner completion ON -> Brightspace must STILL be Not Submitted!
        store.toggleManualCompletion(itemId: targetId)
        #expect(store.isManuallyCompleted(targetId) == true)
        #expect(store.brightspaceSubmissionStatus(for: targetId) == .notSubmitted)

        // Toggle manual completion OFF -> still Not Submitted
        store.toggleManualCompletion(itemId: targetId)
        #expect(store.isManuallyCompleted(targetId) == false)
        #expect(store.brightspaceSubmissionStatus(for: targetId) == .notSubmitted)

        // Submitting on Brightspace updates submission state without toggling manualCompletionItemIds
        store.submitDemoActivity(activityId: targetId, text: "Final build attached", attachmentLabel: "proto.zip")
        #expect(store.brightspaceSubmissionStatus(for: targetId).isSubmitted == true)
        #expect(store.isManuallyCompleted(targetId) == false)
    }
}
