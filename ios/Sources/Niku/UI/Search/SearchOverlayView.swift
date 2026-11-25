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
    @State private var showingCoursesSheet: Bool = false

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

    private var allCourseIds: Set<String> {
        Set(store.snapshot.courses.map(\.id))
    }

    private var filter: SearchFilter {
        store.searchSession.filter
    }

    private var isBlankDefaultState: Bool {
        filter.query.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
        filter.isDefault(allCourseIds: allCourseIds)
    }

    public var body: some View {
        VStack(spacing: 0) {
            searchHeaderBar
            categoryChipsBar
            advancedFiltersBar

            if filter.selectedCourseIds.isEmpty {
                zeroCoursesBanner
            }

            Divider()

            resultsBody
        }
        .background(NikuTheme.groupedBackground)
        .navigationBarHidden(true)
        .sheet(isPresented: $showingCoursesSheet) {
            SearchCoursesFilterSheet(store: store)
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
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
            .padding(.horizontal, 12)
            .padding(.vertical, 9)
            .frame(minHeight: 44)
            .background(NikuTheme.cardBackground)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .strokeBorder(Color.primary.opacity(0.08), lineWidth: 0.5)
            )

            Button {
                isSearchFieldFocused = false
                searchPath = NavigationPath()
                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                    store.closeSearch()
                }
            } label: {
                Image(systemName: "xmark")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                    .frame(width: 36, height: 36)
                    .background(NikuTheme.subtleFill)
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Close Search")
        }
        .padding(.horizontal, 16)
        .padding(.top, 10)
        .padding(.bottom, 8)
    }

    // MARK: - 7 Canonical Category Chips

    private var categoryChipsBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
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
                        .padding(.horizontal, 11)
                        .padding(.vertical, 7)
                        .background(isSelected ? NikuTheme.accentBlue : NikuTheme.cardBackground)
                        .foregroundStyle(isSelected ? Color.white : Color.primary)
                        .clipShape(Capsule())
                        .overlay(
                            Capsule()
                                .strokeBorder(isSelected ? Color.clear : Color.primary.opacity(0.08), lineWidth: 0.5)
                        )
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 4)
        }
    }

    // MARK: - Courses / Term / Completion Filters

    private var coursesFilterLabel: String {
        let count = filter.selectedCourseIds.count
        let total = allCourseIds.count
        if count == 0 {
            return "0 courses"
        } else if count == total {
            return "All Courses"
        } else {
            return "\(count) \(count == 1 ? "course" : "courses")"
        }
    }

    private var advancedFiltersBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                Button {
                    showingCoursesSheet = true
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: "line.3.horizontal.decrease.circle")
                            .font(.caption2)
                        Text(coursesFilterLabel)
                            .font(.caption.weight(.medium))
                        Image(systemName: "chevron.down")
                            .font(.system(size: 9, weight: .bold))
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(filter.selectedCourseIds.isEmpty ? CourseColorToken.amber.softBackgroundColor : NikuTheme.subtleFill)
                    .foregroundStyle(filter.selectedCourseIds.isEmpty ? CourseColorToken.amber.textColor : Color.primary)
                    .clipShape(Capsule())
                }
                .buttonStyle(.plain)

                Menu {
                    ForEach(SearchTermFilter.allCases) { termOpt in
                        Button {
                            store.updateSearchFilter { $0.termFilter = termOpt }
                        } label: {
                            HStack {
                                Text(termOpt.displayName)
                                if filter.termFilter == termOpt {
                                    Image(systemName: "checkmark")
                                }
                            }
                        }
                    }
                } label: {
                    HStack(spacing: 4) {
                        Text(filter.termFilter.displayName)
                            .font(.caption.weight(.medium))
                        Image(systemName: "chevron.down")
                            .font(.system(size: 9, weight: .bold))
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(filter.termFilter == .all ? NikuTheme.subtleFill : NikuTheme.accentBlue.opacity(0.14))
                    .foregroundStyle(filter.termFilter == .all ? Color.primary : NikuTheme.accentBlue)
                    .clipShape(Capsule())
                }

                Menu {
                    ForEach(SearchCompletionFilter.allCases) { compOpt in
                        Button {
                            store.updateSearchFilter { $0.completionFilter = compOpt }
                        } label: {
                            HStack {
                                Text(compOpt.displayName)
                                if filter.completionFilter == compOpt {
                                    Image(systemName: "checkmark")
                                }
                            }
                        }
                    }
                } label: {
                    HStack(spacing: 4) {
                        Text(filter.completionFilter == .all ? "Status: All" : filter.completionFilter.displayName)
                            .font(.caption.weight(.medium))
                        Image(systemName: "chevron.down")
                            .font(.system(size: 9, weight: .bold))
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(filter.completionFilter == .all ? NikuTheme.subtleFill : NikuTheme.accentBlue.opacity(0.14))
                    .foregroundStyle(filter.completionFilter == .all ? Color.primary : NikuTheme.accentBlue)
                    .clipShape(Capsule())
                }

                if !filter.isDefault(allCourseIds: allCourseIds) {
                    Button {
                        store.resetSearchFilters()
                    } label: {
                        Label("Reset Filters", systemImage: "arrow.counterclockwise")
                            .font(.caption.weight(.semibold))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(NikuTheme.subtleFill)
                            .foregroundStyle(NikuTheme.accentBlue)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 6)
        }
    }

    private var zeroCoursesBanner: some View {
        HStack(spacing: 10) {
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(CourseColorToken.amber.textColor)
            Text("0 courses selected")
                .font(.caption.weight(.semibold))
                .foregroundStyle(.primary)
            Spacer()
            Button("Select All") {
                store.updateSearchFilter { $0.selectedCourseIds = allCourseIds }
            }
            .font(.caption.weight(.bold))
            .foregroundStyle(NikuTheme.accentBlue)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 8)
        .background(CourseColorToken.amber.softBackgroundColor)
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

    private var recentHistoryView: some View {
        let recentQueries = store.persistedState.recentSearches
        let recentlyOpened = store.sanitizedRecentlyOpenedItems()

        return ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                if recentQueries.isEmpty && recentlyOpened.isEmpty {
                    VStack(spacing: 10) {
                        Image(systemName: "magnifyingglass")
                            .font(.largeTitle)
                            .foregroundStyle(.secondary)
                        Text("Search Across Niku")
                            .font(.headline)
                        Text("Search courses, assignments, cached PDFs, announcements, discussions, and settings. Try natural-language queries like \"overdue\" or \"unfinished cs4120\".")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.top, 48)
                    .padding(.horizontal, 24)
                } else {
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
            }
            .padding(16)
        }
    }

    private var emptyResultsView: some View {
        VStack(spacing: 12) {
            Spacer()
            Image(systemName: "doc.text.magnifyingglass")
                .font(.largeTitle)
                .foregroundStyle(.secondary)
            Text(filter.selectedCourseIds.isEmpty ? "0 courses selected" : "No Matching Results")
                .font(.headline)
            Text(filter.selectedCourseIds.isEmpty
                 ? "Select one or more courses to view course-scoped search results."
                 : "Try adjusting your search terms or clearing active category and status filters.")
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 28)

            if filter.selectedCourseIds.isEmpty {
                Button("Select All Courses") {
                    store.updateSearchFilter { $0.selectedCourseIds = allCourseIds }
                }
                .buttonStyle(.borderedProminent)
            } else if !filter.isDefault(allCourseIds: allCourseIds) {
                Button("Reset Filters") {
                    store.resetSearchFilters()
                }
                .buttonStyle(.borderedProminent)
            }
            Spacer()
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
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

/// Multi-select Courses Popover/Sheet grouped into Current and Archived terms, with Select All & Clear All.
public struct SearchCoursesFilterSheet: View {
    public let store: NikuStore
    @Environment(\.dismiss) private var dismiss

    public init(store: NikuStore) {
        self.store = store
    }

    private var allCourseIds: Set<String> {
        Set(store.snapshot.courses.map(\.id))
    }

    public var body: some View {
        let currentTerms = store.terms.filter(\.isCurrent)
        let archivedTerms = store.terms.filter { !$0.isCurrent }

        NavigationStack {
            List {
                Section {
                    HStack {
                        Button("Select All") {
                            store.updateSearchFilter { $0.selectedCourseIds = allCourseIds }
                        }
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(NikuTheme.accentBlue)

                        Spacer()

                        Button("Clear All") {
                            store.updateSearchFilter { $0.selectedCourseIds = [] }
                        }
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.red)
                    }
                    .buttonStyle(.plain)
                }

                if !currentTerms.isEmpty {
                    let currentCourses = currentTerms.flatMap { store.courses(forTermId: $0.id) }
                    Section("Current Term") {
                        courseRows(currentCourses)
                    }
                }

                if !archivedTerms.isEmpty {
                    let archivedCourses = archivedTerms.flatMap { store.courses(forTermId: $0.id) }
                    Section("Archived Terms") {
                        courseRows(archivedCourses)
                    }
                }
            }
            .navigationTitle("Filter Courses")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }

    @ViewBuilder
    private func courseRows(_ courses: [Course]) -> some View {
        ForEach(courses) { course in
            let selected = store.searchSession.filter.selectedCourseIds.contains(course.id)
            let color = store.courseColor(for: course.id)
            Button {
                store.updateSearchFilter { filter in
                    if filter.selectedCourseIds.contains(course.id) {
                        filter.selectedCourseIds.remove(course.id)
                    } else {
                        filter.selectedCourseIds.insert(course.id)
                    }
                }
            } label: {
                HStack(spacing: 10) {
                    Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                        .foregroundStyle(selected ? color.textColor : Color.secondary)
                    CourseColorDot(color: color.color, size: 9)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(course.code)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.primary)
                        Text(course.title)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
    }
}
#endif
