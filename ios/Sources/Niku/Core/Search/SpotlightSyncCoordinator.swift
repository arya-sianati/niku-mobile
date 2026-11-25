import Foundation

/// Abstraction over a Spotlight searchable index backend for deterministic testing and platform decoupling.
public protocol SpotlightIndexClient: Sendable {
    func deleteAllSearchableItems(completion: @escaping @Sendable ((any Error)?) -> Void)
    func indexSearchableItems(
        _ items: [SpotlightAllowlist.SpotlightItem],
        completion: @escaping @Sendable ((any Error)?) -> Void
    )
}

/// Pure-Foundation serialized, generation-guarded coordinator for CoreSpotlight rebuild and purge operations.
/// Ensures at most one async index operation (`deleteAllSearchableItems` or `indexSearchableItems`) is in flight
/// at any time, and skips stale `indexSearchableItems` publications when superseded by a purge or newer snapshot.
public final class SpotlightSyncCoordinator: @unchecked Sendable {
    private let lock = NSLock()
    private let client: any SpotlightIndexClient

    private var latestGeneration: UInt64 = 0
    private var latestItems: [SpotlightAllowlist.SpotlightItem] = []
    private var latestEnabled: Bool = false
    private var isExecuting: Bool = false
    private var hasPendingWork: Bool = false

    public init(client: any SpotlightIndexClient) {
        self.client = client
    }

    public var currentGeneration: UInt64 {
        lock.lock()
        defer { lock.unlock() }
        return latestGeneration
    }

    public var isOperationInFlight: Bool {
        lock.lock()
        defer { lock.unlock() }
        return isExecuting
    }

    public func rebuildIndex(from snapshot: AcademicSnapshot, enabled: Bool) {
        let items = enabled ? SpotlightAllowlist.buildAllowlist(snapshot: snapshot) : []
        rebuildIndex(items: items, enabled: enabled)
    }

    public func rebuildIndex(items: [SpotlightAllowlist.SpotlightItem], enabled: Bool) {
        lock.lock()
        latestGeneration &+= 1
        latestItems = enabled ? items : []
        latestEnabled = enabled
        hasPendingWork = true
        let shouldStart = !isExecuting
        if shouldStart {
            isExecuting = true
        }
        lock.unlock()

        if shouldStart {
            processNext()
        }
    }

    public func purgeAll() {
        rebuildIndex(items: [], enabled: false)
    }

    private func processNext() {
        lock.lock()
        guard hasPendingWork else {
            isExecuting = false
            lock.unlock()
            return
        }
        let targetGeneration = latestGeneration
        let targetEnabled = latestEnabled
        let targetItems = latestItems
        hasPendingWork = false
        lock.unlock()

        // Both rebuilds and purges begin with `deleteAllSearchableItems` so stale entries cannot linger.
        // If `targetEnabled` was already superseded before deletion completes, `handleDeleteCompletion`
        // skips indexing and immediately drains the newer pending state.
        client.deleteAllSearchableItems { [weak self] _ in
            self?.handleDeleteCompletion(
                targetGeneration: targetGeneration,
                targetEnabled: targetEnabled,
                targetItems: targetItems
            )
        }
    }

    private func handleDeleteCompletion(
        targetGeneration: UInt64,
        targetEnabled: Bool,
        targetItems: [SpotlightAllowlist.SpotlightItem]
    ) {
        lock.lock()
        let isStillCurrent = targetEnabled
            && targetGeneration == latestGeneration
            && latestEnabled
            && !hasPendingWork

        if isStillCurrent && !targetItems.isEmpty {
            lock.unlock()
            client.indexSearchableItems(targetItems) { [weak self] _ in
                self?.finishCurrentOperation()
            }
            return
        }

        if hasPendingWork {
            lock.unlock()
            processNext()
            return
        }

        isExecuting = false
        lock.unlock()
    }

    private func finishCurrentOperation() {
        lock.lock()
        if hasPendingWork {
            lock.unlock()
            processNext()
            return
        }
        isExecuting = false
        lock.unlock()
    }
}
