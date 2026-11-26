import Foundation

public enum WidgetEmptyState: String, Equatable, Sendable {
    case allCaughtUp
    case noUpcomingDeadlines
    case noUnreadUpdates
    case noAvailableGrade
    case noAvailableCourses
    case unavailableSelectedCourse
    case missingOrOutdatedSnapshot
}

public struct WidgetConfigurationOptions: Equatable, Sendable {
    public let courseId: String?
    public let includeCompleted: Bool
    public let unreadOnly: Bool

    public init(
        courseId: String? = nil,
        includeCompleted: Bool = false,
        unreadOnly: Bool = false
    ) {
        self.courseId = courseId
        self.includeCompleted = includeCompleted
        self.unreadOnly = unreadOnly
    }
}

public struct WidgetRenderContext: Equatable, Sendable {
    public let isLockScreen: Bool
    public let now: Date
    public let timeZone: TimeZone
    public let staleAfterSeconds: TimeInterval

    public init(
        isLockScreen: Bool = false,
        now: Date = Date(),
        timeZone: TimeZone = .current,
        staleAfterSeconds: TimeInterval = 86_400
    ) {
        self.isLockScreen = isLockScreen
        self.now = now
        self.timeZone = timeZone
        self.staleAfterSeconds = staleAfterSeconds
    }
}

public enum WidgetFormatting {
    public static func deadlineText(
        dueAt: Date,
        now: Date,
        isCompleted: Bool,
        timeZone: TimeZone = .current
    ) -> String {
        if isCompleted {
            return "Completed"
        }
        let delta = dueAt.timeIntervalSince(now)
        if delta < 0 {
            return "Overdue \(compactDuration(abs(delta)))"
        }
        if delta <= 86_400 {
            if delta < 60 {
                return "Due now"
            }
            return "In \(compactDuration(delta))"
        }
        let formatter = DateFormatter()
        formatter.timeZone = timeZone
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "MMM d, h:mm a"
        return formatter.string(from: dueAt)
    }

    private static func compactDuration(_ seconds: TimeInterval) -> String {
        let totalMinutes = max(1, Int(seconds / 60))
        let days = totalMinutes / (24 * 60)
        if days > 0 {
            let remHours = (totalMinutes % (24 * 60)) / 60
            return remHours > 0 ? "\(days)d \(remHours)h" : "\(days)d"
        }
        let hours = totalMinutes / 60
        let minutes = totalMinutes % 60
        if hours > 0 {
            return minutes > 0 ? "\(hours)h \(minutes)m" : "\(hours)h"
        }
        return "\(minutes)m"
    }
}

public struct DailySummaryViewState: Equatable, Sendable {
    public let summary: WidgetDailySummary?
    public let scopedCourseCode: String?
    public let nextAgendaItem: WidgetAgendaItem?
    public let emptyState: WidgetEmptyState?
    public let deepLink: String

    public init(
        summary: WidgetDailySummary?,
        scopedCourseCode: String?,
        nextAgendaItem: WidgetAgendaItem?,
        emptyState: WidgetEmptyState?,
        deepLink: String = "niku://planner"
    ) {
        self.summary = summary
        self.scopedCourseCode = scopedCourseCode
        self.nextAgendaItem = nextAgendaItem
        self.emptyState = emptyState
        self.deepLink = deepLink
    }
}

public struct NextDeadlineViewState: Equatable, Sendable {
    public let item: WidgetDeadlineItem?
    public let exactSameDueCount: Int
    public let scopedCourseCode: String?
    public let formattedDueText: String?
    public let emptyState: WidgetEmptyState?
    public let deepLink: String

    public init(
        item: WidgetDeadlineItem?,
        exactSameDueCount: Int,
        scopedCourseCode: String?,
        formattedDueText: String?,
        emptyState: WidgetEmptyState?,
        deepLink: String
    ) {
        self.item = item
        self.exactSameDueCount = exactSameDueCount
        self.scopedCourseCode = scopedCourseCode
        self.formattedDueText = formattedDueText
        self.emptyState = emptyState
        self.deepLink = deepLink
    }
}

public struct UpcomingDeadlinesViewState: Equatable, Sendable {
    public let items: [WidgetDeadlineItem]
    public let scopedCourseCode: String?
    public let emptyState: WidgetEmptyState?
    public let headerDeepLink: String

    public init(
        items: [WidgetDeadlineItem],
        scopedCourseCode: String?,
        emptyState: WidgetEmptyState?,
        headerDeepLink: String = "niku://planner"
    ) {
        self.items = items
        self.scopedCourseCode = scopedCourseCode
        self.emptyState = emptyState
        self.headerDeepLink = headerDeepLink
    }
}

public struct IndividualCourseViewState: Equatable, Sendable {
    public let course: WidgetCourseItem?
    public let displayGradeText: String?
    public let gradeEmptyState: WidgetEmptyState?
    public let deadlines: [WidgetDeadlineItem]
    public let deadlinesEmptyState: WidgetEmptyState?
    public let emptyState: WidgetEmptyState?
    public let deepLink: String

    public init(
        course: WidgetCourseItem?,
        displayGradeText: String?,
        gradeEmptyState: WidgetEmptyState?,
        deadlines: [WidgetDeadlineItem],
        deadlinesEmptyState: WidgetEmptyState?,
        emptyState: WidgetEmptyState?,
        deepLink: String
    ) {
        self.course = course
        self.displayGradeText = displayGradeText
        self.gradeEmptyState = gradeEmptyState
        self.deadlines = deadlines
        self.deadlinesEmptyState = deadlinesEmptyState
        self.emptyState = emptyState
        self.deepLink = deepLink
    }
}

public struct ProjectedUpdateRow: Equatable, Identifiable, Sendable {
    public let id: String
    public let courseCode: String
    public let courseColorToken: CourseColorToken
    public let displayTitle: String
    public let timestamp: Date
    public let isUnread: Bool
    public let isRedacted: Bool
    public let deepLink: String

    public init(
        id: String,
        courseCode: String,
        courseColorToken: CourseColorToken,
        displayTitle: String,
        timestamp: Date,
        isUnread: Bool,
        isRedacted: Bool,
        deepLink: String
    ) {
        self.id = id
        self.courseCode = courseCode
        self.courseColorToken = courseColorToken
        self.displayTitle = displayTitle
        self.timestamp = timestamp
        self.isUnread = isUnread
        self.isRedacted = isRedacted
        self.deepLink = deepLink
    }
}

public struct UpdatesViewState: Equatable, Sendable {
    public let unreadCount: Int
    public let items: [ProjectedUpdateRow]
    public let scopedCourseCode: String?
    public let emptyState: WidgetEmptyState?
    public let headerDeepLink: String

    public init(
        unreadCount: Int,
        items: [ProjectedUpdateRow],
        scopedCourseCode: String?,
        emptyState: WidgetEmptyState?,
        headerDeepLink: String = "niku://updates"
    ) {
        self.unreadCount = unreadCount
        self.items = items
        self.scopedCourseCode = scopedCourseCode
        self.emptyState = emptyState
        self.headerDeepLink = headerDeepLink
    }
}

public enum WidgetProjection {
    public static func isSnapshotValid(_ snapshot: WidgetSnapshot?, context: WidgetRenderContext) -> Bool {
        guard let snapshot, snapshot.version == WidgetSnapshot.currentVersion else {
            return false
        }
        let age = context.now.timeIntervalSince(snapshot.generatedAt)
        if age > context.staleAfterSeconds || age < -context.staleAfterSeconds {
            return false
        }
        return true
    }

    public static func dailySummary(
        snapshot: WidgetSnapshot?,
        options: WidgetConfigurationOptions = WidgetConfigurationOptions(),
        context: WidgetRenderContext = WidgetRenderContext()
    ) -> DailySummaryViewState {
        guard isSnapshotValid(snapshot, context: context), let snapshot else {
            return DailySummaryViewState(
                summary: nil,
                scopedCourseCode: nil,
                nextAgendaItem: nil,
                emptyState: .missingOrOutdatedSnapshot
            )
        }

        let summary: WidgetDailySummary
        let scopedCode: String?

        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = context.timeZone
        let currentDayKey = WidgetSnapshotBuilder.dayKey(for: context.now, calendar: calendar)

        if let courseId = options.courseId {
            scopedCode = snapshot.courses.first(where: { $0.id == courseId })?.code
            let startOfToday = calendar.startOfDay(for: context.now)
            let startOfTomorrow = calendar.date(byAdding: .day, value: 1, to: startOfToday) ?? startOfToday.addingTimeInterval(86_400)
            let endOfWeekWindow = calendar.date(byAdding: .day, value: 8, to: startOfToday) ?? startOfToday.addingTimeInterval(8 * 86_400)
            let scopedItems = snapshot.upcomingDeadlines.filter { $0.courseId == courseId }
            summary = WidgetSnapshotBuilder.computeDailySummary(
                items: scopedItems,
                referenceDate: context.now,
                startOfToday: startOfToday,
                startOfTomorrow: startOfTomorrow,
                endOfWeekWindow: endOfWeekWindow
            )
        } else if currentDayKey != snapshot.dayKey {
            scopedCode = nil
            let startOfToday = calendar.startOfDay(for: context.now)
            let startOfTomorrow = calendar.date(byAdding: .day, value: 1, to: startOfToday) ?? startOfToday.addingTimeInterval(86_400)
            let endOfWeekWindow = calendar.date(byAdding: .day, value: 8, to: startOfToday) ?? startOfToday.addingTimeInterval(8 * 86_400)
            summary = WidgetSnapshotBuilder.computeDailySummary(
                items: snapshot.upcomingDeadlines,
                referenceDate: context.now,
                startOfToday: startOfToday,
                startOfTomorrow: startOfTomorrow,
                endOfWeekWindow: endOfWeekWindow
            )
        } else {
            scopedCode = nil
            summary = snapshot.dailySummary
        }

        let isAllCaughtUp = summary.overdueCount == 0 &&
            summary.dueTodayCount == 0 &&
            summary.dueThisWeekCount == 0

        return DailySummaryViewState(
            summary: summary,
            scopedCourseCode: scopedCode,
            nextAgendaItem: snapshot.nextAgendaItem,
            emptyState: isAllCaughtUp ? .allCaughtUp : nil,
            deepLink: "niku://planner"
        )
    }

    public static func nextDeadline(
        snapshot: WidgetSnapshot?,
        options: WidgetConfigurationOptions = WidgetConfigurationOptions(),
        context: WidgetRenderContext = WidgetRenderContext()
    ) -> NextDeadlineViewState {
        guard isSnapshotValid(snapshot, context: context), let snapshot else {
            return NextDeadlineViewState(
                item: nil,
                exactSameDueCount: 0,
                scopedCourseCode: nil,
                formattedDueText: nil,
                emptyState: .missingOrOutdatedSnapshot,
                deepLink: "niku://planner"
            )
        }

        let scopedCode = options.courseId.flatMap { cId in
            snapshot.courses.first(where: { $0.id == cId })?.code
        }
        let scopedItems = options.courseId.map { cId in
            snapshot.upcomingDeadlines.filter { $0.courseId == cId }
        } ?? snapshot.upcomingDeadlines

        let (selected, sameDueCount) = WidgetSnapshotBuilder.selectNextDeadline(
            from: scopedItems,
            referenceDate: context.now
        )

        guard let selected else {
            return NextDeadlineViewState(
                item: nil,
                exactSameDueCount: 0,
                scopedCourseCode: scopedCode,
                formattedDueText: nil,
                emptyState: .noUpcomingDeadlines,
                deepLink: "niku://planner"
            )
        }

        let dueText = WidgetFormatting.deadlineText(
            dueAt: selected.dueAt,
            now: context.now,
            isCompleted: selected.isCompleted,
            timeZone: context.timeZone
        )

        return NextDeadlineViewState(
            item: selected,
            exactSameDueCount: sameDueCount,
            scopedCourseCode: scopedCode,
            formattedDueText: dueText,
            emptyState: nil,
            deepLink: selected.deepLink
        )
    }

    public static func upcomingDeadlines(
        snapshot: WidgetSnapshot?,
        options: WidgetConfigurationOptions = WidgetConfigurationOptions(),
        context: WidgetRenderContext = WidgetRenderContext(),
        limit: Int = 6
    ) -> UpcomingDeadlinesViewState {
        guard isSnapshotValid(snapshot, context: context), let snapshot else {
            return UpcomingDeadlinesViewState(
                items: [],
                scopedCourseCode: nil,
                emptyState: .missingOrOutdatedSnapshot
            )
        }

        let scopedCode = options.courseId.flatMap { cId in
            snapshot.courses.first(where: { $0.id == cId })?.code
        }
        var items = options.courseId.map { cId in
            snapshot.upcomingDeadlines.filter { $0.courseId == cId }
        } ?? snapshot.upcomingDeadlines

        if !options.includeCompleted {
            items = items.filter { !$0.isCompleted }
        }

        let sliced = Array(items.prefix(max(0, limit)))
        return UpcomingDeadlinesViewState(
            items: sliced,
            scopedCourseCode: scopedCode,
            emptyState: sliced.isEmpty ? .noUpcomingDeadlines : nil,
            headerDeepLink: "niku://planner"
        )
    }

    public static func individualCourse(
        snapshot: WidgetSnapshot?,
        options: WidgetConfigurationOptions,
        context: WidgetRenderContext = WidgetRenderContext(),
        deadlineLimit: Int = 4
    ) -> IndividualCourseViewState {
        guard isSnapshotValid(snapshot, context: context), let snapshot else {
            return IndividualCourseViewState(
                course: nil,
                displayGradeText: nil,
                gradeEmptyState: nil,
                deadlines: [],
                deadlinesEmptyState: nil,
                emptyState: .missingOrOutdatedSnapshot,
                deepLink: "niku://courses"
            )
        }

        if snapshot.courses.isEmpty {
            return IndividualCourseViewState(
                course: nil,
                displayGradeText: nil,
                gradeEmptyState: nil,
                deadlines: [],
                deadlinesEmptyState: nil,
                emptyState: .noAvailableCourses,
                deepLink: "niku://courses"
            )
        }

        guard let courseId = options.courseId,
              let course = snapshot.courses.first(where: { $0.id == courseId }) else {
            return IndividualCourseViewState(
                course: nil,
                displayGradeText: nil,
                gradeEmptyState: nil,
                deadlines: [],
                deadlinesEmptyState: nil,
                emptyState: .unavailableSelectedCourse,
                deepLink: "niku://courses"
            )
        }

        let hideGrade = snapshot.privacySettings.hideGradesOnWidgets ||
            (context.isLockScreen && snapshot.privacySettings.hideSensitiveOnLockScreen)
        let displayGradeText: String?
        let gradeEmptyState: WidgetEmptyState?

        if course.isGradeRestricted || course.publishedGradePercent == nil || hideGrade {
            displayGradeText = nil
            gradeEmptyState = .noAvailableGrade
        } else if let percent = course.publishedGradePercent {
            let letter = course.publishedLetterGrade.map { " (\($0))" } ?? ""
            displayGradeText = String(format: "%.1f%%%@", percent, letter)
            gradeEmptyState = nil
        } else {
            displayGradeText = nil
            gradeEmptyState = .noAvailableGrade
        }

        var deadlines = course.upcomingDeadlines
        if !options.includeCompleted {
            deadlines = deadlines.filter { !$0.isCompleted }
        }
        let slicedDeadlines = Array(deadlines.prefix(max(0, deadlineLimit)))

        return IndividualCourseViewState(
            course: course,
            displayGradeText: displayGradeText,
            gradeEmptyState: gradeEmptyState,
            deadlines: slicedDeadlines,
            deadlinesEmptyState: slicedDeadlines.isEmpty ? .noUpcomingDeadlines : nil,
            emptyState: nil,
            deepLink: course.deepLink
        )
    }

    public static func updates(
        snapshot: WidgetSnapshot?,
        options: WidgetConfigurationOptions = WidgetConfigurationOptions(),
        context: WidgetRenderContext = WidgetRenderContext(),
        limit: Int = 5
    ) -> UpdatesViewState {
        guard isSnapshotValid(snapshot, context: context), let snapshot else {
            return UpdatesViewState(
                unreadCount: 0,
                items: [],
                scopedCourseCode: nil,
                emptyState: .missingOrOutdatedSnapshot
            )
        }

        let scopedCode = options.courseId.flatMap { cId in
            snapshot.courses.first(where: { $0.id == cId })?.code
        }

        var filtered = snapshot.updates.recentItems
        if let courseId = options.courseId {
            filtered = filtered.filter { $0.courseId == courseId }
        }
        if options.unreadOnly {
            filtered = filtered.filter(\.isUnread)
        }

        let unreadCount: Int
        if let courseId = options.courseId {
            unreadCount = snapshot.updates.recentItems.filter { $0.courseId == courseId && $0.isUnread }.count
        } else {
            unreadCount = snapshot.updates.unreadCount
        }

        let shouldRedact = context.isLockScreen && snapshot.privacySettings.hideSensitiveOnLockScreen
        let rows: [ProjectedUpdateRow] = filtered.prefix(max(0, limit)).map { item in
            let redactItem = shouldRedact && item.isSensitive
            return ProjectedUpdateRow(
                id: item.id,
                courseCode: item.courseCode,
                courseColorToken: item.courseColorToken,
                displayTitle: redactItem ? item.redactedTitle : item.title,
                timestamp: item.timestamp,
                isUnread: item.isUnread,
                isRedacted: redactItem,
                deepLink: item.deepLink
            )
        }

        let emptyState: WidgetEmptyState? = rows.isEmpty ? .noUnreadUpdates : nil
        return UpdatesViewState(
            unreadCount: unreadCount,
            items: rows,
            scopedCourseCode: scopedCode,
            emptyState: emptyState,
            headerDeepLink: "niku://updates"
        )
    }
}

public enum WidgetTimelineSchedule {
    public static func boundaryDates(
        for snapshot: WidgetSnapshot?,
        now: Date,
        calendar: Calendar
    ) -> [Date] {
        var dates: [Date] = []
        let startOfToday = calendar.startOfDay(for: now)
        if let midnightRollover = calendar.date(byAdding: .day, value: 1, to: startOfToday) {
            dates.append(midnightRollover)
        }
        if let nextDue = snapshot?.nextDeadline?.dueAt {
            let twentyFourHoursBefore = nextDue.addingTimeInterval(-86_400)
            if twentyFourHoursBefore > now {
                dates.append(twentyFourHoursBefore)
            }
            if nextDue > now {
                dates.append(nextDue)
            }
        }
        return Array(Set(dates)).sorted()
    }
}
