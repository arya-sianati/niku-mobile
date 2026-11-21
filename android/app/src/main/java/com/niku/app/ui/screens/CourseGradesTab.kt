package com.niku.app.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.GradableActivityStatus
import com.niku.app.model.GradeCategoryWeight
import com.niku.app.model.GradeClassStats
import com.niku.app.state.CourseGradeAnalysis
import com.niku.app.state.CourseGradesSection
import com.niku.app.state.GradableActivityRow
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.SectionHeader
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import com.niku.app.util.DateMath
import java.util.Locale

@Composable
fun CourseGradesTab(
    course: Course,
    state: NikuStateHolder
) {
    val colorToken = state.courseColor(course.id)
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val accent = colorToken.accessibleInk(isDark)
    val rows = state.gradableActivitiesForCourse(course.id)
    val analysis = remember(course.id, rows) {
        state.gradeAnalysisForCourse(course.id)
    }
    val classStats = state.permittedCourseClassStats(course.id)

    // Collapsed by default at the bottom of Grades.
    var analysisExpanded by remember(course.id) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        state.gradesSectionOrder().forEach { section ->
            when (section) {
                CourseGradesSection.OVERALL_GRADE -> {
                    item(key = "overall-grade-card") {
                        OverallGradeCard(
                            course = course,
                            colorToken = colorToken,
                            isDark = isDark,
                            accent = accent,
                            rows = rows,
                            gradedCount = analysis.gradedRows.size
                        )
                    }
                }

                CourseGradesSection.GRADABLE_ACTIVITIES -> {
                    item(key = "gradable-activities-header") {
                        SectionHeader(
                            title = "Gradable Activities",
                            trailing = {
                                Text(
                                    text = "${rows.size} total items",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }

                    if (rows.isEmpty()) {
                        item(key = "gradable-empty") {
                            GroupedSectionCard {
                                Text(
                                    text = "No gradable activities recorded for ${course.code}.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        item(key = "gradable-list-card") {
                            GroupedSectionCard {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    rows.forEachIndexed { index, row ->
                                        GradableActivityItemRow(
                                            row = row,
                                            colorToken = colorToken,
                                            isDark = isDark,
                                            state = state,
                                            onClick = {
                                                row.taskId?.let { state.openTaskDetail(it) }
                                            }
                                        )
                                        if (index < rows.lastIndex) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                                thickness = 0.75.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                CourseGradesSection.CLASS_STATISTICS -> {
                    item(key = "class-stats") {
                        ClassStatisticsCard(
                            course = course,
                            stats = classStats,
                            accent = accent
                        )
                    }
                }

                CourseGradesSection.ANALYSIS -> {
                    item(key = "grade-analysis") {
                        GradeAnalysisCard(
                            course = course,
                            analysis = analysis,
                            expanded = analysisExpanded,
                            accent = accent,
                            onToggleExpand = { analysisExpanded = !analysisExpanded }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeRingChart(
    percentage: Double,
    accentColor: Color,
    modifier: Modifier = Modifier,
    sizeDp: Int = 62,
    strokeWidthDp: Float = 6f
) {
    val clamped = (percentage / 100.0).coerceIn(0.0, 1.0).toFloat()
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "gradeRingSweep"
    )
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)

    Canvas(
        modifier = modifier
            .size(sizeDp.dp)
            .semantics {
                contentDescription = "Grade standing ${String.format(Locale.US, "%.1f", percentage)}%"
            }
    ) {
        val stroke = Stroke(width = strokeWidthDp.dp.toPx(), cap = StrokeCap.Round)
        drawArc(
            color = trackColor,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = stroke
        )
        drawArc(
            color = accentColor,
            startAngle = -90f,
            sweepAngle = animatedProgress * 360f,
            useCenter = false,
            style = stroke
        )
    }
}

@Composable
private fun OverallGradeCard(
    course: Course,
    colorToken: CourseColorToken,
    isDark: Boolean,
    accent: Color,
    rows: List<GradableActivityRow>,
    gradedCount: Int
) {
    GroupedSectionCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Ring visualization
                GradeRingChart(
                    percentage = course.currentGradePercent,
                    accentColor = accent,
                    sizeDp = 62,
                    strokeWidthDp = 6f
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Overall Standing",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "${String.format(Locale.US, "%.1f", course.currentGradePercent)}%",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$gradedCount of ${rows.size} scored • ${course.credits} Credits",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (course.letterGrade.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colorToken.softTint(isDark)
                    ) {
                        Text(
                            text = course.letterGrade,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val awaitingCount = rows.count { it.status == GradableActivityStatus.SUBMITTED_AWAITING_GRADE }
                val openCount = rows.count {
                    it.status == GradableActivityStatus.NOT_SUBMITTED ||
                        it.status == GradableActivityStatus.OVERDUE
                }
                GradeMetricMini("Graded", "$gradedCount")
                GradeMetricMini("Awaiting Grade", "$awaitingCount")
                GradeMetricMini("Remaining", "$openCount")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClassStatisticsCard(
    course: Course,
    stats: GradeClassStats?,
    accent: Color
) {
    GroupedSectionCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Class Statistics",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            if (stats != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GradeMetricMini(
                        label = "You",
                        value = "${String.format(Locale.US, "%.1f", course.currentGradePercent)}%",
                        highlightColor = accent
                    )
                    GradeMetricMini(
                        label = "Class Mean",
                        value = "${String.format(Locale.US, "%.1f", stats.classAveragePercent)}%"
                    )
                    stats.classMedianPercent?.let {
                        GradeMetricMini(
                            label = "Median",
                            value = "${String.format(Locale.US, "%.1f", it)}%"
                        )
                    }
                    stats.highPercent?.let {
                        GradeMetricMini(
                            label = "High",
                            value = "${String.format(Locale.US, "%.1f", it)}%"
                        )
                    }
                    stats.lowPercent?.let {
                        GradeMetricMini(
                            label = "Low",
                            value = "${String.format(Locale.US, "%.1f", it)}%"
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Statistics restricted",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = course.statsRestrictionNote
                            ?: "Class statistics are restricted by the instructor for this course and are not displayed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun GradeAnalysisCard(
    course: Course,
    analysis: CourseGradeAnalysis,
    expanded: Boolean,
    accent: Color,
    onToggleExpand: () -> Unit
) {
    GroupedSectionCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Analysis",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = if (expanded) {
                            "Category weights, score trends, and grade breakdown"
                        } else {
                            "Tap to expand category weights, score trends, and grade insights"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) {
                        Icons.Filled.KeyboardArrowUp
                    } else {
                        Icons.Filled.KeyboardArrowDown
                    },
                    contentDescription = if (expanded) "Collapse analysis" else "Expand analysis",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (expanded) {
                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (analysis.weights.isEmpty() && analysis.gradedRows.isEmpty()) {
                        Text(
                            text = "Detailed category weights and score trends are not available for ${course.code}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (course.gradingPolicyNote.isNotBlank()) {
                            Text(
                                text = "Grading policy: ${course.gradingPolicyNote}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        if (analysis.weights.isNotEmpty()) {
                            CategoryWeightChart(
                                weights = analysis.weights,
                                accentColor = accent,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                mutedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            GradeBreakdownInsights(
                                analysis = analysis,
                                gradingPolicyNote = course.gradingPolicyNote,
                                accentColor = accent
                            )

                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }

                        GradeTrendChart(
                            gradedRows = analysis.gradedRows,
                            classAveragePercent = analysis.permittedClassAveragePercent,
                            classStatsPermitted = course.classStatsPermitted && course.classStats != null,
                            accentColor = accent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeBreakdownInsights(
    analysis: CourseGradeAnalysis,
    gradingPolicyNote: String,
    accentColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Grade Breakdown & Insights",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        val assessedStr = formatScore(analysis.assessedWeightPercent)
        val remainingStr = formatScore(analysis.remainingWeightPercent)
        val progressText = if (analysis.pendingCategories.isNotEmpty()) {
            "$assessedStr% graded • $remainingStr% remaining (${analysis.pendingCategories.joinToString(", ")})"
        } else {
            "$assessedStr% of course weight graded"
        }
        InsightLine(label = "Weight Progress", value = progressText)

        analysis.strongestCategory?.let { strongest ->
            val earned = strongest.earnedPercent ?: return@let
            InsightLine(
                label = "Strongest Category",
                value = "${strongest.categoryName} (${String.format(Locale.US, "%.1f", earned)}%)",
                valueColor = accentColor
            )
        }

        analysis.lowestCategory?.let { lowest ->
            val earned = lowest.earnedPercent ?: return@let
            InsightLine(
                label = "Focus Area",
                value = "${lowest.categoryName} (${String.format(Locale.US, "%.1f", earned)}%)"
            )
        }

        if (gradingPolicyNote.isNotBlank()) {
            Text(
                text = "Syllabus policy: $gradingPolicyNote",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InsightLine(
    label: String,
    value: String,
    valueColor: Color? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = valueColor ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun GradeMetricMini(
    label: String,
    value: String,
    highlightColor: Color? = null
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = highlightColor ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun CategoryWeightChart(
    weights: List<GradeCategoryWeight>,
    accentColor: Color,
    trackColor: Color,
    mutedLabelColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Category Weights & Earned Performance",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        val summaryDesc = weights.joinToString(", ") { w ->
            val earnedStr = w.earnedPercent?.let { "${String.format(Locale.US, "%.1f", it)}%" } ?: "pending"
            "${w.categoryName}: ${w.weightPercent.toInt()}% weight, $earnedStr earned"
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = summaryDesc },
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            weights.forEach { weight ->
                val earnedFraction = ((weight.earnedPercent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${weight.categoryName} (${weight.weightPercent.toInt()}% weight)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = weight.earnedPercent?.let {
                                "${String.format(Locale.US, "%.1f", it)}%"
                            } ?: "Not yet graded",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (weight.earnedPercent != null) accentColor else mutedLabelColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    ) {
                        val corner = CornerRadius(size.height / 2f, size.height / 2f)
                        drawRoundRect(
                            color = trackColor,
                            size = size,
                            cornerRadius = corner
                        )
                        if (weight.earnedPercent != null && earnedFraction > 0f) {
                            drawRoundRect(
                                color = accentColor,
                                size = Size(size.width * earnedFraction, size.height),
                                cornerRadius = corner
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeTrendChart(
    gradedRows: List<GradableActivityRow>,
    classAveragePercent: Double?,
    classStatsPermitted: Boolean,
    accentColor: Color
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val secondaryLineColor = MaterialTheme.colorScheme.tertiary
    val dotRingColor = MaterialTheme.colorScheme.surface

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Graded Score Trend",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (gradedRows.isEmpty()) {
            Text(
                text = "Score trend appears once at least one activity is graded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return
        }

        val scores = gradedRows.map { row ->
            val earned = row.pointsEarned ?: 0.0
            val possible = row.pointsPossible ?: 100.0
            ((earned / possible) * 100.0).toFloat().coerceIn(0f, 100f)
        }

        val accessibilityLabel = buildString {
            append("Graded score trajectory: ")
            gradedRows.forEachIndexed { idx, row ->
                if (idx > 0) append(", ")
                append("${row.title} ${scores[idx].toInt()}%")
            }
            if (classAveragePercent != null) {
                append(". Course class average reference: ${String.format(Locale.US, "%.1f", classAveragePercent)}%")
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .padding(top = 6.dp, bottom = 4.dp)
                .semantics { contentDescription = accessibilityLabel }
        ) {
            val leftPad = 12f
            val rightPad = 12f
            val topPad = 14f
            val bottomPad = 14f
            val plotWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            val minScore = 50f
            val maxScore = 100f
            fun yFor(score: Float): Float {
                val norm = ((score - minScore) / (maxScore - minScore)).coerceIn(0f, 1f)
                return topPad + plotHeight * (1f - norm)
            }

            // Horizontal guide lines at 100%, 80%, 60%
            listOf(100f, 80f, 60f).forEach { level ->
                val y = yFor(level)
                drawLine(
                    color = gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(size.width - rightPad, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Optional class average dashed reference line ONLY when permitted
            if (classAveragePercent != null) {
                val avgY = yFor(classAveragePercent.toFloat())
                drawLine(
                    color = secondaryLineColor,
                    start = Offset(leftPad, avgY),
                    end = Offset(size.width - rightPad, avgY),
                    strokeWidth = 1.75.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                )
            }

            val points = scores.mapIndexed { index, score ->
                val x = if (scores.size == 1) {
                    leftPad + plotWidth / 2f
                } else {
                    leftPad + plotWidth * (index.toFloat() / (scores.size - 1).toFloat())
                }
                Offset(x, yFor(score))
            }

            for (i in 0 until points.lastIndex) {
                drawLine(
                    color = accentColor,
                    start = points[i],
                    end = points[i + 1],
                    strokeWidth = 3.dp.toPx()
                )
            }

            points.forEach { pt ->
                drawCircle(
                    color = accentColor,
                    radius = 5.5.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = dotRingColor,
                    radius = 4.5.dp.toPx(),
                    center = pt,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }

        // Caption labels beneath chart
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            gradedRows.forEachIndexed { idx, row ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = when {
                        gradedRows.size == 1 -> Alignment.CenterHorizontally
                        idx == 0 -> Alignment.Start
                        idx == gradedRows.lastIndex -> Alignment.End
                        else -> Alignment.CenterHorizontally
                    }
                ) {
                    Text(
                        text = "${scores[idx].toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = row.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (classAveragePercent != null) {
            Text(
                text = "Dashed line marks permitted class mean (${String.format(Locale.US, "%.1f", classAveragePercent)}%).",
                style = MaterialTheme.typography.labelSmall,
                color = secondaryLineColor
            )
        } else if (!classStatsPermitted) {
            Text(
                text = "Class mean reference line omitted (instructor-restricted).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GradableActivityItemRow(
    row: GradableActivityRow,
    colorToken: CourseColorToken,
    isDark: Boolean,
    state: NikuStateHolder,
    onClick: () -> Unit
) {
    val clickableModifier = if (row.taskId != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    val (badgeBg, badgeFg) = when (row.status) {
        GradableActivityStatus.GRADED -> colorToken.softTint(isDark) to colorToken.accessibleInk(isDark)
        GradableActivityStatus.SUBMITTED_AWAITING_GRADE ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        GradableActivityStatus.OVERDUE ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        GradableActivityStatus.NOT_SUBMITTED ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickableModifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = row.status.displayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = row.categoryName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = row.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )

            val timestamp = row.dueOrGradedAtMillis
            if (timestamp != null) {
                val prefix = if (row.status == GradableActivityStatus.GRADED) "Graded" else "Due"
                Text(
                    text = "$prefix ${DateMath.formatDateTime(timestamp, state.timeZone)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (row.status == GradableActivityStatus.OVERDUE) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (!row.feedback.isNullOrBlank()) {
                Text(
                    text = "Feedback: ${row.feedback}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val stats = if (row.classStatsPermitted) row.classStats else null
            if (stats != null) {
                Text(
                    text = "Class avg: ${String.format(Locale.US, "%.1f", stats.classAveragePercent)}%" +
                        (stats.highPercent?.let { " • High: ${it.toInt()}%" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (row.status == GradableActivityStatus.GRADED && !row.statsRestrictionNote.isNullOrBlank()) {
                Text(
                    text = row.statsRestrictionNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            val possible = row.pointsPossible
            if (row.pointsEarned != null && possible != null && possible > 0.0) {
                val pct = (row.pointsEarned / possible) * 100.0
                Text(
                    text = "${formatScore(row.pointsEarned)}/${formatScore(possible)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${String.format(Locale.US, "%.1f", pct)}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = colorToken.accessibleInk(isDark),
                    fontWeight = FontWeight.SemiBold
                )
            } else if (possible != null) {
                Text(
                    text = "—/${formatScore(possible)} pts",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (row.taskId != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open activity detail",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatScore(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}
