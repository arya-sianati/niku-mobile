#if canImport(SwiftUI)
import SwiftUI

/// Full-screen Universal Search overlay hosted above `TabView` in `MainTabView`
/// with its own `searchPath` so Back returns 1 step cleanly with query, filters, results, and scroll restored.
public struct SearchOverlayView: View {
    public let store: NikuStore
    @Binding public var searchPath: NavigationPath
    #if os(iOS)
    public let viewerManager: ViewerManager?
    #else
    public let viewerManager: AnyObject?
    #endif

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @FocusState private var isSearchFieldFocused: Bool

    #if os(iOS)
    public init(store: NikuStore, searchPath: Binding<NavigationPath>, viewerManager: ViewerManager?) {
        self.store = store
        self._searchPath = searchPath
        self.viewerManager = viewerManager
    }
    #else
    public init(store: NikuStore, searchPath: Binding<NavigationPath>, viewerManager: AnyObject?) {
        self.store = store
        self._searchPath = searchPath
        self.viewerManager = viewerManager
    }
    #endif

    private var filter: SearchFilter {
        store.searchSession.filter
    }

    private var isBlankDefaultState: Bool {
        filter.query.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
        filter.category == .all
    }

    public var body: some View {
        VStack(spacing: 0) {
            searchHeaderBar
            resultsBody
        }
        .background(NikuTheme.groupedBackground)
        .navigationBarHidden(true)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            bottomCategoryStrip
        }
        .onAppear {
            if filter.query.isEmpty {
                isSearchFieldFocused = true
            }
            store.performSearch()
        }
    }

    // MARK: - Top Search Bar

    private var searchHeaderBar: some View {
        NikuGlassContainer(spacing: 10) {
            HStack(spacing: 10) {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(.secondary)

                    TextField(
                        "Search courses, tasks, PDFs, discussions…",
                        text: Binding(
                            get: { store.searchSession.filter.query },
                            set: { store.updateSearchQuery($0) }
                        )
                    )
                    .textFieldStyle(.plain)
                    #if os(iOS)
                    .textInputAutocapitalization(.never)
                    #endif
                    .autocorrectionDisabled()
                    .submitLabel(.search)
                    .focused($isSearchFieldFocused)
                    .onSubmit {
                        store.recordRecentSearch(store.searchSession.filter.query)
                    }

                    if !store.searchSession.filter.query.isEmpty {
                        Button {
                            store.updateSearchQuery("")
                            store.searchSession.scrollAnchorId = nil
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("Clear search text")
                    }
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .frame(minHeight: 44)
                .nikuGlassCapsule(interactive: true)

                closeSearchButton
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 8)
        .padding(.bottom, 8)
    }

    @ViewBuilder
    private var closeSearchButton: some View {
        #if os(iOS)
        if #available(iOS 26.0, *) {
            Button {
                dismissSearch()
            } label: {
                Image(systemName: "xmark")
                    .font(.subheadline.weight(.semibold))
                    .frame(width: 28, height: 28)
            }
            .buttonStyle(.glass)
            .clipShape(Circle())
            .accessibilityLabel("Close Search")
        } else {
            Button {
                dismissSearch()
            } label: {
                Image(systemName: "xmark")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                    .frame(width: 40, height: 40)
                    .background(.regularMaterial, in: Circle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Close Search")
        }
        #else
        Button {
            dismissSearch()
        } label: {
            Image(systemName: "xmark")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.primary)
                .frame(width: 36, height: 36)
                .background(NikuTheme.subtleFill, in: Circle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Close Search")
        #endif
    }

    private func dismissSearch() {
        isSearchFieldFocused = false
        searchPath = NavigationPath()
        withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
            store.closeSearch()
        }
    }

    // MARK: - Bottom Keyboard-Aware 7-Category Strip

    private var bottomCategoryStrip: some View {
        NikuGlassContainer(spacing: 6) {
            ScrollViewReader { proxy in
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(SearchCategory.allCases) { category in
                            let isSelected = filter.category == category
                            Button {
                                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                    store.updateSearchFilter { $0.category = category }
                                }
                            } label: {
                                HStack(spacing: 5) {
                                    Image(systemName: category.systemImage)
                                        .font(.caption2.weight(.semibold))
                                    Text(category.displayName)
                                        .font(.caption.weight(.semibold))
                                }
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .foregroundStyle(isSelected ? Color.white : Color.primary)
                                .background {
                                    if isSelected {
                                        Capsule().fill(NikuTheme.accentBlue)
                                    }
                                }
                                .contentShape(Capsule())
                            }
                            .buttonStyle(.plain)
                            .id(category)
                        }
                    }
                    .padding(4)
                }
                .nikuGlassCapsule(interactive: true)
                .onChange(of: filter.category) { _, newCategory in
                    withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                        proxy.scrollTo(newCategory, anchor: .center)
                    }
                }
                .onAppear {
                    proxy.scrollTo(filter.category, anchor: .center)
                }
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
    }

    // MARK: - Results & Empty / History States

    @ViewBuilder
    private var resultsBody: some View {
        if isBlankDefaultState {
            recentHistoryView
        } else if store.searchSession.results.isEmpty {
            emptyResultsView
        } else {
            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(spacing: 10) {
                        ForEach(store.searchSession.results) { result in
                            SearchResultRow(result: result) {
                                handleResultTap(result)
                            }
                            .id(result.id)
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                }
                .onAppear {
                    if let anchor = store.searchSession.scrollAnchorId {
                        DispatchQueue.main.async {
                            proxy.scrollTo(anchor, anchor: .center)
                        }
                    }
                }
            }
            #if os(iOS)
            .scrollDismissesKeyboard(.interactively)
            #endif
        }
    }

    @ViewBuilder
    private var recentHistoryView: some View {
        let recentQueries = store.persistedState.recentSearches
        let recentlyOpened = store.sanitizedRecentlyOpenedItems()

        if recentQueries.isEmpty && recentlyOpened.isEmpty {
            ContentUnavailableView(
                "Search Across Niku",
                systemImage: "magnifyingglass",
                description: Text("Search courses, assignments, cached PDFs, announcements, discussions, and settings.")
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    HStack {
                        Text("Search History")
                            .font(.headline)
                        Spacer()
                        Button("Clear History") {
                            store.clearSearchHistory()
                        }
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(.red)
                    }

                    if !recentQueries.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Recent Searches")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.secondary)

                            ForEach(recentQueries) { entry in
                                Button {
                                    store.updateSearchQuery(entry.query)
                                } label: {
                                    HStack(spacing: 10) {
                                        Image(systemName: "clock.arrow.circlepath")
                                            .font(.subheadline)
                                            .foregroundStyle(.secondary)
                                        Text(entry.query)
                                            .font(.subheadline)
                                            .foregroundStyle(.primary)
                                        Spacer()
                                        Image(systemName: "arrow.up.left")
                                            .font(.caption2)
                                            .foregroundStyle(.tertiary)
                                    }
                                    .padding(.vertical, 8)
                                    .padding(.horizontal, 12)
                                    .nikuCard(padding: 0)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    if !recentlyOpened.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Recently Opened")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.secondary)

                            ForEach(recentlyOpened) { item in
                                Button {
                                    handleRecentlyOpenedTap(item)
                                } label: {
                                    HStack(spacing: 10) {
                                        Image(systemName: item.systemImage)
                                            .font(.subheadline)
                                            .foregroundStyle(NikuTheme.accentBlue)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(item.title)
                                                .font(.subheadline.weight(.medium))
                                                .foregroundStyle(.primary)
                                                .lineLimit(1)
                                            Text(item.subtitle)
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                                .lineLimit(1)
                                        }
                                        Spacer()
                                        Image(systemName: "chevron.right")
                                            .font(.caption2)
                                            .foregroundStyle(.tertiary)
                                    }
                                    .padding(.vertical, 8)
                                    .padding(.horizontal, 12)
                                    .nikuCard(padding: 0)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
                .padding(16)
            }
            #if os(iOS)
            .scrollDismissesKeyboard(.interactively)
            #endif
        }
    }

    @ViewBuilder
    private var emptyResultsView: some View {
        let trimmedQuery = filter.query.trimmingCharacters(in: .whitespacesAndNewlines)
        if !trimmedQuery.isEmpty {
            ContentUnavailableView.search(text: trimmedQuery)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ContentUnavailableView {
                Label("No Results in \(filter.category.displayName)", systemImage: filter.category.systemImage)
            } description: {
                Text("Try another category or enter a search term.")
            } actions: {
                if filter.category != .all {
                    Button("Show All Categories") {
                        withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                            store.updateSearchFilter { $0.category = .all }
                        }
                    }
                    .buttonStyle(.borderedProminent)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    // MARK: - Navigation Handling

    private func handleResultTap(_ result: SearchResult) {
        isSearchFieldFocused = false
        store.searchSession.scrollAnchorId = result.id
        if !filter.query.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            store.recordRecentSearch(filter.query)
        }
        store.recordRecentlyOpened(from: result)

        guard let target = result.navigationTarget else { return }
        switch target {
        case .route(let route):
            searchPath.append(route)

        case .pdfViewer(let contentItemId, let courseId, let pageIndex, let searchQuery):
            #if os(iOS)
            if let item = store.contentItem(id: contentItemId) {
                viewerManager?.openContentItem(
                    item,
                    course: store.course(id: courseId),
                    color: store.courseColor(for: courseId),
                    initialPdfPageIndex: pageIndex,
                    initialPdfSearchQuery: searchQuery
                )
            } else {
                searchPath.append(AppRoute.contentPreview(courseId: courseId, contentId: contentItemId))
            }
            #else
            searchPath.append(AppRoute.contentPreview(courseId: courseId, contentId: contentItemId))
            #endif

        case .announcementAttachmentViewer(let courseId, let announcementId, let attachmentId):
            #if os(iOS)
            if let ann = store.announcement(id: announcementId),
               let att = ann.attachments.first(where: { $0.id == attachmentId }) {
                viewerManager?.openAnnouncementAttachment(
                    att,
                    course: store.course(id: courseId),
                    color: store.courseColor(for: courseId)
                )
            } else {
                searchPath.append(AppRoute.announcementDetail(courseId: courseId, announcementId: announcementId))
            }
            #else
            searchPath.append(AppRoute.announcementDetail(courseId: courseId, announcementId: announcementId))
            #endif

        case .referenceAttachmentViewer(let courseId, let activityId, let attachmentId):
            #if os(iOS)
            if let act = store.activity(id: activityId),
               let att = act.referenceAttachments.first(where: { $0.id == attachmentId }) {
                viewerManager?.openAttachment(
                    att,
                    course: store.course(id: courseId),
                    color: store.courseColor(for: courseId)
                )
            } else {
                searchPath.append(AppRoute.taskDetail(taskId: activityId))
            }
            #else
            searchPath.append(AppRoute.taskDetail(taskId: activityId))
            #endif

        case .notificationTarget(_, let notificationId, let notifTarget):
            store.markNotificationRead(id: notificationId)
            switch notifTarget {
            case .courseOverview(let cId):
                searchPath.append(AppRoute.course(courseId: cId, initialCategory: .overview))
            case .courseGrades(let cId, _):
                searchPath.append(AppRoute.course(courseId: cId, initialCategory: .grades))
            case .activity(_, let actId):
                searchPath.append(store.routeForActivity(taskId: actId))
            case .announcement(let cId, let annId):
                searchPath.append(AppRoute.announcementDetail(courseId: cId, announcementId: annId))
            case .discussion(let cId, let topicId, let threadId):
                let topic = store.discussionTopic(id: topicId)
                let gated = (topic?.requiresPostFirst ?? false) && !store.hasUserPosted(inTopic: topicId)
                if let threadId, !gated {
                    searchPath.append(AppRoute.discussionThread(courseId: cId, topicId: topicId, threadId: threadId))
                } else {
                    searchPath.append(AppRoute.discussionTopic(courseId: cId, topicId: topicId))
                }
            case .contentItem(let cId, let contentId):
                searchPath.append(AppRoute.contentPreview(courseId: cId, contentId: contentId))
            }
        }
    }

    private func handleRecentlyOpenedTap(_ entry: RecentlyOpenedEntry) {
        isSearchFieldFocused = false
        switch entry.entityKind {
        case .course:
            searchPath.append(AppRoute.course(courseId: entry.canonicalId, initialCategory: .overview))
        case .activity, .personalTask:
            searchPath.append(store.routeForActivity(taskId: entry.canonicalId))
        case .externalEvent:
            searchPath.append(AppRoute.externalEvent(eventId: entry.canonicalId))
        case .contentItem, .pdfContent:
            if let courseId = entry.courseId {
                searchPath.append(AppRoute.contentPreview(courseId: courseId, contentId: entry.canonicalId))
            }
        case .contentModule:
            if let courseId = entry.courseId {
                searchPath.append(AppRoute.courseModule(courseId: courseId, moduleId: entry.canonicalId))
            }
        case .announcement:
            if let courseId = entry.courseId {
                searchPath.append(AppRoute.announcementDetail(courseId: courseId, announcementId: entry.canonicalId))
            }
        case .discussionTopic, .discussionThread, .discussionPost:
            if let courseId = entry.courseId {
                let topicId = entry.topicId ?? entry.canonicalId
                searchPath.append(AppRoute.discussionTopic(courseId: courseId, topicId: topicId))
            }
        case .gradeItem:
            if let courseId = entry.courseId {
                searchPath.append(AppRoute.course(courseId: courseId, initialCategory: .grades))
            }
        case .courseMoreTool:
            let parts = entry.canonicalId.split(separator: ":").map(String.init)
            if parts.count == 2, let tool = CourseMoreToolKind(rawValue: parts[1]) {
                searchPath.append(AppRoute.courseMoreTool(courseId: parts[0], tool: tool))
            }
        case .settingsAction:
            if let dest = SettingsDestination(rawValue: entry.canonicalId) {
                searchPath.append(AppRoute.settingsDestination(dest))
            }
        case .attachment, .notification:
            if let courseId = entry.courseId {
                searchPath.append(AppRoute.course(courseId: courseId, initialCategory: .overview))
            }
        }
    }
}
#endif
