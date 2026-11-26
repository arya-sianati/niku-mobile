import Foundation

/// Serializes all intelligent resource downloads, integrity verification, true LRU eviction,
/// viewer/in-flight protection, and disk-manifest synchronization off the main thread.
public actor ResourceCacheManager {
    public static let defaultMinFreeHeadroomBytes: Int64 = 250 * 1_024 * 1_024 // 250 MB

    private struct ManifestPayload: Codable {
        var entries: [String: CachedResourceEntry]
    }

    private struct InFlightTransfer {
        let task: Task<URL, Error>
        let mode: CacheFetchMode
        let category: ResourceCategory
        let expectedBytes: Int64?
        let resourceKey: String
    }

    public let cacheRootURL: URL
    private let manifestURL: URL
    private let fileManager: FileManager
    private let transport: any ResourceTransport
    private let networkMonitor: any NetworkMonitor
    private let diskSpaceProvider: any DiskSpaceProvider
    private let clock: @Sendable () -> Date
    private let minFreeHeadroomBytes: Int64
    private let maxTransientRetries: Int

    private var settings: DataStorageSettings
    private var entries: [String: CachedResourceEntry] = [:]
    private var inFlightTransfers: [String: InFlightTransfer] = [:] // keyed by "\(resourceKey)|\(versionToken)"
    private var inFlightResourceKeys: Set<String> = []
    private var protectedResourceIds: Set<String> = []
    private var networkObserverTask: Task<Void, Never>?

    private var onPdfInvalidated: (@Sendable (String) -> Void)?
    private var onCacheChanged: (@Sendable () -> Void)?

    public init(
        cacheRootURL: URL = ResourceCacheManager.defaultCacheRootURL(),
        settings: DataStorageSettings = .default,
        transport: any ResourceTransport,
        networkMonitor: any NetworkMonitor,
        diskSpaceProvider: any DiskSpaceProvider = SystemDiskSpaceProvider(),
        minFreeHeadroomBytes: Int64 = ResourceCacheManager.defaultMinFreeHeadroomBytes,
        maxTransientRetries: Int = 2,
        clock: @escaping @Sendable () -> Date = { Date() },
        fileManager: FileManager = .default
    ) {
        self.cacheRootURL = cacheRootURL
        self.manifestURL = cacheRootURL.appendingPathComponent("manifest.json", isDirectory: false)
        self.settings = settings
        self.transport = transport
        self.networkMonitor = networkMonitor
        self.diskSpaceProvider = diskSpaceProvider
        self.minFreeHeadroomBytes = max(0, minFreeHeadroomBytes)
        self.maxTransientRetries = max(0, maxTransientRetries)
        self.clock = clock
        self.fileManager = fileManager

        try? fileManager.createDirectory(at: cacheRootURL, withIntermediateDirectories: true)
        let loaded = Self.loadManifest(from: manifestURL, fileManager: fileManager)
        Self.cleanupStaleTempFiles(in: cacheRootURL, fileManager: fileManager)
        self.entries = Self.reconcileLoadedEntries(
            loaded,
            cacheRootURL: cacheRootURL,
            manifestURL: manifestURL,
            fileManager: fileManager
        )
    }

    deinit {
        networkObserverTask?.cancel()
    }

    public static func defaultCacheRootURL(fileManager: FileManager = .default) -> URL {
        let base = fileManager.urls(for: .cachesDirectory, in: .userDomainMask).first
            ?? fileManager.temporaryDirectory
        return base.appendingPathComponent("NikuResourceCache", isDirectory: true)
    }

    // MARK: - Configuration & Observers

    public func setCallbacks(
        onPdfInvalidated: (@Sendable (String) -> Void)?,
        onCacheChanged: (@Sendable () -> Void)?
    ) {
        self.onPdfInvalidated = onPdfInvalidated
        self.onCacheChanged = onCacheChanged
    }

    public func startNetworkObservation() {
        guard networkObserverTask == nil else { return }
        let stream = networkMonitor.statusUpdates()
        networkObserverTask = Task { [weak self] in
            for await status in stream {
                guard let self else { break }
                await self.handleNetworkChange(status)
            }
        }
    }

    public func stopNetworkObservation() {
        networkObserverTask?.cancel()
        networkObserverTask = nil
    }

    public func updateSettings(_ newSettings: DataStorageSettings) async {
        self.settings = newSettings
        _ = await enforceCapacityAndHeadroom(incomingBytes: 0)
        onCacheChanged?()
    }

    public func updateProtectedResourceIds(_ ids: Set<String>) {
        self.protectedResourceIds = ids
    }

    // MARK: - Key & Path Helpers

    private func manifestKey(scope: CacheScopeKey, resourceId: String) -> String {
        "\(scope.accountId)|\(scope.institutionId)|\(scope.courseId)|\(resourceId)"
    }

    private func relativeFilePath(for request: ResourceRequest) -> String {
        let safeId = CacheScopeKey.sanitizeSegment(request.resourceId)
        let versionHash = String(SHA256Hasher.hexDigest(data: Data(request.versionToken.utf8)).prefix(12))
        return "\(request.scope.accountId)/\(request.scope.institutionId)/\(request.scope.courseId)/\(request.category.rawValue)/\(safeId)_\(versionHash).\(request.fileExtension)"
    }

    private func fileURL(forRelativePath relativePath: String) -> URL {
        cacheRootURL.appendingPathComponent(relativePath, isDirectory: false)
    }

    // MARK: - Queries & Usage Breakdown

    public func cachedFileURL(scope: CacheScopeKey, resourceId: String, touchAccess: Bool = false) -> URL? {
        let key = manifestKey(scope: scope, resourceId: resourceId)
        guard var entry = entries[key] else { return nil }
        let url = fileURL(forRelativePath: entry.relativePath)
        guard fileManager.fileExists(atPath: url.path) else {
            entries.removeValue(forKey: key)
            saveManifest()
            if entry.isPdf, let contentItemId = entry.contentItemId {
                onPdfInvalidated?(contentItemId)
            }
            return nil
        }
        if touchAccess {
            entry.lastAccessedAt = clock()
            entries[key] = entry
            saveManifest()
        }
        return url
    }

    public func entry(scope: CacheScopeKey, resourceId: String) -> CachedResourceEntry? {
        entries[manifestKey(scope: scope, resourceId: resourceId)]
    }

    public func allEntries() -> [CachedResourceEntry] {
        Array(entries.values)
    }

    public func storageBreakdown() -> StorageBreakdown {
        var docs: Int64 = 0
        var videos: Int64 = 0
        var images: Int64 = 0
        var other: Int64 = 0
        for entry in entries.values {
            switch entry.category {
            case .documents: docs += entry.actualBytes
            case .videos: videos += entry.actualBytes
            case .images: images += entry.actualBytes
            case .other: other += entry.actualBytes
            }
        }
        let total = docs + videos + images + other
        return StorageBreakdown(
            totalBytes: total,
            documentsBytes: docs,
            videosBytes: videos,
            imagesBytes: images,
            otherBytes: other,
            totalFiles: entries.count
        )
    }

    public func courseUsages() -> [CourseStorageUsage] {
        var bytesByCourse: [String: Int64] = [:]
        var countByCourse: [String: Int] = [:]
        for entry in entries.values {
            bytesByCourse[entry.scope.courseId, default: 0] += entry.actualBytes
            countByCourse[entry.scope.courseId, default: 0] += 1
        }
        return bytesByCourse.map { courseId, bytes in
            CourseStorageUsage(courseId: courseId, totalBytes: bytes, fileCount: countByCourse[courseId] ?? 0)
        }.sorted { lhs, rhs in
            if lhs.totalBytes != rhs.totalBytes { return lhs.totalBytes > rhs.totalBytes }
            return lhs.courseId < rhs.courseId
        }
    }

    public func effectiveMaxCacheBytes() -> Int64 {
        let currentBytes = totalCachedBytes()
        let available = diskSpaceProvider.availableBytes(at: cacheRootURL)
        let headroomCap = max(Int64(0), available - minFreeHeadroomBytes + currentBytes)
        if let tierLimit = settings.maxCacheTier.byteLimit {
            return min(tierLimit, headroomCap)
        }
        return headroomCap
    }

    private func totalCachedBytes() -> Int64 {
        entries.values.reduce(0) { $0 + $1.actualBytes }
    }

    // MARK: - Fetch / Prefetch (Automatic & Explicit Open)

    public func fetchResource(_ request: ResourceRequest, mode: CacheFetchMode) async throws -> URL {
        let mKey = manifestKey(scope: request.scope, resourceId: request.resourceId)

        // 1. Return existing valid cached version if versionToken matches
        if var existing = entries[mKey], existing.versionToken == request.versionToken {
            let existingURL = fileURL(forRelativePath: existing.relativePath)
            if fileManager.fileExists(atPath: existingURL.path) {
                existing.lastAccessedAt = clock()
                entries[mKey] = existing
                saveManifest()
                return existingURL
            } else {
                entries.removeValue(forKey: mKey)
                saveManifest()
            }
        }

        // 2. Policy checks for automatic prefetch
        if mode == .automatic {
            if request.isCourseArchived {
                throw ResourceCacheError.archivedCourseSkipped
            }
            let network = await networkMonitor.currentStatus()
            guard let categoryLimit = settings.autoDownloadLimitBytes(for: request.category, on: network) else {
                throw ResourceCacheError.autoDownloadDisabled
            }
            if let expected = request.expectedBytes, expected > categoryLimit {
                throw ResourceCacheError.sizeLimitExceeded(limitBytes: categoryLimit, observedBytes: expected)
            }
        }

        // 3. Deduplicate concurrent requests for the same (scope, resourceId, versionToken)
        let dedupKey = "\(mKey)|\(request.versionToken)"
        if let existingFlight = inFlightTransfers[dedupKey] {
            return try await existingFlight.task.value
        }

        // 4. Pre-flight headroom & capacity check for known sizes
        if let expected = request.expectedBytes, expected > 0 {
            let canFit = await ensureCapacityForIncoming(bytes: expected)
            if !canFit {
                let available = diskSpaceProvider.availableBytes(at: cacheRootURL)
                throw ResourceCacheError.insufficientSpace(requiredBytes: expected + minFreeHeadroomBytes, availableBytes: available)
            }
        }

        inFlightResourceKeys.insert(mKey)
        let transferTask = Task<URL, Error> {
            try await self.performTransferWithRetry(request: request, mode: mode, manifestKey: mKey)
        }
        inFlightTransfers[dedupKey] = InFlightTransfer(
            task: transferTask,
            mode: mode,
            category: request.category,
            expectedBytes: request.expectedBytes,
            resourceKey: mKey
        )

        defer {
            inFlightTransfers.removeValue(forKey: dedupKey)
            let stillInFlight = inFlightTransfers.values.contains { $0.resourceKey == mKey }
            if !stillInFlight {
                inFlightResourceKeys.remove(mKey)
            }
        }

        return try await transferTask.value
    }

    private func performTransferWithRetry(
        request: ResourceRequest,
        mode: CacheFetchMode,
        manifestKey mKey: String
    ) async throws -> URL {
        let relPath = relativeFilePath(for: request)
        let finalURL = fileURL(forRelativePath: relPath)
        let parentDir = finalURL.deletingLastPathComponent()
        try? fileManager.createDirectory(at: parentDir, withIntermediateDirectories: true)

        var lastError: Error?
        for attempt in 0...maxTransientRetries {
            if Task.isCancelled {
                throw ResourceCacheError.cancelled
            }

            let tmpURL = parentDir.appendingPathComponent(".\(UUID().uuidString).tmp", isDirectory: false)
            defer {
                if fileManager.fileExists(atPath: tmpURL.path) {
                    try? fileManager.removeItem(at: tmpURL)
                }
            }

            do {
                let network = await networkMonitor.currentStatus()
                let byteCap: Int64? = (mode == .automatic)
                    ? settings.autoDownloadLimitBytes(for: request.category, on: network)
                    : nil

                if mode == .automatic && byteCap == nil {
                    throw ResourceCacheError.autoDownloadDisabled
                }

                let response = try await transport.download(request: request, to: tmpURL) { bytesSoFar in
                    if Task.isCancelled {
                        throw ResourceTransportError.cancelled
                    }
                    if let cap = byteCap, bytesSoFar > cap {
                        throw ResourceCacheError.sizeLimitExceeded(limitBytes: cap, observedBytes: bytesSoFar)
                    }
                }

                // Verify file exists and is non-empty
                guard fileManager.fileExists(atPath: tmpURL.path),
                      let attrs = try? fileManager.attributesOfItem(atPath: tmpURL.path),
                      let diskSize = (attrs[.size] as? NSNumber)?.int64Value,
                      diskSize > 0 else {
                    throw ResourceCacheError.integrityCheckFailed
                }

                if let expected = request.expectedBytes, diskSize != expected {
                    throw ResourceCacheError.integrityCheckFailed
                }
                if response.actualBytes > 0 && diskSize != response.actualBytes {
                    throw ResourceCacheError.integrityCheckFailed
                }

                // Check unknown-size cap post-write too
                if let cap = byteCap, diskSize > cap {
                    throw ResourceCacheError.sizeLimitExceeded(limitBytes: cap, observedBytes: diskSize)
                }

                // SHA-256 verification if expected or returned
                let computedSha = try SHA256Hasher.hexDigest(forFileAt: tmpURL)
                if let expectedSha = request.expectedSha256Hex?.lowercased(), !expectedSha.isEmpty,
                   computedSha.lowercased() != expectedSha {
                    throw ResourceCacheError.integrityCheckFailed
                }
                if let responseSha = response.sha256Hex?.lowercased(), !responseSha.isEmpty,
                   computedSha.lowercased() != responseSha {
                    throw ResourceCacheError.integrityCheckFailed
                }

                // Ensure headroom & capacity before committing (skip if already reserved for known expectedBytes)
                if request.expectedBytes == nil || diskSize > (request.expectedBytes ?? 0) {
                    let canFit = await ensureCapacityForIncoming(bytes: diskSize)
                    if !canFit {
                        let available = diskSpaceProvider.availableBytes(at: cacheRootURL)
                        throw ResourceCacheError.insufficientSpace(requiredBytes: diskSize + minFreeHeadroomBytes, availableBytes: available)
                    }
                }

                // Atomic move: replace destination if needed, preserving old version until this point
                let previousEntry = entries[mKey]
                if fileManager.fileExists(atPath: finalURL.path) {
                    try fileManager.removeItem(at: finalURL)
                }
                try fileManager.moveItem(at: tmpURL, to: finalURL)

                // Clean up old version file if path changed
                if let prev = previousEntry, prev.relativePath != relPath {
                    let oldURL = fileURL(forRelativePath: prev.relativePath)
                    if fileManager.fileExists(atPath: oldURL.path) {
                        try? fileManager.removeItem(at: oldURL)
                    }
                    if prev.isPdf, let contentItemId = prev.contentItemId {
                        onPdfInvalidated?(contentItemId)
                    }
                }

                let now = clock()
                let newEntry = CachedResourceEntry(
                    resourceId: request.resourceId,
                    contentItemId: request.contentItemId,
                    scope: request.scope,
                    category: request.category,
                    versionToken: request.versionToken,
                    expectedBytes: request.expectedBytes,
                    actualBytes: diskSize,
                    sha256Hex: computedSha,
                    relativePath: relPath,
                    createdAt: now,
                    lastAccessedAt: now,
                    isPdf: request.isPdf
                )
                entries[mKey] = newEntry
                saveManifest()
                _ = await enforceCapacityAndHeadroom(incomingBytes: 0)
                onCacheChanged?()
                return finalURL
            } catch let error as ResourceCacheError {
                lastError = error
                break // Non-retryable
            } catch let error as ResourceTransportError {
                switch error {
                case .transient(let msg):
                    lastError = ResourceCacheError.transportFailed(msg)
                    if attempt < maxTransientRetries {
                        continue
                    }
                case .accessRevoked:
                    await revokeAccess(scope: request.scope, resourceId: request.resourceId)
                    throw ResourceCacheError.accessRevoked
                case .cancelled:
                    throw ResourceCacheError.cancelled
                case .notFound, .invalidResponse:
                    throw ResourceCacheError.transportFailed("\(error)")
                }
            } catch is CancellationError {
                throw ResourceCacheError.cancelled
            } catch {
                lastError = ResourceCacheError.transportFailed(error.localizedDescription)
                break
            }
        }

        throw lastError ?? ResourceCacheError.transportFailed("Unknown transfer error")
    }

    // MARK: - Local Demo Registration

    /// Registers a locally generated file (e.g. Demo PDF/Video) into the cache manifest.
    public func registerLocalFile(
        request: ResourceRequest,
        fileURL sourceURL: URL
    ) async {
        guard fileManager.fileExists(atPath: sourceURL.path),
              let attrs = try? fileManager.attributesOfItem(atPath: sourceURL.path),
              let diskSize = (attrs[.size] as? NSNumber)?.int64Value,
              diskSize > 0 else {
            return
        }

        let relPath = relativeFilePath(for: request)
        let destURL = fileURL(forRelativePath: relPath)
        try? fileManager.createDirectory(at: destURL.deletingLastPathComponent(), withIntermediateDirectories: true)

        if sourceURL.standardizedFileURL != destURL.standardizedFileURL {
            if fileManager.fileExists(atPath: destURL.path) {
                try? fileManager.removeItem(at: destURL)
            }
            try? fileManager.copyItem(at: sourceURL, to: destURL)
        }

        let sha = try? SHA256Hasher.hexDigest(forFileAt: destURL)
        let now = clock()
        let mKey = manifestKey(scope: request.scope, resourceId: request.resourceId)
        let newEntry = CachedResourceEntry(
            resourceId: request.resourceId,
            contentItemId: request.contentItemId,
            scope: request.scope,
            category: request.category,
            versionToken: request.versionToken,
            expectedBytes: diskSize,
            actualBytes: diskSize,
            sha256Hex: sha,
            relativePath: relPath,
            createdAt: now,
            lastAccessedAt: now,
            isPdf: request.isPdf
        )
        entries[mKey] = newEntry
        saveManifest()
        _ = await enforceCapacityAndHeadroom(incomingBytes: 0)
        onCacheChanged?()
    }

    // MARK: - Network Change Handling

    public func handleNetworkChange(_ status: NetworkStatus) async {
        for (dedupKey, flight) in inFlightTransfers where flight.mode == .automatic {
            let allowedLimit = settings.autoDownloadLimitBytes(for: flight.category, on: status)
            let shouldCancel: Bool
            if let limit = allowedLimit {
                if let expected = flight.expectedBytes, expected > limit {
                    shouldCancel = true
                } else {
                    shouldCancel = false
                }
            } else {
                shouldCancel = true
            }
            if shouldCancel {
                flight.task.cancel()
                inFlightTransfers.removeValue(forKey: dedupKey)
            }
        }
    }

    // MARK: - Revocation, Protection & True LRU Eviction

    public func revokeAccess(scope: CacheScopeKey, resourceId: String) async {
        let mKey = manifestKey(scope: scope, resourceId: resourceId)
        for (dedupKey, flight) in inFlightTransfers where flight.resourceKey == mKey {
            flight.task.cancel()
            inFlightTransfers.removeValue(forKey: dedupKey)
        }
        inFlightResourceKeys.remove(mKey)

        if let existing = entries.removeValue(forKey: mKey) {
            let url = fileURL(forRelativePath: existing.relativePath)
            if fileManager.fileExists(atPath: url.path) {
                try? fileManager.removeItem(at: url)
            }
            saveManifest()
            if existing.isPdf, let contentItemId = existing.contentItemId {
                onPdfInvalidated?(contentItemId)
            }
            onCacheChanged?()
        }
    }

    private func isEntryProtected(manifestKey: String, entry: CachedResourceEntry) -> Bool {
        if protectedResourceIds.contains(entry.resourceId) {
            return true
        }
        if let contentItemId = entry.contentItemId, protectedResourceIds.contains("content:\(contentItemId)") {
            return true
        }
        if inFlightResourceKeys.contains(manifestKey) {
            return true
        }
        return false
    }

    private func ensureCapacityForIncoming(bytes incomingBytes: Int64) async -> Bool {
        let ok = await enforceCapacityAndHeadroom(incomingBytes: incomingBytes)
        return ok
    }

    /// True LRU eviction: evicts strictly by lowest `lastAccessedAt` only when total cache exceeds
    /// effective max cache bytes or headroom floor. Never evicts protected resources.
    @discardableResult
    public func enforceCapacityAndHeadroom(incomingBytes: Int64 = 0) async -> Bool {
        let currentTotal = totalCachedBytes()
        let available = diskSpaceProvider.availableBytes(at: cacheRootURL)
        let headroomNeeded = (available - incomingBytes) < minFreeHeadroomBytes
        let maxBytes = effectiveMaxCacheBytes()
        let overLimit = (currentTotal + incomingBytes) > maxBytes

        guard overLimit || headroomNeeded else {
            return true
        }

        // Sort unprotected entries by oldest lastAccessedAt first (true LRU)
        let candidates = entries
            .filter { !isEntryProtected(manifestKey: $0.key, entry: $0.value) }
            .sorted { lhs, rhs in
                if lhs.value.lastAccessedAt != rhs.value.lastAccessedAt {
                    return lhs.value.lastAccessedAt < rhs.value.lastAccessedAt
                }
                if lhs.value.createdAt != rhs.value.createdAt {
                    return lhs.value.createdAt < rhs.value.createdAt
                }
                return lhs.value.relativePath < rhs.value.relativePath
            }

        var runningTotal = currentTotal
        var runningAvailable = available
        var evictedAny = false

        for (key, entry) in candidates {
            let currentMax: Int64
            if let tierLimit = settings.maxCacheTier.byteLimit {
                currentMax = min(tierLimit, max(0, runningAvailable - minFreeHeadroomBytes + runningTotal))
            } else {
                currentMax = max(0, runningAvailable - minFreeHeadroomBytes + runningTotal)
            }
            let stillOverLimit = (runningTotal + incomingBytes) > currentMax
            let stillNeedsHeadroom = (runningAvailable - incomingBytes) < minFreeHeadroomBytes
            if !stillOverLimit && !stillNeedsHeadroom {
                break
            }

            let url = fileURL(forRelativePath: entry.relativePath)
            if fileManager.fileExists(atPath: url.path) {
                try? fileManager.removeItem(at: url)
            }
            entries.removeValue(forKey: key)
            runningTotal -= entry.actualBytes
            runningAvailable += entry.actualBytes
            evictedAny = true

            if entry.isPdf, let contentItemId = entry.contentItemId {
                onPdfInvalidated?(contentItemId)
            }
        }

        if evictedAny {
            saveManifest()
            onCacheChanged?()
        }

        let finalTotal = totalCachedBytes()
        let finalMax: Int64
        if let tierLimit = settings.maxCacheTier.byteLimit {
            finalMax = min(tierLimit, max(0, runningAvailable - minFreeHeadroomBytes + finalTotal))
        } else {
            finalMax = max(0, runningAvailable - minFreeHeadroomBytes + finalTotal)
        }
        let headroomSatisfied = (runningAvailable - incomingBytes) >= minFreeHeadroomBytes
        let limitSatisfied = (finalTotal + incomingBytes) <= finalMax
        return headroomSatisfied && limitSatisfied
    }

    // MARK: - Clear Course / Clear All (Respecting Protection)

    public func clearCourse(courseId: String) -> ClearCacheResult {
        var deletedBytes: Int64 = 0
        var deletedCount = 0
        var protectedBytes: Int64 = 0
        var protectedCount = 0

        let matching = entries.filter { $0.value.scope.courseId == CacheScopeKey.sanitizeSegment(courseId) }
        for (key, entry) in matching {
            if isEntryProtected(manifestKey: key, entry: entry) {
                protectedBytes += entry.actualBytes
                protectedCount += 1
                continue
            }
            let url = fileURL(forRelativePath: entry.relativePath)
            if fileManager.fileExists(atPath: url.path) {
                try? fileManager.removeItem(at: url)
            }
            entries.removeValue(forKey: key)
            deletedBytes += entry.actualBytes
            deletedCount += 1
            if entry.isPdf, let contentItemId = entry.contentItemId {
                onPdfInvalidated?(contentItemId)
            }
        }

        if deletedCount > 0 {
            saveManifest()
            onCacheChanged?()
        }

        return ClearCacheResult(
            deletedBytes: deletedBytes,
            deletedCount: deletedCount,
            protectedBytes: protectedBytes,
            protectedCount: protectedCount
        )
    }

    public func clearAll() -> ClearCacheResult {
        var deletedBytes: Int64 = 0
        var deletedCount = 0
        var protectedBytes: Int64 = 0
        var protectedCount = 0

        for (key, entry) in entries {
            if isEntryProtected(manifestKey: key, entry: entry) {
                protectedBytes += entry.actualBytes
                protectedCount += 1
                continue
            }
            let url = fileURL(forRelativePath: entry.relativePath)
            if fileManager.fileExists(atPath: url.path) {
                try? fileManager.removeItem(at: url)
            }
            entries.removeValue(forKey: key)
            deletedBytes += entry.actualBytes
            deletedCount += 1
            if entry.isPdf, let contentItemId = entry.contentItemId {
                onPdfInvalidated?(contentItemId)
            }
        }

        if deletedCount > 0 {
            saveManifest()
            onCacheChanged?()
        }

        return ClearCacheResult(
            deletedBytes: deletedBytes,
            deletedCount: deletedCount,
            protectedBytes: protectedBytes,
            protectedCount: protectedCount
        )
    }

    // MARK: - Manifest Persistence & Startup Reconciliation

    private static func loadManifest(from url: URL, fileManager: FileManager) -> [String: CachedResourceEntry] {
        guard fileManager.fileExists(atPath: url.path),
              let data = try? Data(contentsOf: url) else {
            return [:]
        }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .millisecondsSince1970
        guard let payload = try? decoder.decode(ManifestPayload.self, from: data) else {
            return [:]
        }
        return payload.entries
    }

    private func saveManifest() {
        try? fileManager.createDirectory(at: cacheRootURL, withIntermediateDirectories: true)
        let payload = ManifestPayload(entries: entries)
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys]
        encoder.dateEncodingStrategy = .millisecondsSince1970
        guard let data = try? encoder.encode(payload) else { return }
        let tmp = cacheRootURL.appendingPathComponent(".manifest.tmp", isDirectory: false)
        do {
            try data.write(to: tmp, options: .atomic)
            if fileManager.fileExists(atPath: manifestURL.path) {
                try fileManager.removeItem(at: manifestURL)
            }
            try fileManager.moveItem(at: tmp, to: manifestURL)
        } catch {
            try? fileManager.removeItem(at: tmp)
        }
    }

    private static func cleanupStaleTempFiles(in rootURL: URL, fileManager: FileManager) {
        guard let enumerator = fileManager.enumerator(
            at: rootURL,
            includingPropertiesForKeys: [.isRegularFileKey],
            options: []
        ) else {
            return
        }
        for case let url as URL in enumerator {
            if url.pathExtension == "tmp" {
                try? fileManager.removeItem(at: url)
            }
        }
    }

    private static func reconcileLoadedEntries(
        _ loaded: [String: CachedResourceEntry],
        cacheRootURL: URL,
        manifestURL: URL,
        fileManager: FileManager
    ) -> [String: CachedResourceEntry] {
        var reconciled = loaded
        var changed = false
        for (key, entry) in loaded {
            let url = cacheRootURL.appendingPathComponent(entry.relativePath, isDirectory: false)
            if !fileManager.fileExists(atPath: url.path) {
                reconciled.removeValue(forKey: key)
                changed = true
            }
        }
        if changed {
            let payload = ManifestPayload(entries: reconciled)
            let encoder = JSONEncoder()
            encoder.outputFormatting = [.sortedKeys]
            encoder.dateEncodingStrategy = .millisecondsSince1970
            if let data = try? encoder.encode(payload) {
                try? data.write(to: manifestURL, options: .atomic)
            }
        }
        return reconciled
    }
}
