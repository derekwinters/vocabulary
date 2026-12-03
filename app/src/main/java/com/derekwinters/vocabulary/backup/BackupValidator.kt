package com.derekwinters.vocabulary.backup

import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.words.LevelScale
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * BACKUP-001: the file's date, time and date-time text. Dates are `yyyy-MM-dd`, times `HH:mm`,
 * date-times ISO-8601 with an offset (written in the exporting phone's zone).
 */
object BackupTime {
    private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")
    private val TIME = Regex("""\d{2}:\d{2}""")
    private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun formatDate(date: LocalDate): String = date.toString()

    fun parseDate(text: String): LocalDate? =
        if (!DATE.matches(text)) null else try { LocalDate.parse(text) } catch (e: DateTimeParseException) { null }

    /** [minuteOfDay] after local midnight as `HH:mm`. */
    fun formatTime(minuteOfDay: Int): String = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60).format(TIME_FORMAT)

    /** Minutes after local midnight, or null. */
    fun parseTime(text: String): Int? {
        if (!TIME.matches(text)) return null
        val time = try { LocalTime.parse(text, TIME_FORMAT) } catch (e: DateTimeParseException) { return null }
        return time.hour * 60 + time.minute
    }

    fun formatDateTime(instant: Instant, zone: ZoneId): String =
        DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(instant.atZone(zone).toOffsetDateTime())

    fun parseOffsetDateTime(text: String): OffsetDateTime? =
        try { OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME) } catch (e: DateTimeParseException) { null }

    fun parseDateTime(text: String): Instant? = parseOffsetDateTime(text)?.toInstant()
}

/**
 * BACKUP-005: everything a decoded [BackupFile] must satisfy before anything is changed, beyond
 * the fields and types the decoder already checked. Pure Kotlin.
 */
object BackupValidator {
    /** BACKUP-005: the first thing wrong with [file], or null when it is valid. */
    fun firstProblem(file: BackupFile): String? = problems(file).firstOrNull()

    /** BACKUP-005: everything wrong with [file]; empty when it is valid. */
    fun problems(file: BackupFile): List<String> {
        val out = ArrayList<String>()

        fun report(problem: String) {
            out += problem
        }

        fun dateTime(what: String, text: String?) {
            if (text != null && BackupTime.parseDateTime(text) == null) report("$what: bad date-time \"$text\"")
        }

        fun date(what: String, text: String?) {
            if (text != null && BackupTime.parseDate(text) == null) report("$what: bad date \"$text\"")
        }

        fun ref(what: String, ref: BackupWordRef?) {
            if (ref != null && ref.id.isNullOrEmpty() && ref.word.isNullOrEmpty()) report("$what: word reference has neither id nor word")
        }

        fun quiz(what: String, options: List<BackupWordRef>, correct: Int, chosen: Int?) {
            options.forEachIndexed { i, o -> ref("$what option $i", o) }
            if (correct !in options.indices) report("$what: correctOption $correct outside options")
            if (chosen != null && chosen !in options.indices) report("$what: chosenOption $chosen outside options")
        }

        // BACKUP-011: a knew-it mark only on a correct answer, and a p between 0 and 1.
        fun knewIt(what: String, knewItAt: String?, answeredAt: String?, correct: Boolean?, expected: Double?) {
            dateTime("$what.knewItAt", knewItAt)
            if (knewItAt != null && (answeredAt == null || correct != true)) report("$what: knewItAt on a record not answered correctly")
            if (expected != null && !(expected >= 0.0 && expected <= 1.0)) report("$what: expected $expected outside 0..1")
        }

        fun unique(what: String, keys: List<Any>) {
            val seen = HashSet<Any>()
            keys.forEach { if (!seen.add(it)) report("$what: duplicate $it") }
        }

        dateTime("exportedAt", file.exportedAt)
        dateTime("createdAt", file.createdAt)
        if (file.installId.isEmpty()) report("installId is empty")

        val s = file.settings
        if (BackupTime.parseTime(s.reminderTime) == null) report("settings.reminderTime: bad time \"${s.reminderTime}\"")
        dateTime("settings.tagResetAt", s.tagResetAt)

        val level = file.level
        // BACKUP-012: a formatVersion 1 file is on the old 12-level scale.
        val maxLevel = if (file.formatVersion < BackupCodec.LEVEL_SCALE_FORMAT_VERSION) LevelScale.OLD_LEVEL_COUNT else Rules.MAX_LEVEL
        if (level.level !in Rules.MIN_LEVEL..maxLevel) report("level.level ${level.level} outside ${Rules.MIN_LEVEL}..$maxLevel")
        if (!level.score.isFinite()) report("level.score is not finite")
        date("level.lastChangeDate", level.lastChangeDate)

        file.levelEvents.forEachIndexed { i, e ->
            dateTime("levelEvents[$i].at", e.at)
            date("levelEvents[$i].date", e.date)
            ref("levelEvents[$i].word", e.word)
        }

        file.placements.forEachIndexed { i, p ->
            dateTime("placements[$i].at", p.at)
            date("placements[$i].date", p.date)
            p.questions.forEachIndexed { j, q ->
                ref("placements[$i].questions[$j].word", q.word)
                quiz("placements[$i].questions[$j]", q.options, q.correctOption, q.chosenOption)
            }
        }

        file.days.forEachIndexed { i, d ->
            date("days[$i].date", d.date)
            ref("days[$i].word", d.word)
            quiz("days[$i]", d.options, d.correctOption, d.chosenOption)
            dateTime("days[$i].chosenAt", d.chosenAt)
            dateTime("days[$i].answeredAt", d.answeredAt)
            knewIt("days[$i]", d.knewItAt, d.answeredAt, d.correct, d.expected)
        }
        unique("days", file.days.map { it.date })

        file.practice.forEachIndexed { i, p ->
            date("practice[$i].date", p.date)
            if (!p.purpose.startsWith(Rules.PURPOSE_PRACTICE_PREFIX)) report("practice[$i].purpose \"${p.purpose}\"")
            ref("practice[$i].word", p.word)
            quiz("practice[$i]", p.options, p.correctOption, p.chosenOption)
            dateTime("practice[$i].chosenAt", p.chosenAt)
            dateTime("practice[$i].answeredAt", p.answeredAt)
            knewIt("practice[$i]", p.knewItAt, p.answeredAt, p.correct, p.expected)
        }
        unique("practice", file.practice.map { it.date to it.purpose })

        file.votes.forEachIndexed { i, v ->
            ref("votes[$i].word", v.word)
            dateTime("votes[$i].firstCastAt", v.firstCastAt)
            dateTime("votes[$i].lastChangedAt", v.lastChangedAt)
        }
        unique("votes", file.votes.map { it.word.key() })

        file.review.forEachIndexed { i, r ->
            ref("review[$i].word", r.word)
            if (r.box !in Rules.LEITNER_FIRST_BOX..Rules.LEITNER_LAST_BOX) report("review[$i].box ${r.box}")
            date("review[$i].dueDate", r.dueDate)
            date("review[$i].enteredDate", r.enteredDate)
            r.answers.forEachIndexed { j, a ->
                date("review[$i].answers[$j].date", a.date)
                dateTime("review[$i].answers[$j].answeredAt", a.answeredAt)
                quiz("review[$i].answers[$j]", a.options, a.correctOption, a.chosenOption)
                date("review[$i].answers[$j].dueAfter", a.dueAfter)
            }
        }
        unique("review", file.review.map { it.word.key() })

        file.traces?.let { traces ->
            traces.forEachIndexed { i, t ->
                date("traces[$i].date", t.date)
                dateTime("traces[$i].at", t.at)
                if (t.purpose.isEmpty()) report("traces[$i].purpose is empty")
                ref("traces[$i].chosen", t.chosen)
                t.candidates.forEachIndexed { j, c -> ref("traces[$i].candidates[$j].word", c.word) }
            }
            unique("traces", traces.map { it.date to it.purpose })
        }
        return out
    }

    /** The key a vote or review state is stored under, before restore fills a missing id. */
    private fun BackupWordRef.key(): String = if (!id.isNullOrEmpty()) "id:$id" else "word:${word.orEmpty().lowercase()}|${pos.lowercase()}"
}
