import Foundation

// MARK: - Action & Policy Types

public enum SystemActionKind: String, CaseIterable, Codable, Sendable {
    case dueToday
    case dueTomorrow
    case nextDeadline
    case overdueAssignments
    case openCourse
    case searchNiku
    case addPersonalTask
    case unreadUpdatesCount
}

public enum ForbiddenSystemActionKind: String, CaseIterable, Codable, Sendable {
    case gradeQuery
    case feedbackQuery
    case completeTask
    case submitAssignment
    case quizAction

    public var refusalMessage: String {
        switch self {
        case .gradeQuery, .feedbackQuery:
            return "Grades and instructor feedback are private and cannot be read through system shortcuts or Siri."
        case .completeTask:
            return "Tasks cannot be marked complete through system shortcuts. Open Niku to review and update your progress."
        case .submitAssignment:
            return "Assignments cannot be submitted through system shortcuts. Open Niku to submit coursework."
        case .quizAction:
            return "Quizzes and proctored assessments cannot be started or modified through system shortcuts."
        }
    }
}

public enum SystemShortcutQuickAction: String, CaseIterable, Identifiable, Sendable {
    case search
    case planner
    case updates
    case newTask

    public var id: String { rawValue }

    public var shortcutType: String {
        switch self {
        case .search: return "com.niku.app.shortcut.search"
        case .planner: return "com.niku.app.shortcut.planner"
        case .updates: return "com.niku.app.shortcut.updates"
        case .newTask: return "com.niku.app.shortcut.new-task"
        }
    }

    public var title: String {
        switch self {
        case .search: return "Search Niku"
        case .planner: return "Planner"
        case .updates: return "Updates"
        case .newTask: return "New Task"
        }
    }

    public var subtitle: String {
        switch self {
        case .search: return "Find courses, tasks, or notes"
        case .planner: return "View upcoming deadlines"
        case .updates: return "Check academic updates"
        case .newTask: return "Add a personal task"
        }
    }

    public var systemImage: String {
        switch self {
        case .search: return "magnifyingglass"
        case .planner: return "calendar"
        case .updates: return "bell"
        case .newTask: return "plus.circle"
        }
    }

    public var deepLinkURL: String {
        switch self {
        case .search: return "niku://search"
        case .planner: return "niku://planner"
        case .updates: return "niku://updates"
        case .newTask: return "niku://new-task"
        }
    }

    public static func from(shortcutType: String) -> SystemShortcutQuickAction? {
        allCases.first { $0.shortcutType == shortcutType }
    }
}

public struct SystemActionContext: Sendable {
    public let referenceDate: Date
    public let calendar: Calendar
    public let isDeviceLocked: Bool
    public let hideSensitiveLockScreenDetails: Bool
    public let systemShortcutsEnabled: Bool
    public let hasActiveLockDownOrQuiz: Bool

    public init(
        referenceDate: Date = Date(),
        calendar: Calendar = .current,
        isDeviceLocked: Bool = false,
        hideSensitiveLockScreenDetails: Bool = true,
        systemShortcutsEnabled: Bool = true,
        hasActiveLockDownOrQuiz: Bool = false
    ) {
        self.referenceDate = referenceDate
        self.calendar = calendar
        self.isDeviceLocked = isDeviceLocked
        self.hideSensitiveLockScreenDetails = hideSensitiveLockScreenDetails
        self.systemShortcutsEnabled = systemShortcutsEnabled
        self.hasActiveLockDownOrQuiz = hasActiveLockDownOrQuiz
    }
}

// MARK: - Query & Navigation Results

public struct SystemQueryTaskItem: Equatable, Identifiable, Sendable {
    public let id: String
    public let title: String
    public let courseCode: String?
    public let dueDate: Date
    public let isPersonal: Bool
    public let deepLinkURL: String

    public init(
        id: String,
        title: String,
        courseCode: String?,
        dueDate: Date,
        isPersonal: Bool,
        deepLinkURL: String
    ) {
        self.id = id
        self.title = title
        self.courseCode = courseCode
        self.dueDate = dueDate
        self.isPersonal = isPersonal
        self.deepLinkURL = deepLinkURL
    }
}

public enum SystemAcademicQueryResult: Equatable, Sendable {
    case success(
        kind: SystemActionKind,
        headline: String,
        spokenSummary: String,
        count: Int,
        items: [SystemQueryTaskItem],
        isRedactedForLockScreen: Bool,
        deepLinkURL: String?
    )
    case disabled(message: String)
}

public enum SystemCourseResolution: Equatable, Sendable {
    case resolved(course: Course, deepLinkURL: String)
    case disambiguationRequired(query: String, candidates: [Course])
    case unavailable(message: String)
    case blocked(reason: String)
    case disabled(message: String)
}

public enum SystemSearchActionResult: Equatable, Sendable {
    case openSearch(query: String?, deepLinkURL: String)
    case blocked(reason: String)
    case disabled(message: String)
}

public struct PendingPersonalTaskRequest: Equatable, Sendable {
    public let title: String
    public let description: String?
    public let dueDate: Date
    public let idempotencyToken: String
    public let confirmationSummary: String

    public init(
        title: String,
        description: String?,
        dueDate: Date,
        idempotencyToken: String,
        confirmationSummary: String
    ) {
        self.title = title
        self.description = description
        self.dueDate = dueDate
        self.idempotencyToken = idempotencyToken
        self.confirmationSummary = confirmationSummary
    }
}

public enum SystemPersonalTaskPreparation: Equatable, Sendable {
    case needsConfirmation(PendingPersonalTaskRequest)
    case invalid(message: String)
    case disabled(message: String)
}

public enum SystemPersonalTaskCommitResult: Equatable, Sendable {
    case created(task: PersonalTask, spokenSummary: String, deepLinkURL: String)
    case cancelled(message: String)
    case duplicateIgnored(existingTaskId: String, message: String)
    case invalid(message: String)
    case disabled(message: String)
}

public enum SystemForbiddenActionResult: Equatable, Sendable {
    case blocked(action: ForbiddenSystemActionKind, message: String)
}

// MARK: - SystemActionEngine

/// Platform-independent business logic for v0.2.4 Siri & System Shortcuts.
/// Separates academic queries, navigation actions, personal task creation (with confirmation + idempotency),
/// and privacy/permission policies from iOS AppIntents / UIApplicationShortcutItem adapters.
public final class SystemActionEngine: @unchecked Sendable {
    public static let disabledMessage = "Siri & System Shortcuts are turned off in Niku Settings."
    public static let lockDownBlockedMessage = "Shortcut navigation is paused while a proctored or active assessment viewer is open."
    public static let lockScreenRedactedSummary = "Unlock your device to view Niku details."

    private let lock = NSLock()
    private var committedTaskIdByToken: [String: String] = [:]
    private var committedTokenOrder: [String] = []
    private let maxTrackedTokens = 64

    public init() {}

    // MARK: - 1. Academic Queries

    public func queryDueToday(
        plannerTasks: [PlannerTaskItem],
        context: SystemActionContext
    ) -> SystemAcademicQueryResult {
        guard context.systemShortcutsEnabled else {
            return .disabled(message: Self.disabledMessage)
        }
        let matching = unfinishedTasks(from: plannerTasks)
            .filter { context.calendar.isDate($0.dueDate, inSameDayAs: context.referenceDate) }
            .sorted { $0.dueDate < $1.dueDate }
        return buildTaskQueryResult(
            kind: .dueToday,
            items: matching,
            emptyHeadline: "Nothing Due Today",
            emptySpoken: "You have no unfinished tasks due today.",
            nonEmptyHeadline: matching.count == 1 ? "1 Task Due Today" : "\(matching.count) Tasks Due Today",
            redactedSpoken: matching.isEmpty
                ? "You have no items due today."
                : "You have \(matching.count) \(matching.count == 1 ? "item" : "items") due today. \(Self.lockScreenRedactedSummary)",
            deepLinkURL: "niku://planner",
            context: context
        )
    }

    public func queryDueTomorrow(
        plannerTasks: [PlannerTaskItem],
        context: SystemActionContext
    ) -> SystemAcademicQueryResult {
        guard context.systemShortcutsEnabled else {
            return .disabled(message: Self.disabledMessage)
        }
        let startOfToday = context.calendar.startOfDay(for: context.referenceDate)
        let tomorrow = context.calendar.date(byAdding: .day, value: 1, to: startOfToday) ?? context.referenceDate
        let matching = unfinishedTasks(from: plannerTasks)
            .filter { context.calendar.isDate($0.dueDate, inSameDayAs: tomorrow) }
            .sorted { $0.dueDate < $1.dueDate }
        return buildTaskQueryResult(
            kind: .dueTomorrow,
            items: matching,
            emptyHeadline: "Nothing Due Tomorrow",
            emptySpoken: "You have no unfinished tasks due tomorrow.",
            nonEmptyHeadline: matching.count == 1 ? "1 Task Due Tomorrow" : "\(matching.count) Tasks Due Tomorrow",
            redactedSpoken: matching.isEmpty
                ? "You have no items due tomorrow."
                : "You have \(matching.count) \(matching.count == 1 ? "item" : "items") due tomorrow. \(Self.lockScreenRedactedSummary)",
            deepLinkURL: "niku://planner",
            context: context
        )
    }

    public func queryNextDeadline(
        plannerTasks: [PlannerTaskItem],
        context: SystemActionContext
    ) -> SystemAcademicQueryResult {
        guard context.systemShortcutsEnabled else {
            return .disabled(message: Self.disabledMessage)
        }
        let upcoming = unfinishedTasks(from: plannerTasks)
            .filter { $0.dueDate >= context.referenceDate }
            .sorted { $0.dueDate < $1.dueDate }

        guard let next = upcoming.first else {
            return .success(
                kind: .nextDeadline,
                headline: "All Caught Up",
                spokenSummary: "You have no upcoming deadlines.",
                count: 0,
                items: [],
                isRedactedForLockScreen: shouldRedact(context),
                deepLinkURL: "niku://planner"
            )
        }

        if shouldRedact(context) {
            return .success(
                kind: .nextDeadline,
                headline: "Upcoming Deadline",
                spokenSummary: "You have an upcoming deadline. \(Self.lockScreenRedactedSummary)",
                count: 1,
                items: [],
                isRedactedForLockScreen: true,
                deepLinkURL: "niku://planner"
            )
        }

        let item = toQueryItem(next)
        let coursePrefix = next.courseCode.isEmpty ? "" : "\(next.courseCode): "
        return .success(
            kind: .nextDeadline,
            headline: "\(coursePrefix)\(next.title)",
            spokenSummary: "Your next deadline is \(coursePrefix)\(next.title).",
            count: 1,
            items: [item],
            isRedactedForLockScreen: false,
            deepLinkURL: item.deepLinkURL
        )
    }

    public func queryOverdueAssignments(
        plannerTasks: [PlannerTaskItem],
        context: SystemActionContext
    ) -> SystemAcademicQueryResult {
        guard context.systemShortcutsEnabled else {
            return .disabled(message: Self.disabledMessage)
        }
        let overdue = unfinishedTasks(from: plannerTasks)
            .filter { $0.dueDate < context.referenceDate }
            .sorted { $0.dueDate < $1.dueDate }

        return buildTaskQueryResult(
            kind: .overdueAssignments,
            items: overdue,
            emptyHeadline: "No Overdue Assignments",
            emptySpoken: "You have no overdue assignments.",
            nonEmptyHeadline: overdue.count == 1 ? "1 Overdue Assignment" : "\(overdue.count) Overdue Assignments",
            redactedSpoken: overdue.isEmpty
                ? "You have no overdue items."
                : "You have \(overdue.count) overdue \(overdue.count == 1 ? "item" : "items"). \(Self.lockScreenRedactedSummary)",
            deepLinkURL: "niku://planner",
            context: context
        )
    }

    public func queryUnreadUpdatesCount(
        unreadCount: Int,
        context: SystemActionContext
    ) -> SystemAcademicQueryResult {
        guard context.systemShortcutsEnabled else {
            return .disabled(message: Self.disabledMessage)
        }
        let safeCount = max(0, unreadCount)
        if shouldRedact(context) {
            return .success(
                kind: .unreadUpdatesCount,
                headline: "Academic Updates",
                spokenSummary: safeCount == 0
                    ? "You have no unread academic updates."
                    : "You have \(safeCount) unread academic \(safeCount == 1 ? "update" : "updates"). \(Self.lockScreenRedactedSummary)",
                count: safeCount,
                items: [],
                isRedactedForLockScreen: true,
                deepLinkURL: "niku://updates"
            )
        }
        return .success(
            kind: .unreadUpdatesCount,
            headline: safeCount == 0 ? "No Unread Updates" : "\(safeCount) Unread \(safeCount == 1 ? "Update" : "Updates")",
            spokenSummary: safeCount == 0
                ? "You have no unread academic updates."
                : "You have \(safeCount) unread academic \(safeCount == 1 ? "update" : "updates").",
            count: safeCount,
            items: [],
            isRedactedForLockScreen: false,
            deepLinkURL: "niku://updates"
        )
    }

    // MARK: - 2. Navigation Actions

    public func resolveCourse(
        query: String,
        courses: [Course],
        context: SystemActionContext
    ) -> SystemCourseResolution {
        guard context.systemShortcutsEnabled else {
            return .disabled(message: Self.disabledMessage)
        }
        guard !context.hasActiveLockDownOrQuiz else {
            return .blocked(reason: Self.lockDownBlockedMessage)
        }
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !courses.isEmpty else {
            return .unavailable(message: "Course is unavailable.")
        }

        let needle = trimmed.lowercased()
        let compactNeedle = needle.replacingOccurrences(of: " ", with: "")

        // 1. Exact case-insensitive match on id, code, compact code, or title
        let exactMatches = courses.filter { course in
            let codeLower = course.code.lowercased()
            let compactCode = codeLower.replacingOccurrences(of: " ", with: "")
            let titleLower = course.title.lowercased()
            return course.id.lowercased() == needle ||
                codeLower == needle ||
                compactCode == compactNeedle ||
                titleLower == needle
        }
        if exactMatches.count == 1, let match = exactMatches.first {
            return .resolved(course: match, deepLinkURL: "niku://course/\(match.id)")
        }
        if exactMatches.count > 1 {
            let sorted = exactMatches.sorted { $0.code < $1.code }
            return .disambiguationRequired(query: trimmed, candidates: sorted)
        }

        // 2. Partial match on code or title
        let partialMatches = courses.filter { course in
            let codeLower = course.code.lowercased()
            let compactCode = codeLower.replacingOccurrences(of: " ", with: "")
            let titleLower = course.title.lowercased()
            return codeLower.contains(needle) ||
                compactCode.contains(compactNeedle) ||
                titleLower.contains(needle)
        }.sorted { $0.code < $1.code }

        if partialMatches.isEmpty {
            return .unavailable(message: "No course matching \"\(trimmed)\" was found.")
        }
        if partialMatches.count == 1, let match = partialMatches.first {
            return .resolved(course: match, deepLinkURL: "niku://course/\(match.id)")
        }
        return .disambiguationRequired(query: trimmed, candidates: partialMatches)
    }

    public func prepareSearch(
        query: String?,
        context: SystemActionContext
    ) -> SystemSearchActionResult {
        guard context.systemShortcutsEnabled else {
            return .disabled(message: Self.disabledMessage)
        }
        guard !context.hasActiveLockDownOrQuiz else {
            return .blocked(reason: Self.lockDownBlockedMessage)
        }
        let trimmed = query?.trimmingCharacters(in: .whitespacesAndNewlines)
        if let trimmed, !trimmed.isEmpty {
            var components = URLComponents()
            components.scheme = "niku"
            components.host = "search"
            components.queryItems = [URLQueryItem(name: "q", value: trimmed)]
            let urlString = components.string ?? "niku://search"
            return .openSearch(query: trimmed, deepLinkURL: urlString)
        }
        return .openSearch(query: nil, deepLinkURL: "niku://search")
    }

    // MARK: - 3. Personal Task Creation (Confirmation + Idempotency)

    public func preparePersonalTask(
        title: String,
        description: String? = nil,
        dueDate: Date? = nil,
        context: SystemActionContext
    ) -> SystemPersonalTaskPreparation {
        guard context.systemShortcutsEnabled else {
            return .disabled(message: Self.disabledMessage)
        }
        let trimmedTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedTitle.isEmpty else {
            return .invalid(message: "A task title is required.")
        }
        let trimmedDesc = description?.trimmingCharacters(in: .whitespacesAndNewlines)
        let normalizedDesc = (trimmedDesc?.isEmpty == true) ? nil : trimmedDesc
        let resolvedDue = dueDate ?? PlannerLogic.defaultPersonalTaskDate(
            from: context.referenceDate,
            calendar: context.calendar
        )
        let summary = "Create personal task \"\(trimmedTitle)\"?"
        let request = PendingPersonalTaskRequest(
            title: trimmedTitle,
            description: normalizedDesc,
            dueDate: resolvedDue,
            idempotencyToken: UUID().uuidString,
            confirmationSummary: summary
        )
        return .needsConfirmation(request)
    }

    public func commitPersonalTask(
        request: PendingPersonalTaskRequest,
        confirmed: Bool,
        context: SystemActionContext,
        createTask: (_ title: String, _ description: String?, _ dueDate: Date) -> PersonalTask?
    ) -> SystemPersonalTaskCommitResult {
        guard context.systemShortcutsEnabled else {
            return .disabled(message: Self.disabledMessage)
        }
        guard confirmed else {
            return .cancelled(message: "Personal task creation was cancelled.")
        }

        lock.lock()
        if let existingId = committedTaskIdByToken[request.idempotencyToken] {
            lock.unlock()
            return .duplicateIgnored(
                existingTaskId: existingId,
                message: "This task was already added."
            )
        }
        lock.unlock()

        guard let created = createTask(request.title, request.description, request.dueDate) else {
            return .invalid(message: "Could not create personal task.")
        }

        lock.lock()
        committedTaskIdByToken[request.idempotencyToken] = created.id
        committedTokenOrder.append(request.idempotencyToken)
        if committedTokenOrder.count > maxTrackedTokens {
            let evicted = committedTokenOrder.removeFirst()
            committedTaskIdByToken.removeValue(forKey: evicted)
        }
        lock.unlock()

        return .created(
            task: created,
            spokenSummary: "Added personal task \"\(created.title)\" to your Planner.",
            deepLinkURL: "niku://personal/\(created.id)"
        )
    }

    // MARK: - 4. Forbidden Actions

    public func evaluateForbiddenAction(_ action: ForbiddenSystemActionKind) -> SystemForbiddenActionResult {
        .blocked(action: action, message: action.refusalMessage)
    }

    // MARK: - Private Helpers

    private func shouldRedact(_ context: SystemActionContext) -> Bool {
        context.isDeviceLocked && context.hideSensitiveLockScreenDetails
    }

    private func unfinishedTasks(from tasks: [PlannerTaskItem]) -> [PlannerTaskItem] {
        tasks.filter { !$0.isCompletedForPlanner }
    }

    private func toQueryItem(_ item: PlannerTaskItem) -> SystemQueryTaskItem {
        let deepLink = item.isPersonal ? "niku://personal/\(item.id)" : "niku://task/\(item.id)"
        return SystemQueryTaskItem(
            id: item.id,
            title: item.title,
            courseCode: item.courseCode,
            dueDate: item.dueDate,
            isPersonal: item.isPersonal,
            deepLinkURL: deepLink
        )
    }

    private func buildTaskQueryResult(
        kind: SystemActionKind,
        items: [PlannerTaskItem],
        emptyHeadline: String,
        emptySpoken: String,
        nonEmptyHeadline: String,
        redactedSpoken: String,
        deepLinkURL: String,
        context: SystemActionContext
    ) -> SystemAcademicQueryResult {
        if shouldRedact(context) {
            return .success(
                kind: kind,
                headline: items.isEmpty ? emptyHeadline : "\(items.count) \(items.count == 1 ? "Item" : "Items")",
                spokenSummary: redactedSpoken,
                count: items.count,
                items: [],
                isRedactedForLockScreen: true,
                deepLinkURL: deepLinkURL
            )
        }

        let mapped = items.map(toQueryItem)
        let spoken: String
        if mapped.isEmpty {
            spoken = emptySpoken
        } else {
            let topTitles = mapped.prefix(3).map { item in
                if let code = item.courseCode {
                    return "\(code) \(item.title)"
                }
                return item.title
            }.joined(separator: ", ")
            spoken = "\(nonEmptyHeadline): \(topTitles)."
        }

        return .success(
            kind: kind,
            headline: mapped.isEmpty ? emptyHeadline : nonEmptyHeadline,
            spokenSummary: spoken,
            count: mapped.count,
            items: mapped,
            isRedactedForLockScreen: false,
            deepLinkURL: deepLinkURL
        )
    }
}
