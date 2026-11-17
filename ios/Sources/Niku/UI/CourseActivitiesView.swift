#if canImport(SwiftUI)
import SwiftUI

public struct CourseActivitiesView: View {
    public let store: NikuStore
    public let course: Course

    @State private var selectedFilter: CourseActivityFilter = .all

    public init(store: NikuStore, course: Course) {
        self.store = store
        self.course = course
    }

    public var body: some View {
        let activities = store.courseActivities(forCourseId: course.id, filter: selectedFilter)
        let accent = store.courseColor(for: course.id).color

        VStack(spacing: 0) {
            HStack(spacing: 8) {
                Menu {
                    Picker("Activity Filter", selection: $selectedFilter) {
                        ForEach(CourseActivityFilter.allCases) { filter in
                            Text(filter.displayName).tag(filter)
                        }
                    }
                } label: {
                    Label("Filter: \(selectedFilter.displayName)", systemImage: "line.3.horizontal.decrease.circle")
                        .font(.subheadline.weight(.semibold))
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(NikuTheme.subtleFill)
                        .clipShape(Capsule())
                }
                .accessibilityLabel("Filter activities: \(selectedFilter.displayName)")

                Spacer()

                NavigationLink(value: AppRoute.courseDiscussions(courseId: course.id)) {
                    Label("Discussions", systemImage: "bubble.left.and.bubble.right.fill")
                        .font(.caption.weight(.semibold))
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(accent.opacity(0.12))
                        .foregroundStyle(accent)
                        .clipShape(Capsule())
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Open \(course.code) discussions")
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .background(NikuTheme.cardBackground.opacity(0.6))

            if activities.isEmpty {
                Spacer()
                VStack(spacing: 8) {
                    Image(systemName: "checklist")
                        .font(.largeTitle)
                        .foregroundStyle(.secondary)
                    Text("No Matching Activities")
                        .font(.headline)
                    Text("Try selecting \"All Activities\" from the filter menu.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .padding(24)
                Spacer()
            } else {
                List(activities) { item in
                    NavigationLink(value: AppRoute.taskDetail(taskId: item.id)) {
                        CourseActivityRow(
                            item: item,
                            accent: accent,
                            referenceDate: store.referenceDate,
                            calendar: store.calendar
                        )
                    }
                }
                #if os(iOS)
                .listStyle(.insetGrouped)
                #endif
            }
        }
    }
}

private struct CourseActivityRow: View {
    let item: PlannerTaskItem
    let accent: Color
    let referenceDate: Date
    let calendar: Calendar

    var body: some View {
        let isCompleted = item.isCompletedForPlanner
        let isOverdue = item.isOverdue(relativeTo: referenceDate)

        HStack(spacing: 12) {
            RoundedRectangle(cornerRadius: 3, style: .continuous)
                .fill(isCompleted ? Color.secondary.opacity(0.45) : accent)
                .frame(width: 5, height: 42)
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(item.title)
                        .font(.subheadline.weight(isCompleted ? .medium : .semibold))
                        .strikethrough(isCompleted)
                        .foregroundStyle(isCompleted ? .secondary : .primary)
                        .lineLimit(2)
                    Spacer(minLength: 4)
                    ActivityTypeBadge(type: item.type)
                }

                HStack(spacing: 6) {
                    Text(NikuDateFormatter.deadlineLabel(
                        for: item.dueDate,
                        relativeTo: referenceDate,
                        isCompleted: isCompleted,
                        calendar: calendar
                    ))
                    .font(.caption)
                    .foregroundStyle(isOverdue ? Color.red : Color.secondary)

                    if item.brightspaceStatus.isSubmitted {
                        Text("• \(item.brightspaceStatus.statusLabel)")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(CourseColorToken.emerald.textColor)
                    } else if item.isManuallyCompleted {
                        Text("• Done in Planner")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
        }
        .opacity(isCompleted ? 0.65 : 1.0)
        .padding(.vertical, 3)
    }
}
#endif
