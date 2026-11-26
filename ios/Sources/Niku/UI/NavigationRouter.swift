import Foundation

public enum AppTab: String, CaseIterable, Identifiable, Hashable, Sendable {
    case home
    case courses
    case planner
    case updates
    case settings

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .home: return "Home"
        case .courses: return "Courses"
        case .planner: return "Planner"
        case .updates: return "Updates"
        case .settings: return "Settings"
        }
    }

    public var systemImage: String {
        switch self {
        case .home: return "house"
        case .courses: return "books.vertical"
        case .planner: return "calendar"
        case .updates: return "bell"
        case .settings: return "gearshape"
        }
    }
}

public enum CourseCategoryTab: String, CaseIterable, Identifiable, Hashable, Sendable {
    case overview
    case content
    case activities
    case grades
    case more

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .overview: return "Overview"
        case .content: return "Content"
        case .activities: return "Activities"
        case .grades: return "Grades"
        case .more: return "More"
        }
    }

    public var systemImage: String {
        switch self {
        case .overview: return "sparkles.rectangle.stack"
        case .content: return "folder"
        case .activities: return "checklist"
        case .grades: return "chart.bar"
        case .more: return "ellipsis.circle"
        }
    }
}

public enum AppRoute: Hashable, Sendable {
    case course(courseId: String, initialCategory: CourseCategoryTab = .overview)
    case courseInfo(courseId: String)
    case courseModule(courseId: String, moduleId: String, highlightedContentId: String? = nil)
    case courseMoreTool(courseId: String, tool: CourseMoreToolKind)
    case courseAnnouncements(courseId: String)
    case announcementDetail(courseId: String, announcementId: String)
    case courseDiscussions(courseId: String)
    case discussionTopic(courseId: String, topicId: String)
    case discussionThread(courseId: String, topicId: String, threadId: String)
    case discussionThreadHighlighted(courseId: String, topicId: String, threadId: String, highlightedPostId: String)
    case taskDetail(taskId: String)
    case externalEvent(eventId: String)
    case contentPreview(courseId: String, contentId: String)
    case courseCustomization
    case reminderPreview
    case notificationsSettings
    case dataAndStorage
    case settingsDestination(SettingsDestination)
}
