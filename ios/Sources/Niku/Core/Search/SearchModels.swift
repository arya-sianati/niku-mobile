import Foundation

// MARK: - Search Category Chips

/// The 7 canonical category filter chips for universal search.
public enum SearchCategory: String, CaseIterable, Identifiable, Hashable, Sendable {
    case all
    case courses
    case activities
    case content
    case discussions
    case updates
    case more

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .all: return "All"
        case .courses: return "Courses"
        case .activities: return "Activities"
        case .content: return "Content"
        case .discussions: return "Discussions"
        case .updates: return "Updates"
        case .more: return "More"
        }
    }

    public var systemImage: String {
        switch self {
        case .all: return "magnifyingglass"
        case .courses: return "books.vertical"
        case .activities: return "checklist"
        case .content: return "folder"
        case .discussions: return "bubble.left.and.bubble.right"
        case .updates: return "bell"
        case .more: return "ellipsis.circle"
        }
    }
}

// MARK: - Filter Enums

/// Term filter for search. Global (`termId == nil`) items match `.all` and `.current`, excluded under `.archived`.
public enum SearchTermFilter: String, CaseIterable, Identifiable, Hashable, Sendable {
    case all
    case current
    case archived

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .all: return "All Terms"
        case .current: return "Current"
        case .archived: return "Archived"
        }
    }
}

/// Completion filter for search. Applies strictly to completable tasks (`Activity` + `PersonalTask`).
public enum SearchCompletionFilter: String, CaseIterable, Identifiable, Hashable, Sendable {
    case all
    case incomplete
    case completed

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .all: return "All"
        case .incomplete: return "Unfinished"
        case .completed: return "Completed"
        }
    }
}

// MARK: - Search Result & Badges

/// The kind of entity a search result represents.
public enum SearchResultKind: String, Codable, Hashable, Sendable {
    case course
    case activity
    case personalTask
    case externalEvent
    case contentItem
    case contentModule
    case attachment
    case announcement
    case discussionTopic
    case discussionThread
    case discussionPost
    case gradeItem
    case notification
    case courseMoreTool
    case settingsAction
    case pdfContent

    /// Canonical type priority for deterministic tie-breaking (lower = higher priority).
    public var canonicalPriority: Int {
        switch self {
        case .course: return 0
        case .activity: return 1
        case .personalTask: return 2
        case .externalEvent: return 3
        case .contentItem, .pdfContent: return 4
        case .contentModule: return 5
        case .attachment: return 6
        case .announcement: return 7
        case .notification: return 8
        case .gradeItem: return 9
        case .discussionTopic: return 10
        case .discussionThread: return 11
        case .discussionPost: return 12
        case .courseMoreTool: return 13
        case .settingsAction: return 14
        }
    }
}

/// Badge distinguishing `Course Tool` vs `Settings` in the `More` category.
public enum SearchMoreBadge: String, Codable, Hashable, Sendable {
    case courseTool
    case settings

    public var displayName: String {
        switch self {
        case .courseTool: return "Course Tool"
        case .settings: return "Settings"
        }
    }
}

/// Settings subpages/actions reachable from search.
public enum SettingsDestination: String, CaseIterable, Codable, Identifiable, Hashable, Sendable {
    case appearance
    case courseColors
    case reminders
    case clearCache
    case deviceSearchIndexing
    case demoMode

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .appearance: return "Appearance & Theme"
        case .courseColors: return "Course Colors & Favorites"
        case .reminders: return "Notification & Reminder Settings"
        case .clearCache: return "Downloads & Clear Cache"
        case .deviceSearchIndexing: return "Device Search Indexing"
        case .demoMode: return "Demo Mode & Brightspace Connection"
        }
    }

    public var subtitle: String {
        switch self {
        case .appearance: return "Switch between System, Light, and Dark mode"
        case .courseColors: return "Customize course accent colors and favorites"
        case .reminders: return "Configure deadline alerts and quiet hours"
        case .clearCache: return "Reclaim offline PDF & video viewer storage"
        case .deviceSearchIndexing: return "Toggle CoreSpotlight device search integration"
        case .demoMode: return "View local Brightspace Demo Mode status"
        }
    }

    public var keywords: String {
        switch self {
        case .appearance: return "theme dark light system appearance mode color"
        case .courseColors: return "course colors favorites customization palette"
        case .reminders: return "notifications reminders quiet hours schedule alerts"
        case .clearCache: return "clear cache storage downloads offline pdf space"
        case .deviceSearchIndexing: return "spotlight device search indexing privacy toggle"
        case .demoMode: return "demo mode brightspace connection account institution"
        }
    }

    public var systemImage: String {
        switch self {
        case .appearance: return "circle.lefthalf.filled"
        case .courseColors: return "paintpalette"
        case .reminders: return "alarm"
        case .clearCache: return "trash"
        case .deviceSearchIndexing: return "magnifyingglass.circle"
        case .demoMode: return "sparkles"
        }
    }
}

/// A highlighted character range (0-based Character offset & length) within a snippet.
public struct HighlightRange: Codable, Equatable, Hashable, Sendable {
    public let location: Int
    public let length: Int

    public init(location: Int, length: Int) {
        self.location = location
        self.length = length
    }
}

/// A snippet of text with highlight ranges for matched terms (~12-16 words).
public struct SearchSnippet: Codable, Equatable, Hashable, Sendable {
    public let text: String
    public let highlights: [HighlightRange]

    public init(text: String, highlights: [HighlightRange] = []) {
        self.text = text
        self.highlights = highlights
    }
}

/// Navigation action produced when tapping a search result.
public enum SearchNavigationTarget: Equatable, Hashable, Sendable {
    case route(AppRoute)
    case pdfViewer(contentItemId: String, courseId: String, pageIndex: Int, searchQuery: String)
    case announcementAttachmentViewer(courseId: String, announcementId: String, attachmentId: String)
    case referenceAttachmentViewer(courseId: String, activityId: String, attachmentId: String)
    case notificationTarget(courseId: String, notificationId: String, target: NotificationTarget)
}

/// A single flat relevance-ranked search result.
public struct SearchResult: Identifiable, Equatable, Hashable, Sendable {
    public let id: String
    public let entityKind: SearchResultKind
    public let canonicalId: String
    public let title: String
    public let subtitle: String
    public let snippet: SearchSnippet
    public let courseId: String?
    public let courseCode: String?
    public let courseColorToken: CourseColorToken?
    public let systemImage: String
    public let score: Double
    public let navigationTarget: SearchNavigationTarget?
    public let moreBadge: SearchMoreBadge?
    public let isCurrentTerm: Bool
    public let dueDate: Date?
    public let recencyDate: Date?
    public let pdfOccurrenceCount: Int?
    public let pdfTargetPageIndex: Int?
    public let isPostFirstGated: Bool

    public init(
        id: String,
        entityKind: SearchResultKind,
        canonicalId: String,
        title: String,
        subtitle: String,
        snippet: SearchSnippet,
        courseId: String? = nil,
        courseCode: String? = nil,
        courseColorToken: CourseColorToken? = nil,
        systemImage: String,
        score: Double,
        navigationTarget: SearchNavigationTarget? = nil,
        moreBadge: SearchMoreBadge? = nil,
        isCurrentTerm: Bool = true,
        dueDate: Date? = nil,
        recencyDate: Date? = nil,
        pdfOccurrenceCount: Int? = nil,
        pdfTargetPageIndex: Int? = nil,
        isPostFirstGated: Bool = false
    ) {
        self.id = id
        self.entityKind = entityKind
        self.canonicalId = canonicalId
        self.title = title
        self.subtitle = subtitle
        self.snippet = snippet
        self.courseId = courseId
        self.courseCode = courseCode
        self.courseColorToken = courseColorToken
        self.systemImage = systemImage
        self.score = score
        self.navigationTarget = navigationTarget
        self.moreBadge = moreBadge
        self.isCurrentTerm = isCurrentTerm
        self.dueDate = dueDate
        self.recencyDate = recencyDate
        self.pdfOccurrenceCount = pdfOccurrenceCount
        self.pdfTargetPageIndex = pdfTargetPageIndex
        self.isPostFirstGated = isPostFirstGated
    }
}

// MARK: - Search Filter State

/// The complete filter state for a search session.
public struct SearchFilter: Equatable, Hashable, Sendable {
    public var query: String
    public var category: SearchCategory
    public var selectedCourseIds: Set<String>
    public var termFilter: SearchTermFilter
    public var completionFilter: SearchCompletionFilter

    public init(
        query: String = "",
        category: SearchCategory = .all,
        selectedCourseIds: Set<String> = [],
        termFilter: SearchTermFilter = .all,
        completionFilter: SearchCompletionFilter = .all
    ) {
        self.query = query
        self.category = category
        self.selectedCourseIds = selectedCourseIds
        self.termFilter = termFilter
        self.completionFilter = completionFilter
    }

    public func isDefault(allCourseIds: Set<String>) -> Bool {
        category == .all &&
        selectedCourseIds == allCourseIds &&
        termFilter == .all &&
        completionFilter == .all
    }
}

// MARK: - Recent Searches & Recently Opened (Persisted <= 10 each)

/// A recent search query entry persisted in app preferences.
public struct RecentSearchEntry: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let query: String
    public let timestamp: Date

    public init(query: String, timestamp: Date = Date()) {
        self.id = query.lowercased()
        self.query = query
        self.timestamp = timestamp
    }
}

/// A recently opened item from search, persisted in app preferences (<= 10), sanitized before rendering.
public struct RecentlyOpenedEntry: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let entityKind: SearchResultKind
    public let canonicalId: String
    public let title: String
    public let subtitle: String
    public let courseId: String?
    public let courseCode: String?
    public let topicId: String?
    public let systemImage: String
    public let openedAt: Date

    public init(
        id: String,
        entityKind: SearchResultKind,
        canonicalId: String,
        title: String,
        subtitle: String,
        courseId: String? = nil,
        courseCode: String? = nil,
        topicId: String? = nil,
        systemImage: String,
        openedAt: Date = Date()
    ) {
        self.id = id
        self.entityKind = entityKind
        self.canonicalId = canonicalId
        self.title = title
        self.subtitle = subtitle
        self.courseId = courseId
        self.courseCode = courseCode
        self.topicId = topicId
        self.systemImage = systemImage
        self.openedAt = openedAt
    }
}

// MARK: - Search Session State

/// In-memory session state for the search overlay.
/// Filters persist in-memory across Close/Reopen within a session, and reset to defaults on cold launch.
public struct SearchSessionState: Equatable, Sendable {
    public var isActive: Bool
    public var originTab: AppTab
    public var filter: SearchFilter
    public var hasInitializedCourses: Bool
    public var scrollAnchorId: String?
    public var results: [SearchResult]

    public init(
        isActive: Bool = false,
        originTab: AppTab = .home,
        filter: SearchFilter = SearchFilter(),
        hasInitializedCourses: Bool = false,
        scrollAnchorId: String? = nil,
        results: [SearchResult] = []
    ) {
        self.isActive = isActive
        self.originTab = originTab
        self.filter = filter
        self.hasInitializedCourses = hasInitializedCourses
        self.scrollAnchorId = scrollAnchorId
        self.results = results
    }
}
