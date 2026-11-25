import Foundation

/// Builds ~12-16 word (~90-120 char) context-window snippets with explicit highlight character ranges.
public enum SnippetBuilder {

    public static let defaultMaxWords = 14

    /// Builds a snippet from `text` centered around the first match of `queryTokens`,
    /// returning ~12-16 words and highlight character offsets relative to `snippet.text`.
    public static func buildSnippet(
        from text: String,
        queryTokens: [String],
        maxWords: Int = SnippetBuilder.defaultMaxWords
    ) -> SearchSnippet {
        let clean = text
            .replacingOccurrences(of: "\n", with: " ")
            .replacingOccurrences(of: "\r", with: " ")
            .trimmingCharacters(in: .whitespacesAndNewlines)

        guard !clean.isEmpty else {
            return SearchSnippet(text: "")
        }

        let words = clean.split(omittingEmptySubsequences: true, whereSeparator: { $0.isWhitespace })
        guard !words.isEmpty else {
            return SearchSnippet(text: "")
        }

        guard !queryTokens.isEmpty else {
            let truncated = words.prefix(maxWords).joined(separator: " ") + (words.count > maxWords ? "…" : "")
            return SearchSnippet(text: truncated)
        }

        var firstMatchWordIdx: Int?
        for (i, rawWord) in words.enumerated() {
            let normWords = TextNormalizer.tokenize(String(rawWord))
            for nw in normWords {
                if queryTokens.contains(where: { token in
                    nw.contains(token) || TypoTolerance.tokenMatches(queryToken: token, candidateToken: nw) != .none
                }) {
                    firstMatchWordIdx = i
                    break
                }
            }
            if firstMatchWordIdx != nil { break }
        }

        let center = firstMatchWordIdx ?? 0
        let halfWindow = maxWords / 2
        var startIdx = max(0, center - halfWindow)
        let endIdx = min(words.count, startIdx + maxWords)
        if endIdx - startIdx < maxWords {
            startIdx = max(0, endIdx - maxWords)
        }

        let prefix = startIdx > 0 ? "…" : ""
        let suffix = endIdx < words.count ? "…" : ""
        let snippetText = prefix + words[startIdx..<endIdx].joined(separator: " ") + suffix

        let highlights = computeHighlightRanges(in: snippetText, queryTokens: queryTokens)
        return SearchSnippet(text: snippetText, highlights: highlights)
    }

    public static func truncateToWords(_ text: String, maxWords: Int = SnippetBuilder.defaultMaxWords) -> String {
        let words = text.split(maxSplits: maxWords + 1, omittingEmptySubsequences: true, whereSeparator: { $0.isWhitespace || $0.isNewline })
        if words.count <= maxWords {
            return text.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return words.prefix(maxWords).joined(separator: " ") + "…"
    }

    /// Computes highlight ranges directly against `snippetText` using diacritic-insensitive / case-insensitive search.
    public static func computeHighlightRanges(in snippetText: String, queryTokens: [String]) -> [HighlightRange] {
        guard !snippetText.isEmpty, !queryTokens.isEmpty else { return [] }
        var ranges: [HighlightRange] = []

        for token in queryTokens where token.count >= 2 {
            var searchStart = snippetText.startIndex
            while searchStart < snippetText.endIndex,
                  let range = snippetText.range(
                      of: token,
                      options: [.caseInsensitive, .diacriticInsensitive],
                      range: searchStart..<snippetText.endIndex
                  ) {
                let loc = snippetText.distance(from: snippetText.startIndex, to: range.lowerBound)
                let len = snippetText.distance(from: range.lowerBound, to: range.upperBound)
                if len > 0 {
                    ranges.append(HighlightRange(location: loc, length: len))
                }
                searchStart = range.upperBound
            }
        }

        return mergeOverlapping(ranges)
    }

    private static func mergeOverlapping(_ ranges: [HighlightRange]) -> [HighlightRange] {
        guard ranges.count > 1 else { return ranges }
        let sorted = ranges.sorted { lhs, rhs in
            if lhs.location != rhs.location { return lhs.location < rhs.location }
            return lhs.length > rhs.length
        }
        var merged: [HighlightRange] = [sorted[0]]
        for i in 1..<sorted.count {
            let next = sorted[i]
            let prev = merged[merged.count - 1]
            let prevEnd = prev.location + prev.length
            if next.location <= prevEnd {
                let newEnd = max(prevEnd, next.location + next.length)
                merged[merged.count - 1] = HighlightRange(location: prev.location, length: newEnd - prev.location)
            } else {
                merged.append(next)
            }
        }
        return merged
    }
}
