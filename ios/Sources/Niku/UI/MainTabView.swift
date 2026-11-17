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
        VStack(spacing: 0) {
            // 1. Main screen content (hosting 5 tab stacks in TabView)
            TabView(selection: $selectedTab) {
                NavigationStack(path: $homePath) {
                    HomeView(store: store, selectedTab: $selectedTab, path: $homePath)
                        .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
                }
                .tag(AppTab.home)

                NavigationStack(path: $coursesPath) {
                    CoursesListView(store: store)
                        .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
                }
                .tag(AppTab.courses)

                NavigationStack(path: $plannerPath) {
                    PlannerView(store: store, path: $plannerPath)
                        .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
                }
                .tag(AppTab.planner)

                NavigationStack(path: $updatesPath) {
                    UpdatesView(store: store, path: $updatesPath)
                        .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
                }
                .tag(AppTab.updates)

                NavigationStack(path: $settingsPath) {
                    SettingsView(store: store)
                        .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
                }
                .tag(AppTab.settings)
            }
            #if os(iOS)
            .toolbar(.hidden, for: .tabBar)
            #endif

            // 2. Five-tab navigation bar (hidden when viewing a discussion thread to eliminate IME conflicts and keyboard dead space)
            if store.activeDiscussionThreadId == nil {
                NikuNativeTabBar(
                    selectedTab: $selectedTab,
                    unreadBadgeCount: store.unreadNotificationsCount
                )

                // 3. Minimized viewer dock & discussion reply draft dock (Telegram-style dock docked below tabs)
                #if os(iOS)
                let hasMinimized = !viewerManager.stack.minimizedSessions.isEmpty
                if viewerManager.stack.activeSession == nil && hasMinimized {
                    TelegramMinimizedViewerDock(
                        viewerManager: viewerManager,
                        store: store,
                        onRestoreDraft: { draft in
                            restoreDiscussionDraft(draft)
                        }
                    )
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                }
                #endif
            }
        }
        .ignoresSafeArea(store.activeDiscussionThreadId != nil ? [] : .keyboard, edges: .bottom)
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
            MinimizedViewersSwitcherSheet(
                viewerManager: viewerManager,
                store: store,
                onRestoreDraft: { draft in
                    restoreDiscussionDraft(draft)
                }
            )
            .presentationDetents([.medium, .large])
        }
        .activeQuizCloseAlert(
            viewerManager: viewerManager,
            isActiveContext: viewerManager.stack.activeSession == nil && !viewerManager.showSwitcherSheet
        )
        .onAppear {
            viewerManager.onRestoreDiscussionDraft = { draft in
                restoreDiscussionDraft(draft)
            }
            viewerManager.syncDiscussionDrafts(from: store)
        }
        .onChange(of: store.persistedState.discussionDrafts) { _, _ in
            viewerManager.syncDiscussionDrafts(from: store)
        }
        #endif
    }

    #if os(iOS)
    private func restoreDiscussionDraft(_ draft: DiscussionDraftItem) {
        selectedTab = .courses
        coursesPath = NavigationPath()
        coursesPath.append(AppRoute.course(courseId: draft.courseId, initialCategory: .more))
        coursesPath.append(AppRoute.courseDiscussions(courseId: draft.courseId))
        coursesPath.append(AppRoute.discussionTopic(courseId: draft.courseId, topicId: draft.topicId))
        coursesPath.append(AppRoute.discussionThread(courseId: draft.courseId, topicId: draft.topicId, threadId: draft.threadId))
    }
    #endif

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
                #if os(iOS)
                CourseInfoView(
                    store: store,
                    courseId: courseId,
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
                CourseInfoView(store: store, courseId: courseId)
                #endif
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
            case .courseAnnouncements(let courseId):
                #if os(iOS)
                CourseAnnouncementsListView(store: store, courseId: courseId, viewerManager: viewerManager)
                #else
                CourseAnnouncementsListView(store: store, courseId: courseId)
                #endif
            case .announcementDetail(let courseId, let announcementId):
                #if os(iOS)
                AnnouncementDetailView(store: store, courseId: courseId, announcementId: announcementId, viewerManager: viewerManager)
                #else
                AnnouncementDetailView(store: store, courseId: courseId, announcementId: announcementId)
                #endif
            case .courseDiscussions(let courseId):
                CourseDiscussionsListView(store: store, courseId: courseId)
            case .discussionTopic(let courseId, let topicId):
                DiscussionTopicView(store: store, courseId: courseId, topicId: topicId)
            case .discussionThread(let courseId, let topicId, let threadId):
                DiscussionThreadView(store: store, courseId: courseId, topicId: topicId, threadId: threadId)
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
        self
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

public struct NikuNativeTabBar: View {
    @Binding public var selectedTab: AppTab
    public let unreadBadgeCount: Int
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    public init(selectedTab: Binding<AppTab>, unreadBadgeCount: Int) {
        self._selectedTab = selectedTab
        self.unreadBadgeCount = unreadBadgeCount
    }

    public var body: some View {
        HStack(spacing: 0) {
            ForEach(AppTab.allCases) { tab in
                let isSelected = selectedTab == tab
                Button {
                    withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                        selectedTab = tab
                    }
                } label: {
                    VStack(spacing: 3) {
                        ZStack(alignment: .topTrailing) {
                            Image(systemName: tab.systemImage)
                                .font(.system(size: 20, weight: isSelected ? .semibold : .regular))
                                .frame(height: 24)

                            if tab == .updates && unreadBadgeCount > 0 {
                                Text(unreadBadgeCount > 99 ? "99+" : "\(unreadBadgeCount)")
                                    .font(.system(size: 9, weight: .bold))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 4)
                                    .padding(.vertical, 1)
                                    .background(Color.red)
                                    .clipShape(Capsule())
                                    .offset(x: 10, y: -4)
                            }
                        }

                        Text(tab.title)
                            .font(.system(size: 10, weight: isSelected ? .semibold : .medium))
                    }
                    .frame(maxWidth: .infinity)
                    .frame(height: 49)
                    .foregroundStyle(isSelected ? Color.accentColor : Color.secondary)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(tab.title)
                .accessibilityValue(tab == .updates && unreadBadgeCount > 0 ? "\(unreadBadgeCount) unread notifications" : "")
                .accessibilityAddTraits(isSelected ? [.isSelected] : [])
            }
        }
        .background(NikuTheme.cardBackground)
        .overlay(
            Rectangle()
                .frame(height: 0.5)
                .foregroundStyle(Color.primary.opacity(0.12)),
            alignment: .top
        )
    }
}
#endif
