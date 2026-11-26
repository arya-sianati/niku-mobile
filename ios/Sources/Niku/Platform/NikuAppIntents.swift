#if canImport(AppIntents) && os(iOS)
import AppIntents
import Foundation
#if canImport(UIKit)
import UIKit
#endif

/// Bridge allowing AppIntents to invoke the live `NikuStore` when running in-process,
/// or fall back to persisted state + `DemoAcademicRepository` when invoked headless.
@MainActor
public final class NikuAppIntentsBridge {
    public static let shared = NikuAppIntentsBridge()

    public weak var store: NikuStore?
    public var onOpenDeepLink: ((String) -> Void)?

    private init() {}

    func activeStore() -> NikuStore {
        if let store {
            return store
        }
        return NikuStore()
    }

    /// Determines lock state from UIKit protected-data availability rather than assuming unlocked.
    func isDeviceLocked() -> Bool {
        #if canImport(UIKit)
        return !UIApplication.shared.isProtectedDataAvailable
        #else
        return true
        #endif
    }

    func openDeepLink(_ urlString: String) {
        if let onOpenDeepLink {
            onOpenDeepLink(urlString)
        } else if let store {
            store.pendingSystemShortcutURL = urlString
        }
    }
}

// MARK: - Course AppEntity

public struct CourseAppEntity: AppEntity, Sendable {
    public static let typeDisplayRepresentation = TypeDisplayRepresentation(name: "Course")
    public static let defaultQuery = CourseAppEntityQuery()

    public let id: String
    public let code: String
    public let title: String

    public var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(title: "\(code)", subtitle: "\(title)")
    }

    public init(id: String, code: String, title: String) {
        self.id = id
        self.code = code
        self.title = title
    }
}

public struct CourseAppEntityQuery: EntityQuery, Sendable {
    public init() {}

    public func entities(for identifiers: [CourseAppEntity.ID]) async throws -> [CourseAppEntity] {
        let all = await loadCourses()
        let idSet = Set(identifiers)
        return all.filter { idSet.contains($0.id) }
    }

    public func suggestedEntities() async throws -> [CourseAppEntity] {
        await loadCourses()
    }

    @MainActor
    private func loadCourses() -> [CourseAppEntity] {
        let store = NikuAppIntentsBridge.shared.activeStore()
        guard store.persistedState.systemShortcutsEnabled else {
            return []
        }
        if NikuAppIntentsBridge.shared.isDeviceLocked(),
           store.persistedState.notificationSettings.hideSensitiveLockScreenDetails {
            return []
        }
        let courses = store.currentTermCourses.isEmpty ? store.snapshot.courses : store.currentTermCourses
        return courses.map { CourseAppEntity(id: $0.id, code: $0.code, title: $0.title) }
    }
}

// MARK: - 1. Due Today

public struct DueTodayIntent: AppIntent {
    public static let title: LocalizedStringResource = "What's Due Today"
    public static let description = IntentDescription("Check unfinished tasks and deadlines due today in Niku.")

    public init() {}

    @MainActor
    public func perform() async throws -> some IntentResult & ProvidesDialog {
        let store = NikuAppIntentsBridge.shared.activeStore()
        let locked = NikuAppIntentsBridge.shared.isDeviceLocked()
        let result = store.queryDueToday(isDeviceLocked: locked)
        switch result {
        case .disabled(let message):
            return .result(dialog: IntentDialog(stringLiteral: message))
        case .success(_, _, let spoken, _, _, _, _):
            return .result(dialog: IntentDialog(stringLiteral: spoken))
        }
    }
}

// MARK: - 2. Due Tomorrow

public struct DueTomorrowIntent: AppIntent {
    public static let title: LocalizedStringResource = "What's Due Tomorrow"
    public static let description = IntentDescription("Check unfinished tasks and deadlines due tomorrow in Niku.")

    public init() {}

    @MainActor
    public func perform() async throws -> some IntentResult & ProvidesDialog {
        let store = NikuAppIntentsBridge.shared.activeStore()
        let locked = NikuAppIntentsBridge.shared.isDeviceLocked()
        let result = store.queryDueTomorrow(isDeviceLocked: locked)
        switch result {
        case .disabled(let message):
            return .result(dialog: IntentDialog(stringLiteral: message))
        case .success(_, _, let spoken, _, _, _, _):
            return .result(dialog: IntentDialog(stringLiteral: spoken))
        }
    }
}

// MARK: - 3. Next Deadline

public struct NextDeadlineIntent: AppIntent {
    public static let title: LocalizedStringResource = "Next Deadline"
    public static let description = IntentDescription("Find your next upcoming deadline in Niku.")

    public init() {}

    @MainActor
    public func perform() async throws -> some IntentResult & ProvidesDialog {
        let store = NikuAppIntentsBridge.shared.activeStore()
        let locked = NikuAppIntentsBridge.shared.isDeviceLocked()
        let result = store.queryNextDeadline(isDeviceLocked: locked)
        switch result {
        case .disabled(let message):
            return .result(dialog: IntentDialog(stringLiteral: message))
        case .success(_, _, let spoken, _, _, _, _):
            return .result(dialog: IntentDialog(stringLiteral: spoken))
        }
    }
}

// MARK: - 4. Overdue Assignments

public struct OverdueAssignmentsIntent: AppIntent {
    public static let title: LocalizedStringResource = "Overdue Assignments"
    public static let description = IntentDescription("Check overdue unfinished assignments in Niku.")

    public init() {}

    @MainActor
    public func perform() async throws -> some IntentResult & ProvidesDialog {
        let store = NikuAppIntentsBridge.shared.activeStore()
        let locked = NikuAppIntentsBridge.shared.isDeviceLocked()
        let result = store.queryOverdueAssignments(isDeviceLocked: locked)
        switch result {
        case .disabled(let message):
            return .result(dialog: IntentDialog(stringLiteral: message))
        case .success(_, _, let spoken, _, _, _, _):
            return .result(dialog: IntentDialog(stringLiteral: spoken))
        }
    }
}

// MARK: - 5. Open Course

public struct OpenCourseIntent: AppIntent {
    public static let title: LocalizedStringResource = "Open Course"
    public static let description = IntentDescription("Open a specific course in Niku by name or course code.")
    public static let openAppWhenRun: Bool = true
    public static let authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    @Parameter(title: "Course Name or Code")
    public var courseQuery: String

    public init() {}

    public init(courseQuery: String) {
        self.courseQuery = courseQuery
    }

    @MainActor
    public func perform() async throws -> some IntentResult & ProvidesDialog {
        let store = NikuAppIntentsBridge.shared.activeStore()
        let resolution = store.resolveCourseForShortcut(courseQuery)
        switch resolution {
        case .disabled(let message), .blocked(let message), .unavailable(let message):
            return .result(dialog: IntentDialog(stringLiteral: message))
        case .resolved(let course, let deepLinkURL):
            NikuAppIntentsBridge.shared.openDeepLink(deepLinkURL)
            return .result(dialog: IntentDialog(stringLiteral: "Opening \(course.code)."))
        case .disambiguationRequired(_, let candidates):
            let entities = candidates.map { CourseAppEntity(id: $0.id, code: $0.code, title: $0.title) }
            let chosen = try await $courseQuery.requestDisambiguation(
                among: entities.map(\.code),
                dialog: IntentDialog("Which course did you mean?")
            )
            if case .resolved(let course, let deepLinkURL) = store.resolveCourseForShortcut(chosen) {
                NikuAppIntentsBridge.shared.openDeepLink(deepLinkURL)
                return .result(dialog: IntentDialog(stringLiteral: "Opening \(course.code)."))
            }
            return .result(dialog: IntentDialog("Course is unavailable."))
        }
    }
}

// MARK: - 6. Search Niku

public struct SearchNikuIntent: AppIntent {
    public static let title: LocalizedStringResource = "Search Niku"
    public static let description = IntentDescription("Search courses, assignments, content, and tasks in Niku.")
    public static let openAppWhenRun: Bool = true
    public static let authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    @Parameter(title: "Query")
    public var query: String?

    public init() {}

    public init(query: String? = nil) {
        self.query = query
    }

    @MainActor
    public func perform() async throws -> some IntentResult & ProvidesDialog {
        let store = NikuAppIntentsBridge.shared.activeStore()
        let result = store.prepareSearchFromShortcut(query: query)
        switch result {
        case .disabled(let message), .blocked(let message):
            return .result(dialog: IntentDialog(stringLiteral: message))
        case .openSearch(let cleanQuery, let deepLinkURL):
            NikuAppIntentsBridge.shared.openDeepLink(deepLinkURL)
            if let cleanQuery {
                return .result(dialog: IntentDialog(stringLiteral: "Searching Niku for \(cleanQuery)."))
            }
            return .result(dialog: IntentDialog("Opening Niku Search."))
        }
    }
}

// MARK: - 7. Add Personal Task (with Confirmation)

public struct AddPersonalTaskIntent: AppIntent {
    public static let title: LocalizedStringResource = "Add Personal Task"
    public static let description = IntentDescription("Add a personal task to your Niku Planner.")
    public static let authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    @Parameter(title: "Title")
    public var taskTitle: String

    @Parameter(title: "Description")
    public var taskDescription: String?

    @Parameter(title: "Due Date")
    public var dueDate: Date?

    public init() {}

    @MainActor
    public func perform() async throws -> some IntentResult & ProvidesDialog {
        let store = NikuAppIntentsBridge.shared.activeStore()
        let prep = store.preparePersonalTaskFromShortcut(
            title: taskTitle,
            description: taskDescription,
            dueDate: dueDate
        )
        switch prep {
        case .disabled(let message), .invalid(let message):
            return .result(dialog: IntentDialog(stringLiteral: message))
        case .needsConfirmation(let request):
            try await requestConfirmation(
                result: .result(dialog: IntentDialog(stringLiteral: request.confirmationSummary))
            )
            let commit = store.commitPersonalTaskFromShortcut(request: request, confirmed: true)
            switch commit {
            case .created(_, let spoken, _):
                return .result(dialog: IntentDialog(stringLiteral: spoken))
            case .cancelled(let msg), .duplicateIgnored(_, let msg), .invalid(let msg), .disabled(let msg):
                return .result(dialog: IntentDialog(stringLiteral: msg))
            }
        }
    }
}

// MARK: - 8. Unread Academic Updates Count

public struct UnreadUpdatesCountIntent: AppIntent {
    public static let title: LocalizedStringResource = "Unread Academic Updates"
    public static let description = IntentDescription("Check how many unread academic updates you have in Niku.")

    public init() {}

    @MainActor
    public func perform() async throws -> some IntentResult & ProvidesDialog {
        let store = NikuAppIntentsBridge.shared.activeStore()
        let locked = NikuAppIntentsBridge.shared.isDeviceLocked()
        let result = store.queryUnreadUpdatesCount(isDeviceLocked: locked)
        switch result {
        case .disabled(let message):
            return .result(dialog: IntentDialog(stringLiteral: message))
        case .success(_, _, let spoken, _, _, _, _):
            return .result(dialog: IntentDialog(stringLiteral: spoken))
        }
    }
}

// MARK: - AppShortcutsProvider

public struct NikuAppShortcutsProvider: AppShortcutsProvider {
    public static var appShortcuts: [AppShortcut] {
        AppShortcut(
            intent: DueTodayIntent(),
            phrases: [
                "What's due today in \(.applicationName)",
                "Check today's deadlines in \(.applicationName)"
            ],
            shortTitle: "Due Today",
            systemImageName: "calendar.badge.clock"
        )
        AppShortcut(
            intent: DueTomorrowIntent(),
            phrases: [
                "What's due tomorrow in \(.applicationName)"
            ],
            shortTitle: "Due Tomorrow",
            systemImageName: "calendar"
        )
        AppShortcut(
            intent: NextDeadlineIntent(),
            phrases: [
                "What's my next deadline in \(.applicationName)"
            ],
            shortTitle: "Next Deadline",
            systemImageName: "clock.badge.exclamationmark"
        )
        AppShortcut(
            intent: OverdueAssignmentsIntent(),
            phrases: [
                "Check overdue assignments in \(.applicationName)"
            ],
            shortTitle: "Overdue Assignments",
            systemImageName: "exclamationmark.triangle"
        )
        AppShortcut(
            intent: SearchNikuIntent(),
            phrases: [
                "Search \(.applicationName)"
            ],
            shortTitle: "Search Niku",
            systemImageName: "magnifyingglass"
        )
        AppShortcut(
            intent: AddPersonalTaskIntent(),
            phrases: [
                "Add a task in \(.applicationName)"
            ],
            shortTitle: "Add Personal Task",
            systemImageName: "plus.circle"
        )
        AppShortcut(
            intent: UnreadUpdatesCountIntent(),
            phrases: [
                "Check unread updates in \(.applicationName)"
            ],
            shortTitle: "Unread Updates",
            systemImageName: "bell"
        )
    }
}
#endif
