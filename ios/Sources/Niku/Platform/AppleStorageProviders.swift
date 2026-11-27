import Foundation
#if canImport(Network)
import Network
#endif

/// Default network monitor for non-iOS/Linux or offline-safe fallback.
public final class StaticNetworkMonitor: NetworkMonitor, @unchecked Sendable {
    private let lock = NSLock()
    private var status: NetworkStatus
    private var continuations: [UUID: AsyncStream<NetworkStatus>.Continuation] = [:]

    public init(initialStatus: NetworkStatus = .wifi) {
        self.status = initialStatus
    }

    public func currentStatus() async -> NetworkStatus {
        lock.withLock { status }
    }

    public func setStatus(_ newStatus: NetworkStatus) {
        lock.lock()
        status = newStatus
        let targets = Array(continuations.values)
        lock.unlock()
        for continuation in targets {
            continuation.yield(newStatus)
        }
    }

    public func statusUpdates() -> AsyncStream<NetworkStatus> {
        let id = UUID()
        return AsyncStream { continuation in
            lock.lock()
            let current = status
            continuations[id] = continuation
            lock.unlock()
            continuation.yield(current)
            continuation.onTermination = { [weak self] _ in
                self?.removeContinuation(id: id)
            }
        }
    }

    private func removeContinuation(id: UUID) {
        lock.lock()
        continuations.removeValue(forKey: id)
        lock.unlock()
    }
}

#if canImport(Network) && os(iOS)
public final class AppleNetworkMonitor: NetworkMonitor, @unchecked Sendable {
    private let monitor = NWPathMonitor()
    private let queue = DispatchQueue(label: "com.niku.network.monitor", qos: .utility)
    private let lock = NSLock()
    private var latestStatus: NetworkStatus = .wifi
    private var continuations: [UUID: AsyncStream<NetworkStatus>.Continuation] = [:]

    public init() {
        monitor.pathUpdateHandler = { [weak self] path in
            guard let self else { return }
            let mapped = Self.mapPath(path)
            self.lock.lock()
            self.latestStatus = mapped
            let targets = Array(self.continuations.values)
            self.lock.unlock()
            for continuation in targets {
                continuation.yield(mapped)
            }
        }
        monitor.start(queue: queue)
    }

    deinit {
        monitor.cancel()
    }

    public func currentStatus() async -> NetworkStatus {
        lock.withLock { latestStatus }
    }

    public func statusUpdates() -> AsyncStream<NetworkStatus> {
        let id = UUID()
        return AsyncStream { continuation in
            lock.lock()
            let current = latestStatus
            continuations[id] = continuation
            lock.unlock()
            continuation.yield(current)
            continuation.onTermination = { [weak self] _ in
                self?.removeContinuation(id: id)
            }
        }
    }

    private func removeContinuation(id: UUID) {
        lock.lock()
        continuations.removeValue(forKey: id)
        lock.unlock()
    }

    private static func mapPath(_ path: NWPath) -> NetworkStatus {
        guard path.status == .satisfied else {
            return .offline
        }
        if path.usesInterfaceType(.wifi) || path.usesInterfaceType(.wiredEthernet) {
            return NetworkStatus(type: .wifi, isMetered: path.isExpensive)
        }
        if path.usesInterfaceType(.cellular) {
            return NetworkStatus(type: .cellular, isMetered: true)
        }
        return NetworkStatus(type: path.isExpensive ? .cellular : .wifi, isMetered: path.isExpensive)
    }
}
#endif

#if os(iOS)
/// Default URLSession-backed resource transport for live remote resources.
public struct URLSessionResourceTransport: ResourceTransport, Sendable {
    private let session: URLSession

    public init(session: URLSession = .shared) {
        self.session = session
    }

    public func download(
        request: ResourceRequest,
        to destinationTmpURL: URL,
        onChunkWritten: @Sendable (Int64) throws -> Void
    ) async throws -> ResourceDownloadResponse {
        guard let url = URL(string: request.urlString), url.scheme == "https" || url.scheme == "http" else {
            throw ResourceTransportError.invalidResponse
        }
        let (tempDownloadURL, response) = try await session.download(from: url)
        if let http = response as? HTTPURLResponse {
            if http.statusCode == 401 || http.statusCode == 403 {
                try? FileManager.default.removeItem(at: tempDownloadURL)
                throw ResourceTransportError.accessRevoked
            }
            if http.statusCode == 404 {
                try? FileManager.default.removeItem(at: tempDownloadURL)
                throw ResourceTransportError.notFound
            }
            if !(200...299).contains(http.statusCode) {
                try? FileManager.default.removeItem(at: tempDownloadURL)
                throw ResourceTransportError.transient("HTTP \(http.statusCode)")
            }
        }
        if FileManager.default.fileExists(atPath: destinationTmpURL.path) {
            try? FileManager.default.removeItem(at: destinationTmpURL)
        }
        try FileManager.default.moveItem(at: tempDownloadURL, to: destinationTmpURL)
        let attrs = try FileManager.default.attributesOfItem(atPath: destinationTmpURL.path)
        let size = (attrs[.size] as? NSNumber)?.int64Value ?? 0
        try onChunkWritten(size)
        return ResourceDownloadResponse(actualBytes: size, sha256Hex: nil)
    }
}
#endif

/// Fallback transport when no network transport is injected (e.g., Linux test host).
public struct OfflineFallbackResourceTransport: ResourceTransport, Sendable {
    public init() {}

    public func download(
        request: ResourceRequest,
        to destinationTmpURL: URL,
        onChunkWritten: @Sendable (Int64) throws -> Void
    ) async throws -> ResourceDownloadResponse {
        throw ResourceTransportError.notFound
    }
}
