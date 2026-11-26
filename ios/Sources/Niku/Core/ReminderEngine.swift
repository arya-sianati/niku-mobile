import Foundation

public enum ScheduledNotificationKind: Equatable, Hashable, Sendable {
    case morningSummary(overdueCount: Int, dueTodayCount: Int, dueNext7DaysCount: Int)
    case deadlineReminder(taskId: String, activityType: ActivityType, offsetMinutes: Int?)
    case groupedDeadline(taskIds: [String], dueDate: Date)
    case snoozedReminder(snoozeId: String, taskId: String)
    case classReminder(sessionId: String, courseId: String)
}

public struct PlannedNotificationRequest: Identifiable, Equatable, Hashable, Sendable {
    public static let identifierPrefix = "niku-"

    public let id: String
    public let kind: ScheduledNotificationKind
    public let title: String
    public let body: String
    public let redactedTitle: String
    public let redactedBody: String
    public let fireDate: Date
    public let dueDate: Date?
    public let isImportant: Bool
    public let categoryIdentifier: String
    public let deepLinkIdentifier: String
    public let threadIdentifier: String
    public let courseId: String?
    public let taskIds: [String]
    public let adjustedForQuietHours: Bool

    public init(
        id: String,
        kind: ScheduledNotificationKind,
        title: String,
        body: String,
        redactedTitle: String,
        redactedBody: String,
        fireDate: Date,
        dueDate: Date?,
        isImportant: Bool,
        categoryIdentifier: String,
        deepLinkIdentifier: String,
        threadIdentifier: String,
        courseId: String?,
        taskIds: [String],
        adjustedForQuietHours: Bool = false
    ) {
        self.id = id
        self.kind = kind
        self.title = title
        self.body = body
        self.redactedTitle = redactedTitle
        self.redactedBody = redactedBody
        self.fireDate = fireDate
        self.dueDate = dueDate
        self.isImportant = isImportant
        self.categoryIdentifier = categoryIdentifier
        self.deepLinkIdentifier = deepLinkIdentifier
        self.threadIdentifier = threadIdentifier
        self.courseId = courseId
        self.taskIds = taskIds
        self.adjustedForQuietHours = adjustedForQuietHours
    }
}

public struct AcademicUpdateNotificationRequest: Identifiable, Equatable, Hashable, Sendable {
    public static let identifierPrefix = "niku-update-"

    public let id: String
    public let updateId: String
    public let title: String
    public let body: String
    public let redactedTitle: String
    public let redactedBody: String
    public let isImportant: Bool
    public let categoryIdentifier: String
    public let deepLinkIdentifier: String
    public let threadIdentifier: String
    public let courseId: String

    public init(
        id: String,
        updateId: String,
        title: String,
        body: String,
        redactedTitle: String,
        redactedBody: String,
        isImportant: Bool,
        categoryIdentifier: String,
        deepLinkIdentifier: String,
        threadIdentifier: String,
        courseId: String
    ) {
        self.id = id
        self.updateId = updateId
        self.title = title
        self.body = body
        self.redactedTitle = redactedTitle
        self.redactedBody = redactedBody
        self.isImportant = isImportant
        self.categoryIdentifier = categoryIdentifier
        self.deepLinkIdentifier = deepLinkIdentifier
        self.threadIdentifier = threadIdentifier
        self.courseId = courseId
    }
}

public struct ReminderReconciliationPlan: Equatable, Sendable {
    public let requests: [PlannedNotificationRequest]
    public let validSnoozes: [SnoozedReminderRecord]

    public init(requests: [PlannedNotificationRequest], validSnoozes: [SnoozedReminderRecord]) {
        self.requests = requests
        self.validSnoozes = validSnoozes
    }
}

public enum SnoozeValidationResult: Equatable, Sendable {
    case scheduled(SnoozedReminderRecord)
    case rejected(reason: String)
}

/// Platform-agnostic client interface for synchronizing planned local notifications with the OS.
public protocol NotificationCenterClient: Sendable {
    func reconcile(requests: [PlannedNotificationRequest], hideSensitiveLockScreenDetails: Bool, badgeCount: Int) async
    func deliverAcademicUpdates(_ updates: [AcademicUpdateNotificationRequest], hideSensitiveLockScreenDetails: Bool, badgeCount: Int) async
    func cancelAllManagedNotifications() async
    func authorizationStatus() async -> NotificationAuthorizationState
    func requestAuthorization() async -> Bool
}

/// Low-level async backend abstracted for deterministic unit testing of serialization and generation preemption.
public protocol NotificationSchedulingBackend: Sendable {
    func pendingNotificationIdentifiers() async -> [String]
    func removePendingNotifications(withIdentifiers identifiers: [String]) async
    func authorizationStatus() async -> NotificationAuthorizationState
    func addNotification(_ request: PlannedNotificationRequest, hideSensitiveLockScreenDetails: Bool) async
    func addAcademicUpdateNotification(_ update: AcademicUpdateNotificationRequest, hideSensitiveLockScreenDetails: Bool) async
    func setBadgeCount(_ count: Int) async
}

/// Serializes all notification reconciliation/cancellation/update-delivery operations and enforces latest-generation preemption.
public actor ReconciliationCoordinator {
    private let backend: any NotificationSchedulingBackend
    private var latestGeneration: UInt64 = 0
    private var cancelGeneration: UInt64 = 0
    private var tailTask: Task<Void, Never>?

    public init(backend: any NotificationSchedulingBackend) {
        self.backend = backend
    }

    public var currentGeneration: UInt64 {
        latestGeneration
    }

    public func reconcile(
        requests: [PlannedNotificationRequest],
        hideSensitiveLockScreenDetails: Bool,
        badgeCount: Int
    ) async {
        latestGeneration &+= 1
        let generation = latestGeneration
        let previous = tailTask
        let task = Task {
            _ = await previous?.value
            await self.performReconcile(
                generation: generation,
                requests: requests,
                hideSensitiveLockScreenDetails: hideSensitiveLockScreenDetails,
                badgeCount: badgeCount
            )
        }
        tailTask = task
        await task.value
    }

    public func cancelAllManagedNotifications() async {
        latestGeneration &+= 1
        cancelGeneration &+= 1
        let generation = latestGeneration
        let previous = tailTask
        let task = Task {
            _ = await previous?.value
            await self.performCancelAll(generation: generation)
        }
        tailTask = task
        await task.value
    }

    public func deliverAcademicUpdates(
        _ updates: [AcademicUpdateNotificationRequest],
        hideSensitiveLockScreenDetails: Bool,
        badgeCount: Int
    ) async {
        let capturedCancelGen = cancelGeneration
        let previous = tailTask
        let task = Task {
            _ = await previous?.value
            await self.performDeliverAcademicUpdates(
                cancelGen: capturedCancelGen,
                updates: updates,
                hideSensitiveLockScreenDetails: hideSensitiveLockScreenDetails,
                badgeCount: badgeCount
            )
        }
        tailTask = task
        await task.value
    }

    private func performReconcile(
        generation: UInt64,
        requests: [PlannedNotificationRequest],
        hideSensitiveLockScreenDetails: Bool,
        badgeCount: Int
    ) async {
        guard generation == latestGeneration else { return }

        let pendingIds = await backend.pendingNotificationIdentifiers()
        guard generation == latestGeneration else { return }

        let existingManagedIds = pendingIds.filter { $0.hasPrefix(PlannedNotificationRequest.identifierPrefix) }
        if !existingManagedIds.isEmpty {
            await backend.removePendingNotifications(withIdentifiers: existingManagedIds)
            guard generation == latestGeneration else { return }
        }

        let auth = await backend.authorizationStatus()
        guard generation == latestGeneration else { return }

        if auth == .authorized || auth == .provisional {
            for item in requests {
                guard generation == latestGeneration else { return }
                await backend.addNotification(item, hideSensitiveLockScreenDetails: hideSensitiveLockScreenDetails)
                guard generation == latestGeneration else { return }
            }
        }

        guard generation == latestGeneration else { return }
        await backend.setBadgeCount(max(0, badgeCount))
    }

    private func performCancelAll(generation: UInt64) async {
        guard generation == latestGeneration else { return }

        let pendingIds = await backend.pendingNotificationIdentifiers()
        guard generation == latestGeneration else { return }

        let managedIds = pendingIds.filter { $0.hasPrefix(PlannedNotificationRequest.identifierPrefix) }
        if !managedIds.isEmpty {
            await backend.removePendingNotifications(withIdentifiers: managedIds)
            guard generation == latestGeneration else { return }
        }

        await backend.setBadgeCount(0)
    }

    private func performDeliverAcademicUpdates(
        cancelGen: UInt64,
        updates: [AcademicUpdateNotificationRequest],
        hideSensitiveLockScreenDetails: Bool,
        badgeCount: Int
    ) async {
        guard cancelGen == cancelGeneration else { return }

        let auth = await backend.authorizationStatus()
        guard cancelGen == cancelGeneration else { return }

        if auth == .authorized || auth == .provisional {
            for update in updates {
                guard cancelGen == cancelGeneration else { return }
                await backend.addAcademicUpdateNotification(
                    update,
                    hideSensitiveLockScreenDetails: hideSensitiveLockScreenDetails
                )
                guard cancelGen == cancelGeneration else { return }
            }
        }

        guard cancelGen == cancelGeneration else { return }
        await backend.setBadgeCount(max(0, badgeCount))
    }
}

public enum NotificationAuthorizationState: String, Equatable, Sendable {
    case notDetermined
    case denied
    case authorized
    case provisional
    case unavailable

    public var displayName: String {
        switch self {
        case .notDetermined: return "Not Requested"
        case .denied: return "Denied in System Settings"
        case .authorized: return "Allowed"
        case .provisional: return "Provisional"
        case .unavailable: return "Unavailable"
        }
    }
}

/// Pure Foundation reminder planner & reconciliation engine (Linux-testable, zero UIKit/UserNotifications imports).
public enum ReminderEngine {
    public static let maxPendingRequests = 60
    public static let dailySummaryHorizonDays = 14

    public enum CategoryID {
        public static let deadline = "NIKU_DEADLINE_REMINDER"
        public static let summary = "NIKU_MORNING_SUMMARY"
        public static let grouped = "NIKU_GROUPED_DEADLINE"
        public static let classSession = "NIKU_CLASS_REMINDER"
        public static let academicUpdate = "NIKU_ACADEMIC_UPDATE"
    }

    public enum ActionID {
        public static let viewActivity = "VIEW_ACTIVITY"
        public static let snooze15m = "SNOOZE_15M"
        public static let snooze30m = "SNOOZE_30M"
        public static let snooze1h = "SNOOZE_1H"
        public static let dismiss = "DISMISS_REMINDER"
    }

    public static func effectiveCalendar(calendar: Calendar, timeZone: TimeZone? = nil) -> Calendar {
        var cal = calendar
        if let timeZone {
            cal.timeZone = timeZone
        }
        return cal
    }

    public static func isInQuietHours(
        _ date: Date,
        settings: NotificationSettings,
        calendar: Calendar
    ) -> Bool {
        ReminderScheduler.isInQuietHours(date, settings: settings, calendar: calendar)
    }

    /// Shifts `date` earlier to `quietWindowStart - 5 minutes` of the quiet window containing `date`.
    public static func shiftEarlierOutOfQuietHours(
        _ date: Date,
        settings: NotificationSettings,
        calendar: Calendar
    ) -> Date? {
        guard settings.quietHoursEnabled, isInQuietHours(date, settings: settings, calendar: calendar) else {
            return date
        }
        let minuteOfDay = calendar.component(.hour, from: date) * 60 + calendar.component(.minute, from: date)
        let startMin = settings.quietHoursStartHour * 60 + settings.quietHoursStartMinute
        let endMin = settings.quietHoursEndHour * 60 + settings.quietHoursEndMinute
        guard startMin != endMin else { return nil }

        let dayStart = calendar.startOfDay(for: date)
        let quietStartDate: Date?
        if startMin < endMin {
            // Same-day window (e.g. 13:00-15:00)
            quietStartDate = calendar.date(
                bySettingHour: settings.quietHoursStartHour,
                minute: settings.quietHoursStartMinute,
                second: 0,
                of: dayStart
            )
        } else if minuteOfDay >= startMin {
            // Overnight window, evening side (e.g. 22:30 -> today 22:00)
            quietStartDate = calendar.date(
                bySettingHour: settings.quietHoursStartHour,
                minute: settings.quietHoursStartMinute,
                second: 0,
                of: dayStart
            )
        } else {
            // Overnight window, post-midnight side (e.g. 03:30 -> yesterday 22:00)
            let yesterday = calendar.date(byAdding: .day, value: -1, to: dayStart) ?? dayStart
            quietStartDate = calendar.date(
                bySettingHour: settings.quietHoursStartHour,
                minute: settings.quietHoursStartMinute,
                second: 0,
                of: yesterday
            )
        }

        guard let start = quietStartDate else { return nil }
        let shifted = start.addingTimeInterval(-5 * 60)
        guard !isInQuietHours(shifted, settings: settings, calendar: calendar) else {
            return nil
        }
        return shifted
    }

    /// Formats an offset in minutes into a concise human label (e.g. `10080` -> `"7d"`, `1440` -> `"24h"`, `120` -> `"2h"`, `45` -> `"45m"`).
    public static func formatOffsetLabel(_ minutes: Int) -> String {
        if minutes >= 1440 && minutes % 1440 == 0 {
            return "\(minutes / 1440)d"
        }
        if minutes >= 60 && minutes % 60 == 0 {
            return "\(minutes / 60)h"
        }
        return "\(minutes)m"
    }

    /// Plans all deterministic notifications and returns revalidated snoozes for persisted-state pruning.
    public static func planAndRevalidate(
        tasks: [PlannerTaskItem],
        classSessions: [ClassSession] = [],
        coursesById: [String: Course] = [:],
        persistedState: NikuPersistedState,
        now: Date,
        calendar: Calendar,
        timeZone: TimeZone? = nil
    ) -> ReminderReconciliationPlan {
        let cal = effectiveCalendar(calendar: calendar, timeZone: timeZone)
        let settings = persistedState.notificationSettings
        let validSnoozes = revalidateSnoozes(
            persistedState.snoozedReminders,
            tasks: tasks,
            persistedState: persistedState,
            now: now,
            calendar: cal
        )
        guard settings.masterEnabled else {
            return ReminderReconciliationPlan(requests: [], validSnoozes: validSnoozes)
        }

        var primaryRequests: [PlannedNotificationRequest] = []

        // 1. Morning Academic Summary (bounded 14-day horizon)
        if settings.morningSummaryEnabled {
            let summaryRequests = planMorningSummaries(
                tasks: tasks,
                persistedState: persistedState,
                now: now,
                calendar: cal,
                horizonDays: dailySummaryHorizonDays
            )
            primaryRequests.append(contentsOf: summaryRequests)
        }

        // 2. Academic & Personal Deadline Reminders (with optional grouping)
        if settings.deadlineRemindersEnabled {
            let deadlineRequests = planDeadlineReminders(
                tasks: tasks,
                persistedState: persistedState,
                now: now,
                calendar: cal
            )
            primaryRequests.append(contentsOf: deadlineRequests)
        }

        // 3. Revalidated Snoozed Reminders
        let tasksById = Dictionary(uniqueKeysWithValues: tasks.map { ($0.id, $0) })
        for snooze in validSnoozes {
            guard let task = tasksById[snooze.taskId] else { continue }
            let prefix = task.courseCode.isEmpty ? "Personal" : task.courseCode
            primaryRequests.append(
                PlannedNotificationRequest(
                    id: "\(PlannedNotificationRequest.identifierPrefix)snooze-\(snooze.id)",
                    kind: .snoozedReminder(snoozeId: snooze.id, taskId: task.id),
                    title: "Snoozed Reminder: \(task.title)",
                    body: "\(prefix) • Due \(formatShortDateTime(task.dueDate, calendar: cal))",
                    redactedTitle: "Snoozed Niku Reminder",
                    redactedBody: "You have an upcoming activity reminder.",
                    fireDate: snooze.fireAt,
                    dueDate: task.dueDate,
                    isImportant: task.type == .exam || task.type == .project,
                    categoryIdentifier: CategoryID.deadline,
                    deepLinkIdentifier: taskDeepLink(for: task),
                    threadIdentifier: "task-\(task.id)",
                    courseId: task.courseId,
                    taskIds: [task.id]
                )
            )
        }

        // 4. Optional Class Reminders (secondary priority so class reminders never starve deadlines or summaries)
        var classRequests: [PlannedNotificationRequest] = []
        if settings.classRemindersEnabled && settings.classReminderOffsetMinutes > 0 {
            let offsetSeconds = TimeInterval(settings.classReminderOffsetMinutes * 60)
            for session in classSessions {
                if let coursePref = persistedState.courseNotificationPreferences[session.courseId],
                   coursePref.isMuted {
                    continue
                }
                let rawFire = session.startTime.addingTimeInterval(-offsetSeconds)
                guard rawFire < session.startTime else { continue }
                var fireDate = rawFire
                var adjusted = false
                if settings.quietHoursEnabled && isInQuietHours(fireDate, settings: settings, calendar: cal) {
                    guard let shifted = shiftEarlierOutOfQuietHours(fireDate, settings: settings, calendar: cal),
                          shifted > now,
                          shifted < session.startTime else {
                        continue
                    }
                    fireDate = shifted
                    adjusted = true
                }
                guard fireDate > now else { continue }
                let courseCode = coursesById[session.courseId]?.code ?? session.courseId.uppercased()
                classRequests.append(
                    PlannedNotificationRequest(
                        id: "\(PlannedNotificationRequest.identifierPrefix)class-\(session.id)",
                        kind: .classReminder(sessionId: session.id, courseId: session.courseId),
                        title: "\(courseCode) starts in \(settings.classReminderOffsetMinutes)m",
                        body: "\(session.courseTitle) • \(session.location)",
                        redactedTitle: "Upcoming Class",
                        redactedBody: "You have a scheduled class starting soon.",
                        fireDate: fireDate,
                        dueDate: session.startTime,
                        isImportant: false,
                        categoryIdentifier: CategoryID.classSession,
                        deepLinkIdentifier: "course:\(session.courseId)",
                        threadIdentifier: "course-\(session.courseId)",
                        courseId: session.courseId,
                        taskIds: [],
                        adjustedForQuietHours: adjusted
                    )
                )
            }
        }

        let sortByFireDate: (PlannedNotificationRequest, PlannedNotificationRequest) -> Bool = { lhs, rhs in
            if lhs.fireDate != rhs.fireDate {
                return lhs.fireDate < rhs.fireDate
            }
            return lhs.id < rhs.id
        }

        primaryRequests.sort(by: sortByFireDate)
        var combined: [PlannedNotificationRequest]
        if primaryRequests.count >= maxPendingRequests {
            combined = Array(primaryRequests.prefix(maxPendingRequests))
        } else {
            classRequests.sort(by: sortByFireDate)
            let remaining = maxPendingRequests - primaryRequests.count
            combined = primaryRequests + Array(classRequests.prefix(remaining))
            combined.sort(by: sortByFireDate)
        }

        return ReminderReconciliationPlan(requests: combined, validSnoozes: validSnoozes)
    }

    /// Plans all deterministic notifications for the current snapshot, persisted state, clock, and calendar/timezone.
    public static func planNotifications(
        tasks: [PlannerTaskItem],
        classSessions: [ClassSession] = [],
        coursesById: [String: Course] = [:],
        persistedState: NikuPersistedState,
        now: Date,
        calendar: Calendar,
        timeZone: TimeZone? = nil
    ) -> [PlannedNotificationRequest] {
        planAndRevalidate(
            tasks: tasks,
            classSessions: classSessions,
            coursesById: coursesById,
            persistedState: persistedState,
            now: now,
            calendar: calendar,
            timeZone: timeZone
        ).requests
    }

    /// Revalidates persisted snoozes against current tasks, deadlines, mute preferences, quiet hours, and settings.
    public static func revalidateSnoozes(
        _ snoozes: [SnoozedReminderRecord],
        tasks: [PlannerTaskItem],
        persistedState: NikuPersistedState,
        now: Date,
        calendar: Calendar,
        timeZone: TimeZone? = nil
    ) -> [SnoozedReminderRecord] {
        let cal = effectiveCalendar(calendar: calendar, timeZone: timeZone)
        let settings = persistedState.notificationSettings
        guard settings.masterEnabled, settings.deadlineRemindersEnabled else {
            return []
        }
        let tasksById = Dictionary(uniqueKeysWithValues: tasks.map { ($0.id, $0) })
        return snoozes.filter { snooze in
            guard snooze.fireAt > now,
                  let task = tasksById[snooze.taskId],
                  !task.isCompletedForPlanner,
                  snooze.fireAt < task.dueDate,
                  !isTaskMuted(task: task, persistedState: persistedState) else {
                return false
            }
            if settings.quietHoursEnabled && isInQuietHours(snooze.fireAt, settings: settings, calendar: cal) {
                return false
            }
            return true
        }
    }

    private static func planMorningSummaries(
        tasks: [PlannerTaskItem],
        persistedState: NikuPersistedState,
        now: Date,
        calendar: Calendar,
        horizonDays: Int
    ) -> [PlannedNotificationRequest] {
        let settings = persistedState.notificationSettings
        let todayStart = calendar.startOfDay(for: now)
        guard let todayTarget = calendar.date(
            bySettingHour: settings.morningSummaryHour,
            minute: settings.morningSummaryMinute,
            second: 0,
            of: todayStart
        ) else {
            return []
        }
        let startOffset = todayTarget > now ? 0 : 1
        var results: [PlannedNotificationRequest] = []

        for offset in startOffset..<(startOffset + horizonDays) {
            guard let dayStart = calendar.date(byAdding: .day, value: offset, to: todayStart),
                  let fireDate = calendar.date(
                      bySettingHour: settings.morningSummaryHour,
                      minute: settings.morningSummaryMinute,
                      second: 0,
                      of: dayStart
                  ),
                  fireDate > now else {
                continue
            }

            let summaryDayStart = calendar.startOfDay(for: fireDate)
            guard let summaryDayEnd = calendar.date(byAdding: .day, value: 1, to: summaryDayStart),
                  let sevenDayCutoff = calendar.date(byAdding: .day, value: 8, to: summaryDayStart) else {
                continue
            }

            var overdueCount = 0
            var dueTodayCount = 0
            var dueNext7DaysCount = 0

            for task in tasks {
                guard !task.isCompletedForPlanner else { continue }
                guard !isTaskMuted(task: task, persistedState: persistedState) else { continue }

                if task.dueDate < fireDate {
                    overdueCount += 1
                } else if task.dueDate >= summaryDayStart && task.dueDate < summaryDayEnd {
                    dueTodayCount += 1
                } else if task.dueDate >= summaryDayEnd && task.dueDate < sevenDayCutoff {
                    dueNext7DaysCount += 1
                }
            }

            let totalCount = overdueCount + dueTodayCount + dueNext7DaysCount
            guard totalCount > 0 else { continue }

            var parts: [String] = []
            if overdueCount > 0 {
                parts.append("\(overdueCount) overdue")
            }
            if dueTodayCount > 0 {
                parts.append("\(dueTodayCount) due today")
            }
            if dueNext7DaysCount > 0 {
                parts.append("\(dueNext7DaysCount) due this week")
            }
            let body = parts.joined(separator: " • ")

            let dayKey = Int(summaryDayStart.timeIntervalSince1970)
            results.append(
                PlannedNotificationRequest(
                    id: "\(PlannedNotificationRequest.identifierPrefix)summary-\(dayKey)",
                    kind: .morningSummary(
                        overdueCount: overdueCount,
                        dueTodayCount: dueTodayCount,
                        dueNext7DaysCount: dueNext7DaysCount
                    ),
                    title: "Morning Academic Summary",
                    body: body,
                    redactedTitle: "Morning Academic Summary",
                    redactedBody: "\(totalCount) unfinished \(totalCount == 1 ? "activity" : "activities") need attention.",
                    fireDate: fireDate,
                    dueDate: nil,
                    isImportant: overdueCount > 0 || dueTodayCount > 0,
                    categoryIdentifier: CategoryID.summary,
                    deepLinkIdentifier: "niku://planner",
                    threadIdentifier: "morning-summary",
                    courseId: nil,
                    taskIds: []
                )
            )
        }
        return results
    }

    private struct CandidateDeadlineReminder {
        let task: PlannerTaskItem
        let offsetMinutes: Int?
        let fireDate: Date
        let adjustedForQuietHours: Bool
    }

    private static func planDeadlineReminders(
        tasks: [PlannerTaskItem],
        persistedState: NikuPersistedState,
        now: Date,
        calendar: Calendar
    ) -> [PlannedNotificationRequest] {
        let settings = persistedState.notificationSettings
        var candidates: [CandidateDeadlineReminder] = []

        for task in tasks {
            // Suppress completed/submitted tasks and overdue tasks (overdue only in morning summary)
            guard !task.isCompletedForPlanner else { continue }
            guard task.dueDate > now else { continue }
            guard !isTaskMuted(task: task, persistedState: persistedState) else { continue }

            let override = persistedState.taskReminderOverrides[task.id]
            var rawDates: [(Date, Int?)] = []

            if let exactDate = override?.exactReminderAt {
                rawDates.append((exactDate, nil))
            } else {
                let offsets = override?.customOffsetsMinutes ?? settings.offsets(for: task.type)
                for offset in offsets where offset > 0 {
                    let fire = task.dueDate.addingTimeInterval(-TimeInterval(offset * 60))
                    rawDates.append((fire, offset))
                }
            }

            var seenFireDates: Set<TimeInterval> = []
            for (rawFire, offsetMinutes) in rawDates {
                guard rawFire < task.dueDate else { continue }
                var fireDate = rawFire
                var adjusted = false

                if settings.quietHoursEnabled && isInQuietHours(fireDate, settings: settings, calendar: calendar) {
                    guard let shifted = shiftEarlierOutOfQuietHours(fireDate, settings: settings, calendar: calendar),
                          shifted > now,
                          shifted < task.dueDate else {
                        continue
                    }
                    fireDate = shifted
                    adjusted = true
                }

                // Final strict invariants: fireDate > now && fireDate < dueDate
                guard fireDate > now && fireDate < task.dueDate else { continue }
                let epochKey = fireDate.timeIntervalSince1970.rounded()
                guard seenFireDates.insert(epochKey).inserted else { continue }

                candidates.append(
                    CandidateDeadlineReminder(
                        task: task,
                        offsetMinutes: offsetMinutes,
                        fireDate: fireDate,
                        adjustedForQuietHours: adjusted
                    )
                )
            }
        }

        if !settings.groupSimultaneousReminders {
            return candidates.map { buildSingleDeadlineRequest($0, calendar: calendar) }
        }

        struct GroupKey: Hashable {
            let dueEpoch: Int64
            let fireEpoch: Int64
        }

        let grouped = Dictionary(grouping: candidates) { candidate in
            GroupKey(
                dueEpoch: Int64(candidate.task.dueDate.timeIntervalSince1970.rounded()),
                fireEpoch: Int64(candidate.fireDate.timeIntervalSince1970.rounded())
            )
        }

        var results: [PlannedNotificationRequest] = []
        for (key, items) in grouped {
            if items.count == 1, let single = items.first {
                results.append(buildSingleDeadlineRequest(single, calendar: calendar))
            } else if items.count >= 2 {
                let sortedItems = items.sorted { $0.task.id < $1.task.id }
                let first = sortedItems[0]
                let dueDate = first.task.dueDate
                let fireDate = first.fireDate
                let taskIds = sortedItems.map(\.task.id)
                let count = sortedItems.count
                let hour = calendar.component(.hour, from: dueDate)
                let title = hour >= 17 ? "\(count) activities due tonight" : "\(count) activities due soon"

                let previewNames = sortedItems.prefix(2).map { item -> String in
                    let prefix = item.task.courseCode.isEmpty ? "Personal" : item.task.courseCode
                    return "\(prefix) \(item.task.title)"
                }
                let extra = count > 2 ? " +\(count - 2) more" : ""
                let body = previewNames.joined(separator: ", ") + extra
                let isImportant = sortedItems.contains { $0.task.type == .exam || $0.task.type == .project }
                let adjusted = sortedItems.contains(where: \.adjustedForQuietHours)

                results.append(
                    PlannedNotificationRequest(
                        id: "\(PlannedNotificationRequest.identifierPrefix)group-\(key.dueEpoch)-\(key.fireEpoch)",
                        kind: .groupedDeadline(taskIds: taskIds, dueDate: dueDate),
                        title: title,
                        body: body,
                        redactedTitle: "\(count) Upcoming Activities",
                        redactedBody: "Open Niku Planner to review upcoming deadlines.",
                        fireDate: fireDate,
                        dueDate: dueDate,
                        isImportant: isImportant,
                        categoryIdentifier: CategoryID.grouped,
                        deepLinkIdentifier: "niku://planner",
                        threadIdentifier: "group-\(key.dueEpoch)",
                        courseId: nil,
                        taskIds: taskIds,
                        adjustedForQuietHours: adjusted
                    )
                )
            }
        }
        return results
    }

    private static func buildSingleDeadlineRequest(
        _ candidate: CandidateDeadlineReminder,
        calendar: Calendar
    ) -> PlannedNotificationRequest {
        let task = candidate.task
        let prefix = task.courseCode.isEmpty ? "Personal" : task.courseCode
        let offsetNote = candidate.offsetMinutes.map { "in \(formatOffsetLabel($0))" } ?? "soon"
        let isImportant = task.type == .exam || task.type == .project
        let idSuffix = candidate.offsetMinutes.map { "\($0)m" } ?? "exact-\(Int64(candidate.fireDate.timeIntervalSince1970))"

        return PlannedNotificationRequest(
            id: "\(PlannedNotificationRequest.identifierPrefix)deadline-\(task.id)-\(idSuffix)",
            kind: .deadlineReminder(taskId: task.id, activityType: task.type, offsetMinutes: candidate.offsetMinutes),
            title: isImportant ? "Important \(task.type.displayName): \(task.title)" : "\(prefix) • \(task.title)",
            body: "Due \(formatShortDateTime(task.dueDate, calendar: calendar)) (reminder \(offsetNote))",
            redactedTitle: "Upcoming Niku Deadline",
            redactedBody: "You have an upcoming activity deadline.",
            fireDate: candidate.fireDate,
            dueDate: task.dueDate,
            isImportant: isImportant,
            categoryIdentifier: CategoryID.deadline,
            deepLinkIdentifier: taskDeepLink(for: task),
            threadIdentifier: "task-\(task.id)",
            courseId: task.courseId,
            taskIds: [task.id],
            adjustedForQuietHours: candidate.adjustedForQuietHours
        )
    }

    public static func validateAndCreateSnooze(
        task: PlannerTaskItem,
        durationMinutes: Int,
        now: Date,
        settings: NotificationSettings,
        calendar: Calendar
    ) -> SnoozeValidationResult {
        guard durationMinutes > 0 else {
            return .rejected(reason: "Snooze duration must be positive.")
        }
        guard !task.isCompletedForPlanner else {
            return .rejected(reason: "Completed tasks cannot be snoozed.")
        }
        let snoozeFireAt = now.addingTimeInterval(TimeInterval(durationMinutes * 60))
        guard snoozeFireAt < task.dueDate else {
            return .rejected(reason: "Snooze time would fall at or after the deadline.")
        }
        if settings.quietHoursEnabled && isInQuietHours(snoozeFireAt, settings: settings, calendar: calendar) {
            return .rejected(reason: "Snooze time would fall during quiet hours.")
        }
        return .scheduled(
            SnoozedReminderRecord(
                taskId: task.id,
                fireAt: snoozeFireAt,
                dueAt: task.dueDate
            )
        )
    }

    public static func filteredAcademicUpdates(
        notifications: [NotificationItem],
        settings: NotificationSettings,
        coursePrefs: [String: CourseNotificationPreference]
    ) -> [NotificationItem] {
        guard settings.masterEnabled else { return [] }
        return notifications.filter { item in
            if let pref = coursePrefs[item.courseId], pref.isMuted || !pref.updatesEnabled {
                return false
            }
            if settings.importanceFilter == .importantOnly && !item.isImportant {
                return false
            }
            switch item.category {
            case .grade:
                return settings.updatesGradesEnabled
            case .announcement:
                return settings.updatesAnnouncementsEnabled
            case .content:
                return settings.updatesContentEnabled
            case .deadline, .discussion, .quiz:
                return true
            }
        }
    }

    public static func planAcademicUpdateDeliveries(
        notifications: [NotificationItem],
        deliveredUpdateIds: Set<String>,
        persistedState: NikuPersistedState,
        now: Date,
        calendar: Calendar,
        timeZone: TimeZone? = nil
    ) -> (requests: [AcademicUpdateNotificationRequest], newlySeenIds: Set<String>) {
        let unseen = notifications.filter { !deliveredUpdateIds.contains($0.id) }
        guard !unseen.isEmpty else { return ([], []) }

        let newlySeenIds = Set(unseen.map(\.id))
        let cal = effectiveCalendar(calendar: calendar, timeZone: timeZone)
        let settings = persistedState.notificationSettings

        guard settings.masterEnabled else {
            return ([], newlySeenIds)
        }
        if settings.quietHoursEnabled && isInQuietHours(now, settings: settings, calendar: cal) {
            return ([], newlySeenIds)
        }

        let eligible = filteredAcademicUpdates(
            notifications: unseen,
            settings: settings,
            coursePrefs: persistedState.courseNotificationPreferences
        ).sorted { lhs, rhs in
            if lhs.timestamp != rhs.timestamp {
                return lhs.timestamp < rhs.timestamp
            }
            return lhs.id < rhs.id
        }

        let requests = eligible.map { item in
            AcademicUpdateNotificationRequest(
                id: "\(AcademicUpdateNotificationRequest.identifierPrefix)\(item.id)",
                updateId: item.id,
                title: item.title,
                body: item.message,
                redactedTitle: "New Academic Update",
                redactedBody: "Open Niku Updates to view details.",
                isImportant: item.isImportant,
                categoryIdentifier: CategoryID.academicUpdate,
                deepLinkIdentifier: updateDeepLink(for: item.target),
                threadIdentifier: "update-\(item.courseId)",
                courseId: item.courseId
            )
        }
        return (requests, newlySeenIds)
    }

    public static func lockScreenContent(
        for request: PlannedNotificationRequest,
        hideSensitive: Bool
    ) -> (title: String, body: String) {
        hideSensitive ? (request.redactedTitle, request.redactedBody) : (request.title, request.body)
    }

    public static func lockScreenContent(
        for update: AcademicUpdateNotificationRequest,
        hideSensitive: Bool
    ) -> (title: String, body: String) {
        hideSensitive ? (update.redactedTitle, update.redactedBody) : (update.title, update.body)
    }

    private static func updateDeepLink(for target: NotificationTarget) -> String {
        switch target {
        case .courseOverview(let courseId), .courseGrades(let courseId, _), .announcement(let courseId, _):
            return "course:\(courseId)"
        case .activity(_, let activityId):
            return "activity:\(activityId)"
        case .discussion(let courseId, let topicId, _):
            return "discussion:\(courseId):\(topicId)"
        case .contentItem(let courseId, let contentItemId):
            return "content:\(courseId):\(contentItemId)"
        }
    }

    private static func isTaskMuted(task: PlannerTaskItem, persistedState: NikuPersistedState) -> Bool {
        if persistedState.taskReminderOverrides[task.id]?.isMuted == true {
            return true
        }
        if let courseId = task.courseId,
           let coursePref = persistedState.courseNotificationPreferences[courseId],
           coursePref.isMuted || !coursePref.deadlinesEnabled {
            return true
        }
        return false
    }

    private static func taskDeepLink(for task: PlannerTaskItem) -> String {
        task.isPersonal ? "personal:\(task.id)" : "task:\(task.id)"
    }

    private static func formatShortDateTime(_ date: Date, calendar: Calendar) -> String {
        let formatter = DateFormatter()
        formatter.calendar = calendar
        formatter.timeZone = calendar.timeZone
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "MMM d, h:mm a"
        return formatter.string(from: date)
    }
}
