import Foundation

public enum ViewerKind: String, Codable, CaseIterable, Hashable, Sendable {
    case pdf
    case document
    case video
    case web

    public var displayName: String {
        switch self {
        case .pdf: return "PDF"
        case .document: return "Document"
        case .video: return "Video"
        case .web: return "Web"
        }
    }

    public var systemImageName: String {
        switch self {
        case .pdf: return "doc.richtext.fill"
        case .document: return "doc.text.fill"
        case .video: return "play.rectangle.fill"
        case .web: return "globe"
        }
    }
}

public struct ViewerResource: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let title: String
    public let subtitle: String
    public let kind: ViewerKind
    public let courseId: String?
    public let courseColor: CourseColorToken?
    public let urlString: String
    public let summary: String
    public let bodyNotes: String
    public let requiresLockDownBrowser: Bool
    public let simulateUnsupportedFormat: Bool
    public let isQuizOrFormCandidate: Bool

    public init(
        id: String,
        title: String,
        subtitle: String,
        kind: ViewerKind,
        courseId: String? = nil,
        courseColor: CourseColorToken? = nil,
        urlString: String,
        summary: String = "",
        bodyNotes: String = "",
        requiresLockDownBrowser: Bool = false,
        simulateUnsupportedFormat: Bool = false,
        isQuizOrFormCandidate: Bool = false
    ) {
        self.id = id
        self.title = title
        self.subtitle = subtitle
        self.kind = kind
        self.courseId = courseId
        self.courseColor = courseColor
        self.urlString = urlString
        self.summary = summary
        self.bodyNotes = bodyNotes
        self.requiresLockDownBrowser = requiresLockDownBrowser
        self.simulateUnsupportedFormat = simulateUnsupportedFormat
        self.isQuizOrFormCandidate = isQuizOrFormCandidate
    }

    public static func viewerKind(for contentKind: ContentItemKind) -> ViewerKind {
        switch contentKind {
        case .pdf:
            return .pdf
        case .document, .reading:
            return .document
        case .video:
            return .video
        case .webLink, .quizLink:
            return .web
        }
    }

    public static func from(
        contentItem: ContentItem,
        course: Course?,
        color: CourseColorToken?
    ) -> ViewerResource {
        let courseLabel = course.map { "\($0.code) • \(contentItem.durationOrSizeLabel)" } ?? contentItem.durationOrSizeLabel
        return ViewerResource(
            id: "content:\(contentItem.id)",
            title: contentItem.title,
            subtitle: courseLabel,
            kind: viewerKind(for: contentItem.kind),
            courseId: contentItem.courseId,
            courseColor: color,
            urlString: contentItem.urlString,
            summary: contentItem.summary,
            bodyNotes: contentItem.bodyNotes,
            requiresLockDownBrowser: contentItem.requiresLockDownBrowser,
            simulateUnsupportedFormat: contentItem.simulateUnsupportedFormat,
            isQuizOrFormCandidate: contentItem.kind == .quizLink
        )
    }

    public static func from(
        attachment: ReferenceAttachment,
        course: Course?,
        color: CourseColorToken?
    ) -> ViewerResource {
        let courseLabel = course.map { "\($0.code) • \(attachment.durationOrSizeLabel)" } ?? attachment.durationOrSizeLabel
        return ViewerResource(
            id: "attachment:\(attachment.id)",
            title: attachment.title,
            subtitle: courseLabel,
            kind: viewerKind(for: attachment.kind),
            courseId: course?.id,
            courseColor: color,
            urlString: attachment.urlString,
            summary: attachment.summary,
            bodyNotes: attachment.bodyNotes,
            requiresLockDownBrowser: false,
            simulateUnsupportedFormat: false,
            isQuizOrFormCandidate: attachment.kind == .quizLink
        )
    }

    public static func quizSession(
        for activity: Activity,
        course: Course?,
        color: CourseColorToken?
    ) -> ViewerResource {
        let courseCode = course?.code ?? "Brightspace"
        let limitText = activity.quizTimeLimitMinutes.map { "\($0) min limit" } ?? activity.type.displayName
        return ViewerResource(
            id: "quiz:\(activity.id)",
            title: activity.title,
            subtitle: "\(courseCode) • \(limitText)",
            kind: .web,
            courseId: activity.courseId,
            courseColor: color,
            urlString: activity.quizWebURL ?? "https://brightspace.ucm.demo/\(activity.courseId)/\(activity.id)",
            summary: activity.instructions,
            bodyNotes: activity.instructions,
            requiresLockDownBrowser: activity.requiresLockDownBrowser,
            simulateUnsupportedFormat: false,
            isQuizOrFormCandidate: !activity.requiresLockDownBrowser
        )
    }
}

public struct ViewerStatePayload: Codable, Equatable, Sendable {
    public var pdfPageIndex: Int
    public var pdfTotalPages: Int
    public var documentScrollOffset: Double
    public var videoPlaybackSeconds: Double
    public var webCurrentURLString: String?
    public var webPageTitle: String?
    public var hasActiveQuizOrForm: Bool

    public init(
        pdfPageIndex: Int = 0,
        pdfTotalPages: Int = 1,
        documentScrollOffset: Double = 0,
        videoPlaybackSeconds: Double = 0,
        webCurrentURLString: String? = nil,
        webPageTitle: String? = nil,
        hasActiveQuizOrForm: Bool = false
    ) {
        self.pdfPageIndex = max(0, pdfPageIndex)
        self.pdfTotalPages = max(1, pdfTotalPages)
        self.documentScrollOffset = max(0, documentScrollOffset)
        self.videoPlaybackSeconds = max(0, videoPlaybackSeconds)
        self.webCurrentURLString = webCurrentURLString
        self.webPageTitle = webPageTitle
        self.hasActiveQuizOrForm = hasActiveQuizOrForm
    }

    public func progressSummary(for kind: ViewerKind) -> String? {
        switch kind {
        case .pdf:
            let page = min(pdfPageIndex + 1, pdfTotalPages)
            return "Page \(page) of \(pdfTotalPages)"
        case .document:
            if documentScrollOffset > 10 {
                return "Saved reading position"
            }
            return "Notes Reader"
        case .video:
            let secs = Int(videoPlaybackSeconds.rounded(.down))
            if secs > 0 {
                let mins = secs / 60
                let rem = secs % 60
                return String(format: "Paused at %d:%02d", mins, rem)
            }
            return "Video Player"
        case .web:
            if hasActiveQuizOrForm {
                return "Active form — unsaved responses in session"
            }
            if let webPageTitle, !webPageTitle.isEmpty {
                return webPageTitle
            }
            return "Web Session"
        }
    }
}

public struct ViewerSession: Identifiable, Codable, Equatable, Sendable {
    public let id: String
    public var resource: ViewerResource
    public var state: ViewerStatePayload
    public var openedAt: Date
    public var lastAccessedAt: Date

    public init(
        resource: ViewerResource,
        state: ViewerStatePayload = ViewerStatePayload(),
        openedAt: Date = Date(),
        lastAccessedAt: Date = Date()
    ) {
        self.id = resource.id
        self.resource = resource
        self.state = state
        self.openedAt = openedAt
        self.lastAccessedAt = lastAccessedAt
    }
}

public struct ViewerOpenResult: Equatable, Sendable {
    public let activeSession: ViewerSession
    public let evictedSessionIds: [String]
}

public enum CloseViewerDisposition: Equatable, Sendable {
    case closed(evictedSessionId: String)
    case requiresConfirmation(session: ViewerSession, message: String)
}

/// Pure Foundation state machine managing open, minimized, and bounded retained viewer sessions.
public struct ViewerStackState: Equatable, Sendable {
    public static let maxSessions = 5

    public private(set) var activeSessionId: String?
    public private(set) var sessions: [ViewerSession]

    public init(activeSessionId: String? = nil, sessions: [ViewerSession] = []) {
        self.activeSessionId = activeSessionId
        self.sessions = sessions
    }

    public var activeSession: ViewerSession? {
        guard let activeSessionId else { return nil }
        return sessions.first { $0.id == activeSessionId }
    }

    public var minimizedSessions: [ViewerSession] {
        sessions
            .filter { $0.id != activeSessionId }
            .sorted { lhs, rhs in
                if lhs.lastAccessedAt != rhs.lastAccessedAt {
                    return lhs.lastAccessedAt > rhs.lastAccessedAt
                }
                return lhs.id < rhs.id
            }
    }

    public var mostRecentMinimizedSession: ViewerSession? {
        minimizedSessions.first
    }

    public mutating func open(_ resource: ViewerResource, at now: Date = Date()) -> ViewerOpenResult {
        if let existingIndex = sessions.firstIndex(where: { $0.id == resource.id }) {
            sessions[existingIndex].lastAccessedAt = now
            activeSessionId = resource.id
            return ViewerOpenResult(activeSession: sessions[existingIndex], evictedSessionIds: [])
        }

        let initialState = ViewerStatePayload(
            webCurrentURLString: resource.kind == .web ? resource.urlString : nil,
            hasActiveQuizOrForm: false
        )
        let newSession = ViewerSession(
            resource: resource,
            state: initialState,
            openedAt: now,
            lastAccessedAt: now
        )
        sessions.append(newSession)
        activeSessionId = newSession.id

        var evicted: [String] = []
        while sessions.count > Self.maxSessions {
            let nonActive = sessions
                .enumerated()
                .filter { $0.element.id != activeSessionId }
            let nonQuizCandidates = nonActive.filter { !$0.element.state.hasActiveQuizOrForm }
            let candidatePool = nonQuizCandidates.isEmpty ? nonActive : nonQuizCandidates
            // Evict least-recently-accessed session that is not the newly opened active session,
            // preserving minimized active quiz/form sessions ahead of regular viewers.
            if let victimIndex = candidatePool
                .min(by: { lhs, rhs in
                    if lhs.element.lastAccessedAt != rhs.element.lastAccessedAt {
                        return lhs.element.lastAccessedAt < rhs.element.lastAccessedAt
                    }
                    return lhs.offset < rhs.offset
                })?.offset {
                let victimId = sessions[victimIndex].id
                sessions.remove(at: victimIndex)
                evicted.append(victimId)
            } else {
                break
            }
        }

        return ViewerOpenResult(activeSession: newSession, evictedSessionIds: evicted)
    }

    public mutating func minimizeActive(at now: Date = Date()) {
        guard let activeSessionId,
              let index = sessions.firstIndex(where: { $0.id == activeSessionId }) else {
            self.activeSessionId = nil
            return
        }
        guard !sessions[index].resource.requiresLockDownBrowser else {
            return
        }
        sessions[index].lastAccessedAt = now
        self.activeSessionId = nil
    }

    public mutating func restore(sessionId: String, at now: Date = Date()) {
        guard let index = sessions.firstIndex(where: { $0.id == sessionId }) else { return }
        sessions[index].lastAccessedAt = now
        activeSessionId = sessionId
    }

    public mutating func updateState(for sessionId: String, _ mutate: (inout ViewerStatePayload) -> Void) {
        guard let index = sessions.firstIndex(where: { $0.id == sessionId }) else { return }
        mutate(&sessions[index].state)
    }

    public mutating func requestClose(sessionId: String) -> CloseViewerDisposition {
        guard let index = sessions.firstIndex(where: { $0.id == sessionId }) else {
            if activeSessionId == sessionId {
                activeSessionId = nil
            }
            return .closed(evictedSessionId: sessionId)
        }

        let session = sessions[index]
        if session.state.hasActiveQuizOrForm {
            return .requiresConfirmation(
                session: session,
                message: "This session has an active quiz or form. Closing will discard unsaved progress, and unsaved quiz responses do not survive app termination or restart."
            )
        }

        sessions.remove(at: index)
        if activeSessionId == sessionId {
            activeSessionId = nil
        }
        return .closed(evictedSessionId: sessionId)
    }

    public mutating func confirmForceClose(sessionId: String) {
        sessions.removeAll { $0.id == sessionId }
        if activeSessionId == sessionId {
            activeSessionId = nil
        }
    }
}

public enum DiskCacheManager {
    public static func defaultViewerCacheDirectoryURL(fileManager: FileManager = .default) -> URL {
        let base = fileManager.urls(for: .cachesDirectory, in: .userDomainMask).first
            ?? fileManager.temporaryDirectory
        return base.appendingPathComponent("NikuViewerCache", isDirectory: true)
    }

    public static func ensureDirectoryExists(at directoryURL: URL, fileManager: FileManager = .default) {
        guard !fileManager.fileExists(atPath: directoryURL.path) else { return }
        try? fileManager.createDirectory(at: directoryURL, withIntermediateDirectories: true)
    }

    public static func directorySizeBytes(at directoryURL: URL, fileManager: FileManager = .default) -> Int64 {
        guard fileManager.fileExists(atPath: directoryURL.path),
              let enumerator = fileManager.enumerator(
                at: directoryURL,
                includingPropertiesForKeys: [.isRegularFileKey, .fileSizeKey],
                options: [.skipsHiddenFiles]
              ) else {
            return 0
        }

        var total: Int64 = 0
        for case let fileURL as URL in enumerator {
            guard let values = try? fileURL.resourceValues(forKeys: [.isRegularFileKey, .fileSizeKey]),
                  values.isRegularFile == true,
                  let size = values.fileSize else {
                continue
            }
            total += Int64(size)
        }
        return total
    }

    public static func clearDirectory(at directoryURL: URL, fileManager: FileManager = .default) {
        guard fileManager.fileExists(atPath: directoryURL.path) else { return }
        let items = (try? fileManager.contentsOfDirectory(at: directoryURL, includingPropertiesForKeys: nil)) ?? []
        for item in items {
            try? fileManager.removeItem(at: item)
        }
    }
}
