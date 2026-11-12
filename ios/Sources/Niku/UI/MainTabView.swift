#if canImport(SwiftUI)
import SwiftUI

public struct MainTabView: View {
    @State private var store: NikuStore
    @State private var selectedTab: AppTab = .home

    @State private var homePath = NavigationPath()
    @State private var coursesPath = NavigationPath()
    @State private var plannerPath = NavigationPath()
    @State private var updatesPath = NavigationPath()
    @State private var settingsPath = NavigationPath()

    public init(store: NikuStore) {
        _store = State(initialValue: store)
    }

    public var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack(path: $homePath) {
                HomeView(store: store, selectedTab: $selectedTab, path: $homePath)
                    .nikuRouteDestinations(store: store)
            }
            .tabItem {
                Label(AppTab.home.title, systemImage: AppTab.home.systemImage)
            }
            .tag(AppTab.home)

            NavigationStack(path: $coursesPath) {
                CoursesView(store: store)
                    .nikuRouteDestinations(store: store)
            }
            .tabItem {
                Label(AppTab.courses.title, systemImage: AppTab.courses.systemImage)
            }
            .tag(AppTab.courses)

            NavigationStack(path: $plannerPath) {
                PlannerView(store: store, path: $plannerPath)
                    .nikuRouteDestinations(store: store)
            }
            .tabItem {
                Label(AppTab.planner.title, systemImage: AppTab.planner.systemImage)
            }
            .tag(AppTab.planner)

            NavigationStack(path: $updatesPath) {
                UpdatesView(store: store, path: $updatesPath)
                    .nikuRouteDestinations(store: store)
            }
            .tabItem {
                Label(AppTab.updates.title, systemImage: AppTab.updates.systemImage)
            }
            .badge(store.unreadNotificationsCount)
            .tag(AppTab.updates)

            NavigationStack(path: $settingsPath) {
                SettingsView(store: store)
                    .nikuRouteDestinations(store: store)
            }
            .tabItem {
                Label(AppTab.settings.title, systemImage: AppTab.settings.systemImage)
            }
            .tag(AppTab.settings)
        }
        .preferredColorScheme(store.persistedState.appearanceMode.preferredColorScheme)
    }
}

private struct NikuRouteDestinationsModifier: ViewModifier {
    let store: NikuStore

    func body(content: Content) -> some View {
        content.navigationDestination(for: AppRoute.self) { route in
            switch route {
            case .course(let courseId, let initialCategory):
                CourseDetailView(store: store, courseId: courseId, initialCategory: initialCategory)
            case .courseInfo(let courseId):
                CourseInfoView(store: store, courseId: courseId)
            case .courseModule(let courseId, let moduleId):
                CourseModuleDetailView(store: store, courseId: courseId, moduleId: moduleId)
            case .courseMoreTool(let courseId, let tool):
                CourseMoreToolDetailView(store: store, courseId: courseId, tool: tool)
            case .taskDetail(let taskId):
                TaskDetailView(store: store, taskId: taskId)
            case .contentPreview(let courseId, let contentId):
                ContentItemPreviewView(store: store, courseId: courseId, contentId: contentId)
            case .courseCustomization:
                CourseCustomizationView(store: store)
            case .reminderPreview:
                ReminderPreviewView(store: store)
            }
        }
    }
}

private extension View {
    func nikuRouteDestinations(store: NikuStore) -> some View {
        modifier(NikuRouteDestinationsModifier(store: store))
    }
}
#endif
