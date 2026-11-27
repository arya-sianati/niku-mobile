import Foundation

/// Extraction status of a cached PDF on disk.
public enum PdfIndexStatus: String, Codable, Equatable, Hashable, Sendable {
    case indexed
    case noExtractableText
    case encrypted
}

/// Persisted/in-memory extracted text entry for a single PDF file on disk.
public struct PdfIndexedDocument: Codable, Equatable, Sendable {
    public let contentItemId: String
    public let courseId: String?
    public let fileURLPath: String
    public let fileSize: Int64
    public let modifiedTimestamp: TimeInterval
    public let status: PdfIndexStatus
    public let pageTexts: [String]

    public init(
        contentItemId: String,
        courseId: String? = nil,
        fileURLPath: String,
        fileSize: Int64,
        modifiedTimestamp: TimeInterval,
        status: PdfIndexStatus,
        pageTexts: [String]
    ) {
        self.contentItemId = contentItemId
        self.courseId = courseId
        self.fileURLPath = fileURLPath
        self.fileSize = fileSize
        self.modifiedTimestamp = modifiedTimestamp
        self.status = status
        self.pageTexts = pageTexts
    }
}

/// Pure-Foundation PDF full-text index & disk-validated persistence (stored OUTSIDE `diskCacheDirectoryURL`).
/// Actual PDFKit extraction happens behind `#if canImport(PDFKit) && os(iOS)` in `PdfTextExtractor.swift`.
public final class PdfTextIndex: @unchecked Sendable {
    private let lock = NSLock()
    private var entries: [String: PdfIndexedDocument] = [:]
    private let storageFileURL: URL?

    public init(storageFileURL: URL? = PdfTextIndex.defaultIndexFileURL()) {
        self.storageFileURL = storageFileURL
        loadFromDisk()
    }

    /// Stored in `Application Support/Niku/Search/` — strictly OUTSIDE `Caches/NikuViewerCache/`.
    public static func defaultIndexFileURL(fileManager: FileManager = .default) -> URL {
        let appSupport = fileManager.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? fileManager.temporaryDirectory
        return appSupport
            .appendingPathComponent("Niku", isDirectory: true)
            .appendingPathComponent("Search", isDirectory: true)
            .appendingPathComponent("niku_pdf_text_index_v1.json", isDirectory: false)
    }

    // MARK: - Index Management

    public func addEntry(
        contentItemId: String,
        courseId: String? = nil,
        pageTexts: [String],
        fileURL: URL,
        fileSize: Int64 = 0,
        modifiedTimestamp: TimeInterval = 0,
        status: PdfIndexStatus? = nil
    ) {
        let resolvedStatus: PdfIndexStatus
        if let status {
            resolvedStatus = status
        } else {
            let hasAnyText = pageTexts.contains { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
            resolvedStatus = hasAnyText ? .indexed : .noExtractableText
        }

        let doc = PdfIndexedDocument(
            contentItemId: contentItemId,
            courseId: courseId,
            fileURLPath: fileURL.path,
            fileSize: fileSize,
            modifiedTimestamp: modifiedTimestamp,
            status: resolvedStatus,
            pageTexts: pageTexts
        )

        lock.lock()
        entries[contentItemId] = doc
        let snapshot = entries
        lock.unlock()
        saveToDisk(snapshot)
    }

    public func removeEntry(contentItemId: String) {
        lock.lock()
        let removed = entries.removeValue(forKey: contentItemId)
        let snapshot = entries
        lock.unlock()
        if removed != nil {
            saveToDisk(snapshot)
        }
    }

    public func removeEntries(forCourseId courseId: String) {
        lock.lock()
        let keysToRemove = entries.filter { $0.value.courseId == courseId }.map(\.key)
        for key in keysToRemove {
            entries.removeValue(forKey: key)
        }
        let snapshot = entries
        lock.unlock()
        if !keysToRemove.isEmpty {
            saveToDisk(snapshot)
        }
    }

    public func removeEntries(forContentItemIds ids: Set<String>) {
        guard !ids.isEmpty else { return }
        lock.lock()
        var changed = false
        for id in ids {
            if entries.removeValue(forKey: id) != nil {
                changed = true
            }
        }
        let snapshot = entries
        lock.unlock()
        if changed {
            saveToDisk(snapshot)
        }
    }

    public func clear() {
        lock.lock()
        entries.removeAll()
        lock.unlock()
        if let storageFileURL {
            try? FileManager.default.removeItem(at: storageFileURL)
        }
    }

    public func entry(for contentItemId: String) -> PdfIndexedDocument? {
        lock.lock()
        defer { lock.unlock() }
        return entries[contentItemId]
    }

    public func isIndexed(contentItemId: String) -> Bool {
        entry(for: contentItemId) != nil
    }

    /// Checks whether cached file metadata matches the indexed entry `(fileSize, modifiedTimestamp)`.
    /// Returns `false` (and invalidates if changed or missing) when re-extraction is needed.
    public func isUpToDate(contentItemId: String, fileURL: URL) -> Bool {
        guard let meta = Self.fileMetadata(at: fileURL) else {
            removeEntry(contentItemId: contentItemId)
            return false
        }
        lock.lock()
        let existing = entries[contentItemId]
        lock.unlock()
        guard let existing else { return false }
        if existing.fileURLPath != fileURL.path ||
            existing.fileSize != meta.fileSize ||
            abs(existing.modifiedTimestamp - meta.modifiedTimestamp) > 0.001 {
            removeEntry(contentItemId: contentItemId)
            return false
        }
        return true
    }

    /// Reconciles indexed PDFs against files actually present on disk.
    /// Removes stale entries whose files were deleted or modified.
    public func reconcileWithDisk(validFileURLsByItemId: [String: URL]) {
        lock.lock()
        var changed = false
        for (itemId, doc) in entries {
            guard let url = validFileURLsByItemId[itemId],
                  let meta = Self.fileMetadata(at: url),
                  doc.fileURLPath == url.path,
                  doc.fileSize == meta.fileSize,
                  abs(doc.modifiedTimestamp - meta.modifiedTimestamp) <= 0.001 else {
                entries.removeValue(forKey: itemId)
                changed = true
                continue
            }
        }
        let snapshot = entries
        lock.unlock()
        if changed {
            saveToDisk(snapshot)
        }
    }

    public var count: Int {
        lock.lock()
        defer { lock.unlock() }
        return entries.count
    }

    public static func fileMetadata(at url: URL) -> (fileSize: Int64, modifiedTimestamp: TimeInterval)? {
        guard FileManager.default.fileExists(atPath: url.path),
              let attrs = try? FileManager.default.attributesOfItem(atPath: url.path) else {
            return nil
        }
        let size = (attrs[.size] as? NSNumber)?.int64Value ?? 0
        let modDate = (attrs[.modificationDate] as? Date)?.timeIntervalSince1970 ?? 0
        return (size, modDate)
    }

    // MARK: - Querying

    /// Aggregated search hit for a single PDF (1 result per PDF, total occurrences across all pages).
    public struct PdfQueryResult: Equatable, Sendable {
        public let contentItemId: String
        public let totalOccurrences: Int
        public let matchingPages: [Int]       // 0-indexed page numbers
        public let topMatchingPageIndex: Int  // 0-indexed page with highest hits (earliest tie)
        public let snippetText: String

        public init(
            contentItemId: String,
            totalOccurrences: Int,
            matchingPages: [Int],
            topMatchingPageIndex: Int,
            snippetText: String
        ) {
            self.contentItemId = contentItemId
            self.totalOccurrences = totalOccurrences
            self.matchingPages = matchingPages
            self.topMatchingPageIndex = topMatchingPageIndex
            self.snippetText = snippetText
        }
    }

    /// Searches all indexed PDFs for `query`.
    /// Requires all query tokens to appear in the document (across pages or on a single page)
    /// and returns 1 result per PDF with total occurrence count across all pages.
    public func search(query: String) -> [PdfQueryResult] {
        let queryTokens = TextNormalizer.tokenize(query)
        guard !queryTokens.isEmpty else { return [] }

        lock.lock()
        let snapshot = entries
        lock.unlock()

        var results: [PdfQueryResult] = []

        for (contentItemId, doc) in snapshot {
            guard doc.status == .indexed else { continue }

            var totalOccurrences = 0
            var matchingPages: [Int] = []
            var bestPageIndex = 0
            var bestPageHits = -1
            var bestPageText = ""
            var matchedTokensInDoc = Set<String>()

            for (pageIndex, pageText) in doc.pageTexts.enumerated() {
                let normalizedPage = TextNormalizer.normalize(pageText)
                guard !normalizedPage.isEmpty else { continue }

                var pageOccurrences = 0
                for token in queryTokens {
                    let expandedForms = TextNormalizer.expandCourseCodeTokens([token])
                    var tokenHitsOnPage = 0
                    for form in expandedForms {
                        var searchStart = normalizedPage.startIndex
                        while searchStart < normalizedPage.endIndex,
                              let range = normalizedPage.range(of: form, range: searchStart..<normalizedPage.endIndex) {
                            tokenHitsOnPage += 1
                            searchStart = range.upperBound
                        }
                    }
                    if tokenHitsOnPage > 0 {
                        matchedTokensInDoc.insert(token)
                        pageOccurrences += tokenHitsOnPage
                    }
                }

                if pageOccurrences > 0 {
                    totalOccurrences += pageOccurrences
                    matchingPages.append(pageIndex)
                    if pageOccurrences > bestPageHits {
                        bestPageHits = pageOccurrences
                        bestPageIndex = pageIndex
                        bestPageText = pageText
                    }
                }
            }

            guard totalOccurrences > 0, matchedTokensInDoc.count == queryTokens.count else {
                continue
            }

            let snippet = SnippetBuilder.buildSnippet(from: bestPageText, queryTokens: queryTokens).text
            results.append(PdfQueryResult(
                contentItemId: contentItemId,
                totalOccurrences: totalOccurrences,
                matchingPages: matchingPages,
                topMatchingPageIndex: bestPageIndex,
                snippetText: snippet
            ))
        }

        return results.sorted {
            if $0.totalOccurrences != $1.totalOccurrences {
                return $0.totalOccurrences > $1.totalOccurrences
            }
            return $0.contentItemId < $1.contentItemId
        }
    }

    // MARK: - Persistence Outside Viewer Cache Dir

    private func loadFromDisk() {
        guard let storageFileURL,
              let data = try? Data(contentsOf: storageFileURL),
              let decoded = try? JSONDecoder().decode([String: PdfIndexedDocument].self, from: data) else {
            return
        }
        lock.lock()
        entries = decoded
        lock.unlock()
    }

    private func saveToDisk(_ snapshot: [String: PdfIndexedDocument]) {
        guard let storageFileURL else { return }
        let dir = storageFileURL.deletingLastPathComponent()
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        if let data = try? JSONEncoder().encode(snapshot) {
            try? data.write(to: storageFileURL, options: .atomic)
        }
    }
}
