package com.niku.app.search

import java.text.Normalizer

/**
 * Pure-Kotlin text normalization & bidirectional course-code tokenization.
 * NFD diacritic folding -> lowercase -> punctuation normalization -> bidirectional course-code forms.
 */
object SearchNormalizer {

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val SEPARATORS_REGEX = Regex("[-_/:.,;()\\[\\]{}!?@#&+*\"'`~]+")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val COURSE_CODE_ATTACHED = Regex("^([a-z]{2,5})(\\d{3,4}[a-z]?)$")
    private val LETTERS_ONLY = Regex("^[a-z]{2,5}$")
    private val COURSE_NUMBER = Regex("^\\d{3,4}[a-z]?$")

    fun normalizeText(input: String): String {
        if (input.isBlank()) return ""
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val stripped = DIACRITICS_REGEX.replace(decomposed, "")
        val lower = stripped.lowercase()
        val spaced = SEPARATORS_REGEX.replace(lower, " ")
        return WHITESPACE_REGEX.replace(spaced, " ").trim()
    }

    /**
     * Tokenizes [input] into normalized search tokens.
     * When [expandForIndex] is true, emits both split ("cs", "4120") and joined ("cs4120") forms
     * so searching either "cs4120" or "cs 4120" / "cs-4120" matches cleanly.
     */
    fun tokenize(input: String, expandForIndex: Boolean = true): List<String> {
        val norm = normalizeText(input)
        if (norm.isEmpty()) return emptyList()
        val rawTokens = norm.split(' ').filter { it.isNotEmpty() }
        if (!expandForIndex) return rawTokens

        val out = ArrayList<String>(rawTokens.size + 4)
        var i = 0
        while (i < rawTokens.size) {
            val tok = rawTokens[i]
            out.add(tok)
            val attachedMatch = COURSE_CODE_ATTACHED.matchEntire(tok)
            if (attachedMatch != null) {
                out.add(attachedMatch.groupValues[1])
                out.add(attachedMatch.groupValues[2])
            } else if (i + 1 < rawTokens.size && LETTERS_ONLY.matches(tok) && COURSE_NUMBER.matches(rawTokens[i + 1])) {
                out.add(tok + rawTokens[i + 1])
            }
            i++
        }
        return out
    }

    /**
     * Parses raw user query tokens while normalizing joined/split course codes into canonical query terms.
     * Note: keeps adjacent course code letters + numbers compactly matched as both split tokens OR joined alias
     * depending on use; specifically returns primary query tokens where attached "cs4120" -> ["cs", "4120"]
     * if desired, OR keeps query tokens intact while also checking compact course codes.
     */
    fun queryTokens(input: String): List<String> {
        val norm = normalizeText(input)
        if (norm.isEmpty()) return emptyList()
        val raw = norm.split(' ').filter { it.isNotEmpty() }
        // If user typed "cs4120", keep "cs4120" (which matches indexed "cs4120") so typo-length rules apply cleanly,
        // AND for adjacent "cs" "4120" both tokens exist in index too!
        return raw
    }

    fun compactCourseCode(code: String): String {
        return normalizeText(code).replace(" ", "")
    }
}
