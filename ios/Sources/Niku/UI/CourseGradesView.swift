#if canImport(SwiftUI)
import SwiftUI
#if canImport(Charts)
import Charts
#endif

public struct CourseGradesView: View {
    public let store: NikuStore
    public let course: Course

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var isAnalyzeExpanded = true

    public init(store: NikuStore, course: Course) {
        self.store = store
        self.course = course
    }

    public var body: some View {
        let accent = store.courseColor(for: course.id).color
        let weights = store.gradeWeights(forCourseId: course.id)
        let rows = store.gradableRows(forCourseId: course.id)
        let trendPoints = store.gradeTrendPoints(forCourseId: course.id)
        let classSummary = store.courseClassComparison(forCourseId: course.id)

        List {
            // 1. Prominent Overall Grade Card
            Section {
                VStack(alignment: .leading, spacing: 10) {
                    HStack(alignment: .firstTextBaseline) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Overall Standing")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.secondary)
                            Text(String(format: "%.1f%%", course.currentPercentage))
                                .font(.largeTitle.weight(.bold))
                                .foregroundStyle(accent)
                        }
                        Spacer()
                        Text(course.letterGrade)
                            .font(.title.weight(.bold))
                            .padding(.horizontal, 14)
                            .padding(.vertical, 6)
                            .background(accent.opacity(0.15))
                            .foregroundStyle(accent)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }

                    let gradedCount = rows.filter {
                        if case .graded = $0.status { return true }
                        return false
                    }.count
                    Text("\(gradedCount) of \(rows.count) gradable items scored • \(course.credits) Credits")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                .padding(.vertical, 6)
            }

            // 2. Expandable Analyze Section (Apple Charts + Permitted Class Comparison)
            Section {
                DisclosureGroup(isExpanded: Binding(
                    get: { isAnalyzeExpanded },
                    set: { value in
                        withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                            isAnalyzeExpanded = value
                        }
                    }
                )) {
                    VStack(alignment: .leading, spacing: 18) {
                        if !weights.isEmpty {
                            categoryWeightsBlock(weights: weights, accent: accent)
                        }

                        if !trendPoints.isEmpty {
                            gradeTrendBlock(points: trendPoints, accent: accent)
                        }

                        classComparisonBlock(summary: classSummary, accent: accent)
                    }
                    .padding(.vertical, 8)
                } label: {
                    Label("Analyze & Class Comparison", systemImage: "chart.xyaxis.line")
                        .font(.headline)
                }
            }

            // 3. Complete List of Gradable Activities
            Section("Gradable Activities (\(rows.count))") {
                if rows.isEmpty {
                    Text("No graded or pending gradebook items yet.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(rows) { row in
                        if let linkedId = row.linkedActivityId {
                            NavigationLink(value: AppRoute.taskDetail(taskId: linkedId)) {
                                GradableRowCard(row: row, courseStatsPermitted: course.classStatsPermitted, accent: accent)
                            }
                        } else {
                            GradableRowCard(row: row, courseStatsPermitted: course.classStatsPermitted, accent: accent)
                        }
                    }
                }
            }
        }
        #if os(iOS)
        .listStyle(.insetGrouped)
        #endif
    }

    @ViewBuilder
    private func categoryWeightsBlock(weights: [GradeCategoryWeight], accent: Color) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Category Weights & Averages")
                .font(.subheadline.weight(.semibold))

            #if canImport(Charts)
            Chart(weights) { weight in
                BarMark(
                    x: .value("Category", weight.name),
                    y: .value("Score", weight.earnedPercent)
                )
                .foregroundStyle(accent.gradient)
                .annotation(position: .top) {
                    Text("\(Int(weight.weightPercent))% wt")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            .chartYScale(domain: 0...105)
            .frame(height: 150)
            #endif

            ForEach(weights) { weight in
                HStack {
                    Text(weight.name)
                        .font(.caption)
                    Spacer()
                    Text("\(Int(weight.weightPercent))% weight")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                    Text(String(format: "%.1f%%", weight.earnedPercent))
                        .font(.caption.weight(.bold))
                        .foregroundStyle(accent)
                }
            }
        }
    }

    @ViewBuilder
    private func gradeTrendBlock(points: [CourseGradeTrendPoint], accent: Color) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Scored Performance Trend")
                .font(.subheadline.weight(.semibold))

            #if canImport(Charts)
            Chart {
                ForEach(points) { pt in
                    LineMark(
                        x: .value("Item", pt.label),
                        y: .value("Your Score", pt.studentPercent)
                    )
                    .foregroundStyle(accent)

                    PointMark(
                        x: .value("Item", pt.label),
                        y: .value("Your Score", pt.studentPercent)
                    )
                    .foregroundStyle(accent)

                    if let classAvg = pt.classAveragePercent {
                        PointMark(
                            x: .value("Item", pt.label),
                            y: .value("Class Avg", classAvg)
                        )
                        .symbol(.diamond)
                        .foregroundStyle(Color.secondary)
                    }
                }
            }
            .chartYScale(domain: 50...105)
            .frame(height: 150)

            if points.contains(where: { $0.classAveragePercent != nil }) {
                HStack(spacing: 14) {
                    Label("Your Score", systemImage: "circle.fill")
                        .font(.caption2)
                        .foregroundStyle(accent)
                    Label("Class Average", systemImage: "diamond.fill")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            #endif
        }
    }

    @ViewBuilder
    private func classComparisonBlock(summary: ClassStatistics?, accent: Color) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Class Comparison")
                .font(.subheadline.weight(.semibold))

            if course.classStatsPermitted, let summary {
                HStack(spacing: 12) {
                    statMetric(label: "Class Avg", value: String(format: "%.1f%%", summary.meanPercent), tint: .secondary)
                    statMetric(label: "Median", value: String(format: "%.1f%%", summary.medianPercent), tint: .secondary)
                    statMetric(label: "High", value: String(format: "%.0f%%", summary.highPercent), tint: accent)
                    statMetric(label: "Low", value: String(format: "%.0f%%", summary.lowPercent), tint: .secondary)
                }
                .padding(.top, 2)
            } else {
                Label(
                    "Class comparison statistics are restricted or unavailable for \(course.code).",
                    systemImage: "lock.fill"
                )
                .font(.caption)
                .foregroundStyle(.secondary)
            }
        }
    }

    private func statMetric(label: String, value: String, tint: Color) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(value)
                .font(.subheadline.weight(.bold))
                .foregroundStyle(tint)
            Text(label)
                .font(.caption2)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct GradableRowCard: View {
    let row: GradableActivityRow
    let courseStatsPermitted: Bool
    let accent: Color

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(row.title)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.primary)
                    Text("\(row.categoryName) • \(Int(row.weightPercent))% weight")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                statusView
            }

            if let feedback = row.instructorFeedback, !feedback.isEmpty {
                Text("Feedback: \(feedback)")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            if row.classStatsPermitted, let stats = row.classStatistics {
                Text(String(format: "Class Avg %.1f%% • Median %.1f%% • Range %.0f%%–%.0f%%", stats.meanPercent, stats.medianPercent, stats.lowPercent, stats.highPercent))
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            } else if !courseStatsPermitted || !row.classStatsPermitted {
                Text("Class stats restricted / unavailable")
                    .font(.caption2)
                    .foregroundStyle(.tertiary)
            }
        }
        .padding(.vertical, 4)
    }

    @ViewBuilder
    private var statusView: some View {
        switch row.status {
        case .graded(let score, let max):
            let scoreText = score.truncatingRemainder(dividingBy: 1) == 0 ? "\(Int(score))" : String(format: "%.1f", score)
            let maxText = "\(Int(max))"
            VStack(alignment: .trailing, spacing: 2) {
                Text("\(scoreText) / \(maxText)")
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(accent)
                Text("Graded")
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(CourseColorToken.emerald.color)
            }
        case .submittedAwaitingGrade:
            Text(row.status.badgeText)
                .font(.caption2.weight(.semibold))
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background(CourseColorToken.cobalt.color.opacity(0.14))
                .foregroundStyle(CourseColorToken.cobalt.color)
                .clipShape(Capsule())
        case .overdue:
            Text("Overdue")
                .font(.caption2.weight(.semibold))
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background(Color.red.opacity(0.14))
                .foregroundStyle(Color.red)
                .clipShape(Capsule())
        case .notSubmitted:
            Text("Not Submitted")
                .font(.caption2.weight(.semibold))
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background(NikuTheme.subtleFill)
                .foregroundStyle(.secondary)
                .clipShape(Capsule())
        }
    }
}
#endif
