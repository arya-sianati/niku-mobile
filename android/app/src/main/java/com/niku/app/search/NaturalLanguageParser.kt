package com.niku.app.search

import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import java.util.Calendar
import java.util.TimeZone

enum class DeadlineIntent(val label: String) {
    OVERDUE("Overdue"),
    TODAY("Due Today"),
    TOMORROW("Due Tomorrow"),
    THIS_WEEK("Due This Week"),
    NEXT_WEEK("Due Next Week"),
    UPCOMING("Upcoming (7d)")
}

enum class StatusIntent(val label: String) {
    UNFINISHED("Unfinished"),
    COMPLETED("Completed"),
    UNREAD("Unread")
}

data class ParsedNaturalLanguageQuery(
    val rawQuery: String,
    val remainingNormalizedQuery: String,
    val remainingTokens: List<String>,
    val deadlineIntent: DeadlineIntent? = null,
    val statusIntent: StatusIntent? = null,
    val hasExplicitDiscussionKeyword: Boolean = false
) {
    val activeLabels: List<String>
        get() = buildList {
            deadlineIntent?.let { add(it.label) }
            statusIntent?.let { add(it.label) }
        }
}

/**
 * Deterministic local-timezone Natural Language query parser.
 * Strips recognized temporal/status modifier phrases from mandatory full-text terms
 * while preserving everything else (e.g., "unfinished cs 4120 assignments due this week" ->
 * StatusIntent.UNFINISHED, DeadlineIntent.THIS_WEEK, remainingTokens=["cs","4120","assignments"]).
 */
object NaturalLanguageParser {

    private val DISCUSSION_KEYWORDS = setOf(
        "discussion", "discussions", "thread", "threads", "reply", "replies"
    )

    private val FILLER_TOKENS = setOf(
        "due", "for", "the", "my", "in", "on", "of", "all", "show"
    )

    fun parse(rawQuery: String): ParsedNaturalLanguageQuery {
        val norm = SearchNormalizer.normalizeText(rawQuery)
        if (norm.isEmpty()) {
            return ParsedNaturalLanguageQuery(
                rawQuery = rawQuery,
                remainingNormalizedQuery = "",
                remainingTokens = emptyList()
            )
        }

        val tokens = norm.split(' ').filter { it.isNotEmpty() }
        val consumed = BooleanArray(tokens.size)
        var deadlineIntent: DeadlineIntent? = null
        var statusIntent: StatusIntent? = null
        var hasDiscussionKeyword = false

        var i = 0
        while (i < tokens.size) {
            val t0 = tokens[i]
            val t1 = tokens.getOrNull(i + 1)
            val t2 = tokens.getOrNull(i + 2)

            if (t0 in DISCUSSION_KEYWORDS) {
                hasDiscussionKeyword = true
            }

            // 3-word phrases
            if (deadlineIntent == null && t0 == "due" && t1 == "this" && t2 == "week") {
                deadlineIntent = DeadlineIntent.THIS_WEEK
                consumed[i] = true; consumed[i + 1] = true; consumed[i + 2] = true
                i += 3; continue
            }
            if (deadlineIntent == null && t0 == "due" && t1 == "next" && t2 == "week") {
                deadlineIntent = DeadlineIntent.NEXT_WEEK
                consumed[i] = true; consumed[i + 1] = true; consumed[i + 2] = true
                i += 3; continue
            }

            // 2-word phrases
            if (deadlineIntent == null && t0 == "due" && t1 == "today") {
                deadlineIntent = DeadlineIntent.TODAY
                consumed[i] = true; consumed[i + 1] = true
                i += 2; continue
            }
            if (deadlineIntent == null && t0 == "due" && t1 == "tomorrow") {
                deadlineIntent = DeadlineIntent.TOMORROW
                consumed[i] = true; consumed[i + 1] = true
                i += 2; continue
            }
            if (deadlineIntent == null && t0 == "this" && t1 == "week") {
                deadlineIntent = DeadlineIntent.THIS_WEEK
                consumed[i] = true; consumed[i + 1] = true
                i += 2; continue
            }
            if (deadlineIntent == null && t0 == "next" && t1 == "week") {
                deadlineIntent = DeadlineIntent.NEXT_WEEK
                consumed[i] = true; consumed[i + 1] = true
                i += 2; continue
            }
            if (deadlineIntent == null && ((t0 == "past" && t1 == "due") || (t0 == "due" && t1 == "soon"))) {
                deadlineIntent = if (t0 == "past") DeadlineIntent.OVERDUE else DeadlineIntent.UPCOMING
                consumed[i] = true; consumed[i + 1] = true
                i += 2; continue
            }
            if (statusIntent == null && t0 == "not" && t1 == "done") {
                statusIntent = StatusIntent.UNFINISHED
                consumed[i] = true; consumed[i + 1] = true
                i += 2; continue
            }

            // 1-word deadline modifiers
            val singleDeadline = when (t0) {
                "overdue", "late", "missed" -> DeadlineIntent.OVERDUE
                "today" -> DeadlineIntent.TODAY
                "tomorrow" -> DeadlineIntent.TOMORROW
                "upcoming" -> DeadlineIntent.UPCOMING
                else -> null
            }
            if (singleDeadline != null && deadlineIntent == null) {
                deadlineIntent = singleDeadline
                consumed[i] = true
                i++; continue
            }

            // 1-word status modifiers
            val singleStatus = when (t0) {
                "unfinished", "incomplete", "pending", "todo" -> StatusIntent.UNFINISHED
                "completed", "done", "finished", "submitted", "graded" -> StatusIntent.COMPLETED
                "unread" -> StatusIntent.UNREAD
                else -> null
            }
            if (singleStatus != null && statusIntent == null) {
                statusIntent = singleStatus
                consumed[i] = true
                i++; continue
            }

            i++
        }

        // Remove connecting filler prepositions ONLY when at least one NL modifier matched
        val hasAnyNl = deadlineIntent != null || statusIntent != null
        val remaining = buildList {
            for (idx in tokens.indices) {
                if (consumed[idx]) continue
                val tok = tokens[idx]
                if (hasAnyNl && tok in FILLER_TOKENS) continue
                add(tok)
            }
        }

        return ParsedNaturalLanguageQuery(
            rawQuery = rawQuery,
            remainingNormalizedQuery = remaining.joinToString(" "),
            remainingTokens = remaining,
            deadlineIntent = deadlineIntent,
            statusIntent = statusIntent,
            hasExplicitDiscussionKeyword = hasDiscussionKeyword
        )
    }

    /**
     * Evaluates whether [dueAtMillis] matches [intent] given [referenceMillis] in [timeZone].
     * Pure-JVM Calendar/DayKey math with exact local-timezone boundary handling.
     */
    fun matchesDeadline(
        intent: DeadlineIntent,
        dueAtMillis: Long?,
        isCompleted: Boolean?,
        referenceMillis: Long,
        timeZone: TimeZone
    ): Boolean {
        if (dueAtMillis == null) return false
        val today = DateMath.dayKeyFor(referenceMillis, timeZone)
        val dueDay = DateMath.dayKeyFor(dueAtMillis, timeZone)
        return when (intent) {
            DeadlineIntent.OVERDUE -> {
                dueAtMillis < referenceMillis && (isCompleted != true)
            }
            DeadlineIntent.TODAY -> {
                dueDay == today
            }
            DeadlineIntent.TOMORROW -> {
                dueDay == DateMath.addDays(today, 1, timeZone)
            }
            DeadlineIntent.THIS_WEEK -> {
                // Start of today through end of local calendar week (Saturday in Sunday-first week)
                val weekStart = DateMath.weekStartSunday(today, timeZone)
                val weekEnd = DateMath.addDays(weekStart, 6, timeZone)
                dueDay >= today && dueDay <= weekEnd
            }
            DeadlineIntent.NEXT_WEEK -> {
                val thisWeekStart = DateMath.weekStartSunday(today, timeZone)
                val nextWeekStart = DateMath.addDays(thisWeekStart, 7, timeZone)
                val nextWeekEnd = DateMath.addDays(thisWeekStart, 13, timeZone)
                dueDay >= nextWeekStart && dueDay <= nextWeekEnd
            }
            DeadlineIntent.UPCOMING -> {
                val plus7 = DateMath.addDays(today, 7, timeZone)
                dueDay >= today && dueDay <= plus7 && (isCompleted != true)
            }
        }
    }

    fun currentLocalCalendar(referenceMillis: Long, timeZone: TimeZone): Calendar {
        return Calendar.getInstance(timeZone).apply { timeInMillis = referenceMillis }
    }
}
