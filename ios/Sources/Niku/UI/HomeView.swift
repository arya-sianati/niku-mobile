#if canImport(SwiftUI)
import SwiftUI

public struct HomeView: View {
    public let store: NikuStore
    @Binding public var selectedTab: AppTab
    @Binding public var path: NavigationPath

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var isCompactSearchVisible: Bool = false
    @State private var initialTopOffset: CGFloat?

    public init(store: NikuStore, selectedTab: Binding<AppTab>, path: Binding<NavigationPath>) {
        self.store = store
        self._selectedTab = selectedTab
        self._path = path
    }

    public var body: some View {
        let upcomingTasks = Array(store.prioritizedUpcomingTasks.prefix(5))
        let courseShortcuts = store.currentTermCourses

        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                SearchScrollProbe(coordinateSpaceName: "homeSearchScroll")

                SearchEntryBar {
                    store.openSearch(from: .home)
                }
                .opacity(isCompactSearchVisible ? 0 : 1)
                .allowsHitTesting(!isCompactSearchVisible)
                .accessibilityHidden(isCompactSearchVisible)

                // 1. Welcome Hero Card (greeting, date, current time, and freshness indicator)
                welcomeHeroCard

                // 2. 3 Metric Cards: Overdue, Due Today, Completed Today (elegant 3-column row)
                metricsGridSection

                // 3. Compact upcoming deadlines list
                upcomingTasksSection(tasks: upcomingTasks)

                // 4. Course shortcuts (compact shortcuts with subtle course accents, favorites first, "See All" action)
                courseShortcutsSection(courses: courseShortcuts)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .coordinateSpace(name: "homeSearchScroll")
        .onPreferenceChange(SearchScrollOffsetPreferenceKey.self) { offset in
            if initialTopOffset == nil {
                initialTopOffset = offset
            }
            let baseline = initialTopOffset ?? offset
            let scrolledDistance = baseline - offset
            let shouldShowCompact = isCompactSearchVisible ? (scrolledDistance > 24) : (scrolledDistance > 40)
            if shouldShowCompact != isCompactSearchVisible {
                withAnimation(NikuMotion.gentle(reduceMotion: reduceMotion)) {
                    isCompactSearchVisible = shouldShowCompact
                }
            }
        }
        .refreshable {
            await store.synchronize(force: true)
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle("Home")
        .toolbar {
            if isCompactSearchVisible {
                #if os(iOS)
                ToolbarItem(placement: .topBarTrailing) {
                    CompactSearchToolbarButton {
                        store.openSearch(from: .home)
                    }
                }
                #else
                ToolbarItem(placement: .primaryAction) {
                    CompactSearchToolbarButton {
                        store.openSearch(from: .home)
                    }
                }
                #endif
            }
        }
    }

    // MARK: - Sections

    /// Welcome Hero Card: clean greeting and date only (Section 9: Simple Native Hero).
    private var welcomeHeroCard: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(greetingText)
                        .font(.system(.title2, design: .rounded, weight: .bold))
                        .foregroundStyle(.primary)

                    Text(NikuDateFormatter.mediumDate(store.referenceDate))
                        .font(.system(.subheadline, design: .rounded, weight: .medium))
                        .foregroundStyle(.secondary)
                }

                Spacer()

                DemoModePill(label: store.config.demoIndicatorText)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .nikuCard(padding: 16, cornerRadius: 16)
        .accessibilityElement(children: .combine)
    }

    /// 3 Metric Cards under hero: Overdue, Due Today, Completed Today.
    /// Neutral backgrounds, subtle meaningful accents, 3-column elegant layout.
    private var metricsGridSection: some View {
        let overdue = store.overdueTasksCount
        let dueToday = store.tasksDueTodayCount
        let completedToday = store.completedTodayTasksCount

        return LazyVGrid(
            columns: [
                GridItem(.flexible(), spacing: 10),
                GridItem(.flexible(), spacing: 10),
                GridItem(.flexible(), spacing: 10),
            ],
            spacing: 10
        ) {
            MetricCard(
                value: "\(overdue)",
                label: "Overdue",
                accentColor: overdue > 0 ? Color.red : Color.primary,
                systemImage: overdue > 0 ? "exclamationmark.circle.fill" : nil,
                action: {
                    store.setPlannerSelectedSegment(.toDo)
                    selectedTab = .planner
                }
            )

            MetricCard(
                value: "\(dueToday)",
                label: "Due Today",
                accentColor: dueToday > 0 ? CourseColorToken.amber.textColor : Color.primary,
                systemImage: dueToday > 0 ? "clock.fill" : nil,
                action: {
                    store.setPlannerSelectedSegment(.toDo)
                    selectedTab = .planner
                }
            )

            MetricCard(
                value: "\(completedToday)",
                label: "Completed Today",
                accentColor: completedToday > 0 ? CourseColorToken.emerald.textColor : Color.primary,
                systemImage: completedToday > 0 ? "checkmark.circle.fill" : nil,
                action: {
                    store.setShowCompletedInPlanner(true)
                    store.setPlannerSelectedSegment(.toDo)
                    selectedTab = .planner
                }
            )
        }
    }

    private func upcomingTasksSection(tasks: [PlannerTaskItem]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Upcoming Deadlines")
                    .font(.headline)
                Spacer()
                Button("Open Planner") {
                    selectedTab = .planner
                }
                .font(.subheadline.weight(.medium))
            }

            if tasks.isEmpty {
                HStack(spacing: 10) {
                    Image(systemName: "checkmark.circle.fill")
                        .foregroundStyle(CourseColorToken.emerald.textColor)
                    Text("You are all caught up on upcoming deadlines.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .nikuCard()
            } else {
                VStack(spacing: 8) {
                    ForEach(tasks) { task in
                        HomeTaskRow(
                            task: task,
                            referenceDate: store.referenceDate,
                            calendar: store.calendar,
                            onOpenDetail: {
                                path.append(store.routeForActivity(taskId: task.id))
                            }
                        )
                    }
                }
            }
        }
    }

    private func courseShortcutsSection(courses: [Course]) -> some View {
        let columns = [
            GridItem(.flexible(), spacing: 10),
            GridItem(.flexible(), spacing: 10),
        ]

        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Courses")
                    .font(.headline)
                Spacer()
                Button("See All") {
                    selectedTab = .courses
                }
                .font(.subheadline.weight(.medium))
            }

            LazyVGrid(columns: columns, spacing: 10) {
                ForEach(courses) { course in
                    let colorToken = store.courseColor(for: course.id)
                    let isFav = store.isCourseFavorite(course.id)
                    NavigationLink(value: AppRoute.course(courseId: course.id, initialCategory: .overview)) {
                        VStack(alignment: .leading, spacing: 8) {
                            HStack {
                                Circle()
                                    .fill(colorToken.color)
                                    .frame(width: 9, height: 9)
                                    .accessibilityHidden(true)
                                Text(course.code)
                                    .font(.subheadline.weight(.bold))
                                    .foregroundStyle(.primary)
                                Spacer()
                                if isFav {
                                    Image(systemName: "star.fill")
                                        .font(.caption2)
                                        .foregroundStyle(CourseColorToken.amber.textColor)
                                        .accessibilityLabel("Favorite")
                                }
                            }

                            Text(course.title)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)

                            Spacer(minLength: 0)

                            HStack {
                                Text(course.letterGrade)
                                    .font(.caption.weight(.bold))
                                    .padding(.horizontal, 7)
                                    .padding(.vertical, 3)
                                    .background(colorToken.softBackgroundColor)
                                    .foregroundStyle(colorToken.textColor)
                                    .clipShape(Capsule())
                                Spacer()
                                Text(String(format: "%.1f%%", course.currentPercentage))
                                    .font(.caption2.weight(.medium))
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .frame(maxWidth: .infinity, minHeight: 96, alignment: .topLeading)
                        .nikuCard(padding: 12)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(course.code) \(course.title), grade \(course.letterGrade)")
                }
            }
        }
    }

    private var greetingText: String {
        let hour = store.calendar.component(.hour, from: store.referenceDate)
        let firstName = store.config.studentProfile.fullName.split(separator: " ").first.map(String.init) ?? "Jordan"
        if hour < 12 {
            return "Good morning, \(firstName)"
        } else if hour < 17 {
            return "Good afternoon, \(firstName)"
        } else {
            return "Good evening, \(firstName)"
        }
    }

    private var currentTimeText: String {
        store.referenceDate.formatted(date: .omitted, time: .shortened)
    }
}

private struct HomeTaskRow: View {
    let task: PlannerTaskItem
    let referenceDate: Date
    let calendar: Calendar
    let onOpenDetail: () -> Void

    var body: some View {
        let token = task.courseColor ?? .amber
        let accentColor = token.color
        let accentTextColor = token.textColor
        let overdue = task.isOverdue(relativeTo: referenceDate)
        let isDone = task.isCompletedForPlanner

        Button(action: onOpenDetail) {
            HStack(spacing: 12) {
                RoundedRectangle(cornerRadius: 3, style: .continuous)
                    .fill(accentColor)
                    .frame(width: 4, height: 38)
                    .accessibilityHidden(true)

                VStack(alignment: .leading, spacing: 4) {
                    Text(task.title)
                        .font(.subheadline.weight(.semibold))
                        .strikethrough(isDone)
                        .foregroundStyle(isDone ? .secondary : .primary)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)

                    HStack(spacing: 6) {
                        if !task.isPersonal {
                            Text(task.courseCode)
                                .font(.caption.weight(.medium))
                                .foregroundStyle(isDone ? .secondary : accentTextColor)
                            Text("•")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Text(NikuDateFormatter.deadlineLabel(
                            for: task.dueDate,
                            relativeTo: referenceDate,
                            isCompleted: isDone,
                            calendar: calendar
                        ))
                        .font(.caption)
                        .foregroundStyle(overdue ? Color.red : Color.secondary)
                    }
                }

                Spacer(minLength: 4)

                ActivityTypeBadge(type: task.type)

                Image(systemName: "chevron.right")
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(.tertiary)
            }
            .frame(minHeight: 44)
            .nikuCard(padding: 12)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
#endif
