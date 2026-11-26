#if canImport(SwiftUI)
import SwiftUI
#if canImport(UIKit) && os(iOS)
import UIKit
#endif

public struct NotificationsSettingsView: View {
    public let store: NikuStore

    @State private var authState: NotificationAuthorizationState = .unavailable
    @State private var isRequestingAuth = false
    @State private var editingType: ActivityType? = nil

    public init(store: NikuStore) {
        self.store = store
    }

    public var body: some View {
        let settings = store.persistedState.notificationSettings

        Form {
            // 1. Master Toggle & OS Permission
            Section {
                Toggle("Enable Notifications", isOn: Binding(
                    get: { settings.masterEnabled },
                    set: { enabled in
                        store.updateNotificationSettings { $0.masterEnabled = enabled }
                        store.triggerHaptic(.selection)
                    }
                ))

                LabeledContent("System Permission", value: authState.displayName)

                if authState == .notDetermined {
                    Button(isRequestingAuth ? "Requesting..." : "Allow Notifications") {
                        isRequestingAuth = true
                        store.triggerHaptic(.lightInteraction)
                        Task {
                            let granted = await store.requestNotificationPermission()
                            authState = await store.notificationAuthorizationStatus()
                            isRequestingAuth = false
                            store.triggerHaptic(granted ? .success : .warning)
                        }
                    }
                    .disabled(isRequestingAuth)
                } else if authState == .denied {
                    #if canImport(UIKit) && os(iOS)
                    Button("Open System Settings") {
                        store.triggerHaptic(.lightInteraction)
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    }
                    #endif
                }
            } header: {
                Text("Notifications")
            } footer: {
                Text("Turning off notifications cancels all pending scheduled reminders. Notification sounds follow your device Ring/Silent and Focus settings.")
            }

            // Dependent Controls
            Group {
                // 2. Morning Academic Summary
                Section {
                    Toggle("Morning Academic Summary", isOn: Binding(
                        get: { settings.morningSummaryEnabled },
                        set: { enabled in
                            store.updateNotificationSettings { $0.morningSummaryEnabled = enabled }
                            store.triggerHaptic(.selection)
                        }
                    ))

                    if settings.morningSummaryEnabled {
                        DatePicker(
                            "Summary Time",
                            selection: timeBinding(hour: settings.morningSummaryHour, minute: settings.morningSummaryMinute) { h, m in
                                store.updateNotificationSettings {
                                    $0.morningSummaryHour = h
                                    $0.morningSummaryMinute = m
                                    $0.preferredReminderHour = h
                                    $0.preferredReminderMinute = m
                                }
                            },
                            displayedComponents: .hourAndMinute
                        )
                    }
                } header: {
                    Text("Daily Summary")
                } footer: {
                    Text("Summarizes unfinished overdue, due today, and upcoming 7-day tasks. Automatically skipped if nothing needs attention.")
                }

                // 3. Academic Deadline Reminders & Per-Type Offsets
                Section {
                    Toggle("Deadline Reminders", isOn: Binding(
                        get: { settings.deadlineRemindersEnabled },
                        set: { enabled in
                            store.updateNotificationSettings { $0.deadlineRemindersEnabled = enabled }
                            store.triggerHaptic(.selection)
                        }
                    ))

                    if settings.deadlineRemindersEnabled {
                        Toggle("Group Simultaneous Deadlines", isOn: Binding(
                            get: { settings.groupSimultaneousReminders },
                            set: { enabled in
                                store.updateNotificationSettings { $0.groupSimultaneousReminders = enabled }
                                store.triggerHaptic(.selection)
                            }
                        ))

                        ForEach(ActivityType.allCases, id: \.self) { type in
                            Button {
                                store.triggerHaptic(.lightInteraction)
                                editingType = type
                            } label: {
                                HStack {
                                    Text(type.displayName)
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    Text(offsetSummary(for: settings.offsets(for: type)))
                                        .font(.subheadline)
                                        .foregroundStyle(.secondary)
                                    Image(systemName: "chevron.right")
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(.tertiary)
                                }
                            }
                        }
                    }
                } header: {
                    Text("Deadline Reminders")
                } footer: {
                    Text("Exams and Projects use time-sensitive priority. Overdue tasks appear only in the Morning Summary.")
                }

                // 4. Academic Updates & Per-Course Preferences
                Section {
                    Picker("Updates Scope", selection: Binding(
                        get: { settings.importanceFilter },
                        set: { filter in
                            store.updateNotificationSettings { $0.importanceFilter = filter }
                            store.triggerHaptic(.selection)
                        }
                    )) {
                        ForEach(NotificationImportanceFilter.allCases) { mode in
                            Text(mode.displayName).tag(mode)
                        }
                    }

                    Toggle("Grades & Feedback", isOn: Binding(
                        get: { settings.updatesGradesEnabled },
                        set: { enabled in
                            store.updateNotificationSettings { $0.updatesGradesEnabled = enabled }
                            store.triggerHaptic(.selection)
                        }
                    ))

                    Toggle("Course Announcements", isOn: Binding(
                        get: { settings.updatesAnnouncementsEnabled },
                        set: { enabled in
                            store.updateNotificationSettings { $0.updatesAnnouncementsEnabled = enabled }
                            store.triggerHaptic(.selection)
                        }
                    ))

                    Toggle("New Course Content", isOn: Binding(
                        get: { settings.updatesContentEnabled },
                        set: { enabled in
                            store.updateNotificationSettings { $0.updatesContentEnabled = enabled }
                            store.triggerHaptic(.selection)
                        }
                    ))

                    NavigationLink {
                        CourseNotificationPreferencesView(store: store)
                    } label: {
                        let mutedCount = store.persistedState.courseNotificationPreferences.values.filter(\.isMuted).count
                        LabeledContent(
                            "Per-Course Preferences",
                            value: mutedCount > 0 ? "\(mutedCount) muted" : "All active"
                        )
                    }
                } header: {
                    Text("Academic Updates")
                } footer: {
                    Text("Controls unread badge counts and update filtering. The Updates tab always preserves your history.")
                }

                // 5. Optional Class Reminders
                Section {
                    Toggle("Class Reminders (15m Before)", isOn: Binding(
                        get: { settings.classRemindersEnabled },
                        set: { enabled in
                            store.updateNotificationSettings { $0.classRemindersEnabled = enabled }
                            store.triggerHaptic(.selection)
                        }
                    ))
                } header: {
                    Text("Classes (Optional)")
                } footer: {
                    Text("Off by default. When enabled, schedules reminders 15 minutes before scheduled class sessions.")
                }

                // 6. Quiet Hours
                Section {
                    Toggle("Quiet Hours", isOn: Binding(
                        get: { settings.quietHoursEnabled },
                        set: { enabled in
                            store.updateNotificationSettings { $0.quietHoursEnabled = enabled }
                            store.triggerHaptic(.selection)
                        }
                    ))

                    if settings.quietHoursEnabled {
                        DatePicker(
                            "Start",
                            selection: timeBinding(hour: settings.quietHoursStartHour, minute: settings.quietHoursStartMinute) { h, m in
                                store.updateNotificationSettings {
                                    $0.quietHoursStartHour = h
                                    $0.quietHoursStartMinute = m
                                }
                            },
                            displayedComponents: .hourAndMinute
                        )

                        DatePicker(
                            "End",
                            selection: timeBinding(hour: settings.quietHoursEndHour, minute: settings.quietHoursEndMinute) { h, m in
                                store.updateNotificationSettings {
                                    $0.quietHoursEndHour = h
                                    $0.quietHoursEndMinute = m
                                }
                            },
                            displayedComponents: .hourAndMinute
                        )
                    }
                } header: {
                    Text("Quiet Hours")
                } footer: {
                    Text("Reminders falling inside quiet hours (default 10:00 PM – 7:00 AM) are shifted earlier before the quiet window starts, never after the deadline.")
                }

                // 7. Lock Screen Privacy & Schedule Preview
                Section {
                    Toggle("Hide Sensitive Details on Lock Screen", isOn: Binding(
                        get: { settings.hideSensitiveLockScreenDetails },
                        set: { enabled in
                            store.updateNotificationSettings { $0.hideSensitiveLockScreenDetails = enabled }
                            store.triggerHaptic(.selection)
                        }
                    ))

                    NavigationLink(value: AppRoute.reminderPreview) {
                        Label("Scheduled Reminder Preview", systemImage: "alarm")
                    }
                } header: {
                    Text("Privacy & Diagnostics")
                } footer: {
                    Text("When enabled, grades, feedback, and specific course titles are hidden from Lock Screen notification previews.")
                }
            }
            .disabled(!settings.masterEnabled)
            .opacity(settings.masterEnabled ? 1.0 : 0.45)
        }
        .navigationTitle("Notifications & Reminders")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .task {
            authState = await store.notificationAuthorizationStatus()
        }
        .sheet(item: $editingType) { type in
            ActivityTypeOffsetsSheet(store: store, activityType: type)
        }
    }

    private func offsetSummary(for offsets: [Int]) -> String {
        if offsets.isEmpty { return "None" }
        return offsets.map { ReminderEngine.formatOffsetLabel($0) }.joined(separator: ", ")
    }

    private func timeBinding(hour: Int, minute: Int, onUpdate: @escaping (Int, Int) -> Void) -> Binding<Date> {
        Binding<Date>(
            get: {
                var comps = store.calendar.dateComponents([.year, .month, .day], from: store.referenceDate)
                comps.hour = hour
                comps.minute = minute
                return store.calendar.date(from: comps) ?? store.referenceDate
            },
            set: { newDate in
                let newHour = store.calendar.component(.hour, from: newDate)
                let newMinute = store.calendar.component(.minute, from: newDate)
                onUpdate(newHour, newMinute)
            }
        )
    }
}

extension ActivityType: Identifiable {
    public var id: String { rawValue }
}

private struct ActivityTypeOffsetsSheet: View {
    let store: NikuStore
    let activityType: ActivityType
    @Environment(\.dismiss) private var dismiss

    private static let presetMinutes = [15, 30, 60, 120, 360, 720, 1440, 2880, 4320, 10080]

    var body: some View {
        let currentOffsets = store.persistedState.notificationSettings.offsets(for: activityType)

        NavigationStack {
            List {
                Section("Active Lead Times") {
                    if currentOffsets.isEmpty {
                        Text("No reminders configured for \(activityType.displayName)s.")
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(currentOffsets, id: \.self) { mins in
                            HStack {
                                Text("\(ReminderEngine.formatOffsetLabel(mins)) before deadline")
                                Spacer()
                                Button(role: .destructive) {
                                    store.updateNotificationSettings { settings in
                                        var updated = settings.offsets(for: activityType)
                                        updated.removeAll { $0 == mins }
                                        settings.setOffsets(updated, for: activityType)
                                    }
                                    store.triggerHaptic(.selection)
                                } label: {
                                    Image(systemName: "minus.circle.fill")
                                        .foregroundStyle(.red)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }

                Section("Add Offset") {
                    ForEach(Self.presetMinutes, id: \.self) { mins in
                        let alreadyAdded = currentOffsets.contains(mins)
                        Button {
                            guard !alreadyAdded else { return }
                            store.updateNotificationSettings { settings in
                                var updated = settings.offsets(for: activityType)
                                updated.append(mins)
                                settings.setOffsets(updated, for: activityType)
                            }
                            store.triggerHaptic(.selection)
                        } label: {
                            HStack {
                                Text("\(ReminderEngine.formatOffsetLabel(mins)) before")
                                    .foregroundStyle(.primary)
                                Spacer()
                                if alreadyAdded {
                                    Image(systemName: "checkmark")
                                        .foregroundStyle(CourseColorToken.emerald.textColor)
                                }
                            }
                        }
                        .disabled(alreadyAdded)
                    }
                }

                Section {
                    Button("Reset to Default") {
                        let defaults = NotificationSettings.defaultTypeOffsetsMinutes[activityType] ?? [120]
                        store.updateNotificationSettings { settings in
                            settings.setOffsets(defaults, for: activityType)
                        }
                        store.triggerHaptic(.success)
                    }
                }
            }
            .navigationTitle("\(activityType.displayName) Reminders")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}

private struct CourseNotificationPreferencesView: View {
    let store: NikuStore

    var body: some View {
        List {
            ForEach(store.currentTermCourses) { course in
                let pref = store.courseNotificationPreference(for: course.id)
                Section(course.code) {
                    Toggle("Mute All Notifications", isOn: Binding(
                        get: { pref.isMuted },
                        set: { muted in
                            store.updateCourseNotificationPreference(courseId: course.id) { $0.isMuted = muted }
                            store.triggerHaptic(.selection)
                        }
                    ))

                    if !pref.isMuted {
                        Toggle("Deadline Reminders", isOn: Binding(
                            get: { pref.deadlinesEnabled },
                            set: { enabled in
                                store.updateCourseNotificationPreference(courseId: course.id) { $0.deadlinesEnabled = enabled }
                                store.triggerHaptic(.selection)
                            }
                        ))

                        Toggle("Academic Updates", isOn: Binding(
                            get: { pref.updatesEnabled },
                            set: { enabled in
                                store.updateCourseNotificationPreference(courseId: course.id) { $0.updatesEnabled = enabled }
                                store.triggerHaptic(.selection)
                            }
                        ))
                    }
                }
            }
        }
        .navigationTitle("Per-Course Alerts")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }
}
#endif
