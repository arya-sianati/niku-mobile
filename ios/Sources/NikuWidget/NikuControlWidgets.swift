#if canImport(WidgetKit) && canImport(AppIntents) && os(iOS)
import AppIntents
import SwiftUI
import WidgetKit

@available(iOS 18.0, *)
public struct OpenNikuSearchControlIntent: AppIntent {
    public static let title: LocalizedStringResource = "Search Niku"
    public static let openAppWhenRun: Bool = true

    public init() {}

    public func perform() async throws -> some IntentResult & OpensIntent {
        .result(opensIntent: OpenURLIntent(URL(string: "niku://search")!))
    }
}

@available(iOS 18.0, *)
public struct OpenNikuNewTaskControlIntent: AppIntent {
    public static let title: LocalizedStringResource = "Add Personal Task"
    public static let openAppWhenRun: Bool = true

    public init() {}

    public func perform() async throws -> some IntentResult & OpensIntent {
        .result(opensIntent: OpenURLIntent(URL(string: "niku://new-task")!))
    }
}

@available(iOS 18.0, *)
public struct SearchNikuControlWidget: ControlWidget {
    public let kind = "NikuSearchControlWidget"
    public init() {}

    public var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: kind) {
            ControlWidgetButton(action: OpenNikuSearchControlIntent()) {
                Label("Search Niku", systemImage: "magnifyingglass")
            }
        }
        .displayName("Search Niku")
        .description("Quickly open Niku universal search.")
    }
}

@available(iOS 18.0, *)
public struct NewTaskControlWidget: ControlWidget {
    public let kind = "NikuNewTaskControlWidget"
    public init() {}

    public var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: kind) {
            ControlWidgetButton(action: OpenNikuNewTaskControlIntent()) {
                Label("New Task", systemImage: "plus.circle")
            }
        }
        .displayName("New Personal Task")
        .description("Quickly add a personal task in Niku.")
    }
}
#endif
