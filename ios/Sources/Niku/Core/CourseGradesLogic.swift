import Foundation

public enum CourseActivityFilter: String, CaseIterable, Identifiable, Hashable, Sendable {
    case all
    case incomplete
    case assignments
    case discussions
    case quizzes
    case exams
    case projects

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .all: return "All Activities"
        case .incomplete: return "Incomplete Only"
        case .assignments: return "Assignments"
        case .discussions: return "Discussions"
        case .quizzes: return "Quizzes"
        case .exams: return "Exams"
        case .projects: return "Projects"
        }
    }
}

public enum GradableDisplayStatus: Equatable, Hashable, Sendable {
    case graded(score: Double, max: Double)
    case submittedAwaitingGrade
    case overdue
    case notSubmitted

    public var badgeText: String {
        switch self {
        case .graded: return "Graded"
        case .submittedAwaitingGrade: return "Submitted — Awaiting Grade"
        case .overdue: return "Overdue"
        case .notSubmitted: return "Not Submitted"
        }
    }
}

public struct GradableActivityRow: Identifiable, Equatable, Sendable {
    public let id: String
    public let title: String
    public let categoryName: String
    public let linkedActivityId: String?
    public let pointsEarned: Double?
    public let pointsPossible: Double
    public let weightPercent: Double
    public let gradedAt: Date?
    public let dueDate: Date?
    public let instructorFeedback: String?
    public let status: GradableDisplayStatus
    public let classStatsPermitted: Bool
    public let classStatistics: ClassStatistics?

    public var percentageScore: Double? {
        guard let pointsEarned, pointsPossible > 0 else { return nil }
        return (pointsEarned / pointsPossible) * 100.0
    }
}

public struct CourseGradeTrendPoint: Identifiable, Equatable, Sendable {
    public let id: String
    public let label: String
    public let date: Date
    public let studentPercent: Double
    public let classAveragePercent: Double?
}

public enum CourseGradesLogic {
    public static func filteredActivities(
        activities: [PlannerTaskItem],
        filter: CourseActivityFilter
    ) -> [PlannerTaskItem] {
        let filtered: [PlannerTaskItem]
        switch filter {
        case .all:
            filtered = activities
        case .incomplete:
            filtered = activities.filter { !$0.isCompletedForPlanner }
        case .assignments:
            filtered = activities.filter { $0.type == .assignment }
        case .discussions:
            filtered = activities.filter { $0.type == .discussion }
        case .quizzes:
            filtered = activities.filter { $0.type == .quiz }
        case .exams:
            filtered = activities.filter { $0.type == .exam }
        case .projects:
            filtered = activities.filter { $0.type == .project }
        }

        // Chronological order (earliest due date first), keeping incomplete clear
        return filtered.sorted { lhs, rhs in
            if lhs.dueDate != rhs.dueDate { return lhs.dueDate < rhs.dueDate }
            return lhs.title < rhs.title
        }
    }

    public static func gradableRows(
        course: Course,
        gradeItems: [GradeItem],
        weights: [GradeCategoryWeight],
        activities: [Activity],
        taskSubmissions: [String: TaskSubmissionRecord],
        referenceDate: Date
    ) -> [GradableActivityRow] {
        let weightsById = Dictionary(uniqueKeysWithValues: weights.map { ($0.id, $0.name) })
        let activitiesById = Dictionary(uniqueKeysWithValues: activities.map { ($0.id, $0) })

        return gradeItems.map { item in
            let linkedActivity = item.linkedActivityId.flatMap { activitiesById[$0] }
            let categoryName = weightsById[item.categoryId] ?? "Coursework"

            let status: GradableDisplayStatus
            if let earned = item.pointsEarned {
                status = .graded(score: earned, max: item.pointsPossible)
            } else if let linkedActivity {
                let submittedLocally = taskSubmissions[linkedActivity.id] != nil
                if case .graded(_, let score, let max, _) = linkedActivity.brightspaceStatus {
                    status = .graded(score: score, max: max)
                } else if linkedActivity.brightspaceStatus.isSubmitted || submittedLocally {
                    status = .submittedAwaitingGrade
                } else if linkedActivity.dueDate < referenceDate {
                    status = .overdue
                } else {
                    status = .notSubmitted
                }
            } else {
                status = .notSubmitted
            }

            let effectivePermitted = course.classStatsPermitted && item.classStatsPermitted
            return GradableActivityRow(
                id: item.id,
                title: item.title,
                categoryName: categoryName,
                linkedActivityId: item.linkedActivityId,
                pointsEarned: item.pointsEarned,
                pointsPossible: item.pointsPossible,
                weightPercent: item.weightPercent,
                gradedAt: item.gradedAt,
                dueDate: linkedActivity?.dueDate,
                instructorFeedback: item.instructorFeedback,
                status: status,
                classStatsPermitted: effectivePermitted,
                classStatistics: effectivePermitted ? item.classStatistics : nil
            )
        }
        .sorted { lhs, rhs in
            let lhsDate = lhs.gradedAt ?? lhs.dueDate ?? .distantFuture
            let rhsDate = rhs.gradedAt ?? rhs.dueDate ?? .distantFuture
            return lhsDate < rhsDate
        }
    }

    public static func gradeTrendPoints(
        course: Course,
        rows: [GradableActivityRow]
    ) -> [CourseGradeTrendPoint] {
        rows.compactMap { row in
            guard let pct = row.percentageScore, let date = row.gradedAt ?? row.dueDate else {
                return nil
            }
            let permittedAvg: Double? = (course.classStatsPermitted && row.classStatsPermitted)
                ? row.classStatistics?.meanPercent
                : nil
            return CourseGradeTrendPoint(
                id: row.id,
                label: String(row.title.prefix(18)),
                date: date,
                studentPercent: pct,
                classAveragePercent: permittedAvg
            )
        }
        .sorted { $0.date < $1.date }
    }

    /// Aggregates permitted class statistics across graded items only when `course.classStatsPermitted == true`.
    public static func courseClassComparisonSummary(
        course: Course,
        rows: [GradableActivityRow]
    ) -> ClassStatistics? {
        guard course.classStatsPermitted else { return nil }
        let stats = rows.compactMap { row -> ClassStatistics? in
            guard row.classStatsPermitted else { return nil }
            return row.classStatistics
        }
        guard !stats.isEmpty else { return nil }
        let count = Double(stats.count)
        return ClassStatistics(
            meanPercent: stats.map(\.meanPercent).reduce(0, +) / count,
            medianPercent: stats.map(\.medianPercent).reduce(0, +) / count,
            highPercent: stats.map(\.highPercent).max() ?? 100.0,
            lowPercent: stats.map(\.lowPercent).min() ?? 0.0
        )
    }

    private static func formattedPercent(_ value: Double) -> String {
        String(format: "%.1f%%", value)
    }

    /// Produces factual academic insights from the student's own standing, category weights, and rows.
    public static func academicInsights(
        course: Course,
        weights: [GradeCategoryWeight],
        rows: [GradableActivityRow]
    ) -> [String] {
        var insights: [String] = []

        let strongest = weights.max { lhs, rhs in
            if lhs.earnedPercent != rhs.earnedPercent {
                return lhs.earnedPercent < rhs.earnedPercent
            }
            return lhs.weightPercent < rhs.weightPercent
        }
        if let strongest {
            insights.append(
                "Strongest category: \(strongest.name) (\(formattedPercent(strongest.earnedPercent)) average, \(Int(strongest.weightPercent))% weight)."
            )
        }

        if weights.count > 1 {
            let heaviest = weights.max { lhs, rhs in
                if lhs.weightPercent != rhs.weightPercent {
                    return lhs.weightPercent < rhs.weightPercent
                }
                return lhs.earnedPercent < rhs.earnedPercent
            }
            if let heaviest, heaviest.id != strongest?.id {
                insights.append(
                    "Highest weight: \(heaviest.name) (\(Int(heaviest.weightPercent))% of course grade, currently \(formattedPercent(heaviest.earnedPercent)))."
                )
            } else if let lowest = weights.min(by: { $0.earnedPercent < $1.earnedPercent }) {
                insights.append(
                    "Biggest opportunity: \(lowest.name) (\(formattedPercent(lowest.earnedPercent)) average, \(Int(lowest.weightPercent))% weight)."
                )
            }
        }

        let pendingRows = rows.filter {
            if case .graded = $0.status { return false }
            return true
        }
        if !pendingRows.isEmpty {
            let pendingWeight = pendingRows.reduce(0.0) { $0 + $1.weightPercent }
            let itemLabel = pendingRows.count == 1 ? "item" : "items"
            if pendingWeight > 0 {
                insights.append(
                    "\(pendingRows.count) ungraded \(itemLabel) remaining (\(Int(pendingWeight))% listed weight)."
                )
            } else {
                insights.append("\(pendingRows.count) ungraded \(itemLabel) remaining.")
            }
        } else if !rows.isEmpty {
            if rows.count == 1 {
                insights.append("The listed gradable item has been scored.")
            } else {
                insights.append("All \(rows.count) listed gradable items have been scored.")
            }
        }

        if weights.isEmpty && rows.isEmpty {
            insights.append(
                "Published final standing is \(formattedPercent(course.currentPercentage)) (\(course.letterGrade)). Detailed category breakdowns are unavailable for this course."
            )
        }

        return insights
    }

    /// Returns enabled adaptive More tools for a given course.
    public static func enabledTools(for course: Course) -> [CourseMoreToolKind] {
        course.enabledMoreTools
    }
}
