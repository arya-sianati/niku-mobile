import Foundation

public struct WidgetDailySummary: Codable, Equatable, Sendable {
    public let overdueCount: Int
    public let dueTodayCount: Int
    public let dueThisWeekCount: Int
    public let completedTodayCount: Int

    public init(
        overdueCount: Int,
        dueTodayCount: Int,
        dueThisWeekCount: Int,
        completedTodayCount: Int
    ) {
        self.overdueCount = overdueCount
        self.dueTodayCount = dueTodayCount
        self.dueThisWeekCount = dueThisWeekCount
        self.completedTodayCount = completedTodayCount
    }
}

public struct WidgetDeadlineItem: Codable, Equatable, Identifiable, Sendable {
    public let id: String
    public let isPersonal: Bool
    public let courseId: String?
    public let courseCode: String
    public let courseName: String
    public let courseColorToken: CourseColorToken?
    public let title: String
    public let type: ActivityType
    public let dueAt: Date
    public let isCompleted: Bool
    public let completedAt: Date?
    public let isImportant: Bool
    public let deepLink: String

    public init(
        id: String,
        isPersonal: Bool,
        courseId: String?,
        courseCode: String,
        courseName: String,
        courseColorToken: CourseColorToken?,
        title: String,
        type: ActivityType,
        dueAt: Date,
        isCompleted: Bool,
        completedAt: Date? = nil,
        isImportant: Bool,
        deepLink: String
    ) {
        self.id = id
        self.isPersonal = isPersonal
        self.courseId = courseId
        self.courseCode = courseCode
        self.courseName = courseName
        self.courseColorToken = courseColorToken
        self.title = title
        self.type = type
        self.dueAt = dueAt
        self.isCompleted = isCompleted
        self.completedAt = completedAt
        self.isImportant = isImportant
        self.deepLink = deepLink
    }
}

public struct WidgetCourseItem: Codable, Equatable, Identifiable, Sendable {
    public let id: String
    public let code: String
    public let name: String
    public let colorToken: CourseColorToken
    public let isFavorite: Bool
    public let publishedGradePercent: Double?
    public let publishedLetterGrade: String?
    public let isGradeRestricted: Bool
    public let upcomingDeadlines: [WidgetDeadlineItem]
    public let deepLink: String

    public init(
        id: String,
        code: String,
        name: String,
        colorToken: CourseColorToken,
        isFavorite: Bool,
        publishedGradePercent: Double?,
        publishedLetterGrade: String?,
        isGradeRestricted: Bool,
        upcomingDeadlines: [WidgetDeadlineItem],
        deepLink: String
    ) {
        self.id = id
        self.code = code
        self.name = name
        self.colorToken = colorToken
        self.isFavorite = isFavorite
        self.publishedGradePercent = publishedGradePercent
        self.publishedLetterGrade = publishedLetterGrade
        self.isGradeRestricted = isGradeRestricted
        self.upcomingDeadlines = upcomingDeadlines
        self.deepLink = deepLink
    }
}

public struct WidgetUpdateItem: Codable, Equatable, Identifiable, Sendable {
    public let id: String
    public let courseId: String
    public let courseCode: String
    public let courseColorToken: CourseColorToken
    public let title: String
    public let redactedTitle: String
    public let category: NotificationCategory
    public let timestamp: Date
    public let isUnread: Bool
    public let isImportant: Bool
    public let isSensitive: Bool
    public let deepLink: String

    public init(
        id: String,
        courseId: String,
        courseCode: String,
        courseColorToken: CourseColorToken,
        title: String,
        redactedTitle: String,
        category: NotificationCategory,
        timestamp: Date,
        isUnread: Bool,
        isImportant: Bool,
        isSensitive: Bool,
        deepLink: String
    ) {
        self.id = id
        self.courseId = courseId
        self.courseCode = courseCode
        self.courseColorToken = courseColorToken
        self.title = title
        self.redactedTitle = redactedTitle
        self.category = category
        self.timestamp = timestamp
        self.isUnread = isUnread
        self.isImportant = isImportant
        self.isSensitive = isSensitive
        self.deepLink = deepLink
    }
}

public struct WidgetUpdatesSnapshot: Codable, Equatable, Sendable {
    public let unreadCount: Int
    public let recentItems: [WidgetUpdateItem]

    public init(unreadCount: Int, recentItems: [WidgetUpdateItem]) {
        self.unreadCount = unreadCount
        self.recentItems = recentItems
    }
}

public enum WidgetAgendaKind: String, Codable, Equatable, Sendable {
    case classSession
    case externalEvent
}

public struct WidgetAgendaItem: Codable, Equatable, Identifiable, Sendable {
    public let id: String
    public let kind: WidgetAgendaKind
    public let title: String
    public let subtitle: String
    public let startAt: Date
    public let endAt: Date?
    public let deepLink: String

    public init(
        id: String,
        kind: WidgetAgendaKind,
        title: String,
        subtitle: String,
        startAt: Date,
        endAt: Date?,
        deepLink: String
    ) {
        self.id = id
        self.kind = kind
        self.title = title
        self.subtitle = subtitle
        self.startAt = startAt
        self.endAt = endAt
        self.deepLink = deepLink
    }
}

public struct WidgetPrivacySettings: Codable, Equatable, Sendable {
    public let hideSensitiveOnLockScreen: Bool
    public let hideGradesOnWidgets: Bool

    public init(
        hideSensitiveOnLockScreen: Bool = true,
        hideGradesOnWidgets: Bool = false
    ) {
        self.hideSensitiveOnLockScreen = hideSensitiveOnLockScreen
        self.hideGradesOnWidgets = hideGradesOnWidgets
    }
}

public struct WidgetSnapshot: Codable, Equatable, Sendable {
    public static let currentVersion = 1

    public let version: Int
    public let generatedAt: Date
    public let dayKey: String
    public let timeZoneId: String
    public let dailySummary: WidgetDailySummary
    public let nextDeadline: WidgetDeadlineItem?
    public let exactSameDueCount: Int
    public let upcomingDeadlines: [WidgetDeadlineItem]
    public let courses: [WidgetCourseItem]
    public let updates: WidgetUpdatesSnapshot
    public let nextAgendaItem: WidgetAgendaItem?
    public let privacySettings: WidgetPrivacySettings

    public init(
        version: Int = WidgetSnapshot.currentVersion,
        generatedAt: Date,
        dayKey: String,
        timeZoneId: String,
        dailySummary: WidgetDailySummary,
        nextDeadline: WidgetDeadlineItem?,
        exactSameDueCount: Int,
        upcomingDeadlines: [WidgetDeadlineItem],
        courses: [WidgetCourseItem],
        updates: WidgetUpdatesSnapshot,
        nextAgendaItem: WidgetAgendaItem?,
        privacySettings: WidgetPrivacySettings
    ) {
        self.version = version
        self.generatedAt = generatedAt
        self.dayKey = dayKey
        self.timeZoneId = timeZoneId
        self.dailySummary = dailySummary
        self.nextDeadline = nextDeadline
        self.exactSameDueCount = exactSameDueCount
        self.upcomingDeadlines = upcomingDeadlines
        self.courses = courses
        self.updates = updates
        self.nextAgendaItem = nextAgendaItem
        self.privacySettings = privacySettings
    }
}

public enum WidgetSnapshotCodecError: Error, Equatable, Sendable {
    case incompatibleVersion(Int)
    case corruptedPayload
}

public enum WidgetSnapshotCodec {
    public static func encode(_ snapshot: WidgetSnapshot) throws -> Data {
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .millisecondsSince1970
        encoder.outputFormatting = [.sortedKeys]
        return try encoder.encode(snapshot)
    }

    public static func decode(_ data: Data) -> Result<WidgetSnapshot, WidgetSnapshotCodecError> {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .millisecondsSince1970
        guard let decoded = try? decoder.decode(WidgetSnapshot.self, from: data) else {
            return .failure(.corruptedPayload)
        }
        guard decoded.version == WidgetSnapshot.currentVersion else {
            return .failure(.incompatibleVersion(decoded.version))
        }
        return .success(decoded)
    }
}

public enum WidgetSnapshotBuilder {
    public static func dayKey(for date: Date, calendar: Calendar) -> String {
        let comps = calendar.dateComponents([.year, .month, .day], from: date)
        let year = comps.year ?? 1970
        let month = comps.month ?? 1
        let day = comps.day ?? 1
        return String(format: "%04d-%02d-%02d", year, month, day)
    }

    public static func build(
        snapshot: AcademicSnapshot,
        plannerTasks: [PlannerTaskItem],
        persistedState: NikuPersistedState,
        referenceDate: Date,
        calendar: Calendar,
        hideGradesOnWidgets: Bool = false
    ) -> WidgetSnapshot {
        let startOfToday = calendar.startOfDay(for: referenceDate)
        let startOfTomorrow = calendar.date(byAdding: .day, value: 1, to: startOfToday) ?? startOfToday.addingTimeInterval(86400)
        let endOfWeekWindow = calendar.date(byAdding: .day, value: 8, to: startOfToday) ?? startOfToday.addingTimeInterval(8 * 86400)

        let deadlineItems: [WidgetDeadlineItem] = plannerTasks
            .sorted { lhs, rhs in
                if lhs.dueDate != rhs.dueDate { return lhs.dueDate < rhs.dueDate }
                if lhs.title != rhs.title { return lhs.title < rhs.title }
                return lhs.id < rhs.id
            }
            .map { task in
                let colorToken: CourseColorToken?
                if let courseId = task.courseId {
                    colorToken = persistedState.coursePreferences[courseId]?.colorToken ?? task.courseColor
                } else {
                    colorToken = task.courseColor
                }
                let deepLink = task.isPersonal ? "niku://personal/\(task.id)" : "niku://task/\(task.id)"
                let completedAt = effectiveCompletedAt(
                    for: task,
                    manualCompletedAt: persistedState.manualCompletedAt
                )
                return WidgetDeadlineItem(
                    id: task.id,
                    isPersonal: task.isPersonal,
                    courseId: task.courseId,
                    courseCode: task.courseCode,
                    courseName: task.courseName,
                    courseColorToken: colorToken,
                    title: task.title,
                    type: task.type,
                    dueAt: task.dueDate,
                    isCompleted: task.isCompletedForPlanner,
                    completedAt: completedAt,
                    isImportant: task.type == .exam || task.type == .project,
                    deepLink: deepLink
                )
            }

        let summary = computeDailySummary(
            items: deadlineItems,
            referenceDate: referenceDate,
            startOfToday: startOfToday,
            startOfTomorrow: startOfTomorrow,
            endOfWeekWindow: endOfWeekWindow
        )

        let (nextDeadline, exactSameDueCount) = selectNextDeadline(from: deadlineItems, referenceDate: referenceDate)

        let activeTermId = snapshot.terms.first(where: \.isCurrent)?.id
        let scopedCourses = activeTermId.map { termId in
            snapshot.courses.filter { $0.termId == termId }
        } ?? snapshot.courses

        let sortedCourses = scopedCourses.sorted { lhs, rhs in
            let lhsFav = persistedState.coursePreferences[lhs.id]?.isFavorite ?? lhs.defaultFavorite
            let rhsFav = persistedState.coursePreferences[rhs.id]?.isFavorite ?? rhs.defaultFavorite
            if lhsFav != rhsFav { return lhsFav && !rhsFav }
            return lhs.code < rhs.code
        }

        let widgetCourses: [WidgetCourseItem] = sortedCourses.map { course in
            let color = persistedState.coursePreferences[course.id]?.colorToken ?? course.defaultColor
            let isFav = persistedState.coursePreferences[course.id]?.isFavorite ?? course.defaultFavorite
            let isRestricted = !course.classStatsPermitted
            let courseDeadlines = deadlineItems.filter { $0.courseId == course.id }
            return WidgetCourseItem(
                id: course.id,
                code: course.code,
                name: course.title,
                colorToken: color,
                isFavorite: isFav,
                publishedGradePercent: isRestricted ? nil : course.currentPercentage,
                publishedLetterGrade: isRestricted ? nil : course.letterGrade,
                isGradeRestricted: isRestricted,
                upcomingDeadlines: courseDeadlines,
                deepLink: "niku://course/\(course.id)"
            )
        }

        let courseById = Dictionary(uniqueKeysWithValues: snapshot.courses.map { ($0.id, $0) })
        let sortedNotifications = snapshot.notifications.sorted { lhs, rhs in
            if lhs.timestamp != rhs.timestamp { return lhs.timestamp > rhs.timestamp }
            return lhs.id < rhs.id
        }
        let unreadCount = sortedNotifications.filter { !persistedState.readNotificationIds.contains($0.id) }.count
        let recentUpdates: [WidgetUpdateItem] = sortedNotifications.prefix(12).map { item in
            let course = courseById[item.courseId]
            let color = persistedState.coursePreferences[item.courseId]?.colorToken ?? course?.defaultColor ?? .cobalt
            let isUnread = !persistedState.readNotificationIds.contains(item.id)
            let isSensitive = item.category == .grade || item.isImportant
            return WidgetUpdateItem(
                id: item.id,
                courseId: item.courseId,
                courseCode: course?.code ?? "COURSE",
                courseColorToken: color,
                title: item.title,
                redactedTitle: redactedUpdateTitle(for: item.category),
                category: item.category,
                timestamp: item.timestamp,
                isUnread: isUnread,
                isImportant: item.isImportant,
                isSensitive: isSensitive,
                deepLink: deepLink(for: item.target, courseId: item.courseId)
            )
        }

        let nextAgenda = selectNextAgendaItem(
            snapshot: snapshot,
            courseById: courseById,
            referenceDate: referenceDate,
            calendar: calendar
        )

        return WidgetSnapshot(
            version: WidgetSnapshot.currentVersion,
            generatedAt: referenceDate,
            dayKey: dayKey(for: referenceDate, calendar: calendar),
            timeZoneId: calendar.timeZone.identifier,
            dailySummary: summary,
            nextDeadline: nextDeadline,
            exactSameDueCount: exactSameDueCount,
            upcomingDeadlines: deadlineItems,
            courses: widgetCourses,
            updates: WidgetUpdatesSnapshot(unreadCount: unreadCount, recentItems: recentUpdates),
            nextAgendaItem: nextAgenda,
            privacySettings: WidgetPrivacySettings(
                hideSensitiveOnLockScreen: persistedState.notificationSettings.hideSensitiveLockScreenDetails,
                hideGradesOnWidgets: hideGradesOnWidgets
            )
        )
    }

    public static func computeDailySummary(
        items: [WidgetDeadlineItem],
        referenceDate: Date,
        startOfToday: Date,
        startOfTomorrow: Date,
        endOfWeekWindow: Date
    ) -> WidgetDailySummary {
        var overdue = 0
        var dueToday = 0
        var dueThisWeek = 0
        var completedToday = 0

        for item in items {
            if item.isCompleted {
                if let completedAt = item.completedAt,
                   completedAt >= startOfToday && completedAt < startOfTomorrow {
                    completedToday += 1
                }
                continue
            }
            if item.dueAt < referenceDate {
                overdue += 1
            }
            if item.dueAt >= startOfToday && item.dueAt < startOfTomorrow {
                dueToday += 1
            } else if item.dueAt >= startOfTomorrow && item.dueAt < endOfWeekWindow {
                dueThisWeek += 1
            }
        }

        return WidgetDailySummary(
            overdueCount: overdue,
            dueTodayCount: dueToday,
            dueThisWeekCount: dueThisWeek,
            completedTodayCount: completedToday
        )
    }

    private static func effectiveCompletedAt(
        for task: PlannerTaskItem,
        manualCompletedAt: [String: Date]
    ) -> Date? {
        let manualDate = task.isManuallyCompleted ? manualCompletedAt[task.id] : nil
        let submittedDate = task.brightspaceStatus.submittedAt
        switch (manualDate, submittedDate) {
        case (let m?, let s?):
            return max(m, s)
        case (let m?, nil):
            return m
        case (nil, let s?):
            return s
        case (nil, nil):
            return nil
        }
    }

    public static func selectNextDeadline(
        from items: [WidgetDeadlineItem],
        referenceDate: Date
    ) -> (WidgetDeadlineItem?, Int) {
        let unfinished = items.filter { !$0.isCompleted }.sorted { lhs, rhs in
            let lhsOverdue = lhs.dueAt < referenceDate
            let rhsOverdue = rhs.dueAt < referenceDate
            if lhsOverdue != rhsOverdue { return lhsOverdue && !rhsOverdue }
            if lhs.dueAt != rhs.dueAt { return lhs.dueAt < rhs.dueAt }
            if lhs.title != rhs.title { return lhs.title < rhs.title }
            return lhs.id < rhs.id
        }
        guard let first = unfinished.first else {
            return (nil, 0)
        }
        let exactSameCount = unfinished.dropFirst().filter { $0.dueAt == first.dueAt }.count
        return (first, exactSameCount)
    }

    private static func redactedUpdateTitle(for category: NotificationCategory) -> String {
        switch category {
        case .grade:
            return "New grade update"
        case .announcement:
            return "New course announcement"
        case .deadline:
            return "New deadline update"
        case .quiz:
            return "New quiz update"
        case .discussion:
            return "New discussion activity"
        case .content:
            return "New course content"
        }
    }

    private static func deepLink(for target: NotificationTarget, courseId: String) -> String {
        switch target {
        case .courseOverview(let cId):
            return "niku://course/\(cId)"
        case .courseGrades(let cId, _):
            return "niku://course/\(cId)"
        case .activity(_, let activityId):
            return "niku://task/\(activityId)"
        case .announcement(let cId, _):
            return "niku://course/\(cId)"
        case .discussion(let cId, let topicId, _):
            return "niku://discussion/\(cId)/\(topicId)"
        case .contentItem(let cId, let contentId):
            return "niku://content/\(cId)/\(contentId)"
        }
    }

    private static func selectNextAgendaItem(
        snapshot: AcademicSnapshot,
        courseById: [String: Course],
        referenceDate: Date,
        calendar: Calendar
    ) -> WidgetAgendaItem? {
        let classItems = CalendarLogic.classesForDay(
            selectedDate: referenceDate,
            referenceDate: referenceDate,
            sessions: snapshot.classSessions,
            courses: snapshot.courses,
            coursePreferences: [:],
            autoHideFinishedToday: true,
            calendar: calendar
        ).filter { !$0.isFinished }.map { item in
            let courseCode = courseById[item.session.courseId]?.code ?? item.session.courseCode
            return WidgetAgendaItem(
                id: item.session.id,
                kind: .classSession,
                title: "\(courseCode) \(item.session.sessionType)",
                subtitle: item.session.location,
                startAt: item.session.startTime,
                endAt: item.session.endTime,
                deepLink: "niku://course/\(item.session.courseId)"
            )
        }

        let eventItems = CalendarLogic.externalEventsForDay(
            selectedDate: referenceDate,
            referenceDate: referenceDate,
            events: snapshot.externalEvents,
            calendar: calendar
        ).filter { !$0.isPastOrFinished }.map { item in
            WidgetAgendaItem(
                id: item.event.id,
                kind: .externalEvent,
                title: item.event.title,
                subtitle: item.event.location,
                startAt: item.event.startTime,
                endAt: item.event.endTime,
                deepLink: "niku://planner"
            )
        }

        return (classItems + eventItems).sorted { lhs, rhs in
            if lhs.startAt != rhs.startAt { return lhs.startAt < rhs.startAt }
            return lhs.id < rhs.id
        }.first
    }
}
