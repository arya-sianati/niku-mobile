#if canImport(SwiftUI)
import SwiftUI
#if canImport(CoreSpotlight) && os(iOS)
import CoreSpotlight
#endif

public struct MainTabView: View {
    @State private var store: NikuStore
    @State private var selectedTab: AppTab = .home
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    #if os(iOS)
    @State private var viewerManager: ViewerManager
    #endif

    @State private var homePath = NavigationPath()
    @State private var coursesPath = NavigationPath()
    @State private var plannerPath = NavigationPath()
    @State private var updatesPath = NavigationPath()
    @State private var settingsPath = NavigationPath()
    @State private var searchPath = NavigationPath()
    @State private var deepLinkUnavailableAlert: (title: String, message: String)? = nil

    public init(store: NikuStore) {
        _store = State(initialValue: store)
        #if os(iOS)
        _viewerManager = State(
            initialValue: ViewerManager(store: store, cacheDirectoryURL: store.diskCacheDirectoryURL)
        )
        #endif
    }

    public var body: some View {
        ZStack(alignment: .bottom) {
            NikuTheme.groupedBackground
                .ignoresSafeArea()

            // 1. Native SwiftUI TabView hosting the 5 tab navigation stacks
            TabView(selection: $selectedTab) {
                NavigationStack(path: $homePath) {
                    HomeView(store: store, selectedTab: $selectedTab, path: $homePath)
                        .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
                }
                .tabItem {
                    Label(AppTab.home.title, systemImage: AppTab.home.systemImage)
                }
                .tag(AppTab.home)

                NavigationStack(path: $coursesPath) {
                    CoursesListView(store: store)
                        .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
                }
                .tabItem {
                    Label(AppTab.courses.title, systemImage: AppTab.courses.systemImage)
                }
                .tag(AppTab.courses)

                NavigationStack(path: $plannerPath) {
                    PlannerView(store: store, path: $plannerPath)
                        .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
                }
                .tabItem {
                    Label(AppTab.planner.title, systemImage: AppTab.planner.systemImage)
                }
                .tag(AppTab.planner)

                NavigationStack(path: $updatesPath) {
                    UpdatesView(store: store, path: $updatesPath)
                        .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
                }
                .tabItem {
                    Label(AppTab.updates.title, systemImage: AppTab.updates.systemImage)
                }
                .badge(store.unreadNotificationsCount)
                .tag(AppTab.updates)

                NavigationStack(path: $settingsPath) {
                    SettingsView(store: store)
                        .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
                }
                .tabItem {
                    Label(AppTab.settings.title, systemImage: AppTab.settings.systemImage)
                }
                .tag(AppTab.settings)
            }
            .applyTabBarMinimizeBehaviorNever()
            .applyTabViewMinimizedDock(
                isEnabled: shouldShowMinimizedDock,
                viewerManager: viewerManagerOrNil,
                store: store,
                onRestoreDraft: { draft in
                    #if os(iOS)
                    restoreDiscussionDraft(draft)
                    #endif
                }
            )
            .onChange(of: selectedTab) { _, _ in
                store.flushPendingDrafts()
            }

            // 2. Full-screen Universal Search Overlay (ZStack above TabView, owns searchPath)
            if store.searchSession.isActive {
                NavigationStack(path: $searchPath) {
                    SearchOverlayView(
                        store: store,
                        searchPath: $searchPath,
                        viewerManager: viewerManagerOrNil
                    )
                    .nikuRouteDestinations(store: store, viewerManager: viewerManagerOrNil)
                }
                .transition(reduceMotion ? .identity : .opacity)
                .zIndex(10)
            }

            // 3. Minimized viewer dock & discussion reply draft dock (iOS 17-26.0 fallback; iOS 26.1+ uses tabViewBottomAccessory)
            #if os(iOS)
            if !isIOS26_1OrLater && shouldShowMinimizedDock {
                TelegramMinimizedViewerDock(
                    viewerManager: viewerManager,
                    store: store,
                    onRestoreDraft: { draft in
                        restoreDiscussionDraft(draft)
                    }
                )
                .padding(.horizontal, 14)
                .padding(.bottom, 56)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
            #endif
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(NikuTheme.groupedBackground.ignoresSafeArea())
        .ignoresSafeArea((store.activeDiscussionThreadId != nil || store.searchSession.isActive) ? [] : .keyboard, edges: .bottom)
        .preferredColorScheme(store.persistedState.appearanceMode.preferredColorScheme)
        #if os(iOS)
        .sheet(
            item: Binding<ViewerSession?>(
                get: { viewerManager.stack.activeSession },
                set: { newSession in
                    if newSession == nil && viewerManager.stack.activeSession != nil {
                        viewerManager.minimizeActive()
                        store.flushPendingDrafts()
                    }
                }
            )
        ) { activeSession in
            UnifiedViewerOverlay(
                session: activeSession,
                viewerManager: viewerManager,
                store: store
            )
            .presentationDragIndicator(.hidden)
            .interactiveDismissDisabled(
                activeSession.resource.requiresLockDownBrowser || activeSession.state.hasActiveQuizOrForm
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
            syncLockDownGuard()
        }
        .onChange(of: viewerManager.stack.activeSession?.id) { _, _ in
            syncLockDownGuard()
        }
        .onChange(of: viewerManager.stack.activeSession?.state.hasActiveQuizOrForm) { _, _ in
            syncLockDownGuard()
        }
        .onChange(of: store.persistedState.discussionDrafts) { _, _ in
            viewerManager.syncDiscussionDrafts(from: store)
        }
        #endif
        .onChange(of: scenePhase) { _, newPhase in
            if newPhase == .background {
                store.flushPendingDrafts()
            }
        }
        #if os(iOS)
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.didEnterBackgroundNotification)) { _ in
            store.flushPendingDrafts()
        }
        #endif
        .task {
            await store.seedDemoLocalPdfsIfNeeded()
        }
        .onOpenURL { url in
            handleIncomingDeepLink(url.absoluteString)
        }
        #if os(iOS)
        .onAppear {
            store.onSyncSystemShortcuts = { enabled in
                QuickActionCoordinator.syncDynamicShortcuts(enabled: enabled)
            }
            QuickActionCoordinator.syncDynamicShortcuts(enabled: store.persistedState.systemShortcutsEnabled)
            QuickActionCoordinator.shared.onDeepLink = { deepLink in
                handleIncomingDeepLink(deepLink, fromSystemShortcut: true)
            }
            #if canImport(AppIntents)
            NikuAppIntentsBridge.shared.store = store
            NikuAppIntentsBridge.shared.onOpenDeepLink = { deepLink in
                handleIncomingDeepLink(deepLink, fromSystemShortcut: true)
            }
            #endif
            if let pending = store.pendingSystemShortcutURL {
                store.pendingSystemShortcutURL = nil
                handleIncomingDeepLink(pending, fromSystemShortcut: true)
            }
            #if canImport(UserNotifications)
            let adapter = UNUserNotificationCenterAdapter(
                onOpenDeepLink: { deepLink in
                    handleIncomingDeepLink(deepLink)
                },
                onSnoozeTask: { taskId, minutes in
                    let result = store.snoozeTaskReminder(taskId: taskId, durationMinutes: minutes, now: Date())
                    if case .scheduled = result {
                        store.triggerHaptic(.success)
                    } else {
                        store.triggerHaptic(.warning)
                    }
                }
            )
            store.attachNotificationClient(adapter)
            #endif
        }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.significantTimeChangeNotification)) { _ in
            store.updateTimeZone(.current)
        }
        #endif
        #if canImport(CoreSpotlight) && os(iOS)
        .onContinueUserActivity(CSSearchableItemActionType) { activity in
            if let identifier = activity.userInfo?[CSSearchableItemActivityIdentifier] as? String {
                handleIncomingDeepLink(identifier)
            }
        }
        #endif
        .alert(
            deepLinkUnavailableAlert?.title ?? "Item Unavailable",
            isPresented: Binding(
                get: { deepLinkUnavailableAlert != nil },
                set: { if !$0 { deepLinkUnavailableAlert = nil } }
            )
        ) {
            Button("OK", role: .cancel) {
                deepLinkUnavailableAlert = nil
            }
        } message: {
            Text(deepLinkUnavailableAlert?.message ?? "")
        }
    }

    private func handleIncomingDeepLink(_ identifierOrURL: String, fromSystemShortcut: Bool = false) {
        store.flushPendingDrafts()
        let isSystemShortcutRoute = fromSystemShortcut ||
            identifierOrURL.hasPrefix("niku://search") ||
            identifierOrURL.hasPrefix("niku://new-task")
        if store.hasActiveLockDownOrQuiz && !isSystemShortcutRoute {
            deepLinkUnavailableAlert = ("Assessment Active", SystemActionEngine.lockDownBlockedMessage)
            return
        }
        let resolution = isSystemShortcutRoute
            ? store.resolveSystemShortcutDeepLink(identifierOrURL)
            : store.resolveDeepLink(identifierOrURL)

        if case .unavailable(let title, let message) = resolution {
            deepLinkUnavailableAlert = (title, message)
            return
        }

        if store.searchSession.isActive {
            searchPath = NavigationPath()
            store.closeSearch()
        }
        switch resolution {
        case .tab(let tab):
            selectedTab = tab
            switch tab {
            case .home: homePath = NavigationPath()
            case .courses: coursesPath = NavigationPath()
            case .planner: plannerPath = NavigationPath()
            case .updates: updatesPath = NavigationPath()
            case .settings: settingsPath = NavigationPath()
            }
        case .route(let tab, let route):
            selectedTab = tab
            switch tab {
            case .home:
                homePath = NavigationPath()
                homePath.append(route)
            case .courses:
                coursesPath = NavigationPath()
                coursesPath.append(route)
            case .planner:
                plannerPath = NavigationPath()
                plannerPath.append(route)
            case .updates:
                updatesPath = NavigationPath()
                updatesPath.append(route)
            case .settings:
                settingsPath = NavigationPath()
                settingsPath.append(route)
            }
        case .search(let query):
            store.openSearch(from: selectedTab)
            if let query {
                store.updateSearchQuery(query)
            }
        case .newTask:
            selectedTab = .planner
            plannerPath = NavigationPath()
            store.pendingNewPersonalTaskSheet = true
        case .gatedPostFirst(let courseId, let topicId):
            selectedTab = .courses
            coursesPath = NavigationPath()
            coursesPath.append(AppRoute.discussionTopic(courseId: courseId, topicId: topicId))
        case .unavailable(let title, let message):
            deepLinkUnavailableAlert = (title, message)
        }
    }

    #if os(iOS)
    private func syncLockDownGuard() {
        if let active = viewerManager.stack.activeSession {
            store.hasActiveLockDownOrQuiz = active.resource.requiresLockDownBrowser || active.state.hasActiveQuizOrForm
        } else {
            store.hasActiveLockDownOrQuiz = false
        }
    }
    #endif

    #if os(iOS)
    private func restoreDiscussionDraft(_ draft: DiscussionDraftItem) {
        store.flushPendingDrafts()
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
    private var shouldShowMinimizedDock: Bool {
        !store.searchSession.isActive &&
        store.activeDiscussionThreadId == nil &&
        viewerManager.stack.activeSession == nil &&
        !viewerManager.stack.minimizedSessions.isEmpty
    }
    private var isIOS26_1OrLater: Bool {
        if #available(iOS 26.1, *) { return true }
        return false
    }
    #else
    private var viewerManagerOrNil: AnyObject? { nil }
    private var shouldShowMinimizedDock: Bool { false }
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
            case .discussionThreadHighlighted(let courseId, let topicId, let threadId, let highlightedPostId):
                DiscussionThreadView(
                    store: store,
                    courseId: courseId,
                    topicId: topicId,
                    threadId: threadId,
                    highlightedPostId: highlightedPostId
                )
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
            case .externalEvent(let eventId):
                SearchExternalEventDetailView(store: store, eventId: eventId)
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
            case .notificationsSettings:
                NotificationsSettingsView(store: store)
            case .dataAndStorage:
                DataStorageSettingsView(store: store)
            case .settingsDestination(let destination):
                SearchSettingsDestinationView(store: store, destination: destination)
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

    @ViewBuilder
    func applyTabBarMinimizeBehaviorNever() -> some View {
        if #available(iOS 26.0, *) {
            self.tabBarMinimizeBehavior(.never)
        } else {
            self
        }
    }

    @ViewBuilder
    func applyTabViewMinimizedDock(
        isEnabled: Bool,
        viewerManager: ViewerManager?,
        store: NikuStore,
        onRestoreDraft: @escaping (DiscussionDraftItem) -> Void
    ) -> some View {
        if #available(iOS 26.1, *), let viewerManager {
            self.tabViewBottomAccessory(isEnabled: isEnabled) {
                TelegramMinimizedViewerDock(
                    viewerManager: viewerManager,
                    store: store,
                    onRestoreDraft: onRestoreDraft
                )
            }
        } else {
            self
        }
    }
    #else
    func nikuRouteDestinations(store: NikuStore, viewerManager: AnyObject?) -> some View {
        modifier(NikuRouteDestinationsModifier(store: store, viewerManager: viewerManager))
    }

    func withMinimizedViewerBar(viewerManager: AnyObject?) -> some View {
        self
    }

    func applyTabBarMinimizeBehaviorNever() -> some View {
        self
    }

    func applyTabViewMinimizedDock(
        isEnabled: Bool,
        viewerManager: AnyObject?,
        store: NikuStore,
        onRestoreDraft: @escaping (DiscussionDraftItem) -> Void
    ) -> some View {
        self
    }
    #endif
}

#endif
