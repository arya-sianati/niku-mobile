import Foundation

public enum PlannerSegment: String, Codable, CaseIterable, Identifiable, Hashable, Sendable {
    case toDo
    case calendar

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .toDo: return "To-Do"
        case .calendar: return "Calendar"
        }
    }
}

public enum ToDoGrouping: String, Codable, CaseIterable, Identifiable, Hashable, Sendable {
    case dueDate
    case course

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .dueDate: return "Due Date"
        case .course: return "Course"
        }
    }
}

public enum UpdatesFilter: String, Codable, CaseIterable, Identifiable, Hashable, Sendable {
    case all
    case unread

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .all: return "All"
        case .unread: return "Unread"
        }
    }
}

public enum AppearanceMode: String, Codable, CaseIterable, Identifiable, Hashable, Sendable {
    case system
    case light
    case dark

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .system: return "System"
        case .light: return "Light"
        case .dark: return "Dark"
        }
    }
}

public enum NotificationImportanceFilter: String, Codable, CaseIterable, Identifiable, Hashable, Sendable {
    case importantOnly
    case all

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .importantOnly: return "Important Only"
        case .all: return "All Updates"
        }
    }
}

public struct CoursePreference: Codable, Equatable, Hashable, Sendable {
    public var colorToken: CourseColorToken
    public var isFavorite: Bool

    public init(colorToken: CourseColorToken, isFavorite: Bool) {
        self.colorToken = colorToken
        self.isFavorite = isFavorite
    }
}

public struct TaskReminderOverride: Codable, Equatable, Hashable, Sendable {
    public var isMuted: Bool
    public var customOffsetsMinutes: [Int]?
    public var exactReminderAt: Date?

    public init(
        isMuted: Bool = false,
        customOffsetsMinutes: [Int]? = nil,
        exactReminderAt: Date? = nil
    ) {
        self.isMuted = isMuted
        self.customOffsetsMinutes = customOffsetsMinutes
        self.exactReminderAt = exactReminderAt
    }
}

public struct CourseNotificationPreference: Codable, Equatable, Hashable, Sendable {
    public var isMuted: Bool
    public var updatesEnabled: Bool
    public var deadlinesEnabled: Bool

    public init(
        isMuted: Bool = false,
        updatesEnabled: Bool = true,
        deadlinesEnabled: Bool = true
    ) {
        self.isMuted = isMuted
        self.updatesEnabled = updatesEnabled
        self.deadlinesEnabled = deadlinesEnabled
    }

    public static let `default` = CourseNotificationPreference()
}

public struct SnoozedReminderRecord: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let taskId: String
    public let fireAt: Date
    public let dueAt: Date

    public init(
        id: String = UUID().uuidString,
        taskId: String,
        fireAt: Date,
        dueAt: Date
    ) {
        self.id = id
        self.taskId = taskId
        self.fireAt = fireAt
        self.dueAt = dueAt
    }
}

public struct NotificationSettings: Codable, Equatable, Hashable, Sendable {
    public static let defaultTypeOffsetsMinutes: [ActivityType: [Int]] = [
        .assignment: [120],
        .discussion: [120],
        .quiz: [1440, 120],
        .exam: [10080, 1440, 120],
        .project: [10080, 1440, 120],
        .personal: [120],
    ]

    public var masterEnabled: Bool
    public var importanceFilter: NotificationImportanceFilter
    public var deadlineRemindersEnabled: Bool
    public var preferredReminderHour: Int
    public var preferredReminderMinute: Int
    public var quietHoursEnabled: Bool
    public var quietHoursStartHour: Int
    public var quietHoursStartMinute: Int
    public var quietHoursEndHour: Int
    public var quietHoursEndMinute: Int

    // v0.2.2 Advanced Reminders
    public var morningSummaryEnabled: Bool
    public var morningSummaryHour: Int
    public var morningSummaryMinute: Int
    public var typeOffsetsMinutes: [ActivityType: [Int]]
    public var groupSimultaneousReminders: Bool
    public var classRemindersEnabled: Bool
    public var classReminderOffsetMinutes: Int
    public var updatesGradesEnabled: Bool
    public var updatesAnnouncementsEnabled: Bool
    public var updatesContentEnabled: Bool
    public var hideSensitiveLockScreenDetails: Bool

    public init(
        masterEnabled: Bool = true,
        importanceFilter: NotificationImportanceFilter = .all,
        deadlineRemindersEnabled: Bool = true,
        preferredReminderHour: Int = 8,
        preferredReminderMinute: Int = 0,
        quietHoursEnabled: Bool = true,
        quietHoursStartHour: Int = 22,
        quietHoursStartMinute: Int = 0,
        quietHoursEndHour: Int = 7,
        quietHoursEndMinute: Int = 0,
        morningSummaryEnabled: Bool = true,
        morningSummaryHour: Int? = nil,
        morningSummaryMinute: Int? = nil,
        typeOffsetsMinutes: [ActivityType: [Int]] = NotificationSettings.defaultTypeOffsetsMinutes,
        groupSimultaneousReminders: Bool = true,
        classRemindersEnabled: Bool = false,
        classReminderOffsetMinutes: Int = 15,
        updatesGradesEnabled: Bool = true,
        updatesAnnouncementsEnabled: Bool = true,
        updatesContentEnabled: Bool = true,
        hideSensitiveLockScreenDetails: Bool = true
    ) {
        self.masterEnabled = masterEnabled
        self.importanceFilter = importanceFilter
        self.deadlineRemindersEnabled = deadlineRemindersEnabled
        self.preferredReminderHour = preferredReminderHour
        self.preferredReminderMinute = preferredReminderMinute
        self.quietHoursEnabled = quietHoursEnabled
        self.quietHoursStartHour = quietHoursStartHour
        self.quietHoursStartMinute = quietHoursStartMinute
        self.quietHoursEndHour = quietHoursEndHour
        self.quietHoursEndMinute = quietHoursEndMinute
        self.morningSummaryEnabled = morningSummaryEnabled
        self.morningSummaryHour = morningSummaryHour ?? preferredReminderHour
        self.morningSummaryMinute = morningSummaryMinute ?? preferredReminderMinute
        self.typeOffsetsMinutes = typeOffsetsMinutes
        self.groupSimultaneousReminders = groupSimultaneousReminders
        self.classRemindersEnabled = classRemindersEnabled
        self.classReminderOffsetMinutes = classReminderOffsetMinutes
        self.updatesGradesEnabled = updatesGradesEnabled
        self.updatesAnnouncementsEnabled = updatesAnnouncementsEnabled
        self.updatesContentEnabled = updatesContentEnabled
        self.hideSensitiveLockScreenDetails = hideSensitiveLockScreenDetails
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        masterEnabled = try container.decodeIfPresent(Bool.self, forKey: .masterEnabled) ?? true
        importanceFilter = try container.decodeIfPresent(NotificationImportanceFilter.self, forKey: .importanceFilter) ?? .all
        deadlineRemindersEnabled = try container.decodeIfPresent(Bool.self, forKey: .deadlineRemindersEnabled) ?? true
        preferredReminderHour = try container.decodeIfPresent(Int.self, forKey: .preferredReminderHour) ?? 8
        preferredReminderMinute = try container.decodeIfPresent(Int.self, forKey: .preferredReminderMinute) ?? 0
        quietHoursEnabled = try container.decodeIfPresent(Bool.self, forKey: .quietHoursEnabled) ?? true
        quietHoursStartHour = try container.decodeIfPresent(Int.self, forKey: .quietHoursStartHour) ?? 22
        quietHoursStartMinute = try container.decodeIfPresent(Int.self, forKey: .quietHoursStartMinute) ?? 0
        quietHoursEndHour = try container.decodeIfPresent(Int.self, forKey: .quietHoursEndHour) ?? 7
        quietHoursEndMinute = try container.decodeIfPresent(Int.self, forKey: .quietHoursEndMinute) ?? 0
        morningSummaryEnabled = try container.decodeIfPresent(Bool.self, forKey: .morningSummaryEnabled) ?? true
        morningSummaryHour = try container.decodeIfPresent(Int.self, forKey: .morningSummaryHour) ?? preferredReminderHour
        morningSummaryMinute = try container.decodeIfPresent(Int.self, forKey: .morningSummaryMinute) ?? preferredReminderMinute
        typeOffsetsMinutes = try container.decodeIfPresent([ActivityType: [Int]].self, forKey: .typeOffsetsMinutes) ?? Self.defaultTypeOffsetsMinutes
        groupSimultaneousReminders = try container.decodeIfPresent(Bool.self, forKey: .groupSimultaneousReminders) ?? true
        classRemindersEnabled = try container.decodeIfPresent(Bool.self, forKey: .classRemindersEnabled) ?? false
        classReminderOffsetMinutes = try container.decodeIfPresent(Int.self, forKey: .classReminderOffsetMinutes) ?? 15
        updatesGradesEnabled = try container.decodeIfPresent(Bool.self, forKey: .updatesGradesEnabled) ?? true
        updatesAnnouncementsEnabled = try container.decodeIfPresent(Bool.self, forKey: .updatesAnnouncementsEnabled) ?? true
        updatesContentEnabled = try container.decodeIfPresent(Bool.self, forKey: .updatesContentEnabled) ?? true
        hideSensitiveLockScreenDetails = try container.decodeIfPresent(Bool.self, forKey: .hideSensitiveLockScreenDetails) ?? true
    }

    public func offsets(for type: ActivityType) -> [Int] {
        typeOffsetsMinutes[type] ?? Self.defaultTypeOffsetsMinutes[type] ?? [120]
    }

    public mutating func setOffsets(_ offsets: [Int], for type: ActivityType) {
        let normalized = Array(Set(offsets.filter { $0 > 0 })).sorted(by: >)
        typeOffsetsMinutes[type] = normalized
    }

    public static let `default` = NotificationSettings()
}

public struct TaskDraft: Codable, Equatable, Hashable, Sendable {
    public let activityId: String
    public var text: String
    public var attachmentLabel: String?
    public var updatedAt: Date

    public init(activityId: String, text: String, attachmentLabel: String? = nil, updatedAt: Date = Date()) {
        self.activityId = activityId
        self.text = text
        self.attachmentLabel = attachmentLabel
        self.updatedAt = updatedAt
    }
}

public struct TaskSubmissionRecord: Codable, Equatable, Hashable, Sendable {
    public let activityId: String
    public let submittedText: String
    public let attachmentLabel: String?
    public let submittedAt: Date

    public init(activityId: String, submittedText: String, attachmentLabel: String? = nil, submittedAt: Date = Date()) {
        self.activityId = activityId
        self.submittedText = submittedText
        self.attachmentLabel = attachmentLabel
        self.submittedAt = submittedAt
    }
}

public struct DiscussionReply: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let activityId: String
    public let authorName: String
    public let body: String
    public let postedAt: Date
    public let parentId: String?
    public let replyingToAuthor: String?
    public let threadId: String?
    public let attachments: [String]

    public init(
        id: String = UUID().uuidString,
        activityId: String,
        authorName: String,
        body: String,
        postedAt: Date = Date(),
        parentId: String? = nil,
        replyingToAuthor: String? = nil,
        threadId: String? = nil,
        attachments: [String] = []
    ) {
        self.id = id
        self.activityId = activityId
        self.authorName = authorName
        self.body = body
        self.postedAt = postedAt
        self.parentId = parentId
        self.replyingToAuthor = replyingToAuthor
        self.threadId = threadId
        self.attachments = attachments
    }

    enum CodingKeys: String, CodingKey {
        case id, activityId, authorName, body, postedAt, parentId, replyingToAuthor, threadId, attachments
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        id = try container.decode(String.self, forKey: .id)
        activityId = try container.decode(String.self, forKey: .activityId)
        authorName = try container.decode(String.self, forKey: .authorName)
        body = try container.decode(String.self, forKey: .body)
        postedAt = try container.decode(Date.self, forKey: .postedAt)
        parentId = try container.decodeIfPresent(String.self, forKey: .parentId)
        replyingToAuthor = try container.decodeIfPresent(String.self, forKey: .replyingToAuthor)
        threadId = try container.decodeIfPresent(String.self, forKey: .threadId)
        attachments = try container.decodeIfPresent([String].self, forKey: .attachments) ?? []
    }
}

public struct UserDiscussionThread: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let topicId: String
    public let title: String
    public let body: String
    public let authorName: String
    public let authorRole: String
    public let postedAt: Date

    public init(
        id: String = UUID().uuidString,
        topicId: String,
        title: String,
        body: String,
        authorName: String,
        authorRole: String = "Student",
        postedAt: Date = Date()
    ) {
        self.id = id
        self.topicId = topicId
        self.title = title
        self.body = body
        self.authorName = authorName
        self.authorRole = authorRole
        self.postedAt = postedAt
    }
}

/// Persisted application state encoded as JSON in Application Support (with UserDefaults preference mirrors).
/// Note: Calendar selected date and Updates filter are intentionally EXCLUDED because both reset on fresh launch.
public struct NikuPersistedState: Codable, Equatable, Sendable {
    public static let defaultDemoCacheBytes: Int64 = 25_794_969 // ~24.6 MB sample offline cache

    public var plannerSelectedSegment: PlannerSegment
    public var toDoGrouping: ToDoGrouping
    public var showCompletedInPlanner: Bool
    public var autoHideFinishedClassesToday: Bool
    public var calendarShowWeekends: Bool
    public var appearanceMode: AppearanceMode
    public var coursePreferences: [String: CoursePreference]
    public var personalTasks: [PersonalTask]
    /// Kept strictly distinct from Brightspace submission state.
    public var manualCompletionItemIds: Set<String>
    /// Local completion timestamps for manually completed items (nil for legacy pre-v0.2.3 completions).
    public var manualCompletedAt: [String: Date]
    public var completedContentIds: Set<String>
    public var hasSeededInitialContent: Bool
    public var completedChecklistItemIds: Set<String>
    public var hasSeededInitialChecklists: Bool
    public var submittedSurveySelections: [String: String]
    public var taskDrafts: [String: TaskDraft]
    public var taskSubmissions: [String: TaskSubmissionRecord]
    public var discussionReplies: [String: [DiscussionReply]]
    public var readNotificationIds: Set<String>
    public var hasSeededInitialNotifications: Bool
    public var notificationSettings: NotificationSettings
    public var simulatedCacheBytes: Int64
    public var userDiscussionThreads: [String: [UserDiscussionThread]]
    public var discussionDrafts: [String: String]
    public var readAnnouncementIds: Set<String>
    public var spotlightIndexingEnabled: Bool
    public var cacheClearedAt: Date?
    public var recentSearches: [RecentSearchEntry]
    public var recentlyOpenedItems: [RecentlyOpenedEntry]
    public var taskReminderOverrides: [String: TaskReminderOverride]
    public var courseNotificationPreferences: [String: CourseNotificationPreference]
    public var snoozedReminders: [SnoozedReminderRecord]
    public var hapticsEnabled: Bool
    public var deliveredUpdateIds: Set<String>
    public var hasSeededDeliveredUpdates: Bool
    public var systemShortcutsEnabled: Bool
    public var dataStorageSettings: DataStorageSettings

    public init(
        plannerSelectedSegment: PlannerSegment = .toDo,
        toDoGrouping: ToDoGrouping = .dueDate,
        showCompletedInPlanner: Bool = false,
        autoHideFinishedClassesToday: Bool = true,
        calendarShowWeekends: Bool = true,
        appearanceMode: AppearanceMode = .system,
        coursePreferences: [String: CoursePreference] = [:],
        personalTasks: [PersonalTask] = [],
        manualCompletionItemIds: Set<String> = [],
        manualCompletedAt: [String: Date] = [:],
        completedContentIds: Set<String> = [],
        hasSeededInitialContent: Bool = false,
        completedChecklistItemIds: Set<String> = [],
        hasSeededInitialChecklists: Bool = false,
        submittedSurveySelections: [String: String] = [:],
        taskDrafts: [String: TaskDraft] = [:],
        taskSubmissions: [String: TaskSubmissionRecord] = [:],
        discussionReplies: [String: [DiscussionReply]] = [:],
        readNotificationIds: Set<String> = [],
        hasSeededInitialNotifications: Bool = false,
        notificationSettings: NotificationSettings = .default,
        simulatedCacheBytes: Int64 = NikuPersistedState.defaultDemoCacheBytes,
        userDiscussionThreads: [String: [UserDiscussionThread]] = [:],
        discussionDrafts: [String: String] = [:],
        readAnnouncementIds: Set<String> = [],
        spotlightIndexingEnabled: Bool = true,
        cacheClearedAt: Date? = nil,
        recentSearches: [RecentSearchEntry] = [],
        recentlyOpenedItems: [RecentlyOpenedEntry] = [],
        taskReminderOverrides: [String: TaskReminderOverride] = [:],
        courseNotificationPreferences: [String: CourseNotificationPreference] = [:],
        snoozedReminders: [SnoozedReminderRecord] = [],
        hapticsEnabled: Bool = true,
        deliveredUpdateIds: Set<String> = [],
        hasSeededDeliveredUpdates: Bool = false,
        systemShortcutsEnabled: Bool = true,
        dataStorageSettings: DataStorageSettings = .default
    ) {
        self.plannerSelectedSegment = plannerSelectedSegment
        self.toDoGrouping = toDoGrouping
        self.showCompletedInPlanner = showCompletedInPlanner
        self.autoHideFinishedClassesToday = autoHideFinishedClassesToday
        self.calendarShowWeekends = calendarShowWeekends
        self.appearanceMode = appearanceMode
        self.coursePreferences = coursePreferences
        self.personalTasks = personalTasks
        self.manualCompletionItemIds = manualCompletionItemIds
        self.manualCompletedAt = manualCompletedAt
        self.completedContentIds = completedContentIds
        self.hasSeededInitialContent = hasSeededInitialContent
        self.completedChecklistItemIds = completedChecklistItemIds
        self.hasSeededInitialChecklists = hasSeededInitialChecklists
        self.submittedSurveySelections = submittedSurveySelections
        self.taskDrafts = taskDrafts
        self.taskSubmissions = taskSubmissions
        self.discussionReplies = discussionReplies
        self.readNotificationIds = readNotificationIds
        self.hasSeededInitialNotifications = hasSeededInitialNotifications
        self.notificationSettings = notificationSettings
        self.simulatedCacheBytes = simulatedCacheBytes
        self.userDiscussionThreads = userDiscussionThreads
        self.discussionDrafts = discussionDrafts
        self.readAnnouncementIds = readAnnouncementIds
        self.spotlightIndexingEnabled = spotlightIndexingEnabled
        self.cacheClearedAt = cacheClearedAt
        self.recentSearches = recentSearches
        self.recentlyOpenedItems = recentlyOpenedItems
        self.taskReminderOverrides = taskReminderOverrides
        self.courseNotificationPreferences = courseNotificationPreferences
        self.snoozedReminders = snoozedReminders
        self.hapticsEnabled = hapticsEnabled
        self.deliveredUpdateIds = deliveredUpdateIds
        self.hasSeededDeliveredUpdates = hasSeededDeliveredUpdates
        self.systemShortcutsEnabled = systemShortcutsEnabled
        self.dataStorageSettings = dataStorageSettings
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        plannerSelectedSegment = try container.decodeIfPresent(PlannerSegment.self, forKey: .plannerSelectedSegment) ?? .toDo
        toDoGrouping = try container.decodeIfPresent(ToDoGrouping.self, forKey: .toDoGrouping) ?? .dueDate
        showCompletedInPlanner = try container.decodeIfPresent(Bool.self, forKey: .showCompletedInPlanner) ?? false
        autoHideFinishedClassesToday = try container.decodeIfPresent(Bool.self, forKey: .autoHideFinishedClassesToday) ?? true
        calendarShowWeekends = try container.decodeIfPresent(Bool.self, forKey: .calendarShowWeekends) ?? true
        appearanceMode = try container.decodeIfPresent(AppearanceMode.self, forKey: .appearanceMode) ?? .system
        coursePreferences = try container.decodeIfPresent([String: CoursePreference].self, forKey: .coursePreferences) ?? [:]
        personalTasks = try container.decodeIfPresent([PersonalTask].self, forKey: .personalTasks) ?? []
        manualCompletionItemIds = try container.decodeIfPresent(Set<String>.self, forKey: .manualCompletionItemIds) ?? []
        manualCompletedAt = try container.decodeIfPresent([String: Date].self, forKey: .manualCompletedAt) ?? [:]
        completedContentIds = try container.decodeIfPresent(Set<String>.self, forKey: .completedContentIds) ?? []
        hasSeededInitialContent = try container.decodeIfPresent(Bool.self, forKey: .hasSeededInitialContent) ?? false
        completedChecklistItemIds = try container.decodeIfPresent(Set<String>.self, forKey: .completedChecklistItemIds) ?? []
        hasSeededInitialChecklists = try container.decodeIfPresent(Bool.self, forKey: .hasSeededInitialChecklists) ?? false
        submittedSurveySelections = try container.decodeIfPresent([String: String].self, forKey: .submittedSurveySelections) ?? [:]
        taskDrafts = try container.decodeIfPresent([String: TaskDraft].self, forKey: .taskDrafts) ?? [:]
        taskSubmissions = try container.decodeIfPresent([String: TaskSubmissionRecord].self, forKey: .taskSubmissions) ?? [:]
        discussionReplies = try container.decodeIfPresent([String: [DiscussionReply]].self, forKey: .discussionReplies) ?? [:]
        readNotificationIds = try container.decodeIfPresent(Set<String>.self, forKey: .readNotificationIds) ?? []
        hasSeededInitialNotifications = try container.decodeIfPresent(Bool.self, forKey: .hasSeededInitialNotifications) ?? false
        notificationSettings = try container.decodeIfPresent(NotificationSettings.self, forKey: .notificationSettings) ?? .default
        simulatedCacheBytes = try container.decodeIfPresent(Int64.self, forKey: .simulatedCacheBytes) ?? NikuPersistedState.defaultDemoCacheBytes
        userDiscussionThreads = try container.decodeIfPresent([String: [UserDiscussionThread]].self, forKey: .userDiscussionThreads) ?? [:]
        discussionDrafts = try container.decodeIfPresent([String: String].self, forKey: .discussionDrafts) ?? [:]
        readAnnouncementIds = try container.decodeIfPresent(Set<String>.self, forKey: .readAnnouncementIds) ?? []
        spotlightIndexingEnabled = try container.decodeIfPresent(Bool.self, forKey: .spotlightIndexingEnabled) ?? true
        cacheClearedAt = try container.decodeIfPresent(Date.self, forKey: .cacheClearedAt)
        recentSearches = try container.decodeIfPresent([RecentSearchEntry].self, forKey: .recentSearches) ?? []
        recentlyOpenedItems = try container.decodeIfPresent([RecentlyOpenedEntry].self, forKey: .recentlyOpenedItems) ?? []
        taskReminderOverrides = try container.decodeIfPresent([String: TaskReminderOverride].self, forKey: .taskReminderOverrides) ?? [:]
        courseNotificationPreferences = try container.decodeIfPresent([String: CourseNotificationPreference].self, forKey: .courseNotificationPreferences) ?? [:]
        snoozedReminders = try container.decodeIfPresent([SnoozedReminderRecord].self, forKey: .snoozedReminders) ?? []
        hapticsEnabled = try container.decodeIfPresent(Bool.self, forKey: .hapticsEnabled) ?? true
        deliveredUpdateIds = try container.decodeIfPresent(Set<String>.self, forKey: .deliveredUpdateIds) ?? []
        hasSeededDeliveredUpdates = try container.decodeIfPresent(Bool.self, forKey: .hasSeededDeliveredUpdates) ?? false
        systemShortcutsEnabled = try container.decodeIfPresent(Bool.self, forKey: .systemShortcutsEnabled) ?? true
        dataStorageSettings = try container.decodeIfPresent(DataStorageSettings.self, forKey: .dataStorageSettings) ?? .default
    }
}

public protocol PersistenceBackend: Sendable {
    func loadData(forKey key: String) -> Data?
    func saveData(_ data: Data, forKey key: String)
    func removeData(forKey key: String)
}

public final class InMemoryPersistenceBackend: PersistenceBackend, @unchecked Sendable {
    private let lock = NSLock()
    private var storage: [String: Data] = [:]

    public init(initialStorage: [String: Data] = [:]) {
        self.storage = initialStorage
    }

    public func loadData(forKey key: String) -> Data? {
        lock.lock()
        defer { lock.unlock() }
        return storage[key]
    }

    public func saveData(_ data: Data, forKey key: String) {
        lock.lock()
        defer { lock.unlock() }
        storage[key] = data
    }

    public func removeData(forKey key: String) {
        lock.lock()
        defer { lock.unlock() }
        storage.removeValue(forKey: key)
    }
}

/// Persists JSON state files inside Application Support/Niku/ and mirrors quick preference keys in UserDefaults.
public final class ApplicationSupportPersistenceBackend: PersistenceBackend, @unchecked Sendable {
    private let lock = NSLock()
    private let baseDirectory: URL
    private let userDefaultsSuiteName: String?

    public init(baseDirectory: URL? = nil, userDefaultsSuiteName: String? = nil) {
        self.baseDirectory = baseDirectory ?? Self.defaultDirectory()
        self.userDefaultsSuiteName = userDefaultsSuiteName
    }

    private static func defaultDirectory() -> URL {
        let appSupport = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? URL(fileURLWithPath: NSTemporaryDirectory(), isDirectory: true)
        return appSupport.appendingPathComponent("Niku", isDirectory: true)
    }

    private func fileURL(forKey key: String) -> URL {
        let sanitized = key.replacingOccurrences(of: "/", with: "_")
        return baseDirectory.appendingPathComponent("\(sanitized).json", isDirectory: false)
    }

    private var defaults: UserDefaults {
        if let suite = userDefaultsSuiteName, let custom = UserDefaults(suiteName: suite) {
            return custom
        }
        return .standard
    }

    public func loadData(forKey key: String) -> Data? {
        lock.lock()
        defer { lock.unlock() }
        let url = fileURL(forKey: key)
        if let fileData = try? Data(contentsOf: url) {
            return fileData
        }
        return defaults.data(forKey: "niku.\(key)")
    }

    public func saveData(_ data: Data, forKey key: String) {
        lock.lock()
        defer { lock.unlock() }
        do {
            try FileManager.default.createDirectory(at: baseDirectory, withIntermediateDirectories: true)
            try data.write(to: fileURL(forKey: key), options: .atomic)
        } catch {
            // Fall back to UserDefaults if Application Support write fails
            defaults.set(data, forKey: "niku.\(key)")
        }
    }

    public func removeData(forKey key: String) {
        lock.lock()
        defer { lock.unlock() }
        try? FileManager.default.removeItem(at: fileURL(forKey: key))
        defaults.removeObject(forKey: "niku.\(key)")
    }
}

/// Actor responsible for serializing and persisting application state off the main thread.
/// Guarantees write ordering via monotonic sequence numbers: older jobs can never overwrite newer state.
public actor PersistenceCoordinator {
    private let persistence: any PersistenceBackend
    private var lastPersistedSequence: UInt64 = 0

    public init(persistence: any PersistenceBackend) {
        self.persistence = persistence
    }

    /// Persists state asynchronously if the sequence is newer than or equal to the last persisted sequence.
    public func persist(state: NikuPersistedState, sequence: UInt64) {
        guard sequence >= lastPersistedSequence else {
            #if DEBUG
            print("[PersistenceCoordinator] Dropping stale write seq=\(sequence) < lastPersisted=\(lastPersistedSequence)")
            #endif
            return
        }
        lastPersistedSequence = sequence
        if let data = try? StateSerializer.encode(state) {
            persistence.saveData(data, forKey: StateSerializer.stateKey)
        }
    }

    /// Advances the monotonic sequence watermark (used by immediate/synchronous flushes to invalidate prior async jobs).
    public func advanceSequence(to sequence: UInt64) {
        if sequence > lastPersistedSequence {
            lastPersistedSequence = sequence
        }
    }

    public func currentSequence() -> UInt64 {
        lastPersistedSequence
    }
}

public enum StateSerializer {
    public static let stateKey = "niku_persisted_state_v1"

    public static func encode(_ state: NikuPersistedState) throws -> Data {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys]
        encoder.dateEncodingStrategy = .millisecondsSince1970
        return try encoder.encode(state)
    }

    public static func decode(_ data: Data) throws -> NikuPersistedState {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .millisecondsSince1970
        return try decoder.decode(NikuPersistedState.self, from: data)
    }
}
