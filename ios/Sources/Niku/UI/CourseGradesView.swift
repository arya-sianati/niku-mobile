#if canImport(SwiftUI)
import SwiftUI
#if canImport(Charts)
import Charts
#endif

public struct CourseGradesView: View {
    public let store: NikuStore
    public let course: Course

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var isAnalysisExpanded = false

    public init(store: NikuStore, course: Course) {
        self.store = store
        self.course = course
    }

    public var body: some View {
        let colorToken = store.courseColor(for: course.id)
        let accent = colorToken.color
        let accentText = colorToken.textColor
        let weights = store.gradeWeights(forCourseId: course.id)
        let rows = store.gradableRows(forCourseId: course.id)
        let trendPoints = store.gradeTrendPoints(forCourseId: course.id)
        let classSummary = store.courseClassComparison(forCourseId: course.id)
        let insights = store.academicInsights(forCourseId: course.id)

        List {
            // 1. Overall Grade
            overallGradeSection(rows: rows, accent: accent, accentText: accentText)

            // 2. Gradable Activities
            gradableActivitiesSection(rows: rows, accentText: accentText)

            // 3. Class Statistics (separate section after Gradable Activities; strictly gated by classStatsPermitted)
            classStatisticsSection(rows: rows, summary: classSummary, accentText: accentText)

            // 4. Analysis (separate expandable section at the bottom, collapsed by default)
            analysisSection(
                weights: weights,
                trendPoints: trendPoints,
                insights: insights,
                accent: accent,
                accentText: accentText
            )
        }
        #if os(iOS)
        .listStyle(.insetGrouped)
        #endif
        .onChange(of: course.id) { _, _ in
            isAnalysisExpanded = false
        }
    }

    @ViewBuilder
    private func overallGradeSection(
        rows: [GradableActivityRow],
        accent: Color,
        accentText: Color
    ) -> some View {
        Section {
            let gradedCount = rows.filter {
                if case .graded = $0.status { return true }
                return false
            }.count

            HStack(spacing: 16) {
                GradeRingChart(
                    percentage: course.currentPercentage,
                    accentColor: accent,
                    size: 64,
                    strokeWidth: 6,
                    reduceMotion: reduceMotion
                )

                VStack(alignment: .leading, spacing: 2) {
                    Text("Overall Standing")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                    Text(String(format: "%.1f%%", course.currentPercentage))
                        .font(.system(.title, design: .rounded, weight: .bold))
                        .foregroundStyle(.primary)
                    Text("\(gradedCount) of \(rows.count) scored • \(course.credits) Credits")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }

                Spacer()

                if !course.letterGrade.isEmpty {
                    Text(course.letterGrade)
                        .font(.system(.title2, design: .rounded, weight: .bold))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(accent.opacity(0.14))
                        .foregroundStyle(accentText)
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
            }
            .padding(.vertical, 6)
        }
    }

    @ViewBuilder
    private func gradableActivitiesSection(
        rows: [GradableActivityRow],
        accentText: Color
    ) -> some View {
        Section("Gradable Activities (\(rows.count))") {
            if rows.isEmpty {
                Text("No graded or pending gradebook items yet.")
                    .foregroundStyle(.secondary)
            } else {
                ForEach(rows) { row in
                    if let linkedId = row.linkedActivityId {
                        NavigationLink(value: AppRoute.taskDetail(taskId: linkedId)) {
                            GradableRowCard(row: row, courseStatsPermitted: course.classStatsPermitted, accentText: accentText)
                        }
                    } else {
                        GradableRowCard(row: row, courseStatsPermitted: course.classStatsPermitted, accentText: accentText)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func classStatisticsSection(
        rows: [GradableActivityRow],
        summary: ClassStatistics?,
        accentText: Color
    ) -> some View {
        Section("Class Statistics") {
            if !course.classStatsPermitted {
                Label(
                    "Class comparison statistics are restricted by the instructor for \(course.code).",
                    systemImage: "lock.fill"
                )
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .padding(.vertical, 2)
            } else if let summary {
                let permittedCount = rows.filter { $0.classStatsPermitted && $0.classStatistics != nil }.count
                VStack(alignment: .leading, spacing: 8) {
                    HStack(spacing: 12) {
                        statMetric(label: "Class Avg", value: String(format: "%.1f%%", summary.meanPercent), tint: .secondary)
                        statMetric(label: "Median", value: String(format: "%.1f%%", summary.medianPercent), tint: .secondary)
                        statMetric(label: "High", value: String(format: "%.0f%%", summary.highPercent), tint: accentText)
                        statMetric(label: "Low", value: String(format: "%.0f%%", summary.lowPercent), tint: .secondary)
                    }

                    Text("Summary across \(permittedCount) instructor-permitted graded \(permittedCount == 1 ? "item" : "items").")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                .padding(.vertical, 4)
            } else {
                Label(
                    "Class comparison statistics are unavailable for \(course.code) right now.",
                    systemImage: "chart.bar.xaxis"
                )
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .padding(.vertical, 2)
            }
        }
    }

    @ViewBuilder
    private func analysisSection(
        weights: [GradeCategoryWeight],
        trendPoints: [CourseGradeTrendPoint],
        insights: [String],
        accent: Color,
        accentText: Color
    ) -> some View {
        Section {
            DisclosureGroup(isExpanded: Binding(
                get: { isAnalysisExpanded },
                set: { value in
                    withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                        isAnalysisExpanded = value
                    }
                }
            )) {
                VStack(alignment: .leading, spacing: 18) {
                    if !weights.isEmpty {
                        categoryWeightsBlock(weights: weights, accent: accent, accentText: accentText)
                    }

                    if !trendPoints.isEmpty {
                        gradeTrendBlock(points: trendPoints, accent: accent, accentText: accentText)
                    }

                    if !insights.isEmpty {
                        academicInsightsBlock(insights: insights, accentText: accentText)
                    }
                }
                .padding(.vertical, 8)
            } label: {
                VStack(alignment: .leading, spacing: 2) {
                    Label("Analysis", systemImage: "chart.xyaxis.line")
                        .font(.headline)
                    if !isAnalysisExpanded {
                        Text("Category weights, grade trend charts & insights")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func categoryWeightsBlock(weights: [GradeCategoryWeight], accent: Color, accentText: Color) -> some View {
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
            .chartYScale(domain: 0...108)
            .chartXAxis {
                AxisMarks { value in
                    AxisGridLine()
                    AxisTick()
                    AxisValueLabel {
                        if let name = value.as(String.self) {
                            Text(shortChartLabel(name))
                                .font(.caption2)
                                .lineLimit(1)
                        }
                    }
                }
            }
            .frame(height: 155)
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
                        .foregroundStyle(accentText)
                }
            }
        }
    }

    @ViewBuilder
    private func gradeTrendBlock(points: [CourseGradeTrendPoint], accent: Color, accentText: Color) -> some View {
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
            .chartXScale(range: .plotDimension(padding: 18))
            .chartXAxis {
                AxisMarks { value in
                    AxisGridLine()
                    AxisTick()
                    AxisValueLabel {
                        if let label = value.as(String.self) {
                            Text(shortChartLabel(label))
                                .font(.caption2)
                                .lineLimit(1)
                        }
                    }
                }
            }
            .frame(height: 155)

            if points.contains(where: { $0.classAveragePercent != nil }) {
                HStack(spacing: 14) {
                    Label("Your Score", systemImage: "circle.fill")
                        .font(.caption2)
                        .foregroundStyle(accentText)
                    Label("Class Average", systemImage: "diamond.fill")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            #endif
        }
    }

    private func shortChartLabel(_ raw: String) -> String {
        let primary = raw
            .components(separatedBy: ":")
            .first?
            .components(separatedBy: "&")
            .first?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? raw
        let words = primary.split(separator: " ")
        let candidate: String
        if primary.count <= 10 {
            candidate = primary
        } else if let first = words.first, let second = words.dropFirst().first, first.count + second.count + 1 <= 11 {
            candidate = "\(first) \(second)"
        } else {
            candidate = String(primary.prefix(9)) + "…"
        }
        return candidate
    }

    @ViewBuilder
    private func academicInsightsBlock(insights: [String], accentText: Color) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Academic Insights")
                .font(.subheadline.weight(.semibold))

            ForEach(insights, id: \.self) { insight in
                HStack(alignment: .top, spacing: 8) {
                    Image(systemName: "sparkles")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(accentText)
                        .padding(.top, 2)
                        .accessibilityHidden(true)
                    Text(insight)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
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
    let accentText: Color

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

            if row.pointsEarned != nil {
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
                    .foregroundStyle(accentText)
                Text("Graded")
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(CourseColorToken.emerald.textColor)
            }
        case .submittedAwaitingGrade:
            Text(row.status.badgeText)
                .font(.caption2.weight(.semibold))
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background(CourseColorToken.cobalt.color.opacity(0.14))
                .foregroundStyle(CourseColorToken.cobalt.textColor)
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

private struct GradeRingChart: View {
    let percentage: Double
    let accentColor: Color
    let size: CGFloat
    let strokeWidth: CGFloat
    let reduceMotion: Bool

    @State private var animatedProgress: Double = 0.0

    var body: some View {
        let clamped = min(max(percentage / 100.0, 0.0), 1.0)
        ZStack {
            // Neutral remaining track
            Circle()
                .stroke(Color.secondary.opacity(0.18), lineWidth: strokeWidth)

            // Course-color animated progress ring
            Circle()
                .trim(from: 0.0, to: reduceMotion ? clamped : animatedProgress)
                .stroke(
                    accentColor,
                    style: StrokeStyle(lineWidth: strokeWidth, lineCap: .round)
                )
                .rotationEffect(.degrees(-90))
        }
        .frame(width: size, height: size)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(String(format: "Grade standing %.1f percent", percentage))
        .onAppear {
            if reduceMotion {
                animatedProgress = clamped
            } else {
                withAnimation(.easeOut(duration: 0.8)) {
                    animatedProgress = clamped
                }
            }
        }
        .onChange(of: percentage) { _, newPercent in
            let newClamped = min(max(newPercent / 100.0, 0.0), 1.0)
            if reduceMotion {
                animatedProgress = newClamped
            } else {
                withAnimation(.easeOut(duration: 0.6)) {
                    animatedProgress = newClamped
                }
            }
        }
    }
}
#endif
