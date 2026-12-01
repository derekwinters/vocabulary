package com.derekwinters.vocabulary.words

/**
 * Finding a word in a sentence (WORD-004): an example must contain the headword, a regular
 * inflection of it, or one of its listed irregular `forms`, and the screens highlight that same
 * occurrence. A definition must not contain the headword as a whole word.
 *
 * Matching ignores case and needs a whole word: the characters either side of the match are not
 * letters (start and end of text count as boundaries).
 */
object WordForms {

    private const val VOWELS = "aeiou"

    /**
     * The headword and its regular inflections, lower case: -s, -es, -ed, -ing, -er, -est and
     * their usual spelling changes (a final silent e dropped, a final consonant + y becoming i,
     * -ie becoming -ying, a final consonant doubled). The set is deliberately generous: it is used
     * to find the word, never to generate text.
     */
    fun regularInflections(headword: String): Set<String> {
        val w = headword.trim().lowercase()
        if (w.isEmpty()) return emptySet()
        val out = linkedSetOf(w)
        for (suffix in listOf("s", "es", "ed", "ing", "er", "est")) out += w + suffix
        val last = w.last()
        if (last == 'e') {
            val stem = w.dropLast(1)
            out += w + "d"
            out += w + "r"
            out += w + "st"
            out += stem + "ing"
            if (w.endsWith("ie")) out += w.dropLast(2) + "ying"
        }
        if (last == 'y' && w.length >= 2 && w[w.length - 2] !in VOWELS) {
            val stem = w.dropLast(1)
            for (suffix in listOf("ies", "ied", "ier", "iest")) out += stem + suffix
        }
        if (last.isLetter() && last !in VOWELS && last !in "wxy") {
            val doubled = w + last
            for (suffix in listOf("ed", "ing", "er", "est")) out += doubled + suffix
        }
        return out
    }

    /**
     * The first whole-word occurrence in [text] of [headword], one of its regular inflections, or
     * one of [forms], as a character range of [text]; the longest match wins at the same start.
     * Null when there is none.
     */
    fun findOccurrence(text: String, headword: String, forms: List<String> = emptyList()): IntRange? {
        val candidates = (regularInflections(headword) + forms.map { it.trim().lowercase() })
            .filter { it.isNotEmpty() }
            .sortedByDescending { it.length }
        for (start in text.indices) {
            if (start > 0 && text[start - 1].isLetter()) continue
            for (candidate in candidates) {
                val end = start + candidate.length
                if (end > text.length) continue
                if (!text.regionMatches(start, candidate, 0, candidate.length, ignoreCase = true)) continue
                if (end < text.length && text[end].isLetter()) continue
                return start until end
            }
        }
        return null
    }

    /** Whether [text] contains [phrase] as a whole word or phrase, ignoring case (WORD-004). */
    fun containsWholeWord(text: String, phrase: String): Boolean {
        val p = phrase.trim()
        if (p.isEmpty()) return false
        var from = 0
        while (true) {
            val at = text.indexOf(p, from, ignoreCase = true)
            if (at < 0) return false
            val end = at + p.length
            val before = at == 0 || !text[at - 1].isLetter()
            val after = end == text.length || !text[end].isLetter()
            if (before && after) return true
            from = at + 1
        }
    }
}
