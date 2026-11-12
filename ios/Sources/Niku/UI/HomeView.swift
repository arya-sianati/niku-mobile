#if canImport(SwiftUI)
import SwiftUI

public struct HomeView: View {
    public let store: NikuStore
    @Binding public var selectedTab: AppTab
    @Binding public var path: NavigationPath

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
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
                // 1. Compact greeting + current date + discreet "Demo / Sample Data" pill
                headerSection

                // 2. Today summary
                todaySummarySection(remainingClassesCount: remainingClasses.count)

                // 3. Compact upcoming unfinished tasks prioritizing overdue & earliest deadlines
                upcomingTasksSection(tasks: upcomingTasks)

                // 4. Remaining classes today (auto-hides finished classes; hides ENTIRE section when 0 remain)
                if !remainingClasses.isEmpty {
                    remainingClassesSection(classes: remainingClasses)
                }

                // 5. Course shortcuts (compact colored cards, favorites first)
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

    private var headerSection: some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 3) {
                Text(greetingText)
                    .font(.title2.weight(.bold))
                Text(NikuDateFormatter.mediumDate(store.referenceDate))
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            Spacer()
            DemoModePill(label: store.config.demoIndicatorText)
        }
        .accessibilityElement(children: .combine)
    }

    private func todaySummarySection(remainingClassesCount: Int) -> some View {
        let overdue = store.overdueTasksCount
        let dueToday = store.tasksDueTodayCount
        let unread = store.unreadNotificationsCount

        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Today Summary")
                    .font(.headline)
                Spacer()
                Text(store.currentTerm?.name ?? "Fall 2026")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.secondary)
            }

            LazyVGrid(
                columns: [
                    GridItem(.flexible(), spacing: 10),
                    GridItem(.flexible(), spacing: 10),
                ],
                spacing: 10
            ) {
                summaryMetric(
                    value: "\(overdue)",
                    label: "Overdue",
                    tint: overdue > 0 ? Color.red : .secondary,
                    action: {
                        store.setPlannerSelectedSegment(.toDo)
                        selectedTab = .planner
                    }
                )
                summaryMetric(
                    value: "\(dueToday)",
                    label: "Due Today",
                    tint: dueToday > 0 ? CourseColorToken.amber.textColor : .secondary,
                    action: {
                        store.setPlannerSelectedSegment(.toDo)
                        selectedTab = .planner
                    }
                )
                summaryMetric(
                    value: "\(remainingClassesCount)",
                    label: "Classes Left",
                    tint: remainingClassesCount > 0 ? CourseColorToken.cobalt.textColor : .secondary,
                    action: {
                        store.jumpCalendarToToday()
                        store.setPlannerSelectedSegment(.calendar)
                        selectedTab = .planner
                    }
                )
                summaryMetric(
                    value: "\(unread)",
                    label: "Unread",
                    tint: unread > 0 ? CourseColorToken.violet.textColor : .secondary,
                    action: {
                        store.setUpdatesFilter(.unread)
                        selectedTab = .updates
                    }
                )
            }
        }
        .nikuCard()
    }

    private func summaryMetric(
        value: String,
        label: String,
        tint: Color,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(value)
                        .font(.title3.weight(.bold))
                        .foregroundStyle(tint)
                    Text(label)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(.secondary)
                        .lineLimit(2)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 4)
                Image(systemName: "chevron.right")
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(.tertiary)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 8)
            .frame(maxWidth: .infinity, minHeight: 50, alignment: .leading)
            .background(NikuTheme.subtleFill)
            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityHint("Opens \(label)")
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
                            onToggleManualCompletion: {
                                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                    store.toggleManualCompletion(itemId: task.id)
                                }
                            },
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
                                .frame(width: 5, height: 38)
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
                                    .frame(width: 10, height: 10)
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
                                    .background(colorToken.color.opacity(0.14))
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
}

private struct HomeTaskRow: View {
    let task: PlannerTaskItem
    let referenceDate: Date
    let calendar: Calendar
    let onToggleManualCompletion: () -> Void
    let onOpenDetail: () -> Void

    var body: some View {
        let token = task.courseColor ?? .amber
        let accentColor = token.color
        let accentTextColor = token.textColor
        let overdue = task.isOverdue(relativeTo: referenceDate)
        let isSubmitted = task.brightspaceStatus.isSubmitted
        let isDone = task.isCompletedForPlanner

        HStack(spacing: 10) {
            if isSubmitted {
                Image(systemName: "checkmark.seal.fill")
                    .font(.title3)
                    .foregroundStyle(CourseColorToken.emerald.textColor)
                    .frame(minWidth: 44, minHeight: 44)
                    .accessibilityLabel(task.brightspaceStatus.statusLabel)
            } else {
                Button(action: onToggleManualCompletion) {
                    Image(systemName: task.isManuallyCompleted ? "checkmark.circle.fill" : "circle")
                        .font(.title3)
                        .foregroundStyle(task.isManuallyCompleted ? CourseColorToken.emerald.textColor : Color.secondary)
                        .frame(minWidth: 44, minHeight: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(task.isManuallyCompleted ? "Unmark \(task.title) done" : "Mark \(task.title) done in Planner")
            }

            Button(action: onOpenDetail) {
                HStack(spacing: 10) {
                    RoundedRectangle(cornerRadius: 3, style: .continuous)
                        .fill(accentColor)
                        .frame(width: 4, height: 40)
                        .accessibilityHidden(true)

                    VStack(alignment: .leading, spacing: 4) {
                        Text(task.title)
                            .font(.subheadline.weight(.semibold))
                            .strikethrough(isDone)
                            .foregroundStyle(isDone ? .secondary : .primary)
                            .lineLimit(2)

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
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
        .nikuCard(padding: 12)
    }
}
#endif
