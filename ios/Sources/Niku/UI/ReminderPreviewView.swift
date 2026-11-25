#if canImport(SwiftUI)
import SwiftUI

public struct ReminderPreviewView: View {
    public let store: NikuStore

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var previewBannerRequest: PlannedNotificationRequest?
    @State private var showLockScreenRedacted = false

    public init(store: NikuStore) {
        self.store = store
    }

    public var body: some View {
        let planned = store.plannedNotifications
        let settings = store.persistedState.notificationSettings

        List {
            if let previewBannerRequest {
                Section("Interactive Local Demo Notification") {
                    demoBannerCard(request: previewBannerRequest)
                }
            }

            Section {
                LabeledContent("Master Status", value: settings.masterEnabled ? "Enabled" : "Disabled")
                LabeledContent(
                    "Morning Summary",
                    value: settings.morningSummaryEnabled
                        ? formatTime(hour: settings.morningSummaryHour, minute: settings.morningSummaryMinute)
                        : "Off"
                )
                LabeledContent(
                    "Grouping",
                    value: settings.groupSimultaneousReminders ? "Coalesce Same Due/Fire" : "Individual"
                )
                if settings.quietHoursEnabled {
                    let start = formatTime(hour: settings.quietHoursStartHour, minute: settings.quietHoursStartMinute)
                    let end = formatTime(hour: settings.quietHoursEndHour, minute: settings.quietHoursEndMinute)
                    LabeledContent("Quiet Hours", value: "\(start) – \(end)")
                } else {
                    LabeledContent("Quiet Hours", value: "Disabled")
                }
                Toggle("Preview Lock Screen Privacy", isOn: $showLockScreenRedacted)
            } header: {
                Text("Scheduler Rules")
            }

            Section("Planned OS Notifications (\(planned.count))") {
                if planned.isEmpty {
                    Text("No upcoming notifications scheduled.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(planned) { item in
                        let display = ReminderEngine.lockScreenContent(
                            for: item,
                            hideSensitive: showLockScreenRedacted && settings.hideSensitiveLockScreenDetails
                        )
                        VStack(alignment: .leading, spacing: 6) {
                            HStack {
                                Text(display.title)
                                    .font(.subheadline.weight(.semibold))
                                Spacer()
                                statusPill(for: item)
                            }
                            Text(display.body)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            Text("Fires: \(NikuDateFormatter.shortDateTime(item.fireDate))")
                                .font(.caption.weight(.medium))
                                .foregroundStyle(item.adjustedForQuietHours ? CourseColorToken.amber.textColor : CourseColorToken.cobalt.textColor)
                            if let dueDate = item.dueDate {
                                Text("Due: \(NikuDateFormatter.shortDateTime(dueDate))")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                            Button("Preview Demo Notification") {
                                store.triggerHaptic(.lightInteraction)
                                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                    previewBannerRequest = item
                                }
                            }
                            .font(.caption.weight(.semibold))
                            .padding(.top, 2)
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
    private func demoBannerCard(request: PlannedNotificationRequest) -> some View {
        let settings = store.persistedState.notificationSettings
        let display = ReminderEngine.lockScreenContent(
            for: request,
            hideSensitive: showLockScreenRedacted && settings.hideSensitiveLockScreenDetails
        )
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Image(systemName: request.isImportant ? "exclamationmark.triangle.fill" : "bell.badge.fill")
                    .foregroundStyle(request.isImportant ? CourseColorToken.amber.color : CourseColorToken.cobalt.color)
                Text("Niku")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.secondary)
                Spacer()
                Text("Preview")
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(.secondary)
                Button("Dismiss") {
                    withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                        previewBannerRequest = nil
                    }
                }
                .font(.caption2)
            }
            Text(display.title)
                .font(.subheadline.weight(.semibold))
            Text(display.body)
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .padding(.vertical, 4)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Demo notification preview: \(display.title)")
    }

    @ViewBuilder
    private func statusPill(for item: PlannedNotificationRequest) -> some View {
        let label: String = {
            if item.adjustedForQuietHours { return "Quiet-Adjusted" }
            switch item.kind {
            case .morningSummary: return "Summary"
            case .groupedDeadline: return "Grouped"
            case .snoozedReminder: return "Snoozed"
            case .classReminder: return "Class"
            case .deadlineReminder: return item.isImportant ? "Important" : "Scheduled"
            }
        }()
        let color: Color = item.adjustedForQuietHours || item.isImportant
            ? CourseColorToken.amber.color
            : CourseColorToken.emerald.color
        let textColor: Color = item.adjustedForQuietHours || item.isImportant
            ? CourseColorToken.amber.textColor
            : CourseColorToken.emerald.textColor

        Text(label)
            .font(.caption2.weight(.semibold))
            .padding(.horizontal, 7)
            .padding(.vertical, 3)
            .background(color.opacity(0.15))
            .foregroundStyle(textColor)
            .clipShape(Capsule())
    }

    private func formatTime(hour: Int, minute: Int) -> String {
        var comps = store.calendar.dateComponents([.year, .month, .day], from: store.referenceDate)
        comps.hour = hour
        comps.minute = minute
        let date = store.calendar.date(from: comps) ?? store.referenceDate
        return NikuDateFormatter.timeOnly(date)
    }
}
#endif
