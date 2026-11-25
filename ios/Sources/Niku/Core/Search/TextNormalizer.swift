import Foundation

/// Pure-Foundation text normalizer for search indexing and query matching.
/// Performs NFD diacritic folding -> lowercase -> separator/punctuation normalization -> bidirectional course-code tokenization.
public enum TextNormalizer {

    /// Normalizes text for search: NFD decomposition, strip combining marks, lowercase, normalize separators, collapse whitespace.
    public static func normalize(_ text: String) -> String {
        let decomposed = text.decomposedStringWithCanonicalMapping
        let stripped = decomposed.unicodeScalars.filter {
            !CharacterSet.nonBaseCharacters.contains($0)
        }
        let withoutDiacritics = String(String.UnicodeScalarView(stripped))
        let lowered = withoutDiacritics.lowercased()

        var result = ""
        result.reserveCapacity(lowered.count)
        for char in lowered {
            if char.isLetter || char.isNumber {
                result.append(char)
            } else {
                result.append(" ")
            }
        }

        return collapseWhitespace(result)
    }

    /// Tokenizes normalized text into individual words.
    public static func tokenize(_ text: String) -> [String] {
        let normalized = normalize(text)
        guard !normalized.isEmpty else { return [] }
        return normalized.split(separator: " ").map(String.init).filter { !$0.isEmpty }
    }

    /// Produces bidirectional course-code expanded tokens for indexing & querying:
    /// e.g. `["cs", "4120"]` -> includes `"cs"`, `"4120"`, `"cs4120"`
    /// e.g. `["cs4120"]` -> includes `"cs4120"`, `"cs"`, `"4120"`
    public static func expandCourseCodeTokens(_ tokens: [String]) -> [String] {
        var expanded: [String] = []
        var seen = Set<String>()

        func appendUnique(_ token: String) {
            if !token.isEmpty && seen.insert(token).inserted {
                expanded.append(token)
            }
        }

        for (idx, token) in tokens.enumerated() {
            appendUnique(token)

            if let splitIndex = findLetterDigitBoundary(token) {
                let prefix = String(token[token.startIndex..<splitIndex])
                let suffix = String(token[splitIndex...])
                if prefix.allSatisfy(\.isLetter) && suffix.allSatisfy(\.isNumber) && prefix.count >= 2 && suffix.count >= 3 {
                    appendUnique(prefix)
                    appendUnique(suffix)
                }
            }

            if idx + 1 < tokens.count {
                let next = tokens[idx + 1]
                if token.allSatisfy(\.isLetter) && next.allSatisfy(\.isNumber) && token.count >= 2 && next.count >= 3 {
                    appendUnique("\(token)\(next)")
                }
            }
        }

        return expanded
    }

    /// Expands a single token bidirectionally (`"cs4120"` -> `["cs4120", "cs 4120"]`).
    public static func expandCourseCode(_ token: String) -> [String] {
        var results = [token]
        if let splitIndex = findLetterDigitBoundary(token) {
            let prefix = String(token[token.startIndex..<splitIndex])
            let suffix = String(token[splitIndex...])
            let spaced = "\(prefix) \(suffix)"
            if spaced != token {
                results.append(spaced)
            }
        }
        let joined = token.replacingOccurrences(of: " ", with: "")
        if joined != token && !results.contains(joined) {
            results.append(joined)
        }
        return results
    }

    private static func findLetterDigitBoundary(_ text: String) -> String.Index? {
        var index = text.startIndex
        while index < text.endIndex {
            let char = text[index]
            let nextIndex = text.index(after: index)
            if char.isLetter && nextIndex < text.endIndex && text[nextIndex].isNumber {
                return nextIndex
            }
            index = nextIndex
        }
        return nil
    }

    private static func collapseWhitespace(_ text: String) -> String {
        var result = ""
        result.reserveCapacity(text.count)
        var lastWasSpace = true

        for char in text {
            if char == " " {
                if !lastWasSpace {
                    result.append(" ")
                    lastWasSpace = true
                }
            } else {
                result.append(char)
                lastWasSpace = false
            }
        }
        if result.last == " " {
            result.removeLast()
        }
        return result
    }
}
