#if canImport(SwiftUI)
import SwiftUI

public struct MainTabView: View {
    @State private var store: NikuStore
    @State private var selectedTab: AppTab = .home

    public init(store: NikuStore) {
        _store = State(initialValue: store)
    }

    public var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack {
                HomeRootView(store: store, selectedTab: $selectedTab)
            }
            .tabItem {
                Label(AppTab.home.title, systemImage: AppTab.home.systemImage)
            }
            .tag(AppTab.home)

            NavigationStack {
                CoursesRootView(store: store)
            }
            .tabItem {
                Label(AppTab.courses.title, systemImage: AppTab.courses.systemImage)
            }
            .tag(AppTab.courses)

            NavigationStack {
                PlannerRootView(store: store)
            }
            .tabItem {
                Label(AppTab.planner.title, systemImage: AppTab.planner.systemImage)
            }
            .tag(AppTab.planner)

            NavigationStack {
                UpdatesRootView(store: store)
            }
            .tabItem {
                Label(AppTab.updates.title, systemImage: AppTab.updates.systemImage)
            }
            .badge(store.unreadNotificationsCount)
            .tag(AppTab.updates)

            NavigationStack {
                SettingsRootView(store: store)
            }
            .tabItem {
                Label(AppTab.settings.title, systemImage: AppTab.settings.systemImage)
            }
            .tag(AppTab.settings)
        }
        .preferredColorScheme(store.persistedState.appearanceMode.preferredColorScheme)
    }
}

// Phase A Tab Placeholders (replaced by full views in Phase B)
struct HomeRootView: View {
    let store: NikuStore
    @Binding var selectedTab: AppTab

    var body: some View {
        List {
            Section {
                HStack {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Welcome, \(store.config.studentProfile.fullName)")
                            .font(.title3.weight(.semibold))
                        Text(store.config.institutionName)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    DemoModePill(label: store.config.demoIndicatorText)
                }
            }
            Section("Foundation Snapshot") {
                LabeledContent("Current Term", value: store.currentTerm?.name ?? "-")
                LabeledContent("Courses Loaded", value: "\(store.currentTermCourses.count)")
                LabeledContent("Unfinished Tasks", value: "\(store.prioritizedUpcomingTasks.count)")
                LabeledContent("Unread Updates", value: "\(store.unreadNotificationsCount)")
            }
        }
        .navigationTitle("Home")
    }
}

struct CoursesRootView: View {
    let store: NikuStore
    var body: some View {
        List(store.currentTermCourses) { course in
            HStack {
                CourseColorDot(color: store.courseColor(for: course.id).color)
                Text("\(course.code) — \(course.title)")
            }
        }
        .navigationTitle("Courses")
    }
}

struct PlannerRootView: View {
    let store: NikuStore
    var body: some View {
        List(store.prioritizedUpcomingTasks) { task in
            Text(task.title)
        }
        .navigationTitle("Planner")
    }
}

struct UpdatesRootView: View {
    let store: NikuStore
    var body: some View {
        List(store.notificationGroups) { group in
            Text(group.latestItem.title)
        }
        .navigationTitle("Updates")
    }
}

struct SettingsRootView: View {
    let store: NikuStore
    var body: some View {
        Form {
            Section("Institution") {
                Text(store.config.institutionName)
                Text(store.config.connectionStatusText)
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Settings")
    }
}
#endif
