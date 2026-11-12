#if canImport(SwiftUI)
import SwiftUI

public struct ReminderPreviewView: View {
    public let store: NikuStore

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var previewBannerTask: ScheduledReminderPreview?

    public init(store: NikuStore) {
        self.store = store
    }

    public var body: some View {
        let previews = store.reminderPreviews
        let settings = store.persistedState.notificationSettings

        List {
            if let previewBannerTask {
                Section("Interactive Local Demo Notification") {
                    demoBannerCard(preview: previewBannerTask)
                }
            }

            Section {
                LabeledContent("Preferred Time", value: formatTime(hour: settings.preferredReminderHour, minute: settings.preferredReminderMinute))
                if settings.quietHoursEnabled {
                    let start = formatTime(hour: settings.quietHoursStartHour, minute: settings.quietHoursStartMinute)
                    let end = formatTime(hour: settings.quietHoursEndHour, minute: settings.quietHoursEndMinute)
                    LabeledContent("Quiet Hours", value: "\(start) – \(end)")
                } else {
                    LabeledContent("Quiet Hours", value: "Disabled")
                }
                Text("Reminders are always scheduled strictly before each task's deadline and shifted out of quiet hours.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            } header: {
                Text("Scheduler Rules")
            }

            Section("Computed Reminder Schedule (\(previews.count))") {
                if previews.isEmpty {
                    Text("No unfinished tasks to schedule.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(previews) { preview in
                        VStack(alignment: .leading, spacing: 6) {
                            HStack {
                                Text(preview.task.title)
                                    .font(.subheadline.weight(.semibold))
                                Spacer()
                                statusPill(for: preview.status)
                            }
                            Text("Due: \(NikuDateFormatter.shortDateTime(preview.task.dueDate))")
                                .font(.caption)
                                .foregroundStyle(.secondary)

                            switch preview.status {
                            case .scheduled(let fireDate, let adjusted, let note):
                                Text("Reminder: \(NikuDateFormatter.shortDateTime(fireDate))")
                                    .font(.caption.weight(.medium))
                                    .foregroundStyle(adjusted ? CourseColorToken.amber.textColor : CourseColorToken.cobalt.textColor)
                                Text(note)
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                                Button("Preview Demo Notification") {
                                    withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                        previewBannerTask = preview
                                    }
                                }
                                .font(.caption.weight(.semibold))
                                .padding(.top, 2)
                            case .skippedPastDeadline(let reason):
                                Text(reason)
                                    .font(.caption)
                                    .foregroundStyle(Color.red)
                            case .suppressed(let reason):
                                Text(reason)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .padding(.vertical, 4)
                    }
                }
            }
        }
        .navigationTitle("Reminder Preview")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }

    @ViewBuilder
    private func demoBannerCard(preview: ScheduledReminderPreview) -> some View {
        let accent = preview.task.courseColor?.color ?? CourseColorToken.cobalt.color
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Image(systemName: "bell.badge.fill")
                    .foregroundStyle(accent)
                Text("Niku • \(preview.task.courseCode)")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.secondary)
                Spacer()
                Text("Preview")
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(.secondary)
                Button("Dismiss") {
                    withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                        previewBannerTask = nil
                    }
                }
                .font(.caption2)
            }
            Text("Upcoming Deadline: \(preview.task.title)")
                .font(.subheadline.weight(.semibold))
            Text("Due \(NikuDateFormatter.deadlineLabel(for: preview.task.dueDate, relativeTo: store.referenceDate, isCompleted: false, calendar: store.calendar))")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .padding(.vertical, 4)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Demo notification preview for \(preview.task.title)")
    }

    @ViewBuilder
    private func statusPill(for status: ReminderStatus) -> some View {
        switch status {
        case .scheduled(_, let adjusted, _):
            Text(adjusted ? "Quiet-Adjusted" : "Scheduled")
                .font(.caption2.weight(.semibold))
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .background((adjusted ? CourseColorToken.amber.color : CourseColorToken.emerald.color).opacity(0.15))
                .foregroundStyle(adjusted ? CourseColorToken.amber.textColor : CourseColorToken.emerald.textColor)
                .clipShape(Capsule())
        case .skippedPastDeadline:
            Text("Past Deadline")
                .font(.caption2.weight(.semibold))
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .background(Color.red.opacity(0.14))
                .foregroundStyle(Color.red)
                .clipShape(Capsule())
        case .suppressed:
            Text("Suppressed")
                .font(.caption2.weight(.semibold))
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .background(NikuTheme.subtleFill)
                .foregroundStyle(.secondary)
                .clipShape(Capsule())
        }
    }

    private func formatTime(hour: Int, minute: Int) -> String {
        let comps = DateComponents(hour: hour, minute: minute)
        let date = store.calendar.date(from: comps) ?? store.referenceDate
        return date.formatted(.dateTime.hour().minute())
    }
}
#endif
