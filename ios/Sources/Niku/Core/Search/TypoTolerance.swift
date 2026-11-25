import Foundation

/// Optimal String Alignment (restricted Damerau-Levenshtein) edit distance
/// with bounded length-based thresholds:
/// - length <= 3: 0 edits (exact or >= 2-char prefix only; prevents "cs" -> "is" noise)
/// - length 4..6: max 1 edit
/// - length >= 7: max 2 edits (requires first char match or opening transposition match)
public enum TypoTolerance {

    public static func maxEdits(forWordLength length: Int) -> Int {
        if length <= 3 { return 0 }
        if length <= 6 { return 1 }
        return 2
    }

    /// Computes Optimal String Alignment distance between `source` and `target`.
    /// Returns `maxDistance + 1` early if exceeded.
    public static func editDistance(_ source: String, _ target: String, maxDistance: Int) -> Int {
        let s = Array(source)
        let t = Array(target)
        let m = s.count
        let n = t.count

        if abs(m - n) > maxDistance {
            return maxDistance + 1
        }
        if m == 0 { return n }
        if n == 0 { return m }

        var prevPrev = [Int](repeating: 0, count: n + 1)
        var prev = [Int](repeating: 0, count: n + 1)
        var curr = [Int](repeating: 0, count: n + 1)

        for j in 0...n {
            prev[j] = j
        }

        for i in 1...m {
            curr[0] = i
            var rowMin = curr[0]

            for j in 1...n {
                let cost = s[i - 1] == t[j - 1] ? 0 : 1
                curr[j] = min(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
                if i > 1 && j > 1 && s[i - 1] == t[j - 2] && s[i - 2] == t[j - 1] {
                    curr[j] = min(curr[j], prevPrev[j - 2] + cost)
                }
                rowMin = min(rowMin, curr[j])
            }

            if rowMin > maxDistance {
                return maxDistance + 1
            }

            let temp = prevPrev
            prevPrev = prev
            prev = curr
            curr = temp
        }

        return prev[n]
    }

    /// Returns true if `candidate` is within bounded typo distance of `query`.
    public static func isFuzzyMatch(query: String, candidate: String) -> Bool {
        if query == candidate { return true }
        let limit = maxEdits(forWordLength: query.count)
        guard limit > 0 else { return false }

        if limit == 2 {
            let qChars = Array(query)
            let cChars = Array(candidate)
            guard !qChars.isEmpty, !cChars.isEmpty else { return false }
            let firstMatches = qChars[0] == cChars[0]
            let openingTransposition = qChars.count >= 2 && cChars.count >= 2 && qChars[0] == cChars[1] && qChars[1] == cChars[0]
            guard firstMatches || openingTransposition else { return false }
        }

        return editDistance(query, candidate, maxDistance: limit) <= limit
    }

    /// Checks whether a candidate token matches a query token via exact, >= 2-char prefix, or bounded typo match.
    public static func tokenMatches(queryToken: String, candidateToken: String) -> MatchQuality {
        if candidateToken == queryToken {
            return .exact
        }
        if queryToken.count >= 2 && candidateToken.hasPrefix(queryToken) {
            return .prefix
        }
        if isFuzzyMatch(query: queryToken, candidate: candidateToken) {
            return .fuzzy
        }
        return .none
    }

    /// Returns true if any token in `candidateTokens` matches `queryToken`.
    public static func anyTokenMatches(queryToken: String, candidateTokens: [String]) -> Bool {
        candidateTokens.contains { tokenMatches(queryToken: queryToken, candidateToken: $0) != .none }
    }
}
