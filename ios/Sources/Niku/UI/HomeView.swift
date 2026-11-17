#if canImport(SwiftUI)
import SwiftUI

public struct HomeView: View {
    public let store: NikuStore
    @Binding public var selectedTab: AppTab
    @Binding public var path: NavigationPath

    @State private var selectedClassItem: CalendarClassAgendaItem?

    public init(store: NikuStore, selectedTab: Binding<AppTab>, path: Binding<NavigationPath>) {
        self.store = store
        self._selectedTab = selectedTab
        self._path = path
    }

    public var body: some View {
        let upcomingTasks = Array(store.prioritizedUpcomingTasks.prefix(5))
        let remainingClasses = store.remainingClassesToday
        let courseShortcuts = store.currentTermCourses

        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                // 1. Welcome Hero Card (ONLY greeting, date, and current time)
                welcomeHeroCard

                // 2. 4 Metric Cards: Overdue, Due Today, Classes Left, Completed Today
                metricsGridSection(remainingClassesCount: remainingClasses.count)

                // 3. Compact upcoming deadlines list (NO check circles on Home, full row taps to Task Detail)
                upcomingTasksSection(tasks: upcomingTasks)

                // 4. Remaining classes today (auto-hides when 0 remain)
                if !remainingClasses.isEmpty {
                    remainingClassesSection(classes: remainingClasses)
                }

                // 5. Course shortcuts (compact shortcuts with subtle course accents, favorites first, "See All" action)
                courseShortcutsSection(courses: courseShortcuts)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle("Home")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .sheet(item: $selectedClassItem) { classItem in
            ClassSessionDetailSheet(
                item: classItem,
                course: store.course(id: classItem.session.courseId),
                onOpenCourse: { courseId in
                    path.append(AppRoute.course(courseId: courseId, initialCategory: .overview))
                }
            )
        }
    }

    // MARK: - Sections

    /// Welcome Hero Card: ONLY greeting, date, and current time. Elegant surface, beautiful typography, subtle depth.
    /// Absolutely no grade charts or progress stats inside this card.
    private var welcomeHeroCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(greetingText)
                        .font(.system(.title2, design: .default, weight: .bold))
                        .foregroundStyle(.primary)

                    HStack(spacing: 6) {
                        Text(NikuDateFormatter.mediumDate(store.referenceDate))
                            .font(.subheadline.weight(.medium))
                            .foregroundStyle(.secondary)

                        Text("•")
                            .font(.subheadline)
                            .foregroundStyle(.tertiary)

                        HStack(spacing: 3) {
                            Image(systemName: "clock")
                                .font(.caption2)
                            Text(currentTimeText)
                                .font(.subheadline.weight(.medium))
                        }
                        .foregroundStyle(.secondary)
                    }
                }

                Spacer()

                DemoModePill(label: store.config.demoIndicatorText)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .nikuCard(padding: 16, cornerRadius: 16)
        .accessibilityElement(children: .combine)
    }

    /// 4 Metric Cards under hero: Overdue, Due Today, Classes Left, Completed Today.
    /// Neutral backgrounds, subtle meaningful accents, premium typography.
    private func metricsGridSection(remainingClassesCount: Int) -> some View {
        let overdue = store.overdueTasksCount
        let dueToday = store.tasksDueTodayCount
        let completedToday = store.completedTodayTasksCount

        return LazyVGrid(
            columns: [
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
                value: "\(remainingClassesCount)",
                label: "Classes Left",
                accentColor: remainingClassesCount > 0 ? CourseColorToken.cobalt.textColor : Color.primary,
                systemImage: remainingClassesCount > 0 ? "calendar" : nil,
                action: {
                    store.jumpCalendarToToday()
                    store.setPlannerSelectedSegment(.calendar)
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
                                path.append(AppRoute.taskDetail(taskId: task.id))
                            }
                        )
                    }
                }
            }
        }
    }

    private func remainingClassesSection(classes: [CalendarClassAgendaItem]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Remaining Classes Today")
                .font(.headline)

            VStack(spacing: 8) {
                ForEach(classes) { item in
                    Button {
                        selectedClassItem = item
                    } label: {
                        HStack(spacing: 12) {
                            RoundedRectangle(cornerRadius: 3, style: .continuous)
                                .fill(item.courseColor.color)
                                .frame(width: 4, height: 38)
                                .accessibilityHidden(true)

                            VStack(alignment: .leading, spacing: 3) {
                                HStack(spacing: 6) {
                                    Text(item.session.courseCode)
                                        .font(.subheadline.weight(.semibold))
                                    Text("• \(item.session.sessionType)")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Text(item.session.location)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }

                            Spacer()

                            VStack(alignment: .trailing, spacing: 2) {
                                Text(item.session.startTime.formatted(.dateTime.hour().minute()))
                                    .font(.subheadline.weight(.semibold))
                                Text("to \(item.session.endTime.formatted(.dateTime.hour().minute()))")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .nikuCard(padding: 12)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(item.session.courseCode) \(item.session.sessionType) at \(item.session.location)")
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
