#if canImport(SwiftUI)
import SwiftUI

public struct SettingsView: View {
    public let store: NikuStore

    @State private var cacheClearedFeedback = false

    public init(store: NikuStore) {
        self.store = store
    }

    public var body: some View {
        let profile = store.config.studentProfile
        let settings = store.persistedState.notificationSettings

        Form {
            // 1. Student / Demo Profile
            Section("Student Profile (Sample Data)") {
                HStack(spacing: 14) {
                    Text(profile.initials)
                        .font(.title3.weight(.bold))
                        .foregroundStyle(.white)
                        .frame(width: 48, height: 48)
                        .background(NikuTheme.accentBlue)
                        .clipShape(Circle())
                        .accessibilityHidden(true)

                    VStack(alignment: .leading, spacing: 3) {
                        Text(profile.fullName)
                            .font(.headline)
                        Text(profile.degreeProgram)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                        Text("Fictional Sample Profile • Demo Mode")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                .padding(.vertical, 4)
            }

            // 2. Brightspace Connection Status
            Section {
                LabeledContent("Institution", value: store.config.institutionName)
                LabeledContent("LMS Platform", value: store.config.lmsName)
                VStack(alignment: .leading, spacing: 4) {
                    Text("Connection Status")
                        .font(.subheadline)
                    Text(store.config.connectionStatusText)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(CourseColorToken.amber.textColor)
                }
            } header: {
                Text("Brightspace Connection")
            } footer: {
                Text(store.config.connectionDetailText)
            }

            // 3. Appearance
            Section("Appearance") {
                Picker("Theme", selection: Binding(
                    get: { store.persistedState.appearanceMode },
                    set: { store.setAppearanceMode($0) }
                )) {
                    ForEach(AppearanceMode.allCases) { mode in
                        Text(mode.displayName).tag(mode)
                    }
                }
                .pickerStyle(.segmented)

                NavigationLink(value: AppRoute.courseCustomization) {
                    Label("Course Appearance", systemImage: "paintpalette")
                }
            }

            // 5. Planner Preferences
            Section {
                Picker("Default To-Do Grouping", selection: Binding(
                    get: { store.persistedState.toDoGrouping },
                    set: { store.setToDoGrouping($0) }
                )) {
                    ForEach(ToDoGrouping.allCases) { grouping in
                        Text(grouping.displayName).tag(grouping)
                    }
                }

                Toggle("Show Completed Tasks", isOn: Binding(
                    get: { store.persistedState.showCompletedInPlanner },
                    set: { store.setShowCompletedInPlanner($0) }
                ))
            } header: {
                Text("Planner Preferences")
            } footer: {
                Text("Last selected Planner tab (To-Do or Calendar) persists across app launches.")
            }

            // 6. Notifications & Reminders
            Section {
                Toggle("Enable Notifications", isOn: Binding(
                    get: { settings.masterEnabled },
                    set: { enabled in store.updateNotificationSettings { $0.masterEnabled = enabled } }
                ))

                Group {
                    Picker("Updates Scope", selection: Binding(
                        get: { settings.importanceFilter },
                        set: { filter in store.updateNotificationSettings { $0.importanceFilter = filter } }
                    )) {
                        ForEach(NotificationImportanceFilter.allCases) { mode in
                            Text(mode.displayName).tag(mode)
                        }
                    }

                    Toggle("Deadline Reminders", isOn: Binding(
                        get: { settings.deadlineRemindersEnabled },
                        set: { enabled in store.updateNotificationSettings { $0.deadlineRemindersEnabled = enabled } }
                    ))

                    DatePicker(
                        "Preferred Reminder Time",
                        selection: timeBinding(hour: settings.preferredReminderHour, minute: settings.preferredReminderMinute) { h, m in
                            store.updateNotificationSettings {
                                $0.preferredReminderHour = h
                                $0.preferredReminderMinute = m
                            }
                        },
                        displayedComponents: .hourAndMinute
                    )

                    Toggle("Quiet Hours", isOn: Binding(
                        get: { settings.quietHoursEnabled },
                        set: { enabled in store.updateNotificationSettings { $0.quietHoursEnabled = enabled } }
                    ))

                    if settings.quietHoursEnabled {
                        DatePicker(
                            "Quiet Hours Start",
                            selection: timeBinding(hour: settings.quietHoursStartHour, minute: settings.quietHoursStartMinute) { h, m in
                                store.updateNotificationSettings {
                                    $0.quietHoursStartHour = h
                                    $0.quietHoursStartMinute = m
                                }
                            },
                            displayedComponents: .hourAndMinute
                        )

                        DatePicker(
                            "Quiet Hours End",
                            selection: timeBinding(hour: settings.quietHoursEndHour, minute: settings.quietHoursEndMinute) { h, m in
                                store.updateNotificationSettings {
                                    $0.quietHoursEndHour = h
                                    $0.quietHoursEndMinute = m
                                }
                            },
                            displayedComponents: .hourAndMinute
                        )
                    }
                }
                .disabled(!settings.masterEnabled)
                .opacity(settings.masterEnabled ? 1.0 : 0.45)

                NavigationLink(value: AppRoute.reminderPreview) {
                    Label("Reminder Scheduler Preview", systemImage: "alarm")
                }
            } header: {
                Text("Notifications & Reminders")
            } footer: {
                Text("Reminders are never scheduled after a deadline and automatically avoid quiet hours (default 10:00 PM – 7:00 AM). Updates tab always starts on Unread on fresh launch.")
            }

            // 7. Calendar Settings
            Section {
                Toggle("Auto-Hide Finished Classes Today", isOn: Binding(
                    get: { store.persistedState.autoHideFinishedClassesToday },
                    set: { store.setAutoHideFinishedClassesToday($0) }
                ))

                Toggle("Show Weekends in Weekly Strip", isOn: Binding(
                    get: { store.persistedState.calendarShowWeekends },
                    set: { store.setCalendarShowWeekends($0) }
                ))
            } header: {
                Text("Calendar")
            } footer: {
                Text("Calendar selected date persists during your session and resets to Today on fresh launch.")
            }

            // 8. Downloads & Cache
            Section("Downloads & Cache") {
                LabeledContent("Cached Offline Content", value: store.formattedCacheSize)

                Button("Clear Cache", role: .destructive) {
                    store.clearCache()
                    cacheClearedFeedback = true
                }
                .disabled(store.totalCacheBytes == 0)

                if cacheClearedFeedback {
                    Text("Demo offline & viewer cache cleared.")
                        .font(.caption)
                        .foregroundStyle(CourseColorToken.emerald.textColor)
                }
            }

            // 9. Privacy, Search & Security
            Section {
                Toggle("Device Search Indexing", isOn: Binding(
                    get: { store.persistedState.spotlightIndexingEnabled },
                    set: { store.setSpotlightIndexingEnabled($0) }
                ))

                Text("Demo Mode runs 100% locally on your device. No Brightspace passwords, tokens, grades, or personal records are transmitted or exported to system search.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            } header: {
                Text("Privacy & Device Search")
            } footer: {
                Text("When enabled, non-sensitive course, activity, content, discussion topic, and tool titles appear in iOS Spotlight. Turning off immediately removes indexed items.")
            }

            // 10. About Niku (UCM only)
            Section("About Niku") {
                LabeledContent("Application", value: "Niku Academic Life Manager")
                LabeledContent("Version", value: "1.0 (Demo Build)")
                LabeledContent("Supported Institution", value: store.config.institutionName)
            }
        }
        .navigationTitle("Settings")
        .onAppear {
            store.refreshDiskCacheSize()
            if store.totalCacheBytes > 0 {
                cacheClearedFeedback = false
            }
        }
        .onChange(of: store.totalCacheBytes) { _, newValue in
            if newValue > 0 {
                cacheClearedFeedback = false
            }
        }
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

public struct CourseCustomizationView: View {
    public let store: NikuStore

    public init(store: NikuStore) {
        self.store = store
    }

    public var body: some View {
        List {
            // 1. Favorites Section (clear separate controls with course code, title, and native ON/OFF switch)
            Section("Favorites") {
                ForEach(store.currentTermCourses) { course in
                    let isFav = store.isCourseFavorite(course.id)
                    Toggle(isOn: Binding(
                        get: { isFav },
                        set: { _ in store.toggleCourseFavorite(courseId: course.id) }
                    )) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(course.code)
                                .font(.system(.subheadline, design: .rounded, weight: .semibold))
                            Text(course.title)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .accessibilityLabel("Favorite \(course.code)")
                }
            }

            // 2. Course Colors Section (compact color previews without excessive text)
            Section("Course Colors") {
                ForEach(store.currentTermCourses) { course in
                    let selectedColor = store.courseColor(for: course.id)
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(spacing: 8) {
                            CourseColorDot(color: selectedColor.color, size: 10)
                            Text(course.code)
                                .font(.system(.subheadline, design: .rounded, weight: .semibold))
                            Text(course.title)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                        }

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(CourseColorToken.allCases) { token in
                                    Button {
                                        store.setCourseColor(courseId: course.id, color: token)
                                    } label: {
                                        ZStack {
                                            Circle()
                                                .fill(token.color)
                                                .frame(width: 24, height: 24)
                                            if token == selectedColor {
                                                Circle()
                                                    .strokeBorder(Color.primary, lineWidth: 2)
                                                    .frame(width: 30, height: 30)
                                            }
                                        }
                                        .frame(width: 32, height: 32)
                                    }
                                    .buttonStyle(.plain)
                                    .accessibilityLabel("\(course.code) color \(token.displayName)")
                                    .accessibilityAddTraits(token == selectedColor ? [.isSelected] : [])
                                }
                            }
                        }
                    }
                    .padding(.vertical, 4)
                }
            }
        }
        .navigationTitle("Course Appearance")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }
}
#endif
