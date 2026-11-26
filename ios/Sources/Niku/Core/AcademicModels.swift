import Foundation

/// Curated, accessible course accent color tokens shared across courses, shortcuts, and calendar items.
public enum CourseColorToken: String, Codable, CaseIterable, Identifiable, Hashable, Sendable {
    case cobalt
    case emerald
    case violet
    case amber
    case teal
    case rose
    case indigo
    case cyan

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .cobalt: return "Cobalt"
        case .emerald: return "Emerald"
        case .violet: return "Violet"
        case .amber: return "Amber"
        case .teal: return "Teal"
        case .rose: return "Rose"
        case .indigo: return "Indigo"
        case .cyan: return "Cyan"
        }
    }

    public var hexString: String {
        switch self {
        case .cobalt: return "#2563EB"
        case .emerald: return "#059669"
        case .violet: return "#7C3AED"
        case .amber: return "#D97706"
        case .teal: return "#0D9488"
        case .rose: return "#E11D48"
        case .indigo: return "#4F46E5"
        case .cyan: return "#0891B2"
        }
    }
}

public struct AcademicTerm: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let name: String
    public let isCurrent: Bool
    public let startDate: Date
    public let endDate: Date

    public init(id: String, name: String, isCurrent: Bool, startDate: Date, endDate: Date) {
        self.id = id
        self.name = name
        self.isCurrent = isCurrent
        self.startDate = startDate
        self.endDate = endDate
    }
}

public struct Course: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let termId: String
    public let code: String
    public let title: String
    public let section: String
    public let instructorName: String
    public let instructorEmail: String
    public let officeHours: String
    public let credits: Int
    public let meetingSummary: String
    public let location: String
    public let syllabusSummary: String
    public let currentPercentage: Double
    public let letterGrade: String
    public let defaultColor: CourseColorToken
    public let defaultFavorite: Bool
    public let brightspaceCourseCode: String
    public let classStatsPermitted: Bool
    public let enabledMoreTools: [CourseMoreToolKind]
    public let courseDescription: String
    public let syllabusContentId: String?

    public init(
        id: String,
        termId: String,
        code: String,
        title: String,
        section: String,
        instructorName: String,
        instructorEmail: String,
        officeHours: String = "",
        credits: Int,
        meetingSummary: String = "",
        location: String = "",
        syllabusSummary: String = "",
        currentPercentage: Double,
        letterGrade: String,
        defaultColor: CourseColorToken,
        defaultFavorite: Bool,
        brightspaceCourseCode: String,
        classStatsPermitted: Bool = true,
        enabledMoreTools: [CourseMoreToolKind] = [.groups, .checklists, .surveys, .awards, .people],
        courseDescription: String = "",
        syllabusContentId: String? = nil
    ) {
        self.id = id
        self.termId = termId
        self.code = code
        self.title = title
        self.section = section
        self.instructorName = instructorName
        self.instructorEmail = instructorEmail
        self.officeHours = officeHours
        self.credits = credits
        self.meetingSummary = meetingSummary
        self.location = location
        self.syllabusSummary = syllabusSummary
        self.currentPercentage = currentPercentage
        self.letterGrade = letterGrade
        self.defaultColor = defaultColor
        self.defaultFavorite = defaultFavorite
        self.brightspaceCourseCode = brightspaceCourseCode
        self.classStatsPermitted = classStatsPermitted
        self.enabledMoreTools = enabledMoreTools
        self.courseDescription = courseDescription
        self.syllabusContentId = syllabusContentId
    }
}

public struct AnnouncementAttachment: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let name: String
    public let sizeBytes: Int64
    public let type: String
    public let url: String

    public init(
        id: String = UUID().uuidString,
        name: String,
        sizeBytes: Int64,
        type: String,
        url: String
    ) {
        self.id = id
        self.name = name
        self.sizeBytes = sizeBytes
        self.type = type
        self.url = url
    }

    public var formattedSize: String {
        if sizeBytes <= 0 {
            return "Web Resource"
        }
        return ByteCountFormatter.string(fromByteCount: sizeBytes, countStyle: .file)
    }

    public var kind: ContentItemKind {
        let lowerName = name.lowercased()
        let lowerType = type.lowercased()
        if lowerName.hasSuffix(".pdf") || lowerType.contains("pdf") {
            return .pdf
        } else if lowerName.hasSuffix(".png") || lowerName.hasSuffix(".jpg") || lowerName.hasSuffix(".jpeg") || lowerType.hasPrefix("image/") {
            return .document
        } else if lowerName.hasSuffix(".mp4") || lowerName.hasSuffix(".mov") || lowerType.hasPrefix("video/") || lowerName.contains("youtube") || url.contains("youtu") {
            return .video
        } else if lowerType.contains("html") || lowerType.contains("url") || lowerType.contains("web") || sizeBytes <= 0 || url.contains("http") && !url.contains("d2l/api") {
            return .webLink
        } else if lowerName.hasSuffix(".doc") || lowerName.hasSuffix(".docx") || lowerName.hasSuffix(".txt") || lowerType.contains("text/plain") {
            return .document
        } else {
            return .webLink
        }
    }
}

public struct Announcement: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let courseId: String
    public let title: String
    public let body: String
    public let bodyHtml: String?
    public let authorName: String
    public let authorRole: String?
    public let publishedAt: Date
    public let isPinned: Bool
    public let attachments: [AnnouncementAttachment]
    public var isRead: Bool

    public init(
        id: String,
        courseId: String,
        title: String,
        body: String,
        bodyHtml: String? = nil,
        authorName: String,
        authorRole: String? = nil,
        publishedAt: Date,
        isPinned: Bool,
        attachments: [AnnouncementAttachment] = [],
        isRead: Bool = true
    ) {
        self.id = id
        self.courseId = courseId
        self.title = title
        self.body = body
        self.bodyHtml = bodyHtml
        self.authorName = authorName
        self.authorRole = authorRole
        self.publishedAt = publishedAt
        self.isPinned = isPinned
        self.attachments = attachments
        self.isRead = isRead
    }
}

public enum ContentItemKind: String, Codable, CaseIterable, Hashable, Sendable {
    case pdf
    case document
    case video
    case webLink
    case reading
    case quizLink

    public var displayName: String {
        switch self {
        case .pdf: return "PDF"
        case .document: return "Document"
        case .video: return "Video"
        case .webLink: return "Web Link"
        case .reading: return "Reading"
        case .quizLink: return "Quiz Link"
        }
    }
}

public struct ContentItem: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let courseId: String
    public let moduleId: String
    public let title: String
    public let kind: ContentItemKind
    public let summary: String
    public let urlString: String
    public let durationOrSizeLabel: String
    public let updatedAt: Date
    public let defaultCompleted: Bool
    public let linkedActivityId: String?
    public let bodyNotes: String
    public let requiresLockDownBrowser: Bool
    public let simulateUnsupportedFormat: Bool

    public init(
        id: String,
        courseId: String,
        moduleId: String,
        title: String,
        kind: ContentItemKind,
        summary: String,
        urlString: String,
        durationOrSizeLabel: String,
        updatedAt: Date,
        defaultCompleted: Bool,
        linkedActivityId: String? = nil,
        bodyNotes: String = "",
        requiresLockDownBrowser: Bool = false,
        simulateUnsupportedFormat: Bool = false
    ) {
        self.id = id
        self.courseId = courseId
        self.moduleId = moduleId
        self.title = title
        self.kind = kind
        self.summary = summary
        self.urlString = urlString
        self.durationOrSizeLabel = durationOrSizeLabel
        self.updatedAt = updatedAt
        self.defaultCompleted = defaultCompleted
        self.linkedActivityId = linkedActivityId
        self.bodyNotes = bodyNotes
        self.requiresLockDownBrowser = requiresLockDownBrowser
        self.simulateUnsupportedFormat = simulateUnsupportedFormat
    }
}

public struct ReferenceAttachment: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let title: String
    public let kind: ContentItemKind
    public let urlString: String
    public let durationOrSizeLabel: String
    public let summary: String
    public let bodyNotes: String

    public init(
        id: String,
        title: String,
        kind: ContentItemKind,
        urlString: String,
        durationOrSizeLabel: String,
        summary: String,
        bodyNotes: String = ""
    ) {
        self.id = id
        self.title = title
        self.kind = kind
        self.urlString = urlString
        self.durationOrSizeLabel = durationOrSizeLabel
        self.summary = summary
        self.bodyNotes = bodyNotes
    }
}

public struct ContentModule: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let courseId: String
    public let parentModuleId: String?
    public let title: String
    public let summary: String
    public let sortOrder: Int

    public init(
        id: String,
        courseId: String,
        parentModuleId: String?,
        title: String,
        summary: String,
        sortOrder: Int
    ) {
        self.id = id
        self.courseId = courseId
        self.parentModuleId = parentModuleId
        self.title = title
        self.summary = summary
        self.sortOrder = sortOrder
    }
}

public enum ActivityType: String, Codable, CaseIterable, Hashable, Sendable {
    case assignment
    case discussion
    case quiz
    case exam
    case project
    case personal

    public var displayName: String {
        switch self {
        case .assignment: return "Assignment"
        case .discussion: return "Discussion"
        case .quiz: return "Quiz"
        case .exam: return "Exam"
        case .project: return "Project"
        case .personal: return "Personal"
        }
    }
}

public enum BrightspaceSubmissionStatus: Codable, Equatable, Hashable, Sendable {
    case notSubmitted
    case submitted(submittedAt: Date, attachmentName: String?)
    case graded(submittedAt: Date, score: Double, maxScore: Double, feedback: String?)

    public var isSubmitted: Bool {
        switch self {
        case .notSubmitted:
            return false
        case .submitted, .graded:
            return true
        }
    }

    public var submittedAt: Date? {
        switch self {
        case .notSubmitted:
            return nil
        case .submitted(let submittedAt, _), .graded(let submittedAt, _, _, _):
            return submittedAt
        }
    }

    public var statusLabel: String {
        switch self {
        case .notSubmitted:
            return "Not Submitted"
        case .submitted:
            return "Submitted on Brightspace"
        case .graded(_, let score, let maxScore, _):
            let formattedScore = score.truncatingRemainder(dividingBy: 1) == 0 ? String(Int(score)) : String(format: "%.1f", score)
            let formattedMax = maxScore.truncatingRemainder(dividingBy: 1) == 0 ? String(Int(maxScore)) : String(format: "%.1f", maxScore)
            return "Graded (\(formattedScore)/\(formattedMax))"
        }
    }
}

public struct DiscussionPost: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let authorName: String
    public let authorRole: String
    public let body: String
    public let bodyHtml: String?
    public let postedAt: Date
    public let parentId: String?
    public let replyingToAuthor: String?
    public let attachments: [String]

    public init(
        id: String,
        authorName: String,
        authorRole: String,
        body: String,
        bodyHtml: String? = nil,
        postedAt: Date,
        parentId: String? = nil,
        replyingToAuthor: String? = nil,
        attachments: [String] = []
    ) {
        self.id = id
        self.authorName = authorName
        self.authorRole = authorRole
        self.body = body
        self.bodyHtml = bodyHtml
        self.postedAt = postedAt
        self.parentId = parentId
        self.replyingToAuthor = replyingToAuthor
        self.attachments = attachments
    }

    enum CodingKeys: String, CodingKey {
        case id, authorName, authorRole, body, bodyHtml, postedAt, parentId, replyingToAuthor, attachments
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        id = try container.decode(String.self, forKey: .id)
        authorName = try container.decode(String.self, forKey: .authorName)
        authorRole = try container.decode(String.self, forKey: .authorRole)
        body = try container.decode(String.self, forKey: .body)
        bodyHtml = try container.decodeIfPresent(String.self, forKey: .bodyHtml)
        postedAt = try container.decode(Date.self, forKey: .postedAt)
        parentId = try container.decodeIfPresent(String.self, forKey: .parentId)
        replyingToAuthor = try container.decodeIfPresent(String.self, forKey: .replyingToAuthor)
        attachments = try container.decodeIfPresent([String].self, forKey: .attachments) ?? []
    }
}

public struct DiscussionThread: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let topicId: String
    public let title: String
    public let starterPost: DiscussionPost
    public let replies: [DiscussionPost]
    public let isPinned: Bool
    public let isLocked: Bool

    public init(
        id: String,
        topicId: String,
        title: String,
        starterPost: DiscussionPost,
        replies: [DiscussionPost] = [],
        isPinned: Bool = false,
        isLocked: Bool = false
    ) {
        self.id = id
        self.topicId = topicId
        self.title = title
        self.starterPost = starterPost
        self.replies = replies
        self.isPinned = isPinned
        self.isLocked = isLocked
    }

    public var allPosts: [DiscussionPost] {
        [starterPost] + replies
    }

    public var replyCount: Int {
        replies.count
    }
}

public struct DiscussionTopic: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let courseId: String
    public let activityId: String?
    public let title: String
    public let prompt: String
    public let requiresPostFirst: Bool
    public let isLocked: Bool
    public let isReadOnly: Bool
    public let isModerated: Bool
    public let dueDate: Date?
    public let threads: [DiscussionThread]

    public init(
        id: String,
        courseId: String,
        activityId: String? = nil,
        title: String,
        prompt: String,
        requiresPostFirst: Bool = false,
        isLocked: Bool = false,
        isReadOnly: Bool = false,
        isModerated: Bool = false,
        dueDate: Date? = nil,
        threads: [DiscussionThread] = []
    ) {
        self.id = id
        self.courseId = courseId
        self.activityId = activityId
        self.title = title
        self.prompt = prompt
        self.requiresPostFirst = requiresPostFirst
        self.isLocked = isLocked
        self.isReadOnly = isReadOnly
        self.isModerated = isModerated
        self.dueDate = dueDate
        self.threads = threads
    }

    public var totalThreadCount: Int {
        threads.count
    }

    public var totalPostCount: Int {
        threads.reduce(0) { $0 + 1 + $1.replyCount }
    }
}

// MARK: - Discussion Reply Hierarchy (Phase 2B.2.3 Algorithmic Optimization)

public struct DiscussionReplyNode: Identifiable, Equatable, Hashable, Sendable {
    public let post: DiscussionPost
    public let depth: Int
    public let childCount: Int
    public let totalDescendants: Int
    public var id: String { post.id }

    public init(post: DiscussionPost, depth: Int, childCount: Int, totalDescendants: Int) {
        self.post = post
        self.depth = depth
        self.childCount = childCount
        self.totalDescendants = totalDescendants
    }
}

public enum DiscussionTreeBuilder {
    // MARK: - Memoization Cache

    private final class CacheBox: @unchecked Sendable {
        private let lock = NSLock()
        private var entries: [String: CacheEntry] = [:]
        private let maxEntries = 16

        private struct CacheEntry {
            let threadKey: String
            let rootId: String?
            let collapsedIds: Set<String>
            let replies: [DiscussionPost]
            let tree: [DiscussionReplyNode]
        }

        func get(
            threadKey: String,
            rootId: String?,
            replies: [DiscussionPost],
            collapsedIds: Set<String>
        ) -> [DiscussionReplyNode]? {
            lock.lock()
            defer { lock.unlock() }

            guard let entry = entries[threadKey] else {
                return nil
            }

            guard entry.rootId == rootId,
                  entry.collapsedIds == collapsedIds,
                  entry.replies.count == replies.count else {
                return nil
            }

            // Exact content equality: in Swift, [DiscussionPost] == [DiscussionPost]
            // checks buffer pointer identity in O(1) first, falling back to element-by-element
            // equality. This guarantees zero stale reply content (body, author, timestamp, attachments)
            // without unnecessarily computing cryptographic or string hashes over large text bodies.
            if entry.replies == replies {
                return entry.tree
            }

            return nil
        }

        func set(
            threadKey: String,
            rootId: String?,
            replies: [DiscussionPost],
            collapsedIds: Set<String>,
            tree: [DiscussionReplyNode]
        ) {
            lock.lock()
            defer { lock.unlock() }

            if entries.count >= maxEntries {
                entries.removeAll()
            }

            entries[threadKey] = CacheEntry(
                threadKey: threadKey,
                rootId: rootId,
                collapsedIds: collapsedIds,
                replies: replies,
                tree: tree
            )
        }

        func clear() {
            lock.lock()
            defer { lock.unlock() }
            entries.removeAll()
        }

        func entryCount() -> Int {
            lock.lock()
            defer { lock.unlock() }
            return entries.count
        }
    }

    private static let cache = CacheBox()

    public static func clearCache() {
        cache.clear()
    }

    public static var cacheEntryCount: Int {
        cache.entryCount()
    }

    /// Builds an ordered, flattened hierarchy of discussion reply nodes in O(N) time.
    /// Preserves threading order, caps visual depth at 3, handles orphaned nodes safely at depth 0,
    /// and breaks malformed parent-child cycles without recursion using explicit heap-allocated stacks.
    public static func buildReplyTree(
        from replies: [DiscussionPost],
        rootId: String? = nil,
        threadId: String? = nil,
        collapsedIds: Set<String> = []
    ) -> [DiscussionReplyNode] {
        guard !replies.isEmpty else { return [] }

        let threadKey = threadId ?? rootId ?? replies.first(where: { $0.parentId == nil })?.id ?? replies.first?.id ?? ""

        if let cached = cache.get(threadKey: threadKey, rootId: rootId, replies: replies, collapsedIds: collapsedIds) {
            return cached
        }

        var replyById: [String: DiscussionPost] = [:]
        replyById.reserveCapacity(replies.count)
        var allIds = Set<String>()
        allIds.reserveCapacity(replies.count)
        for reply in replies {
            replyById[reply.id] = reply
            allIds.insert(reply.id)
        }

        var childrenMap: [String: [DiscussionPost]] = [:]
        childrenMap.reserveCapacity(replies.count)
        var rootCandidates: [DiscussionPost] = []
        rootCandidates.reserveCapacity(replies.count)

        for reply in replies {
            let parentId = reply.parentId
            if parentId == nil || parentId == rootId {
                rootCandidates.append(reply)
            } else if let pId = parentId, allIds.contains(pId) {
                childrenMap[pId, default: []].append(reply)
            } else {
                // Orphan: parentId is not null, not rootId, and not present in replies
                rootCandidates.append(reply)
            }
        }

        // Iterative descendant counting using an explicit post-order traversal stack
        var descendantCounts: [String: Int] = [:]
        descendantCounts.reserveCapacity(replies.count)

        struct DescendantFrame {
            let id: String
            var nextChildIndex: Int
            var accumulatedDescendants: Int
        }

        var stack: [DescendantFrame] = []
        stack.reserveCapacity(min(replies.count, 1024))
        var inStack = Set<String>()
        inStack.reserveCapacity(min(replies.count, 1024))

        for reply in replies {
            if descendantCounts[reply.id] != nil { continue }

            stack.append(DescendantFrame(id: reply.id, nextChildIndex: 0, accumulatedDescendants: 0))
            inStack.insert(reply.id)

            while !stack.isEmpty {
                let lastIndex = stack.count - 1
                let currentId = stack[lastIndex].id
                let children = childrenMap[currentId] ?? []

                if stack[lastIndex].nextChildIndex < children.count {
                    let child = children[stack[lastIndex].nextChildIndex]
                    stack[lastIndex].nextChildIndex += 1
                    let childId = child.id

                    if inStack.contains(childId) {
                        // Cycle detected along current path; count direct edge only
                        stack[lastIndex].accumulatedDescendants += 1
                    } else if let cached = descendantCounts[childId] {
                        stack[lastIndex].accumulatedDescendants += 1 + cached
                    } else {
                        inStack.insert(childId)
                        stack.append(DescendantFrame(id: childId, nextChildIndex: 0, accumulatedDescendants: 0))
                    }
                } else {
                    let finished = stack.removeLast()
                    inStack.remove(finished.id)
                    descendantCounts[finished.id] = finished.accumulatedDescendants

                    if !stack.isEmpty {
                        stack[stack.count - 1].accumulatedDescendants += 1 + finished.accumulatedDescendants
                    }
                }
            }
        }

        // Iterative reachability pass from root candidates
        var reachableFromRoots = Set<String>()
        reachableFromRoots.reserveCapacity(replies.count)

        var reachableStack: [String] = []
        reachableStack.reserveCapacity(min(replies.count, 1024))

        for root in rootCandidates {
            if reachableFromRoots.insert(root.id).inserted {
                reachableStack.append(root.id)
            }
        }

        while let currentId = reachableStack.popLast() {
            if let children = childrenMap[currentId] {
                for child in children {
                    if reachableFromRoots.insert(child.id).inserted {
                        reachableStack.append(child.id)
                    }
                }
            }
        }

        // Iterative preorder flattening with depth capping at 3 and cycle protection
        var result: [DiscussionReplyNode] = []
        result.reserveCapacity(replies.count)
        var visited = Set<String>()
        visited.reserveCapacity(replies.count)

        struct TraversalItem {
            let post: DiscussionPost
            let depth: Int
        }

        var traversalStack: [TraversalItem] = []
        traversalStack.reserveCapacity(min(replies.count, 1024))

        func processTraversalStack() {
            while let current = traversalStack.popLast() {
                if visited.contains(current.post.id) { continue }
                visited.insert(current.post.id)

                let clampedDepth = min(3, current.depth)
                let directChildren = childrenMap[current.post.id] ?? []
                let totalDescendants = descendantCounts[current.post.id] ?? 0

                result.append(DiscussionReplyNode(
                    post: current.post,
                    depth: clampedDepth,
                    childCount: directChildren.count,
                    totalDescendants: totalDescendants
                ))

                if !collapsedIds.contains(current.post.id) {
                    for child in directChildren.reversed() {
                        if !visited.contains(child.id) {
                            traversalStack.append(TraversalItem(post: child, depth: current.depth + 1))
                        }
                    }
                }
            }
        }

        for root in rootCandidates {
            if !visited.contains(root.id) {
                traversalStack.append(TraversalItem(post: root, depth: 0))
                processTraversalStack()
            }
        }

        // Cycle fallback: only replies in detached, rootless cycles
        for reply in replies {
            if !reachableFromRoots.contains(reply.id) && !visited.contains(reply.id) {
                traversalStack.append(TraversalItem(post: reply, depth: 0))
                processTraversalStack()
            }
        }

        cache.set(threadKey: threadKey, rootId: rootId, replies: replies, collapsedIds: collapsedIds, tree: result)
        return result
    }
}

public enum SubmissionType: String, Codable, CaseIterable, Hashable, Sendable {
    case fileOnly
    case fileOrText
    case textOnly
    case onPaper

    public var supportsFileUpload: Bool {
        self == .fileOnly || self == .fileOrText
    }
}

public struct SelectedSubmissionFile: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let name: String
    public let sizeInBytes: Int64
    public let mimeType: String
    public let localFileURL: URL?
    public let data: Data?

    public init(
        id: String = UUID().uuidString,
        name: String,
        sizeInBytes: Int64,
        mimeType: String = "application/octet-stream",
        localFileURL: URL? = nil,
        data: Data? = nil
    ) {
        self.id = id
        self.name = name
        self.sizeInBytes = sizeInBytes
        self.mimeType = mimeType
        self.localFileURL = localFileURL
        self.data = data
    }

    public var formattedSize: String {
        ByteCountFormatter.string(fromByteCount: sizeInBytes, countStyle: .file)
    }
}

public struct Activity: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let courseId: String
    public let title: String
    public let type: ActivityType
    public let dueDate: Date
    public let instructions: String
    public let pointsPossible: Double
    public let locationOrMode: String
    public let rubricHighlights: [String]
    public let brightspaceStatus: BrightspaceSubmissionStatus
    public let starterDiscussionPosts: [DiscussionPost]
    public let quizTimeLimitMinutes: Int?
    public let quizAttemptsAllowed: Int?
    public let referenceAttachments: [ReferenceAttachment]
    public let requiresLockDownBrowser: Bool
    public let quizWebURL: String?
    public let gradeItemId: String?
    public let submissionType: SubmissionType
    public let allowsResubmission: Bool
    public let resubmissionPolicyNote: String?

    public init(
        id: String,
        courseId: String,
        title: String,
        type: ActivityType,
        dueDate: Date,
        instructions: String,
        pointsPossible: Double,
        locationOrMode: String,
        rubricHighlights: [String] = [],
        brightspaceStatus: BrightspaceSubmissionStatus = .notSubmitted,
        starterDiscussionPosts: [DiscussionPost] = [],
        quizTimeLimitMinutes: Int? = nil,
        quizAttemptsAllowed: Int? = nil,
        referenceAttachments: [ReferenceAttachment] = [],
        requiresLockDownBrowser: Bool = false,
        quizWebURL: String? = nil,
        gradeItemId: String? = nil,
        submissionType: SubmissionType = .fileOrText,
        allowsResubmission: Bool = true,
        resubmissionPolicyNote: String? = nil
    ) {
        self.id = id
        self.courseId = courseId
        self.title = title
        self.type = type
        self.dueDate = dueDate
        self.instructions = instructions
        self.pointsPossible = pointsPossible
        self.locationOrMode = locationOrMode
        self.rubricHighlights = rubricHighlights
        self.brightspaceStatus = brightspaceStatus
        self.starterDiscussionPosts = starterDiscussionPosts
        self.quizTimeLimitMinutes = quizTimeLimitMinutes
        self.quizAttemptsAllowed = quizAttemptsAllowed
        self.referenceAttachments = referenceAttachments
        self.requiresLockDownBrowser = requiresLockDownBrowser
        self.quizWebURL = quizWebURL
        self.gradeItemId = gradeItemId
        self.submissionType = submissionType
        self.allowsResubmission = allowsResubmission
        self.resubmissionPolicyNote = resubmissionPolicyNote
    }
}

public struct DiscussionDraftItem: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let key: String
    public let courseId: String
    public let topicId: String
    public let threadId: String
    public let replyTargetId: String?
    public let text: String
    public let replyTargetAuthor: String?
    public var id: String { key }
    public var draftText: String { text }

    public init(
        key: String,
        courseId: String,
        topicId: String,
        threadId: String,
        replyTargetId: String?,
        text: String,
        replyTargetAuthor: String? = nil
    ) {
        self.key = key
        self.courseId = courseId
        self.topicId = topicId
        self.threadId = threadId
        self.replyTargetId = replyTargetId
        self.text = text
        self.replyTargetAuthor = replyTargetAuthor
    }
}

public struct ClassStatistics: Codable, Equatable, Hashable, Sendable {
    public let meanPercent: Double
    public let medianPercent: Double
    public let highPercent: Double
    public let lowPercent: Double

    public init(meanPercent: Double, medianPercent: Double, highPercent: Double, lowPercent: Double) {
        self.meanPercent = meanPercent
        self.medianPercent = medianPercent
        self.highPercent = highPercent
        self.lowPercent = lowPercent
    }
}

public struct GradeCategoryWeight: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let courseId: String
    public let name: String
    public let weightPercent: Double
    public let earnedPercent: Double

    public init(id: String, courseId: String, name: String, weightPercent: Double, earnedPercent: Double) {
        self.id = id
        self.courseId = courseId
        self.name = name
        self.weightPercent = weightPercent
        self.earnedPercent = earnedPercent
    }
}

public struct GradeItem: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let courseId: String
    public let categoryId: String
    public let title: String
    public let pointsEarned: Double?
    public let pointsPossible: Double
    public let weightPercent: Double
    public let gradedAt: Date?
    public let instructorFeedback: String?
    /// Intentionally nil when instructor or Brightspace omits/restricts class statistics.
    /// Never fabricate unavailable stats.
    public let classStatistics: ClassStatistics?
    public let classStatsPermitted: Bool
    public let linkedActivityId: String?

    public init(
        id: String,
        courseId: String,
        categoryId: String,
        title: String,
        pointsEarned: Double?,
        pointsPossible: Double,
        weightPercent: Double,
        gradedAt: Date?,
        instructorFeedback: String?,
        classStatistics: ClassStatistics?,
        classStatsPermitted: Bool = true,
        linkedActivityId: String? = nil
    ) {
        self.id = id
        self.courseId = courseId
        self.categoryId = categoryId
        self.title = title
        self.pointsEarned = pointsEarned
        self.pointsPossible = pointsPossible
        self.weightPercent = weightPercent
        self.gradedAt = gradedAt
        self.instructorFeedback = instructorFeedback
        self.classStatistics = classStatistics
        self.classStatsPermitted = classStatsPermitted
        self.linkedActivityId = linkedActivityId
    }
}

public struct ClassSession: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let courseId: String
    public let courseCode: String
    public let courseTitle: String
    public let sessionType: String
    public let instructorName: String
    public let location: String
    public let startTime: Date
    public let endTime: Date
    public let notes: String

    public init(
        id: String,
        courseId: String,
        courseCode: String,
        courseTitle: String,
        sessionType: String,
        instructorName: String,
        location: String,
        startTime: Date,
        endTime: Date,
        notes: String
    ) {
        self.id = id
        self.courseId = courseId
        self.courseCode = courseCode
        self.courseTitle = courseTitle
        self.sessionType = sessionType
        self.instructorName = instructorName
        self.location = location
        self.startTime = startTime
        self.endTime = endTime
        self.notes = notes
    }
}

public struct ExternalEvent: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let title: String
    public let category: String
    public let organizer: String
    public let location: String
    public let startTime: Date
    public let endTime: Date
    public let description: String

    public init(
        id: String,
        title: String,
        category: String,
        organizer: String,
        location: String,
        startTime: Date,
        endTime: Date,
        description: String
    ) {
        self.id = id
        self.title = title
        self.category = category
        self.organizer = organizer
        self.location = location
        self.startTime = startTime
        self.endTime = endTime
        self.description = description
    }
}

public struct PersonalTask: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public var title: String
    public var description: String?
    public var dueDate: Date
    public let createdAt: Date

    public init(
        id: String = UUID().uuidString,
        title: String,
        description: String? = nil,
        dueDate: Date,
        createdAt: Date = Date()
    ) {
        self.id = id
        self.title = title
        self.description = description
        self.dueDate = dueDate
        self.createdAt = createdAt
    }
}

public enum NotificationCategory: String, Codable, CaseIterable, Hashable, Sendable {
    case announcement
    case content
    case grade
    case deadline
    case discussion
    case quiz

    public var displayName: String {
        switch self {
        case .announcement: return "Announcement"
        case .content: return "Content"
        case .grade: return "Grade"
        case .deadline: return "Deadline"
        case .discussion: return "Discussion"
        case .quiz: return "Quiz"
        }
    }
}

public enum NotificationTarget: Codable, Equatable, Hashable, Sendable {
    case courseOverview(courseId: String)
    case courseGrades(courseId: String, activityId: String? = nil)
    case activity(courseId: String, activityId: String)
    case announcement(courseId: String, announcementId: String)
    case discussion(courseId: String, topicId: String, threadId: String? = nil)
    case contentItem(courseId: String, contentItemId: String)
}

public struct NotificationItem: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let courseId: String
    /// Shared key identifying the underlying LMS entity so duplicate updates for the same content group cleanly.
    public let contentKey: String
    public let title: String
    public let message: String
    public let category: NotificationCategory
    public let timestamp: Date
    public let isImportant: Bool
    public let defaultRead: Bool
    public let target: NotificationTarget

    public init(
        id: String,
        courseId: String,
        contentKey: String,
        title: String,
        message: String,
        category: NotificationCategory,
        timestamp: Date,
        isImportant: Bool,
        defaultRead: Bool,
        target: NotificationTarget
    ) {
        self.id = id
        self.courseId = courseId
        self.contentKey = contentKey
        self.title = title
        self.message = message
        self.category = category
        self.timestamp = timestamp
        self.isImportant = isImportant
        self.defaultRead = defaultRead
        self.target = target
    }
}

public enum CourseMoreToolKind: String, Codable, CaseIterable, Identifiable, Hashable, Sendable {
    case announcements
    case groups
    case checklists
    case surveys
    case awards
    case people
    case deviceLabQueue
    case sqlSandbox
    case tutoringLab
    case writingCenter

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .announcements: return "Announcements"
        case .groups: return "Groups"
        case .checklists: return "Checklists"
        case .surveys: return "Surveys"
        case .awards: return "Awards & Certificates"
        case .people: return "People"
        case .deviceLabQueue: return "Device Testing Lab"
        case .sqlSandbox: return "SQL Schema Reference"
        case .tutoringLab: return "Math Help Center"
        case .writingCenter: return "Peer Writing Center"
        }
    }

    public var subtitle: String {
        switch self {
        case .announcements: return "Course updates, news, and attachments"
        case .groups: return "Project teams and lab partners"
        case .checklists: return "Milestone preparation checklists"
        case .surveys: return "Course feedback and midterm polls"
        case .awards: return "Earned course badges and milestones"
        case .people: return "Instructor, TAs, and enrolled roster"
        case .deviceLabQueue: return "iOS & Android physical hardware sign-out"
        case .sqlSandbox: return "PostgreSQL sample schema & EXPLAIN tips"
        case .tutoringLab: return "Drop-in linear algebra tutoring hours"
        case .writingCenter: return "Technical documentation review appointments"
        }
    }
}

public struct CourseGroupInfo: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let groupName: String
    public let topic: String
    public let members: [String]

    public init(id: String, groupName: String, topic: String, members: [String]) {
        self.id = id
        self.groupName = groupName
        self.topic = topic
        self.members = members
    }
}

public struct CourseChecklistItem: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let title: String
    public let detail: String
    public let defaultChecked: Bool

    public init(id: String, title: String, detail: String, defaultChecked: Bool = false) {
        self.id = id
        self.title = title
        self.detail = detail
        self.defaultChecked = defaultChecked
    }
}

public struct CourseSurvey: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let title: String
    public let prompt: String
    public let options: [String]
    public let closesLabel: String

    public init(id: String, title: String, prompt: String, options: [String], closesLabel: String) {
        self.id = id
        self.title = title
        self.prompt = prompt
        self.options = options
        self.closesLabel = closesLabel
    }
}

public struct CourseAward: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let title: String
    public let criteria: String
    public let earned: Bool
    public let earnedDateLabel: String?

    public init(id: String, title: String, criteria: String, earned: Bool, earnedDateLabel: String?) {
        self.id = id
        self.title = title
        self.criteria = criteria
        self.earned = earned
        self.earnedDateLabel = earnedDateLabel
    }
}

public struct CoursePerson: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let name: String
    public let role: String
    public let email: String

    public init(id: String, name: String, role: String, email: String) {
        self.id = id
        self.name = name
        self.role = role
        self.email = email
    }
}

public struct CourseToolSpecialtyInfo: Identifiable, Codable, Equatable, Hashable, Sendable {
    public let id: String
    public let tool: CourseMoreToolKind
    public let headline: String
    public let details: String
    public let highlights: [String]

    public init(id: String, tool: CourseMoreToolKind, headline: String, details: String, highlights: [String]) {
        self.id = id
        self.tool = tool
        self.headline = headline
        self.details = details
        self.highlights = highlights
    }
}

public struct CourseMoreData: Codable, Equatable, Hashable, Sendable {
    public let groups: [CourseGroupInfo]
    public let checklistItems: [CourseChecklistItem]
    public let surveys: [CourseSurvey]
    public let awards: [CourseAward]
    public let people: [CoursePerson]
    public let specialtyTools: [CourseToolSpecialtyInfo]

    public init(
        groups: [CourseGroupInfo] = [],
        checklistItems: [CourseChecklistItem] = [],
        surveys: [CourseSurvey] = [],
        awards: [CourseAward] = [],
        people: [CoursePerson] = [],
        specialtyTools: [CourseToolSpecialtyInfo] = []
    ) {
        self.groups = groups
        self.checklistItems = checklistItems
        self.surveys = surveys
        self.awards = awards
        self.people = people
        self.specialtyTools = specialtyTools
    }
}

public struct AcademicSnapshot: Equatable, Sendable {
    public let config: InstitutionConfig
    public let terms: [AcademicTerm]
    public let courses: [Course]
    public let announcements: [Announcement]
    public let modules: [ContentModule]
    public let contentItems: [ContentItem]
    public var activities: [Activity]
    public let gradeCategoryWeights: [GradeCategoryWeight]
    public let gradeItems: [GradeItem]
    public let classSessions: [ClassSession]
    public let externalEvents: [ExternalEvent]
    public var notifications: [NotificationItem]
    public let moreDataByCourseId: [String: CourseMoreData]

    public init(
        config: InstitutionConfig,
        terms: [AcademicTerm],
        courses: [Course],
        announcements: [Announcement],
        modules: [ContentModule],
        contentItems: [ContentItem],
        activities: [Activity],
        gradeCategoryWeights: [GradeCategoryWeight],
        gradeItems: [GradeItem],
        classSessions: [ClassSession] = [],
        externalEvents: [ExternalEvent],
        notifications: [NotificationItem],
        moreDataByCourseId: [String: CourseMoreData] = [:]
    ) {
        self.config = config
        self.terms = terms
        self.courses = courses
        self.announcements = announcements
        self.modules = modules
        self.contentItems = contentItems
        self.activities = activities
        self.gradeCategoryWeights = gradeCategoryWeights
        self.gradeItems = gradeItems
        self.classSessions = classSessions
        self.externalEvents = externalEvents
        self.notifications = notifications
        self.moreDataByCourseId = moreDataByCourseId
    }
}
