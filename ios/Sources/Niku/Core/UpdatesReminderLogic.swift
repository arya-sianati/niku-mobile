import Foundation

public struct NotificationGroup: Identifiable, Equatable, Sendable {
    public var id: String { contentKey }
    public let contentKey: String
    public let courseId: String
    public let latestItem: NotificationItem
    public let items: [NotificationItem]
    public let isUnread: Bool
    public let unreadCount: Int

    public var totalCount: Int { items.count }

    public init(
        contentKey: String,
        courseId: String,
        latestItem: NotificationItem,
        items: [NotificationItem],
        isUnread: Bool,
        unreadCount: Int
    ) {
        self.contentKey = contentKey
        self.courseId = courseId
        self.latestItem = latestItem
        self.items = items
        self.isUnread = isUnread
        self.unreadCount = unreadCount
    }
}

public enum NotificationGroupingLogic {
    /// Groups duplicate notifications sharing the same `contentKey`, ordered newest first.
    public static func groupedNotifications(
        notifications: [NotificationItem],
        readNotificationIds: Set<String>,
        filter: UpdatesFilter,
        importanceFilter: NotificationImportanceFilter = .all
    ) -> [NotificationGroup] {
        let importanceScoped = importanceFilter == .importantOnly
            ? notifications.filter(\.isImportant)
            : notifications

        let byKey = Dictionary(grouping: importanceScoped, by: \.contentKey)

        var groups: [NotificationGroup] = byKey.compactMap { key, items in
            let sortedItems = items.sorted { lhs, rhs in
                if lhs.timestamp != rhs.timestamp {
                    return lhs.timestamp > rhs.timestamp
                }
                return lhs.id < rhs.id
            }
            guard let latest = sortedItems.first else { return nil }
            let unreadItems = sortedItems.filter { !readNotificationIds.contains($0.id) }
            return NotificationGroup(
                contentKey: key,
                courseId: latest.courseId,
                latestItem: latest,
                items: sortedItems,
                isUnread: !unreadItems.isEmpty,
                unreadCount: unreadItems.count
            )
        }

        if filter == .unread {
            groups = groups.filter(\.isUnread)
        }

        return groups.sorted { lhs, rhs in
            if lhs.latestItem.timestamp != rhs.latestItem.timestamp {
                return lhs.latestItem.timestamp > rhs.latestItem.timestamp
            }
            return lhs.contentKey < rhs.contentKey
        }
    }

    public static func unreadCount(
        notifications: [NotificationItem],
        readNotificationIds: Set<String>,
        importanceFilter: NotificationImportanceFilter = .all
    ) -> Int {
        let scoped = importanceFilter == .importantOnly
            ? notifications.filter(\.isImportant)
            : notifications
        return scoped.filter { !readNotificationIds.contains($0.id) }.count
    }
}

public enum ReminderStatus: Equatable, Sendable {
    case scheduled(fireDate: Date, adjustedForQuietHours: Bool, note: String)
    case skippedPastDeadline(reason: String)
    case suppressed(reason: String)

    public var scheduledDate: Date? {
        if case .scheduled(let date, _, _) = self {
            return date
        }
        return nil
    }
}

public struct ScheduledReminderPreview: Identifiable, Equatable, Sendable {
    public var id: String { task.id }
    public let task: PlannerTaskItem
    public let status: ReminderStatus

    public init(task: PlannerTaskItem, status: ReminderStatus) {
        self.task = task
        self.status = status
    }
}

public enum ReminderScheduler {
    /// Checks whether `date` falls inside configured quiet hours (supports midnight wraparound e.g. 22:00–07:00).
    public static func isInQuietHours(
        _ date: Date,
        settings: NotificationSettings,
        calendar: Calendar = .current
    ) -> Bool {
        guard settings.quietHoursEnabled else { return false }
        let minuteOfDay = calendar.component(.hour, from: date) * 60 + calendar.component(.minute, from: date)
        let start = settings.quietHoursStartHour * 60 + settings.quietHoursStartMinute
        let end = settings.quietHoursEndHour * 60 + settings.quietHoursEndMinute

        if start == end {
            return false
        } else if start < end {
            return minuteOfDay >= start && minuteOfDay < end
        } else {
            return minuteOfDay >= start || minuteOfDay < end
        }
    }

    /// Computes a deadline reminder trigger strictly BEFORE `task.dueDate` and outside quiet hours.
    public static func scheduleReminder(
        for task: PlannerTaskItem,
        now: Date,
        settings: NotificationSettings,
        calendar: Calendar = .current
    ) -> ReminderStatus {
        if task.isCompletedForPlanner {
            return .suppressed(reason: "Task already completed.")
        }
        if !settings.masterEnabled {
            return .suppressed(reason: "Notifications are turned off.")
        }
        if !settings.deadlineRemindersEnabled {
            return .suppressed(reason: "Deadline reminders are turned off.")
        }
        // Invariant 1: NEVER schedule after (or at) the deadline.
        if task.dueDate <= now {
            return .skippedPastDeadline(reason: "Past deadline — reminders are never scheduled after a deadline.")
        }

        let dueDay = calendar.startOfDay(for: task.dueDate)
        let dayBeforeDue = calendar.date(byAdding: .day, value: -1, to: dueDay) ?? dueDay

        let preferredOnDueDay = calendar.date(
            bySettingHour: settings.preferredReminderHour,
            minute: settings.preferredReminderMinute,
            second: 0,
            of: dueDay
        )
        let preferredOnDayBefore = calendar.date(
            bySettingHour: settings.preferredReminderHour,
            minute: settings.preferredReminderMinute,
            second: 0,
            of: dayBeforeDue
        )
        let twoHoursBeforeDue = task.dueDate.addingTimeInterval(-2 * 3600)
        let thirtyMinFromNow = now.addingTimeInterval(30 * 60)

        var candidates: [(Date, String)] = []
        if let onDue = preferredOnDueDay {
            candidates.append((onDue, "Scheduled for your preferred reminder time on the due date."))
        }
        if let dayBefore = preferredOnDayBefore {
            candidates.append((dayBefore, "Scheduled for your preferred reminder time the day before."))
        }
        candidates.append((twoHoursBeforeDue, "Scheduled 2 hours before the deadline."))
        if thirtyMinFromNow < task.dueDate {
            candidates.append((thirtyMinFromNow, "Scheduled 30 minutes from now before the deadline."))
        } else {
            let midpoint = now.addingTimeInterval(task.dueDate.timeIntervalSince(now) * 0.5)
            if midpoint > now && midpoint < task.dueDate {
                candidates.append((midpoint, "Scheduled ahead of the upcoming deadline."))
            }
        }

        // First candidate that is strictly >= now and < deadline
        guard let initial = candidates.first(where: { $0.0 >= now && $0.0 < task.dueDate }) else {
            return .skippedPastDeadline(reason: "Deadline is too close to schedule safely before due time.")
        }

        var fireDate = initial.0
        var adjusted = false
        var note = initial.1

        if settings.quietHoursEnabled && isInQuietHours(fireDate, settings: settings, calendar: calendar) {
            if let beforeQuiet = nearestMomentBeforeQuietHours(for: fireDate, settings: settings, calendar: calendar),
               beforeQuiet >= now,
               beforeQuiet < task.dueDate,
               !isInQuietHours(beforeQuiet, settings: settings, calendar: calendar) {
                fireDate = beforeQuiet
                adjusted = true
                note = "Shifted earlier to avoid quiet hours while staying before deadline."
            } else if let afterQuiet = nearestMomentAfterQuietHours(for: fireDate, settings: settings, calendar: calendar),
                      afterQuiet >= now,
                      afterQuiet < task.dueDate,
                      !isInQuietHours(afterQuiet, settings: settings, calendar: calendar) {
                fireDate = afterQuiet
                adjusted = true
                note = "Deferred until quiet hours end while staying before deadline."
            } else {
                return .suppressed(reason: "Quiet hours cover remaining time before deadline.")
            }
        }

        // Final invariant guard
        guard fireDate >= now && fireDate < task.dueDate else {
            return .skippedPastDeadline(reason: "Cannot schedule before deadline.")
        }
        if settings.quietHoursEnabled && isInQuietHours(fireDate, settings: settings, calendar: calendar) {
            return .suppressed(reason: "No valid time outside quiet hours.")
        }

        return .scheduled(fireDate: fireDate, adjustedForQuietHours: adjusted, note: note)
    }

    public static func previewReminders(
        tasks: [PlannerTaskItem],
        now: Date,
        settings: NotificationSettings,
        calendar: Calendar = .current
    ) -> [ScheduledReminderPreview] {
        tasks
            .filter { !$0.isCompletedForPlanner }
            .sorted { $0.dueDate < $1.dueDate }
            .map { task in
                ScheduledReminderPreview(
                    task: task,
                    status: scheduleReminder(for: task, now: now, settings: settings, calendar: calendar)
                )
            }
    }

    private static func nearestMomentBeforeQuietHours(
        for date: Date,
        settings: NotificationSettings,
        calendar: Calendar
    ) -> Date? {
        let dayStart = calendar.startOfDay(for: date)
        let minuteOfDay = calendar.component(.hour, from: date) * 60 + calendar.component(.minute, from: date)
        let startMinutes = settings.quietHoursStartHour * 60 + settings.quietHoursStartMinute
        let endMinutes = settings.quietHoursEndHour * 60 + settings.quietHoursEndMinute

        // When quiet hours wrap midnight (e.g. 22:00 - 07:00) and time is in [00:00, 07:00),
        // the quiet-hours start belongs to the previous day.
        let targetDay: Date
        if startMinutes > endMinutes && minuteOfDay < endMinutes {
            targetDay = calendar.date(byAdding: .day, value: -1, to: dayStart) ?? dayStart
        } else {
            targetDay = dayStart
        }

        guard let quietStart = calendar.date(
            bySettingHour: settings.quietHoursStartHour,
            minute: settings.quietHoursStartMinute,
            second: 0,
            of: targetDay
        ) else {
            return nil
        }
        return quietStart.addingTimeInterval(-5 * 60)
    }

    private static func nearestMomentAfterQuietHours(
        for date: Date,
        settings: NotificationSettings,
        calendar: Calendar
    ) -> Date? {
        let dayStart = calendar.startOfDay(for: date)
        let minuteOfDay = calendar.component(.hour, from: date) * 60 + calendar.component(.minute, from: date)
        let startMinutes = settings.quietHoursStartHour * 60 + settings.quietHoursStartMinute
        let endMinutes = settings.quietHoursEndHour * 60 + settings.quietHoursEndMinute

        // When quiet hours wrap midnight (e.g. 22:00 - 07:00) and time is >= 22:00,
        // quiet hours end on the next calendar day at 07:00.
        let targetDay: Date
        if startMinutes > endMinutes && minuteOfDay >= startMinutes {
            targetDay = calendar.date(byAdding: .day, value: 1, to: dayStart) ?? dayStart
        } else {
            targetDay = dayStart
        }

        return calendar.date(
            bySettingHour: settings.quietHoursEndHour,
            minute: settings.quietHoursEndMinute,
            second: 0,
            of: targetDay
        )
    }
}
