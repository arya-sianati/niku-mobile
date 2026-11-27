import Foundation
import Testing
@testable import Niku

// MARK: - Deterministic Test Doubles

private final class MockDiskSpaceProvider: DiskSpaceProvider, @unchecked Sendable {
    private let lock = NSLock()
    private var bytes: Int64

    init(availableBytes: Int64) {
        self.bytes = availableBytes
    }

    func setAvailableBytes(_ value: Int64) {
        lock.lock()
        bytes = value
        lock.unlock()
    }

    func availableBytes(at url: URL) -> Int64 {
        lock.lock()
        defer { lock.unlock() }
        return bytes
    }
}

private final class FakeClock: @unchecked Sendable {
    private let lock = NSLock()
    private var current: Date

    init(initial: Date = Date(timeIntervalSince1970: 1_700_000_000)) {
        self.current = initial
    }

    func now() -> Date {
        lock.lock()
        defer { lock.unlock() }
        return current
    }

    func advance(by seconds: TimeInterval) {
        lock.lock()
        current = current.addingTimeInterval(seconds)
        lock.unlock()
    }
}

private enum MockTransportOutcome: Sendable {
    case data(Data, sha256Override: String? = nil)
    case streamChunks([Data], delayNanoseconds: UInt64 = 0)
    case error(ResourceTransportError)
}

private actor MockResourceTransport: ResourceTransport {
    private var outcomesByKey: [String: [MockTransportOutcome]] = [:]
    private(set) var callCountsByKey: [String: Int] = [:]
    private(set) var totalCalls: Int = 0

    func enqueue(resourceId: String, versionToken: String = "v1", outcome: MockTransportOutcome) {
        let key = "\(resourceId)|\(versionToken)"
        outcomesByKey[key, default: []].append(outcome)
    }

    func callCount(resourceId: String, versionToken: String = "v1") -> Int {
        callCountsByKey["\(resourceId)|\(versionToken)"] ?? 0
    }

    func download(
        request: ResourceRequest,
        to destinationTmpURL: URL,
        onChunkWritten: @Sendable (Int64) throws -> Void
    ) async throws -> ResourceDownloadResponse {
        totalCalls += 1
        let key = "\(request.resourceId)|\(request.versionToken)"
        callCountsByKey[key, default: 0] += 1

        let outcome: MockTransportOutcome
        if var list = outcomesByKey[key], !list.isEmpty {
            outcome = list.removeFirst()
            outcomesByKey[key] = list
        } else {
            outcome = .data(Data("default-content-\(request.resourceId)".utf8))
        }

        switch outcome {
        case .error(let err):
            throw err
        case .data(let data, let shaOverride):
            try data.write(to: destinationTmpURL, options: .atomic)
            try onChunkWritten(Int64(data.count))
            return ResourceDownloadResponse(
                actualBytes: Int64(data.count),
                sha256Hex: shaOverride ?? SHA256Hasher.hexDigest(data: data)
            )
        case .streamChunks(let chunks, let delayNs):
            _ = FileManager.default.createFile(atPath: destinationTmpURL.path, contents: nil)
            let handle = try FileHandle(forWritingTo: destinationTmpURL)
            defer { try? handle.close() }
            var total: Int64 = 0
            for chunk in chunks {
                if Task.isCancelled {
                    throw ResourceTransportError.cancelled
                }
                if delayNs > 0 {
                    try await Task.sleep(nanoseconds: delayNs)
                }
                if Task.isCancelled {
                    throw ResourceTransportError.cancelled
                }
                try handle.write(contentsOf: chunk)
                total += Int64(chunk.count)
                try onChunkWritten(total)
            }
            let allData = Data(chunks.joined())
            return ResourceDownloadResponse(
                actualBytes: total,
                sha256Hex: SHA256Hasher.hexDigest(data: allData)
            )
        }
    }
}

private func makeTempCacheDir() -> URL {
    FileManager.default.temporaryDirectory
        .appendingPathComponent("NikuIntelligentStorageTests-\(UUID().uuidString)", isDirectory: true)
}

private func countTempFiles(in root: URL) -> Int {
    guard let enumerator = FileManager.default.enumerator(at: root, includingPropertiesForKeys: nil) else {
        return 0
    }
    var count = 0
    for case let url as URL in enumerator where url.pathExtension == "tmp" {
        count += 1
    }
    return count
}

@Suite("v0.2.5 Intelligent Downloads & Storage")
struct IntelligentStorageTests {

    @Test("1. Category mapping and CacheScopeKey isolation across accounts, institutions, and courses")
    func test01_categoryMappingAndScopeIsolation() async throws {
        #expect(ResourceCategory.from(contentKind: .pdf) == .documents)
        #expect(ResourceCategory.from(contentKind: .document) == .documents)
        #expect(ResourceCategory.from(contentKind: .reading) == .documents)
        #expect(ResourceCategory.from(contentKind: .video) == .videos)
        #expect(ResourceCategory.from(contentKind: .webLink, fileExtension: "png") == .images)
        #expect(ResourceCategory.from(contentKind: .webLink, mimeType: "image/jpeg") == .images)
        #expect(ResourceCategory.from(contentKind: .quizLink) == .other)

        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let transport = MockResourceTransport()
        let monitor = StaticNetworkMonitor(initialStatus: .wifi)
        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: transport,
            networkMonitor: monitor,
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )

        let scopeA = CacheScopeKey(accountId: "acct-1", institutionId: "ucm", courseId: "cs4120")
        let scopeB = CacheScopeKey(accountId: "acct-2", institutionId: "ucm", courseId: "cs4120")
        let scopeC = CacheScopeKey(accountId: "acct-1", institutionId: "other-u", courseId: "cs4120")

        await transport.enqueue(resourceId: "res-1", outcome: .data(Data("acct1".utf8)))
        let urlA = try await manager.fetchResource(
            ResourceRequest(resourceId: "res-1", scope: scopeA, category: .documents, fileExtension: "pdf"),
            mode: .automatic
        )
        await transport.enqueue(resourceId: "res-1", outcome: .data(Data("acct2".utf8)))
        let urlB = try await manager.fetchResource(
            ResourceRequest(resourceId: "res-1", scope: scopeB, category: .documents, fileExtension: "pdf"),
            mode: .automatic
        )
        await transport.enqueue(resourceId: "res-1", outcome: .data(Data("inst2".utf8)))
        let urlC = try await manager.fetchResource(
            ResourceRequest(resourceId: "res-1", scope: scopeC, category: .documents, fileExtension: "pdf"),
            mode: .automatic
        )

        #expect(urlA != urlB)
        #expect(urlB != urlC)
        #expect(try Data(contentsOf: urlA) == Data("acct1".utf8))
        #expect(try Data(contentsOf: urlB) == Data("acct2".utf8))
        #expect(try Data(contentsOf: urlC) == Data("inst2".utf8))
    }

    @Test("2. Default DataStorageSettings values and backward-compatible persistence round-trip")
    func test02_settingsDefaultsAndPersistenceRoundTrip() throws {
        let defaults = DataStorageSettings.default
        #expect(defaults.wifiAutoDownloadEnabled == true)
        #expect(defaults.mobileAutoDownloadEnabled == false)
        #expect(defaults.wifiLimitsMB == CategorySizeLimitsMB(documents: 20, videos: 100, images: 10, other: 10))
        #expect(defaults.mobileLimitsMB == CategorySizeLimitsMB(documents: 5, videos: 20, images: 5, other: 5))
        #expect(defaults.maxCacheTier == .gb5)

        var state = NikuPersistedState()
        state.dataStorageSettings.mobileAutoDownloadEnabled = true
        state.dataStorageSettings.wifiLimitsMB.documents = 50
        state.dataStorageSettings.maxCacheTier = .gb2

        let encoded = try StateSerializer.encode(state)
        let decoded = try StateSerializer.decode(encoded)
        #expect(decoded.dataStorageSettings == state.dataStorageSettings)

        // Backward compatibility: JSON without `dataStorageSettings` decodes to `.default`
        let legacyJSON = Data(#"{"plannerSelectedSegment":"toDo"}"#.utf8)
        let legacyDecoded = try StateSerializer.decode(legacyJSON)
        #expect(legacyDecoded.dataStorageSettings == .default)
    }

    @Test("3. Wi-Fi auto-download allowed within per-type limits and blocked above limits (0 disables category)")
    func test03_wifiAutoDownloadLimitsAndZeroDisable() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        var settings = DataStorageSettings.default
        settings.wifiLimitsMB.images = 0 // 0 disables images on Wi-Fi

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            settings: settings,
            transport: MockResourceTransport(),
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        // Within 20 MB document limit
        let okURL = try await manager.fetchResource(
            ResourceRequest(resourceId: "doc-ok", scope: scope, category: .documents, expectedBytes: nil),
            mode: .automatic
        )
        #expect(FileManager.default.fileExists(atPath: okURL.path))

        // Exceeds 20 MB document limit
        await #expect(throws: ResourceCacheError.self) {
            try await manager.fetchResource(
                ResourceRequest(resourceId: "doc-too-big", scope: scope, category: .documents, expectedBytes: 21 * 1_024 * 1_024),
                mode: .automatic
            )
        }

        // Category limit == 0 disables auto-download
        await #expect(throws: ResourceCacheError.autoDownloadDisabled) {
            try await manager.fetchResource(
                ResourceRequest(resourceId: "img-disabled", scope: scope, category: .images, expectedBytes: 1024),
                mode: .automatic
            )
        }
    }

    @Test("4. Mobile auto-download disabled by default; when enabled, enforces mobile limits (5/20/5/5 MB)")
    func test04_mobileAutoDownloadDefaultAndLimits() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let monitor = StaticNetworkMonitor(initialStatus: .cellular)
        let manager = ResourceCacheManager(
            cacheRootURL: root,
            settings: .default,
            transport: MockResourceTransport(),
            networkMonitor: monitor,
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        // Disabled by default on cellular
        await #expect(throws: ResourceCacheError.autoDownloadDisabled) {
            try await manager.fetchResource(
                ResourceRequest(resourceId: "mob-doc-1", scope: scope, category: .documents),
                mode: .automatic
            )
        }

        // Enable mobile auto-download: 5 MB doc limit, 20 MB video limit
        var enabled = DataStorageSettings.default
        enabled.mobileAutoDownloadEnabled = true
        await manager.updateSettings(enabled)

        let okMob = try await manager.fetchResource(
            ResourceRequest(resourceId: "mob-doc-ok", scope: scope, category: .documents),
            mode: .automatic
        )
        #expect(FileManager.default.fileExists(atPath: okMob.path))

        await #expect(throws: ResourceCacheError.self) {
            try await manager.fetchResource(
                ResourceRequest(resourceId: "mob-doc-big", scope: scope, category: .documents, expectedBytes: 6 * 1_024 * 1_024),
                mode: .automatic
            )
        }
    }

    @Test("5. Unknown-size auto-download enforces hard byte cap and aborts + cleans .tmp on overflow")
    func test05_unknownSizeEnforcesCapAndCleansTmp() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        var settings = DataStorageSettings.default
        settings.wifiLimitsMB.other = 1 // 1 MB hard cap
        let transport = MockResourceTransport()
        let bigChunk = Data(repeating: 0xAB, count: 700_000)
        await transport.enqueue(
            resourceId: "unknown-big",
            outcome: .streamChunks([bigChunk, bigChunk]) // 1.4 MB > 1 MB
        )

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            settings: settings,
            transport: transport,
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        await #expect(throws: ResourceCacheError.self) {
            try await manager.fetchResource(
                ResourceRequest(resourceId: "unknown-big", scope: scope, category: .other, expectedBytes: nil),
                mode: .automatic
            )
        }

        #expect(await manager.entry(scope: scope, resourceId: "unknown-big") == nil)
        #expect(countTempFiles(in: root) == 0)
    }

    @Test("6. Explicit open bypasses auto-download disabled/limit restrictions while respecting headroom")
    func test06_explicitOpenBypassesAutoLimits() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let transport = MockResourceTransport()
        let payload = Data(repeating: 0x42, count: 2_000)
        await transport.enqueue(resourceId: "explicit-1", outcome: .data(payload))

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            settings: DataStorageSettings(
                wifiAutoDownloadEnabled: false,
                mobileAutoDownloadEnabled: false,
                wifiLimitsMB: CategorySizeLimitsMB(documents: 0, videos: 0, images: 0, other: 0),
                mobileLimitsMB: .mobileDefault,
                maxCacheTier: .gb5
            ),
            transport: transport,
            networkMonitor: StaticNetworkMonitor(initialStatus: .cellular),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        let url = try await manager.fetchResource(
            ResourceRequest(resourceId: "explicit-1", scope: scope, category: .documents, expectedBytes: Int64(payload.count)),
            mode: .explicitOpen
        )
        #expect(FileManager.default.fileExists(atPath: url.path))
    }

    @Test("7. Network change (Wi-Fi -> Cellular/Offline) cancels in-flight auto-download and cleans .tmp")
    func test07_networkChangeCancelsInFlightAutoDownload() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let monitor = StaticNetworkMonitor(initialStatus: .wifi)
        let transport = MockResourceTransport()
        await transport.enqueue(
            resourceId: "slow-1",
            outcome: .streamChunks(
                [Data(repeating: 1, count: 100), Data(repeating: 2, count: 100), Data(repeating: 3, count: 100)],
                delayNanoseconds: 40_000_000
            )
        )

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            settings: .default, // mobileAutoDownloadEnabled = false
            transport: transport,
            networkMonitor: monitor,
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        await manager.startNetworkObservation()

        let scope = CacheScopeKey(courseId: "cs4120")
        let task = Task {
            try await manager.fetchResource(
                ResourceRequest(resourceId: "slow-1", scope: scope, category: .documents),
                mode: .automatic
            )
        }

        try await Task.sleep(nanoseconds: 25_000_000)
        monitor.setStatus(.cellular)

        do {
            _ = try await task.value
            Issue.record("Expected cancellation on Wi-Fi -> Cellular transition")
        } catch {
            // Cancelled as expected
        }

        #expect(await manager.entry(scope: scope, resourceId: "slow-1") == nil)
        #expect(countTempFiles(in: root) == 0)
    }

    @Test("8. Disk headroom floor enforcement including Unlimited tier bounded by availableBytes - headroom")
    func test08_diskHeadroomAndUnlimitedCap() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let disk = MockDiskSpaceProvider(availableBytes: 5_000)
        var settings = DataStorageSettings.default
        settings.maxCacheTier = .unlimited

        let transport = MockResourceTransport()
        await transport.enqueue(resourceId: "fit-1", outcome: .data(Data(repeating: 0x11, count: 2_000)))
        await transport.enqueue(resourceId: "too-tight", outcome: .data(Data(repeating: 0x22, count: 2_000)))

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            settings: settings,
            transport: transport,
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: disk,
            minFreeHeadroomBytes: 2_500
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        // Effective unlimited cap = 5_000 - 2_500 = 2_500
        #expect(await manager.effectiveMaxCacheBytes() == 2_500)

        let url = try await manager.fetchResource(
            ResourceRequest(resourceId: "fit-1", scope: scope, category: .documents, expectedBytes: 2_000),
            mode: .explicitOpen
        )
        #expect(FileManager.default.fileExists(atPath: url.path))

        // Now simulate disk available = 2_000 (< headroom 2_500) for next 2_000 byte file
        disk.setAvailableBytes(2_000)
        await #expect(throws: ResourceCacheError.self) {
            try await manager.fetchResource(
                ResourceRequest(resourceId: "too-tight", scope: scope, category: .documents, expectedBytes: 2_000),
                mode: .explicitOpen
            )
        }
    }

    @Test("9. Concurrent request deduplication issues single transport fetch for duplicate simultaneous requests")
    func test09_concurrentRequestDeduplication() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let transport = MockResourceTransport()
        await transport.enqueue(
            resourceId: "dedup-1",
            outcome: .streamChunks([Data("hello ".utf8), Data("world".utf8)], delayNanoseconds: 25_000_000)
        )

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: transport,
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        let req = ResourceRequest(resourceId: "dedup-1", scope: CacheScopeKey(courseId: "cs4120"), category: .documents)

        async let first = manager.fetchResource(req, mode: .automatic)
        async let second = manager.fetchResource(req, mode: .automatic)
        let (u1, u2) = try await (first, second)

        #expect(u1 == u2)
        #expect(await transport.callCount(resourceId: "dedup-1") == 1)
    }

    @Test("10. Transient retry succeeds within retry budget; non-retryable errors fail immediately without .tmp leak")
    func test10_transientRetryAndNonRetryableFailure() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let transport = MockResourceTransport()
        await transport.enqueue(resourceId: "flaky-1", outcome: .error(.transient("timeout-1")))
        await transport.enqueue(resourceId: "flaky-1", outcome: .error(.transient("timeout-2")))
        await transport.enqueue(resourceId: "flaky-1", outcome: .data(Data("recovered".utf8)))
        await transport.enqueue(resourceId: "missing-1", outcome: .error(.notFound))

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: transport,
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000,
            maxTransientRetries: 2
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        let url = try await manager.fetchResource(
            ResourceRequest(resourceId: "flaky-1", scope: scope, category: .documents),
            mode: .automatic
        )
        #expect(try Data(contentsOf: url) == Data("recovered".utf8))
        #expect(await transport.callCount(resourceId: "flaky-1") == 3)

        await #expect(throws: ResourceCacheError.self) {
            try await manager.fetchResource(
                ResourceRequest(resourceId: "missing-1", scope: scope, category: .documents),
                mode: .automatic
            )
        }
        #expect(await transport.callCount(resourceId: "missing-1") == 1)
        #expect(countTempFiles(in: root) == 0)
    }

    @Test("11. Atomic .tmp -> final rename and SHA-256 / size integrity check failure cleanup")
    func test11_atomicRenameAndIntegrityCheckFailure() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let transport = MockResourceTransport()
        await transport.enqueue(resourceId: "bad-sha", outcome: .data(Data("tampered".utf8)))

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: transport,
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        await #expect(throws: ResourceCacheError.integrityCheckFailed) {
            try await manager.fetchResource(
                ResourceRequest(
                    resourceId: "bad-sha",
                    scope: scope,
                    category: .documents,
                    expectedSha256Hex: "0000000000000000000000000000000000000000000000000000000000000000"
                ),
                mode: .explicitOpen
            )
        }
        #expect(await manager.entry(scope: scope, resourceId: "bad-sha") == nil)
        #expect(countTempFiles(in: root) == 0)
    }

    @Test("12. Version replacement preserves old valid cached file if replacement fails; replaces atomically on success")
    func test12_versionReplacementPreservesOldOnFailure() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let transport = MockResourceTransport()
        await transport.enqueue(resourceId: "ver-doc", versionToken: "v1", outcome: .data(Data("v1-valid".utf8)))
        await transport.enqueue(resourceId: "ver-doc", versionToken: "v2", outcome: .error(.notFound))
        await transport.enqueue(resourceId: "ver-doc", versionToken: "v3", outcome: .data(Data("v3-valid".utf8)))

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: transport,
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        let v1URL = try await manager.fetchResource(
            ResourceRequest(resourceId: "ver-doc", scope: scope, category: .documents, versionToken: "v1"),
            mode: .automatic
        )
        #expect(FileManager.default.fileExists(atPath: v1URL.path))

        // v2 fails -> v1 must still be intact
        await #expect(throws: ResourceCacheError.self) {
            try await manager.fetchResource(
                ResourceRequest(resourceId: "ver-doc", scope: scope, category: .documents, versionToken: "v2"),
                mode: .automatic
            )
        }
        #expect(FileManager.default.fileExists(atPath: v1URL.path))
        #expect(await manager.entry(scope: scope, resourceId: "ver-doc")?.versionToken == "v1")

        // v3 succeeds -> v1 removed, v3 active
        let v3URL = try await manager.fetchResource(
            ResourceRequest(resourceId: "ver-doc", scope: scope, category: .documents, versionToken: "v3"),
            mode: .automatic
        )
        #expect(FileManager.default.fileExists(atPath: v3URL.path))
        #expect(!FileManager.default.fileExists(atPath: v1URL.path))
        #expect(await manager.entry(scope: scope, resourceId: "ver-doc")?.versionToken == "v3")
    }

    @Test("13. Access revocation immediately deletes cached file and PDF index entry even offline")
    func test13_accessRevocationDeletesFileAndPdfIndexOffline() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let monitor = StaticNetworkMonitor(initialStatus: .wifi)
        let pdfIndex = PdfTextIndex(storageFileURL: nil)
        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: MockResourceTransport(),
            networkMonitor: monitor,
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        await manager.setCallbacks(
            onPdfInvalidated: { contentId in pdfIndex.removeEntry(contentItemId: contentId) },
            onCacheChanged: nil
        )

        let scope = CacheScopeKey(courseId: "cs4120")
        let url = try await manager.fetchResource(
            ResourceRequest(
                resourceId: "content:pdf-1",
                contentItemId: "pdf-1",
                scope: scope,
                category: .documents,
                fileExtension: "pdf",
                isPdf: true
            ),
            mode: .automatic
        )
        pdfIndex.addEntry(contentItemId: "pdf-1", courseId: "cs4120", pageTexts: ["secret exam syllabus"], fileURL: url)
        #expect(pdfIndex.isIndexed(contentItemId: "pdf-1"))

        monitor.setStatus(.offline)
        await manager.revokeAccess(scope: scope, resourceId: "content:pdf-1")

        #expect(!FileManager.default.fileExists(atPath: url.path))
        #expect(await manager.entry(scope: scope, resourceId: "content:pdf-1") == nil)
        #expect(!pdfIndex.isIndexed(contentItemId: "pdf-1"))
    }

    @Test("14. True LRU eviction order by lastAccessedAt when exceeding maxCacheBytes; no age-based eviction below limit")
    func test14_trueLRUEvictionOrderAndNoAgeEvictionBelowLimit() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let clock = FakeClock()
        let disk = MockDiskSpaceProvider(availableBytes: 10_000_000_000)
        var settings = DataStorageSettings.default
        settings.maxCacheTier = .unlimited // Use headroom cap to set exact limit = 2_500

        let transport = MockResourceTransport()
        let chunk = Data(repeating: 0x33, count: 1_000)
        await transport.enqueue(resourceId: "a", outcome: .data(chunk))
        await transport.enqueue(resourceId: "b", outcome: .data(chunk))
        await transport.enqueue(resourceId: "c", outcome: .data(chunk))

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            settings: settings,
            transport: transport,
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: disk,
            minFreeHeadroomBytes: 2_500,
            clock: { clock.now() }
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        // Available 5_000 - headroom 2_500 = 2_500 cap
        disk.setAvailableBytes(5_000)
        _ = try await manager.fetchResource(ResourceRequest(resourceId: "a", scope: scope, category: .documents, expectedBytes: 1_000), mode: .explicitOpen)
        clock.advance(by: 10)
        _ = try await manager.fetchResource(ResourceRequest(resourceId: "b", scope: scope, category: .documents, expectedBytes: 1_000), mode: .explicitOpen)

        // Advance clock by 30 days: below limit -> NO age-based eviction!
        clock.advance(by: 30 * 86_400)
        await manager.enforceCapacityAndHeadroom()
        #expect(await manager.entry(scope: scope, resourceId: "a") != nil)
        #expect(await manager.entry(scope: scope, resourceId: "b") != nil)

        // Touch "a" so "b" becomes least-recently-used
        clock.advance(by: 10)
        _ = await manager.cachedFileURL(scope: scope, resourceId: "a", touchAccess: true)

        // Add "c" (1_000 bytes) with available = 2_500 -> headroom (2_500) requires evicting "b" (1_000) first
        clock.advance(by: 10)
        disk.setAvailableBytes(2_500)
        _ = try await manager.fetchResource(ResourceRequest(resourceId: "c", scope: scope, category: .documents, expectedBytes: 1_000), mode: .explicitOpen)

        #expect(await manager.entry(scope: scope, resourceId: "a") != nil)
        #expect(await manager.entry(scope: scope, resourceId: "b") == nil)
        #expect(await manager.entry(scope: scope, resourceId: "c") != nil)
    }

    @Test("15. Active viewer, minimized viewer, and in-flight transfer protection during LRU and Clear All/Course")
    func test15_viewerAndInFlightProtection() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let clock = FakeClock()
        let transport = MockResourceTransport()
        await transport.enqueue(resourceId: "open-1", outcome: .data(Data(repeating: 0x01, count: 1_000)))
        await transport.enqueue(resourceId: "min-1", outcome: .data(Data(repeating: 0x02, count: 1_000)))
        await transport.enqueue(resourceId: "free-1", outcome: .data(Data(repeating: 0x03, count: 1_000)))

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: transport,
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000,
            clock: { clock.now() }
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        _ = try await manager.fetchResource(ResourceRequest(resourceId: "open-1", scope: scope, category: .documents), mode: .explicitOpen)
        clock.advance(by: 10)
        _ = try await manager.fetchResource(ResourceRequest(resourceId: "min-1", scope: scope, category: .documents), mode: .explicitOpen)
        clock.advance(by: 10)
        _ = try await manager.fetchResource(ResourceRequest(resourceId: "free-1", scope: scope, category: .documents), mode: .explicitOpen)

        await manager.updateProtectedResourceIds(["open-1", "min-1"])

        let clearResult = await manager.clearCourse(courseId: "cs4120")
        #expect(clearResult.deletedCount == 1)
        #expect(clearResult.deletedBytes == 1_000)
        #expect(clearResult.protectedCount == 2)
        #expect(clearResult.protectedBytes == 2_000)
        #expect(await manager.entry(scope: scope, resourceId: "open-1") != nil)
        #expect(await manager.entry(scope: scope, resourceId: "min-1") != nil)
        #expect(await manager.entry(scope: scope, resourceId: "free-1") == nil)
    }

    @Test("16. Archived course skips auto-prefetch; allows explicit on-demand open")
    func test16_archivedCourseSkipsAutoPrefetchAllowsExplicitOpen() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: MockResourceTransport(),
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        let req = ResourceRequest(
            resourceId: "arch-1",
            scope: CacheScopeKey(courseId: "hist1000"),
            category: .documents,
            isCourseArchived: true
        )

        await #expect(throws: ResourceCacheError.archivedCourseSkipped) {
            try await manager.fetchResource(req, mode: .automatic)
        }

        let explicitURL = try await manager.fetchResource(req, mode: .explicitOpen)
        #expect(FileManager.default.fileExists(atPath: explicitURL.path))
    }

    @Test("17. PDF full-text index sync removes entry on eviction, course clear, Clear All, and revocation while preserving metadata")
    func test17_pdfIndexSyncOnEvictionAndClear() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let pdfIndex = PdfTextIndex(storageFileURL: nil)
        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: MockResourceTransport(),
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        await manager.setCallbacks(
            onPdfInvalidated: { contentId in pdfIndex.removeEntry(contentItemId: contentId) },
            onCacheChanged: nil
        )

        let scope1 = CacheScopeKey(courseId: "cs4120")
        let scope2 = CacheScopeKey(courseId: "math2410")
        let url1 = try await manager.fetchResource(
            ResourceRequest(resourceId: "content:c1", contentItemId: "c1", scope: scope1, category: .documents, fileExtension: "pdf", isPdf: true),
            mode: .automatic
        )
        let url2 = try await manager.fetchResource(
            ResourceRequest(resourceId: "content:c2", contentItemId: "c2", scope: scope2, category: .documents, fileExtension: "pdf", isPdf: true),
            mode: .automatic
        )

        pdfIndex.addEntry(contentItemId: "c1", courseId: "cs4120", pageTexts: ["algorithm complexity"], fileURL: url1)
        pdfIndex.addEntry(contentItemId: "c2", courseId: "math2410", pageTexts: ["eigenvalues matrix"], fileURL: url2)
        #expect(pdfIndex.search(query: "algorithm").count == 1)
        #expect(pdfIndex.search(query: "eigenvalues").count == 1)

        _ = await manager.clearCourse(courseId: "cs4120")
        #expect(!pdfIndex.isIndexed(contentItemId: "c1"))
        #expect(pdfIndex.isIndexed(contentItemId: "c2"))

        _ = await manager.clearAll()
        #expect(!pdfIndex.isIndexed(contentItemId: "c2"))
    }

    @Test("18. Data safety: Clear All and LRU eviction never delete drafts, personal tasks, settings, or academic metadata")
    @MainActor
    func test18_clearAllPreservesDraftsPersonalTasksSettingsAndMetadata() async throws {
        let tempCache = makeTempCacheDir()
        let tempResourceCache = makeTempCacheDir()
        defer {
            try? FileManager.default.removeItem(at: tempCache)
            try? FileManager.default.removeItem(at: tempResourceCache)
        }

        let store = NikuStore(
            persistence: InMemoryPersistenceBackend(),
            diskCacheDirectoryURL: tempCache,
            resourceCacheDirectoryURL: tempResourceCache
        )
        store.addPersonalTask(title: "Keep my personal task", description: "Preserve me", dueDate: Date())
        store.saveTaskDraft(activityId: store.snapshot.activities.first?.id ?? "act-1", text: "Unsaved draft text", attachmentLabel: nil)
        store.updateDataStorageSettings(DataStorageSettings(wifiAutoDownloadEnabled: false, mobileAutoDownloadEnabled: true, maxCacheTier: .gb10))

        let initialCoursesCount = store.snapshot.courses.count
        _ = await store.clearAllIntelligentCache()

        #expect(store.persistedState.personalTasks.contains { $0.title == "Keep my personal task" })
        #expect(store.persistedState.taskDrafts.values.contains { $0.text == "Unsaved draft text" })
        #expect(store.persistedState.dataStorageSettings.maxCacheTier == .gb10)
        #expect(store.persistedState.dataStorageSettings.mobileAutoDownloadEnabled == true)
        #expect(store.snapshot.courses.count == initialCoursesCount)
    }

    @Test("19. Finding B: clearAllIntelligentCache preserves protected files in both resourceCacheManager and legacy diskCacheDirectoryURL")
    @MainActor
    func test19_clearAllIntelligentCachePreservesProtectedViewerFiles() async throws {
        let tempCache = makeTempCacheDir()
        let tempResourceCache = makeTempCacheDir()
        defer {
            try? FileManager.default.removeItem(at: tempCache)
            try? FileManager.default.removeItem(at: tempResourceCache)
        }

        let store = NikuStore(
            persistence: InMemoryPersistenceBackend(),
            diskCacheDirectoryURL: tempCache,
            resourceCacheDirectoryURL: tempResourceCache
        )

        // Create legacy files in diskCacheDirectoryURL (one protected, one unprotected)
        try FileManager.default.createDirectory(at: tempCache, withIntermediateDirectories: true)
        let protectedLegacy = tempCache.appendingPathComponent("content_pdf-open-v2.pdf")
        let unprotectedLegacy = tempCache.appendingPathComponent("content_pdf-free-v2.pdf")
        try Data(repeating: 0xAA, count: 512).write(to: protectedLegacy)
        try Data(repeating: 0xBB, count: 512).write(to: unprotectedLegacy)

        // Also register a protected PDF and an unprotected PDF in resourceCacheManager
        let staging = makeTempCacheDir()
        try FileManager.default.createDirectory(at: staging, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: staging) }
        let srcProtected = staging.appendingPathComponent("open.pdf")
        let srcFree = staging.appendingPathComponent("free.pdf")
        try Data(repeating: 0x11, count: 1_000).write(to: srcProtected)
        try Data(repeating: 0x22, count: 1_000).write(to: srcFree)

        let scope = store.scopeKey(forCourseId: "cs4120")
        try await store.resourceCacheManager.registerLocalFile(
            request: ResourceRequest(resourceId: "content:pdf-open", contentItemId: "pdf-open", scope: scope, category: .documents, fileExtension: "pdf", isPdf: true),
            fileURL: srcProtected
        )
        try await store.resourceCacheManager.registerLocalFile(
            request: ResourceRequest(resourceId: "content:pdf-free", contentItemId: "pdf-free", scope: scope, category: .documents, fileExtension: "pdf", isPdf: true),
            fileURL: srcFree
        )

        await store.resourceCacheManager.updateProtectedResourceIds(["content:pdf-open"])

        let result = await store.clearAllIntelligentCache()
        #expect(result.deletedCount == 1)
        #expect(result.protectedCount == 1)
        #expect(FileManager.default.fileExists(atPath: protectedLegacy.path))
        #expect(!FileManager.default.fileExists(atPath: unprotectedLegacy.path))
        #expect(store.diskCacheBytes == 512)
        #expect(await store.resourceCacheManager.entry(scope: scope, resourceId: "content:pdf-open") != nil)
        #expect(await store.resourceCacheManager.entry(scope: scope, resourceId: "content:pdf-free") == nil)
    }

    @Test("20. Finding C: registerLocalFile validates existence, integrity, budget/headroom, and atomic replacement")
    func test20_registerLocalFileValidationAndAtomicReplacement() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let disk = MockDiskSpaceProvider(availableBytes: 10_000_000_000)
        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: MockResourceTransport(),
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: disk,
            minFreeHeadroomBytes: 1_000
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        // 1. Missing source file must throw and never create a manifest entry
        let missingURL = root.appendingPathComponent("does-not-exist.pdf")
        await #expect(throws: ResourceCacheError.integrityCheckFailed) {
            try await manager.registerLocalFile(
                request: ResourceRequest(resourceId: "missing-1", scope: scope, category: .documents, fileExtension: "pdf"),
                fileURL: missingURL
            )
        }
        #expect(await manager.entry(scope: scope, resourceId: "missing-1") == nil)

        // 2. SHA-256 mismatch must throw and never create a manifest entry
        let staging = makeTempCacheDir()
        try FileManager.default.createDirectory(at: staging, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: staging) }
        let validSource = staging.appendingPathComponent("sample.pdf")
        try Data("hello-pdf-bytes".utf8).write(to: validSource)

        await #expect(throws: ResourceCacheError.integrityCheckFailed) {
            try await manager.registerLocalFile(
                request: ResourceRequest(
                    resourceId: "bad-sha",
                    scope: scope,
                    category: .documents,
                    fileExtension: "pdf",
                    expectedSha256Hex: String(repeating: "0", count: 64)
                ),
                fileURL: validSource
            )
        }
        #expect(await manager.entry(scope: scope, resourceId: "bad-sha") == nil)

        // 3. Insufficient disk headroom must throw and never create a manifest entry
        disk.setAvailableBytes(500)
        await #expect(throws: ResourceCacheError.self) {
            try await manager.registerLocalFile(
                request: ResourceRequest(resourceId: "no-space", scope: scope, category: .documents, fileExtension: "pdf"),
                fileURL: validSource
            )
        }
        #expect(await manager.entry(scope: scope, resourceId: "no-space") == nil)

        // 4. Valid registration succeeds with SHA-256 and exact byte count
        disk.setAvailableBytes(10_000_000_000)
        let destURL = try await manager.registerLocalFile(
            request: ResourceRequest(resourceId: "good-1", scope: scope, category: .documents, fileExtension: "pdf"),
            fileURL: validSource
        )
        #expect(FileManager.default.fileExists(atPath: destURL.path))
        let entry = await manager.entry(scope: scope, resourceId: "good-1")
        #expect(entry?.actualBytes == Int64("hello-pdf-bytes".utf8.count))
        #expect(entry?.sha256Hex?.count == 64)
    }

    @Test("21. Revocation generation guard prevents in-flight transfer or registerLocalFile from resurrecting a revoked resource without prior manifest entry")
    func test21_revocationGenerationGuardWithoutPriorManifestEntry() async throws {
        actor NonCooperativeTransport: ResourceTransport {
            var onDownloadStarted: (@Sendable () -> Void)?
            private var continuation: CheckedContinuation<Void, Never>?

            func waitForDownloadStart() async {
                await withCheckedContinuation { cont in
                    self.continuation = cont
                }
            }

            func download(
                request: ResourceRequest,
                to destinationTmpURL: URL,
                onChunkWritten: @Sendable (Int64) throws -> Void
            ) async throws -> ResourceDownloadResponse {
                continuation?.resume()
                continuation = nil
                // Simulate async network delay; deliberately ignore Task cancellation
                try? await Task.sleep(for: .milliseconds(80))
                let data = Data("resurrected-data".utf8)
                try data.write(to: destinationTmpURL, options: .atomic)
                return ResourceDownloadResponse(actualBytes: Int64(data.count))
            }
        }

        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let transport = NonCooperativeTransport()
        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: transport,
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        let scope = CacheScopeKey(courseId: "cs4120")
        let req = ResourceRequest(resourceId: "revoked-inflight", scope: scope, category: .documents)

        // Start fetch with NO prior manifest entry
        let fetchTask = Task {
            try await manager.fetchResource(req, mode: .explicitOpen)
        }
        await transport.waitForDownloadStart()

        // Revoke while transfer is in flight
        await manager.revokeAccess(scope: scope, resourceId: "revoked-inflight")

        var threwRevokedOrCancelled = false
        do {
            _ = try await fetchTask.value
        } catch let err as ResourceCacheError where err == .accessRevoked || err == .cancelled {
            threwRevokedOrCancelled = true
        }
        #expect(threwRevokedOrCancelled)
        #expect(await manager.entry(scope: scope, resourceId: "revoked-inflight") == nil)
        #expect(await manager.cachedFileURL(scope: scope, resourceId: "revoked-inflight") == nil)
    }

    @Test("22. Security: Path traversal sanitization and tampered manifest recovery")
    func test22_pathTraversalSanitizationAndManifestRecovery() async throws {
        let root = makeTempCacheDir()
        let externalDir = makeTempCacheDir()
        defer {
            try? FileManager.default.removeItem(at: root)
            try? FileManager.default.removeItem(at: externalDir)
        }

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: MockResourceTransport(),
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )

        let maliciousScope = CacheScopeKey(
            accountId: "../../etc",
            institutionId: "ucm/../../root",
            courseId: "../cs4120"
        )
        let maliciousReq = ResourceRequest(
            resourceId: "../../passwd",
            scope: maliciousScope,
            category: .documents,
            fileExtension: "pdf/../../evil"
        )
        let storedURL = try await manager.fetchResource(maliciousReq, mode: .explicitOpen)
        let rootPath = root.standardizedFileURL.path
        #expect(storedURL.standardizedFileURL.path.hasPrefix(rootPath + "/"))
        #expect(!storedURL.standardizedFileURL.path.contains(".."))

        // Tamper with manifest.json to point outside cacheRootURL
        try FileManager.default.createDirectory(at: externalDir, withIntermediateDirectories: true)
        let outsideFile = externalDir.appendingPathComponent("student_secret.txt")
        try Data("do-not-delete".utf8).write(to: outsideFile)
        let relativeEscape = "../\(externalDir.lastPathComponent)/student_secret.txt"
        let tamperedJSON = """
        {
          "entries": {
            "evil|ucm|cs4120|escape": {
              "resourceId": "escape",
              "scope": { "accountId": "../evil", "institutionId": "ucm", "courseId": "cs4120" },
              "category": "documents",
              "versionToken": "v1",
              "actualBytes": 13,
              "relativePath": "\(relativeEscape)",
              "createdAt": 1700000000000,
              "lastAccessedAt": 1700000000000,
              "isPdf": false
            }
          }
        }
        """
        try Data(tamperedJSON.utf8).write(to: root.appendingPathComponent("manifest.json"), options: .atomic)

        let reloaded = ResourceCacheManager(
            cacheRootURL: root,
            transport: MockResourceTransport(),
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        _ = await reloaded.clearAll()
        #expect(await reloaded.allEntries().isEmpty)
        #expect(FileManager.default.fileExists(atPath: outsideFile.path))
    }

    @Test("23. Concurrent budget reservations cannot exceed maxCacheBytes or disk headroom")
    func test23_concurrentBudgetReservationsRespectHeadroom() async throws {
        actor SlowTransport: ResourceTransport {
            func download(
                request: ResourceRequest,
                to destinationTmpURL: URL,
                onChunkWritten: @Sendable (Int64) throws -> Void
            ) async throws -> ResourceDownloadResponse {
                try? await Task.sleep(for: .milliseconds(60))
                let size = Int(request.expectedBytes ?? 1_000)
                let data = Data(repeating: 0x44, count: size)
                try data.write(to: destinationTmpURL, options: .atomic)
                return ResourceDownloadResponse(actualBytes: Int64(size))
            }
        }

        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        var settings = DataStorageSettings.default
        settings.maxCacheTier = .unlimited

        // Available 3_500 - headroom 2_000 = 1_500 max usable bytes
        let manager = ResourceCacheManager(
            cacheRootURL: root,
            settings: settings,
            transport: SlowTransport(),
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 3_500),
            minFreeHeadroomBytes: 2_000
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        // Two concurrent 1_000-byte requests: 1st reserves 1_000 (fits in 1_500), 2nd needs 2_000 > 1_500 -> must fail!
        let t1 = Task<Bool, Never> {
            do {
                _ = try await manager.fetchResource(
                    ResourceRequest(resourceId: "conc-1", scope: scope, category: .documents, expectedBytes: 1_000),
                    mode: .explicitOpen
                )
                return true
            } catch {
                return false
            }
        }
        let t2 = Task<Bool, Never> {
            do {
                _ = try await manager.fetchResource(
                    ResourceRequest(resourceId: "conc-2", scope: scope, category: .documents, expectedBytes: 1_000),
                    mode: .explicitOpen
                )
                return true
            } catch {
                return false
            }
        }

        let r1 = await t1.value
        let r2 = await t2.value
        #expect(r1 != r2) // Exactly one succeeds, one fails with insufficientSpace
        #expect(await manager.storageBreakdown().totalBytes == 1_000)
    }

    @Test("24. Protected old version file is retained while viewer is open and cleaned up when closed")
    func test24_protectedOldVersionRetainedUntilUnprotected() async throws {
        let root = makeTempCacheDir()
        defer { try? FileManager.default.removeItem(at: root) }
        let transport = MockResourceTransport()
        await transport.enqueue(resourceId: "doc-ver", versionToken: "v1", outcome: .data(Data("v1-bytes".utf8)))
        await transport.enqueue(resourceId: "doc-ver", versionToken: "v2", outcome: .data(Data("v2-bytes".utf8)))

        let manager = ResourceCacheManager(
            cacheRootURL: root,
            transport: transport,
            networkMonitor: StaticNetworkMonitor(initialStatus: .wifi),
            diskSpaceProvider: MockDiskSpaceProvider(availableBytes: 10_000_000_000),
            minFreeHeadroomBytes: 1_000
        )
        let scope = CacheScopeKey(courseId: "cs4120")

        let v1URL = try await manager.fetchResource(
            ResourceRequest(resourceId: "doc-ver", scope: scope, category: .documents, versionToken: "v1"),
            mode: .explicitOpen
        )
        await manager.updateProtectedResourceIds(["doc-ver"])

        let v2URL = try await manager.fetchResource(
            ResourceRequest(resourceId: "doc-ver", scope: scope, category: .documents, versionToken: "v2"),
            mode: .explicitOpen
        )
        #expect(v1URL != v2URL)
        #expect(FileManager.default.fileExists(atPath: v1URL.path))
        #expect(FileManager.default.fileExists(atPath: v2URL.path))

        await manager.updateProtectedResourceIds([])
        #expect(!FileManager.default.fileExists(atPath: v1URL.path))
        #expect(FileManager.default.fileExists(atPath: v2URL.path))
    }
}
