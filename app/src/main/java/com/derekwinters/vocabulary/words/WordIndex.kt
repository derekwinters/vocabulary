package com.derekwinters.vocabulary.words

/**
 * The current word list, indexed for WORD-011: a user record whose word id is missing from the
 * list is matched by `word` + `pos` (case-insensitive), then by `word` alone when exactly one word
 * has that text. A match is used as that word from then on; a record with no match stays in
 * history from its snapshot but is never chosen again and never asked in review.
 *
 * Matching happens on read; the stored record is never rewritten (WORD-010 invariant).
 */
class WordIndex(val words: List<Word>) {
    private val byId: Map<String, Word> = words.associateBy { it.id }
    private val byTextAndPos: Map<String, Word> = words.associateBy { key(it.word, it.pos) }
    private val byText: Map<String, List<Word>> = words.groupBy { it.word.lowercase() }

    val size: Int get() = words.size

    fun byId(id: String): Word? = byId[id]

    /** WORD-011: the current word a record refers to, or null when it matches none. */
    fun resolve(id: String, word: String, pos: String): Word? =
        byId[id] ?: byTextAndPos[key(word, pos)] ?: byText[word.lowercase()]?.singleOrNull()

    fun resolve(snapshot: WordSnapshot): Word? = resolve(snapshot.id, snapshot.word, snapshot.pos)

    private fun key(word: String, pos: String): String = word.lowercase() + "\u0000" + pos.lowercase()

    companion object {
        val EMPTY = WordIndex(emptyList())
    }
}
