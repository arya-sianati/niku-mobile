#if canImport(SwiftUI)
import SwiftUI

public struct DataStorageSettingsView: View {
    public let store: NikuStore

    @State private var showClearAllConfirmation = false
    @State private var statusFeedback: String? = nil

    public init(store: NikuStore) {
        self.store = store
    }

    private static let documentLimitOptionsMB = [0, 5, 10, 20, 50, 100]
    private static let videoLimitOptionsMB = [0, 10, 20, 50, 100, 250]
    private static let mediaLimitOptionsMB = [0, 5, 10, 25, 50]

    public var body: some View {
        let settings = store.persistedState.dataStorageSettings
        let breakdown = store.storageBreakdown

        Form {
            // 1. Storage Usage Summary & Compact Stacked Chart
            Section {
                VStack(alignment: .leading, spacing: 12) {
                    HStack(alignment: .firstTextBaseline) {
                        Text("Total Cache Used")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                        Spacer()
                        Text(store.formattedCacheSize)
                            .font(.headline.monospacedDigit())
                    }

                    compactStackedBar(breakdown: breakdown)

                    VStack(spacing: 6) {
                        categoryRow(
                            title: "Documents",
                            bytes: breakdown.documentsBytes,
                            color: NikuTheme.accentBlue
                        )
                        categoryRow(
                            title: "Videos",
                            bytes: breakdown.videosBytes,
                            color: CourseColorToken.violet.color
                        )
                        categoryRow(
                            title: "Images",
                            bytes: breakdown.imagesBytes,
                            color: CourseColorToken.emerald.color
                        )
                        categoryRow(
                            title: "Other",
                            bytes: breakdown.otherBytes,
                            color: CourseColorToken.amber.color
                        )
                    }
                }
                .padding(.vertical, 4)
            } header: {
                Text("Storage Usage")
            } footer: {
                Text("Max cache cap: \(settings.maxCacheTier.displayName) (effective limit \(NikuStore.formatByteCount(store.effectiveMaxCacheBytes)) with device disk headroom).")
            }

            // 2. Automatic Downloads
            Section {
                Toggle("Download Automatically on Wi-Fi", isOn: Binding(
                    get: { settings.wifiAutoDownloadEnabled },
                    set: { enabled in
                        var updated = settings
                        updated.wifiAutoDownloadEnabled = enabled
                        store.updateDataStorageSettings(updated)
                    }
                ))

                if settings.wifiAutoDownloadEnabled {
                    limitPickerRow(
                        title: "Wi-Fi Documents Limit",
                        value: settings.wifiLimitsMB.documents,
                        options: Self.documentLimitOptionsMB
                    ) { newValue in
                        var updated = settings
                        updated.wifiLimitsMB.documents = newValue
                        store.updateDataStorageSettings(updated)
                    }
                    limitPickerRow(
                        title: "Wi-Fi Videos Limit",
                        value: settings.wifiLimitsMB.videos,
                        options: Self.videoLimitOptionsMB
                    ) { newValue in
                        var updated = settings
                        updated.wifiLimitsMB.videos = newValue
                        store.updateDataStorageSettings(updated)
                    }
                    limitPickerRow(
                        title: "Wi-Fi Images Limit",
                        value: settings.wifiLimitsMB.images,
                        options: Self.mediaLimitOptionsMB
                    ) { newValue in
                        var updated = settings
                        updated.wifiLimitsMB.images = newValue
                        store.updateDataStorageSettings(updated)
                    }
                    limitPickerRow(
                        title: "Wi-Fi Other Limit",
                        value: settings.wifiLimitsMB.other,
                        options: Self.mediaLimitOptionsMB
                    ) { newValue in
                        var updated = settings
                        updated.wifiLimitsMB.other = newValue
                        store.updateDataStorageSettings(updated)
                    }
                }

                Toggle("Download Automatically on Mobile Data", isOn: Binding(
                    get: { settings.mobileAutoDownloadEnabled },
                    set: { enabled in
                        var updated = settings
                        updated.mobileAutoDownloadEnabled = enabled
                        store.updateDataStorageSettings(updated)
                    }
                ))

                if settings.mobileAutoDownloadEnabled {
                    limitPickerRow(
                        title: "Mobile Documents Limit",
                        value: settings.mobileLimitsMB.documents,
                        options: Self.documentLimitOptionsMB
                    ) { newValue in
                        var updated = settings
                        updated.mobileLimitsMB.documents = newValue
                        store.updateDataStorageSettings(updated)
                    }
                    limitPickerRow(
                        title: "Mobile Videos Limit",
                        value: settings.mobileLimitsMB.videos,
                        options: Self.videoLimitOptionsMB
                    ) { newValue in
                        var updated = settings
                        updated.mobileLimitsMB.videos = newValue
                        store.updateDataStorageSettings(updated)
                    }
                    limitPickerRow(
                        title: "Mobile Images Limit",
                        value: settings.mobileLimitsMB.images,
                        options: Self.mediaLimitOptionsMB
                    ) { newValue in
                        var updated = settings
                        updated.mobileLimitsMB.images = newValue
                        store.updateDataStorageSettings(updated)
                    }
                    limitPickerRow(
                        title: "Mobile Other Limit",
                        value: settings.mobileLimitsMB.other,
                        options: Self.mediaLimitOptionsMB
                    ) { newValue in
                        var updated = settings
                        updated.mobileLimitsMB.other = newValue
                        store.updateDataStorageSettings(updated)
                    }
                }
            } header: {
                Text("Automatic Downloads")
            } footer: {
                Text("Set any file type limit to Off (0 MB) to disable automatic background caching for that type. Opening an item directly in a viewer still loads it on demand. Archived courses are never auto-downloaded.")
            }

            // 3. Max Cache Size
            Section {
                Picker("Maximum Cache Size", selection: Binding(
                    get: { settings.maxCacheTier },
                    set: { tier in
                        var updated = settings
                        updated.maxCacheTier = tier
                        store.updateDataStorageSettings(updated)
                    }
                )) {
                    ForEach(MaxCacheSizeTier.allCases) { tier in
                        Text(tier.displayName).tag(tier)
                    }
                }
            } header: {
                Text("Cache Capacity")
            } footer: {
                Text("Older least-recently-used cached files are automatically evicted when capacity is exceeded. Open or minimized viewers and active transfers are always protected.")
            }

            // 4. Per-Course Cache Usage
            if !store.courseStorageUsages.isEmpty {
                Section("Course Storage") {
                    ForEach(store.courseStorageUsages) { usage in
                        let courseTitle = store.course(id: usage.courseId).map { "\($0.code) — \($0.title)" } ?? usage.courseId.uppercased()
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(courseTitle)
                                    .font(.subheadline)
                                    .lineLimit(1)
                                Text("\(usage.fileCount) cached \(usage.fileCount == 1 ? "file" : "files") • \(NikuStore.formatByteCount(usage.totalBytes))")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Button("Clear", role: .destructive) {
                                Task {
                                    let result = await store.clearCourseCache(courseId: usage.courseId)
                                    statusFeedback = formatClearFeedback(result, scopeLabel: store.course(id: usage.courseId)?.code ?? usage.courseId)
                                }
                            }
                            .buttonStyle(.bordered)
                            .controlSize(.small)
                        }
                    }
                }
            }

            // 5. Clear All Cache
            Section {
                Button("Clear All Cache", role: .destructive) {
                    showClearAllConfirmation = true
                }
                .disabled(store.totalCacheBytes == 0)

                if let statusFeedback {
                    Text(statusFeedback)
                        .font(.caption)
                        .foregroundStyle(CourseColorToken.emerald.textColor)
                }
            } footer: {
                Text("Clearing cache removes offline copies and PDF full-text entries, while preserving your personal tasks, drafts, settings, and course metadata.")
            }
        }
        .navigationTitle("Data & Storage")
        .confirmationDialog(
            "Clear All Cached Content?",
            isPresented: $showClearAllConfirmation,
            titleVisibility: .visible
        ) {
            Button("Clear All Cache", role: .destructive) {
                Task {
                    let result = await store.clearAllIntelligentCache()
                    statusFeedback = formatClearFeedback(result, scopeLabel: "All cache")
                }
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Unprotected offline files and cached PDF search text will be removed. Open or minimized viewer files and active transfers remain protected.")
        }
        .task {
            await store.refreshStorageMetrics()
        }
    }

    @ViewBuilder
    private func compactStackedBar(breakdown: StorageBreakdown) -> some View {
        let total = max(Int64(1), breakdown.totalBytes)
        GeometryReader { geo in
            HStack(spacing: 2) {
                if breakdown.totalBytes == 0 {
                    RoundedRectangle(cornerRadius: 4)
                        .fill(Color.secondary.opacity(0.2))
                } else {
                    segmentBar(bytes: breakdown.documentsBytes, total: total, width: geo.size.width, color: NikuTheme.accentBlue)
                    segmentBar(bytes: breakdown.videosBytes, total: total, width: geo.size.width, color: CourseColorToken.violet.color)
                    segmentBar(bytes: breakdown.imagesBytes, total: total, width: geo.size.width, color: CourseColorToken.emerald.color)
                    segmentBar(bytes: breakdown.otherBytes, total: total, width: geo.size.width, color: CourseColorToken.amber.color)
                }
            }
        }
        .frame(height: 10)
        .clipShape(RoundedRectangle(cornerRadius: 5))
    }

    @ViewBuilder
    private func segmentBar(bytes: Int64, total: Int64, width: CGFloat, color: Color) -> some View {
        if bytes > 0 {
            let ratio = CGFloat(bytes) / CGFloat(total)
            Rectangle()
                .fill(color)
                .frame(width: max(4, width * ratio))
        }
    }

    @ViewBuilder
    private func categoryRow(title: String, bytes: Int64, color: Color) -> some View {
        HStack(spacing: 8) {
            Circle()
                .fill(color)
                .frame(width: 8, height: 8)
            Text(title)
                .font(.caption)
                .foregroundStyle(.secondary)
            Spacer()
            Text(NikuStore.formatByteCount(bytes))
                .font(.caption.monospacedDigit())
        }
    }

    @ViewBuilder
    private func limitPickerRow(
        title: String,
        value: Int,
        options: [Int],
        onChange: @escaping (Int) -> Void
    ) -> some View {
        Picker(title, selection: Binding(
            get: { options.contains(value) ? value : (options.first ?? 0) },
            set: { onChange($0) }
        )) {
            ForEach(options, id: \.self) { mb in
                Text(mb == 0 ? "Off (0 MB)" : "\(mb) MB").tag(mb)
            }
        }
    }

    private func formatClearFeedback(_ result: ClearCacheResult, scopeLabel: String) -> String {
        if result.protectedCount > 0 {
            return "\(scopeLabel): cleared \(NikuStore.formatByteCount(result.deletedBytes)) (\(result.deletedCount) files). \(NikuStore.formatByteCount(result.protectedBytes)) (\(result.protectedCount) open/active \(result.protectedCount == 1 ? "file" : "files")) kept protected."
        }
        return "\(scopeLabel) cleared (\(NikuStore.formatByteCount(result.deletedBytes)) freed)."
    }
}
#endif
