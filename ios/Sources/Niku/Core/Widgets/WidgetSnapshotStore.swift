import Foundation
#if canImport(WidgetKit)
import WidgetKit
#endif

public protocol WidgetSnapshotStoring: Sendable {
    func loadRawData() -> Data?
    func saveRawData(_ data: Data)
}

public extension WidgetSnapshotStoring {
    func loadSnapshot() -> WidgetSnapshot? {
        guard let data = loadRawData() else { return nil }
        if case .success(let snapshot) = WidgetSnapshotCodec.decode(data) {
            return snapshot
        }
        return nil
    }

    func saveSnapshot(_ snapshot: WidgetSnapshot) {
        guard let data = try? WidgetSnapshotCodec.encode(snapshot) else { return }
        saveRawData(data)
    }
}

public final class WidgetSnapshotStore: WidgetSnapshotStoring, @unchecked Sendable {
    public static let appGroupIdentifier = "group.com.niku.app"
    public static let snapshotFileName = "niku_widget_snapshot_v1.json"

    private let appGroupIdentifier: String
    private let fallbackDirectoryURL: URL?
    private let lock = NSLock()

    public init(
        appGroupIdentifier: String = WidgetSnapshotStore.appGroupIdentifier,
        fallbackDirectoryURL: URL? = nil
    ) {
        self.appGroupIdentifier = appGroupIdentifier
        self.fallbackDirectoryURL = fallbackDirectoryURL
    }

    public func loadRawData() -> Data? {
        lock.lock()
        defer { lock.unlock() }
        for url in candidateURLs() {
            if let data = try? Data(contentsOf: url) {
                return data
            }
        }
        return nil
    }

    public func saveRawData(_ data: Data) {
        lock.lock()
        defer { lock.unlock() }
        for url in candidateURLs() {
            let parent = url.deletingLastPathComponent()
            try? FileManager.default.createDirectory(at: parent, withIntermediateDirectories: true)
            try? data.write(to: url, options: [.atomic])
        }
    }

    private func candidateURLs() -> [URL] {
        var urls: [URL] = []
        #if os(iOS) || os(macOS)
        if let containerURL = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroupIdentifier) {
            urls.append(containerURL.appendingPathComponent(Self.snapshotFileName, isDirectory: false))
        }
        #endif
        if let fallbackDirectoryURL {
            urls.append(fallbackDirectoryURL.appendingPathComponent(Self.snapshotFileName, isDirectory: false))
        } else if let appSupport = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first {
            urls.append(
                appSupport
                    .appendingPathComponent("Niku", isDirectory: true)
                    .appendingPathComponent(Self.snapshotFileName, isDirectory: false)
            )
        }
        return urls
    }
}

public final class InMemoryWidgetSnapshotStore: WidgetSnapshotStoring, @unchecked Sendable {
    private var data: Data?
    private let lock = NSLock()

    public init(initialData: Data? = nil) {
        self.data = initialData
    }

    public func loadRawData() -> Data? {
        lock.lock()
        defer { lock.unlock() }
        return data
    }

    public func saveRawData(_ data: Data) {
        lock.lock()
        defer { lock.unlock() }
        self.data = data
    }
}

public enum WidgetTimelineReloader {
    public static func reloadAllTimelines() {
        #if canImport(WidgetKit) && os(iOS)
        WidgetCenter.shared.reloadAllTimelines()
        #endif
    }
}
