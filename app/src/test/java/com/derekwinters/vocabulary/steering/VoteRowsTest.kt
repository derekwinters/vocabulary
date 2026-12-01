package com.derekwinters.vocabulary.steering

import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.words.TagGroup
import com.derekwinters.vocabulary.words.TagInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** Requirement IDs refer to docs/spec/steering.md (TAG-). The vote row's pure rules. */
class VoteRowsTest {

    private val tags = listOf(
        TagInfo("work", "Work", TagGroup.TOPIC),
        TagInfo("formal", "Formal", TagGroup.REGISTER),
        TagInfo("everyday", "Everyday", TagGroup.TOPIC),
        TagInfo("casual", "Casual", TagGroup.REGISTER),
        TagInfo("school", "School & learning", TagGroup.TOPIC),
    )

    private fun vote(up: Boolean, notRelevant: List<String> = emptyList()) = VoteEntity(
        wordId = "acceptable",
        word = "acceptable",
        pos = "adjective",
        wordLevel = 3,
        definition = "worthy of acceptance",
        up = up,
        notRelevantTags = notRelevant,
        firstCastAt = Instant.EPOCH,
        lastChangedAt = Instant.EPOCH,
        source = VoteSource.TODAY,
    )

    // TAG-002: the word's tags only, topic tags first, then register tags, each by label.
    @Test
    fun sheetShowsTheWordsTagsTopicsFirstEachByLabel() {
        val sheet = VoteRows.sheetTags(listOf("work", "formal", "everyday", "gone"), tags)
        assertEquals(listOf("everyday", "work", "formal"), sheet.map { it.id })
    }

    // TAG-001: tapping the selected thumb clears the vote; tapping the other one replaces it.
    @Test
    fun tappingTheSelectedThumbClearsAndTheOtherReplaces() {
        assertEquals(VoteChoice.UP, VoteRows.tap(null, VoteChoice.UP))
        assertEquals(VoteChoice.DOWN, VoteRows.tap(null, VoteChoice.DOWN))
        assertNull(VoteRows.tap(VoteChoice.UP, VoteChoice.UP))
        assertNull(VoteRows.tap(VoteChoice.DOWN, VoteChoice.DOWN))
        assertEquals(VoteChoice.DOWN, VoteRows.tap(VoteChoice.UP, VoteChoice.DOWN))
        assertEquals(VoteChoice.UP, VoteRows.tap(VoteChoice.DOWN, VoteChoice.UP))
    }

    // TAG-001, TAG-002: the row's state from the current vote; a down vote's tags read "work,
    // formal": in the sheet's order, in lower case; a tag the list no longer has is not named.
    @Test
    fun rowStateNamesTheNotRelevantTagsInSheetOrder() {
        val wordTags = listOf("work", "everyday", "formal")
        val none = VoteRows.ui(null, wordTags, tags)
        assertNull(none.choice)
        assertEquals(listOf("everyday", "work", "formal"), none.sheetTags.map { it.id })

        val up = VoteRows.ui(vote(up = true), wordTags, tags)
        assertEquals(VoteChoice.UP, up.choice)
        assertEquals(emptyList<String>(), up.notRelevantLabels)

        val down = VoteRows.ui(vote(up = false, notRelevant = listOf("formal", "gone", "work")), wordTags, tags)
        assertEquals(VoteChoice.DOWN, down.choice)
        assertEquals(listOf("formal", "gone", "work"), down.notRelevantTags)
        assertEquals(listOf("work", "formal"), down.notRelevantLabels)
    }

    // TAG-002, TAG-006: Done saves the tapped tags in sheet order, and keeps the vote's tags that
    // the sheet did not show.
    @Test
    fun doneKeepsTagsTheSheetDidNotShow() {
        val sheet = VoteRows.sheetTags(listOf("work", "everyday", "formal"), tags)
        assertEquals(
            listOf("everyday", "formal", "gone"),
            VoteRows.downTags(chosen = setOf("formal", "everyday"), sheetTags = sheet, previous = listOf("work", "gone")),
        )
        assertEquals(emptyList<String>(), VoteRows.downTags(emptySet(), sheet, emptyList()))
    }
}
