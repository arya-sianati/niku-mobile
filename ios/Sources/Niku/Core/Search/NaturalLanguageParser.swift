import Foundation

/// Deterministic local-timezone natural-language query parser.
/// Extracts deadline windows and status modifiers and strips them from remaining text terms.
public enum NaturalLanguageParser {

    public enum DeadlineModifier: Equatable, Hashable, Sendable {
        case overdue
        case today
        case tomorrow
        case thisWeek
        case nextWeek
        case upcoming
    }

    public enum StatusModifier: Equatable, Hashable, Sendable {
        case incomplete
        case completed
        case unread
    }

    public struct ParsedQuery: Equatable, Sendable {
        public let originalQuery: String
        public let deadlineModifier: DeadlineModifier?
        public let statusModifiers: Set<StatusModifier>
        public let remainingTokens: [String]
        public let isPureNaturalLanguage: Bool

        public init(
            originalQuery: String,
            deadlineModifier: DeadlineModifier?,
            statusModifiers: Set<StatusModifier>,
            remainingTokens: [String],
            isPureNaturalLanguage: Bool
        ) {
            self.originalQuery = originalQuery
            self.deadlineModifier = deadlineModifier
            self.statusModifiers = statusModifiers
            self.remainingTokens = remainingTokens
            self.isPureNaturalLanguage = isPureNaturalLanguage
        }
    }

    /// Parses NL deadline & status modifiers out of `query`, stripping matched modifier phrases/tokens.
    public static func parse(_ query: String) -> ParsedQuery {
        let tokens = TextNormalizer.tokenize(query)
        guard !tokens.isEmpty else {
            return ParsedQuery(
                originalQuery: query,
                deadlineModifier: nil,
                statusModifiers: [],
                remainingTokens: [],
                isPureNaturalLanguage: false
            )
        }

        var consumedIndices = Set<Int>()
        var deadline: DeadlineModifier?
        var statuses = Set<StatusModifier>()

        // Multi-word deadline phrases first (longest match first)
        let twoWordDeadlines: [(String, String, DeadlineModifier)] = [
            ("past", "due", .overdue),
            ("due", "today", .today),
            ("due", "tomorrow", .tomorrow),
            ("this", "week", .thisWeek),
            ("next", "week", .nextWeek),
            ("due", "soon", .upcoming),
        ]

        // Three-word phrase "due this week" / "due next week"
        if tokens.count >= 3 {
            for i in 0...(tokens.count - 3) {
                if tokens[i] == "due" && tokens[i + 1] == "this" && tokens[i + 2] == "week" {
                    deadline = deadline ?? .thisWeek
                    consumedIndices.formUnion([i, i + 1, i + 2])
                } else if tokens[i] == "due" && tokens[i + 1] == "next" && tokens[i + 2] == "week" {
                    deadline = deadline ?? .nextWeek
                    consumedIndices.formUnion([i, i + 1, i + 2])
                }
            }
        }

        if tokens.count >= 2 {
            for i in 0...(tokens.count - 2) {
                guard !consumedIndices.contains(i), !consumedIndices.contains(i + 1) else { continue }
                for (w1, w2, mod) in twoWordDeadlines {
                    if tokens[i] == w1 && tokens[i + 1] == w2 {
                        deadline = deadline ?? mod
                        consumedIndices.formUnion([i, i + 1])
                    }
                }
                if tokens[i] == "not" && tokens[i + 1] == "done" {
                    statuses.insert(.incomplete)
                    consumedIndices.formUnion([i, i + 1])
                }
            }
        }

        // Single-word deadline & status modifiers
        for (i, token) in tokens.enumerated() {
            guard !consumedIndices.contains(i) else { continue }
            switch token {
            case "overdue", "late", "missed":
                deadline = deadline ?? .overdue
                consumedIndices.insert(i)
            case "today":
                deadline = deadline ?? .today
                consumedIndices.insert(i)
            case "tomorrow":
                deadline = deadline ?? .tomorrow
                consumedIndices.insert(i)
            case "upcoming":
                deadline = deadline ?? .upcoming
                consumedIndices.insert(i)
            case "unfinished", "incomplete", "pending", "todo":
                statuses.insert(.incomplete)
                consumedIndices.insert(i)
            case "completed", "done", "finished", "submitted", "graded":
                statuses.insert(.completed)
                consumedIndices.insert(i)
            case "unread":
                statuses.insert(.unread)
                consumedIndices.insert(i)
            default:
                break
            }
        }

        // Generic filler word "due" if paired with status or deadline modifier
        if deadline != nil || !statuses.isEmpty {
            for (i, token) in tokens.enumerated() where !consumedIndices.contains(i) && token == "due" {
                consumedIndices.insert(i)
            }
        }

        let remaining = tokens.enumerated()
            .filter { !consumedIndices.contains($0.offset) }
            .map { $0.element }

        let hasNL = deadline != nil || !statuses.isEmpty
        return ParsedQuery(
            originalQuery: query,
            deadlineModifier: deadline,
            statusModifiers: statuses,
            remainingTokens: remaining,
            isPureNaturalLanguage: hasNL && remaining.isEmpty
        )
    }

    /// Evaluates whether `dueDate` matches the parsed `DeadlineModifier` in the local `Calendar`.
    public static func matchesDeadline(
        _ dueDate: Date,
        isCompleted: Bool,
        modifier: DeadlineModifier,
        referenceDate: Date,
        calendar: Calendar
    ) -> Bool {
        let startOfToday = calendar.startOfDay(for: referenceDate)
        switch modifier {
        case .overdue:
            return !isCompleted && dueDate < referenceDate
        case .today:
            return calendar.isDate(dueDate, inSameDayAs: referenceDate)
        case .tomorrow:
            guard let tomorrow = calendar.date(byAdding: .day, value: 1, to: startOfToday) else { return false }
            return calendar.isDate(dueDate, inSameDayAs: tomorrow)
        case .thisWeek:
            let weekday = calendar.component(.weekday, from: startOfToday)
            let daysSinceFirst = (weekday - calendar.firstWeekday + 7) % 7
            let startOfWeek = calendar.date(byAdding: .day, value: -daysSinceFirst, to: startOfToday) ?? startOfToday
            let endOfWeek = calendar.date(byAdding: .day, value: 7, to: startOfWeek) ?? startOfToday
            return dueDate >= startOfToday && dueDate < endOfWeek
        case .nextWeek:
            let weekday = calendar.component(.weekday, from: startOfToday)
            let daysSinceFirst = (weekday - calendar.firstWeekday + 7) % 7
            let startOfCurrentWeek = calendar.date(byAdding: .day, value: -daysSinceFirst, to: startOfToday) ?? startOfToday
            let startOfNextWeek = calendar.date(byAdding: .day, value: 7, to: startOfCurrentWeek) ?? startOfToday
            let endOfNextWeek = calendar.date(byAdding: .day, value: 7, to: startOfNextWeek) ?? startOfNextWeek
            return dueDate >= startOfNextWeek && dueDate < endOfNextWeek
        case .upcoming:
            let sevenDaysOut = calendar.date(byAdding: .day, value: 7, to: startOfToday) ?? startOfToday
            return !isCompleted && dueDate >= startOfToday && dueDate <= sevenDaysOut
        }
    }
}
