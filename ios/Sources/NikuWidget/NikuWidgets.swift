#if canImport(WidgetKit) && canImport(SwiftUI) && os(iOS)
import AppIntents
import Foundation
import Niku
import SwiftUI
import WidgetKit

// MARK: - Timeline Entry & Helpers

public struct NikuWidgetEntry: TimelineEntry {
    public let date: Date
    public let snapshot: WidgetSnapshot?
    public let options: WidgetConfigurationOptions

    public init(date: Date, snapshot: WidgetSnapshot?, options: WidgetConfigurationOptions) {
        self.date = date
        self.snapshot = snapshot
        self.options = options
    }
}

private func isLockScreenFamily(_ family: WidgetFamily) -> Bool {
    switch family {
    case .accessoryCircular, .accessoryRectangular, .accessoryInline:
        return true
    default:
        return false
    }
}

private func buildTimeline(
    options: WidgetConfigurationOptions
) -> Timeline<NikuWidgetEntry> {
    let now = Date()
    let snapshot = WidgetSnapshotStore().loadSnapshot()
    let boundaries = WidgetTimelineSchedule.boundaryDates(for: snapshot, now: now, calendar: .current)
    let entryDates = [now] + boundaries
    let entries = entryDates.map { date in
        NikuWidgetEntry(date: date, snapshot: snapshot, options: options)
    }
    let nextRefresh = boundaries.first ?? now.addingTimeInterval(3600)
    return Timeline(entries: entries, policy: .after(nextRefresh))
}

private extension CourseColorToken {
    var widgetColor: Color {
        switch self {
        case .cobalt: return Color(red: 0.22, green: 0.48, blue: 0.96)
        case .emerald: return Color(red: 0.14, green: 0.68, blue: 0.47)
        case .violet: return Color(red: 0.56, green: 0.36, blue: 0.94)
        case .amber: return Color(red: 0.90, green: 0.56, blue: 0.14)
        case .teal: return Color(red: 0.12, green: 0.64, blue: 0.68)
        case .rose: return Color(red: 0.88, green: 0.28, blue: 0.44)
        case .indigo: return Color(red: 0.34, green: 0.38, blue: 0.92)
        case .cyan: return Color(red: 0.12, green: 0.68, blue: 0.86)
        }
    }
}

private struct WidgetEmptyStateView: View {
    let state: WidgetEmptyState
    let compact: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Image(systemName: iconName)
                .font(compact ? .caption : .subheadline)
                .foregroundStyle(.secondary)
            Text(title)
                .font(compact ? .caption.weight(.semibold) : .subheadline.weight(.semibold))
                .lineLimit(2)
            if !compact {
                Text(subtitle)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .lineLimit(2)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }

    private var iconName: String {
        switch state {
        case .allCaughtUp: return "checkmark.circle.fill"
        case .noUpcomingDeadlines: return "calendar.badge.checkmark"
        case .noUnreadUpdates: return "bell.slash"
        case .noAvailableGrade: return "lock.shield"
        case .noAvailableCourses: return "books.vertical"
        case .unavailableSelectedCourse: return "questionmark.folder"
        case .missingOrOutdatedSnapshot: return "arrow.clockwise.icloud"
        }
    }

    private var title: String {
        switch state {
        case .allCaughtUp: return "All Caught Up"
        case .noUpcomingDeadlines: return "No Upcoming Deadlines"
        case .noUnreadUpdates: return "No Unread Updates"
        case .noAvailableGrade: return "Grade Unavailable"
        case .noAvailableCourses: return "No Courses"
        case .unavailableSelectedCourse: return "Select a Course"
        case .missingOrOutdatedSnapshot: return "Open Niku to Refresh"
        }
    }

    private var subtitle: String {
        switch state {
        case .allCaughtUp: return "Nothing due soon."
        case .noUpcomingDeadlines: return "No pending items in this scope."
        case .noUnreadUpdates: return "You're up to date."
        case .noAvailableGrade: return "Restricted or not yet published."
        case .noAvailableCourses: return "No active term courses."
        case .unavailableSelectedCourse: return "Edit widget to choose a course."
        case .missingOrOutdatedSnapshot: return "Widget data needs a fresh sync."
        }
    }
}

// MARK: - 1. Daily Summary Widget

public struct DailySummaryProvider: AppIntentTimelineProvider {
    public init() {}

    public func placeholder(in context: Context) -> NikuWidgetEntry {
        NikuWidgetEntry(date: Date(), snapshot: WidgetSnapshotStore().loadSnapshot(), options: WidgetConfigurationOptions())
    }

    public func snapshot(for configuration: DailySummaryWidgetIntent, in context: Context) async -> NikuWidgetEntry {
        NikuWidgetEntry(
            date: Date(),
            snapshot: WidgetSnapshotStore().loadSnapshot(),
            options: WidgetConfigurationOptions(courseId: configuration.course?.id)
        )
    }

    public func timeline(for configuration: DailySummaryWidgetIntent, in context: Context) async -> Timeline<NikuWidgetEntry> {
        buildTimeline(options: WidgetConfigurationOptions(courseId: configuration.course?.id))
    }
}

public struct DailySummaryWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: NikuWidgetEntry

    public var body: some View {
        let state = WidgetProjection.dailySummary(
            snapshot: entry.snapshot,
            options: entry.options,
            context: WidgetRenderContext(isLockScreen: isLockScreenFamily(family), now: entry.date)
        )
        Group {
            switch family {
            case .accessoryCircular:
                if let summary = state.summary {
                    let due = summary.overdueCount + summary.dueTodayCount
                    VStack(spacing: 1) {
                        Text("\(due)")
                            .font(.system(.title3, design: .rounded).bold())
                        Text("DUE")
                            .font(.system(size: 9, weight: .semibold))
                    }
                } else {
                    Image(systemName: "checkmark.circle")
                }
            case .accessoryRectangular:
                if let summary = state.summary {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(state.scopedCourseCode ?? "Niku Today")
                            .font(.caption2.bold())
                        if state.emptyState == .allCaughtUp {
                            Text("All caught up • \(summary.completedTodayCount) done")
                                .font(.caption)
                        } else {
                            Text("\(summary.overdueCount) overdue • \(summary.dueTodayCount) today")
                                .font(.caption)
                            Text("\(summary.dueThisWeekCount) week • \(summary.completedTodayCount) done")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                    }
                } else {
                    Text("Open Niku to sync")
                        .font(.caption)
                }
            case .accessoryInline:
                if let summary = state.summary {
                    Text("\(summary.dueTodayCount) due today • \(summary.completedTodayCount) done")
                } else {
                    Text("Niku")
                }
            default:
                if let summary = state.summary {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text(state.scopedCourseCode ?? "Daily Summary")
                                .font(.caption.bold())
                                .foregroundStyle(.secondary)
                            Spacer()
                            Image(systemName: state.emptyState == .allCaughtUp ? "checkmark.circle.fill" : "calendar")
                                .font(.caption)
                                .foregroundStyle(state.emptyState == .allCaughtUp ? .green : .blue)
                        }
                        if state.emptyState == .allCaughtUp {
                            Text("All Caught Up")
                                .font(.headline)
                            Text("\(summary.completedTodayCount) completed today")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        } else {
                            HStack(spacing: 10) {
                                statPill(title: "Overdue", count: summary.overdueCount, tint: .red)
                                statPill(title: "Today", count: summary.dueTodayCount, tint: .orange)
                                statPill(title: "Week", count: summary.dueThisWeekCount, tint: .blue)
                                if family == .systemMedium {
                                    statPill(title: "Done", count: summary.completedTodayCount, tint: .green)
                                }
                            }
                            if family == .systemSmall {
                                Text("\(summary.completedTodayCount) completed today")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            } else if let agenda = state.nextAgendaItem {
                                Text("Next: \(agenda.title)")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                            }
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                } else {
                    WidgetEmptyStateView(state: state.emptyState ?? .missingOrOutdatedSnapshot, compact: family == .systemSmall)
                }
            }
        }
        .widgetURL(URL(string: state.deepLink))
        .containerBackground(.fill.tertiary, for: .widget)
    }

    private func statPill(title: String, count: Int, tint: Color) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text("\(count)")
                .font(.title3.bold())
                .foregroundStyle(count > 0 ? tint : .primary)
            Text(title)
                .font(.system(size: 10, weight: .medium))
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

public struct DailySummaryWidget: Widget {
    public let kind = "NikuDailySummaryWidget"
    public init() {}

    public var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: kind, intent: DailySummaryWidgetIntent.self, provider: DailySummaryProvider()) { entry in
            DailySummaryWidgetView(entry: entry)
        }
        .configurationDisplayName("Daily Summary")
        .description("Overdue, today, week, and completed counts.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

// MARK: - 2. Next Deadline Widget

public struct NextDeadlineProvider: AppIntentTimelineProvider {
    public init() {}

    public func placeholder(in context: Context) -> NikuWidgetEntry {
        NikuWidgetEntry(date: Date(), snapshot: WidgetSnapshotStore().loadSnapshot(), options: WidgetConfigurationOptions())
    }

    public func snapshot(for configuration: NextDeadlineWidgetIntent, in context: Context) async -> NikuWidgetEntry {
        NikuWidgetEntry(
            date: Date(),
            snapshot: WidgetSnapshotStore().loadSnapshot(),
            options: WidgetConfigurationOptions(courseId: configuration.course?.id)
        )
    }

    public func timeline(for configuration: NextDeadlineWidgetIntent, in context: Context) async -> Timeline<NikuWidgetEntry> {
        buildTimeline(options: WidgetConfigurationOptions(courseId: configuration.course?.id))
    }
}

public struct NextDeadlineWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: NikuWidgetEntry

    public var body: some View {
        let state = WidgetProjection.nextDeadline(
            snapshot: entry.snapshot,
            options: entry.options,
            context: WidgetRenderContext(isLockScreen: isLockScreenFamily(family), now: entry.date)
        )
        Group {
            switch family {
            case .accessoryCircular:
                if let item = state.item {
                    VStack(spacing: 1) {
                        Image(systemName: "clock.badge.exclamationmark")
                            .font(.caption)
                        Text(item.courseCode)
                            .font(.system(size: 9, weight: .bold))
                            .lineLimit(1)
                    }
                } else {
                    Image(systemName: "checkmark.circle")
                }
            case .accessoryRectangular:
                if let item = state.item {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(item.courseCode)
                            .font(.caption2.bold())
                        Text(item.title)
                            .font(.caption.weight(.semibold))
                            .lineLimit(1)
                        Text(state.formattedDueText ?? "")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                } else {
                    Text("No upcoming deadlines")
                        .font(.caption)
                }
            case .accessoryInline:
                if let item = state.item {
                    Text("\(item.courseCode): \(state.formattedDueText ?? item.title)")
                } else {
                    Text("No deadlines")
                }
            default:
                if let item = state.item {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(spacing: 6) {
                            Text(item.courseCode)
                                .font(.caption2.bold())
                                .lineLimit(1)
                                .minimumScaleFactor(0.85)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background((item.courseColorToken ?? .cobalt).widgetColor.opacity(0.18), in: Capsule())
                            Spacer(minLength: 4)
                            if state.exactSameDueCount > 0 {
                                Text("+\(state.exactSameDueCount) more")
                                    .font(.caption2.bold())
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                                    .fixedSize(horizontal: true, vertical: false)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(Color.secondary.opacity(0.12), in: Capsule())
                            }
                        }
                        Text(item.title)
                            .font(family == .systemSmall ? .subheadline.bold() : .headline)
                            .lineLimit(2)
                        Spacer(minLength: 0)
                        Text(state.formattedDueText ?? "")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(item.dueAt < entry.date ? .red : .blue)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                } else {
                    WidgetEmptyStateView(state: state.emptyState ?? .noUpcomingDeadlines, compact: family == .systemSmall)
                }
            }
        }
        .widgetURL(URL(string: state.deepLink))
        .containerBackground(.fill.tertiary, for: .widget)
    }
}

public struct NextDeadlineWidget: Widget {
    public let kind = "NikuNextDeadlineWidget"
    public init() {}

    public var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: kind, intent: NextDeadlineWidgetIntent.self, provider: NextDeadlineProvider()) { entry in
            NextDeadlineWidgetView(entry: entry)
        }
        .configurationDisplayName("Next Deadline")
        .description("Your nearest unfinished deadline.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

// MARK: - 3. Upcoming Deadlines Widget

public struct UpcomingDeadlinesProvider: AppIntentTimelineProvider {
    public init() {}

    public func placeholder(in context: Context) -> NikuWidgetEntry {
        NikuWidgetEntry(date: Date(), snapshot: WidgetSnapshotStore().loadSnapshot(), options: WidgetConfigurationOptions())
    }

    public func snapshot(for configuration: UpcomingDeadlinesWidgetIntent, in context: Context) async -> NikuWidgetEntry {
        NikuWidgetEntry(
            date: Date(),
            snapshot: WidgetSnapshotStore().loadSnapshot(),
            options: WidgetConfigurationOptions(
                courseId: configuration.course?.id,
                includeCompleted: configuration.includeCompleted
            )
        )
    }

    public func timeline(for configuration: UpcomingDeadlinesWidgetIntent, in context: Context) async -> Timeline<NikuWidgetEntry> {
        buildTimeline(options: WidgetConfigurationOptions(
            courseId: configuration.course?.id,
            includeCompleted: configuration.includeCompleted
        ))
    }
}

public struct UpcomingDeadlinesWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: NikuWidgetEntry

    public var body: some View {
        let limit = family == .systemLarge ? 6 : (family == .systemMedium ? 3 : 2)
        let state = WidgetProjection.upcomingDeadlines(
            snapshot: entry.snapshot,
            options: entry.options,
            context: WidgetRenderContext(isLockScreen: false, now: entry.date),
            limit: limit
        )
        VStack(alignment: .leading, spacing: 6) {
            Text(state.scopedCourseCode.map { "\($0) Deadlines" } ?? "Upcoming Deadlines")
                .font(.caption.bold())
                .foregroundStyle(.secondary)
            if state.items.isEmpty {
                WidgetEmptyStateView(state: state.emptyState ?? .noUpcomingDeadlines, compact: family == .systemSmall)
            } else {
                ForEach(state.items) { item in
                    Link(destination: URL(string: item.deepLink) ?? URL(string: state.headerDeepLink)!) {
                        HStack(spacing: 6) {
                            RoundedRectangle(cornerRadius: 2)
                                .fill((item.courseColorToken ?? .cobalt).widgetColor)
                                .frame(width: 3, height: 22)
                            VStack(alignment: .leading, spacing: 1) {
                                Text(item.title)
                                    .font(.caption.weight(.semibold))
                                    .strikethrough(item.isCompleted)
                                    .lineLimit(1)
                                Text("\(item.courseCode) • \(WidgetFormatting.deadlineText(dueAt: item.dueAt, now: entry.date, isCompleted: item.isCompleted))")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                            }
                            Spacer(minLength: 0)
                        }
                    }
                }
                Spacer(minLength: 0)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .widgetURL(URL(string: state.headerDeepLink))
        .containerBackground(.fill.tertiary, for: .widget)
    }
}

public struct UpcomingDeadlinesWidget: Widget {
    public let kind = "NikuUpcomingDeadlinesWidget"
    public init() {}

    public var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: kind, intent: UpcomingDeadlinesWidgetIntent.self, provider: UpcomingDeadlinesProvider()) { entry in
            UpcomingDeadlinesWidgetView(entry: entry)
        }
        .configurationDisplayName("Upcoming Deadlines")
        .description("Upcoming coursework deadlines across your courses.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

// MARK: - 4. Individual Course Widget

public struct IndividualCourseProvider: AppIntentTimelineProvider {
    public init() {}

    public func placeholder(in context: Context) -> NikuWidgetEntry {
        NikuWidgetEntry(date: Date(), snapshot: WidgetSnapshotStore().loadSnapshot(), options: WidgetConfigurationOptions())
    }

    public func snapshot(for configuration: IndividualCourseWidgetIntent, in context: Context) async -> NikuWidgetEntry {
        NikuWidgetEntry(
            date: Date(),
            snapshot: WidgetSnapshotStore().loadSnapshot(),
            options: WidgetConfigurationOptions(
                courseId: configuration.course?.id,
                includeCompleted: configuration.includeCompleted
            )
        )
    }

    public func timeline(for configuration: IndividualCourseWidgetIntent, in context: Context) async -> Timeline<NikuWidgetEntry> {
        buildTimeline(options: WidgetConfigurationOptions(
            courseId: configuration.course?.id,
            includeCompleted: configuration.includeCompleted
        ))
    }
}

public struct IndividualCourseWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: NikuWidgetEntry

    public var body: some View {
        let limit = family == .systemLarge ? 4 : (family == .systemMedium ? 2 : 1)
        let state = WidgetProjection.individualCourse(
            snapshot: entry.snapshot,
            options: entry.options,
            context: WidgetRenderContext(isLockScreen: false, now: entry.date),
            deadlineLimit: limit
        )
        Group {
            if let course = state.course {
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text(course.code)
                            .font(.caption.bold())
                            .foregroundStyle(course.colorToken.widgetColor)
                        Spacer()
                        if let gradeText = state.displayGradeText {
                            Text(gradeText)
                                .font(.caption.bold())
                        } else {
                            Text("No Grade")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                    }
                    Text(course.name)
                        .font(.subheadline.bold())
                        .lineLimit(1)
                    if state.deadlines.isEmpty {
                        Text("No upcoming deadlines")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(state.deadlines) { item in
                            Link(destination: URL(string: item.deepLink) ?? URL(string: state.deepLink)!) {
                                HStack {
                                    Text(item.title)
                                        .font(.caption)
                                        .lineLimit(1)
                                    Spacer()
                                    Text(WidgetFormatting.deadlineText(dueAt: item.dueAt, now: entry.date, isCompleted: item.isCompleted))
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                }
                            }
                        }
                    }
                    Spacer(minLength: 0)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            } else {
                WidgetEmptyStateView(state: state.emptyState ?? .unavailableSelectedCourse, compact: family == .systemSmall)
            }
        }
        .widgetURL(URL(string: state.deepLink))
        .containerBackground(.fill.tertiary, for: .widget)
    }
}

public struct IndividualCourseWidget: Widget {
    public let kind = "NikuIndividualCourseWidget"
    public init() {}

    public var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: kind, intent: IndividualCourseWidgetIntent.self, provider: IndividualCourseProvider()) { entry in
            IndividualCourseWidgetView(entry: entry)
        }
        .configurationDisplayName("Course Overview")
        .description("Grade and upcoming deadlines for a selected course.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

// MARK: - 5. Updates Widget

public struct UpdatesProvider: AppIntentTimelineProvider {
    public init() {}

    public func placeholder(in context: Context) -> NikuWidgetEntry {
        NikuWidgetEntry(date: Date(), snapshot: WidgetSnapshotStore().loadSnapshot(), options: WidgetConfigurationOptions())
    }

    public func snapshot(for configuration: UpdatesWidgetIntent, in context: Context) async -> NikuWidgetEntry {
        NikuWidgetEntry(
            date: Date(),
            snapshot: WidgetSnapshotStore().loadSnapshot(),
            options: WidgetConfigurationOptions(
                courseId: configuration.course?.id,
                unreadOnly: configuration.unreadOnly
            )
        )
    }

    public func timeline(for configuration: UpdatesWidgetIntent, in context: Context) async -> Timeline<NikuWidgetEntry> {
        buildTimeline(options: WidgetConfigurationOptions(
            courseId: configuration.course?.id,
            unreadOnly: configuration.unreadOnly
        ))
    }
}

public struct UpdatesWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: NikuWidgetEntry

    public var body: some View {
        let limit = family == .systemLarge ? 5 : (family == .systemMedium ? 3 : 2)
        let state = WidgetProjection.updates(
            snapshot: entry.snapshot,
            options: entry.options,
            context: WidgetRenderContext(isLockScreen: isLockScreenFamily(family), now: entry.date),
            limit: limit
        )
        Group {
            switch family {
            case .accessoryCircular:
                VStack(spacing: 1) {
                    Text("\(state.unreadCount)")
                        .font(.system(.title3, design: .rounded).bold())
                    Text("NEW")
                        .font(.system(size: 9, weight: .semibold))
                }
            case .accessoryInline:
                Text(state.unreadCount == 0 ? "No unread updates" : "\(state.unreadCount) unread updates")
            default:
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text(state.scopedCourseCode.map { "\($0) Updates" } ?? "Updates")
                            .font(.caption.bold())
                            .foregroundStyle(.secondary)
                        Spacer()
                        if state.unreadCount > 0 {
                            Text("\(state.unreadCount) unread")
                                .font(.caption2.bold())
                                .foregroundStyle(.blue)
                        }
                    }
                    if state.items.isEmpty {
                        WidgetEmptyStateView(state: state.emptyState ?? .noUnreadUpdates, compact: family == .systemSmall)
                    } else {
                        ForEach(state.items) { row in
                            Link(destination: URL(string: row.deepLink) ?? URL(string: state.headerDeepLink)!) {
                                HStack(spacing: 6) {
                                    Circle()
                                        .fill(row.isUnread ? row.courseColorToken.widgetColor : .secondary.opacity(0.4))
                                        .frame(width: 6, height: 6)
                                    VStack(alignment: .leading, spacing: 1) {
                                        Text(row.displayTitle)
                                            .font(.caption.weight(row.isUnread ? .semibold : .regular))
                                            .lineLimit(1)
                                        Text(row.courseCode)
                                            .font(.caption2)
                                            .foregroundStyle(.secondary)
                                    }
                                    Spacer(minLength: 0)
                                }
                            }
                        }
                        Spacer(minLength: 0)
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            }
        }
        .widgetURL(URL(string: state.headerDeepLink))
        .containerBackground(.fill.tertiary, for: .widget)
    }
}

public struct UpdatesWidget: Widget {
    public let kind = "NikuUpdatesWidget"
    public init() {}

    public var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: kind, intent: UpdatesWidgetIntent.self, provider: UpdatesProvider()) { entry in
            UpdatesWidgetView(entry: entry)
        }
        .configurationDisplayName("Updates")
        .description("Unread academic updates and announcements.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .accessoryCircular, .accessoryInline])
    }
}

// MARK: - Bundle

@main
public struct NikuWidgetBundle: WidgetBundle {
    public init() {}

    public var body: some Widget {
        DailySummaryWidget()
        NextDeadlineWidget()
        UpcomingDeadlinesWidget()
        IndividualCourseWidget()
        UpdatesWidget()
        if #available(iOS 18.0, *) {
            SearchNikuControlWidget()
            NewTaskControlWidget()
        }
    }
}
#endif
