#if canImport(SwiftUI)
import SwiftUI

public struct MainTabView: View {
    @State private var store: NikuStore
    @State private var selectedTab: AppTab = .home
    #if os(iOS)
    @State private var viewerManager: ViewerManager
    #endif

    @State private var homePath = NavigationPath()
    @State private var coursesPath = NavigationPath()
    @State private var plannerPath = NavigationPath()
    @State private var updatesPath = NavigationPath()
    @State private var settingsPath = NavigationPath()

    public init(store: NikuStore) {
        _store = State(initialValue: store)
        #if os(iOS)
        _viewerManager = State(
            initialValue: ViewerManager(store: store, cacheDirectoryURL: store.diskCacheDirectoryURL)
        )
        #endif
    }

    public var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack(path: $homePath) {
                HomeView(store: store, selectedTab: $selectedTab, path: $homePath)
                    .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
            }
            .withMinimizedViewerBar(viewerManager: viewerManagerOrNil)
            .tabItem {
                Label(AppTab.home.title, systemImage: AppTab.home.systemImage)
            }
            .tag(AppTab.home)

            NavigationStack(path: $coursesPath) {
                CoursesView(store: store)
                    .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
            }
            .withMinimizedViewerBar(viewerManager: viewerManagerOrNil)
            .tabItem {
                Label(AppTab.courses.title, systemImage: AppTab.courses.systemImage)
            }
            .tag(AppTab.courses)

            NavigationStack(path: $plannerPath) {
                PlannerView(store: store, path: $plannerPath)
                    .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
            }
            .withMinimizedViewerBar(viewerManager: viewerManagerOrNil)
            .tabItem {
                Label(AppTab.planner.title, systemImage: AppTab.planner.systemImage)
            }
            .tag(AppTab.planner)

            NavigationStack(path: $updatesPath) {
                UpdatesView(store: store, path: $updatesPath)
                    .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
            }
            .withMinimizedViewerBar(viewerManager: viewerManagerOrNil)
            .tabItem {
                Label(AppTab.updates.title, systemImage: AppTab.updates.systemImage)
            }
            .badge(store.unreadNotificationsCount)
            .tag(AppTab.updates)

            NavigationStack(path: $settingsPath) {
                SettingsView(store: store)
                    .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
            }
            .withMinimizedViewerBar(viewerManager: viewerManagerOrNil)
            .tabItem {
                Label(AppTab.settings.title, systemImage: AppTab.settings.systemImage)
            }
            .tag(AppTab.settings)
        }
        .preferredColorScheme(store.persistedState.appearanceMode.preferredColorScheme)
        #if os(iOS)
        .fullScreenCover(
            item: Binding<ViewerSession?>(
                get: { viewerManager.stack.activeSession },
                set: { newSession in
                    if newSession == nil && viewerManager.stack.activeSession != nil {
                        viewerManager.minimizeActive()
                    }
                }
            )
        ) { activeSession in
            UnifiedViewerOverlay(
                session: activeSession,
                viewerManager: viewerManager,
                store: store
            )
        }
        .sheet(isPresented: $viewerManager.showSwitcherSheet) {
            MinimizedViewersSwitcherSheet(viewerManager: viewerManager)
                .presentationDetents([.medium, .large])
        }
        .activeQuizCloseAlert(
            viewerManager: viewerManager,
            isActiveContext: viewerManager.stack.activeSession == nil && !viewerManager.showSwitcherSheet
        )
        #endif
    }

    #if os(iOS)
    private var viewerManagerOrNil: ViewerManager? { viewerManager }
    #else
    private var viewerManagerOrNil: AnyObject? { nil }
    #endif
}

private struct NikuRouteDestinationsModifier: ViewModifier {
    let store: NikuStore
    #if os(iOS)
    let viewerManager: ViewerManager?
    #else
    let viewerManager: AnyObject?
    #endif

    func body(content: Content) -> some View {
        content.navigationDestination(for: AppRoute.self) { route in
            switch route {
            case .course(let courseId, let initialCategory):
                CourseDetailView(store: store, courseId: courseId, initialCategory: initialCategory)
            case .courseInfo(let courseId):
                CourseInfoView(store: store, courseId: courseId)
            case .courseModule(let courseId, let moduleId, let highlightedContentId):
                #if os(iOS)
                CourseModuleDetailView(
                    store: store,
                    courseId: courseId,
                    moduleId: moduleId,
                    highlightedContentId: highlightedContentId,
                    onOpenContentItem: viewerManager.map { manager in
                        { item in
                            manager.openContentItem(
                                item,
                                course: store.course(id: item.courseId),
                                color: store.courseColor(for: item.courseId)
                            )
                        }
                    }
                )
                #else
                CourseModuleDetailView(
                    store: store,
                    courseId: courseId,
                    moduleId: moduleId,
                    highlightedContentId: highlightedContentId
                )
                #endif
            case .courseMoreTool(let courseId, let tool):
                CourseMoreToolDetailView(store: store, courseId: courseId, tool: tool)
            case .taskDetail(let taskId):
                #if os(iOS)
                TaskDetailView(
                    store: store,
                    taskId: taskId,
                    onOpenAttachment: viewerManager.map { manager in
                        { attachment, course in
                            manager.openAttachment(
                                attachment,
                                course: course,
                                color: course.map { store.courseColor(for: $0.id) }
                            )
                        }
                    },
                    onOpenQuizWeb: viewerManager.map { manager in
                        { activity, course in
                            manager.openQuizWeb(
                                for: activity,
                                course: course,
                                color: course.map { store.courseColor(for: $0.id) }
                            )
                        }
                    }
                )
                #else
                TaskDetailView(store: store, taskId: taskId)
                #endif
            case .contentPreview(let courseId, let contentId):
                #if os(iOS)
                ContentItemPreviewView(
                    store: store,
                    courseId: courseId,
                    contentId: contentId,
                    onOpenInViewer: viewerManager.map { manager in
                        { item in
                            manager.openContentItem(
                                item,
                                course: store.course(id: item.courseId),
                                color: store.courseColor(for: item.courseId)
                            )
                        }
                    }
                )
                #else
                ContentItemPreviewView(store: store, courseId: courseId, contentId: contentId)
                #endif
            case .courseCustomization:
                CourseCustomizationView(store: store)
            case .reminderPreview:
                ReminderPreviewView(store: store)
            }
        }
    }
}

private extension View {
    #if os(iOS)
    func nikuRouteDestinations(store: NikuStore, viewerManager: ViewerManager?) -> some View {
        modifier(NikuRouteDestinationsModifier(store: store, viewerManager: viewerManager))
    }

    func withMinimizedViewerBar(viewerManager: ViewerManager?) -> some View {
        safeAreaInset(edge: .bottom, spacing: 0) {
            if let viewerManager,
               viewerManager.stack.activeSession == nil,
               !viewerManager.stack.minimizedSessions.isEmpty {
                MinimizedViewerBar(viewerManager: viewerManager)
            }
        }
    }
    #else
    func nikuRouteDestinations(store: NikuStore, viewerManager: AnyObject?) -> some View {
        modifier(NikuRouteDestinationsModifier(store: store, viewerManager: viewerManager))
    }

    func withMinimizedViewerBar(viewerManager: AnyObject?) -> some View {
        self
    }
    #endif
}
#endif
