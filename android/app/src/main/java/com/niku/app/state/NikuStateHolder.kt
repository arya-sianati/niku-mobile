package com.niku.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.niku.app.data.AcademicDataProvider
import com.niku.app.data.AcademicSnapshot
import com.niku.app.data.AcademicUpdateDeliverySpec
import com.niku.app.data.BrightspaceDropboxService
import com.niku.app.data.DemoBrightspaceDropboxService
import com.niku.app.data.DropboxSubmissionRequest
import com.niku.app.data.DropboxSubmissionResponse
import com.niku.app.data.LocalReminderPreview
import com.niku.app.data.PersistedStateCodec
import com.niku.app.data.PersistenceStore
import com.niku.app.data.ReconciledReminderSchedule
import com.niku.app.data.ReminderPlanResult
import com.niku.app.data.ReminderScheduler
import com.niku.app.data.ScheduledNotificationSpec
import com.niku.app.data.SnoozeEvaluation
import com.niku.app.data.storage.CacheScopeKey
import com.niku.app.data.storage.ClearCacheResult
import com.niku.app.data.storage.DiskSpaceProvider
import com.niku.app.data.storage.FakeDiskSpaceProvider
import com.niku.app.data.storage.IntelligentResourceCacheManager
import com.niku.app.data.storage.MutableFakeNetworkMonitor
import com.niku.app.data.storage.NetworkMonitor
import com.niku.app.data.storage.ResourceStreamPayload
import com.niku.app.data.storage.ResourceTransferException
import com.niku.app.data.storage.ResourceTransferRequest
import com.niku.app.data.storage.ResourceTransport
import com.niku.app.data.storage.StorageBreakdown
import com.niku.app.data.storage.TransferFailureReason
import com.niku.app.model.DataStorageSettings
import com.niku.app.model.MaxCacheTier
import com.niku.app.model.ResourceCategory
import com.niku.app.model.AcademicNotification
import com.niku.app.model.AcademicTask
import com.niku.app.model.Announcement
import com.niku.app.model.AppearanceMode
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.ContentItem
import com.niku.app.model.ContentType
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.CourseModule
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.CourseMoreToolsBundle
import com.niku.app.model.CourseNotificationPreference
import com.niku.app.model.DeepLinkTarget
import com.niku.app.model.DiscussionDraft
import com.niku.app.model.DiscussionPostReply
import com.niku.app.model.DiscussionReply
import com.niku.app.model.DiscussionThread
import com.niku.app.model.DiscussionTopic
import com.niku.app.model.ExternalEvent
import com.niku.app.model.GradableActivityStatus
import com.niku.app.model.GradeCategoryWeight
import com.niku.app.model.GradeClassStats
import com.niku.app.model.GradeItem
import com.niku.app.model.InstitutionConfig
import com.niku.app.model.NotificationFilterMode
import com.niku.app.model.NotificationGroup
import com.niku.app.model.NotificationSettings
import com.niku.app.model.PersistedAppState
import com.niku.app.model.PlannerSegment
import com.niku.app.model.ResolvedClassSession
import com.niku.app.model.SelectedSubmissionFile
import com.niku.app.model.SubmissionType
import com.niku.app.model.TaskAttachment
import com.niku.app.model.TaskKind
import com.niku.app.model.TaskReminderOverride
import com.niku.app.model.TaskSubmissionRecord
import com.niku.app.model.Term
import com.niku.app.model.TodoGrouping
import com.niku.app.model.UpdatesFilter
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.search.DeepLinkValidationResult
import com.niku.app.search.NikuSearchEngine
import com.niku.app.search.PdfSearchIndexCoordinator
import com.niku.app.search.PdfTextExtractor
import com.niku.app.search.RecentSearchEntry
import com.niku.app.search.RecentlyOpenedEntry
import com.niku.app.search.SearchCategory
import com.niku.app.search.SearchCompletionFilter
import com.niku.app.search.SearchDeepLinkValidator
import com.niku.app.shortcuts.SystemActionEngine
import com.niku.app.shortcuts.SystemShortcutDeepLink
import com.niku.app.shortcuts.SystemShortcutRoute
import com.niku.app.search.SearchOrigin
import com.niku.app.search.SearchResult
import com.niku.app.search.SearchRouteTarget
import com.niku.app.search.SearchSessionState
import com.niku.app.search.SearchSettingsDestination
import com.niku.app.search.SearchTermFilter
import com.niku.app.util.Clock
import com.niku.app.widgets.WidgetDeepLinkRouter
import com.niku.app.widgets.WidgetDeepLinkTarget
import com.niku.app.widgets.WidgetRouteValidationResult
import java.io.File
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import com.niku.app.util.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class AppTab(val label: String) {
    HOME("Home"),
    COURSES("Courses"),
    PLANNER("Planner"),
    UPDATES("Updates"),
    SETTINGS("Settings")
}

enum class CourseSection(val label: String) {
    OVERVIEW("Overview"),
    CONTENT("Content"),
    ACTIVITIES("Activities"),
    GRADES("Grades"),
    MORE("More")
}

enum class ActivityFilter(val label: String) {
    ALL("All Activities"),
    INCOMPLETE("Incomplete Only"),
    ASSIGNMENTS("Assignments"),
    DISCUSSIONS("Discussions"),
    QUIZZES("Quizzes"),
    EXAMS("Exams"),
    PROJECTS("Projects")
}

data class GradableActivityRow(
    val id: String,
    val title: String,
    val categoryName: String,
    val taskId: String?,
    val status: GradableActivityStatus,
    val pointsEarned: Double?,
    val pointsPossible: Double?,
    val dueOrGradedAtMillis: Long?,
    val feedback: String?,
    val classStatsPermitted: Boolean,
    val classStats: GradeClassStats?,
    val statsRestrictionNote: String?
)

data class TodoGroupSection(
    val title: String,
    val accentColorToken: CourseColorToken?,
    val tasks: List<AcademicTask>
)

data class TodaySummary(
    val dueTodayCount: Int,
    val overdueCount: Int,
    val remainingClassesCount: Int,
    val unreadUpdatesCount: Int,
    val completedTodayCount: Int = 0
)

enum class CourseGradesSection {
    OVERALL_GRADE,
    GRADABLE_ACTIVITIES,
    CLASS_STATISTICS,
    ANALYSIS
}

data class CourseGradeAnalysis(
    val weights: List<GradeCategoryWeight>,
    val gradedRows: List<GradableActivityRow>,
    val assessedWeightPercent: Double,
    val remainingWeightPercent: Double,
    val pendingCategories: List<String>,
    val strongestCategory: GradeCategoryWeight?,
    val lowestCategory: GradeCategoryWeight?,
    val permittedClassAveragePercent: Double?
)

data class SearchCourseAnchor(
    val courseId: String,
    val section: CourseSection,
    val showingCourseInfo: Boolean,
    val activeMoreToolKind: CourseMoreToolKind?,
    val activeDiscussionTopicId: String?,
    val activeDiscussionThreadId: String?,
    val activeAnnouncementId: String?,
    val activeContentModuleId: String?,
    val activeContentSubmoduleId: String?
)

data class SearchReturnContext(
    val origin: SearchOrigin,
    val launchedTab: AppTab,
    val launchedCourseAnchor: SearchCourseAnchor? = null,
    val launchedTaskId: String? = null,
    val launchedViewerId: String? = null,
    val launchedSettingsDestination: SearchSettingsDestination? = null,
    val launchedExternalEventId: String? = null
)

/**
 * Unidirectional state holder separating all academic logic, filtering, grouping,
 * scheduling, viewer sessions, and JSON persistence from Jetpack Compose UI.
 */
class NikuStateHolder(
    private val dataProvider: AcademicDataProvider,
    private val persistenceStore: PersistenceStore,
    private val clock: Clock = SystemClock,
    timeZone: TimeZone = DateMath.defaultTimeZone(),
    val coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    onViewerSessionRemoved: (String) -> Unit = {},
    pdfIndexStorageFile: File? = null,
    resourceCacheRoot: File? = null,
    networkMonitor: NetworkMonitor? = null,
    diskSpaceProvider: DiskSpaceProvider? = null,
    resourceTransport: ResourceTransport? = null,
    private val onSpotlightSyncRequested: ((AcademicSnapshot, Boolean) -> Unit)? = null,
    private val onRemindersReconciled: ((ReconciledReminderSchedule) -> Unit)? = null,
    private val onAcademicUpdatesToDeliver: ((List<AcademicUpdateDeliverySpec>) -> Unit)? = null,
    private val onWidgetSyncRequested: ((AcademicSnapshot, PersistedAppState, Long, TimeZone) -> Unit)? = null
) {
    var timeZone: TimeZone = timeZone
        private set
    // --- Discussion Draft Debounced Persistence & Ordered Writing ---
    private var draftDebounceJob: Job? = null
    private val writeGeneration = AtomicLong(0L)
    @Volatile private var lastPersistedGeneration = 0L
    private val persistenceLock = Any()

    var draftDebounceDelayMillis: Long = 300L

    val encodeCount = AtomicInteger(0)
    val persistenceWriteCount = AtomicInteger(0)

    fun hasPendingDraftPersist(): Boolean = writeGeneration.get() > lastPersistedGeneration

    fun scheduleDebouncedDraftPersist(delayMillis: Long = draftDebounceDelayMillis) {
        synchronized(persistenceLock) {
            val currentToken = writeGeneration.incrementAndGet()
            draftDebounceJob?.cancel()
            draftDebounceJob = coroutineScope.launch {
                delay(delayMillis)
                val stateSnapshot = persisted
                val encoded = withContext(Dispatchers.Default) {
                    encodeCount.incrementAndGet()
                    PersistedStateCodec.encode(stateSnapshot)
                }
                synchronized(persistenceLock) {
                    if (currentToken >= writeGeneration.get()) {
                        persistenceWriteCount.incrementAndGet()
                        persistenceStore.writeString(PersistedStateCodec.STORAGE_KEY, encoded)
                        lastPersistedGeneration = currentToken
                    }
                }
            }
        }
    }

    fun flushPendingDrafts() {
        synchronized(persistenceLock) {
            draftDebounceJob?.cancel()
            draftDebounceJob = null
            if (writeGeneration.get() > lastPersistedGeneration) {
                val token = writeGeneration.incrementAndGet()
                val stateSnapshot = persisted
                encodeCount.incrementAndGet()
                val encoded = PersistedStateCodec.encode(stateSnapshot)
                persistenceWriteCount.incrementAndGet()
                persistenceStore.writeString(PersistedStateCodec.STORAGE_KEY, encoded)
                lastPersistedGeneration = token
            }
        }
    }

    fun flushPendingPersist() = flushPendingDrafts()
    private val launchMillis: Long = clock.nowMillis()
    val launchToday: DayKey = DateMath.dayKeyFor(launchMillis, timeZone)
    val calendarWeekAnchorStart: DayKey = DateMath.weekStartSunday(launchToday, timeZone)

    var snapshot: AcademicSnapshot by mutableStateOf(dataProvider.loadSnapshot(launchMillis))
        private set
    val institution: InstitutionConfig get() = snapshot.institution

    // --- Stale-While-Revalidate Sync Configuration & State ---
    var freshnessWindowMillis: Long = 90_000L // 1.5 min freshness window (1-2 min range)
    var lastSyncTimestampMillis: Long by mutableStateOf(launchMillis)
        private set
    var isRevalidating: Boolean by mutableStateOf(false)
        private set

    // --- Native Assignment Upload Draft Files (preserved across navigation) ---
    private val draftFilesByTask = mutableStateMapOf<String, List<SelectedSubmissionFile>>()

    val dropboxService: BrightspaceDropboxService = DemoBrightspaceDropboxService()

    val viewerManager = ViewerSessionManager(
        onSessionRemoved = { sessionId ->
            onViewerSessionRemoved(sessionId)
            coroutineScope.launch {
                resourceCacheManager?.cleanupRevokedIfUnprotected()
            }
        }
    )

    val pdfSearchIndexCoordinator = PdfSearchIndexCoordinator(
        indexStorageFile = pdfIndexStorageFile
    )

    val resourceCacheManager: IntelligentResourceCacheManager? = resourceCacheRoot?.let { root ->
        IntelligentResourceCacheManager(
            cacheRoot = root,
            transport = resourceTransport ?: object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload {
                    throw ResourceTransferException(
                        TransferFailureReason.TRANSIENT,
                        "No remote transport configured for ${request.resourceId}"
                    )
                }
            },
            networkMonitor = networkMonitor ?: MutableFakeNetworkMonitor(),
            diskSpaceProvider = diskSpaceProvider ?: FakeDiskSpaceProvider(),
            settingsProvider = { persisted.dataStorageSettings },
            protectedResourceIdsProvider = ::protectedResourceIds,
            onPdfInvalidated = { docId ->
                pdfSearchIndexCoordinator.invalidate(docId)
                recomputeSearchIfActive()
            },
            onPdfCommitted = { _, _ ->
                recomputeSearchIfActive()
            }
        )
    }

    fun protectedResourceIds(): Set<String> =
        viewerManager.sessions
            .filter { it.kind != ViewerKind.DISCUSSION_DRAFT }
            .mapTo(linkedSetOf()) { it.id }

    var searchSession by mutableStateOf(SearchSessionState())
        private set

    var searchReturnContext by mutableStateOf<SearchReturnContext?>(null)
        private set

    var highlightedDiscussionPostId by mutableStateOf<String?>(null)
        private set

    var activeExternalEvent by mutableStateOf<ExternalEvent?>(null)
        private set

    var activeSettingsDestination by mutableStateOf<SearchSettingsDestination?>(null)
        private set

    var showAddPersonalTaskSheet by mutableStateOf(false)
        private set

    var spotlightSyncVersion by mutableStateOf(0L)
        private set

    var persisted by mutableStateOf(
        PersistedStateCodec.decode(persistenceStore.readString(PersistedStateCodec.STORAGE_KEY))
    )
        private set

    init {
        // Register any persisted non-blank discussion drafts into viewerManager
        persisted.discussionDraftRecords.values.filter { it.text.isNotBlank() }.forEach { draft ->
            val course = courseById(draft.courseId)
            val thread = discussionThreadById(draft.threadId)
            val colorToken = courseColor(draft.courseId)
            val courseCode = course?.code ?: draft.courseId.uppercase()
            val threadTitle = thread?.title ?: "Discussion Thread"
            val item = ViewerItem(
                id = draft.key,
                title = "Reply draft · $courseCode",
                subtitle = threadTitle,
                kind = ViewerKind.DISCUSSION_DRAFT,
                courseColorToken = colorToken,
                sourceReference = draft.key,
                draftText = draft.text,
                courseId = draft.courseId,
                topicId = draft.topicId,
                threadId = draft.threadId,
                replyTargetId = draft.replyTargetId,
                replyTargetAuthor = draft.replyTargetAuthor
            )
            viewerManager.registerDiscussionDraft(item)
        }
        // Cleanly migrate historical update catalog without replaying notifications
        if (!persisted.deliveredUpdateIdsInitialized) {
            persisted = persisted.copy(
                deliveredUpdateIds = persisted.deliveredUpdateIds + snapshot.notifications.map { it.id },
                deliveredUpdateIdsInitialized = true
            )
        }
        // Revalidate any persisted snoozes on launch
        if (persisted.snoozedReminders.isNotEmpty()) {
            val pruned = pruneSnoozesForState(snapshot, persisted)
            if (pruned != persisted.snoozedReminders) {
                persisted = persisted.copy(snoozedReminders = pruned)
            }
        }
    }

    // --- Session-scoped navigation & transient states ---
    var selectedTab by mutableStateOf(AppTab.HOME)
        private set

    // Calendar selected date persists within session across tabs, RESETS to Today on fresh launch.
    var calendarSelectedDate by mutableStateOf(clampedCalendarDate(launchToday))
        private set

    // Updates filter persists within session across tabs, RESETS to Unread on fresh launch.
    var updatesFilter by mutableStateOf(UpdatesFilter.UNREAD)
        private set

    // Planner selected segment comes from persisted state (PERSISTS across launches!).
    val plannerSegment: PlannerSegment
        get() = persisted.plannerLastSegment

    var selectedCourseId by mutableStateOf<String?>(null)
        private set

    var selectedCourseSection by mutableStateOf(CourseSection.OVERVIEW)
        private set

    var showingCourseInfo by mutableStateOf(false)
        private set

    var showingAnnouncementsSheet by mutableStateOf(false)
        private set

    var activeMoreToolKind by mutableStateOf<CourseMoreToolKind?>(null)
    var activeDiscussionTopicId by mutableStateOf<String?>(null)
    var activeDiscussionThreadId by mutableStateOf<String?>(null)
    var activeDiscussionReplyTargetId by mutableStateOf<String?>(null)
    var activeAnnouncementId by mutableStateOf<String?>(null)
        private set

    var activeTaskId by mutableStateOf<String?>(null)
        private set

    var highlightedContentItemId by mutableStateOf<String?>(null)
        private set

    var activeContentModuleId by mutableStateOf<String?>(null)
        private set

    var activeContentSubmoduleId by mutableStateOf<String?>(null)
        private set

    var activeReminderPreview by mutableStateOf<LocalReminderPreview?>(null)
        private set

    var statusBannerMessage by mutableStateOf<String?>(null)
        private set

    fun nowMillis(): Long = clock.nowMillis()

    fun currentToday(): DayKey = DateMath.dayKeyFor(nowMillis(), timeZone)

    // --- Navigation ---

    fun selectTab(tab: AppTab) {
        if (tab != selectedTab) {
            flushPendingDrafts()
        }
        selectedTab = tab
        if (tab == AppTab.PLANNER) triggerSyncIfStale("OPEN_PLANNER")
        if (tab == AppTab.UPDATES) triggerSyncIfStale("OPEN_UPDATES")
    }

    fun openPlanner(segment: PlannerSegment) {
        selectedTab = AppTab.PLANNER
        selectPlannerSegment(segment)
        triggerSyncIfStale("OPEN_PLANNER")
    }

    fun openCourse(
        courseId: String,
        section: CourseSection = CourseSection.OVERVIEW,
        contentItemId: String? = null
    ) {
        selectedCourseId = courseId
        selectedCourseSection = section
        highlightedContentItemId = contentItemId
        activeContentModuleId = null
        activeContentSubmoduleId = null
        if (contentItemId != null) {
            for (mod in modulesForCourse(courseId)) {
                if (mod.directItems.any { it.id == contentItemId }) {
                    activeContentModuleId = mod.id
                    break
                }
                val matchingSub = mod.submodules.firstOrNull { sub ->
                    sub.items.any { it.id == contentItemId }
                }
                if (matchingSub != null) {
                    activeContentModuleId = mod.id
                    activeContentSubmoduleId = matchingSub.id
                    break
                }
            }
        }
        showingCourseInfo = false
        showingAnnouncementsSheet = false
        activeMoreToolKind = null
        activeTaskId = null
        selectedTab = AppTab.COURSES
        triggerSyncIfStale("OPEN_COURSE")
    }

    fun closeCourse() {
        flushPendingDrafts()
        selectedCourseId = null
        showingCourseInfo = false
        showingAnnouncementsSheet = false
        activeMoreToolKind = null
        activeDiscussionTopicId = null
        activeDiscussionThreadId = null
        activeDiscussionReplyTargetId = null
        highlightedDiscussionPostId = null
        activeAnnouncementId = null
        highlightedContentItemId = null
        activeContentModuleId = null
        activeContentSubmoduleId = null
        consumeSearchReturnIfCourseClosed()
    }

    fun selectCourseSection(section: CourseSection) {
        selectedCourseSection = section
        activeMoreToolKind = null
        activeAnnouncementId = null
        if (section != CourseSection.CONTENT) {
            highlightedContentItemId = null
            activeContentModuleId = null
            activeContentSubmoduleId = null
        }
    }

    fun openContentModule(moduleId: String?) {
        activeContentModuleId = moduleId
        activeContentSubmoduleId = null
    }

    fun openContentSubmodule(moduleId: String, submoduleId: String?) {
        activeContentModuleId = moduleId
        activeContentSubmoduleId = submoduleId
    }

    fun navigateCourseBack(): Boolean {
        if (matchesLaunchedCourseAnchor()) {
            returnFromSearchDestination()
            return true
        }
        if (showingCourseInfo) {
            closeCourseInfo()
            return true
        }
        if (activeMoreToolKind == CourseMoreToolKind.ANNOUNCEMENTS) {
            if (activeAnnouncementId != null) {
                activeAnnouncementId = null
                return true
            }
            closeMoreTool()
            return true
        }
        if (activeMoreToolKind == CourseMoreToolKind.DISCUSSIONS) {
            flushPendingDrafts()
            if (activeDiscussionThreadId != null) {
                activeDiscussionThreadId = null
                activeDiscussionReplyTargetId = null
                highlightedDiscussionPostId = null
                return true
            }
            if (activeDiscussionTopicId != null) {
                activeDiscussionTopicId = null
                return true
            }
            closeMoreTool()
            return true
        }
        if (activeMoreToolKind != null) {
            closeMoreTool()
            return true
        }
        if (selectedCourseSection == CourseSection.CONTENT) {
            if (activeContentSubmoduleId != null) {
                activeContentSubmoduleId = null
                return true
            }
            if (activeContentModuleId != null) {
                activeContentModuleId = null
                return true
            }
        }
        if (selectedCourseId != null) {
            closeCourse()
            return true
        }
        return false
    }

    fun openMoreTool(kind: CourseMoreToolKind) {
        activeMoreToolKind = kind
    }

    fun closeMoreTool() {
        flushPendingDrafts()
        if (matchesLaunchedCourseAnchor() && activeMoreToolKind != null) {
            returnFromSearchDestination()
            return
        }
        activeMoreToolKind = null
        activeDiscussionTopicId = null
        activeDiscussionThreadId = null
        activeDiscussionReplyTargetId = null
        highlightedDiscussionPostId = null
        activeAnnouncementId = null
    }

    fun openCourseDiscussions(courseId: String, topicId: String? = null, threadId: String? = null) {
        if (selectedCourseId != courseId || activeDiscussionTopicId != topicId || activeDiscussionThreadId != threadId) {
            flushPendingDrafts()
        }
        openCourse(courseId, CourseSection.MORE)
        openMoreTool(CourseMoreToolKind.DISCUSSIONS)
        activeDiscussionTopicId = topicId
        activeDiscussionThreadId = threadId
    }

    fun selectDiscussionTopic(topicId: String?) {
        if (activeDiscussionTopicId != topicId) {
            flushPendingDrafts()
        }
        activeDiscussionTopicId = topicId
        activeDiscussionThreadId = null
        highlightedDiscussionPostId = null
    }

    fun selectDiscussionThread(threadId: String?) {
        if (activeDiscussionThreadId != threadId) {
            flushPendingDrafts()
        }
        activeDiscussionThreadId = threadId
        highlightedDiscussionPostId = null
    }

    fun closeDiscussionThread() {
        flushPendingDrafts()
        if (matchesLaunchedCourseAnchor() && activeDiscussionThreadId != null) {
            returnFromSearchDestination()
            return
        }
        activeDiscussionThreadId = null
        highlightedDiscussionPostId = null
    }

    fun closeDiscussionTopic() {
        flushPendingDrafts()
        if (matchesLaunchedCourseAnchor() && activeDiscussionTopicId != null && activeDiscussionThreadId == null) {
            returnFromSearchDestination()
            return
        }
        activeDiscussionTopicId = null
        activeDiscussionThreadId = null
        highlightedDiscussionPostId = null
    }

    fun openCourseInfo() {
        showingCourseInfo = true
    }

    fun closeCourseInfo() {
        if (matchesLaunchedCourseAnchor() && showingCourseInfo) {
            returnFromSearchDestination()
            return
        }
        showingCourseInfo = false
    }

    fun isAnnouncementRead(announcement: Announcement): Boolean {
        return (announcement.id in persisted.readAnnouncementIds) || announcement.isRead
    }

    fun markAnnouncementAsRead(announcementId: String) {
        if (announcementId !in persisted.readAnnouncementIds) {
            updatePersisted { copy(readAnnouncementIds = readAnnouncementIds + announcementId) }
        }
    }

    fun openCourseAnnouncements(courseId: String, announcementId: String? = null) {
        openCourse(courseId, CourseSection.MORE)
        openMoreTool(CourseMoreToolKind.ANNOUNCEMENTS)
        activeAnnouncementId = announcementId
        if (announcementId != null) {
            markAnnouncementAsRead(announcementId)
        }
    }

    fun openCourseAnnouncementDetail(courseId: String, announcementId: String) {
        openCourseAnnouncements(courseId, announcementId)
    }

    fun closeAnnouncementDetail() {
        if (matchesLaunchedCourseAnchor() && activeAnnouncementId != null) {
            returnFromSearchDestination()
            return
        }
        activeAnnouncementId = null
    }

    fun openAnnouncementsSheet() {
        showingAnnouncementsSheet = true
    }

    fun closeAnnouncementsSheet() {
        showingAnnouncementsSheet = false
    }

    fun openTaskDetail(taskId: String) {
        val task = taskById(taskId)
        // Discussion navigation cleanup: Direct navigation to topic/thread
        if (task != null && task.kind == TaskKind.DISCUSSION && task.courseId != null) {
            val topic = snapshot.discussionTopics.firstOrNull { it.linkedTaskId == task.id }
                ?: snapshot.discussionTopics.firstOrNull { it.courseId == task.courseId && it.title.equals(task.title, ignoreCase = true) }
                ?: snapshot.discussionTopics.firstOrNull { it.courseId == task.courseId }
            if (topic != null) {
                openCourseDiscussions(task.courseId, topicId = topic.id)
            } else {
                openCourseDiscussions(task.courseId)
            }
            return
        }
        activeTaskId = taskId
        triggerSyncIfStale("OPEN_TASK")
    }

    fun closeTaskDetail() {
        activeTaskId = null
        val ctx = searchReturnContext
        if (ctx != null && ctx.launchedTaskId != null) {
            returnFromSearchDestination()
        }
    }

    fun clearHighlightedContentItem() {
        highlightedContentItemId = null
    }

    fun dismissReminderPreview() {
        activeReminderPreview = null
    }

    fun clearStatusBanner() {
        statusBannerMessage = null
    }

    fun navigateDeepLink(target: DeepLinkTarget) {
        when (target) {
            is DeepLinkTarget.Home -> {
                activeTaskId = null
                selectedCourseId = null
                selectedTab = AppTab.HOME
            }
            is DeepLinkTarget.CourseOverview -> openCourse(target.courseId, CourseSection.OVERVIEW)
            is DeepLinkTarget.CourseContent -> openCourse(target.courseId, CourseSection.CONTENT, target.contentItemId)
            is DeepLinkTarget.CourseActivities -> {
                openCourse(target.courseId, CourseSection.ACTIVITIES)
                if (target.activityId != null) {
                    openTaskDetail(target.activityId)
                }
            }
            is DeepLinkTarget.CourseGrades -> {
                openCourse(target.courseId, CourseSection.GRADES)
                triggerSyncIfStale("OPEN_GRADES")
            }
            is DeepLinkTarget.CourseAnnouncements -> {
                openCourseAnnouncements(target.courseId, target.announcementId)
            }
            is DeepLinkTarget.CourseDiscussion -> {
                openCourseDiscussions(target.courseId, target.topicId, target.threadId)
            }
            is DeepLinkTarget.TaskDetail -> {
                openTaskDetail(target.taskId)
            }
        }
    }

    // --- Stale-While-Revalidate Sync & Due Date Simulator ---

    fun freshnessLabel(): String {
        if (isRevalidating) return "Updating..."
        val elapsed = (nowMillis() - lastSyncTimestampMillis).coerceAtLeast(0L)
        return when {
            elapsed < 60_000L -> "Updated just now"
            elapsed < 120_000L -> "Updated 1m ago"
            elapsed < 3_600_000L -> "Updated ${elapsed / 60_000L}m ago"
            else -> "Updated ${elapsed / 3_600_000L}h ago"
        }
    }

    fun triggerSyncIfStale(trigger: String, force: Boolean = false) {
        val now = nowMillis()
        if (force || (now - lastSyncTimestampMillis > freshnessWindowMillis)) {
            isRevalidating = true
            // In Demo Mode, revalidation touches provider and refreshes timestamp without blocking UI
            lastSyncTimestampMillis = now
            isRevalidating = false
        }
    }

    fun onAppForeground() {
        triggerSyncIfStale("LAUNCH_FOREGROUND")
    }

    fun manualRefresh() {
        triggerSyncIfStale("MANUAL_PULL_TO_REFRESH", force = true)
    }

    /**
     * Deterministic due date change simulator for Demo Mode.
     * Propagates immediately across Task Detail, Home metrics, Planner To-Do, Calendar,
     * Course Activities, overdue status, and scheduled reminders.
     */
    fun simulateDueDateChange(taskId: String, newDueAtMillis: Long) {
        val updatedTasks = snapshot.tasks.map { task ->
            if (task.id == taskId) {
                task.copy(dueAtMillis = newDueAtMillis)
            } else {
                task
            }
        }
        val updatedPersonal = persisted.personalTasks.map { task ->
            if (task.id == taskId) {
                task.copy(dueAtMillis = newDueAtMillis)
            } else {
                task
            }
        }
        if (updatedPersonal != persisted.personalTasks) {
            updatePersisted { copy(personalTasks = updatedPersonal) }
        }
        updateSnapshot(snapshot.copy(tasks = updatedTasks))
        triggerSyncIfStale("DUE_DATE_SIMULATOR", force = true)
    }

    // --- Native Assignment Upload Draft State ---

    fun getDraftFiles(taskId: String): List<SelectedSubmissionFile> {
        return draftFilesByTask[taskId] ?: emptyList()
    }

    fun addDraftFile(taskId: String, file: SelectedSubmissionFile) {
        val current = draftFilesByTask[taskId] ?: emptyList()
        draftFilesByTask[taskId] = current + file
    }

    fun removeDraftFile(taskId: String, fileId: String) {
        val current = draftFilesByTask[taskId] ?: emptyList()
        draftFilesByTask[taskId] = current.filter { it.id != fileId }
    }

    fun clearDraftFiles(taskId: String) {
        draftFilesByTask.remove(taskId)
    }

    // --- Course Syllabus Helpers ---

    fun hasValidSyllabus(courseId: String): Boolean {
        val course = courseById(courseId) ?: return false
        val items = modulesForCourse(courseId).flatMap { it.items }
        if (course.syllabusContentItemId != null) {
            return items.any { it.id == course.syllabusContentItemId }
        }
        return items.any {
            it.type == ContentType.PDF && it.title.contains("Syllabus", ignoreCase = true)
        }
    }

    fun openCourseSyllabus(courseId: String): Boolean {
        val course = courseById(courseId) ?: return false
        val items = modulesForCourse(courseId).flatMap { it.items }
        val syllabusItem = if (course.syllabusContentItemId != null) {
            items.firstOrNull { it.id == course.syllabusContentItemId }
        } else {
            items.firstOrNull { it.type == ContentType.PDF && it.title.contains("Syllabus", ignoreCase = true) }
        }
        if (syllabusItem != null) {
            openContentInViewer(syllabusItem)
            return true
        }
        return false
    }

    // --- Viewer Launchers ---

    fun openContentInViewer(item: ContentItem) {
        val course = courseById(item.courseId)
        val colorToken = courseColor(item.courseId)
        val coursePrefix = course?.code ?: "UCM"
        val viewerItem = when (item.type) {
            ContentType.PDF -> ViewerItem(
                id = "content:${item.id}",
                title = item.title,
                subtitle = "$coursePrefix • ${item.durationOrPages}",
                kind = ViewerKind.PDF,
                courseColorToken = colorToken,
                sourceReference = item.urlOrReference,
                summary = item.summary,
                pdfPages = item.pdfPages.ifEmpty { listOf("${item.title}\n\n${item.summary}") },
                courseId = item.courseId
            )
            ContentType.DOCUMENT, ContentType.READING -> ViewerItem(
                id = "content:${item.id}",
                title = item.title,
                subtitle = "$coursePrefix • ${item.type.label}",
                kind = ViewerKind.DOCUMENT,
                courseColorToken = colorToken,
                sourceReference = item.urlOrReference,
                summary = item.summary,
                documentBody = item.bodyText.ifBlank { item.summary },
                simulateUnsupportedFormat = item.simulateUnsupportedFormat
            )
            ContentType.VIDEO -> ViewerItem(
                id = "content:${item.id}",
                title = item.title,
                subtitle = "$coursePrefix • Video (${item.durationOrPages})",
                kind = ViewerKind.VIDEO,
                courseColorToken = colorToken,
                sourceReference = item.urlOrReference,
                summary = item.summary,
                simulateUnsupportedFormat = item.simulateUnsupportedFormat
            )
            ContentType.WEB_LINK -> ViewerItem(
                id = "content:${item.id}",
                title = item.title,
                subtitle = "$coursePrefix • Web Resource",
                kind = ViewerKind.WEB,
                courseColorToken = colorToken,
                sourceReference = item.urlOrReference,
                summary = item.summary,
                webCurrentUrl = item.urlOrReference
            )
            ContentType.QUIZ_LINK -> {
                val linkedTask = taskById(item.linkedTaskId)
                ViewerItem(
                    id = "content:${item.id}",
                    title = item.title,
                    subtitle = "$coursePrefix • Brightspace Quiz (Demo)",
                    kind = ViewerKind.WEB,
                    courseColorToken = colorToken,
                    sourceReference = item.urlOrReference,
                    summary = item.summary,
                    quizHtmlPayload = buildDemoQuizHtml(
                        courseCode = coursePrefix,
                        title = item.title,
                        timeLimitMinutes = linkedTask?.quizTimeLimitMinutes ?: 20,
                        description = item.summary
                    ),
                    requiresLockDownBrowser = linkedTask?.requiresLockDownBrowser == true,
                    hasActiveQuizOrForm = linkedTask?.requiresLockDownBrowser != true
                )
            }
        }
        viewerManager.open(viewerItem)
        resourceCacheManager?.let { mgr ->
            coroutineScope.launch {
                mgr.touch(CacheScopeKey(courseId = item.courseId), viewerItem.id)
            }
        }
    }

    fun openAttachmentInViewer(task: AcademicTask, attachment: TaskAttachment) {
        val colorToken = courseColor(task.courseId)
        val coursePrefix = task.courseCode ?: "UCM"
        val viewerKind = when (attachment.type) {
            ContentType.PDF -> ViewerKind.PDF
            ContentType.VIDEO -> ViewerKind.VIDEO
            ContentType.WEB_LINK, ContentType.QUIZ_LINK -> ViewerKind.WEB
            ContentType.DOCUMENT, ContentType.READING -> ViewerKind.DOCUMENT
        }
        val viewerItem = ViewerItem(
            id = "att:${attachment.id}",
            title = attachment.title,
            subtitle = "$coursePrefix • ${attachment.pagesOrDuration}",
            kind = viewerKind,
            courseColorToken = colorToken,
            sourceReference = attachment.reference,
            summary = attachment.summary,
            documentBody = attachment.bodyText.ifBlank { attachment.summary },
            pdfPages = attachment.pdfPages.ifEmpty { listOf("${attachment.title}\n\n${attachment.summary}") },
            webCurrentUrl = if (viewerKind == ViewerKind.WEB) attachment.reference else null,
            courseId = task.courseId,
            simulateUnsupportedFormat = attachment.simulateUnsupportedFormat
        )
        viewerManager.open(viewerItem)
        resourceCacheManager?.let { mgr ->
            coroutineScope.launch {
                mgr.touch(CacheScopeKey(courseId = task.courseId ?: "general"), viewerItem.id)
            }
        }
    }

    fun openQuizWebInViewer(task: AcademicTask) {
        val colorToken = courseColor(task.courseId)
        val coursePrefix = task.courseCode ?: "UCM"
        viewerManager.open(
            ViewerItem(
                id = "quiz-web:${task.id}",
                title = task.title,
                subtitle = "$coursePrefix • Brightspace ${task.kind.displayLabel}",
                kind = ViewerKind.WEB,
                courseColorToken = colorToken,
                sourceReference = "https://ucmo.brightspace.demo/quizzes/${task.id}",
                summary = task.description,
                quizHtmlPayload = buildDemoQuizHtml(
                    courseCode = coursePrefix,
                    title = task.title,
                    timeLimitMinutes = task.quizTimeLimitMinutes ?: 30,
                    description = task.description
                ),
                requiresLockDownBrowser = task.requiresLockDownBrowser,
                hasActiveQuizOrForm = !task.requiresLockDownBrowser
            )
        )
    }

    private fun buildDemoQuizHtml(
        courseCode: String,
        title: String,
        timeLimitMinutes: Int,
        description: String
    ): String {
        val safeTitle = escapeHtml(title)
        val safeCourse = escapeHtml(courseCode)
        val safeDesc = escapeHtml(description)
        return """
            <!doctype html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <style>
                :root { color-scheme: light dark; }
                body { font-family: -apple-system, Roboto, sans-serif; margin: 16px; background: #f8fafc; color: #0f172a; line-height: 1.5; }
                .banner { background: #dbeafe; color: #1e3a8a; padding: 10px 12px; border-radius: 10px; font-size: 13px; margin-bottom: 14px; }
                .card { background: #ffffff; border: 1px solid #e2e8f0; border-radius: 12px; padding: 14px; margin-bottom: 14px; }
                .meta { font-size: 12px; color: #475569; }
                .desc { font-size: 14px; color: #334155; }
                h2 { margin: 0 0 6px 0; font-size: 18px; }
                label { display: block; padding: 8px 10px; margin: 6px 0; border: 1px solid #cbd5e1; border-radius: 8px; }
                textarea { width: 100%; box-sizing: border-box; border: 1px solid #cbd5e1; border-radius: 8px; padding: 8px; background: #ffffff; color: #0f172a; }
                button { background: #2563eb; color: #fff; border: none; padding: 11px 16px; border-radius: 10px; font-size: 15px; width: 100%; font-weight: 600; }
                #status { margin-top: 10px; font-size: 13px; color: #059669; font-weight: 600; }
                @media (prefers-color-scheme: dark) {
                  body { background: #0f172a; color: #f1f5f9; }
                  .banner { background: #1e3a8a; color: #dbeafe; }
                  .card { background: #1e293b; border-color: #334155; }
                  .meta, .desc { color: #cbd5e1; }
                  label { border-color: #475569; }
                  textarea { background: #0f172a; color: #f1f5f9; border-color: #475569; }
                  #status { color: #34d399; }
                }
                html.dark body { background: #0f172a; color: #f1f5f9; }
                html.dark .banner { background: #1e3a8a; color: #dbeafe; }
                html.dark .card { background: #1e293b; border-color: #334155; }
                html.dark .meta, html.dark .desc { color: #cbd5e1; }
                html.dark label { border-color: #475569; }
                html.dark textarea { background: #0f172a; color: #f1f5f9; border-color: #475569; }
                html.dark #status { color: #34d399; }
              </style>
            </head>
            <body>
              <div class="banner"><strong>UCM Brightspace Demo Quiz</strong> • $timeLimitMinutes min • Local Preview Only</div>
              <div class="card">
                <div class="meta">$safeCourse</div>
                <h2>$safeTitle</h2>
                <p class="desc">$safeDesc</p>
              </div>
              <form onsubmit="document.getElementById('status').innerText='Demo response recorded in memory only (will not persist across app restart).'; if (window.NikuDemoBridge && window.NikuDemoBridge.onQuizSubmitted) { window.NikuDemoBridge.onQuizSubmitted(); } return false;">
                <div class="card">
                  <strong>Question 1 of 2</strong>
                  <p>Which architectural invariant ensures planner checkboxes never overwrite official Brightspace submissions?</p>
                  <label><input type="radio" name="q1" value="a" /> Separate persistence sets for manual completions vs LMS submission records</label>
                  <label><input type="radio" name="q1" value="b" /> Automatically marking assignments submitted when checked off</label>
                </div>
                <div class="card">
                  <strong>Question 2 of 2</strong>
                  <p>Notes / Scratchpad</p>
                  <textarea rows="3" placeholder="Type a working note (state preserved while minimized)..."></textarea>
                </div>
                <button type="submit">Save Demo Quiz Check</button>
                <div id="status"></div>
              </form>
            </body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    // --- Terms & Courses ---

    fun terms(): List<Term> = snapshot.terms

    fun selectedTerm(): Term {
        val persistedId = persisted.selectedTermId
        return snapshot.terms.firstOrNull { it.id == persistedId }
            ?: snapshot.terms.firstOrNull { it.isCurrent }
            ?: snapshot.terms.first()
    }

    fun selectTerm(termId: String) {
        updatePersisted { copy(selectedTermId = termId) }
    }

    fun courseById(courseId: String?): Course? =
        courseId?.let { id -> snapshot.courses.firstOrNull { it.id == id } }

    fun courseColor(courseId: String?): CourseColorToken {
        if (courseId == null) return CourseColorToken.INDIGO
        val overrideId = persisted.courseColorOverrides[courseId]
        if (overrideId != null) return CourseColorToken.fromId(overrideId)
        return courseById(courseId)?.defaultColorToken ?: CourseColorToken.COBALT
    }

    fun isCourseFavorite(courseId: String): Boolean {
        return persisted.courseFavoriteOverrides[courseId]
            ?: courseById(courseId)?.defaultFavorite
            ?: false
    }

    fun setCourseColor(courseId: String, token: CourseColorToken) {
        val updated = persisted.courseColorOverrides.toMutableMap().apply {
            put(courseId, token.id)
        }
        updatePersisted { copy(courseColorOverrides = updated) }
    }

    fun toggleCourseFavorite(courseId: String) {
        val next = !isCourseFavorite(courseId)
        val updated = persisted.courseFavoriteOverrides.toMutableMap().apply {
            put(courseId, next)
        }
        updatePersisted { copy(courseFavoriteOverrides = updated) }
    }

    fun coursesForTerm(termId: String): List<Course> {
        return snapshot.courses
            .filter { it.termId == termId }
            .sortedWith(
                compareByDescending<Course> { isCourseFavorite(it.id) }
                    .thenBy { it.code }
            )
    }

    fun currentTermCourses(): List<Course> {
        val currentTermId = snapshot.terms.firstOrNull { it.isCurrent }?.id ?: "term-fall-2026"
        return coursesForTerm(currentTermId)
    }

    // --- Announcements, Modules, Activities, Grades & More ---

    fun announcementsForCourse(courseId: String): List<Announcement> {
        return snapshot.announcements
            .filter { it.courseId == courseId }
            .sortedWith(
                compareByDescending<Announcement> { it.isPinned }
                    .thenByDescending { it.postedAtMillis }
            )
    }

    fun modulesForCourse(courseId: String): List<CourseModule> {
        return snapshot.modules
            .filter { it.courseId == courseId }
            .sortedBy { it.orderIndex }
    }

    fun isContentCompleted(itemId: String): Boolean = itemId in persisted.completedContentItemIds

    fun toggleContentCompleted(itemId: String) {
        val updated = persisted.completedContentItemIds.toMutableSet().apply {
            if (!add(itemId)) remove(itemId)
        }
        updatePersisted { copy(completedContentItemIds = updated) }
    }

    fun activitiesForCourse(
        courseId: String,
        filter: ActivityFilter = ActivityFilter.ALL
    ): List<AcademicTask> {
        return allTasks()
            .filter { it.courseId == courseId }
            .filter { task ->
                when (filter) {
                    ActivityFilter.ALL -> true
                    ActivityFilter.INCOMPLETE -> !isTaskFinishedInPlanner(task)
                    ActivityFilter.ASSIGNMENTS -> task.kind == TaskKind.ASSIGNMENT
                    ActivityFilter.DISCUSSIONS -> task.kind == TaskKind.DISCUSSION
                    ActivityFilter.QUIZZES -> task.kind == TaskKind.QUIZ
                    ActivityFilter.EXAMS -> task.kind == TaskKind.EXAM
                    ActivityFilter.PROJECTS -> task.kind == TaskKind.PROJECT
                }
            }
            .sortedBy { it.dueAtMillis }
    }

    fun gradeWeightsForCourse(courseId: String): List<GradeCategoryWeight> {
        return snapshot.gradeWeights.filter { it.courseId == courseId }
    }

    fun gradesSectionOrder(): List<CourseGradesSection> = CourseGradesSection.entries

    fun permittedCourseClassStats(courseId: String): GradeClassStats? =
        courseById(courseId)?.takeIf { it.classStatsPermitted }?.classStats

    fun gradeAnalysisForCourse(courseId: String): CourseGradeAnalysis {
        val course = courseById(courseId)
        val weights = gradeWeightsForCourse(courseId)
        val gradedRows = gradableActivitiesForCourse(courseId)
            .filter {
                it.status == GradableActivityStatus.GRADED &&
                    it.pointsEarned != null &&
                    (it.pointsPossible ?: 0.0) > 0.0
            }
            .sortedBy { it.dueOrGradedAtMillis ?: 0L }

        val gradedWeights = weights.filter { it.earnedPercent != null }
        val assessedWeight = gradedWeights.sumOf { it.weightPercent }
        val pendingWeights = weights.filter { it.earnedPercent == null }
        val remainingWeight = pendingWeights.sumOf { it.weightPercent }
        val strongest = gradedWeights.maxByOrNull { it.earnedPercent ?: Double.MIN_VALUE }
        val lowest = if (gradedWeights.size >= 2) {
            gradedWeights
                .minByOrNull { it.earnedPercent ?: Double.MAX_VALUE }
                ?.takeIf { it.id != strongest?.id }
        } else {
            null
        }
        val permittedClassMean = if (course?.classStatsPermitted == true) {
            course.classStats?.classAveragePercent
        } else {
            null
        }

        return CourseGradeAnalysis(
            weights = weights,
            gradedRows = gradedRows,
            assessedWeightPercent = assessedWeight,
            remainingWeightPercent = remainingWeight,
            pendingCategories = pendingWeights.map { it.categoryName },
            strongestCategory = strongest,
            lowestCategory = lowest,
            permittedClassAveragePercent = permittedClassMean
        )
    }

    fun gradeItemsForCourse(courseId: String): List<GradeItem> {
        return snapshot.gradeItems
            .filter { it.courseId == courseId }
            .sortedByDescending { it.gradedAtMillis ?: 0L }
    }

    fun gradableActivitiesForCourse(courseId: String): List<GradableActivityRow> {
        val now = nowMillis()
        val course = courseById(courseId)
        val gradeItems = gradeItemsForCourse(courseId)
        val linkedTaskIds = gradeItems.mapNotNull { it.taskId }.toSet()

        val gradedRows = gradeItems.map { item ->
            val permitted = (course?.classStatsPermitted != false) && item.classStatsPermitted && item.classStats != null
            GradableActivityRow(
                id = item.id,
                title = item.title,
                categoryName = item.categoryName,
                taskId = item.taskId,
                status = if (item.pointsEarned != null) {
                    GradableActivityStatus.GRADED
                } else {
                    GradableActivityStatus.NOT_SUBMITTED
                },
                pointsEarned = item.pointsEarned,
                pointsPossible = item.pointsPossible,
                dueOrGradedAtMillis = item.gradedAtMillis,
                feedback = item.feedback,
                classStatsPermitted = permitted,
                classStats = if (permitted) item.classStats else null,
                statsRestrictionNote = item.statsRestrictionNote ?: course?.statsRestrictionNote
            )
        }

        val unlinkedTaskRows = allTasks()
            .filter { it.courseId == courseId && it.id !in linkedTaskIds && it.pointsPossible != null }
            .sortedBy { it.dueAtMillis }
            .map { task ->
                val lmsStatus = effectiveBrightspaceStatus(task)
                val status = when {
                    lmsStatus == BrightspaceSubmissionStatus.GRADED -> GradableActivityStatus.GRADED
                    lmsStatus == BrightspaceSubmissionStatus.SUBMITTED -> GradableActivityStatus.SUBMITTED_AWAITING_GRADE
                    task.dueAtMillis < now -> GradableActivityStatus.OVERDUE
                    else -> GradableActivityStatus.NOT_SUBMITTED
                }
                val permitted = (course?.classStatsPermitted != false) && task.classStatsPermitted && task.classStats != null
                GradableActivityRow(
                    id = "task-grade-${task.id}",
                    title = task.title,
                    categoryName = task.kind.displayLabel,
                    taskId = task.id,
                    status = status,
                    pointsEarned = null,
                    pointsPossible = task.pointsPossible,
                    dueOrGradedAtMillis = task.dueAtMillis,
                    feedback = null,
                    classStatsPermitted = permitted,
                    classStats = if (permitted) task.classStats else null,
                    statsRestrictionNote = task.statsRestrictionNote ?: course?.statsRestrictionNote
                )
            }

        return gradedRows + unlinkedTaskRows
    }

    fun moreToolsForCourse(courseId: String): CourseMoreToolsBundle? {
        return snapshot.moreTools.firstOrNull { it.courseId == courseId }
    }

    fun isChecklistItemCompleted(itemId: String): Boolean =
        itemId in persisted.completedChecklistItemIds

    fun toggleChecklistItem(itemId: String) {
        val updated = persisted.completedChecklistItemIds.toMutableSet().apply {
            if (!add(itemId)) remove(itemId)
        }
        updatePersisted { copy(completedChecklistItemIds = updated) }
    }

    fun surveyResponseFor(surveyId: String): String? =
        persisted.submittedSurveyResponses[surveyId]

    fun submitSurveyResponse(surveyId: String, option: String) {
        val updated = persisted.submittedSurveyResponses.toMutableMap().apply {
            put(surveyId, option)
        }
        updatePersisted { copy(submittedSurveyResponses = updated) }
    }

    // --- Tasks, Submissions & Manual Completion ---

    fun allTasks(): List<AcademicTask> {
        return snapshot.tasks + persisted.personalTasks
    }

    fun taskById(taskId: String?): AcademicTask? {
        if (taskId == null) return null
        return allTasks().firstOrNull { it.id == taskId }
    }

    fun gradeItemForTask(taskId: String): GradeItem? {
        return snapshot.gradeItems.firstOrNull { it.taskId == taskId }
    }

    /** Manual completion state is strictly separate from Brightspace submission status. */
    fun isManuallyCompleted(taskId: String): Boolean = taskId in persisted.manualCompletedTaskIds

    fun submissionRecordFor(taskId: String): TaskSubmissionRecord? = persisted.taskSubmissions[taskId]

    fun effectiveBrightspaceStatus(task: AcademicTask): BrightspaceSubmissionStatus {
        if (task.isPersonal) return BrightspaceSubmissionStatus.NONE
        return persisted.taskSubmissions[task.id]?.status ?: task.brightspaceStatus
    }

    fun isTaskFinishedInPlanner(task: AcademicTask): Boolean {
        return isManuallyCompleted(task.id) || effectiveBrightspaceStatus(task).isSubmittedOrGraded
    }

    fun toggleManualTaskCompletion(taskId: String) {
        val now = nowMillis()
        val updated = persisted.manualCompletedTaskIds.toMutableSet()
        val updatedAt = persisted.manualCompletedAtMs.toMutableMap()
        if (updated.add(taskId)) {
            updatedAt[taskId] = now
        } else {
            updated.remove(taskId)
            updatedAt.remove(taskId)
        }
        updatePersisted {
            copy(
                manualCompletedTaskIds = updated,
                manualCompletedAtMs = updatedAt
            )
        }
    }

    fun saveTaskDraft(taskId: String, draftText: String, attachmentName: String? = null) {
        val task = taskById(taskId) ?: return
        if (task.isPersonal) return
        val existing = persisted.taskSubmissions[taskId]
        val nextStatus = if (existing?.status?.isSubmittedOrGraded == true || task.brightspaceStatus.isSubmittedOrGraded) {
            existing?.status ?: task.brightspaceStatus
        } else {
            BrightspaceSubmissionStatus.DRAFT_SAVED
        }
        val record = TaskSubmissionRecord(
            taskId = taskId,
            draftText = draftText,
            submittedText = existing?.submittedText,
            attachmentName = attachmentName ?: existing?.attachmentName,
            status = nextStatus,
            updatedAtMillis = nowMillis()
        )
        val updatedMap = persisted.taskSubmissions.toMutableMap().apply { put(taskId, record) }
        updatePersisted { copy(taskSubmissions = updatedMap) }
    }

    fun submitTaskToBrightspace(taskId: String, submissionText: String, attachmentName: String? = null) {
        val task = taskById(taskId) ?: return
        if (task.isPersonal) return
        val record = TaskSubmissionRecord(
            taskId = taskId,
            draftText = submissionText,
            submittedText = submissionText,
            attachmentName = attachmentName ?: persisted.taskSubmissions[taskId]?.attachmentName,
            status = BrightspaceSubmissionStatus.SUBMITTED,
            updatedAtMillis = nowMillis()
        )
        val updatedMap = persisted.taskSubmissions.toMutableMap().apply { put(taskId, record) }
        updatePersisted { copy(taskSubmissions = updatedMap) }
        updateSnapshot(
            snapshot.copy(
                tasks = snapshot.tasks.map {
                    if (it.id == taskId) it.copy(
                        brightspaceStatus = BrightspaceSubmissionStatus.SUBMITTED,
                        submittedAtMillis = nowMillis()
                    ) else it
                }
            )
        )
        triggerSyncIfStale("POST_SUBMISSION", force = true)
    }

    suspend fun submitAssignmentFiles(
        taskId: String,
        comments: String,
        files: List<SelectedSubmissionFile>,
        onProgress: ((Float, String) -> Unit)? = null
    ): Result<DropboxSubmissionResponse> {
        val task = taskById(taskId) ?: return Result.failure(IllegalArgumentException("Task not found"))
        val orgUnitId = task.courseId ?: "org-general"
        val folderId = task.dropboxFolderId ?: task.id
        val request = DropboxSubmissionRequest(
            orgUnitId = orgUnitId,
            folderId = folderId,
            comments = comments,
            files = files
        )
        val result = dropboxService.submitToDropbox(request, isDemoMode = true, onProgress = onProgress)
        if (result.isSuccess) {
            val primaryFileName = files.firstOrNull()?.name
            val record = TaskSubmissionRecord(
                taskId = taskId,
                draftText = comments,
                submittedText = comments.ifBlank { "Submitted ${files.size} file(s)" },
                attachmentName = primaryFileName,
                status = BrightspaceSubmissionStatus.SUBMITTED,
                updatedAtMillis = nowMillis(),
                submittedFiles = files,
                submissionComments = comments
            )
            val updatedMap = persisted.taskSubmissions.toMutableMap().apply { put(taskId, record) }
            updatePersisted { copy(taskSubmissions = updatedMap) }

            updateSnapshot(
                snapshot.copy(
                    tasks = snapshot.tasks.map {
                        if (it.id == taskId) it.copy(
                            brightspaceStatus = BrightspaceSubmissionStatus.SUBMITTED,
                            submittedAtMillis = nowMillis()
                        ) else it
                    }
                )
            )
            clearDraftFiles(taskId)
            triggerSyncIfStale("POST_SUBMISSION", force = true)
        }
        return result
    }

    fun discussionRepliesFor(taskId: String): List<DiscussionReply> {
        return persisted.discussionReplies[taskId].orEmpty()
    }

    fun fullDiscussionThreadFor(task: AcademicTask): List<DiscussionReply> {
        return (task.seedDiscussionPosts + discussionRepliesFor(task.id))
            .sortedBy { it.postedAtMillis }
    }

    fun addDiscussionReply(taskId: String, body: String) {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return
        val reply = DiscussionReply(
            id = "reply-${UUID.randomUUID()}",
            taskId = taskId,
            authorName = institution.demoProfile.name,
            body = trimmed,
            postedAtMillis = nowMillis(),
            isOwnReply = true
        )
        val current = persisted.discussionReplies[taskId].orEmpty()
        val updatedMap = persisted.discussionReplies.toMutableMap().apply {
            put(taskId, current + reply)
        }
        updatePersisted { copy(discussionReplies = updatedMap) }
    }

    fun discussionTopicsForCourse(courseId: String): List<DiscussionTopic> {
        val direct = snapshot.discussionTopics.filter { it.courseId == courseId }
        if (direct.isNotEmpty()) return direct
        return listOf(
            DiscussionTopic(
                id = "top-$courseId-general",
                courseId = courseId,
                title = "General Course Discussion",
                description = "Open discussion board for questions and topics related to this course."
            )
        )
    }

    fun discussionTopicById(topicId: String?): DiscussionTopic? {
        if (topicId == null) return null
        return snapshot.discussionTopics.firstOrNull { it.id == topicId }
            ?: (snapshot.courses.firstOrNull { "top-${it.id}-general" == topicId }?.let {
                DiscussionTopic(
                    id = topicId,
                    courseId = it.id,
                    title = "General Course Discussion",
                    description = "Open discussion board for questions and topics related to this course."
                )
            })
    }

    fun hasUserPostedInTopic(topicId: String): Boolean {
        val createdThread = persisted.userCreatedThreads.any { it.topicId == topicId }
        if (createdThread) return true
        val topicThreadIds = allThreadsForTopic(topicId).map { it.id }.toSet()
        return persisted.userPostReplies.any { it.threadId in topicThreadIds }
    }

    fun allThreadsForTopic(topicId: String): List<DiscussionThread> {
        val base = snapshot.discussionThreads.filter { it.topicId == topicId }
        val userThreads = persisted.userCreatedThreads.filter { it.topicId == topicId }
        return (userThreads + base).sortedByDescending { it.postedAtMillis }
    }

    fun visibleThreadsForTopic(topic: DiscussionTopic): List<DiscussionThread> {
        val all = allThreadsForTopic(topic.id)
        if (topic.mustPostFirst && !hasUserPostedInTopic(topic.id)) {
            return all.filter { it.isOwnThread }
        }
        return all
    }

    fun discussionThreadById(threadId: String?): DiscussionThread? {
        if (threadId == null) return null
        return persisted.userCreatedThreads.firstOrNull { it.id == threadId }
            ?: snapshot.discussionThreads.firstOrNull { it.id == threadId }
    }

    fun repliesForThread(threadId: String): List<DiscussionPostReply> {
        val base = snapshot.discussionPostReplies.filter { it.threadId == threadId }
        val userReplies = persisted.userPostReplies.filter { it.threadId == threadId }
        return (base + userReplies).sortedBy { it.postedAtMillis }
    }

    fun createDiscussionThread(
        topicId: String,
        courseId: String,
        title: String,
        body: String,
        attachments: List<String> = emptyList()
    ): DiscussionThread {
        val newThread = DiscussionThread(
            id = "user-thr-${UUID.randomUUID()}",
            topicId = topicId,
            courseId = courseId,
            title = title.trim(),
            authorName = institution.demoProfile.name,
            authorRole = "Student",
            body = body.trim(),
            postedAtMillis = nowMillis(),
            isOwnThread = true,
            attachments = attachments
        )
        val updated = listOf(newThread) + persisted.userCreatedThreads
        val updatedDrafts = persisted.discussionDrafts - "topic:$topicId"
        updatePersisted { copy(userCreatedThreads = updated, discussionDrafts = updatedDrafts) }
        // Phase 1.10: Auto-mark discussion task as finished in local planner when student posts
        matchingDiscussionTask(topicId)?.let { task ->
            setManualTaskCompletion(task.id, true)
        }
        return newThread
    }

    fun addDiscussionPostReply(threadId: String, parentReplyId: String?, body: String): DiscussionPostReply {
        val newReply = DiscussionPostReply(
            id = "user-rep-${UUID.randomUUID()}",
            threadId = threadId,
            parentReplyId = parentReplyId,
            authorName = institution.demoProfile.name,
            authorRole = "Student",
            body = body.trim(),
            postedAtMillis = nowMillis(),
            isOwnReply = true
        )
        val updated = persisted.userPostReplies + newReply
        val draftKey = if (parentReplyId != null) "reply:$threadId:$parentReplyId" else "thread:$threadId"
        val thread = discussionThreadById(threadId)
        val courseId = thread?.courseId ?: ""
        val topicId = thread?.topicId ?: ""
        val stableKey = DiscussionDraft.buildKey(institution.id, courseId, topicId, threadId, parentReplyId)
        val updatedDrafts = persisted.discussionDrafts - draftKey - stableKey
        val updatedRecords = persisted.discussionDraftRecords - stableKey - draftKey
        updatePersisted { copy(userPostReplies = updated, discussionDrafts = updatedDrafts, discussionDraftRecords = updatedRecords) }
        viewerManager.removeDiscussionDraft(stableKey)
        viewerManager.removeDiscussionDraft(draftKey)

        // Phase 1.10: Auto-mark discussion task as finished in local planner when student posts
        matchingDiscussionTask(topicId)?.let { task ->
            setManualTaskCompletion(task.id, true)
        }
        return newReply
    }

    fun setManualTaskCompletion(taskId: String, completed: Boolean) {
        val now = nowMillis()
        val updated = persisted.manualCompletedTaskIds.toMutableSet()
        val updatedAt = persisted.manualCompletedAtMs.toMutableMap()
        if (completed) {
            updated.add(taskId)
            updatedAt[taskId] = now
        } else {
            updated.remove(taskId)
            updatedAt.remove(taskId)
        }
        updatePersisted {
            copy(
                manualCompletedTaskIds = updated,
                manualCompletedAtMs = updatedAt
            )
        }
    }

    fun matchingDiscussionTask(topicId: String): AcademicTask? {
        val topic = discussionTopicById(topicId)
        val courseId = topic?.courseId
        return allTasks().firstOrNull { task ->
            task.id == topicId ||
            (topic?.linkedTaskId != null && task.id == topic.linkedTaskId) ||
            (task.kind == TaskKind.DISCUSSION && (task.courseId == courseId || task.id.contains(topicId) || topicId.contains(task.id)))
        }
    }

    fun isDiscussionTaskFinished(topicId: String): Boolean {
        val task = matchingDiscussionTask(topicId) ?: return false
        return isTaskFinishedInPlanner(task)
    }

    fun toggleDiscussionTaskFinished(topicId: String) {
        val task = matchingDiscussionTask(topicId) ?: return
        toggleManualTaskCompletion(task.id)
    }

    fun saveDiscussionDraftRecord(draft: DiscussionDraft) {
        val key = draft.key
        val updatedRecords = if (draft.text.isBlank()) {
            persisted.discussionDraftRecords - key
        } else {
            persisted.discussionDraftRecords + (key to draft)
        }
        val legacyKey = if (draft.replyTargetId != null) "reply:${draft.threadId}:${draft.replyTargetId}" else "thread:${draft.threadId}"
        val updatedLegacy = if (draft.text.isBlank()) {
            persisted.discussionDrafts - key - legacyKey
        } else {
            persisted.discussionDrafts + (key to draft.text) + (legacyKey to draft.text)
        }
        persisted = persisted.copy(discussionDraftRecords = updatedRecords, discussionDrafts = updatedLegacy)

        if (draft.text.isBlank()) {
            viewerManager.removeDiscussionDraft(key)
        } else {
            val course = courseById(draft.courseId)
            val thread = discussionThreadById(draft.threadId)
            val colorToken = courseColor(draft.courseId)
            val courseCode = course?.code ?: draft.courseId.uppercase()
            val threadTitle = thread?.title ?: "Discussion Thread"
            val item = ViewerItem(
                id = key,
                title = "Reply draft · $courseCode",
                subtitle = threadTitle,
                kind = ViewerKind.DISCUSSION_DRAFT,
                courseColorToken = colorToken,
                sourceReference = key,
                draftText = draft.text,
                courseId = draft.courseId,
                topicId = draft.topicId,
                threadId = draft.threadId,
                replyTargetId = draft.replyTargetId,
                replyTargetAuthor = draft.replyTargetAuthor
            )
            viewerManager.registerDiscussionDraft(item)
        }
        scheduleDebouncedDraftPersist()
    }

    fun discardDiscussionDraft(key: String) {
        val draft = persisted.discussionDraftRecords[key]
        val legacyKey = draft?.let {
            if (it.replyTargetId != null) "reply:${it.threadId}:${it.replyTargetId}" else "thread:${it.threadId}"
        }
        val updatedRecords = persisted.discussionDraftRecords - key
        val updatedLegacy = if (legacyKey != null) {
            persisted.discussionDrafts - key - legacyKey
        } else {
            persisted.discussionDrafts - key
        }
        updatePersisted { copy(discussionDraftRecords = updatedRecords, discussionDrafts = updatedLegacy) }
        viewerManager.removeDiscussionDraft(key)
    }

    fun allDiscussionDrafts(): List<DiscussionDraft> {
        return persisted.discussionDraftRecords.values.filter { it.text.isNotBlank() }
    }

    fun activeDiscussionDraftsForDock(): List<DiscussionDraft> {
        val isViewingThread = selectedTab == AppTab.COURSES &&
            activeMoreToolKind == CourseMoreToolKind.DISCUSSIONS &&
            activeDiscussionTopicId != null &&
            activeDiscussionThreadId != null

        return persisted.discussionDraftRecords.values
            .filter { it.text.isNotBlank() }
            .filter { draft ->
                // Don't show in dock if user is currently looking at this exact thread composer
                !(isViewingThread && selectedCourseId == draft.courseId &&
                    activeDiscussionTopicId == draft.topicId &&
                    activeDiscussionThreadId == draft.threadId)
            }
            .sortedByDescending { it.updatedAtMillis }
    }

    fun restoreDiscussionDraft(draft: DiscussionDraft) {
        flushPendingDrafts()
        selectedTab = AppTab.COURSES
        openCourseDiscussions(draft.courseId, topicId = draft.topicId, threadId = draft.threadId)
        activeDiscussionReplyTargetId = draft.replyTargetId
        viewerManager.promoteSession(draft.key)
        viewerManager.activeDiscussionDraftId = draft.key
    }

    fun restoreDiscussionViewerSession(session: ViewerItem) {
        flushPendingDrafts()
        if (session.kind != ViewerKind.DISCUSSION_DRAFT) return
        val courseId = session.courseId ?: return
        selectedTab = AppTab.COURSES
        openCourseDiscussions(courseId, topicId = session.topicId, threadId = session.threadId)
        activeDiscussionReplyTargetId = session.replyTargetId
        if (viewerManager.activeViewerId != null) {
            viewerManager.minimizeActive()
        }
        viewerManager.promoteSession(session.id)
        viewerManager.activeDiscussionDraftId = session.id
    }

    fun saveDiscussionDraft(key: String, draft: String) {
        val updated = if (draft.isBlank()) {
            persisted.discussionDrafts - key
        } else {
            persisted.discussionDrafts + (key to draft)
        }
        persisted = persisted.copy(discussionDrafts = updated)
        scheduleDebouncedDraftPersist()
    }

    fun discussionDraft(key: String): String {
        return persisted.discussionDraftRecords[key]?.text
            ?: persisted.discussionDrafts[key]
            ?: ""
    }

    fun defaultNewPersonalTaskDueMillis(): Long {
        val tomorrow = DateMath.addDays(currentToday(), 1, timeZone)
        return DateMath.atTimeMillis(tomorrow, 17, 0, timeZone = timeZone)
    }

    fun createPersonalTask(
        title: String,
        description: String,
        dueAtMillis: Long
    ): AcademicTask? {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return null
        val task = AcademicTask(
            id = "personal-${UUID.randomUUID()}",
            courseId = null,
            courseCode = null,
            title = trimmed,
            description = description.trim(),
            kind = TaskKind.PERSONAL,
            dueAtMillis = dueAtMillis,
            pointsPossible = null,
            brightspaceStatus = BrightspaceSubmissionStatus.NONE,
            submittedAtMillis = null,
            isPersonal = true,
            createdAtMillis = nowMillis()
        )
        updatePersisted { copy(personalTasks = personalTasks + task) }
        return task
    }

    fun deletePersonalTask(taskId: String) {
        updatePersisted {
            copy(
                personalTasks = personalTasks.filterNot { it.id == taskId },
                manualCompletedTaskIds = manualCompletedTaskIds - taskId,
                manualCompletedAtMs = manualCompletedAtMs - taskId
            )
        }
        if (activeTaskId == taskId) {
            activeTaskId = null
        }
    }

    // MARK: - Algorithmic Optimization & Query Memoization (Phase 2B.2.3)
    val taskDataVersion = AtomicLong(0L)

    private data class DeadlinesCache(
        val version: Long,
        val timeZone: TimeZone,
        val counts: Map<DayKey, Int>
    )
    @Volatile private var deadlinesCache: DeadlinesCache? = null

    private data class TodaySummaryCache(
        val version: Long,
        val readNotificationsCount: Int,
        val nowMinute: Long,
        val timeZone: TimeZone,
        val summary: TodaySummary
    )
    @Volatile private var todaySummaryCache: TodaySummaryCache? = null

    private data class TodoGroupingCache(
        val version: Long,
        val grouping: TodoGrouping,
        val showCompleted: Boolean,
        val nowMinute: Long,
        val timeZone: TimeZone,
        val sections: List<TodoGroupSection>
    )
    @Volatile private var todoGroupingCache: TodoGroupingCache? = null

    private data class HomeUpcomingCache(
        val version: Long,
        val nowMinute: Long,
        val limit: Int,
        val tasks: List<AcademicTask>
    )
    @Volatile private var homeUpcomingCache: HomeUpcomingCache? = null

    fun invalidateTaskDataCaches() {
        taskDataVersion.incrementAndGet()
        deadlinesCache = null
        todaySummaryCache = null
        todoGroupingCache = null
        homeUpcomingCache = null
    }

    fun deadlineCountsByDay(): Map<DayKey, Int> {
        val currentVer = taskDataVersion.get()
        val cached = deadlinesCache
        if (cached != null && cached.version == currentVer && cached.timeZone == timeZone) {
            return cached.counts
        }
        val counts = mutableMapOf<DayKey, Int>()
        for (task in allTasks()) {
            if (!isTaskFinishedInPlanner(task)) {
                val day = DateMath.dayKeyFor(task.dueAtMillis, timeZone)
                counts[day] = (counts[day] ?: 0) + 1
            }
        }
        deadlinesCache = DeadlinesCache(currentVer, timeZone, counts)
        return counts
    }

    // --- Home & Course Overview Queries ---

    fun homeUpcomingTasks(limit: Int = 5): List<AcademicTask> {
        val now = nowMillis()
        val nowMinute = now / 60_000L
        val currentVer = taskDataVersion.get()
        val cached = homeUpcomingCache
        if (cached != null &&
            cached.version == currentVer &&
            cached.nowMinute == nowMinute &&
            cached.limit == limit
        ) {
            return cached.tasks
        }
        val tasks = allTasks()
            .filter { !isTaskFinishedInPlanner(it) }
            .sortedWith(
                compareByDescending<AcademicTask> { it.dueAtMillis < now }
                    .thenBy { it.dueAtMillis }
            )
            .take(limit)
        homeUpcomingCache = HomeUpcomingCache(currentVer, nowMinute, limit, tasks)
        return tasks
    }

    fun nextUnfinishedActivitiesForCourse(courseId: String, limit: Int = 3): List<AcademicTask> {
        val now = nowMillis()
        return allTasks()
            .filter { it.courseId == courseId && !isTaskFinishedInPlanner(it) }
            .sortedWith(
                compareByDescending<AcademicTask> { it.dueAtMillis < now }
                    .thenBy { it.dueAtMillis }
            )
            .take(limit)
    }

    fun remainingClassesToday(): List<ResolvedClassSession> {
        val today = currentToday()
        return resolveClassesForDay(today).filter { !it.isFinished }
    }

    fun todaySummary(): TodaySummary {
        val now = nowMillis()
        val nowMinute = now / 60_000L
        val currentVer = taskDataVersion.get()
        val unreadNotifs = persisted.readNotificationIds.size
        val cached = todaySummaryCache
        if (cached != null &&
            cached.version == currentVer &&
            cached.readNotificationsCount == unreadNotifs &&
            cached.nowMinute == nowMinute &&
            cached.timeZone == timeZone
        ) {
            return cached.summary
        }

        val today = DateMath.dayKeyFor(now, timeZone)
        var dueToday = 0
        var overdue = 0
        var finishedToday = 0
        for (task in allTasks()) {
            val finished = isTaskFinishedInPlanner(task)
            if (!finished) {
                if (DateMath.dayKeyFor(task.dueAtMillis, timeZone) == today) {
                    dueToday++
                }
                if (task.dueAtMillis < now) {
                    overdue++
                }
            } else {
                if (com.niku.app.widgets.WidgetSnapshotBuilder.wasCompletedOnDay(task, persisted, today, timeZone)) {
                    finishedToday++
                }
            }
        }

        val summary = TodaySummary(
            dueTodayCount = dueToday,
            overdueCount = overdue,
            remainingClassesCount = remainingClassesToday().size,
            unreadUpdatesCount = unreadNotificationCount(),
            completedTodayCount = finishedToday
        )
        todaySummaryCache = TodaySummaryCache(currentVer, unreadNotifs, nowMinute, timeZone, summary)
        return summary
    }

    // --- Planner Queries & Preferences ---

    fun selectPlannerSegment(segment: PlannerSegment) {
        updatePersisted { copy(plannerLastSegment = segment) }
    }

    fun setTodoGrouping(grouping: TodoGrouping) {
        updatePersisted { copy(todoGrouping = grouping) }
    }

    fun setShowCompletedInPlanner(show: Boolean) {
        updatePersisted { copy(showCompletedInPlanner = show) }
    }

    fun setShowCompletedInTodo(show: Boolean) {
        setShowCompletedInPlanner(show)
    }

    fun setAutoHideFinishedClassesToday(autoHide: Boolean) {
        updatePersisted { copy(autoHideFinishedClassesToday = autoHide) }
    }

    fun setCalendarShowWeekends(show: Boolean) {
        updatePersisted { copy(calendarShowWeekends = show) }
        if (!show) {
            calendarSelectedDate = clampedCalendarDate(calendarSelectedDate)
        }
    }

    fun todoTasksGrouped(): List<TodoGroupSection> {
        val now = nowMillis()
        val nowMinute = now / 60_000L
        val currentVer = taskDataVersion.get()
        val grouping = persisted.todoGrouping
        val showCompleted = persisted.showCompletedInTodo
        val cached = todoGroupingCache
        if (cached != null &&
            cached.version == currentVer &&
            cached.grouping == grouping &&
            cached.showCompleted == showCompleted &&
            cached.nowMinute == nowMinute &&
            cached.timeZone == timeZone
        ) {
            return cached.sections
        }

        val today = DateMath.dayKeyFor(now, timeZone)
        val visibleTasks = allTasks()
            .filter { showCompleted || !isTaskFinishedInPlanner(it) }
            .sortedWith(
                compareBy<AcademicTask> { isTaskFinishedInPlanner(it) }
                    .thenByDescending { !isTaskFinishedInPlanner(it) && it.dueAtMillis < now }
                    .thenBy { it.dueAtMillis }
            )

        val sections = when (grouping) {
            TodoGrouping.DUE_DATE -> groupTodoByDueDate(visibleTasks, now, today)
            TodoGrouping.COURSE -> groupTodoByCourse(visibleTasks)
        }
        todoGroupingCache = TodoGroupingCache(currentVer, grouping, showCompleted, nowMinute, timeZone, sections)
        return sections
    }

    private fun groupTodoByDueDate(
        tasks: List<AcademicTask>,
        now: Long,
        today: DayKey
    ): List<TodoGroupSection> {
        val buckets = linkedMapOf<String, MutableList<AcademicTask>>()
        for (task in tasks) {
            val done = isTaskFinishedInPlanner(task)
            val dueDay = DateMath.dayKeyFor(task.dueAtMillis, timeZone)
            val label = when {
                done -> "Completed"
                task.dueAtMillis < now -> "Overdue"
                else -> when (DateMath.daysBetween(today, dueDay, timeZone)) {
                    0 -> "Today"
                    1 -> "Tomorrow"
                    in 2..7 -> "This Week"
                    else -> "Later"
                }
            }
            buckets.getOrPut(label) { mutableListOf() }.add(task)
        }
        val order = listOf("Overdue", "Today", "Tomorrow", "This Week", "Later", "Completed")
        return order.mapNotNull { key ->
            val list = buckets[key]
            if (list.isNullOrEmpty()) null else TodoGroupSection(key, null, list)
        }
    }

    private fun groupTodoByCourse(tasks: List<AcademicTask>): List<TodoGroupSection> {
        val byCourse = linkedMapOf<String, MutableList<AcademicTask>>()
        for (task in tasks) {
            val key = task.courseId ?: "__personal__"
            byCourse.getOrPut(key) { mutableListOf() }.add(task)
        }
        val sections = mutableListOf<TodoGroupSection>()
        val orderedCourses = currentTermCourses()
        for (course in orderedCourses) {
            val list = byCourse.remove(course.id)
            if (!list.isNullOrEmpty()) {
                sections.add(
                    TodoGroupSection(
                        title = "${course.code} — ${course.title}",
                        accentColorToken = courseColor(course.id),
                        tasks = list
                    )
                )
            }
        }
        for ((remainingKey, list) in byCourse) {
            if (remainingKey == "__personal__") continue
            val course = courseById(remainingKey)
            sections.add(
                TodoGroupSection(
                    title = course?.let { "${it.code} — ${it.title}" } ?: remainingKey,
                    accentColorToken = courseColor(remainingKey),
                    tasks = list
                )
            )
        }
        val personal = byCourse["__personal__"]
        if (!personal.isNullOrEmpty()) {
            sections.add(
                TodoGroupSection(
                    title = "Personal Tasks",
                    accentColorToken = CourseColorToken.INDIGO,
                    tasks = personal
                )
            )
        }
        return sections
    }

    // --- Calendar Queries ---

    private fun clampedCalendarDate(dayKey: DayKey): DayKey {
        if (persisted.calendarShowWeekends || DateMath.isWeekday(dayKey, timeZone)) {
            return dayKey
        }
        return when (DateMath.dayOfWeek(dayKey, timeZone)) {
            Calendar.SUNDAY -> DateMath.addDays(dayKey, 1, timeZone)
            Calendar.SATURDAY -> DateMath.addDays(dayKey, -1, timeZone)
            else -> dayKey
        }
    }

    fun selectCalendarDate(dayKey: DayKey) {
        calendarSelectedDate = clampedCalendarDate(dayKey)
    }

    fun jumpCalendarToToday() {
        calendarSelectedDate = clampedCalendarDate(currentToday())
    }

    fun weekDaysForOffset(weekOffset: Int): List<DayKey> {
        return DateMath.weekDaysFor(calendarWeekAnchorStart, weekOffset, timeZone)
    }

    fun visibleWeekDaysForOffset(weekOffset: Int): List<DayKey> {
        val allDays = weekDaysForOffset(weekOffset)
        return if (persisted.calendarShowWeekends) {
            allDays
        } else {
            allDays.filter { DateMath.isWeekday(it, timeZone) }
        }
    }

    fun weekOffsetForSelectedDate(): Int {
        return DateMath.weekOffsetBetween(calendarWeekAnchorStart, calendarSelectedDate, timeZone)
    }

    fun deadlineCountForDay(dayKey: DayKey): Int {
        return deadlineCountsByDay()[dayKey] ?: 0
    }

    fun resolveClassesForDay(dayKey: DayKey): List<ResolvedClassSession> {
        val now = nowMillis()
        val today = DateMath.dayKeyFor(now, timeZone)
        val dow = DateMath.dayOfWeek(dayKey, timeZone)
        return snapshot.classSessions
            .filter { it.dayOfWeek == dow }
            .map { session ->
                val startMillis = DateMath.atTimeMillis(dayKey, session.startHour, session.startMinute, timeZone = timeZone)
                val endMillis = DateMath.atTimeMillis(dayKey, session.endHour, session.endMinute, timeZone = timeZone)
                val isFinished = when {
                    dayKey < today -> true
                    dayKey > today -> false
                    else -> endMillis <= now
                }
                val isInProgress = dayKey == today && now in startMillis until endMillis
                ResolvedClassSession(
                    session = session,
                    startAtMillis = startMillis,
                    endAtMillis = endMillis,
                    isFinished = isFinished,
                    isInProgress = isInProgress
                )
            }
            .sortedBy { it.startAtMillis }
    }

    fun classesForCalendarDay(dayKey: DayKey): List<ResolvedClassSession> {
        val today = currentToday()
        val resolved = resolveClassesForDay(dayKey)
        return if (dayKey == today && persisted.autoHideFinishedClassesToday) {
            resolved.filter { !it.isFinished }
        } else {
            resolved
        }
    }

    fun tasksForCalendarDay(dayKey: DayKey): List<AcademicTask> {
        return allTasks()
            .filter { DateMath.dayKeyFor(it.dueAtMillis, timeZone) == dayKey }
            .filter { persisted.showCompletedInPlanner || !isTaskFinishedInPlanner(it) }
            .sortedWith(
                compareBy<AcademicTask> { isTaskFinishedInPlanner(it) }
                    .thenBy { it.dueAtMillis }
            )
    }

    fun academicTasksForCalendarDay(dayKey: DayKey): List<AcademicTask> {
        return tasksForCalendarDay(dayKey).filter { it.courseId != null }
    }

    fun personalTasksForCalendarDay(dayKey: DayKey): List<AcademicTask> {
        return tasksForCalendarDay(dayKey).filter { it.courseId == null }
    }

    val calendarExpansionOverrides = mutableStateMapOf<String, Boolean>()

    fun isCalendarSectionExpanded(dayKey: DayKey, section: String, defaultExpanded: Boolean): Boolean {
        val key = "${dayKey.toStorageString()}:$section"
        return calendarExpansionOverrides[key] ?: defaultExpanded
    }

    fun toggleCalendarSection(dayKey: DayKey, section: String, defaultExpanded: Boolean) {
        val key = "${dayKey.toStorageString()}:$section"
        val current = calendarExpansionOverrides[key] ?: defaultExpanded
        calendarExpansionOverrides[key] = !current
    }

    fun setCalendarSectionExpanded(dayKey: DayKey, section: String, expanded: Boolean) {
        val key = "${dayKey.toStorageString()}:$section"
        calendarExpansionOverrides[key] = expanded
    }

    fun eventsForCalendarDay(dayKey: DayKey): List<ExternalEvent> {
        return snapshot.externalEvents
            .filter { DateMath.dayKeyFor(it.startAtMillis, timeZone) == dayKey }
            .sortedBy { it.startAtMillis }
    }

    // --- Updates & Notifications ---

    fun selectUpdatesFilter(filter: UpdatesFilter) {
        updatesFilter = filter
    }

    fun isNotificationRead(notificationId: String): Boolean =
        notificationId in persisted.readNotificationIds

    fun unreadNotificationCount(): Int {
        return visibleBaseNotifications().count { it.id !in persisted.readNotificationIds }
    }

    private fun visibleBaseNotifications(): List<AcademicNotification> {
        val settings = persisted.notificationSettings
        val prefs = persisted.courseNotificationPreferences
        return snapshot.notifications
            .filter { notif ->
                val matchesImportance = settings.filterMode == NotificationFilterMode.ALL || notif.isImportant
                val coursePref = prefs[notif.courseId]
                val courseAllowed = coursePref == null || (!coursePref.isMuted && coursePref.updatesEnabled)
                matchesImportance && courseAllowed
            }
            .sortedByDescending { it.createdAtMillis }
    }

    fun groupedNotifications(): List<NotificationGroup> {
        val ordered = visibleBaseNotifications()
        val grouped = linkedMapOf<String, MutableList<AcademicNotification>>()
        for (item in ordered) {
            grouped.getOrPut(item.contentKey) { mutableListOf() }.add(item)
        }
        val groups = grouped.map { (contentKey, items) ->
            val sortedItems = items.sortedByDescending { it.createdAtMillis }
            val unread = sortedItems.count { it.id !in persisted.readNotificationIds }
            NotificationGroup(
                contentKey = contentKey,
                latest = sortedItems.first(),
                items = sortedItems,
                hasUnread = unread > 0,
                unreadCount = unread
            )
        }.sortedByDescending { it.latest.createdAtMillis }

        return when (updatesFilter) {
            UpdatesFilter.ALL -> groups
            UpdatesFilter.UNREAD -> groups.filter { it.hasUnread }
        }
    }

    fun openNotificationGroup(group: NotificationGroup) {
        val idsToMark = group.items.map { it.id }.toSet()
        if (!idsToMark.all { it in persisted.readNotificationIds }) {
            updatePersisted { copy(readNotificationIds = readNotificationIds + idsToMark) }
        }
        navigateDeepLink(group.latest.deepLinkTarget)
    }

    fun markAllNotificationsRead() {
        val allIds = snapshot.notifications.map { it.id }.toSet()
        updatePersisted { copy(readNotificationIds = readNotificationIds + allIds) }
    }

    // --- Settings, Appearance, Reminders & Cache ---

    fun setAppearanceMode(mode: AppearanceMode) {
        updatePersisted { copy(appearanceMode = mode) }
    }

    fun updateNotificationSettings(transform: (NotificationSettings) -> NotificationSettings) {
        updatePersisted { copy(notificationSettings = transform(notificationSettings)) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        updatePersisted { copy(hapticsEnabled = enabled) }
    }

    fun setTaskReminderOverride(taskId: String, override: TaskReminderOverride?) {
        updatePersisted {
            val next = taskReminderOverrides.toMutableMap()
            if (override == null || (!override.isMuted && override.customOffsetsMinutes == null && override.exactReminderAtMillis == null)) {
                next.remove(taskId)
            } else {
                next[taskId] = override
            }
            copy(taskReminderOverrides = next)
        }
    }

    fun setCourseNotificationPreference(courseId: String, pref: CourseNotificationPreference?) {
        updatePersisted {
            val next = courseNotificationPreferences.toMutableMap()
            if (pref == null || (!pref.isMuted && pref.updatesEnabled && pref.deadlinesEnabled)) {
                next.remove(courseId)
            } else {
                next[courseId] = pref
            }
            copy(courseNotificationPreferences = next)
        }
    }

    fun snoozeReminder(taskId: String, snoozeMinutes: Int): SnoozeEvaluation {
        val task = taskById(taskId)
            ?: return SnoozeEvaluation.Rejected("This activity is no longer available.")
        val evaluation = ReminderScheduler.evaluateSnooze(
            task = task,
            snoozeMinutes = snoozeMinutes,
            nowMillis = nowMillis(),
            settings = persisted.notificationSettings,
            isTaskCompleted = isTaskFinishedInPlanner(task),
            timeZone = timeZone
        )
        if (evaluation is SnoozeEvaluation.Valid) {
            updatePersisted {
                val filtered = snoozedReminders.filterNot { it.taskId == taskId }
                copy(snoozedReminders = filtered + evaluation.record)
            }
        }
        return evaluation
    }

    fun updateTimeZone(newTimeZone: TimeZone) {
        timeZone = newTimeZone
        pruneInvalidSnoozesIfNeeded()
        onRemindersReconciled?.invoke(reconcileReminders())
    }

    fun simulateIncomingAcademicUpdate(notification: AcademicNotification) {
        val nextNotifications = listOf(notification) + snapshot.notifications.filterNot { it.id == notification.id }
        updateSnapshot(snapshot.copy(notifications = nextNotifications))
    }

    fun reconcileReminders(): ReconciledReminderSchedule {
        return ReminderScheduler.reconcileSchedule(
            tasks = allTasks(),
            settings = persisted.notificationSettings,
            nowMillis = nowMillis(),
            isTaskCompleted = ::isTaskFinishedInPlanner,
            taskOverrides = persisted.taskReminderOverrides,
            coursePreferences = persisted.courseNotificationPreferences,
            snoozedReminders = persisted.snoozedReminders,
            classSessions = snapshot.classSessions,
            timeZone = timeZone
        )
    }

    fun handleNotificationDeepLinkRoute(route: String) {
        when {
            route.startsWith("task:") -> {
                val taskId = route.removePrefix("task:")
                val task = taskById(taskId)
                if (task != null) {
                    openTaskDetail(task.id)
                } else {
                    activeTaskId = null
                    selectedCourseId = null
                    selectedTab = AppTab.PLANNER
                    statusBannerMessage = "This activity is no longer available."
                }
            }
            route == "planner:todo" -> {
                activeTaskId = null
                selectedCourseId = null
                selectedTab = AppTab.PLANNER
            }
            route.startsWith("course:") -> {
                val courseId = route.removePrefix("course:")
                if (courseById(courseId) != null) {
                    openCourse(courseId, CourseSection.OVERVIEW)
                } else {
                    activeTaskId = null
                    selectedCourseId = null
                    selectedTab = AppTab.HOME
                    statusBannerMessage = "This course is no longer available."
                }
            }
            else -> {
                activeTaskId = null
                selectedCourseId = null
                selectedTab = AppTab.HOME
            }
        }
    }

    fun handleWidgetDeepLinkUri(uri: String) {
        when (val resolution = WidgetDeepLinkRouter.resolve(uri, snapshot, persisted)) {
            is WidgetRouteValidationResult.Valid -> {
                when (val target = resolution.target) {
                    WidgetDeepLinkTarget.Planner -> {
                        activeTaskId = null
                        selectedCourseId = null
                        selectedTab = AppTab.PLANNER
                    }
                    WidgetDeepLinkTarget.Updates -> {
                        activeTaskId = null
                        selectedCourseId = null
                        selectedTab = AppTab.UPDATES
                    }
                    is WidgetDeepLinkTarget.TaskDetail -> {
                        openTaskDetail(target.taskId)
                    }
                    is WidgetDeepLinkTarget.CourseOverview -> {
                        openCourse(target.courseId, CourseSection.OVERVIEW)
                    }
                }
            }
            is WidgetRouteValidationResult.Unavailable -> {
                statusBannerMessage = resolution.reason
            }
        }
    }

    fun scheduledReminders(): List<ReminderPlanResult> {
        return ReminderScheduler.planAllReminders(
            tasks = allTasks(),
            settings = persisted.notificationSettings,
            nowMillis = nowMillis(),
            isTaskCompleted = ::isTaskFinishedInPlanner,
            timeZone = timeZone
        )
    }

    fun scheduledNotificationSpecs(): List<ScheduledNotificationSpec> {
        return reconcileReminders().specs
    }

    fun triggerDemoReminderPreview(taskId: String? = null): LocalReminderPreview? {
        val specs = scheduledNotificationSpecs()
        val targetSpec = if (taskId != null) {
            specs.firstOrNull { taskId in it.taskIds }
        } else {
            specs.firstOrNull()
        }
        if (targetSpec != null) {
            val preview = ReminderScheduler.buildPreview(
                spec = targetSpec,
                hideSensitiveLockScreenDetails = persisted.notificationSettings.hideSensitiveLockScreenDetails,
                timeZone = timeZone
            )
            activeReminderPreview = preview
            return preview
        }
        val plans = scheduledReminders()
        val scheduled = plans.filterIsInstance<ReminderPlanResult.Scheduled>()
        val target = if (taskId != null) {
            scheduled.firstOrNull { it.taskId == taskId }
        } else {
            scheduled.firstOrNull()
        }
        if (target == null) {
            statusBannerMessage = if (!persisted.notificationSettings.enabled || !persisted.notificationSettings.deadlineRemindersEnabled) {
                "Enable Notifications & Deadline Reminders to preview a reminder."
            } else {
                "No upcoming uncompleted deadlines qualify for a reminder right now."
            }
            return null
        }
        val preview = ReminderScheduler.buildPreview(target, nowMillis(), timeZone)
        activeReminderPreview = preview
        return preview
    }

    fun estimatedDemoCacheBytes(extraDeviceBytes: Long = 0L): Long {
        val contentBytes = if (persisted.cacheClearedAtMillis != null) {
            0L
        } else {
            snapshot.modules.flatMap { it.items }.sumOf { it.estimatedCacheBytes }
        }
        return contentBytes + extraDeviceBytes
    }

    fun clearCachedState(onClearDiskCache: () -> Unit = {}) {
        onClearDiskCache()
        pdfSearchIndexCoordinator.purgeAllBodies()
        updatePersisted { copy(cacheClearedAtMillis = nowMillis()) }
        statusBannerMessage = "Local cache cleared."
    }

    fun updateDataStorageSettings(transform: (DataStorageSettings) -> DataStorageSettings) {
        updatePersisted {
            copy(dataStorageSettings = transform(dataStorageSettings))
        }
    }

    fun setWifiAutoDownloadEnabled(enabled: Boolean) {
        updateDataStorageSettings { it.copy(wifiAutoDownloadEnabled = enabled) }
    }

    fun setMobileAutoDownloadEnabled(enabled: Boolean) {
        updateDataStorageSettings { it.copy(mobileAutoDownloadEnabled = enabled) }
    }

    fun setCategoryLimitMB(category: ResourceCategory, onWifi: Boolean, limitMB: Int) {
        val clamped = limitMB.coerceAtLeast(0)
        updateDataStorageSettings { current ->
            if (onWifi) {
                current.copy(wifiLimitsMB = current.wifiLimitsMB + (category to clamped))
            } else {
                current.copy(mobileLimitsMB = current.mobileLimitsMB + (category to clamped))
            }
        }
    }

    fun setMaxCacheTier(tier: MaxCacheTier) {
        updateDataStorageSettings { it.copy(maxCacheTier = tier) }
        coroutineScope.launch {
            resourceCacheManager?.enforceLruBudget()
        }
    }

    suspend fun computeStorageBreakdown(): StorageBreakdown {
        val manager = resourceCacheManager
        if (manager != null) {
            return manager.getBreakdown()
        }
        return StorageBreakdown(
            totalBytes = estimatedDemoCacheBytes(),
            byCategoryBytes = ResourceCategory.entries.associateWith { 0L },
            byCourseBytes = emptyMap(),
            protectedBytes = 0L,
            protectedCount = 0
        )
    }

    suspend fun clearCourseCache(courseId: String): ClearCacheResult {
        val manager = resourceCacheManager ?: return ClearCacheResult(0L, 0, 0L, 0)
        val result = manager.clearCourse(courseId)
        statusBannerMessage = if (result.protectedCount > 0) {
            "Cleared course cache (${result.protectedCount} open item(s) kept)."
        } else {
            "Course cache cleared."
        }
        return result
    }

    suspend fun clearAllManagedCache(onLegacyClear: () -> Unit = {}): ClearCacheResult {
        val manager = resourceCacheManager
        val result = manager?.clearAll() ?: ClearCacheResult(0L, 0, 0L, 0)
        if (result.protectedCount == 0) {
            withContext(Dispatchers.IO) {
                onLegacyClear()
            }
            pdfSearchIndexCoordinator.purgeAllBodies()
            updatePersisted { copy(cacheClearedAtMillis = nowMillis()) }
            statusBannerMessage = "Local cache cleared."
        } else {
            statusBannerMessage = "Cleared unprotected cache (${result.protectedCount} open item(s) kept)."
        }
        return result
    }

    // --- Universal Search & Spotlight Actions ---

    fun setSpotlightIndexingEnabled(enabled: Boolean) {
        updatePersisted { copy(spotlightIndexingEnabled = enabled) }
    }

    fun setSystemShortcutsEnabled(enabled: Boolean) {
        updatePersisted { copy(systemShortcutsEnabled = enabled) }
    }

    fun openAddPersonalTaskSheet() {
        showAddPersonalTaskSheet = true
    }

    fun dismissAddPersonalTaskSheet() {
        showAddPersonalTaskSheet = false
    }

    fun handleSystemShortcutUri(uri: String): Boolean {
        if (!persisted.systemShortcutsEnabled) {
            statusBannerMessage = "System Shortcuts are disabled in Settings."
            return false
        }
        if (viewerManager.activeViewer?.requiresLockDownBrowser == true) {
            statusBannerMessage = "Finish or close the active protected session before opening shortcuts."
            return false
        }
        val route = SystemShortcutDeepLink.parse(uri) ?: return false
        flushPendingDrafts()
        activeExternalEvent = null
        activeSettingsDestination = null
        showAddPersonalTaskSheet = false
        when (route) {
            is SystemShortcutRoute.Search -> {
                activeTaskId = null
                selectedCourseId = null
                openSearch(SearchOrigin.HOME)
                if (!route.query.isNullOrBlank()) {
                    updateSearchQuery(route.query)
                }
            }
            SystemShortcutRoute.Planner -> {
                activeTaskId = null
                selectedCourseId = null
                searchSession = searchSession.copy(isOpen = false)
                selectedTab = AppTab.PLANNER
            }
            SystemShortcutRoute.Updates -> {
                activeTaskId = null
                selectedCourseId = null
                searchSession = searchSession.copy(isOpen = false)
                selectedTab = AppTab.UPDATES
            }
            SystemShortcutRoute.NewTask -> {
                activeTaskId = null
                selectedCourseId = null
                searchSession = searchSession.copy(isOpen = false)
                selectedTab = AppTab.PLANNER
                showAddPersonalTaskSheet = true
            }
            is SystemShortcutRoute.Course -> {
                if (courseById(route.courseId) != null) {
                    searchSession = searchSession.copy(isOpen = false)
                    openCourse(route.courseId, CourseSection.OVERVIEW)
                } else {
                    statusBannerMessage = "This course is no longer available."
                    return false
                }
            }
        }
        return true
    }

    fun onPdfFileCached(documentId: String, file: File, extractor: PdfTextExtractor) {
        pdfSearchIndexCoordinator.indexFileIfNeeded(documentId, file, extractor)
        recomputeSearchIfActive()
    }

    fun openSearch(origin: SearchOrigin) {
        val allCourseIds = snapshot.courses.map { it.id }.toSet()
        searchSession = searchSession.copy(
            isOpen = true,
            origin = origin,
            selectedCourseIds = allCourseIds,
            coursesInitialized = true,
            termFilter = com.niku.app.search.SearchTermFilter.ALL,
            completionFilter = com.niku.app.search.SearchCompletionFilter.ALL,
            zeroCoursesSelected = false
        )
        recomputeSearchResults()
    }

    fun closeSearch() {
        val originTab = when (searchSession.origin) {
            SearchOrigin.HOME -> AppTab.HOME
            SearchOrigin.COURSES -> AppTab.COURSES
        }
        searchReturnContext = null
        activeExternalEvent = null
        activeSettingsDestination = null
        highlightedDiscussionPostId = null
        // Preserve filter choices in memory during session; clear query + transient scroll state
        searchSession = searchSession.copy(
            isOpen = false,
            query = "",
            results = emptyList(),
            activeNlLabels = emptyList(),
            scrollIndex = 0,
            scrollOffsetPx = 0
        )
        selectedTab = originTab
    }

    fun updateSearchQuery(query: String) {
        searchSession = searchSession.copy(
            query = query,
            scrollIndex = 0,
            scrollOffsetPx = 0
        )
        recomputeSearchResults()
    }

    fun selectSearchCategory(category: SearchCategory) {
        searchSession = searchSession.copy(
            selectedCategory = category,
            scrollIndex = 0,
            scrollOffsetPx = 0
        )
        recomputeSearchResults()
    }

    fun toggleSearchCourseSelection(courseId: String) {
        val current = if (searchSession.coursesInitialized) {
            searchSession.selectedCourseIds
        } else {
            snapshot.courses.map { it.id }.toSet()
        }
        val next = if (courseId in current) current - courseId else current + courseId
        searchSession = searchSession.copy(
            selectedCourseIds = next,
            coursesInitialized = true,
            zeroCoursesSelected = next.isEmpty(),
            scrollIndex = 0,
            scrollOffsetPx = 0
        )
        recomputeSearchResults()
    }

    fun selectAllSearchCourses() {
        val allIds = snapshot.courses.map { it.id }.toSet()
        searchSession = searchSession.copy(
            selectedCourseIds = allIds,
            coursesInitialized = true,
            zeroCoursesSelected = false,
            scrollIndex = 0,
            scrollOffsetPx = 0
        )
        recomputeSearchResults()
    }

    fun clearAllSearchCourses() {
        searchSession = searchSession.copy(
            selectedCourseIds = emptySet(),
            coursesInitialized = true,
            zeroCoursesSelected = true,
            scrollIndex = 0,
            scrollOffsetPx = 0
        )
        recomputeSearchResults()
    }

    fun selectSearchTermFilter(termFilter: SearchTermFilter) {
        searchSession = searchSession.copy(
            termFilter = termFilter,
            scrollIndex = 0,
            scrollOffsetPx = 0
        )
        recomputeSearchResults()
    }

    fun selectSearchCompletionFilter(completionFilter: SearchCompletionFilter) {
        searchSession = searchSession.copy(
            completionFilter = completionFilter,
            scrollIndex = 0,
            scrollOffsetPx = 0
        )
        recomputeSearchResults()
    }

    fun resetSearchFilters() {
        val allIds = snapshot.courses.map { it.id }.toSet()
        searchSession = searchSession.copy(
            selectedCategory = SearchCategory.ALL,
            selectedCourseIds = allIds,
            coursesInitialized = true,
            zeroCoursesSelected = false,
            termFilter = SearchTermFilter.ALL,
            completionFilter = SearchCompletionFilter.ALL,
            scrollIndex = 0,
            scrollOffsetPx = 0
        )
        recomputeSearchResults()
    }

    fun updateSearchScrollPosition(index: Int, offsetPx: Int) {
        if (searchSession.scrollIndex != index || searchSession.scrollOffsetPx != offsetPx) {
            searchSession = searchSession.copy(scrollIndex = index, scrollOffsetPx = offsetPx)
        }
    }

    fun submitCurrentSearchToRecent() {
        recordRecentQuery(searchSession.query)
    }

    fun clearSearchHistory() {
        updatePersisted {
            copy(
                recentSearchQueries = emptyList(),
                recentlyOpenedItems = emptyList()
            )
        }
    }

    fun sanitizedRecentlyOpened(): List<RecentlyOpenedEntry> {
        return NikuSearchEngine.sanitizeRecentlyOpened(
            entries = persisted.recentlyOpenedItems,
            snapshot = snapshot,
            persisted = persisted
        )
    }

    fun recomputeSearchResults() {
        val parsed = com.niku.app.search.NaturalLanguageParser.parse(searchSession.query)
        val results = NikuSearchEngine.search(
            snapshot = snapshot,
            persisted = persisted,
            pdfIndexCoordinator = pdfSearchIndexCoordinator,
            query = searchSession.query,
            category = searchSession.selectedCategory,
            selectedCourseIds = searchSession.selectedCourseIds,
            coursesInitialized = searchSession.coursesInitialized,
            termFilter = searchSession.termFilter,
            completionFilter = searchSession.completionFilter,
            referenceMillis = nowMillis(),
            timeZone = timeZone
        )
        searchSession = searchSession.copy(
            results = results,
            activeNlLabels = parsed.activeLabels
        )
    }

    private fun recomputeSearchIfActive() {
        if (searchSession.isOpen || searchReturnContext != null) {
            recomputeSearchResults()
        }
    }

    private fun recordRecentQuery(rawQuery: String) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return
        val now = nowMillis()
        val deduped = persisted.recentSearchQueries
            .filterNot { it.query.equals(trimmed, ignoreCase = true) }
        val updated = (listOf(RecentSearchEntry(trimmed, now)) + deduped).take(10)
        updatePersisted { copy(recentSearchQueries = updated) }
    }

    private fun recordRecentlyOpened(entry: RecentlyOpenedEntry) {
        val deduped = persisted.recentlyOpenedItems
            .filterNot { it.canonicalKey == entry.canonicalKey }
        val updated = (listOf(entry) + deduped).take(10)
        updatePersisted { copy(recentlyOpenedItems = updated) }
    }

    fun openSearchResult(result: SearchResult) {
        val validation = SearchDeepLinkValidator.validateResult(result, snapshot, persisted)
        if (validation is DeepLinkValidationResult.Unavailable) {
            statusBannerMessage = validation.reason
            recomputeSearchResults()
            return
        }
        recordRecentQuery(searchSession.query)
        val resolvedTarget = when (validation) {
            is DeepLinkValidationResult.Valid -> validation.target
            is DeepLinkValidationResult.Restricted -> {
                statusBannerMessage = validation.reason
                validation.fallbackTarget ?: return
            }
            is DeepLinkValidationResult.Unavailable -> return
        }
        if (validation is DeepLinkValidationResult.Valid) {
            recordRecentlyOpened(
                RecentlyOpenedEntry(
                    canonicalKey = result.canonicalKey,
                    entityKind = result.entityKind,
                    canonicalId = result.canonicalId,
                    title = result.title,
                    subtitle = result.subtitle,
                    courseId = result.courseId,
                    courseCode = result.courseCode,
                    badgeLabel = result.badgeLabel,
                    routeTarget = resolvedTarget,
                    timestampMillis = nowMillis()
                )
            )
        }
        launchRouteTarget(resolvedTarget, fromSearch = true)
    }

    fun openRecentlyOpenedEntry(entry: RecentlyOpenedEntry) {
        val validation = SearchDeepLinkValidator.validateRecentlyOpened(entry, snapshot, persisted)
        when (validation) {
            is DeepLinkValidationResult.Valid -> launchRouteTarget(validation.target, fromSearch = true)
            is DeepLinkValidationResult.Restricted -> {
                statusBannerMessage = validation.reason
                validation.fallbackTarget?.let { launchRouteTarget(it, fromSearch = true) }
            }
            is DeepLinkValidationResult.Unavailable -> {
                statusBannerMessage = validation.reason
                updatePersisted {
                    copy(recentlyOpenedItems = recentlyOpenedItems.filterNot { it.canonicalKey == entry.canonicalKey })
                }
            }
        }
    }

    fun handleExternalSearchUri(uri: String) {
        when (val validation = SearchDeepLinkValidator.validateUri(uri, snapshot, persisted)) {
            is DeepLinkValidationResult.Valid -> {
                searchSession = searchSession.copy(isOpen = false)
                searchReturnContext = null
                launchRouteTarget(validation.target, fromSearch = false)
            }
            is DeepLinkValidationResult.Restricted -> {
                statusBannerMessage = validation.reason
                validation.fallbackTarget?.let {
                    searchSession = searchSession.copy(isOpen = false)
                    searchReturnContext = null
                    launchRouteTarget(it, fromSearch = false)
                }
            }
            is DeepLinkValidationResult.Unavailable -> {
                statusBannerMessage = validation.reason
            }
        }
    }

    fun dismissExternalEvent() {
        activeExternalEvent = null
        val ctx = searchReturnContext
        if (ctx != null && ctx.launchedExternalEventId != null) {
            returnFromSearchDestination()
        }
    }

    fun closeSettingsDestination() {
        activeSettingsDestination = null
        val ctx = searchReturnContext
        if (ctx != null && ctx.launchedSettingsDestination != null) {
            returnFromSearchDestination()
        }
    }

    fun notifySearchViewerDismissed(viewerId: String?) {
        val ctx = searchReturnContext
        if (ctx != null && ctx.launchedViewerId != null && (viewerId == null || ctx.launchedViewerId == viewerId)) {
            returnFromSearchDestination()
        }
    }

    fun returnFromSearchDestination(): Boolean {
        val ctx = searchReturnContext ?: return false
        searchReturnContext = null
        activeTaskId = null
        activeExternalEvent = null
        activeSettingsDestination = null
        highlightedDiscussionPostId = null
        // Clear launched course state cleanly if Search launched a course route
        if (ctx.launchedCourseAnchor != null) {
            selectedCourseId = null
            showingCourseInfo = false
            showingAnnouncementsSheet = false
            activeMoreToolKind = null
            activeDiscussionTopicId = null
            activeDiscussionThreadId = null
            activeDiscussionReplyTargetId = null
            activeAnnouncementId = null
            highlightedContentItemId = null
            activeContentModuleId = null
            activeContentSubmoduleId = null
        }
        selectedTab = when (ctx.origin) {
            SearchOrigin.HOME -> AppTab.HOME
            SearchOrigin.COURSES -> AppTab.COURSES
        }
        searchSession = searchSession.copy(isOpen = true, origin = ctx.origin)
        recomputeSearchResults()
        return true
    }

    private fun consumeSearchReturnIfCourseClosed() {
        val ctx = searchReturnContext
        if (ctx != null && ctx.launchedCourseAnchor != null && activeTaskId == null && viewerManager.activeViewerId == null) {
            returnFromSearchDestination()
        }
    }

    private fun matchesLaunchedCourseAnchor(): Boolean {
        val anchor = searchReturnContext?.launchedCourseAnchor ?: return false
        return selectedCourseId == anchor.courseId &&
            selectedCourseSection == anchor.section &&
            showingCourseInfo == anchor.showingCourseInfo &&
            activeMoreToolKind == anchor.activeMoreToolKind &&
            activeDiscussionTopicId == anchor.activeDiscussionTopicId &&
            activeDiscussionThreadId == anchor.activeDiscussionThreadId &&
            activeAnnouncementId == anchor.activeAnnouncementId &&
            activeContentModuleId == anchor.activeContentModuleId &&
            activeContentSubmoduleId == anchor.activeContentSubmoduleId
    }

    private fun launchRouteTarget(target: SearchRouteTarget, fromSearch: Boolean) {
        val origin = searchSession.origin
        if (fromSearch) {
            searchSession = searchSession.copy(isOpen = false)
        }
        activeExternalEvent = null
        activeSettingsDestination = null
        highlightedDiscussionPostId = null

        when (target) {
            is SearchRouteTarget.CourseOverview -> {
                openCourse(target.courseId, CourseSection.OVERVIEW)
                recordCourseReturnAnchor(fromSearch, origin)
            }
            is SearchRouteTarget.CourseInfo -> {
                openCourse(target.courseId, CourseSection.OVERVIEW)
                openCourseInfo()
                recordCourseReturnAnchor(fromSearch, origin)
            }
            is SearchRouteTarget.CourseContent -> {
                openCourse(target.courseId, CourseSection.CONTENT, target.contentItemId)
                recordCourseReturnAnchor(fromSearch, origin)
            }
            is SearchRouteTarget.PdfDocument -> {
                val viewerItem = resolvePdfViewerItem(target)
                if (viewerItem != null) {
                    val launched = viewerItem.copy(
                        pdfPageIndex = target.pageIndex.coerceAtLeast(0),
                        pdfSearchQuery = target.searchQuery?.takeIf { it.isNotBlank() },
                        pdfSearchJumpTrigger = if (target.searchQuery.isNullOrBlank()) 0 else 1
                    )
                    if (fromSearch) {
                        searchReturnContext = SearchReturnContext(
                            origin = origin,
                            launchedTab = selectedTab,
                            launchedViewerId = launched.id
                        )
                    }
                    viewerManager.open(launched)
                } else {
                    statusBannerMessage = "PDF document is no longer available."
                    if (fromSearch) {
                        searchSession = searchSession.copy(isOpen = true)
                    }
                }
            }
            is SearchRouteTarget.CourseActivities -> {
                if (target.activityId != null) {
                    if (fromSearch) {
                        searchReturnContext = SearchReturnContext(
                            origin = origin,
                            launchedTab = selectedTab,
                            launchedTaskId = target.activityId
                        )
                    }
                    openTaskDetail(target.activityId)
                } else {
                    openCourse(target.courseId, CourseSection.ACTIVITIES)
                    recordCourseReturnAnchor(fromSearch, origin)
                }
            }
            is SearchRouteTarget.CourseGrades -> {
                openCourse(target.courseId, CourseSection.GRADES)
                triggerSyncIfStale("OPEN_GRADES")
                recordCourseReturnAnchor(fromSearch, origin)
            }
            is SearchRouteTarget.CourseAnnouncements -> {
                openCourseAnnouncements(target.courseId, target.announcementId)
                recordCourseReturnAnchor(fromSearch, origin)
            }
            is SearchRouteTarget.CourseDiscussionTopic -> {
                openCourseDiscussions(target.courseId, topicId = target.topicId)
                recordCourseReturnAnchor(fromSearch, origin)
            }
            is SearchRouteTarget.CourseDiscussionThread -> {
                openCourseDiscussions(target.courseId, topicId = target.topicId, threadId = target.threadId)
                highlightedDiscussionPostId = target.highlightedPostId
                recordCourseReturnAnchor(fromSearch, origin)
            }
            is SearchRouteTarget.CourseMoreTool -> {
                openCourse(target.courseId, CourseSection.MORE)
                openMoreTool(target.toolKind)
                recordCourseReturnAnchor(fromSearch, origin)
            }
            is SearchRouteTarget.TaskDetail -> {
                val task = taskById(target.taskId)
                if (task != null && task.kind == TaskKind.DISCUSSION && task.courseId != null) {
                    openTaskDetail(target.taskId)
                    recordCourseReturnAnchor(fromSearch, origin)
                } else {
                    if (fromSearch) {
                        searchReturnContext = SearchReturnContext(
                            origin = origin,
                            launchedTab = selectedTab,
                            launchedTaskId = target.taskId
                        )
                    }
                    openTaskDetail(target.taskId)
                }
            }
            is SearchRouteTarget.ExternalEvent -> {
                val event = snapshot.externalEvents.firstOrNull { it.id == target.eventId }
                if (event != null) {
                    if (fromSearch) {
                        searchReturnContext = SearchReturnContext(
                            origin = origin,
                            launchedTab = selectedTab,
                            launchedExternalEventId = event.id
                        )
                    }
                    activeExternalEvent = event
                } else {
                    statusBannerMessage = "Calendar event is no longer available."
                    if (fromSearch) searchSession = searchSession.copy(isOpen = true)
                }
            }
            is SearchRouteTarget.SettingsDestination -> {
                selectedTab = AppTab.SETTINGS
                activeSettingsDestination = target.destination
                if (fromSearch) {
                    searchReturnContext = SearchReturnContext(
                        origin = origin,
                        launchedTab = AppTab.SETTINGS,
                        launchedSettingsDestination = target.destination
                    )
                }
            }
        }
    }

    private fun recordCourseReturnAnchor(fromSearch: Boolean, origin: SearchOrigin) {
        val cId = selectedCourseId
        if (!fromSearch || cId == null) return
        searchReturnContext = SearchReturnContext(
            origin = origin,
            launchedTab = AppTab.COURSES,
            launchedCourseAnchor = SearchCourseAnchor(
                courseId = cId,
                section = selectedCourseSection,
                showingCourseInfo = showingCourseInfo,
                activeMoreToolKind = activeMoreToolKind,
                activeDiscussionTopicId = activeDiscussionTopicId,
                activeDiscussionThreadId = activeDiscussionThreadId,
                activeAnnouncementId = activeAnnouncementId,
                activeContentModuleId = activeContentModuleId,
                activeContentSubmoduleId = activeContentSubmoduleId
            )
        )
    }

    private fun resolvePdfViewerItem(target: SearchRouteTarget.PdfDocument): ViewerItem? {
        if (target.contentItemId != null) {
            val item = snapshot.modules.flatMap { it.items }.firstOrNull { it.id == target.contentItemId } ?: return null
            val prefix = courseById(item.courseId)?.code ?: "UCM"
            return ViewerItem(
                id = "content:${item.id}",
                title = item.title,
                subtitle = "$prefix • ${item.durationOrPages}",
                kind = ViewerKind.PDF,
                courseColorToken = courseColor(item.courseId),
                sourceReference = item.urlOrReference,
                summary = item.summary,
                pdfPages = item.pdfPages.ifEmpty { listOf("${item.title}\n\n${item.summary}") }
            )
        }
        if (target.taskId != null && target.attachmentId != null) {
            val task = taskById(target.taskId) ?: return null
            val att = task.attachments.firstOrNull { it.id == target.attachmentId } ?: return null
            val prefix = task.courseCode ?: "UCM"
            return ViewerItem(
                id = "att:${att.id}",
                title = att.title,
                subtitle = "$prefix • ${att.pagesOrDuration}",
                kind = ViewerKind.PDF,
                courseColorToken = courseColor(task.courseId),
                sourceReference = att.reference,
                summary = att.summary,
                pdfPages = att.pdfPages.ifEmpty { listOf("${att.title}\n\n${att.summary}") }
            )
        }
        return null
    }

    private fun pruneSnoozesForState(
        targetSnapshot: AcademicSnapshot,
        targetPersisted: PersistedAppState
    ): List<com.niku.app.model.SnoozedReminderRecord> {
        if (targetPersisted.snoozedReminders.isEmpty()) return emptyList()
        val allTasks = targetSnapshot.tasks + targetPersisted.personalTasks
        return ReminderScheduler.pruneInvalidSnoozes(
            snoozedReminders = targetPersisted.snoozedReminders,
            tasks = allTasks,
            settings = targetPersisted.notificationSettings,
            nowMillis = nowMillis(),
            isTaskCompleted = { task ->
                task.id in targetPersisted.manualCompletedTaskIds ||
                    (targetPersisted.taskSubmissions[task.id]?.status ?: task.brightspaceStatus).isSubmittedOrGraded
            },
            taskOverrides = targetPersisted.taskReminderOverrides,
            coursePreferences = targetPersisted.courseNotificationPreferences,
            timeZone = timeZone
        )
    }

    private fun pruneInvalidSnoozesIfNeeded() {
        if (persisted.snoozedReminders.isEmpty()) return
        val pruned = pruneSnoozesForState(snapshot, persisted)
        if (pruned != persisted.snoozedReminders) {
            updatePersisted { copy(snoozedReminders = pruned) }
        }
    }

    fun updateSnapshot(nextSnapshot: AcademicSnapshot) {
        snapshot = nextSnapshot
        invalidateTaskDataCaches()
        spotlightSyncVersion++
        recomputeSearchIfActive()
        pruneInvalidSnoozesIfNeeded()

        val updatePlan = ReminderScheduler.evaluateNewAcademicUpdates(
            notifications = nextSnapshot.notifications,
            deliveredUpdateIds = persisted.deliveredUpdateIds,
            deliveredUpdateIdsInitialized = persisted.deliveredUpdateIdsInitialized,
            settings = persisted.notificationSettings,
            coursePreferences = persisted.courseNotificationPreferences,
            nowMillis = nowMillis(),
            timeZone = timeZone
        )
        if (updatePlan.deliveredUpdateIds != persisted.deliveredUpdateIds ||
            updatePlan.initialized != persisted.deliveredUpdateIdsInitialized
        ) {
            updatePersisted {
                copy(
                    deliveredUpdateIds = updatePlan.deliveredUpdateIds,
                    deliveredUpdateIdsInitialized = updatePlan.initialized
                )
            }
        }
        if (updatePlan.deliveries.isNotEmpty()) {
            onAcademicUpdatesToDeliver?.invoke(updatePlan.deliveries)
        }

        onSpotlightSyncRequested?.invoke(nextSnapshot, persisted.spotlightIndexingEnabled)
        onRemindersReconciled?.invoke(reconcileReminders())
        onWidgetSyncRequested?.invoke(nextSnapshot, persisted, nowMillis(), timeZone)
    }

    fun refreshSnapshotFromProvider() {
        updateSnapshot(dataProvider.loadSnapshot(nowMillis()))
    }

    private inline fun updatePersisted(transform: PersistedAppState.() -> PersistedAppState) {
        val nextEnabled: Boolean
        val currentSnapshot: AcademicSnapshot
        val nextPersisted: PersistedAppState
        synchronized(persistenceLock) {
            draftDebounceJob?.cancel()
            draftDebounceJob = null
            val rawNext = persisted.transform()
            val prunedSnoozes = pruneSnoozesForState(snapshot, rawNext)
            val next = if (prunedSnoozes != rawNext.snoozedReminders) {
                rawNext.copy(snoozedReminders = prunedSnoozes)
            } else {
                rawNext
            }
            persisted = next
            nextPersisted = next
            invalidateTaskDataCaches()
            spotlightSyncVersion++
            nextEnabled = next.spotlightIndexingEnabled
            currentSnapshot = snapshot
            val token = writeGeneration.incrementAndGet()
            encodeCount.incrementAndGet()
            val encoded = PersistedStateCodec.encode(next)
            persistenceWriteCount.incrementAndGet()
            persistenceStore.writeString(PersistedStateCodec.STORAGE_KEY, encoded)
            lastPersistedGeneration = token
        }
        recomputeSearchIfActive()
        onSpotlightSyncRequested?.invoke(currentSnapshot, nextEnabled)
        onRemindersReconciled?.invoke(reconcileReminders())
        onWidgetSyncRequested?.invoke(currentSnapshot, nextPersisted, nowMillis(), timeZone)
    }
}
