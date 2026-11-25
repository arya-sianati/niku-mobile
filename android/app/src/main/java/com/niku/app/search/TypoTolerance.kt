package com.niku.app.search

import kotlin.math.abs
import kotlin.math.min

sealed class TokenMatchResult(val rankStrength: Int) {
    data object Exact : TokenMatchResult(100)
    data object Prefix : TokenMatchResult(80)
    data class Typo(val edits: Int) : TokenMatchResult(if (edits == 1) 60 else 45)
    data object None : TokenMatchResult(0)

    val isMatch: Boolean get() = this != None
}

/**
 * Bounded typo tolerance using Optimal String Alignment (restricted Damerau-Levenshtein).
 * Rules:
 * - len <= 3: 0 edits (exact or >=2-char prefix only)
 * - len 4..6: max 1 edit
 * - len >= 7: max 2 edits (requires first char match or opening adjacent transposition)
 */
object TypoTolerance {

    fun maxEditsForLength(length: Int): Int = when {
        length <= 3 -> 0
        length <= 6 -> 1
        else -> 2
    }

    fun matchToken(queryToken: String, candidateToken: String): TokenMatchResult {
        if (queryToken.isEmpty() || candidateToken.isEmpty()) return TokenMatchResult.None
        if (queryToken == candidateToken) return TokenMatchResult.Exact
        if (queryToken.length >= 2 && candidateToken.startsWith(queryToken)) {
            return TokenMatchResult.Prefix
        }
        val maxEdits = maxEditsForLength(queryToken.length)
        if (maxEdits == 0) return TokenMatchResult.None
        if (abs(queryToken.length - candidateToken.length) > maxEdits) return TokenMatchResult.None

        if (queryToken.length >= 7) {
            val firstMatches = queryToken[0] == candidateToken[0]
            val openingTransposition = queryToken.length >= 2 && candidateToken.length >= 2 &&
                queryToken[0] == candidateToken[1] && queryToken[1] == candidateToken[0]
            if (!firstMatches && !openingTransposition) {
                return TokenMatchResult.None
            }
        }

        val dist = osaDistance(queryToken, candidateToken, maxEdits)
        return if (dist <= maxEdits) TokenMatchResult.Typo(dist) else TokenMatchResult.None
    }

    fun bestMatchAgainstTokens(queryToken: String, candidateTokens: Collection<String>): TokenMatchResult {
        var best: TokenMatchResult = TokenMatchResult.None
        for (candidate in candidateTokens) {
            val res = matchToken(queryToken, candidate)
            if (res.rankStrength > best.rankStrength) {
                best = res
                if (best == TokenMatchResult.Exact) break
            }
        }
        return best
    }

    /**
     * Optimal String Alignment (restricted Damerau-Levenshtein) distance with early exit above [maxAllowed].
     */
    fun osaDistance(a: String, b: String, maxAllowed: Int = Int.MAX_VALUE / 2): Int {
        val m = a.length
        val n = b.length
        if (abs(m - n) > maxAllowed) return maxAllowed + 1
        if (m == 0) return n
        if (n == 0) return m

        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j

        for (i in 1..m) {
            var rowMin = Int.MAX_VALUE
            val ca = a[i - 1]
            for (j in 1..n) {
                val cb = b[j - 1]
                val cost = if (ca == cb) 0 else 1
                var d = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb) {
                    d = min(d, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = d
                if (d < rowMin) rowMin = d
            }
            if (rowMin > maxAllowed && i < m - maxAllowed) {
                // Early row pruning only safe when remaining suffix diff cannot drop below rowMin - remaining
                val maxRemainingDecrease = m - i
                if (rowMin - maxRemainingDecrease > maxAllowed) {
                    return maxAllowed + 1
                }
            }
        }
        return dp[m][n]
    }
}
