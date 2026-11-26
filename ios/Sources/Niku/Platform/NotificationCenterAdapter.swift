#if canImport(UserNotifications) && os(iOS)
import Foundation
@preconcurrency import UserNotifications

/// UNUserNotificationCenter-backed scheduling backend used by ReconciliationCoordinator.
private final class UNUserNotificationCenterSchedulingBackend: NotificationSchedulingBackend, @unchecked Sendable {
    private let center: UNUserNotificationCenter

    init(center: UNUserNotificationCenter) {
        self.center = center
    }

    func pendingNotificationIdentifiers() async -> [String] {
        await center.pendingNotificationRequests().map(\.identifier)
    }

    func removePendingNotifications(withIdentifiers identifiers: [String]) async {
        guard !identifiers.isEmpty else { return }
        center.removePendingNotificationRequests(withIdentifiers: identifiers)
    }

    func authorizationStatus() async -> NotificationAuthorizationState {
        let settings = await center.notificationSettings()
        switch settings.authorizationStatus {
        case .notDetermined: return .notDetermined
        case .denied: return .denied
        case .authorized: return .authorized
        case .provisional: return .provisional
        case .ephemeral: return .authorized
        @unknown default: return .unavailable
        }
    }

    func addNotification(_ request: PlannedNotificationRequest, hideSensitiveLockScreenDetails: Bool) async {
        let content = UNMutableNotificationContent()
        let visible = ReminderEngine.lockScreenContent(for: request, hideSensitive: hideSensitiveLockScreenDetails)
        content.title = visible.title
        content.body = visible.body
        content.sound = .default
        content.categoryIdentifier = request.categoryIdentifier
        content.threadIdentifier = request.threadIdentifier
        content.interruptionLevel = request.isImportant ? .timeSensitive : .active
        var userInfo: [String: String] = [
            "deepLink": request.deepLinkIdentifier
        ]
        if let taskId = request.taskIds.first, request.taskIds.count == 1 {
            userInfo["taskId"] = taskId
        }
        content.userInfo = userInfo

        let components = Calendar.current.dateComponents(
            [.year, .month, .day, .hour, .minute, .second],
            from: request.fireDate
        )
        let trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
        let unRequest = UNNotificationRequest(identifier: request.id, content: content, trigger: trigger)
        try? await center.add(unRequest)
    }

    func addAcademicUpdateNotification(_ update: AcademicUpdateNotificationRequest, hideSensitiveLockScreenDetails: Bool) async {
        let content = UNMutableNotificationContent()
        let visible = ReminderEngine.lockScreenContent(for: update, hideSensitive: hideSensitiveLockScreenDetails)
        content.title = visible.title
        content.body = visible.body
        content.sound = .default
        content.categoryIdentifier = update.categoryIdentifier
        content.threadIdentifier = update.threadIdentifier
        content.interruptionLevel = update.isImportant ? .timeSensitive : .active
        content.userInfo = [
            "deepLink": update.deepLinkIdentifier,
            "updateId": update.updateId
        ]

        let unRequest = UNNotificationRequest(identifier: update.id, content: content, trigger: nil)
        try? await center.add(unRequest)
    }

    func setBadgeCount(_ count: Int) async {
        try? await center.setBadgeCount(max(0, count))
    }
}

/// iOS UNUserNotificationCenter adapter implementing categories, actions, Lock Screen privacy, and delegate routing.
public final class UNUserNotificationCenterAdapter: NSObject, NotificationCenterClient, UNUserNotificationCenterDelegate, @unchecked Sendable {
    private let center: UNUserNotificationCenter
    private let coordinator: ReconciliationCoordinator
    private let onOpenDeepLink: @MainActor @Sendable (String) -> Void
    private let onSnoozeTask: @MainActor @Sendable (String, Int) -> Void

    public init(
        center: UNUserNotificationCenter = .current(),
        onOpenDeepLink: @escaping @MainActor @Sendable (String) -> Void,
        onSnoozeTask: @escaping @MainActor @Sendable (String, Int) -> Void
    ) {
        self.center = center
        self.coordinator = ReconciliationCoordinator(
            backend: UNUserNotificationCenterSchedulingBackend(center: center)
        )
        self.onOpenDeepLink = onOpenDeepLink
        self.onSnoozeTask = onSnoozeTask
        super.init()
        center.delegate = self
        registerCategories()
    }

    public func registerCategories() {
        let viewAction = UNNotificationAction(
            identifier: ReminderEngine.ActionID.viewActivity,
            title: "View activity",
            options: [.foreground]
        )
        let snooze15 = UNNotificationAction(
            identifier: ReminderEngine.ActionID.snooze15m,
            title: "Snooze 15m",
            options: []
        )
        let snooze30 = UNNotificationAction(
            identifier: ReminderEngine.ActionID.snooze30m,
            title: "Snooze 30m",
            options: []
        )
        let snooze1h = UNNotificationAction(
            identifier: ReminderEngine.ActionID.snooze1h,
            title: "Snooze 1h",
            options: []
        )
        let dismissAction = UNNotificationAction(
            identifier: ReminderEngine.ActionID.dismiss,
            title: "Dismiss",
            options: []
        )

        let deadlineCategory = UNNotificationCategory(
            identifier: ReminderEngine.CategoryID.deadline,
            actions: [viewAction, snooze15, snooze30, snooze1h, dismissAction],
            intentIdentifiers: [],
            options: []
        )
        let summaryCategory = UNNotificationCategory(
            identifier: ReminderEngine.CategoryID.summary,
            actions: [viewAction, dismissAction],
            intentIdentifiers: [],
            options: []
        )
        let groupedCategory = UNNotificationCategory(
            identifier: ReminderEngine.CategoryID.grouped,
            actions: [viewAction, dismissAction],
            intentIdentifiers: [],
            options: []
        )
        let classCategory = UNNotificationCategory(
            identifier: ReminderEngine.CategoryID.classSession,
            actions: [viewAction, dismissAction],
            intentIdentifiers: [],
            options: []
        )
        let updateCategory = UNNotificationCategory(
            identifier: ReminderEngine.CategoryID.academicUpdate,
            actions: [viewAction, dismissAction],
            intentIdentifiers: [],
            options: []
        )
        center.setNotificationCategories([deadlineCategory, summaryCategory, groupedCategory, classCategory, updateCategory])
    }

    public func authorizationStatus() async -> NotificationAuthorizationState {
        let settings = await center.notificationSettings()
        switch settings.authorizationStatus {
        case .notDetermined: return .notDetermined
        case .denied: return .denied
        case .authorized: return .authorized
        case .provisional: return .provisional
        case .ephemeral: return .authorized
        @unknown default: return .unavailable
        }
    }

    public func requestAuthorization() async -> Bool {
        do {
            return try await center.requestAuthorization(options: [.alert, .sound, .badge])
        } catch {
            return false
        }
    }

    public func cancelAllManagedNotifications() async {
        await coordinator.cancelAllManagedNotifications()
    }

    public func reconcile(
        requests: [PlannedNotificationRequest],
        hideSensitiveLockScreenDetails: Bool,
        badgeCount: Int
    ) async {
        await coordinator.reconcile(
            requests: requests,
            hideSensitiveLockScreenDetails: hideSensitiveLockScreenDetails,
            badgeCount: badgeCount
        )
    }

    public func deliverAcademicUpdates(
        _ updates: [AcademicUpdateNotificationRequest],
        hideSensitiveLockScreenDetails: Bool,
        badgeCount: Int
    ) async {
        await coordinator.deliverAcademicUpdates(
            updates,
            hideSensitiveLockScreenDetails: hideSensitiveLockScreenDetails,
            badgeCount: badgeCount
        )
    }

    // MARK: - UNUserNotificationCenterDelegate

    public func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions {
        [.banner, .list, .sound]
    }

    public func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse
    ) async {
        let userInfo = response.notification.request.content.userInfo
        let deepLink = userInfo["deepLink"] as? String
        let taskId = userInfo["taskId"] as? String

        switch response.actionIdentifier {
        case ReminderEngine.ActionID.snooze15m:
            if let taskId {
                await onSnoozeTask(taskId, 15)
            }
        case ReminderEngine.ActionID.snooze30m:
            if let taskId {
                await onSnoozeTask(taskId, 30)
            }
        case ReminderEngine.ActionID.snooze1h:
            if let taskId {
                await onSnoozeTask(taskId, 60)
            }
        case ReminderEngine.ActionID.dismiss:
            break
        case UNNotificationDefaultActionIdentifier, ReminderEngine.ActionID.viewActivity:
            if let deepLink {
                await onOpenDeepLink(deepLink)
            }
        default:
            break
        }
    }
}
#endif
