import Foundation
#if canImport(CryptoKit)
import CryptoKit
#endif

// MARK: - Resource Category & Scope Isolation

public enum ResourceCategory: String, Codable, CaseIterable, Identifiable, Hashable, Sendable {
    case documents
    case videos
    case images
    case other

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .documents: return "Documents"
        case .videos: return "Videos"
        case .images: return "Images"
        case .other: return "Other"
        }
    }

    public static func from(
        contentKind: ContentItemKind,
        fileExtension: String? = nil,
        mimeType: String? = nil
    ) -> ResourceCategory {
        if let mime = mimeType?.lowercased() {
            if mime.hasPrefix("image/") { return .images }
            if mime.hasPrefix("video/") { return .videos }
            if mime == "application/pdf" || mime.contains("document") || mime.contains("word") || mime.hasPrefix("text/") {
                return .documents
            }
        }

        if let ext = fileExtension?.trimmingCharacters(in: CharacterSet(charactersIn: ".")).lowercased(), !ext.isEmpty {
            switch ext {
            case "png", "jpg", "jpeg", "gif", "webp", "heic", "heif", "svg":
                return .images
            case "mp4", "mov", "m4v", "webm", "avi", "mkv":
                return .videos
            case "pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx", "txt", "md", "rtf", "csv", "epub":
                return .documents
            default:
                break
            }
        }

        switch contentKind {
        case .pdf, .document, .reading:
            return .documents
        case .video:
            return .videos
        case .webLink, .quizLink:
            return .other
        }
    }
}

public struct CacheScopeKey: Codable, Equatable, Hashable, Sendable {
    public let accountId: String
    public let institutionId: String
    public let courseId: String

    public init(
        accountId: String = "demo_jordan_patel",
        institutionId: String = "ucm",
        courseId: String
    ) {
        self.accountId = Self.sanitizeSegment(accountId.isEmpty ? "default" : accountId)
        self.institutionId = Self.sanitizeSegment(institutionId.isEmpty ? "default" : institutionId)
        self.courseId = Self.sanitizeSegment(courseId.isEmpty ? "general" : courseId)
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        let rawAccount = try container.decode(String.self, forKey: .accountId)
        let rawInstitution = try container.decode(String.self, forKey: .institutionId)
        let rawCourse = try container.decode(String.self, forKey: .courseId)
        self.accountId = Self.sanitizeSegment(rawAccount.isEmpty ? "default" : rawAccount)
        self.institutionId = Self.sanitizeSegment(rawInstitution.isEmpty ? "default" : rawInstitution)
        self.courseId = Self.sanitizeSegment(rawCourse.isEmpty ? "general" : rawCourse)
    }

    public static func sanitizeSegment(_ raw: String) -> String {
        let allowed = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-_"))
        let mapped = raw.unicodeScalars.map { allowed.contains($0) ? Character($0) : "_" }.map(String.init).joined()
        return mapped.isEmpty ? "default" : mapped
    }

    public static func sanitizeExtension(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: CharacterSet(charactersIn: "."))
        let allowed = CharacterSet.alphanumerics
        let mapped = trimmed.unicodeScalars.filter { allowed.contains($0) }.map(String.init).joined()
        return mapped.isEmpty ? "bin" : mapped.lowercased()
    }
}

// MARK: - Settings & Limits

public enum MaxCacheSizeTier: String, Codable, CaseIterable, Identifiable, Hashable, Sendable {
    case gb1
    case gb2
    case gb5
    case gb10
    case unlimited

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .gb1: return "1 GB"
        case .gb2: return "2 GB"
        case .gb5: return "5 GB"
        case .gb10: return "10 GB"
        case .unlimited: return "Unlimited"
        }
    }

    /// Byte cap for fixed tiers; `nil` for `.unlimited` (bounded dynamically by disk headroom).
    public var byteLimit: Int64? {
        let gb: Int64 = 1_024 * 1_024 * 1_024
        switch self {
        case .gb1: return 1 * gb
        case .gb2: return 2 * gb
        case .gb5: return 5 * gb
        case .gb10: return 10 * gb
        case .unlimited: return nil
        }
    }
}

public struct CategorySizeLimitsMB: Codable, Equatable, Hashable, Sendable {
    public var documents: Int
    public var videos: Int
    public var images: Int
    public var other: Int

    public init(documents: Int, videos: Int, images: Int, other: Int) {
        self.documents = max(0, documents)
        self.videos = max(0, videos)
        self.images = max(0, images)
        self.other = max(0, other)
    }

    public static let wifiDefault = CategorySizeLimitsMB(documents: 20, videos: 100, images: 10, other: 10)
    public static let mobileDefault = CategorySizeLimitsMB(documents: 5, videos: 20, images: 5, other: 5)

    public func limitMB(for category: ResourceCategory) -> Int {
        switch category {
        case .documents: return documents
        case .videos: return videos
        case .images: return images
        case .other: return other
        }
    }

    public func limitBytes(for category: ResourceCategory) -> Int64 {
        Int64(limitMB(for: category)) * 1_024 * 1_024
    }

    public mutating func setLimitMB(_ mb: Int, for category: ResourceCategory) {
        let clamped = max(0, mb)
        switch category {
        case .documents: documents = clamped
        case .videos: videos = clamped
        case .images: images = clamped
        case .other: other = clamped
        }
    }
}

public struct DataStorageSettings: Codable, Equatable, Hashable, Sendable {
    public var wifiAutoDownloadEnabled: Bool
    public var mobileAutoDownloadEnabled: Bool
    public var wifiLimitsMB: CategorySizeLimitsMB
    public var mobileLimitsMB: CategorySizeLimitsMB
    public var maxCacheTier: MaxCacheSizeTier

    public init(
        wifiAutoDownloadEnabled: Bool = true,
        mobileAutoDownloadEnabled: Bool = false,
        wifiLimitsMB: CategorySizeLimitsMB = .wifiDefault,
        mobileLimitsMB: CategorySizeLimitsMB = .mobileDefault,
        maxCacheTier: MaxCacheSizeTier = .gb5
    ) {
        self.wifiAutoDownloadEnabled = wifiAutoDownloadEnabled
        self.mobileAutoDownloadEnabled = mobileAutoDownloadEnabled
        self.wifiLimitsMB = wifiLimitsMB
        self.mobileLimitsMB = mobileLimitsMB
        self.maxCacheTier = maxCacheTier
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        wifiAutoDownloadEnabled = try container.decodeIfPresent(Bool.self, forKey: .wifiAutoDownloadEnabled) ?? true
        mobileAutoDownloadEnabled = try container.decodeIfPresent(Bool.self, forKey: .mobileAutoDownloadEnabled) ?? false
        wifiLimitsMB = try container.decodeIfPresent(CategorySizeLimitsMB.self, forKey: .wifiLimitsMB) ?? .wifiDefault
        mobileLimitsMB = try container.decodeIfPresent(CategorySizeLimitsMB.self, forKey: .mobileLimitsMB) ?? .mobileDefault
        maxCacheTier = try container.decodeIfPresent(MaxCacheSizeTier.self, forKey: .maxCacheTier) ?? .gb5
    }

    public static let `default` = DataStorageSettings()

    public func autoDownloadLimitBytes(for category: ResourceCategory, on network: NetworkStatus) -> Int64? {
        switch network.type {
        case .offline:
            return nil
        case .wifi:
            guard wifiAutoDownloadEnabled else { return nil }
            let bytes = wifiLimitsMB.limitBytes(for: category)
            return bytes > 0 ? bytes : nil
        case .cellular:
            guard mobileAutoDownloadEnabled else { return nil }
            let bytes = mobileLimitsMB.limitBytes(for: category)
            return bytes > 0 ? bytes : nil
        }
    }
}

// MARK: - Network, Disk Space & Transport Abstractions

public enum NetworkType: String, Codable, Equatable, Hashable, Sendable {
    case offline
    case wifi
    case cellular
}

public struct NetworkStatus: Codable, Equatable, Hashable, Sendable {
    public let type: NetworkType
    public let isMetered: Bool

    public init(type: NetworkType, isMetered: Bool) {
        self.type = type
        self.isMetered = isMetered
    }

    public static let wifi = NetworkStatus(type: .wifi, isMetered: false)
    public static let cellular = NetworkStatus(type: .cellular, isMetered: true)
    public static let offline = NetworkStatus(type: .offline, isMetered: false)
}

public protocol NetworkMonitor: Sendable {
    func currentStatus() async -> NetworkStatus
    func statusUpdates() -> AsyncStream<NetworkStatus>
}

public protocol DiskSpaceProvider: Sendable {
    func availableBytes(at url: URL) -> Int64
}

public struct SystemDiskSpaceProvider: DiskSpaceProvider, Sendable {
    public init() {}

    public func availableBytes(at url: URL) -> Int64 {
        #if os(iOS) || os(macOS)
        if let values = try? url.resourceValues(forKeys: [.volumeAvailableCapacityForImportantUsageKey, .volumeAvailableCapacityKey]) {
            if let important = values.volumeAvailableCapacityForImportantUsage, important > 0 {
                return important
            }
            if let cap = values.volumeAvailableCapacity {
                return Int64(cap)
            }
        }
        #endif
        if let attrs = try? FileManager.default.attributesOfFileSystem(forPath: url.path),
           let freeSize = (attrs[.systemFreeSize] as? NSNumber)?.int64Value {
            return freeSize
        }
        return 0
    }
}

public enum ResourceTransportError: Error, Equatable, Sendable {
    case transient(String)
    case accessRevoked
    case notFound
    case invalidResponse
    case cancelled
}

public protocol ResourceTransport: Sendable {
    /// Streams or fetches resource bytes into `destinationTmpURL`, invoking `onChunkWritten(totalBytesSoFar)`
    /// periodically so the cache manager can enforce unknown-size byte caps and cancellation.
    func download(
        request: ResourceRequest,
        to destinationTmpURL: URL,
        onChunkWritten: @Sendable (Int64) throws -> Void
    ) async throws -> ResourceDownloadResponse
}

public struct ResourceDownloadResponse: Equatable, Sendable {
    public let actualBytes: Int64
    public let sha256Hex: String?

    public init(actualBytes: Int64, sha256Hex: String? = nil) {
        self.actualBytes = actualBytes
        self.sha256Hex = sha256Hex
    }
}

// MARK: - Requests, Manifest Entries, Usage & Results

public enum CacheFetchMode: String, Codable, Equatable, Hashable, Sendable {
    case automatic
    case explicitOpen
}

public struct ResourceRequest: Equatable, Hashable, Sendable {
    public let resourceId: String
    public let contentItemId: String?
    public let scope: CacheScopeKey
    public let category: ResourceCategory
    public let fileExtension: String
    public let versionToken: String
    public let expectedBytes: Int64?
    public let expectedSha256Hex: String?
    public let isPdf: Bool
    public let isCourseArchived: Bool
    public let urlString: String

    public init(
        resourceId: String,
        contentItemId: String? = nil,
        scope: CacheScopeKey,
        category: ResourceCategory,
        fileExtension: String = "bin",
        versionToken: String = "v1",
        expectedBytes: Int64? = nil,
        expectedSha256Hex: String? = nil,
        isPdf: Bool = false,
        isCourseArchived: Bool = false,
        urlString: String = ""
    ) {
        self.resourceId = resourceId
        self.contentItemId = contentItemId
        self.scope = scope
        self.category = category
        self.fileExtension = CacheScopeKey.sanitizeExtension(fileExtension)
        self.versionToken = versionToken
        self.expectedBytes = expectedBytes
        self.expectedSha256Hex = expectedSha256Hex
        self.isPdf = isPdf
        self.isCourseArchived = isCourseArchived
        self.urlString = urlString
    }
}

public struct CachedResourceEntry: Codable, Equatable, Hashable, Sendable {
    public let resourceId: String
    public let contentItemId: String?
    public let scope: CacheScopeKey
    public let category: ResourceCategory
    public let versionToken: String
    public let expectedBytes: Int64?
    public let actualBytes: Int64
    public let sha256Hex: String?
    public let relativePath: String
    public let createdAt: Date
    public var lastAccessedAt: Date
    public let isPdf: Bool

    public init(
        resourceId: String,
        contentItemId: String?,
        scope: CacheScopeKey,
        category: ResourceCategory,
        versionToken: String,
        expectedBytes: Int64?,
        actualBytes: Int64,
        sha256Hex: String?,
        relativePath: String,
        createdAt: Date,
        lastAccessedAt: Date,
        isPdf: Bool
    ) {
        self.resourceId = resourceId
        self.contentItemId = contentItemId
        self.scope = scope
        self.category = category
        self.versionToken = versionToken
        self.expectedBytes = expectedBytes
        self.actualBytes = actualBytes
        self.sha256Hex = sha256Hex
        self.relativePath = relativePath
        self.createdAt = createdAt
        self.lastAccessedAt = lastAccessedAt
        self.isPdf = isPdf
    }
}

public struct StorageBreakdown: Equatable, Hashable, Sendable {
    public let totalBytes: Int64
    public let documentsBytes: Int64
    public let videosBytes: Int64
    public let imagesBytes: Int64
    public let otherBytes: Int64
    public let totalFiles: Int

    public init(
        totalBytes: Int64 = 0,
        documentsBytes: Int64 = 0,
        videosBytes: Int64 = 0,
        imagesBytes: Int64 = 0,
        otherBytes: Int64 = 0,
        totalFiles: Int = 0
    ) {
        self.totalBytes = totalBytes
        self.documentsBytes = documentsBytes
        self.videosBytes = videosBytes
        self.imagesBytes = imagesBytes
        self.otherBytes = otherBytes
        self.totalFiles = totalFiles
    }

    public func bytes(for category: ResourceCategory) -> Int64 {
        switch category {
        case .documents: return documentsBytes
        case .videos: return videosBytes
        case .images: return imagesBytes
        case .other: return otherBytes
        }
    }

    public static let empty = StorageBreakdown()
}

public struct CourseStorageUsage: Identifiable, Equatable, Hashable, Sendable {
    public var id: String { courseId }
    public let courseId: String
    public let totalBytes: Int64
    public let fileCount: Int

    public init(courseId: String, totalBytes: Int64, fileCount: Int) {
        self.courseId = courseId
        self.totalBytes = totalBytes
        self.fileCount = fileCount
    }
}

public struct ClearCacheResult: Equatable, Hashable, Sendable {
    public let deletedBytes: Int64
    public let deletedCount: Int
    public let protectedBytes: Int64
    public let protectedCount: Int

    public init(deletedBytes: Int64, deletedCount: Int, protectedBytes: Int64, protectedCount: Int) {
        self.deletedBytes = deletedBytes
        self.deletedCount = deletedCount
        self.protectedBytes = protectedBytes
        self.protectedCount = protectedCount
    }

    public static let empty = ClearCacheResult(deletedBytes: 0, deletedCount: 0, protectedBytes: 0, protectedCount: 0)
}

public enum ResourceCacheError: Error, Equatable, Sendable {
    case autoDownloadDisabled
    case archivedCourseSkipped
    case sizeLimitExceeded(limitBytes: Int64, observedBytes: Int64)
    case insufficientSpace(requiredBytes: Int64, availableBytes: Int64)
    case integrityCheckFailed
    case accessRevoked
    case cancelled
    case transportFailed(String)
}

// MARK: - Cross-Platform SHA-256 Helper (iOS CryptoKit + Pure Swift Linux Fallback)

public enum SHA256Hasher {
    public static func hexDigest(forFileAt url: URL) throws -> String {
        let data = try Data(contentsOf: url)
        return hexDigest(data: data)
    }

    public static func hexDigest(data: Data) -> String {
        #if canImport(CryptoKit)
        let digest = SHA256.hash(data: data)
        return digest.map { String(format: "%02x", $0) }.joined()
        #else
        return pureSwiftSHA256Hex(Array(data))
        #endif
    }

    private static func pureSwiftSHA256Hex(_ message: [UInt8]) -> String {
        let k: [UInt32] = [
            0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
            0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
            0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
            0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
            0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
            0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
            0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
            0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
        ]

        var h: [UInt32] = [
            0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a,
            0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19
        ]

        func rotr(_ x: UInt32, _ n: UInt32) -> UInt32 { (x >> n) | (x << (32 - n)) }

        var padded = message
        let bitLength = UInt64(message.count) * 8
        padded.append(0x80)
        while (padded.count % 64) != 56 {
            padded.append(0x00)
        }
        for shift in stride(from: 56, through: 0, by: -8) {
            padded.append(UInt8((bitLength >> shift) & 0xff))
        }

        for chunkStart in stride(from: 0, to: padded.count, by: 64) {
            var w = [UInt32](repeating: 0, count: 64)
            for i in 0..<16 {
                let b = chunkStart + i * 4
                w[i] = (UInt32(padded[b]) << 24) |
                       (UInt32(padded[b + 1]) << 16) |
                       (UInt32(padded[b + 2]) << 8) |
                       UInt32(padded[b + 3])
            }
            for i in 16..<64 {
                let s0 = rotr(w[i - 15], 7) ^ rotr(w[i - 15], 18) ^ (w[i - 15] >> 3)
                let s1 = rotr(w[i - 2], 17) ^ rotr(w[i - 2], 19) ^ (w[i - 2] >> 10)
                w[i] = w[i - 16] &+ s0 &+ w[i - 7] &+ s1
            }

            var a = h[0], b = h[1], c = h[2], d = h[3]
            var e = h[4], f = h[5], g = h[6], hh = h[7]

            for i in 0..<64 {
                let s1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25)
                let ch = (e & f) ^ ((~e) & g)
                let temp1 = hh &+ s1 &+ ch &+ k[i] &+ w[i]
                let s0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22)
                let maj = (a & b) ^ (a & c) ^ (b & c)
                let temp2 = s0 &+ maj

                hh = g
                g = f
                f = e
                e = d &+ temp1
                d = c
                c = b
                b = a
                a = temp1 &+ temp2
            }

            h[0] = h[0] &+ a
            h[1] = h[1] &+ b
            h[2] = h[2] &+ c
            h[3] = h[3] &+ d
            h[4] = h[4] &+ e
            h[5] = h[5] &+ f
            h[6] = h[6] &+ g
            h[7] = h[7] &+ hh
        }

        return h.map { String(format: "%08x", $0) }.joined()
    }
}
