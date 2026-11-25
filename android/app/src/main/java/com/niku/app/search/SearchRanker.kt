package com.niku.app.search

import kotlin.math.abs
import kotlin.math.min

/**
 * Pure-Kotlin snippet builder, 6-tier scoring, discussion down-ranking/lifting,
 * and deterministic tie-breaker comparator.
 */
object SearchRanker {

    const val DISCUSSION_PENALTY_UNDER_ALL = 35.0
    private const val SNIPPET_TARGET_CHARS = 112
    private const val SNIPPET_MIN_WORD_WINDOW = 14

    /**
     * Extracts a ~12–16 word (~90–120 char) context snippet centered on the earliest best match,
     * with character highlight ranges relative to the returned snippet string.
     */
    fun buildSnippet(
        sourceText: String,
        queryTokens: List<String>,
        normalizedQuery: String
    ): SearchSnippet {
        val clean = sourceText.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return SearchSnippet("")

        val lower = clean.lowercase()
        var bestAnchor = -1
        if (normalizedQuery.length >= 2) {
            bestAnchor = lower.indexOf(normalizedQuery)
        }
        if (bestAnchor < 0 && queryTokens.isNotEmpty()) {
            for (tok in queryTokens) {
                val idx = lower.indexOf(tok)
                if (idx >= 0 && (bestAnchor < 0 || idx < bestAnchor)) {
                    bestAnchor = idx
                }
            }
        }
        if (bestAnchor < 0) bestAnchor = 0

        val windowStartRaw = (bestAnchor - 36).coerceAtLeast(0)
        val windowStart = if (windowStartRaw == 0) 0 else {
            val nextSpace = clean.indexOf(' ', windowStartRaw)
            if (nextSpace in 0 until bestAnchor) nextSpace + 1 else windowStartRaw
        }
        val maxEnd = (windowStart + SNIPPET_TARGET_CHARS).coerceAtMost(clean.length)
        val windowEnd = if (maxEnd == clean.length) {
            clean.length
        } else {
            val prevSpace = clean.lastIndexOf(' ', maxEnd)
            if (prevSpace > windowStart + 40) prevSpace else maxEnd
        }

        val prefix = if (windowStart > 0) "…" else ""
        val suffix = if (windowEnd < clean.length) "…" else ""
        val snippetBody = clean.substring(windowStart, windowEnd).trim()
        val finalSnippet = "$prefix$snippetBody$suffix"

        val ranges = computeHighlightRanges(finalSnippet, queryTokens, normalizedQuery)
        return SearchSnippet(finalSnippet, ranges)
    }

    fun computeHighlightRanges(
        displayText: String,
        queryTokens: List<String>,
        normalizedQuery: String
    ): List<IntRange> {
        if (displayText.isEmpty() || (queryTokens.isEmpty() && normalizedQuery.isBlank())) {
            return emptyList()
        }
        val lower = displayText.lowercase()
        val ranges = mutableListOf<IntRange>()

        if (normalizedQuery.length >= 2 && normalizedQuery.contains(' ')) {
            var idx = 0
            while (idx < lower.length) {
                val found = lower.indexOf(normalizedQuery, idx)
                if (found < 0) break
                ranges.add(found until (found + normalizedQuery.length))
                idx = found + normalizedQuery.length
            }
        }

        val wordRegex = Regex("[\\p{L}\\p{N}]+")
        for (match in wordRegex.findAll(displayText)) {
            val normWord = SearchNormalizer.normalizeText(match.value)
            if (queryTokens.any { qt -> TypoTolerance.matchToken(qt, normWord).isMatch }) {
                ranges.add(match.range)
            }
        }

        if (ranges.isEmpty()) return emptyList()
        val sorted = ranges.sortedBy { it.first }
        val merged = mutableListOf<IntRange>()
        var cur = sorted.first()
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if (next.first <= cur.last + 1) {
                cur = cur.first..maxOf(cur.last, next.last)
            } else {
                merged.add(cur)
                cur = next
            }
        }
        merged.add(cur)
        return merged
    }

    /**
     * Scores a candidate entity across the 6-tier hierarchy:
     * Tier 1 (1200): Exact course code / exact title
     * Tier 2 (900): Title prefix / contiguous phrase
     * Tier 3 (700): Multi-token title match
     * Tier 4 (520): Bounded typo title match
     * Tier 5 (360): Subtitle / metadata / course context
     * Tier 6 (180 + capped PDF/body occurrence boost up to +90): Body / PDF full-text
     *
     * Discussion Penalty: -35 under SearchCategory.ALL unless query explicitly asks for discussion/thread/reply
     * or user selected SearchCategory.DISCUSSIONS.
     */
    fun scoreCandidate(
        entityKind: SearchEntityKind,
        title: String,
        subtitle: String,
        courseCode: String?,
        metadataText: String,
        bodyText: String,
        pdfSummary: PdfSearchMatchSummary?,
        parsedQuery: ParsedNaturalLanguageQuery,
        selectedCategory: SearchCategory,
        isCurrentTerm: Boolean,
        referenceMillis: Long,
        dueAtMillis: Long?
    ): Double? {
        val qTokens = parsedQuery.remainingTokens
        val qPhrase = parsedQuery.remainingNormalizedQuery

        val normTitle = SearchNormalizer.normalizeText(title)
        val normCourse = courseCode?.let { SearchNormalizer.normalizeText(it) } ?: ""
        val compactCourse = courseCode?.let { SearchNormalizer.compactCourseCode(it) } ?: ""
        val compactQuery = qPhrase.replace(" ", "")

        val titleTokens = SearchNormalizer.tokenize(title, expandForIndex = true)
        val subtitleTokens = SearchNormalizer.tokenize(subtitle, expandForIndex = true)
        val courseTokens = if (courseCode != null) SearchNormalizer.tokenize(courseCode, expandForIndex = true) else emptyList()
        val metaTokens = SearchNormalizer.tokenize(metadataText, expandForIndex = true)
        val bodyTokens = SearchNormalizer.tokenize(bodyText, expandForIndex = true)

        var score = 0.0

        if (qTokens.isEmpty()) {
            // Pure NL query or filter-only browse query: base score + urgency / recency boost
            score = 200.0
            if (isCurrentTerm) score += 25.0
            if (dueAtMillis != null) {
                val hoursDelta = abs(dueAtMillis - referenceMillis) / 3_600_000.0
                score += (100.0 - min(99.0, hoursDelta * 0.4))
            }
        } else {
            val allFieldTokens = HashSet<String>(
                titleTokens.size + subtitleTokens.size + courseTokens.size + metaTokens.size + bodyTokens.size
            ).apply {
                addAll(titleTokens)
                addAll(subtitleTokens)
                addAll(courseTokens)
                addAll(metaTokens)
                addAll(bodyTokens)
            }

            val allTokensMatchedInFields = qTokens.all { qt ->
                TypoTolerance.bestMatchAgainstTokens(qt, allFieldTokens).isMatch
            }
            val matchedByPdf = pdfSummary != null && pdfSummary.totalOccurrences > 0
            if (!allTokensMatchedInFields && !matchedByPdf) {
                return null
            }

            // Evaluate best match tier
            val exactCourseHit = compactCourse.isNotEmpty() && compactQuery.isNotEmpty() &&
                (compactCourse == compactQuery || normCourse == qPhrase) &&
                entityKind == SearchEntityKind.COURSE
            val exactTitleHit = normTitle == qPhrase && qPhrase.isNotEmpty()

            val titleMatches = qTokens.map { qt -> TypoTolerance.bestMatchAgainstTokens(qt, titleTokens) }
            val allInTitleExactOrPrefix = titleMatches.all { it == TokenMatchResult.Exact || it == TokenMatchResult.Prefix }
            val allInTitleAny = titleMatches.all { it.isMatch }
            val anyTypoInTitle = titleMatches.any { it is TokenMatchResult.Typo }

            val subAndCourseTokens = subtitleTokens + courseTokens + metaTokens
            val allInMeta = qTokens.all { qt ->
                TypoTolerance.bestMatchAgainstTokens(qt, titleTokens + subAndCourseTokens).isMatch
            }

            score = when {
                exactCourseHit || exactTitleHit -> 1200.0
                qPhrase.isNotEmpty() && (normTitle.startsWith(qPhrase) || normTitle.contains(qPhrase)) -> 920.0
                allInTitleExactOrPrefix && qTokens.size >= 1 -> 740.0
                allInTitleAny && anyTypoInTitle -> {
                    val totalEdits = titleMatches.sumOf { (it as? TokenMatchResult.Typo)?.edits ?: 0 }
                    540.0 - (totalEdits * 20.0)
                }
                allInTitleAny -> 700.0
                allInMeta -> 380.0 + if (compactCourse.isNotEmpty() && qTokens.any { TypoTolerance.matchToken(it, compactCourse).isMatch || it in courseTokens }) 40.0 else 0.0
                else -> {
                    val base = 180.0
                    val occBoost = if (pdfSummary != null) {
                        min(90.0, pdfSummary.totalOccurrences * 12.0)
                    } else {
                        val bodyPhraseHit = if (qPhrase.length >= 3 && SearchNormalizer.normalizeText(bodyText).contains(qPhrase)) 35.0 else 0.0
                        bodyPhraseHit
                    }
                    base + occBoost
                }
            }

            // Extra boost for exact course code match on course items
            if (entityKind == SearchEntityKind.COURSE && compactCourse.isNotEmpty() && compactQuery == compactCourse) {
                score += 120.0
            }
            // Extra boost for PDFs that match in both title and body
            if (pdfSummary != null && allInTitleAny) {
                score += min(60.0, pdfSummary.totalOccurrences * 8.0)
            }
        }

        // Current term subtle relevance boost
        if (isCurrentTerm) score += 10.0

        // Discussion -35 penalty under ALL unless user explicitly asks about discussion/thread/reply
        val isDiscussionPostOrThread = entityKind == SearchEntityKind.DISCUSSION_THREAD ||
            entityKind == SearchEntityKind.DISCUSSION_POST
        if (isDiscussionPostOrThread &&
            selectedCategory == SearchCategory.ALL &&
            !parsedQuery.hasExplicitDiscussionKeyword
        ) {
            score -= DISCUSSION_PENALTY_UNDER_ALL
        }

        return score
    }

    fun compareResults(referenceMillis: Long): Comparator<SearchResult> {
        return Comparator { a, b ->
            // 1. Higher relevance score first
            val scoreCmp = b.score.compareTo(a.score)
            if (scoreCmp != 0) return@Comparator scoreCmp

            // 2. Current term before Archived
            val termCmp = b.isCurrentTerm.compareTo(a.isCurrentTerm)
            if (termCmp != 0) return@Comparator termCmp

            // 3. Urgency (upcoming/overdue due dates first, closer to now)
            val aDue = a.dueAtMillis
            val bDue = b.dueAtMillis
            if (aDue != null && bDue != null) {
                val urgencyCmp = abs(aDue - referenceMillis).compareTo(abs(bDue - referenceMillis))
                if (urgencyCmp != 0) return@Comparator urgencyCmp
            } else if (aDue != null) {
                return@Comparator -1
            } else if (bDue != null) {
                return@Comparator 1
            }

            // 4. Recency (newer activity timestamp first)
            val recCmp = (b.activityTimestampMillis ?: 0L).compareTo(a.activityTimestampMillis ?: 0L)
            if (recCmp != 0) return@Comparator recCmp

            // 5. Canonical entity type priority
            val typeCmp = a.entityKind.typePriority.compareTo(b.entityKind.typePriority)
            if (typeCmp != 0) return@Comparator typeCmp

            // 6. Lexicographical title, then canonicalId
            val titleCmp = a.title.compareTo(b.title, ignoreCase = true)
            if (titleCmp != 0) return@Comparator titleCmp
            a.canonicalId.compareTo(b.canonicalId)
        }
    }
}
