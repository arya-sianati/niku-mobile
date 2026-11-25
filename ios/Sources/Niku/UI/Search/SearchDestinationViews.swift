#if canImport(SwiftUI)
import SwiftUI

/// Dedicated search destination views pushed 1 step onto `searchPath` so Back returns straight to Search.
public struct SearchExternalEventDetailView: View {
    public let store: NikuStore
    public let eventId: String

    public init(store: NikuStore, eventId: String) {
        self.store = store
        self.eventId = eventId
    }

    public var body: some View {
        let event = store.externalEvent(id: eventId)
        List {
            if let event {
                Section {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(event.category.uppercased())
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(CourseColorToken.teal.textColor)
                        Text(event.title)
                            .font(.headline)
                    }
                    .padding(.vertical, 4)
                }

                Section("Event Information") {
                    LabeledContent("Time", value: NikuDateFormatter.timeRange(start: event.startTime, end: event.endTime))
                    LabeledContent("Date", value: NikuDateFormatter.mediumDate(event.startTime))
                    LabeledContent("Location", value: event.location)
                    LabeledContent("Organizer", value: event.organizer)
                }

                Section("Details") {
                    Text(event.description)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
            } else {
                Text("Event not found.")
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Event Details")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }
}

public struct SearchSettingsDestinationView: View {
    public let store: NikuStore
    public let destination: SettingsDestination
    @State private var cacheClearedFeedback = false

    public init(store: NikuStore, destination: SettingsDestination) {
        self.store = store
        self.destination = destination
    }

    public var body: some View {
        Group {
            switch destination {
            case .courseColors:
                CourseCustomizationView(store: store)
            case .reminders:
                ReminderPreviewView(store: store)
            case .appearance:
                Form {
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
                    }
                }
                .navigationTitle("Appearance")
            case .clearCache:
                Form {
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
                }
                .navigationTitle("Downloads & Cache")
                .onAppear { store.refreshDiskCacheSize() }
            case .deviceSearchIndexing:
                Form {
                    Section {
                        Toggle("Device Search Indexing", isOn: Binding(
                            get: { store.persistedState.spotlightIndexingEnabled },
                            set: { store.setSpotlightIndexingEnabled($0) }
                        ))
                    } header: {
                        Text("Device Search")
                    } footer: {
                        Text("Indexes non-sensitive course, activity, content, discussion topic, and tool titles in Spotlight. Disabling immediately purges device search items.")
                    }
                }
                .navigationTitle("Device Search Indexing")
            case .demoMode:
                Form {
                    Section("Brightspace Connection") {
                        LabeledContent("Institution", value: store.config.institutionName)
                        LabeledContent("LMS Platform", value: store.config.lmsName)
                        LabeledContent("Status", value: store.config.connectionStatusText)
                        Text(store.config.connectionDetailText)
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
                .navigationTitle("Demo Mode")
            }
        }
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }
}
#endif
