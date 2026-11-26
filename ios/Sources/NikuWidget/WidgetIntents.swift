#if canImport(WidgetKit) && canImport(AppIntents) && os(iOS)
import AppIntents
import Foundation
import Niku
import WidgetKit

public struct WidgetCourseEntity: AppEntity, Sendable {
    public static let typeDisplayRepresentation = TypeDisplayRepresentation(name: "Course")
    public static let defaultQuery = WidgetCourseQuery()

    public let id: String
    public let code: String
    public let name: String

    public var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(title: "\(code)", subtitle: "\(name)")
    }

    public init(id: String, code: String, name: String) {
        self.id = id
        self.code = code
        self.name = name
    }
}

public struct WidgetCourseQuery: EntityQuery, Sendable {
    public init() {}

    public func entities(for identifiers: [WidgetCourseEntity.ID]) async throws -> [WidgetCourseEntity] {
        let all = loadCourses()
        let idSet = Set(identifiers)
        return all.filter { idSet.contains($0.id) }
    }

    public func suggestedEntities() async throws -> [WidgetCourseEntity] {
        loadCourses()
    }

    public func defaultResult() async -> WidgetCourseEntity? {
        loadCourses().first
    }

    private func loadCourses() -> [WidgetCourseEntity] {
        guard let snapshot = WidgetSnapshotStore().loadSnapshot() else { return [] }
        return snapshot.courses.map {
            WidgetCourseEntity(id: $0.id, code: $0.code, name: $0.name)
        }
    }
}

public struct DailySummaryWidgetIntent: WidgetConfigurationIntent {
    public static let title: LocalizedStringResource = "Daily Summary"
    public static let description = IntentDescription("Configure course scope for your daily summary.")

    @Parameter(title: "Course (Optional)")
    public var course: WidgetCourseEntity?

    public init() {}
}

public struct NextDeadlineWidgetIntent: WidgetConfigurationIntent {
    public static let title: LocalizedStringResource = "Next Deadline"
    public static let description = IntentDescription("Configure course scope for your next deadline.")

    @Parameter(title: "Course (Optional)")
    public var course: WidgetCourseEntity?

    public init() {}
}

public struct UpcomingDeadlinesWidgetIntent: WidgetConfigurationIntent {
    public static let title: LocalizedStringResource = "Upcoming Deadlines"
    public static let description = IntentDescription("Configure course filter and completed items.")

    @Parameter(title: "Course (Optional)")
    public var course: WidgetCourseEntity?

    @Parameter(title: "Include Completed", default: false)
    public var includeCompleted: Bool

    public init() {}
}

public struct IndividualCourseWidgetIntent: WidgetConfigurationIntent {
    public static let title: LocalizedStringResource = "Course Overview"
    public static let description = IntentDescription("Select a course to display grade and deadlines.")

    @Parameter(title: "Course")
    public var course: WidgetCourseEntity?

    @Parameter(title: "Include Completed", default: false)
    public var includeCompleted: Bool

    public init() {}
}

public struct UpdatesWidgetIntent: WidgetConfigurationIntent {
    public static let title: LocalizedStringResource = "Updates"
    public static let description = IntentDescription("Configure course filter and unread filter for updates.")

    @Parameter(title: "Course (Optional)")
    public var course: WidgetCourseEntity?

    @Parameter(title: "Unread Only", default: false)
    public var unreadOnly: Bool

    public init() {}
}
#endif
