package com.derekwinters.vocabulary.backup

import com.derekwinters.vocabulary.words.WordFixtures
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

/**
 * The backup file's serializer and validator, pure Kotlin, against the fixture
 * `src/test/resources/backup/backup-v2.json` (and, for BACKUP-012, the same file marked
 * `formatVersion` 1). Requirement IDs refer to docs/spec/backup.md.
 */
class BackupCodecTest {

    private val fixture: String by lazy {
        checkNotNull(javaClass.getResource("/backup/backup-v2.json")) { "backup-v2.json not on the test classpath" }
            .readText(Charsets.UTF_8)
    }

    private fun root(): JsonObject = Json.parseToJsonElement(fixture).jsonObject

    private fun valid(text: String): BackupFile {
        val decode = BackupCodec.decode(text)
        assertTrue("expected a valid file, got $decode", decode is BackupDecode.Valid)
        return (decode as BackupDecode.Valid).file
    }

    private fun assertInvalid(text: String) {
        val decode = BackupCodec.decode(text)
        assertTrue("expected an invalid file, got $decode", decode is BackupDecode.Invalid)
        assertEquals(BackupCodec.INVALID_MESSAGE, BackupCodec.message(decode))
    }

    // --- JSON editing helpers -------------------------------------------------------------------

    private fun JsonObject.withField(key: String, value: JsonElement): JsonObject = JsonObject(this + (key to value))

    private fun JsonObject.withoutField(key: String): JsonObject = JsonObject(this - key)

    private fun JsonObject.edit(key: String, f: (JsonObject) -> JsonObject): JsonObject = withField(key, f(getValue(key).jsonObject))

    private fun JsonObject.editItem(key: String, index: Int, f: (JsonObject) -> JsonObject): JsonObject =
        withField(key, JsonArray(getValue(key).jsonArray.mapIndexed { i, e -> if (i == index) f(e.jsonObject) else e }))

    private fun str(s: String) = JsonPrimitive(s)

    private fun num(n: Number) = JsonPrimitive(n)

    // --- BACKUP-001 -----------------------------------------------------------------------------

    // BACKUP-001: the fixture holds every part, read as written.
    @Test
    fun fixtureIsValid() {
        val file = valid(fixture)
        assertEquals(BackupCodec.FORMAT, file.format)
        assertEquals(2, file.formatVersion)
        assertEquals("08:30", file.settings.reminderTime)
        assertEquals(3, file.level.level)
        assertEquals(2, file.levelEvents.size)
        assertNull(file.levelEvents[0].word)
        assertEquals(1, file.placements.single().questions.size)
        assertEquals(1, file.days.size)
        assertEquals("practice-1", file.practice.single().purpose)
        assertNull(file.practice.single().answeredAt)
        assertEquals(2, file.votes.size)
        assertEquals(1, file.review.single().answers.size)
        assertEquals(-4417276706812531889L, file.traces!!.single().seed)
        assertEquals(mapOf("emotions" to 1.0, "work" to 1.05), file.traces!!.single().tagWeights)
    }

    // BACKUP-001, BACKUP-009: writing a read file and reading it again changes nothing.
    @Test
    fun encodeThenDecodeIsIdentity() {
        val file = valid(fixture)
        val text = BackupCodec.encode(file)
        assertEquals(file, valid(text))
        assertEquals(text, BackupCodec.encode(valid(text)))
    }

    // BACKUP-001, BACKUP-004: without the reasoning, `traces` is absent, not null; nulls are left out.
    @Test
    fun absentTracesAndNullsAreLeftOut() {
        val file = valid(root().withoutField("traces").toString())
        assertNull(file.traces)
        val written = Json.parseToJsonElement(BackupCodec.encode(file)).jsonObject
        assertFalse("traces" in written)
        val practice = written.getValue("practice").jsonArray.single().jsonObject
        assertFalse("answeredAt" in practice)
        assertFalse("chosenOption" in practice)
        val placementEvent = written.getValue("levelEvents").jsonArray[0].jsonObject
        assertFalse("word" in placementEvent)
    }

    // BACKUP-001: date-times are ISO-8601 with the exporting zone's offset; times HH:mm.
    @Test
    fun timeFormats() {
        val zone = java.time.ZoneId.of("America/New_York")
        val instant = java.time.Instant.parse("2026-12-04T14:40:00.123Z")
        assertEquals("2026-12-04T09:40:00.123-05:00", BackupTime.formatDateTime(instant, zone))
        assertEquals(instant, BackupTime.parseDateTime("2026-12-04T09:40:00.123-05:00"))
        assertEquals("2026-12-04T14:40:00Z", BackupTime.formatDateTime(java.time.Instant.parse("2026-12-04T14:40:00Z"), java.time.ZoneOffset.UTC))
        assertEquals("08:05", BackupTime.formatTime(8 * 60 + 5))
        assertEquals(8 * 60 + 5, BackupTime.parseTime("08:05"))
    }

    // --- BACKUP-002 -----------------------------------------------------------------------------

    // BACKUP-002: unknown fields are ignored at every level.
    @Test
    fun unknownFieldsAreIgnoredAtEveryLevel() {
        val extra = JsonObject(mapOf("nested" to JsonArray(listOf(num(1), str("x")))))
        val text = root()
            .withField("futureTopLevel", extra)
            .edit("settings") { it.withField("futureSetting", str("on")) }
            .edit("level") { it.withField("futureLevelThing", num(7)) }
            .editItem("days", 0) { day -> day.withField("mood", str("sunny")).edit("word") { it.withField("ipa", str("əˈmeɪzɪŋ")) } }
            .editItem("votes", 0) { it.withField("weight", num(2)) }
            .editItem("review", 0) { r -> r.editItem("answers", 0) { it.withField("secondsTaken", num(4)) } }
            .editItem("traces", 0) { t -> t.editItem("candidates", 0) { it.withField("extra", extra) } }
            .toString()
        assertEquals(valid(fixture), valid(text))
    }

    // BACKUP-002: a higher formatVersion is refused with the spec's message, whatever else it holds.
    @Test
    fun higherFormatVersionIsRefused() {
        val newer = root().withField("formatVersion", num(3)).withoutField("settings").toString()
        val decode = BackupCodec.decode(newer)
        assertEquals(BackupDecode.TooNew, decode)
        assertEquals(
            "This backup was made by a newer version of Simple Vocabulary. Update the app, then try again.",
            BackupCodec.message(decode),
        )
    }

    // BACKUP-012: a formatVersion 1 file is remapped from the 12-level scale: the level, the score
    // and each level event's levels and scores (WORD-014); everything else is read as written.
    @Test
    fun versionOneFileIsRemapped() {
        val v2 = valid(fixture)
        val old = root().withField("formatVersion", num(1))
            .edit("level") { it.withField("level", num(8)).withField("score", num(8.4)) }
            .editItem("levelEvents", 0) {
                it.withField("levelBefore", num(7)).withField("levelAfter", num(8))
                    .withField("scoreBefore", num(7.4)).withField("scoreAfter", num(7.6))
            }
            .toString()
        val file = valid(old)
        assertEquals(8, file.level.level)
        assertEquals(8.8, file.level.score, 1e-9)
        val event = file.levelEvents[0]
        assertEquals(6, event.levelBefore)
        assertEquals(8, event.levelAfter)
        assertEquals(6.8, event.scoreBefore, 1e-9)
        assertEquals(7.2, event.scoreAfter, 1e-9)
        // The fixture's second event, old 3 -> 3 at s 3.0 -> 3.3, lands on 1 at 1.0 -> 1.3.
        val second = file.levelEvents[1]
        assertEquals(listOf(1, 1), listOf(second.levelBefore, second.levelAfter))
        assertEquals(1.0, second.scoreBefore, 1e-9)
        assertEquals(1.3, second.scoreAfter, 1e-9)
        // Word references, placements, days and traces are as written.
        assertEquals(v2.days, file.days)
        assertEquals(v2.placements, file.placements)
        assertEquals(v2.traces, file.traces)
        assertEquals(v2.levelEvents[1].word, second.word)
    }

    // BACKUP-012 invariant: a formatVersion 2 file is never remapped, whatever its values.
    @Test
    fun versionTwoFileIsNotRemapped() {
        val file = valid(root().edit("level") { it.withField("level", num(3)).withField("score", num(3.3)) }.toString())
        assertEquals(3, file.level.level)
        assertEquals(3.3, file.level.score, 1e-9)
        assertEquals(4, file.levelEvents[0].levelBefore)
    }

    // BACKUP-002, BACKUP-005: format and formatVersion must be exactly right.
    @Test
    fun formatAndVersionAreChecked() {
        assertInvalid(root().withField("format", str("simple-stretch-backup")).toString())
        assertInvalid(root().withoutField("format").toString())
        assertInvalid(root().withField("formatVersion", str("1")).toString())
        assertInvalid(root().withField("formatVersion", num(0)).toString())
        assertInvalid(root().withField("formatVersion", num(1.5)).toString())
        assertInvalid(root().withoutField("formatVersion").toString())
        assertInvalid("[]")
        assertInvalid("not json at all")
        assertInvalid("")
    }

    // --- BACKUP-005 -----------------------------------------------------------------------------

    // BACKUP-005: required fields and types.
    @Test
    fun missingOrMistypedFieldsAreRefused() {
        assertInvalid(root().withoutField("settings").toString())
        assertInvalid(root().withoutField("votes").toString())
        assertInvalid(root().withoutField("installId").toString())
        assertInvalid(root().edit("settings") { it.withoutField("reminderTime") }.toString())
        assertInvalid(root().editItem("days", 0) { d -> d.edit("word") { it.withoutField("pos") } }.toString())
        assertInvalid(root().editItem("days", 0) { d -> d.edit("word") { it.withoutField("definition") } }.toString())
        assertInvalid(root().editItem("review", 0) { it.withField("box", str("two")) }.toString())
        assertInvalid(root().withField("days", str("none")).toString())
        assertInvalid(root().edit("level") { it.withField("level", num(16)) }.toString())
        assertInvalid(root().edit("level") { it.withField("level", num(0)) }.toString())
        // Levels 1 to 15 since the word list has fifteen levels (WORD-002).
        assertEquals(15, valid(root().edit("level") { it.withField("level", num(15)) }.toString()).level.level)
        // A formatVersion 1 file is on the 12-level scale (BACKUP-012).
        assertInvalid(root().withField("formatVersion", num(1)).edit("level") { it.withField("level", num(13)) }.toString())
        assertInvalid(root().editItem("review", 0) { it.withField("box", num(6)) }.toString())
    }

    // BACKUP-005: dates are yyyy-MM-dd, times HH:mm, date-times ISO-8601 with an offset.
    @Test
    fun badDatesAndTimesAreRefused() {
        assertInvalid(root().editItem("days", 0) { it.withField("date", str("2026-13-01")) }.toString())
        assertInvalid(root().editItem("days", 0) { it.withField("date", str("2026-2-1")) }.toString())
        assertInvalid(root().editItem("days", 0) { it.withField("date", str("2026-02-30")) }.toString())
        assertInvalid(root().edit("level") { it.withField("lastChangeDate", str("yesterday")) }.toString())
        assertInvalid(root().edit("settings") { it.withField("reminderTime", str("8:30")) }.toString())
        assertInvalid(root().edit("settings") { it.withField("reminderTime", str("25:00")) }.toString())
        assertInvalid(root().withField("exportedAt", str("2026-12-04T09:40:00")).toString())
        assertInvalid(root().editItem("votes", 0) { it.withField("lastChangedAt", str("2026-12-03")) }.toString())
        assertInvalid(root().editItem("review", 0) { r -> r.editItem("answers", 0) { it.withField("dueAfter", str("soon")) } }.toString())
        assertInvalid(root().editItem("traces", 0) { it.withField("at", str("2026-12-03 08:59")) }.toString())
    }

    // BACKUP-005: a word reference needs an id or a word; either alone is enough.
    @Test
    fun wordReferencesNeedAnIdOrAWord() {
        assertInvalid(root().editItem("votes", 0) { v -> v.edit("word") { it.withoutField("id").withoutField("word") } }.toString())
        assertInvalid(root().editItem("votes", 0) { v -> v.edit("word") { it.withField("id", str("")).withoutField("word") } }.toString())
        valid(root().editItem("votes", 0) { v -> v.edit("word") { it.withoutField("id") } }.toString())
        valid(root().editItem("votes", 0) { v -> v.edit("word") { it.withoutField("word") } }.toString())
    }

    // BACKUP-005: option indexes stay inside their options.
    @Test
    fun optionIndexesAreChecked() {
        assertInvalid(root().editItem("days", 0) { it.withField("correctOption", num(4)) }.toString())
        assertInvalid(root().editItem("days", 0) { it.withField("chosenOption", num(-1)) }.toString())
        assertInvalid(root().editItem("placements", 0) { p -> p.editItem("questions", 0) { it.withField("correctOption", num(9)) } }.toString())
    }

    // BACKUP-011: the fixture has no knew-it or register fields; they read as their defaults, in
    // a formatVersion 2 file and in a formatVersion 1 file alike (BACKUP-012).
    @Test
    fun olderFilesReadTheNewFieldsAsDefaults() {
        for (text in listOf(fixture, root().withField("formatVersion", num(1)).toString())) {
            val file = valid(text)
            assertNull(file.days.single().expected)
            assertNull(file.days.single().knewItAt)
            assertTrue(file.levelEvents.none { it.knewIt || it.weeklyLimitLifted })
            val trace = file.traces!!.single()
            assertTrue(trace.registers.isEmpty())
            assertTrue(trace.candidates.all { it.registerOffset == 0 })
        }
    }

    // BACKUP-011: a knew-it mark parses and sits on a correct answer; p is within 0 to 1.
    @Test
    fun knewItFieldsAreChecked() {
        val marked = root().editItem("days", 0) { it.withField("expected", num(0.5)).withField("knewItAt", str("2026-12-03T09:01:00-05:00")) }
        val file = valid(marked.toString())
        assertEquals("2026-12-03T09:01:00-05:00", file.days.single().knewItAt)
        assertEquals(0.5, file.days.single().expected!!, 0.0)
        assertInvalid(marked.editItem("days", 0) { it.withField("knewItAt", str("yesterday")) }.toString())
        assertInvalid(marked.editItem("days", 0) { it.withField("correct", JsonPrimitive(false)).withField("chosenOption", num(0)) }.toString())
        assertInvalid(marked.editItem("days", 0) { it.withField("expected", num(1.5)) }.toString())
        // A practice word never answered cannot be marked.
        assertInvalid(root().editItem("practice", 0) { it.withField("knewItAt", str("2026-12-03T09:01:00-05:00")) }.toString())
    }

    // BACKUP-005: two entries the database keeps one of are refused before anything changes.
    @Test
    fun duplicatesAreRefused() {
        val r = root()
        fun twice(key: String) = r.withField(key, JsonArray(r.getValue(key).jsonArray + r.getValue(key).jsonArray[0])).toString()
        assertInvalid(twice("days"))
        assertInvalid(twice("practice"))
        assertInvalid(twice("votes"))
        assertInvalid(twice("review"))
        assertInvalid(twice("traces"))
        // Practice words on one date with different purposes are fine.
        val second = r.getValue("practice").jsonArray[0].jsonObject.withField("purpose", str("practice-2"))
        valid(r.withField("practice", JsonArray(r.getValue("practice").jsonArray + second)).toString())
        assertInvalid(r.editItem("practice", 0) { it.withField("purpose", str("daily")) }.toString())
    }

    // BACKUP-005: files over 20 MB are refused without reading on; text must be UTF-8.
    @Test
    fun oversizeAndNonUtf8FilesAreRefused() {
        assertEquals(20L * 1024 * 1024, BackupCodec.MAX_BYTES)
        val endless = object : InputStream() {
            var served = 0L

            override fun read(): Int {
                served++
                return ' '.code
            }
        }
        val decode = BackupCodec.read(endless)
        assertTrue(decode is BackupDecode.Invalid)
        assertEquals(BackupCodec.INVALID_MESSAGE, BackupCodec.message(decode))
        assertTrue("read ${endless.served} bytes", endless.served <= BackupCodec.MAX_BYTES + 1)

        val bytes = fixture.toByteArray(Charsets.UTF_8)
        assertTrue(BackupCodec.read(ByteArrayInputStream(bytes), maxBytes = bytes.size.toLong()) is BackupDecode.Valid)
        assertTrue(BackupCodec.read(ByteArrayInputStream(bytes), maxBytes = bytes.size - 1L) is BackupDecode.Invalid)

        val withBom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + bytes
        assertTrue(BackupCodec.read(ByteArrayInputStream(withBom)) is BackupDecode.Valid)
        val notUtf8 = bytes.copyOf().also { it[bytes.indexOf('"'.code.toByte())] = 0xC3.toByte() }
        assertTrue(BackupCodec.read(ByteArrayInputStream(notUtf8)) is BackupDecode.Invalid)
    }

    // BACKUP-006, WORD-011: words that match nothing in the current list are counted once each.
    @Test
    fun unmatchedWordsAreCounted() {
        val file = valid(fixture)
        assertEquals(1, BackupMapper.unmatchedWordCount(file, WordFixtures.index))
        // Matched by word + pos when the id is gone (WORD-011).
        val renamed = valid(
            root().editItem("votes", 0) { v -> v.edit("word") { it.withField("id", str("accurate-old-id")) } }.toString(),
        )
        assertEquals(1, BackupMapper.unmatchedWordCount(renamed, WordFixtures.index))
        val twoUnknown = valid(
            root().editItem("days", 0) { d -> d.edit("word") { it.withField("id", str("zzz")).withField("word", str("zzz")) } }.toString(),
        )
        assertEquals(2, BackupMapper.unmatchedWordCount(twoUnknown, WordFixtures.index))
    }
}
