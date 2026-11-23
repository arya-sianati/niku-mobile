#if canImport(SwiftUI)
import SwiftUI

public struct CourseActivitiesView: View {
    public let store: NikuStore
    public let course: Course
    public let filter: CourseActivityFilter

    public init(store: NikuStore, course: Course, filter: CourseActivityFilter = .all) {
        self.store = store
        self.course = course
        self.filter = filter
    }

    public var body: some View {
        let activities = store.courseActivities(forCourseId: course.id, filter: filter)
        let accent = store.courseColor(for: course.id).color

        VStack(spacing: 0) {
            if activities.isEmpty {
                Spacer()
                VStack(spacing: 8) {
                    Image(systemName: "checklist")
                        .font(.largeTitle)
                        .foregroundStyle(.secondary)
                    Text("No Matching Activities")
                        .font(.headline)
                    Text("Try selecting \"All Activities\" from the course options menu.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .padding(24)
                Spacer()
            } else {
                List(activities) { item in
                    NavigationLink(value: store.routeForActivity(taskId: item.id)) {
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
                .refreshable {
                    await store.synchronize(force: true)
                }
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
