import Foundation

/// Quality of a string match for tier-based scoring.
public enum MatchQuality: Int, Comparable, Sendable {
    case none = 0
    case bodyOnly = 1
    case metadata = 2
    case fuzzyTitle = 3
    case multiTokenTitle = 4
    case titlePrefixOrPhrase = 5
    case exactCourseCodeOrTitle = 6

    public static let fuzzy: MatchQuality = .fuzzyTitle
    public static let contains: MatchQuality = .multiTokenTitle
    public static let prefix: MatchQuality = .titlePrefixOrPhrase
    public static let exact: MatchQuality = .exactCourseCodeOrTitle

    public static func < (lhs: MatchQuality, rhs: MatchQuality) -> Bool {
        lhs.rawValue < rhs.rawValue
    }
}

/// Tier-based scoring, discussion penalty/lift, deduplication, and deterministic tie-breaking.
public enum SearchRanking {

    /// Discussion penalty under `All` category (-35) unless query explicitly mentions discussion/thread/reply/post.
    public static let discussionPenaltyUnderAll: Double = -35

    /// Keywords that lift the discussion down-rank under `All`.
    public static let discussionKeywords: Set<String> = [
        "discussion", "discussions", "thread", "threads", "reply", "replies", "post", "posts"
    ]

    /// Base score from tier hierarchy (1..6):
    /// (1) Exact course code / exact title -> 600
    /// (2) Title prefix / phrase -> 450
    /// (3) Multi-token title match -> 320
    /// (4) Bounded typo title match -> 220
    /// (5) Subtitle/metadata/course context -> 140
    /// (6) Body / PDF full-text -> 80 (+ capped occurrence boost)
    public static func tierBaseScore(for quality: MatchQuality) -> Double {
        switch quality {
        case .exactCourseCodeOrTitle: return 600
        case .titlePrefixOrPhrase:    return 450
        case .multiTokenTitle:        return 320
        case .fuzzyTitle:             return 220
        case .metadata:               return 140
        case .bodyOnly:               return 80
        case .none:                   return 0
        }
    }

    /// Computes composite score for a candidate result.
    public static func score(
        entityKind: SearchResultKind,
        matchQuality: MatchQuality,
        extraFieldMatches: Int = 0,
        pdfOccurrences: Int = 0,
        category: SearchCategory,
        queryTokens: [String],
        isCurrentTerm: Bool = true
    ) -> Double {
        var total = tierBaseScore(for: matchQuality)

        total += Double(max(0, 15 - entityKind.canonicalPriority)) * 0.5

        if pdfOccurrences > 0 {
            total += Double(min(pdfOccurrences, 10)) * 2.0
        }

        total += Double(min(extraFieldMatches, 4)) * 4.0

        if isCurrentTerm {
            total += 10.0
        }

        if category == .all,
           (entityKind == .discussionThread || entityKind == .discussionPost) {
            let mentionsDiscussion = queryTokens.contains { discussionKeywords.contains($0) }
            if !mentionsDiscussion {
                total += discussionPenaltyUnderAll
            }
        }

        return total
    }

    /// Deduplicates results by `(entityKind, canonicalId)`, preserving the highest-scored result.
    public static func deduplicate(_ results: [SearchResult]) -> [SearchResult] {
        var indexByKey: [String: Int] = [:]
        var deduped: [SearchResult] = []
        deduped.reserveCapacity(results.count)

        for result in results {
            let key = "\(result.entityKind.rawValue):\(result.canonicalId)"
            if let existingIdx = indexByKey[key] {
                if result.score > deduped[existingIdx].score {
                    deduped[existingIdx] = result
                }
            } else {
                indexByKey[key] = deduped.count
                deduped.append(result)
            }
        }
        return deduped
    }

    /// Deterministic sort:
    /// 1. `score` descending (unless `prioritizeDueDateUrgency` is true for pure NL deadline queries)
    /// 2. Current term before Archived
    /// 3. Urgency (`dueDate` ascending)
    /// 4. Recency (`recencyDate` descending)
    /// 5. Canonical type priority (`entityKind.canonicalPriority` ascending)
    /// 6. Lexicographical `title`, then `id`
    public static func sort(_ results: [SearchResult], prioritizeDueDateUrgency: Bool = false) -> [SearchResult] {
        results.sorted { lhs, rhs in
            if prioritizeDueDateUrgency {
                if lhs.isCurrentTerm != rhs.isCurrentTerm {
                    return lhs.isCurrentTerm
                }
                switch (lhs.dueDate, rhs.dueDate) {
                case (let lDue?, let rDue?) where lDue != rDue:
                    return lDue < rDue
                case (_?, nil):
                    return true
                case (nil, _?):
                    return false
                default:
                    break
                }
            }

            if abs(lhs.score - rhs.score) > 0.0001 {
                return lhs.score > rhs.score
            }
            if lhs.isCurrentTerm != rhs.isCurrentTerm {
                return lhs.isCurrentTerm
            }
            switch (lhs.dueDate, rhs.dueDate) {
            case (let lDue?, let rDue?) where lDue != rDue:
                return lDue < rDue
            case (_?, nil):
                return true
            case (nil, _?):
                return false
            default:
                break
            }
            switch (lhs.recencyDate, rhs.recencyDate) {
            case (let lRec?, let rRec?) where lRec != rRec:
                return lRec > rRec
            case (_?, nil):
                return true
            case (nil, _?):
                return false
            default:
                break
            }
            if lhs.entityKind.canonicalPriority != rhs.entityKind.canonicalPriority {
                return lhs.entityKind.canonicalPriority < rhs.entityKind.canonicalPriority
            }
            if lhs.title != rhs.title {
                return lhs.title < rhs.title
            }
            return lhs.id < rhs.id
        }
    }
}
