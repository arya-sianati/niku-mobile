import Foundation
import Observation
#if canImport(UIKit)
import UIKit
#endif

@MainActor
@Observable
public final class NikuStore {
    public private(set) var snapshot: AcademicSnapshot
    public private(set) var persistedState: NikuPersistedState

    public let persistenceCoordinator: PersistenceCoordinator
    private var writeSequenceNumber: UInt64 = 0
    private var debouncedDraftTask: Task<Void, Never>? = nil
    #if canImport(UIKit)
    private var backgroundObserver: (any NSObjectProtocol)? = nil
    private var significantTimeChangeObserver: (any NSObjectProtocol)? = nil
    #endif

    /// In-session only: persists across tabs during a session, RESETS to Today on fresh launch.
    public var calendarSelectedDate: Date {
        didSet {
            cachedCalendarWeekDays.removeAll()
        }
    }
    /// In-session only: week offset around `referenceDate`.
    public var calendarWeekOffset: Int = 0
    /// In-session only: persists across tabs during a session, RESETS to `.unread` on fresh launch.
    public var updatesFilter: UpdatesFilter = .unread

    /// In-session only: tracks active discussion thread to hide main tabs & avoid keyboard conflict.
    public var activeDiscussionThreadId: String? = nil

    /// Universal search engine (pure Foundation) & in-session search overlay state (resets on cold launch).
    public let searchEngine: SearchEngine
    public var searchSession: SearchSessionState = SearchSessionState()
    public private(set) var searchRevision: UInt64 = 0
    @ObservationIgnored
    private var hasSeededDemoPdfsThisLaunch: Bool = false

    /// v0.2.4 Siri & System Shortcuts engine + sheet/launch coordination state.
    public let systemActionEngine = SystemActionEngine()
    public var pendingNewPersonalTaskSheet: Bool = false
    public var pendingSystemShortcutURL: String? = nil
    public var hasActiveLockDownOrQuiz: Bool = false
    @ObservationIgnored
    public var onSyncSystemShortcuts: ((Bool) -> Void)? = nil

    /// Stale-while-revalidate freshness window (default: 90 seconds, configurable 60-120s).
    public var freshnessWindow: TimeInterval = 90
    public private(set) var lastSyncTimestamp: Date? = Date()
    public var isSynchronizing: Bool = false

    /// In-memory preservation of selected submission files across view navigation.
    public var pendingSubmissionFiles: [String: [SelectedSubmissionFile]] = [:]

    /// Active reference timestamp (defaults to current time in app; injectable in tests).
    public var referenceDate: Date {
        didSet {
            invalidateTaskDataCaches()
        }
    }
    public private(set) var diskCacheBytes: Int64 = 0
    public private(set) var storageBreakdown: StorageBreakdown = .empty
    public private(set) var courseStorageUsages: [CourseStorageUsage] = []
    public private(set) var effectiveMaxCacheBytes: Int64 = 5 * 1_024 * 1_024 * 1_024
    public private(set) var lastClearResult: ClearCacheResult? = nil

    // MARK: - Algorithmic Optimization & Query Memoization (Phase 2B.2.3)
    public private(set) var taskDataVersion: UInt64 = 0

    @ObservationIgnored
    private var cachedAllPlannerTasksNormal: [PlannerTaskItem]? = nil
    @ObservationIgnored
    private var cachedAllPlannerTasksArchived: [PlannerTaskItem]? = nil
    @ObservationIgnored
    private var cachedAllPlannerTasksVersion: UInt64 = 0

    @ObservationIgnored
    private var cachedPrioritizedUpcomingTasks: [PlannerTaskItem]? = nil
    @ObservationIgnored
    private var cachedPrioritizedUpcomingTasksVersion: UInt64 = 0
    @ObservationIgnored
    private var cachedPrioritizedUpcomingTasksRefDate: Date? = nil

    @ObservationIgnored
    private var cachedHomeSummaryCounts: (overdue: Int, dueToday: Int, completedToday: Int)? = nil
    @ObservationIgnored
    private var cachedHomeSummaryCountsVersion: UInt64 = 0
    @ObservationIgnored
    private var cachedHomeSummaryCountsRefDate: Date? = nil

    @ObservationIgnored
    private var cachedToDoSections: [PlannerTaskSection]? = nil
    @ObservationIgnored
    private var cachedToDoSectionsVersion: UInt64 = 0
    @ObservationIgnored
    private var cachedToDoSectionsGrouping: ToDoGrouping? = nil
    @ObservationIgnored
    private var cachedToDoSectionsShowCompleted: Bool? = nil
    @ObservationIgnored
    private var cachedToDoSectionsRefDate: Date? = nil

    @ObservationIgnored
    private var cachedCalendarWeekDays: [Int: [CalendarDayInfo]] = [:]
    @ObservationIgnored
    private var cachedCalendarWeekDaysVersion: UInt64 = 0
    @ObservationIgnored
    private var cachedCalendarWeekDaysSelectedDate: Date? = nil
    @ObservationIgnored
    private var cachedCalendarWeekDaysRefDate: Date? = nil

    public func invalidateTaskDataCaches() {
        taskDataVersion &+= 1
        cachedAllPlannerTasksNormal = nil
        cachedAllPlannerTasksArchived = nil
        cachedPrioritizedUpcomingTasks = nil
        cachedHomeSummaryCounts = nil
        cachedToDoSections = nil
        cachedCalendarWeekDays.removeAll()
    }

    private let dataProvider: any AcademicDataProvider
    private let persistence: any PersistenceBackend
    private let spotlightSyncCoordinator: SpotlightSyncCoordinator?
    private let widgetSnapshotStore: any WidgetSnapshotStoring
    private var notificationClient: (any NotificationCenterClient)?
    private var reconcileGeneration: UInt64 = 0
    public let hapticService: HapticService
    public private(set) var lastPlannedNotifications: [PlannedNotificationRequest] = []
    public private(set) var latestWidgetSnapshot: WidgetSnapshot?
    public let diskCacheDirectoryURL: URL
    public let resourceCacheManager: ResourceCacheManager
    public var calendar: Calendar

    public init(
        dataProvider: any AcademicDataProvider = DemoAcademicRepository(),
        persistence: any PersistenceBackend = ApplicationSupportPersistenceBackend(),
        diskCacheDirectoryURL: URL = DiskCacheManager.defaultViewerCacheDirectoryURL(),
        resourceCacheDirectoryURL: URL? = nil,
        resourceTransport: (any ResourceTransport)? = nil,
        networkMonitor: (any NetworkMonitor)? = nil,
        diskSpaceProvider: (any DiskSpaceProvider)? = nil,
        referenceDate: Date = Date(),
        calendar: Calendar = .current,
        preloadedSnapshot: AcademicSnapshot? = nil,
        spotlightSyncCoordinator: SpotlightSyncCoordinator? = nil,
        notificationClient: (any NotificationCenterClient)? = nil,
        hapticDriver: (any HapticFeedbackDriver)? = nil,
        widgetSnapshotStore: (any WidgetSnapshotStoring)? = nil
    ) {
        self.dataProvider = dataProvider
        self.persistence = persistence
        #if canImport(CoreSpotlight) && os(iOS)
        self.spotlightSyncCoordinator = spotlightSyncCoordinator ?? SpotlightIndexer.sharedCoordinator
        #else
        self.spotlightSyncCoordinator = spotlightSyncCoordinator
        #endif
        if let widgetSnapshotStore {
            self.widgetSnapshotStore = widgetSnapshotStore
        } else if persistence is InMemoryPersistenceBackend {
            self.widgetSnapshotStore = InMemoryWidgetSnapshotStore()
        } else {
            self.widgetSnapshotStore = WidgetSnapshotStore()
        }
        self.notificationClient = notificationClient
        var isHapticsEnabled: () -> Bool = { true }
        self.hapticService = HapticService(driver: hapticDriver, isEnabledProvider: { isHapticsEnabled() })
        self.persistenceCoordinator = PersistenceCoordinator(persistence: persistence)
        self.diskCacheDirectoryURL = diskCacheDirectoryURL
        self.referenceDate = referenceDate
        self.calendar = calendar
        let pdfIndexURL = (persistence is InMemoryPersistenceBackend) ? nil : PdfTextIndex.defaultIndexFileURL()
        self.searchEngine = SearchEngine(pdfIndex: PdfTextIndex(storageFileURL: pdfIndexURL))

        let resolvedResourceCacheURL: URL
        if let resourceCacheDirectoryURL {
            resolvedResourceCacheURL = resourceCacheDirectoryURL
        } else if persistence is InMemoryPersistenceBackend {
            resolvedResourceCacheURL = FileManager.default.temporaryDirectory
                .appendingPathComponent("NikuResourceCache-\(UUID().uuidString)", isDirectory: true)
        } else {
            resolvedResourceCacheURL = ResourceCacheManager.defaultCacheRootURL()
        }
        let resolvedMonitor: any NetworkMonitor
        if let networkMonitor {
            resolvedMonitor = networkMonitor
        } else {
            #if canImport(Network) && os(iOS)
            resolvedMonitor = AppleNetworkMonitor()
            #else
            resolvedMonitor = StaticNetworkMonitor(initialStatus: .wifi)
            #endif
        }
        #if os(iOS)
        let resolvedTransport = resourceTransport ?? URLSessionResourceTransport()
        #else
        let resolvedTransport = resourceTransport ?? OfflineFallbackResourceTransport()
        #endif
        let resolvedDiskSpace = diskSpaceProvider ?? SystemDiskSpaceProvider()
        self.resourceCacheManager = ResourceCacheManager(
            cacheRootURL: resolvedResourceCacheURL,
            settings: .default,
            transport: resolvedTransport,
            networkMonitor: resolvedMonitor,
            diskSpaceProvider: resolvedDiskSpace
        )

        // Fresh-launch reset rules:
        // 1. Calendar selected date ALWAYS resets to Today on fresh launch.
        self.calendarSelectedDate = calendar.startOfDay(for: referenceDate)
        // 2. Updates filter ALWAYS resets to `.unread` on fresh launch.
        self.updatesFilter = .unread

        if let preloadedSnapshot {
            self.snapshot = preloadedSnapshot
        } else if let demoRepo = dataProvider as? DemoAcademicRepository {
            self.snapshot = demoRepo.buildSnapshot(referenceDate: referenceDate)
        } else {
            self.snapshot = DemoAcademicRepository(
                institutionConfig: dataProvider.institutionConfig,
                calendar: calendar
            ).buildSnapshot(referenceDate: referenceDate)
        }

        if let data = persistence.loadData(forKey: StateSerializer.stateKey),
           let decoded = try? StateSerializer.decode(data) {
            self.persistedState = decoded
        } else {
            self.persistedState = NikuPersistedState()
        }

        var needsPersist = false
        if !self.persistedState.hasSeededInitialNotifications {
            let defaultReadIds = Set(self.snapshot.notifications.filter(\.defaultRead).map(\.id))
            self.persistedState.readNotificationIds.formUnion(defaultReadIds)
            self.persistedState.hasSeededInitialNotifications = true
            needsPersist = true
        }
        if !self.persistedState.hasSeededDeliveredUpdates {
            let historicalUpdateIds = Set(self.snapshot.notifications.map(\.id))
            self.persistedState.deliveredUpdateIds.formUnion(historicalUpdateIds)
            self.persistedState.hasSeededDeliveredUpdates = true
            needsPersist = true
        }
        if !self.persistedState.hasSeededInitialContent {
            let defaultCompletedContent = Set(self.snapshot.contentItems.filter(\.defaultCompleted).map(\.id))
            self.persistedState.completedContentIds.formUnion(defaultCompletedContent)
            self.persistedState.hasSeededInitialContent = true
            needsPersist = true
        }
        if !self.persistedState.hasSeededInitialChecklists {
            let defaultChecklistIds = Set(
                self.snapshot.moreDataByCourseId.values
                    .flatMap(\.checklistItems)
                    .filter(\.defaultChecked)
                    .map(\.id)
            )
            self.persistedState.completedChecklistItemIds.formUnion(defaultChecklistIds)
            self.persistedState.hasSeededInitialChecklists = true
            needsPersist = true
        }
        if needsPersist {
            persist()
        }
        isHapticsEnabled = { [weak self] in
            self?.persistedState.hapticsEnabled ?? true
        }
        self.lastPlannedNotifications = computePlannedNotifications(now: referenceDate)
        self.syncWidgetSnapshot(reloadTimelines: false)
        self.diskCacheBytes = DiskCacheManager.directorySizeBytes(at: diskCacheDirectoryURL)

        let capturedSettings = self.persistedState.dataStorageSettings
        let cacheManager = self.resourceCacheManager
        Task { [weak self] in
            await cacheManager.setCallbacks(
                onPdfInvalidated: { [weak self] contentItemId in
                    Task { @MainActor [weak self] in
                        self?.searchEngine.pdfIndex.removeEntry(contentItemId: contentItemId)
                        if self?.searchSession.isActive == true {
                            self?.performSearch()
                        }
                    }
                },
                onCacheChanged: { [weak self] in
                    Task { @MainActor [weak self] in
                        await self?.refreshStorageMetrics()
                    }
                }
            )
            await cacheManager.updateSettings(capturedSettings)
            await cacheManager.startNetworkObservation()
            await self?.refreshStorageMetrics()
        }
        self.calendarSelectedDate = self.clampedCalendarDate(self.calendarSelectedDate, inWeekOffset: 0)
        self.searchSession = SearchSessionState(
            isActive: false,
            originTab: .home,
            filter: SearchFilter(
                query: "",
                category: .all,
                selectedCourseIds: Set(self.snapshot.courses.map(\.id)),
                termFilter: .all,
                completionFilter: .all
            ),
            hasInitializedCourses: true,
            scrollAnchorId: nil,
            results: []
        )

        #if canImport(UIKit)
        self.backgroundObserver = NotificationCenter.default.addObserver(
            forName: UIApplication.didEnterBackgroundNotification,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            MainActor.assumeIsolated {
                self?.flushPendingDrafts()
            }
        }
        self.significantTimeChangeObserver = NotificationCenter.default.addObserver(
            forName: UIApplication.significantTimeChangeNotification,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            MainActor.assumeIsolated {
                self?.handleSignificantTimeChange()
            }
        }
        #endif
    }

    public func refresh(at newReferenceDate: Date = Date()) async {
        self.referenceDate = newReferenceDate
        if let updated = try? await dataProvider.fetchSnapshot(referenceDate: newReferenceDate) {
            self.snapshot = updated
            searchRevision &+= 1
            if searchSession.isActive {
                performSearch()
            }
            syncSpotlightIndexIfEnabled()
            processNewAcademicUpdates(now: newReferenceDate)
            reconcileReminders(now: newReferenceDate)
            syncWidgetSnapshot()
        }
    }

    // MARK: - Course & Term Queries

    public var config: InstitutionConfig {
        snapshot.config
    }

    public var terms: [AcademicTerm] {
        snapshot.terms
    }

    public var currentTerm: AcademicTerm? {
        snapshot.terms.first(where: \.isCurrent) ?? snapshot.terms.first
    }

    public func courses(forTermId termId: String) -> [Course] {
        snapshot.courses
            .filter { $0.termId == termId }
            .sorted { lhs, rhs in
                let lhsFav = isCourseFavorite(lhs.id)
                let rhsFav = isCourseFavorite(rhs.id)
                if lhsFav != rhsFav { return lhsFav }
                return lhs.code < rhs.code
            }
    }

    public var currentTermCourses: [Course] {
        guard let term = currentTerm else { return [] }
        return courses(forTermId: term.id)
    }

    public func course(id: String) -> Course? {
        snapshot.courses.first { $0.id == id }
    }

    public func courseColor(for courseId: String) -> CourseColorToken {
        if let pref = persistedState.coursePreferences[courseId] {
            return pref.colorToken
        }
        return course(id: courseId)?.defaultColor ?? .cobalt
    }

    public func isCourseFavorite(_ courseId: String) -> Bool {
        if let pref = persistedState.coursePreferences[courseId] {
            return pref.isFavorite
        }
        return course(id: courseId)?.defaultFavorite ?? false
    }

    // MARK: - Announcements & Course Overview Queries

    public func announcements(forCourseId courseId: String) -> [Announcement] {
        snapshot.announcements
            .filter { $0.courseId == courseId }
            .map { announcement in
                var item = announcement
                if persistedState.readAnnouncementIds.contains(announcement.id) {
                    item.isRead = true
                }
                return item
            }
            .sorted { lhs, rhs in
                if lhs.isPinned != rhs.isPinned { return lhs.isPinned }
                return lhs.publishedAt > rhs.publishedAt
            }
    }

    public func announcement(id: String) -> Announcement? {
        guard let item = snapshot.announcements.first(where: { $0.id == id }) else { return nil }
        var result = item
        if persistedState.readAnnouncementIds.contains(item.id) {
            result.isRead = true
        }
        return result
    }

    public func markAnnouncementAsRead(id: String) {
        persistedState.readAnnouncementIds.insert(id)
        persist()
    }

    public func latestAnnouncement(forCourseId courseId: String) -> Announcement? {
        announcements(forCourseId: courseId).first
    }

    public func modules(forCourseId courseId: String) -> [ContentModule] {
        snapshot.modules
            .filter { $0.courseId == courseId }
            .sorted { $0.sortOrder < $1.sortOrder }
    }

    public func rootModules(forCourseId courseId: String) -> [ContentModule] {
        modules(forCourseId: courseId).filter { $0.parentModuleId == nil }
    }

    public func submodules(forParentModuleId parentId: String, courseId: String) -> [ContentModule] {
        modules(forCourseId: courseId).filter { $0.parentModuleId == parentId }
    }

    public func module(id: String) -> ContentModule? {
        snapshot.modules.first { $0.id == id }
    }

    public func contentItems(forCourseId courseId: String) -> [ContentItem] {
        snapshot.contentItems.filter { $0.courseId == courseId }
    }

    public func contentItems(forModuleId moduleId: String) -> [ContentItem] {
        snapshot.contentItems.filter { $0.moduleId == moduleId }
    }

    /// Computes (completedCount, totalCount) recursively across a module and its submodules.
    public func moduleCompletionProgress(moduleId: String, courseId: String) -> (completed: Int, total: Int) {
        let directItems = contentItems(forModuleId: moduleId)
        let childModules = submodules(forParentModuleId: moduleId, courseId: courseId)
        var completed = directItems.filter { isContentCompleted($0.id) }.count
        var total = directItems.count
        for child in childModules {
            let childProgress = moduleCompletionProgress(moduleId: child.id, courseId: courseId)
            completed += childProgress.completed
            total += childProgress.total
        }
        return (completed, total)
    }

    public func contentItem(id: String) -> ContentItem? {
        snapshot.contentItems.first { $0.id == id }
    }

    public func moduleChain(forContentItemId contentId: String) -> [ContentModule] {
        guard let item = contentItem(id: contentId) else { return [] }
        var chain: [ContentModule] = []
        var visited = Set<String>()
        var currentModuleId: String? = item.moduleId
        while let moduleId = currentModuleId,
              !visited.contains(moduleId),
              let module = module(id: moduleId) {
            visited.insert(moduleId)
            chain.append(module)
            currentModuleId = module.parentModuleId
        }
        return chain.reversed()
    }

    public func isContentCompleted(_ contentId: String) -> Bool {
        persistedState.completedContentIds.contains(contentId)
    }

    public func activity(id: String) -> Activity? {
        snapshot.activities.first { $0.id == id }
    }

    public func personalTask(id: String) -> PersonalTask? {
        persistedState.personalTasks.first { $0.id == id }
    }

    public func activities(forCourseId courseId: String) -> [Activity] {
        snapshot.activities
            .filter { $0.courseId == courseId }
            .sorted { $0.dueDate < $1.dueDate }
    }

    /// Next 3 unfinished activities for a course, prioritizing overdue & earliest deadlines.
    public func nextUnfinishedActivities(forCourseId courseId: String, limit: Int = 3) -> [PlannerTaskItem] {
        let items = PlannerLogic.buildTaskItems(
            snapshot: snapshot,
            coursePreferences: persistedState.coursePreferences,
            personalTasks: [],
            manualCompletionItemIds: persistedState.manualCompletionItemIds,
            taskSubmissions: persistedState.taskSubmissions,
            includeArchivedTerms: true
        ).filter { $0.courseId == courseId }

        return Array(PlannerLogic.prioritizedUnfinishedTasks(from: items, referenceDate: referenceDate).prefix(limit))
    }

    public func gradeWeights(forCourseId courseId: String) -> [GradeCategoryWeight] {
        snapshot.gradeCategoryWeights.filter { $0.courseId == courseId }
    }

    public func gradeItems(forCourseId courseId: String) -> [GradeItem] {
        snapshot.gradeItems.filter { $0.courseId == courseId }
    }

    public func courseActivities(forCourseId courseId: String, filter: CourseActivityFilter = .all) -> [PlannerTaskItem] {
        let items = allPlannerTasks(includeArchivedTerms: true).filter { $0.courseId == courseId }
        return CourseGradesLogic.filteredActivities(activities: items, filter: filter)
    }

    public func gradableRows(forCourseId courseId: String) -> [GradableActivityRow] {
        guard let course = course(id: courseId) else { return [] }
        return CourseGradesLogic.gradableRows(
            course: course,
            gradeItems: gradeItems(forCourseId: courseId),
            weights: gradeWeights(forCourseId: courseId),
            activities: activities(forCourseId: courseId),
            taskSubmissions: persistedState.taskSubmissions,
            referenceDate: referenceDate
        )
    }

    public func gradeTrendPoints(forCourseId courseId: String) -> [CourseGradeTrendPoint] {
        guard let course = course(id: courseId) else { return [] }
        return CourseGradesLogic.gradeTrendPoints(
            course: course,
            rows: gradableRows(forCourseId: courseId)
        )
    }

    public func courseClassComparison(forCourseId courseId: String) -> ClassStatistics? {
        guard let course = course(id: courseId) else { return nil }
        return CourseGradesLogic.courseClassComparisonSummary(
            course: course,
            rows: gradableRows(forCourseId: courseId)
        )
    }

    public func academicInsights(forCourseId courseId: String) -> [String] {
        guard let course = course(id: courseId) else { return [] }
        return CourseGradesLogic.academicInsights(
            course: course,
            weights: gradeWeights(forCourseId: courseId),
            rows: gradableRows(forCourseId: courseId)
        )
    }

    public func gradeItem(forActivity activity: Activity) -> GradeItem? {
        if let gradeItemId = activity.gradeItemId,
           let matched = snapshot.gradeItems.first(where: { $0.id == gradeItemId }) {
            return matched
        }
        return snapshot.gradeItems.first { $0.linkedActivityId == activity.id }
    }

    // MARK: - Course More Tools

    public func enabledMoreTools(forCourseId courseId: String) -> [CourseMoreToolKind] {
        guard let course = course(id: courseId) else { return [] }
        return CourseGradesLogic.enabledTools(for: course)
    }

    public func moreData(forCourseId courseId: String) -> CourseMoreData {
        snapshot.moreDataByCourseId[courseId] ?? CourseMoreData()
    }

    public func isChecklistItemCompleted(_ itemId: String) -> Bool {
        persistedState.completedChecklistItemIds.contains(itemId)
    }

    public func toggleChecklistItem(_ itemId: String) {
        if persistedState.completedChecklistItemIds.contains(itemId) {
            persistedState.completedChecklistItemIds.remove(itemId)
        } else {
            persistedState.completedChecklistItemIds.insert(itemId)
        }
        persist()
    }

    public func submittedSurveyOption(for surveyId: String) -> String? {
        persistedState.submittedSurveySelections[surveyId]
    }

    public func submitSurvey(surveyId: String, option: String) {
        persistedState.submittedSurveySelections[surveyId] = option
        persist()
    }

    // MARK: - Task, Planner & Home Queries

    public func allPlannerTasks(includeArchivedTerms: Bool = false) -> [PlannerTaskItem] {
        if cachedAllPlannerTasksVersion == taskDataVersion {
            if includeArchivedTerms, let cached = cachedAllPlannerTasksArchived {
                return cached
            } else if !includeArchivedTerms, let cached = cachedAllPlannerTasksNormal {
                return cached
            }
        }
        let items = PlannerLogic.buildTaskItems(
            snapshot: snapshot,
            coursePreferences: persistedState.coursePreferences,
            personalTasks: persistedState.personalTasks,
            manualCompletionItemIds: persistedState.manualCompletionItemIds,
            taskSubmissions: persistedState.taskSubmissions,
            includeArchivedTerms: includeArchivedTerms
        )
        if cachedAllPlannerTasksVersion != taskDataVersion {
            cachedAllPlannerTasksNormal = nil
            cachedAllPlannerTasksArchived = nil
            cachedAllPlannerTasksVersion = taskDataVersion
        }
        if includeArchivedTerms {
            cachedAllPlannerTasksArchived = items
        } else {
            cachedAllPlannerTasksNormal = items
        }
        return items
    }

    public func plannerTaskItem(id: String) -> PlannerTaskItem? {
        allPlannerTasks(includeArchivedTerms: true).first { $0.id == id }
    }

    public var prioritizedUpcomingTasks: [PlannerTaskItem] {
        if cachedPrioritizedUpcomingTasksVersion == taskDataVersion,
           cachedPrioritizedUpcomingTasksRefDate == referenceDate,
           let cached = cachedPrioritizedUpcomingTasks {
            return cached
        }
        let items = PlannerLogic.prioritizedUnfinishedTasks(
            from: allPlannerTasks(includeArchivedTerms: false),
            referenceDate: referenceDate
        )
        cachedPrioritizedUpcomingTasks = items
        cachedPrioritizedUpcomingTasksVersion = taskDataVersion
        cachedPrioritizedUpcomingTasksRefDate = referenceDate
        return items
    }

    private func updateHomeSummaryCountsIfNeeded() -> (overdue: Int, dueToday: Int, completedToday: Int) {
        if cachedHomeSummaryCountsVersion == taskDataVersion,
           cachedHomeSummaryCountsRefDate == referenceDate,
           let cached = cachedHomeSummaryCounts {
            return cached
        }
        let upcoming = prioritizedUpcomingTasks
        let all = allPlannerTasks(includeArchivedTerms: false)
        var overdue = 0
        var dueToday = 0
        var completedToday = 0
        for task in upcoming {
            if task.isOverdue(relativeTo: referenceDate) {
                overdue += 1
            }
            if calendar.isDate(task.dueDate, inSameDayAs: referenceDate) {
                dueToday += 1
            }
        }
        for task in all {
            guard task.isCompletedForPlanner else { continue }
            let manualDate = task.isManuallyCompleted ? persistedState.manualCompletedAt[task.id] : nil
            let submittedDate = task.brightspaceStatus.submittedAt
            let completedTodayMatch = [manualDate, submittedDate].compactMap { $0 }.contains {
                calendar.isDate($0, inSameDayAs: referenceDate)
            }
            if completedTodayMatch {
                completedToday += 1
            }
        }
        let counts = (overdue: overdue, dueToday: dueToday, completedToday: completedToday)
        cachedHomeSummaryCounts = counts
        cachedHomeSummaryCountsVersion = taskDataVersion
        cachedHomeSummaryCountsRefDate = referenceDate
        return counts
    }

    public var overdueTasksCount: Int {
        updateHomeSummaryCountsIfNeeded().overdue
    }

    public var tasksDueTodayCount: Int {
        updateHomeSummaryCountsIfNeeded().dueToday
    }

    public var completedTodayTasksCount: Int {
        updateHomeSummaryCountsIfNeeded().completedToday
    }

    public var remainingClassesToday: [CalendarClassAgendaItem] {
        // Decoupled from required class schedules/timetables
        []
    }

    public var toDoSections: [PlannerTaskSection] {
        if cachedToDoSectionsVersion == taskDataVersion,
           cachedToDoSectionsGrouping == persistedState.toDoGrouping,
           cachedToDoSectionsShowCompleted == persistedState.showCompletedInPlanner,
           cachedToDoSectionsRefDate == referenceDate,
           let cached = cachedToDoSections {
            return cached
        }
        let sections = PlannerLogic.groupedToDoSections(
            items: allPlannerTasks(includeArchivedTerms: false),
            grouping: persistedState.toDoGrouping,
            showCompleted: persistedState.showCompletedInPlanner,
            courses: currentTermCourses,
            coursePreferences: persistedState.coursePreferences,
            referenceDate: referenceDate,
            calendar: calendar
        )
        cachedToDoSections = sections
        cachedToDoSectionsVersion = taskDataVersion
        cachedToDoSectionsGrouping = persistedState.toDoGrouping
        cachedToDoSectionsShowCompleted = persistedState.showCompletedInPlanner
        cachedToDoSectionsRefDate = referenceDate
        return sections
    }

    public func calendarWeekDays(weekOffset: Int) -> [CalendarDayInfo] {
        if cachedCalendarWeekDaysVersion == taskDataVersion,
           cachedCalendarWeekDaysSelectedDate == calendarSelectedDate,
           cachedCalendarWeekDaysRefDate == referenceDate,
           let cached = cachedCalendarWeekDays[weekOffset] {
            return cached
        }
        let days = CalendarLogic.weekDays(
            anchorDate: referenceDate,
            weekOffset: weekOffset,
            selectedDate: calendarSelectedDate,
            referenceDate: referenceDate,
            tasks: allPlannerTasks(includeArchivedTerms: false),
            calendar: calendar
        )
        if cachedCalendarWeekDaysVersion != taskDataVersion ||
           cachedCalendarWeekDaysSelectedDate != calendarSelectedDate ||
           cachedCalendarWeekDaysRefDate != referenceDate {
            cachedCalendarWeekDays.removeAll()
            cachedCalendarWeekDaysVersion = taskDataVersion
            cachedCalendarWeekDaysSelectedDate = calendarSelectedDate
            cachedCalendarWeekDaysRefDate = referenceDate
        }
        cachedCalendarWeekDays[weekOffset] = days
        return days
    }

    public var calendarClassesForSelectedDay: [CalendarClassAgendaItem] {
        // Decoupled from required class schedules/timetables
        []
    }

    public var calendarTasksForSelectedDay: [PlannerTaskItem] {
        let all = allPlannerTasks(includeArchivedTerms: false)
        let tasks = persistedState.showCompletedInPlanner ? all : all.filter { !$0.isCompletedForPlanner }
        return CalendarLogic.tasksForDay(
            selectedDate: calendarSelectedDate,
            tasks: tasks,
            calendar: calendar
        )
    }

    public var calendarEventsForSelectedDay: [CalendarEventAgendaItem] {
        CalendarLogic.externalEventsForDay(
            selectedDate: calendarSelectedDate,
            referenceDate: referenceDate,
            events: snapshot.externalEvents,
            calendar: calendar
        )
    }

    public func isManuallyCompleted(_ itemId: String) -> Bool {
        persistedState.manualCompletionItemIds.contains(itemId)
    }

    public func isTaskSubmitted(_ activityId: String) -> Bool {
        if persistedState.taskSubmissions[activityId] != nil { return true }
        return activity(id: activityId)?.brightspaceStatus.isSubmitted ?? false
    }

    public func brightspaceSubmissionStatus(for activityId: String) -> BrightspaceSubmissionStatus {
        if let localSubmission = persistedState.taskSubmissions[activityId] {
            if let existing = activity(id: activityId)?.brightspaceStatus, existing.isSubmitted {
                return existing
            }
            return .submitted(submittedAt: localSubmission.submittedAt, attachmentName: localSubmission.attachmentLabel)
        }
        return activity(id: activityId)?.brightspaceStatus ?? .notSubmitted
    }

    public func draft(for activityId: String) -> TaskDraft? {
        persistedState.taskDrafts[activityId]
    }

    public func allDiscussionPosts(for activityId: String) -> [DiscussionPost] {
        let starter = activity(id: activityId)?.starterDiscussionPosts ?? []
        let userReplies = (persistedState.discussionReplies[activityId] ?? []).map {
            DiscussionPost(
                id: $0.id,
                authorName: $0.authorName,
                authorRole: "You (Demo)",
                body: $0.body,
                postedAt: $0.postedAt,
                parentId: $0.parentId,
                replyingToAuthor: $0.replyingToAuthor
            )
        }
        return (starter + userReplies).sorted { $0.postedAt < $1.postedAt }
    }

    // MARK: - Discussion Topics & Dedicated Threads (Phase 1.5)

    public func hasUserPosted(inTopic topicId: String) -> Bool {
        if let userThreads = persistedState.userDiscussionThreads[topicId], !userThreads.isEmpty {
            return true
        }
        if let replies = persistedState.discussionReplies[topicId], !replies.isEmpty {
            return true
        }
        if let act = snapshot.activities.first(where: { $0.id == topicId || "topic-\($0.id)" == topicId }) {
            if let replies = persistedState.discussionReplies[act.id], !replies.isEmpty {
                return true
            }
        }
        return false
    }

    public func discussionDraft(forKey key: String) -> String? {
        persistedState.discussionDrafts[key]
    }

    public static func discussionDraftKey(
        courseId: String,
        topicId: String,
        threadId: String,
        replyTargetId: String? = nil
    ) -> String {
        let target = replyTargetId ?? "root"
        return "draft:\(courseId):\(topicId):\(threadId):\(target)"
    }

    public var activeDiscussionDrafts: [DiscussionDraftItem] {
        var items: [DiscussionDraftItem] = []
        for (key, text) in persistedState.discussionDrafts {
            let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !trimmed.isEmpty else { continue }

            if key.hasPrefix("draft:") {
                let parts = key.components(separatedBy: ":")
                if parts.count >= 5 {
                    let courseId = parts[1]
                    let topicId = parts[2]
                    let threadId = parts[3]
                    let replyTargetId = parts[4] == "root" ? nil : parts[4]
                    items.append(
                        DiscussionDraftItem(
                            key: key,
                            courseId: courseId,
                            topicId: topicId,
                            threadId: threadId,
                            replyTargetId: replyTargetId,
                            text: trimmed
                        )
                    )
                    continue
                }
            }

            // Fallback for simple/legacy keys e.g. "reply-{threadId}" or "reply-{threadId}-{parentId}"
            if key.hasPrefix("reply-") {
                let stripped = String(key.dropFirst("reply-".count))
                let allTopics = snapshot.courses.flatMap { discussionTopics(forCourseId: $0.id) }
                for topic in allTopics {
                    if let thread = topic.threads.first(where: { stripped.hasPrefix($0.id) }) {
                        let target = stripped == thread.id ? nil : String(stripped.dropFirst(thread.id.count + 1))
                        items.append(
                            DiscussionDraftItem(
                                key: key,
                                courseId: topic.courseId,
                                topicId: topic.id,
                                threadId: thread.id,
                                replyTargetId: target?.isEmpty == false ? target : nil,
                                text: trimmed
                            )
                        )
                        break
                    }
                }
            }
        }
        return items.sorted { $0.courseId < $1.courseId }
    }

    public func saveDiscussionDraft(forKey key: String, draft: String) {
        let trimmed = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty {
            persistedState.discussionDrafts.removeValue(forKey: key)
        } else {
            persistedState.discussionDrafts[key] = draft
        }

        writeSequenceNumber &+= 1
        let seq = writeSequenceNumber
        let snapshot = persistedState

        debouncedDraftTask?.cancel()

        debouncedDraftTask = Task.detached(priority: .utility) { [weak self, persistenceCoordinator] in
            do {
                try await Task.sleep(nanoseconds: 300_000_000)
            } catch {
                return
            }
            guard !Task.isCancelled else { return }
            await persistenceCoordinator.persist(state: snapshot, sequence: seq)
            await MainActor.run { [weak self] in
                if self?.writeSequenceNumber == seq {
                    self?.debouncedDraftTask = nil
                }
            }
        }
    }

    public func clearDiscussionDraft(forKey key: String) {
        debouncedDraftTask?.cancel()
        debouncedDraftTask = nil
        persistedState.discussionDrafts.removeValue(forKey: key)
        persistImmediate()
    }

    public func flushPendingDrafts() {
        guard debouncedDraftTask != nil else { return }
        persistImmediate()
    }

    public func flushPendingDraftsAsync() async {
        guard debouncedDraftTask != nil else { return }
        debouncedDraftTask?.cancel()
        debouncedDraftTask = nil

        writeSequenceNumber &+= 1
        let seq = writeSequenceNumber
        let snapshot = persistedState

        await persistenceCoordinator.persist(state: snapshot, sequence: seq)
    }

    public func persistImmediate() {
        debouncedDraftTask?.cancel()
        debouncedDraftTask = nil

        writeSequenceNumber &+= 1
        let seq = writeSequenceNumber
        let snapshot = persistedState

        Task { [persistenceCoordinator] in
            await persistenceCoordinator.advanceSequence(to: seq)
        }

        if let data = try? StateSerializer.encode(snapshot) {
            persistence.saveData(data, forKey: StateSerializer.stateKey)
        }
    }

    public func addDiscussionThread(topicId: String, title: String, body: String) -> DiscussionThread {
        let trimmedTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedBody = body.trimmingCharacters(in: .whitespacesAndNewlines)
        let threadId = "thread-user-\(UUID().uuidString.prefix(8))"
        let userThread = UserDiscussionThread(
            id: threadId,
            topicId: topicId,
            title: trimmedTitle.isEmpty ? "Untitled Thread" : trimmedTitle,
            body: trimmedBody,
            authorName: config.studentProfile.fullName,
            authorRole: "Student",
            postedAt: referenceDate
        )
        var threads = persistedState.userDiscussionThreads[topicId] ?? []
        threads.append(userThread)
        persistedState.userDiscussionThreads[topicId] = threads
        clearDiscussionDraft(forKey: "new-thread-\(topicId)")
        persist()

        let starterPost = DiscussionPost(
            id: "post-\(threadId)",
            authorName: config.studentProfile.fullName,
            authorRole: "Student",
            body: trimmedBody,
            postedAt: referenceDate
        )
        return DiscussionThread(
            id: threadId,
            topicId: topicId,
            title: userThread.title,
            starterPost: starterPost,
            replies: [],
            isPinned: false,
            isLocked: false
        )
    }

    public func addThreadReply(
        topicId: String,
        threadId: String,
        parentPostId: String?,
        replyingToAuthor: String?,
        body: String,
        attachments: [String] = []
    ) -> DiscussionPost {
        let trimmed = body.trimmingCharacters(in: .whitespacesAndNewlines)
        let replyId = "reply-user-\(UUID().uuidString.prefix(8))"
        let canonicalTopic = discussionTopic(id: topicId)
        let resolvedTopicId = canonicalTopic?.id ?? topicId

        let reply = DiscussionReply(
            id: replyId,
            activityId: resolvedTopicId,
            authorName: config.studentProfile.fullName,
            body: trimmed,
            postedAt: referenceDate,
            parentId: parentPostId,
            replyingToAuthor: replyingToAuthor,
            threadId: threadId,
            attachments: attachments
        )
        var replies = persistedState.discussionReplies[resolvedTopicId] ?? []
        replies.append(reply)
        persistedState.discussionReplies[resolvedTopicId] = replies
        clearDiscussionDraft(forKey: "reply-\(threadId)")
        if let parentPostId {
            clearDiscussionDraft(forKey: "reply-\(threadId)-\(parentPostId)")
        }
        if let canonicalTopic {
            clearDiscussionDraft(forKey: Self.discussionDraftKey(courseId: canonicalTopic.courseId, topicId: resolvedTopicId, threadId: threadId, replyTargetId: parentPostId))
            clearDiscussionDraft(forKey: Self.discussionDraftKey(courseId: canonicalTopic.courseId, topicId: resolvedTopicId, threadId: threadId, replyTargetId: nil))
        }
        for key in Array(persistedState.discussionDrafts.keys) {
            if key.contains(":\(resolvedTopicId):\(threadId):") || key.contains(":\(topicId):\(threadId):") {
                clearDiscussionDraft(forKey: key)
            }
        }

        // Phase 1.10: Auto-mark discussion task as finished in local planner when student participates
        if let matchingTask = matchingDiscussionTask(forTopicId: resolvedTopicId) {
            persistedState.manualCompletionItemIds.insert(matchingTask.id)
            persistedState.manualCompletedAt[matchingTask.id] = referenceDate
        }

        persist()

        #if DEBUG
        print("[NikuDiscussion] addThreadReply topic=\(resolvedTopicId) thread=\(threadId) parent=\(parentPostId ?? "root") replyId=\(replyId)")
        #endif

        return DiscussionPost(
            id: replyId,
            authorName: config.studentProfile.fullName,
            authorRole: "Student",
            body: trimmed,
            postedAt: referenceDate,
            parentId: parentPostId,
            replyingToAuthor: replyingToAuthor,
            attachments: attachments
        )
    }

    private func attachUserReplies(to threads: [DiscussionThread], topicId: String, activityId: String? = nil) -> [DiscussionThread] {
        var userReplies = persistedState.discussionReplies[topicId] ?? []
        if let activityId, activityId != topicId, let actReplies = persistedState.discussionReplies[activityId] {
            userReplies.append(contentsOf: actReplies)
        }
        guard !userReplies.isEmpty else {
            return threads
        }
        return threads.map { thread in
            let matchingUserReplies = userReplies.filter {
                $0.threadId == thread.id || ($0.threadId == nil && thread.id == threads.first?.id)
            }.map { rep in
                DiscussionPost(
                    id: rep.id,
                    authorName: rep.authorName,
                    authorRole: "Student (You)",
                    body: rep.body,
                    postedAt: rep.postedAt,
                    parentId: rep.parentId,
                    replyingToAuthor: rep.replyingToAuthor,
                    attachments: rep.attachments
                )
            }
            if matchingUserReplies.isEmpty {
                return thread
            }
            var updatedReplies = thread.replies + matchingUserReplies
            updatedReplies.sort { $0.postedAt < $1.postedAt }
            return DiscussionThread(
                id: thread.id,
                topicId: thread.topicId,
                title: thread.title,
                starterPost: thread.starterPost,
                replies: updatedReplies,
                isPinned: thread.isPinned,
                isLocked: thread.isLocked
            )
        }
    }

    public func discussionTopics(forCourseId courseId: String) -> [DiscussionTopic] {
        var topics: [DiscussionTopic] = []

        let discussionActs = snapshot.activities.filter { $0.courseId == courseId && $0.type == .discussion }

        for act in discussionActs {
            let topicId = act.id
            let requiresPostFirst = (act.courseId == "engl2100")
            var threads: [DiscussionThread] = []

            if act.courseId == "engl2100" {
                let starterReplies: [DiscussionPost] = [
                    DiscussionPost(
                        id: "post-engl-rep1",
                        authorName: "Maya Lin",
                        authorRole: "Student",
                        body: "Uploaded my draft focusing on GraphQL gateway consolidation—curious if my risk matrix feels too dense.",
                        postedAt: referenceDate.addingTimeInterval(-86400 * 2),
                        parentId: "post-1",
                        replyingToAuthor: "Prof. Hannah Miller",
                        attachments: ["Executive_Summary_Draft.pdf"]
                    ),
                    DiscussionPost(
                        id: "post-engl-rep2",
                        authorName: "Prof. Hannah Miller",
                        authorRole: "Instructor",
                        body: "Good question Maya, focus on blast radius and fallback SLA.",
                        postedAt: referenceDate.addingTimeInterval(-86400 * 1.5),
                        parentId: "post-engl-rep1",
                        replyingToAuthor: "Maya Lin"
                    ),
                    DiscussionPost(
                        id: "post-engl-rep3",
                        authorName: "Marcus Vance",
                        authorRole: "Teaching Assistant",
                        body: "Office hours tomorrow 2-4 PM if anyone wants live feedback on executive summaries before submission.",
                        postedAt: referenceDate.addingTimeInterval(-86400 * 1.2),
                        parentId: "post-1",
                        replyingToAuthor: "Prof. Hannah Miller"
                    )
                ]

                let thread1 = DiscussionThread(
                    id: "thread-engl-1",
                    topicId: topicId,
                    title: "Prof. Miller's Guidelines for Executive Summary Reviews",
                    starterPost: DiscussionPost(
                        id: "post-1",
                        authorName: "Prof. Hannah Miller",
                        authorRole: "Instructor",
                        body: act.instructions,
                        postedAt: referenceDate.addingTimeInterval(-86400 * 3),
                        attachments: ["Peer_Review_Rubric.pdf"]
                    ),
                    replies: starterReplies,
                    isPinned: true,
                    isLocked: false
                )

                let thread2 = DiscussionThread(
                    id: "thread-engl-2",
                    topicId: topicId,
                    title: "Question on Measurable Success Metrics",
                    starterPost: DiscussionPost(
                        id: "post-engl-alex",
                        authorName: "Alex Chen",
                        authorRole: "Student",
                        body: "How granular should the API response time SLO metrics be in the first draft?",
                        postedAt: referenceDate.addingTimeInterval(-86400 * 1)
                    ),
                    replies: [],
                    isPinned: false,
                    isLocked: false
                )
                threads = [thread1, thread2]
            } else if act.courseId == "cs4120" {
                let thread1 = DiscussionThread(
                    id: "thread-cs4120-1",
                    topicId: topicId,
                    title: "Thumb Zone Ergonomics & Glanceability",
                    starterPost: DiscussionPost(
                        id: "post-cs4120-1",
                        authorName: "Dr. Elena Vance",
                        authorRole: "Instructor",
                        body: act.instructions,
                        postedAt: referenceDate.addingTimeInterval(-86400 * 1),
                        attachments: ["Ergonomics_Mobile_Rubric.pdf"]
                    ),
                    replies: [
                        DiscussionPost(
                            id: "post-cs4120-rep1",
                            authorName: "Samira Khan",
                            authorRole: "Student",
                            body: "The 7-day strip keeps today within immediate thumb reach without overwhelming the screen with 35 cells.",
                            postedAt: referenceDate.addingTimeInterval(-86400 * 0.5),
                            parentId: "post-cs4120-1",
                            replyingToAuthor: "Dr. Elena Vance"
                        ),
                        DiscussionPost(
                            id: "post-cs4120-rep2",
                            authorName: "Kevin Zhang",
                            authorRole: "Teaching Assistant",
                            body: "Remember to test one-handed reachability in both portrait and landscape orientation.",
                            postedAt: referenceDate.addingTimeInterval(-86400 * 0.3),
                            parentId: "post-cs4120-1",
                            replyingToAuthor: "Dr. Elena Vance"
                        )
                    ],
                    isPinned: true,
                    isLocked: false
                )
                threads = [thread1]
            } else {
                let thread1 = DiscussionThread(
                    id: "thread-\(act.id)-main",
                    topicId: topicId,
                    title: "\(act.title) Discussion",
                    starterPost: DiscussionPost(
                        id: "post-\(act.id)-starter",
                        authorName: "Instructor",
                        authorRole: "Instructor",
                        body: act.instructions,
                        postedAt: referenceDate.addingTimeInterval(-86400 * 2)
                    ),
                    replies: [],
                    isPinned: true,
                    isLocked: false
                )
                threads = [thread1]
            }

            if let userThreads = persistedState.userDiscussionThreads[topicId] {
                for u in userThreads {
                    let uThread = DiscussionThread(
                        id: u.id,
                        topicId: topicId,
                        title: u.title,
                        starterPost: DiscussionPost(
                            id: "post-\(u.id)",
                            authorName: u.authorName,
                            authorRole: u.authorRole,
                            body: u.body,
                            postedAt: u.postedAt
                        ),
                        replies: [],
                        isPinned: false,
                        isLocked: false
                    )
                    threads.append(uThread)
                }
            }

            threads = attachUserReplies(to: threads, topicId: topicId)

            topics.append(DiscussionTopic(
                id: topicId,
                courseId: courseId,
                activityId: act.id,
                title: act.title,
                prompt: act.instructions,
                requiresPostFirst: requiresPostFirst,
                isLocked: false,
                isReadOnly: false,
                isModerated: false,
                dueDate: act.dueDate,
                threads: threads
            ))
        }

        if courseId == "cs4120" {
            let addlId = "topic-cs4120-arch"
            var addlThreads: [DiscussionThread] = [
                DiscussionThread(
                    id: "thread-arch-1",
                    topicId: addlId,
                    title: "Sample Swift 6 Architecture Patterns",
                    starterPost: DiscussionPost(
                        id: "post-arch-1",
                        authorName: "Marcus Brody",
                        authorRole: "Teaching Assistant",
                        body: "Post your high-level architecture diagram and data flow here for feedback prior to Milestone 4.",
                        postedAt: referenceDate.addingTimeInterval(-86400 * 4)
                    ),
                    replies: [],
                    isPinned: false,
                    isLocked: false
                )
            ]
            if let userThreads = persistedState.userDiscussionThreads[addlId] {
                for u in userThreads {
                    addlThreads.append(DiscussionThread(
                        id: u.id,
                        topicId: addlId,
                        title: u.title,
                        starterPost: DiscussionPost(
                            id: "post-\(u.id)",
                            authorName: u.authorName,
                            authorRole: u.authorRole,
                            body: u.body,
                            postedAt: u.postedAt
                        ),
                        replies: [],
                        isPinned: false,
                        isLocked: false
                    ))
                }
            }
            addlThreads = attachUserReplies(to: addlThreads, topicId: addlId)
            topics.append(DiscussionTopic(
                id: addlId,
                courseId: courseId,
                activityId: nil,
                title: "Final Project Architecture Proposals",
                prompt: "Share your proposed tech stack and architectural diagram for peer review.",
                requiresPostFirst: false,
                isLocked: false,
                isReadOnly: false,
                isModerated: true,
                dueDate: referenceDate.addingTimeInterval(86400 * 5),
                threads: addlThreads
            ))
        } else if courseId == "engl2100" {
            let addlId = "topic-engl2100-open-source"
            var addlThreads: [DiscussionThread] = [
                DiscussionThread(
                    id: "thread-open-source-1",
                    topicId: addlId,
                    title: "Quickstart vs Reference Docs Trade-offs",
                    starterPost: DiscussionPost(
                        id: "post-os-1",
                        authorName: "Maya Lin",
                        authorRole: "Student",
                        body: "Should developer docs prioritize high-speed 5-minute setup over deep API reference tables?",
                        postedAt: referenceDate.addingTimeInterval(-86400 * 2)
                    ),
                    replies: [],
                    isPinned: false,
                    isLocked: false
                )
            ]
            if let userThreads = persistedState.userDiscussionThreads[addlId] {
                for u in userThreads {
                    addlThreads.append(DiscussionThread(
                        id: u.id,
                        topicId: addlId,
                        title: u.title,
                        starterPost: DiscussionPost(
                            id: "post-\(u.id)",
                            authorName: u.authorName,
                            authorRole: u.authorRole,
                            body: u.body,
                            postedAt: u.postedAt
                        ),
                        replies: [],
                        isPinned: false,
                        isLocked: false
                    ))
                }
            }
            addlThreads = attachUserReplies(to: addlThreads, topicId: addlId)
            topics.append(DiscussionTopic(
                id: addlId,
                courseId: courseId,
                activityId: nil,
                title: "Technical Writing in Open Source",
                prompt: "Discuss the balance between comprehensive documentation and quickstart onboarding guides.",
                requiresPostFirst: false,
                isLocked: false,
                isReadOnly: false,
                isModerated: false,
                dueDate: referenceDate.addingTimeInterval(86400 * 7),
                threads: addlThreads
            ))
        }

        if topics.isEmpty {
            let generalId = "topic-\(courseId)-general"
            var genThreads: [DiscussionThread] = [
                DiscussionThread(
                    id: "thread-\(courseId)-gen-1",
                    topicId: generalId,
                    title: "Welcome & Course Questions",
                    starterPost: DiscussionPost(
                        id: "post-\(courseId)-gen-1",
                        authorName: "Instructor",
                        authorRole: "Instructor",
                        body: "Feel free to ask homework and syllabus questions in this open thread.",
                        postedAt: referenceDate.addingTimeInterval(-86400 * 5)
                    ),
                    replies: [],
                    isPinned: true,
                    isLocked: false
                )
            ]
            if let userThreads = persistedState.userDiscussionThreads[generalId] {
                for u in userThreads {
                    genThreads.append(DiscussionThread(
                        id: u.id,
                        topicId: generalId,
                        title: u.title,
                        starterPost: DiscussionPost(
                            id: "post-\(u.id)",
                            authorName: u.authorName,
                            authorRole: u.authorRole,
                            body: u.body,
                            postedAt: u.postedAt
                        ),
                        replies: [],
                        isPinned: false,
                        isLocked: false
                    ))
                }
            }
            genThreads = attachUserReplies(to: genThreads, topicId: generalId)
            topics.append(DiscussionTopic(
                id: generalId,
                courseId: courseId,
                activityId: nil,
                title: "General Course Discussion & Q&A",
                prompt: "Open discussion space for peer questions, study group coordination, and instructor clarification.",
                requiresPostFirst: false,
                isLocked: false,
                isReadOnly: false,
                isModerated: false,
                dueDate: nil,
                threads: genThreads
            ))
        }

        return topics
    }

    public func discussionTopic(id: String) -> DiscussionTopic? {
        for course in snapshot.courses {
            let topics = discussionTopics(forCourseId: course.id)
            if let found = topics.first(where: { $0.id == id || $0.activityId == id }) {
                return found
            }
        }
        return nil
    }

    public func discussionThread(topicId: String, threadId: String) -> DiscussionThread? {
        guard let topic = discussionTopic(id: topicId) else { return nil }
        return topic.threads.first { $0.id == threadId }
    }

    // MARK: - Discussion Participation & Planner Completion (Phase 1.10)

    public func hasUserParticipated(inTopic topicId: String) -> Bool {
        hasUserPosted(inTopic: topicId)
    }

    public func matchingDiscussionTask(forTopicId topicId: String) -> PlannerTaskItem? {
        let topic = discussionTopic(id: topicId)
        let possibleIds = [topicId, topic?.activityId, topic?.id].compactMap { $0 }
        return allPlannerTasks(includeArchivedTerms: true).first { task in
            possibleIds.contains(task.id)
        }
    }

    public func isDiscussionTaskCompleted(topicId: String) -> Bool {
        if let task = matchingDiscussionTask(forTopicId: topicId) {
            return task.isCompletedForPlanner
        }
        return false
    }

    public func toggleDiscussionTaskCompleted(topicId: String) {
        if let task = matchingDiscussionTask(forTopicId: topicId) {
            toggleManualCompletion(itemId: task.id)
        }
    }

    // MARK: - Updates & Reminder Queries

    public var notificationGroups: [NotificationGroup] {
        var settingsForFeed = persistedState.notificationSettings
        settingsForFeed.masterEnabled = true
        let scoped = ReminderEngine.filteredAcademicUpdates(
            notifications: snapshot.notifications,
            settings: settingsForFeed,
            coursePrefs: persistedState.courseNotificationPreferences
        )
        return NotificationGroupingLogic.groupedNotifications(
            notifications: scoped,
            readNotificationIds: persistedState.readNotificationIds,
            filter: updatesFilter,
            importanceFilter: persistedState.notificationSettings.importanceFilter
        )
    }

    public var unreadNotificationsCount: Int {
        let scoped = ReminderEngine.filteredAcademicUpdates(
            notifications: snapshot.notifications,
            settings: persistedState.notificationSettings,
            coursePrefs: persistedState.courseNotificationPreferences
        )
        return NotificationGroupingLogic.unreadCount(
            notifications: scoped,
            readNotificationIds: persistedState.readNotificationIds,
            importanceFilter: persistedState.notificationSettings.importanceFilter
        )
    }

    public var plannedNotifications: [PlannedNotificationRequest] {
        computePlannedNotifications(now: referenceDate)
    }

    private func computePlannedNotifications(now: Date) -> [PlannedNotificationRequest] {
        let coursesById = Dictionary(uniqueKeysWithValues: snapshot.courses.map { ($0.id, $0) })
        return ReminderEngine.planNotifications(
            tasks: allPlannerTasks(includeArchivedTerms: false),
            classSessions: snapshot.classSessions,
            coursesById: coursesById,
            persistedState: persistedState,
            now: now,
            calendar: calendar
        )
    }

    @discardableResult
    public func reconcileReminders(now: Date? = nil) -> [PlannedNotificationRequest] {
        let effectiveNow = now ?? referenceDate
        let tasks = allPlannerTasks(includeArchivedTerms: false)
        let coursesById = Dictionary(uniqueKeysWithValues: snapshot.courses.map { ($0.id, $0) })
        let plan = ReminderEngine.planAndRevalidate(
            tasks: tasks,
            classSessions: snapshot.classSessions,
            coursesById: coursesById,
            persistedState: persistedState,
            now: effectiveNow,
            calendar: calendar
        )
        if plan.validSnoozes != persistedState.snoozedReminders {
            persistedState.snoozedReminders = plan.validSnoozes
            persistImmediate()
        }
        let planned = plan.requests
        lastPlannedNotifications = planned

        reconcileGeneration &+= 1
        let generation = reconcileGeneration

        if let client = notificationClient {
            let hideSensitive = persistedState.notificationSettings.hideSensitiveLockScreenDetails
            let masterEnabled = persistedState.notificationSettings.masterEnabled
            let badge = masterEnabled ? unreadNotificationsCount : 0
            Task { @MainActor [weak self] in
                guard self?.reconcileGeneration == generation else { return }
                if masterEnabled {
                    await client.reconcile(
                        requests: planned,
                        hideSensitiveLockScreenDetails: hideSensitive,
                        badgeCount: badge
                    )
                } else {
                    await client.cancelAllManagedNotifications()
                }
            }
        }
        return planned
    }

    /// Simulates receiving a new academic update (e.g., from a live push/refresh) and delivers a local notification if eligible.
    public func receiveSyntheticAcademicUpdate(_ item: NotificationItem, now: Date? = nil) {
        let effectiveNow = now ?? referenceDate
        if !snapshot.notifications.contains(where: { $0.id == item.id }) {
            snapshot.notifications.insert(item, at: 0)
        }
        searchRevision &+= 1
        if searchSession.isActive {
            performSearch()
        }
        processNewAcademicUpdates(now: effectiveNow)
        reconcileReminders(now: effectiveNow)
    }

    private func processNewAcademicUpdates(now: Date) {
        let evaluation = ReminderEngine.planAcademicUpdateDeliveries(
            notifications: snapshot.notifications,
            deliveredUpdateIds: persistedState.deliveredUpdateIds,
            persistedState: persistedState,
            now: now,
            calendar: calendar
        )
        guard !evaluation.newlySeenIds.isEmpty else { return }
        persistedState.deliveredUpdateIds.formUnion(evaluation.newlySeenIds)
        persistImmediate()

        guard !evaluation.requests.isEmpty, let client = notificationClient else { return }
        let hideSensitive = persistedState.notificationSettings.hideSensitiveLockScreenDetails
        let badge = persistedState.notificationSettings.masterEnabled ? unreadNotificationsCount : 0
        Task { @MainActor in
            await client.deliverAcademicUpdates(
                evaluation.requests,
                hideSensitiveLockScreenDetails: hideSensitive,
                badgeCount: badge
            )
        }
    }

    public func attachNotificationClient(_ client: any NotificationCenterClient) {
        self.notificationClient = client
        reconcileReminders()
    }

    public func requestNotificationPermission() async -> Bool {
        guard let client = notificationClient else { return false }
        let granted = await client.requestAuthorization()
        reconcileReminders()
        return granted
    }

    public func notificationAuthorizationStatus() async -> NotificationAuthorizationState {
        guard let client = notificationClient else { return .unavailable }
        return await client.authorizationStatus()
    }

    public var reminderPreviews: [ScheduledReminderPreview] {
        ReminderScheduler.previewReminders(
            tasks: allPlannerTasks(includeArchivedTerms: false),
            now: referenceDate,
            settings: persistedState.notificationSettings,
            calendar: calendar
        )
    }

    public var totalCacheBytes: Int64 {
        persistedState.simulatedCacheBytes + diskCacheBytes + storageBreakdown.totalBytes
    }

    public var formattedCacheSize: String {
        Self.formatByteCount(totalCacheBytes)
    }

    public static func formatByteCount(_ bytes: Int64) -> String {
        let formatter = ByteCountFormatter()
        formatter.allowedUnits = [.useKB, .useMB, .useGB]
        formatter.countStyle = .file
        return formatter.string(fromByteCount: max(0, bytes))
    }

    public func refreshDiskCacheSize() {
        diskCacheBytes = DiskCacheManager.directorySizeBytes(at: diskCacheDirectoryURL)
    }

    public func refreshStorageMetrics() async {
        refreshDiskCacheSize()
        storageBreakdown = await resourceCacheManager.storageBreakdown()
        courseStorageUsages = await resourceCacheManager.courseUsages()
        effectiveMaxCacheBytes = await resourceCacheManager.effectiveMaxCacheBytes()
    }

    public func scopeKey(forCourseId courseId: String) -> CacheScopeKey {
        CacheScopeKey(
            accountId: config.studentProfile.id,
            institutionId: config.institutionId,
            courseId: courseId
        )
    }

    public func isCourseArchived(_ courseId: String) -> Bool {
        guard let termId = course(id: courseId)?.termId,
              let term = snapshot.terms.first(where: { $0.id == termId }) else {
            return false
        }
        return !term.isCurrent
    }

    public func syncProtectedViewerResourceIds(_ ids: Set<String>) {
        Task {
            await resourceCacheManager.updateProtectedResourceIds(ids)
        }
    }

    public func updateDataStorageSettings(_ newSettings: DataStorageSettings) {
        persistedState.dataStorageSettings = newSettings
        persist()
        triggerHaptic(.selection)
        Task {
            await resourceCacheManager.updateSettings(newSettings)
            await refreshStorageMetrics()
        }
    }

    @discardableResult
    public func clearCourseCache(courseId: String) async -> ClearCacheResult {
        let result = await resourceCacheManager.clearCourse(courseId: courseId)
        let protectedIds = await resourceCacheManager.protectedResourceIdsSnapshot()
        let courseContentIds = Set(
            snapshot.contentItems
                .filter { $0.courseId == courseId }
                .map { "content:\($0.id)" }
        )
        clearUnprotectedLegacyFiles(matchingResourceIds: courseContentIds, protectedIds: protectedIds)
        lastClearResult = result
        await refreshStorageMetrics()
        triggerHaptic(result.protectedCount > 0 ? .warning : .success)
        return result
    }

    @discardableResult
    public func clearAllIntelligentCache() async -> ClearCacheResult {
        let result = await resourceCacheManager.clearAll()
        let protectedIds = await resourceCacheManager.protectedResourceIdsSnapshot()
        persistedState.simulatedCacheBytes = 0
        persistedState.cacheClearedAt = referenceDate
        if result.protectedCount == 0 && protectedIds.isEmpty {
            DiskCacheManager.clearDirectory(at: diskCacheDirectoryURL)
            searchEngine.pdfIndex.clear()
        } else {
            clearUnprotectedLegacyFiles(matchingResourceIds: nil, protectedIds: protectedIds)
        }
        diskCacheBytes = DiskCacheManager.directorySizeBytes(at: diskCacheDirectoryURL)
        lastClearResult = result
        persist()
        await refreshStorageMetrics()
        triggerHaptic(result.protectedCount > 0 ? .warning : .success)
        return result
    }

    private func clearUnprotectedLegacyFiles(matchingResourceIds: Set<String>?, protectedIds: Set<String>) {
        let fm = FileManager.default
        guard fm.fileExists(atPath: diskCacheDirectoryURL.path),
              let items = try? fm.contentsOfDirectory(at: diskCacheDirectoryURL, includingPropertiesForKeys: nil) else {
            return
        }
        let protectedPrefixes = Set(protectedIds.map { CacheScopeKey.sanitizeSegment($0) })
        let targetPrefixes = matchingResourceIds.map { Set($0.map { CacheScopeKey.sanitizeSegment($0) }) }

        for itemURL in items {
            let filename = itemURL.lastPathComponent
            let isProtected = protectedPrefixes.contains { prefix in
                filename == "\(prefix)-v2.pdf" || filename == "\(prefix).mp4" || filename.hasPrefix("\(prefix).") || filename.hasPrefix("\(prefix)-")
            }
            if isProtected { continue }

            if let targetPrefixes {
                let matchesCourse = targetPrefixes.contains { prefix in
                    filename == "\(prefix)-v2.pdf" || filename == "\(prefix).mp4" || filename.hasPrefix("\(prefix).") || filename.hasPrefix("\(prefix)-")
                }
                if !matchesCourse { continue }
            }

            try? fm.removeItem(at: itemURL)
        }
    }

    // MARK: - Mutations (Persisted vs Session-Only)

    public func setPlannerSelectedSegment(_ segment: PlannerSegment) {
        persistedState.plannerSelectedSegment = segment
        persist()
    }

    public func setToDoGrouping(_ grouping: ToDoGrouping) {
        persistedState.toDoGrouping = grouping
        persist()
    }

    public func setShowCompletedInPlanner(_ show: Bool) {
        persistedState.showCompletedInPlanner = show
        persist()
    }

    public func setAutoHideFinishedClassesToday(_ hide: Bool) {
        persistedState.autoHideFinishedClassesToday = hide
        persist()
    }

    public func setCalendarShowWeekends(_ show: Bool) {
        persistedState.calendarShowWeekends = show
        calendarSelectedDate = clampedCalendarDate(calendarSelectedDate, inWeekOffset: calendarWeekOffset)
        persist()
    }

    public func setAppearanceMode(_ mode: AppearanceMode) {
        persistedState.appearanceMode = mode
        persist()
    }

    /// Session-only: updates selected day within current session without persisting across launches.
    public func selectCalendarDate(_ date: Date) {
        let normalized = calendar.startOfDay(for: date)
        // Keep weekOffset synced if user selects a date outside current week
        let todayStart = calendar.startOfDay(for: referenceDate)
        let todayWeekStart = startOfWeek(for: todayStart)
        let selectedWeekStart = startOfWeek(for: normalized)
        let dayDiff = calendar.dateComponents([.day], from: todayWeekStart, to: selectedWeekStart).day ?? 0
        calendarWeekOffset = dayDiff / 7
        calendarSelectedDate = clampedCalendarDate(normalized, inWeekOffset: calendarWeekOffset)
    }

    public func jumpCalendarToToday() {
        calendarWeekOffset = 0
        calendarSelectedDate = clampedCalendarDate(referenceDate, inWeekOffset: 0)
    }

    public func setCalendarWeekOffset(_ offset: Int) {
        calendarWeekOffset = offset
        // Keep selected weekday aligned or move to same visible day in shifted week if not currently visible inside that week
        let week = calendarWeekDays(weekOffset: offset)
        let visibleDays = persistedState.calendarShowWeekends
            ? week
            : week.filter { !calendar.isDateInWeekend($0.date) }
        if !visibleDays.contains(where: { calendar.isDate($0.date, inSameDayAs: calendarSelectedDate) }),
           let firstDay = visibleDays.first {
            let currentWeekday = calendar.component(.weekday, from: calendarSelectedDate)
            if let matchingDay = visibleDays.first(where: { calendar.component(.weekday, from: $0.date) == currentWeekday }) {
                calendarSelectedDate = matchingDay.date
            } else {
                calendarSelectedDate = firstDay.date
            }
        }
    }

    /// Session-only: updates Updates filter within current session without persisting across launches.
    public func setUpdatesFilter(_ filter: UpdatesFilter) {
        updatesFilter = filter
    }

    public func toggleCourseFavorite(courseId: String) {
        let currentColor = courseColor(for: courseId)
        let currentFavorite = isCourseFavorite(courseId)
        persistedState.coursePreferences[courseId] = CoursePreference(
            colorToken: currentColor,
            isFavorite: !currentFavorite
        )
        persist()
    }

    public func setCourseColor(courseId: String, color: CourseColorToken) {
        let currentFavorite = isCourseFavorite(courseId)
        persistedState.coursePreferences[courseId] = CoursePreference(
            colorToken: color,
            isFavorite: currentFavorite
        )
        persist()
    }

    @discardableResult
    public func addPersonalTask(title: String, description: String?, dueDate: Date) -> PersonalTask? {
        let trimmed = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        let cleanDescription = description?.trimmingCharacters(in: .whitespacesAndNewlines)
        let task = PersonalTask(
            id: "personal-\(UUID().uuidString)",
            title: trimmed,
            description: (cleanDescription?.isEmpty == true) ? nil : cleanDescription,
            dueDate: dueDate,
            createdAt: referenceDate
        )
        persistedState.personalTasks.append(task)
        persist()
        return task
    }

    public func updatePersonalTask(id: String, title: String, description: String?, dueDate: Date) {
        guard let index = persistedState.personalTasks.firstIndex(where: { $0.id == id }) else { return }
        let trimmed = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let cleanDescription = description?.trimmingCharacters(in: .whitespacesAndNewlines)
        persistedState.personalTasks[index].title = trimmed
        persistedState.personalTasks[index].description = (cleanDescription?.isEmpty == true) ? nil : cleanDescription
        persistedState.personalTasks[index].dueDate = dueDate
        persist()
    }

    public func deletePersonalTask(id: String) {
        persistedState.personalTasks.removeAll { $0.id == id }
        persistedState.manualCompletionItemIds.remove(id)
        persistedState.manualCompletedAt.removeValue(forKey: id)
        persist()
    }

    /// Toggles Planner manual completion ONLY. Strictly distinct from Brightspace submission status.
    public func toggleManualCompletion(itemId: String) {
        if persistedState.manualCompletionItemIds.contains(itemId) {
            persistedState.manualCompletionItemIds.remove(itemId)
            persistedState.manualCompletedAt.removeValue(forKey: itemId)
        } else {
            persistedState.manualCompletionItemIds.insert(itemId)
            persistedState.manualCompletedAt[itemId] = referenceDate
        }
        persist()
    }

    public func toggleContentCompletion(contentId: String) {
        if persistedState.completedContentIds.contains(contentId) {
            persistedState.completedContentIds.remove(contentId)
        } else {
            persistedState.completedContentIds.insert(contentId)
        }
        persist()
    }

    public func saveTaskDraft(activityId: String, text: String, attachmentLabel: String? = nil) {
        persistedState.taskDrafts[activityId] = TaskDraft(
            activityId: activityId,
            text: text,
            attachmentLabel: attachmentLabel,
            updatedAt: referenceDate
        )
        persist()
    }

    /// Records a local demo Brightspace submission. Strictly distinct from manual Planner completion checkbox.
    public func submitDemoActivity(activityId: String, text: String, attachmentLabel: String? = nil) {
        persistedState.taskSubmissions[activityId] = TaskSubmissionRecord(
            activityId: activityId,
            submittedText: text,
            attachmentLabel: attachmentLabel,
            submittedAt: referenceDate
        )
        persistedState.taskDrafts.removeValue(forKey: activityId)
        persist()
    }

    // MARK: - Native Submission Files & Brightspace API

    public func pendingFiles(for taskId: String) -> [SelectedSubmissionFile] {
        pendingSubmissionFiles[taskId] ?? []
    }

    public func setPendingFiles(_ files: [SelectedSubmissionFile], for taskId: String) {
        pendingSubmissionFiles[taskId] = files
    }

    public func addPendingFile(_ file: SelectedSubmissionFile, for taskId: String) {
        var files = pendingFiles(for: taskId)
        files.append(file)
        pendingSubmissionFiles[taskId] = files
    }

    public func removePendingFile(id: String, for taskId: String) {
        var files = pendingFiles(for: taskId)
        files.removeAll { $0.id == id }
        pendingSubmissionFiles[taskId] = files
    }

    public func clearPendingFiles(for taskId: String) {
        pendingSubmissionFiles.removeValue(forKey: taskId)
    }

    /// Submits task files and optional comments to Brightspace.
    /// In Demo Mode, simulates the submission cleanly without claiming real upload to LMS servers.
    @discardableResult
    public func submitTaskToBrightspace(
        taskId: String,
        comments: String?,
        files: [SelectedSubmissionFile]
    ) async throws -> BrightspaceSubmissionResult {
        let act = activity(id: taskId)
        let orgUnitId = act?.courseId ?? "course"
        let folderId = taskId

        let result = try await BrightspaceSubmissionService.shared.submit(
            orgUnitId: orgUnitId,
            folderId: folderId,
            comments: comments,
            files: files,
            isDemoMode: true
        )

        let fileSummary = files.map(\.name).joined(separator: ", ")
        let cleanComments = (comments ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let submissionText = cleanComments.isEmpty ? (fileSummary.isEmpty ? "Submitted via Niku" : fileSummary) : cleanComments

        persistedState.taskSubmissions[taskId] = TaskSubmissionRecord(
            activityId: taskId,
            submittedText: submissionText,
            attachmentLabel: fileSummary.isEmpty ? nil : fileSummary,
            submittedAt: referenceDate
        )
        persistedState.taskDrafts.removeValue(forKey: taskId)
        clearPendingFiles(for: taskId)
        persist()

        // Trigger live data synchronization / revalidation
        await synchronize(force: true)
        return result
    }

    // MARK: - Live Data Synchronization & Stale-While-Revalidate

    public var isDataFresh: Bool {
        guard let last = lastSyncTimestamp else { return false }
        return Date().timeIntervalSince(last) < freshnessWindow
    }

    public var freshnessText: String {
        guard let last = lastSyncTimestamp else { return "Not yet synced" }
        let elapsed = max(0, Date().timeIntervalSince(last))
        if elapsed < 45 {
            return "Updated just now"
        } else if elapsed < 105 {
            return "Updated 1m ago"
        } else {
            let mins = Int(elapsed / 60)
            return "Updated \(mins)m ago"
        }
    }

    public func setFreshnessWindow(_ seconds: TimeInterval) {
        freshnessWindow = seconds
    }

    public func setLastSyncTimestampForTesting(_ date: Date?) {
        lastSyncTimestamp = date
    }

    public func synchronize(force: Bool = false) async {
        if !force && isDataFresh {
            return
        }
        isSynchronizing = true
        // Quick asynchronous revalidation
        try? await Task.sleep(nanoseconds: 80_000_000)
        lastSyncTimestamp = Date()
        isSynchronizing = false
    }

    // MARK: - Deterministic Demo Mode Due Date Change Simulator

    public func simulateDueDateChange(activityId: String, newDueDate: Date) {
        if let idx = snapshot.activities.firstIndex(where: { $0.id == activityId }) {
            let act = snapshot.activities[idx]
            let updated = Activity(
                id: act.id,
                courseId: act.courseId,
                title: act.title,
                type: act.type,
                dueDate: newDueDate,
                instructions: act.instructions,
                pointsPossible: act.pointsPossible,
                locationOrMode: act.locationOrMode,
                rubricHighlights: act.rubricHighlights,
                brightspaceStatus: act.brightspaceStatus,
                starterDiscussionPosts: act.starterDiscussionPosts,
                quizTimeLimitMinutes: act.quizTimeLimitMinutes,
                quizAttemptsAllowed: act.quizAttemptsAllowed,
                referenceAttachments: act.referenceAttachments,
                requiresLockDownBrowser: act.requiresLockDownBrowser,
                quizWebURL: act.quizWebURL,
                gradeItemId: act.gradeItemId,
                submissionType: act.submissionType
            )
            snapshot.activities[idx] = updated
            lastSyncTimestamp = Date()
            invalidateTaskDataCaches()
            searchRevision &+= 1
            if searchSession.isActive {
                performSearch()
            }
            reconcileReminders()
        }
    }

    public func simulateDeterministicDeadlineShift(activityId: String? = nil, hours: Int = 24) {
        let targetId = activityId ?? snapshot.activities.first?.id
        guard let targetId, let act = snapshot.activities.first(where: { $0.id == targetId }) else { return }
        let newDate = calendar.date(byAdding: .hour, value: hours, to: act.dueDate) ?? act.dueDate.addingTimeInterval(TimeInterval(hours * 3600))
        simulateDueDateChange(activityId: targetId, newDueDate: newDate)
    }

    // MARK: - Direct Activity & Discussion Routing

    public func routeForActivity(taskId: String) -> AppRoute {
        if let act = snapshot.activities.first(where: { $0.id == taskId }) {
            if act.type == .discussion {
                if let topic = discussionTopic(id: taskId) {
                    if topic.threads.count == 1, let firstThread = topic.threads.first {
                        return .discussionThread(courseId: topic.courseId, topicId: topic.id, threadId: firstThread.id)
                    }
                    return .discussionTopic(courseId: topic.courseId, topicId: topic.id)
                } else {
                    return .courseDiscussions(courseId: act.courseId)
                }
            }
        }
        return .taskDetail(taskId: taskId)
    }

    // MARK: - Syllabus Resource Resolution

    public func syllabusItem(forCourseId courseId: String) -> ContentItem? {
        guard let course = course(id: courseId) else { return nil }
        if let syllabusId = course.syllabusContentId, let item = contentItem(id: syllabusId) {
            return item
        }
        let courseItems = contentItems(forCourseId: courseId)
        return courseItems.first { item in
            item.kind == .pdf && item.title.localizedCaseInsensitiveContains("syllabus")
        }
    }

    public func addDiscussionReply(activityId: String, body: String) {
        let trimmed = body.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let reply = DiscussionReply(
            activityId: activityId,
            authorName: config.studentProfile.fullName,
            body: trimmed,
            postedAt: referenceDate
        )
        var existing = persistedState.discussionReplies[activityId] ?? []
        existing.append(reply)
        persistedState.discussionReplies[activityId] = existing
        persist()
    }

    public func markNotificationRead(id: String) {
        persistedState.readNotificationIds.insert(id)
        persist()
    }

    public func markNotificationGroupRead(_ group: NotificationGroup) {
        for item in group.items {
            persistedState.readNotificationIds.insert(item.id)
        }
        persist()
    }

    public func markAllNotificationsRead() {
        for notification in snapshot.notifications {
            persistedState.readNotificationIds.insert(notification.id)
        }
        persist()
    }

    public func updateNotificationSettings(_ update: (inout NotificationSettings) -> Void) {
        var settings = persistedState.notificationSettings
        update(&settings)
        persistedState.notificationSettings = settings
        persist()
    }

    public func setHapticsEnabled(_ enabled: Bool) {
        persistedState.hapticsEnabled = enabled
        persist()
        if enabled {
            hapticService.trigger(.selection)
        }
    }

    @discardableResult
    public func triggerHaptic(_ event: HapticEvent) -> Bool {
        hapticService.trigger(event)
    }

    public func taskReminderOverride(for taskId: String) -> TaskReminderOverride {
        persistedState.taskReminderOverrides[taskId] ?? TaskReminderOverride()
    }

    public func updateTaskReminderOverride(taskId: String, _ update: (inout TaskReminderOverride) -> Void) {
        var current = persistedState.taskReminderOverrides[taskId] ?? TaskReminderOverride()
        update(&current)
        if !current.isMuted && current.customOffsetsMinutes == nil && current.exactReminderAt == nil {
            persistedState.taskReminderOverrides.removeValue(forKey: taskId)
        } else {
            persistedState.taskReminderOverrides[taskId] = current
        }
        persist()
    }

    public func clearTaskReminderOverride(taskId: String) {
        persistedState.taskReminderOverrides.removeValue(forKey: taskId)
        persist()
    }

    public func courseNotificationPreference(for courseId: String) -> CourseNotificationPreference {
        persistedState.courseNotificationPreferences[courseId] ?? .default
    }

    public func updateCourseNotificationPreference(courseId: String, _ update: (inout CourseNotificationPreference) -> Void) {
        var current = persistedState.courseNotificationPreferences[courseId] ?? .default
        update(&current)
        if current == .default {
            persistedState.courseNotificationPreferences.removeValue(forKey: courseId)
        } else {
            persistedState.courseNotificationPreferences[courseId] = current
        }
        persist()
    }

    @discardableResult
    public func snoozeTaskReminder(taskId: String, durationMinutes: Int, now: Date? = nil) -> SnoozeValidationResult {
        guard let task = plannerTaskItem(id: taskId) else {
            return .rejected(reason: "Activity not found.")
        }
        let effectiveNow = now ?? referenceDate
        let result = ReminderEngine.validateAndCreateSnooze(
            task: task,
            durationMinutes: durationMinutes,
            now: effectiveNow,
            settings: persistedState.notificationSettings,
            calendar: calendar
        )
        if case .scheduled(let record) = result {
            persistedState.snoozedReminders.removeAll { $0.taskId == taskId }
            persistedState.snoozedReminders.append(record)
            persist()
        }
        return result
    }

    public func cancelSnooze(id: String) {
        persistedState.snoozedReminders.removeAll { $0.id == id }
        persist()
    }

    public func updateTimeZone(_ timeZone: TimeZone) {
        calendar.timeZone = timeZone
        invalidateTaskDataCaches()
        reconcileReminders()
        syncWidgetSnapshot()
    }

    public func handleSignificantTimeChange(now: Date = Date(), newTimeZone: TimeZone = .current) {
        referenceDate = now
        calendar.timeZone = newTimeZone
        calendarSelectedDate = clampedCalendarDate(calendar.startOfDay(for: now), inWeekOffset: 0)
        invalidateTaskDataCaches()
        reconcileReminders(now: now)
        syncWidgetSnapshot()
    }

    public func clearCache() {
        persistedState.simulatedCacheBytes = 0
        persistedState.cacheClearedAt = referenceDate
        DiskCacheManager.clearDirectory(at: diskCacheDirectoryURL)
        diskCacheBytes = 0
        searchEngine.pdfIndex.clear()
        persist()
    }

    // MARK: - Universal Search, PDF Indexing & Spotlight (v0.2.1)

    public func externalEvent(id: String) -> ExternalEvent? {
        snapshot.externalEvents.first { $0.id == id }
    }

    public func allTopicsByCourseId() -> [String: [DiscussionTopic]] {
        var map: [String: [DiscussionTopic]] = [:]
        for course in snapshot.courses {
            map[course.id] = discussionTopics(forCourseId: course.id)
        }
        return map
    }

    public func openSearch(from originTab: AppTab) {
        searchSession.originTab = originTab
        if !searchSession.hasInitializedCourses {
            searchSession.filter.selectedCourseIds = Set(snapshot.courses.map(\.id))
            searchSession.hasInitializedCourses = true
        }
        searchSession.isActive = true
        performSearch()
    }

    /// Exits Search cleanly back to `originTab`. Clears active query while preserving session filter selections.
    public func closeSearch() {
        searchSession.isActive = false
        searchSession.filter.query = ""
        searchSession.scrollAnchorId = nil
        searchSession.results = []
    }

    public func updateSearchQuery(_ query: String) {
        searchSession.filter.query = query
        performSearch()
    }

    public func updateSearchFilter(_ mutate: (inout SearchFilter) -> Void) {
        mutate(&searchSession.filter)
        performSearch()
    }

    public func resetSearchFilters() {
        searchSession.filter = SearchFilter(
            query: searchSession.filter.query,
            category: .all,
            selectedCourseIds: Set(snapshot.courses.map(\.id)),
            termFilter: .all,
            completionFilter: .all
        )
        performSearch()
    }

    public func performSearch() {
        searchSession.results = searchEngine.search(
            filter: searchSession.filter,
            snapshot: snapshot,
            persistedState: persistedState,
            topicsByCourseId: allTopicsByCourseId(),
            hasUserPostedInTopic: { [weak self] topicId in
                self?.hasUserPosted(inTopic: topicId) ?? false
            },
            referenceDate: referenceDate,
            calendar: calendar
        )
    }

    public func recordRecentSearch(_ rawQuery: String) {
        let trimmed = rawQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        var entries = persistedState.recentSearches.filter {
            $0.query.caseInsensitiveCompare(trimmed) != .orderedSame
        }
        entries.insert(RecentSearchEntry(query: trimmed, timestamp: referenceDate), at: 0)
        if entries.count > 10 {
            entries = Array(entries.prefix(10))
        }
        persistedState.recentSearches = entries
        persist()
    }

    public func recordRecentlyOpened(from result: SearchResult) {
        let topicId: String?
        if case .route(let route) = result.navigationTarget {
            switch route {
            case .discussionTopic(_, let tId):
                topicId = tId
            case .discussionThread(_, let tId, _), .discussionThreadHighlighted(_, let tId, _, _):
                topicId = tId
            default:
                topicId = nil
            }
        } else {
            topicId = nil
        }

        let entry = RecentlyOpenedEntry(
            id: result.id,
            entityKind: result.entityKind,
            canonicalId: result.canonicalId,
            title: result.title,
            subtitle: result.subtitle,
            courseId: result.courseId,
            courseCode: result.courseCode,
            topicId: topicId,
            systemImage: result.systemImage,
            openedAt: referenceDate
        )
        var entries = persistedState.recentlyOpenedItems.filter { $0.id != entry.id }
        entries.insert(entry, at: 0)
        if entries.count > 10 {
            entries = Array(entries.prefix(10))
        }
        persistedState.recentlyOpenedItems = entries
        persist()
    }

    public func clearSearchHistory() {
        persistedState.recentSearches = []
        persistedState.recentlyOpenedItems = []
        persist()
    }

    public func sanitizedRecentlyOpenedItems() -> [RecentlyOpenedEntry] {
        SearchEngine.sanitizedRecentlyOpened(
            entries: persistedState.recentlyOpenedItems,
            snapshot: snapshot,
            topicsByCourseId: allTopicsByCourseId(),
            hasUserPostedInTopic: { [weak self] topicId in
                self?.hasUserPosted(inTopic: topicId) ?? false
            }
        )
    }

    public func setSpotlightIndexingEnabled(_ enabled: Bool) {
        persistedState.spotlightIndexingEnabled = enabled
        persist()
        syncSpotlightIndexIfEnabled()
    }

    public func syncSpotlightIndexIfEnabled() {
        spotlightSyncCoordinator?.rebuildIndex(from: snapshot, enabled: persistedState.spotlightIndexingEnabled)
    }

    /// Seeds curated demo local PDFs into `resourceCacheManager` ONLY when called from app UI startup
    /// (`MainTabView .task`) and ONLY when `cacheClearedAt == nil` in Demo Mode.
    /// Never called in `NikuStore.init` so unit tests measuring `diskCacheBytes` stay deterministic.
    public func seedDemoLocalPdfsIfNeeded() async {
        guard !hasSeededDemoPdfsThisLaunch else { return }
        hasSeededDemoPdfsThisLaunch = true

        #if os(iOS)
        if persistedState.cacheClearedAt == nil {
            for item in snapshot.contentItems where item.kind == .pdf && !item.simulateUnsupportedFormat {
                let course = course(id: item.courseId)
                let color = courseColor(for: item.courseId)
                let resource = ViewerResource.from(contentItem: item, course: course, color: color)
                if let managedURL = try? await resolveDemoPDFURL(for: resource) {
                    #if canImport(PDFKit)
                    PdfTextExtractor.extractAndIndex(
                        contentItemId: item.id,
                        courseId: item.courseId,
                        fileURL: managedURL,
                        into: searchEngine.pdfIndex
                    )
                    #endif
                }
            }
            await refreshStorageMetrics()
        } else {
            // Ensure disk-reconciled index drops anything cleared on disk
            await reconcilePdfIndexWithDisk()
        }
        #endif

        syncSpotlightIndexIfEnabled()
        if searchSession.isActive {
            performSearch()
        }
    }

    public func cachedResourceURL(for resource: ViewerResource, touchAccess: Bool = true) async -> URL? {
        let resolvedCourseId = resource.courseId ?? "general"
        return await resourceCacheManager.cachedFileURL(
            scope: scopeKey(forCourseId: resolvedCourseId),
            resourceId: resource.id,
            touchAccess: touchAccess
        )
    }

    #if os(iOS)
    public func resolveDemoPDFURL(for resource: ViewerResource) async throws -> URL {
        let resolvedCourseId = resource.courseId ?? "general"
        let scope = scopeKey(forCourseId: resolvedCourseId)
        let contentItemId = resource.id.hasPrefix("content:")
            ? String(resource.id.dropFirst("content:".count))
            : nil

        if let existingURL = await resourceCacheManager.cachedFileURL(
            scope: scope,
            resourceId: resource.id,
            touchAccess: true
        ) {
            if let contentItemId {
                #if canImport(PDFKit)
                if !searchEngine.pdfIndex.isUpToDate(contentItemId: contentItemId, fileURL: existingURL) {
                    PdfTextExtractor.extractAndIndex(
                        contentItemId: contentItemId,
                        courseId: resource.courseId,
                        fileURL: existingURL,
                        into: searchEngine.pdfIndex
                    )
                }
                #endif
            }
            return existingURL
        }

        let stagingDir = FileManager.default.temporaryDirectory
            .appendingPathComponent("NikuDemoStaging-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: stagingDir) }

        let tempFileURL = try DemoMediaCacheService.demoPDFURL(for: resource, cacheDirectory: stagingDir)
        let req = ResourceRequest(
            resourceId: resource.id,
            contentItemId: contentItemId,
            scope: scope,
            category: .documents,
            fileExtension: "pdf",
            versionToken: "v2",
            isPdf: true,
            isCourseArchived: isCourseArchived(resolvedCourseId),
            urlString: resource.urlString
        )
        let managedURL = try await resourceCacheManager.registerLocalFile(request: req, fileURL: tempFileURL)
        if let contentItemId {
            #if canImport(PDFKit)
            PdfTextExtractor.extractAndIndex(
                contentItemId: contentItemId,
                courseId: resource.courseId,
                fileURL: managedURL,
                into: searchEngine.pdfIndex
            )
            #endif
            if searchSession.isActive {
                performSearch()
            }
        }
        await refreshStorageMetrics()
        return managedURL
    }

    public func resolveDemoVideoURL(for resource: ViewerResource) async throws -> URL {
        let resolvedCourseId = resource.courseId ?? "general"
        let scope = scopeKey(forCourseId: resolvedCourseId)

        if let existingURL = await resourceCacheManager.cachedFileURL(
            scope: scope,
            resourceId: resource.id,
            touchAccess: true
        ) {
            return existingURL
        }

        let stagingDir = FileManager.default.temporaryDirectory
            .appendingPathComponent("NikuDemoStaging-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: stagingDir) }

        let tempFileURL = try await DemoMediaCacheService.demoVideoURL(for: resource, cacheDirectory: stagingDir)
        let req = ResourceRequest(
            resourceId: resource.id,
            contentItemId: nil,
            scope: scope,
            category: .videos,
            fileExtension: "mp4",
            versionToken: "v2",
            isPdf: false,
            isCourseArchived: isCourseArchived(resolvedCourseId),
            urlString: resource.urlString
        )
        let managedURL = try await resourceCacheManager.registerLocalFile(request: req, fileURL: tempFileURL)
        await refreshStorageMetrics()
        return managedURL
    }
    #endif

    public func handlePdfCached(contentItemId: String, courseId: String?, fileURL: URL) {
        #if canImport(PDFKit) && os(iOS)
        PdfTextExtractor.extractAndIndex(
            contentItemId: contentItemId,
            courseId: courseId,
            fileURL: fileURL,
            into: searchEngine.pdfIndex
        )
        #endif
        let resolvedCourseId = courseId ?? "general"
        let req = ResourceRequest(
            resourceId: "content:\(contentItemId)",
            contentItemId: contentItemId,
            scope: scopeKey(forCourseId: resolvedCourseId),
            category: .documents,
            fileExtension: "pdf",
            versionToken: "v2",
            isPdf: true,
            isCourseArchived: isCourseArchived(resolvedCourseId)
        )
        Task {
            _ = try? await resourceCacheManager.registerLocalFile(request: req, fileURL: fileURL)
            await refreshStorageMetrics()
        }
        refreshDiskCacheSize()
        if searchSession.isActive {
            performSearch()
        }
    }

    public func reconcilePdfIndexWithDisk() async {
        #if os(iOS)
        var validURLs: [String: URL] = [:]
        for item in snapshot.contentItems where item.kind == .pdf {
            let resourceId = "content:\(item.id)"
            if let managedURL = await resourceCacheManager.cachedFileURL(
                scope: scopeKey(forCourseId: item.courseId),
                resourceId: resourceId,
                touchAccess: false
            ) {
                validURLs[item.id] = managedURL
                continue
            }
            let sanitized = resourceId.replacingOccurrences(of: ":", with: "_")
            let expected = diskCacheDirectoryURL.appendingPathComponent("\(sanitized)-v2.pdf")
            if FileManager.default.fileExists(atPath: expected.path) {
                validURLs[item.id] = expected
            }
        }
        searchEngine.pdfIndex.reconcileWithDisk(validFileURLsByItemId: validURLs)
        #endif
    }

    public func resolveDeepLink(_ identifierOrURL: String) -> DeepLinkValidator.Resolution {
        DeepLinkValidator.resolve(
            identifierOrURL: identifierOrURL,
            snapshot: snapshot,
            personalTasks: persistedState.personalTasks,
            topicsByCourseId: allTopicsByCourseId(),
            hasUserPostedInTopic: { [weak self] topicId in
                self?.hasUserPosted(inTopic: topicId) ?? false
            }
        )
    }

    // MARK: - v0.2.4 Siri & System Shortcuts

    public func setSystemShortcutsEnabled(_ enabled: Bool) {
        persistedState.systemShortcutsEnabled = enabled
        persist()
        onSyncSystemShortcuts?(enabled)
    }

    public func systemActionContext(isDeviceLocked: Bool = false) -> SystemActionContext {
        SystemActionContext(
            referenceDate: referenceDate,
            calendar: calendar,
            isDeviceLocked: isDeviceLocked,
            hideSensitiveLockScreenDetails: persistedState.notificationSettings.hideSensitiveLockScreenDetails,
            systemShortcutsEnabled: persistedState.systemShortcutsEnabled,
            hasActiveLockDownOrQuiz: hasActiveLockDownOrQuiz
        )
    }

    public func queryDueToday(isDeviceLocked: Bool = false) -> SystemAcademicQueryResult {
        systemActionEngine.queryDueToday(
            plannerTasks: allPlannerTasks(includeArchivedTerms: false),
            context: systemActionContext(isDeviceLocked: isDeviceLocked)
        )
    }

    public func queryDueTomorrow(isDeviceLocked: Bool = false) -> SystemAcademicQueryResult {
        systemActionEngine.queryDueTomorrow(
            plannerTasks: allPlannerTasks(includeArchivedTerms: false),
            context: systemActionContext(isDeviceLocked: isDeviceLocked)
        )
    }

    public func queryNextDeadline(isDeviceLocked: Bool = false) -> SystemAcademicQueryResult {
        systemActionEngine.queryNextDeadline(
            plannerTasks: allPlannerTasks(includeArchivedTerms: false),
            context: systemActionContext(isDeviceLocked: isDeviceLocked)
        )
    }

    public func queryOverdueAssignments(isDeviceLocked: Bool = false) -> SystemAcademicQueryResult {
        systemActionEngine.queryOverdueAssignments(
            plannerTasks: allPlannerTasks(includeArchivedTerms: false),
            context: systemActionContext(isDeviceLocked: isDeviceLocked)
        )
    }

    public func queryUnreadUpdatesCount(isDeviceLocked: Bool = false) -> SystemAcademicQueryResult {
        systemActionEngine.queryUnreadUpdatesCount(
            unreadCount: unreadNotificationsCount,
            context: systemActionContext(isDeviceLocked: isDeviceLocked)
        )
    }

    public func resolveCourseForShortcut(_ query: String) -> SystemCourseResolution {
        systemActionEngine.resolveCourse(
            query: query,
            courses: currentTermCourses.isEmpty ? snapshot.courses : currentTermCourses,
            context: systemActionContext()
        )
    }

    public func prepareSearchFromShortcut(query: String?) -> SystemSearchActionResult {
        systemActionEngine.prepareSearch(query: query, context: systemActionContext())
    }

    public func preparePersonalTaskFromShortcut(
        title: String,
        description: String? = nil,
        dueDate: Date? = nil
    ) -> SystemPersonalTaskPreparation {
        systemActionEngine.preparePersonalTask(
            title: title,
            description: description,
            dueDate: dueDate,
            context: systemActionContext()
        )
    }

    public func commitPersonalTaskFromShortcut(
        request: PendingPersonalTaskRequest,
        confirmed: Bool
    ) -> SystemPersonalTaskCommitResult {
        systemActionEngine.commitPersonalTask(
            request: request,
            confirmed: confirmed,
            context: systemActionContext()
        ) { title, description, dueDate in
            addPersonalTask(title: title, description: description, dueDate: dueDate)
        }
    }

    public func resolveSystemShortcutDeepLink(_ urlString: String) -> DeepLinkValidator.Resolution {
        guard persistedState.systemShortcutsEnabled else {
            return .unavailable(title: "Shortcuts Disabled", message: SystemActionEngine.disabledMessage)
        }
        guard !hasActiveLockDownOrQuiz else {
            return .unavailable(title: "Assessment Active", message: SystemActionEngine.lockDownBlockedMessage)
        }
        return resolveDeepLink(urlString)
    }

    // MARK: - Private Helpers

    private func clampedCalendarDate(_ date: Date, inWeekOffset offset: Int) -> Date {
        let normalized = calendar.startOfDay(for: date)
        guard !persistedState.calendarShowWeekends,
              calendar.isDateInWeekend(normalized) else {
            return normalized
        }
        let week = calendarWeekDays(weekOffset: offset)
        let visibleWeekdays = week.filter { !calendar.isDateInWeekend($0.date) }
        return visibleWeekdays.min(by: { lhs, rhs in
            abs(lhs.date.timeIntervalSince(normalized)) < abs(rhs.date.timeIntervalSince(normalized))
        })?.date ?? normalized
    }

    private func startOfWeek(for date: Date) -> Date {
        let start = calendar.startOfDay(for: date)
        let weekday = calendar.component(.weekday, from: start)
        let offset = (weekday - calendar.firstWeekday + 7) % 7
        return calendar.date(byAdding: .day, value: -offset, to: start) ?? start
    }

    private func persist() {
        invalidateTaskDataCaches()
        searchRevision &+= 1
        if searchSession.isActive {
            performSearch()
        }
        reconcileReminders()
        syncWidgetSnapshot()
        persistImmediate()
    }

    public func syncWidgetSnapshot(reloadTimelines: Bool = true) {
        let widgetSnapshot = WidgetSnapshotBuilder.build(
            snapshot: snapshot,
            plannerTasks: allPlannerTasks(includeArchivedTerms: false),
            persistedState: persistedState,
            referenceDate: referenceDate,
            calendar: calendar
        )
        latestWidgetSnapshot = widgetSnapshot
        widgetSnapshotStore.saveSnapshot(widgetSnapshot)
        if reloadTimelines {
            WidgetTimelineReloader.reloadAllTimelines()
        }
    }
}
