package com.derekwinters.vocabulary.backup

import com.derekwinters.vocabulary.data.LevelEventEntity
import com.derekwinters.vocabulary.data.OnboardingStep
import com.derekwinters.vocabulary.data.PlacementEntity
import com.derekwinters.vocabulary.data.PlacementQuestionEntity
import com.derekwinters.vocabulary.data.ProfileEntity
import com.derekwinters.vocabulary.data.ReviewAnswerEntity
import com.derekwinters.vocabulary.data.ReviewStateEntity
import com.derekwinters.vocabulary.data.SelectionTraceEntity
import com.derekwinters.vocabulary.data.TraceCandidateEntity
import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.WordRecordKind
import com.derekwinters.vocabulary.data.onboardingComplete
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.words.WordIndex
import com.derekwinters.vocabulary.words.WordSnapshot
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Every user table's rows (BACKUP-001, BACKUP-007), in the order the DAOs read them. On export
 * they are read in one transaction; on restore they are what the file becomes, with row ids not
 * yet assigned: questions belong to the placement they are listed with, candidates to their trace,
 * and a word record finds its trace by date and purpose.
 */
data class BackupTables(
    val profile: ProfileEntity,
    val levelEvents: List<LevelEventEntity>,
    val placements: List<Pair<PlacementEntity, List<PlacementQuestionEntity>>>,
    val traces: List<Pair<SelectionTraceEntity, List<TraceCandidateEntity>>>,
    val records: List<WordRecordEntity>,
    val reviewStates: List<ReviewStateEntity>,
    val reviewAnswers: List<ReviewAnswerEntity>,
    val votes: List<VoteEntity>,
)

/** The header of a file being exported (BACKUP-001). */
data class BackupHeader(
    val exportedAt: Instant,
    val zone: ZoneId,
    val appVersion: String,
    val datasetVersion: String,
)

/**
 * Converts between the user tables and the backup file (BACKUP-001, BACKUP-007, BACKUP-009).
 * Pure Kotlin. Each field is copied as it is, so a file restored and exported again is the same
 * file (BACKUP-009 invariant).
 */
object BackupMapper {

    // --- Export (BACKUP-001, BACKUP-003, BACKUP-004) --------------------------------------------

    /** BACKUP-001: the file for [tables]; `traces` only when [includeTraces] (BACKUP-004). */
    fun toFile(tables: BackupTables, header: BackupHeader, includeTraces: Boolean): BackupFile {
        val zone = header.zone
        fun at(instant: Instant): String = BackupTime.formatDateTime(instant, zone)
        fun atOrNull(instant: Instant?): String? = instant?.let(::at)
        fun day(date: LocalDate): String = BackupTime.formatDate(date)

        val profile = tables.profile
        val answersByWord = tables.reviewAnswers.groupBy { it.wordId }
        return BackupFile(
            format = BackupCodec.FORMAT,
            formatVersion = BackupCodec.FORMAT_VERSION,
            exportedAt = at(header.exportedAt),
            appVersion = header.appVersion,
            datasetVersion = header.datasetVersion,
            installId = profile.installId,
            createdAt = at(profile.createdAt),
            settings = BackupSettings(
                reminderEnabled = profile.reminderEnabled,
                reminderTime = BackupTime.formatTime(profile.reminderMinuteOfDay),
                contexts = profile.contexts,
                onboardingDone = profile.onboardingComplete,
                tagResetAt = atOrNull(profile.tagResetAt),
            ),
            level = BackupLevel(
                level = profile.level,
                score = profile.levelScore,
                lastChangeDate = profile.lastLevelChangeDate?.let(::day),
            ),
            levelEvents = tables.levelEvents.map { e ->
                BackupLevelEvent(
                    at = at(e.at),
                    date = day(e.date),
                    source = e.source,
                    word = if (e.wordId == null && e.word == null) {
                        null
                    } else {
                        BackupWordRef(e.wordId, e.word, e.pos.orEmpty(), e.wordLevel ?: 0, e.definition.orEmpty())
                    },
                    outcome = e.outcome,
                    expected = e.expected,
                    scoreBefore = e.scoreBefore,
                    scoreAfter = e.scoreAfter,
                    levelBefore = e.levelBefore,
                    levelAfter = e.levelAfter,
                    heldByWeeklyLimit = e.heldByWeeklyLimit,
                    knewIt = e.knewIt,
                    weeklyLimitLifted = e.weeklyLimitLifted,
                )
            },
            placements = tables.placements.map { (p, questions) ->
                BackupPlacement(
                    at = at(p.at),
                    date = day(p.date),
                    source = p.source,
                    algorithmVersion = p.algorithmVersion,
                    placedLevel = p.placedLevel,
                    rule = p.rule,
                    questions = questions.map { q ->
                        BackupPlacementQuestion(
                            number = q.number,
                            word = ref(q.wordId, q.word, q.pos, q.wordLevel, q.definition),
                            askedLevel = q.askedLevel,
                            options = q.options.map(::ref),
                            correctOption = q.correctOption,
                            chosenOption = q.chosenOption,
                            correct = q.correct,
                        )
                    },
                )
            },
            days = tables.records.filter { it.kind == WordRecordKind.DAILY }.map { r ->
                BackupDay(
                    date = day(r.date),
                    word = ref(r.wordId, r.word, r.pos, r.wordLevel, r.definition),
                    options = r.options.map(::ref),
                    correctOption = r.correctOption,
                    chosenAt = at(r.chosenAt),
                    answeredAt = atOrNull(r.answeredAt),
                    chosenOption = r.chosenOption,
                    correct = r.correct,
                    expected = r.expected,
                    knewItAt = atOrNull(r.knewItAt),
                )
            },
            practice = tables.records.filter { it.kind == WordRecordKind.PRACTICE }.map { r ->
                BackupPractice(
                    date = day(r.date),
                    purpose = r.purpose,
                    word = ref(r.wordId, r.word, r.pos, r.wordLevel, r.definition),
                    options = r.options.map(::ref),
                    correctOption = r.correctOption,
                    chosenAt = at(r.chosenAt),
                    answeredAt = atOrNull(r.answeredAt),
                    chosenOption = r.chosenOption,
                    correct = r.correct,
                    expected = r.expected,
                    knewItAt = atOrNull(r.knewItAt),
                )
            },
            votes = tables.votes.map { v ->
                BackupVote(
                    word = ref(v.wordId, v.word, v.pos, v.wordLevel, v.definition),
                    up = v.up,
                    notRelevantTags = v.notRelevantTags,
                    firstCastAt = at(v.firstCastAt),
                    lastChangedAt = at(v.lastChangedAt),
                    source = v.source,
                )
            },
            review = tables.reviewStates.map { s ->
                BackupReview(
                    word = ref(s.wordId, s.word, s.pos, s.wordLevel, s.definition),
                    box = s.box,
                    dueDate = day(s.dueDate),
                    enteredDate = day(s.enteredDate),
                    answers = answersByWord[s.wordId].orEmpty().map { a ->
                        BackupReviewAnswer(
                            date = day(a.date),
                            answeredAt = at(a.answeredAt),
                            options = a.options.map(::ref),
                            correctOption = a.correctOption,
                            chosenOption = a.chosenOption,
                            correct = a.correct,
                            boxBefore = a.boxBefore,
                            boxAfter = a.boxAfter,
                            dueAfter = day(a.dueAfter),
                        )
                    },
                )
            },
            traces = if (!includeTraces) {
                null
            } else {
                tables.traces.map { (t, candidates) ->
                    BackupTrace(
                        date = day(t.date),
                        purpose = t.purpose,
                        at = at(t.at),
                        algorithmVersion = t.algorithmVersion,
                        level = t.level,
                        levelScore = t.levelScore,
                        targetLevel = t.targetLevel,
                        rangeMin = t.rangeMin,
                        rangeMax = t.rangeMax,
                        poolSize = t.poolSize,
                        poolExhausted = t.poolExhausted,
                        seed = t.seed,
                        r = t.r,
                        scoreSum = t.scoreSum,
                        tagWeights = t.tagWeights,
                        chosen = ref(t.chosenWordId, t.chosenWord, t.chosenPos, t.chosenLevel, t.chosenDefinition),
                        candidates = candidates.map { c ->
                            BackupCandidate(
                                poolRank = c.poolRank,
                                word = ref(c.wordId, c.word, c.pos, c.wordLevel, c.definition),
                                levelFit = c.levelFit,
                                tags = c.tags,
                                tagFactor = c.tagFactor,
                                noveltyFactor = c.noveltyFactor,
                                score = c.score,
                                probability = c.probability,
                                chosen = c.chosen,
                                registerOffset = c.registerOffset,
                            )
                        },
                        registers = t.registers,
                    )
                }
            },
        )
    }

    private fun ref(id: String, word: String, pos: String, level: Int, definition: String): BackupWordRef =
        BackupWordRef(id, word, pos, level, definition)

    private fun ref(s: WordSnapshot): BackupWordRef = BackupWordRef(s.id, s.word, s.pos, s.level, s.definition)

    // --- Restore (BACKUP-006, BACKUP-007) -------------------------------------------------------

    /** Every word reference in [file] (BACKUP-001). */
    fun references(file: BackupFile): Sequence<BackupWordRef> = sequence {
        file.levelEvents.forEach { e -> e.word?.let { yield(it) } }
        file.placements.forEach { p -> p.questions.forEach { q -> yield(q.word); yieldAll(q.options) } }
        file.days.forEach { d -> yield(d.word); yieldAll(d.options) }
        file.practice.forEach { d -> yield(d.word); yieldAll(d.options) }
        file.votes.forEach { yield(it.word) }
        file.review.forEach { r -> yield(r.word); r.answers.forEach { yieldAll(it.options) } }
        file.traces.orEmpty().forEach { t -> yield(t.chosen); t.candidates.forEach { yield(it.word) } }
    }

    /**
     * BACKUP-006, WORD-011: how many words referred to in [file] match no word of [index],
     * counted once per word.
     */
    fun unmatchedWordCount(file: BackupFile, index: WordIndex): Int =
        references(file)
            .filter { index.resolve(it.id.orEmpty(), it.word.orEmpty(), it.pos) == null }
            .map { Triple(it.id.orEmpty(), it.word.orEmpty().lowercase(), it.pos.lowercase()) }
            .toSet()
            .size

    /**
     * BACKUP-007: the rows [file] restores to, matched to [index] by WORD-011 only to fill a
     * missing `id` or `word`; every other value is the file's. [file] must have passed
     * [BackupValidator]. The restore's own level event is not included.
     */
    fun toTables(file: BackupFile, index: WordIndex): BackupTables {
        fun at(text: String): Instant = checkNotNull(BackupTime.parseDateTime(text)) { "bad date-time $text" }
        fun atOrNull(text: String?): Instant? = text?.let(::at)
        fun day(text: String): LocalDate = checkNotNull(BackupTime.parseDate(text)) { "bad date $text" }

        fun snapshot(r: BackupWordRef): WordSnapshot {
            val id = r.id?.takeIf { it.isNotEmpty() }
                ?: index.resolve("", r.word.orEmpty(), r.pos)?.id
                ?: r.word.orEmpty()
            val word = r.word ?: index.byId(id)?.word.orEmpty()
            return WordSnapshot(id, word, r.pos, r.level, r.definition)
        }

        val s = file.settings
        val profile = ProfileEntity(
            installId = file.installId,
            createdAt = at(file.createdAt),
            level = file.level.level,
            levelScore = file.level.score,
            lastLevelChangeDate = file.level.lastChangeDate?.let(::day),
            contexts = s.contexts,
            reminderEnabled = s.reminderEnabled,
            reminderMinuteOfDay = checkNotNull(BackupTime.parseTime(s.reminderTime)),
            onboardingStep = if (s.onboardingDone) OnboardingStep.DONE else OnboardingStep.WELCOME,
            tagResetAt = atOrNull(s.tagResetAt),
        )

        val levelEvents = file.levelEvents.map { e ->
            val w = e.word?.let(::snapshot)
            LevelEventEntity(
                at = at(e.at),
                date = day(e.date),
                source = e.source,
                wordId = w?.id,
                word = w?.word,
                pos = w?.pos,
                wordLevel = w?.level,
                definition = w?.definition,
                outcome = e.outcome,
                expected = e.expected,
                scoreBefore = e.scoreBefore,
                scoreAfter = e.scoreAfter,
                levelBefore = e.levelBefore,
                levelAfter = e.levelAfter,
                heldByWeeklyLimit = e.heldByWeeklyLimit,
                knewIt = e.knewIt,
                weeklyLimitLifted = e.weeklyLimitLifted,
            )
        }

        val placements = file.placements.map { p ->
            PlacementEntity(
                at = at(p.at),
                date = day(p.date),
                source = p.source,
                algorithmVersion = p.algorithmVersion,
                placedLevel = p.placedLevel,
                rule = p.rule,
            ) to p.questions.map { q ->
                val w = snapshot(q.word)
                PlacementQuestionEntity(
                    placementId = 0,
                    number = q.number,
                    wordId = w.id,
                    word = w.word,
                    pos = w.pos,
                    wordLevel = w.level,
                    definition = w.definition,
                    askedLevel = q.askedLevel,
                    options = q.options.map(::snapshot),
                    correctOption = q.correctOption,
                    chosenOption = q.chosenOption,
                    correct = q.correct,
                )
            }
        }

        val traces = file.traces.orEmpty().map { t ->
            val chosen = snapshot(t.chosen)
            SelectionTraceEntity(
                date = day(t.date),
                purpose = t.purpose,
                at = at(t.at),
                algorithmVersion = t.algorithmVersion,
                level = t.level,
                levelScore = t.levelScore,
                targetLevel = t.targetLevel,
                rangeMin = t.rangeMin,
                rangeMax = t.rangeMax,
                poolSize = t.poolSize,
                poolExhausted = t.poolExhausted,
                seed = t.seed,
                r = t.r,
                scoreSum = t.scoreSum,
                tagWeights = t.tagWeights,
                chosenWordId = chosen.id,
                chosenWord = chosen.word,
                chosenPos = chosen.pos,
                chosenLevel = chosen.level,
                chosenDefinition = chosen.definition,
                registers = t.registers,
            ) to t.candidates.map { c ->
                val w = snapshot(c.word)
                TraceCandidateEntity(
                    traceId = 0,
                    poolRank = c.poolRank,
                    wordId = w.id,
                    word = w.word,
                    pos = w.pos,
                    wordLevel = w.level,
                    definition = w.definition,
                    levelFit = c.levelFit,
                    tags = c.tags,
                    tagFactor = c.tagFactor,
                    noveltyFactor = c.noveltyFactor,
                    score = c.score,
                    probability = c.probability,
                    chosen = c.chosen,
                    registerOffset = c.registerOffset,
                )
            }
        }

        fun record(
            kind: String,
            purpose: String,
            date: String,
            ref: BackupWordRef,
            options: List<BackupWordRef>,
            correctOption: Int,
            chosenAt: String,
            answeredAt: String?,
            chosenOption: Int?,
            correct: Boolean?,
            expected: Double?,
            knewItAt: String?,
        ): WordRecordEntity {
            val w = snapshot(ref)
            return WordRecordEntity(
                date = day(date),
                kind = kind,
                purpose = purpose,
                wordId = w.id,
                word = w.word,
                pos = w.pos,
                wordLevel = w.level,
                definition = w.definition,
                options = options.map(::snapshot),
                correctOption = correctOption,
                chosenAt = at(chosenAt),
                traceId = null,
                answeredAt = atOrNull(answeredAt),
                chosenOption = chosenOption,
                correct = correct,
                expected = expected,
                knewItAt = atOrNull(knewItAt),
            )
        }

        val records = file.days.map { d ->
            record(WordRecordKind.DAILY, Rules.PURPOSE_DAILY, d.date, d.word, d.options, d.correctOption, d.chosenAt, d.answeredAt, d.chosenOption, d.correct, d.expected, d.knewItAt)
        } + file.practice.map { p ->
            record(WordRecordKind.PRACTICE, p.purpose, p.date, p.word, p.options, p.correctOption, p.chosenAt, p.answeredAt, p.chosenOption, p.correct, p.expected, p.knewItAt)
        }

        val reviewStates = ArrayList<ReviewStateEntity>()
        val reviewAnswers = ArrayList<ReviewAnswerEntity>()
        for (r in file.review) {
            val w = snapshot(r.word)
            reviewStates += ReviewStateEntity(
                wordId = w.id,
                word = w.word,
                pos = w.pos,
                wordLevel = w.level,
                definition = w.definition,
                box = r.box,
                dueDate = day(r.dueDate),
                enteredDate = day(r.enteredDate),
            )
            r.answers.forEach { a ->
                reviewAnswers += ReviewAnswerEntity(
                    wordId = w.id,
                    date = day(a.date),
                    answeredAt = at(a.answeredAt),
                    options = a.options.map(::snapshot),
                    correctOption = a.correctOption,
                    chosenOption = a.chosenOption,
                    correct = a.correct,
                    boxBefore = a.boxBefore,
                    boxAfter = a.boxAfter,
                    dueAfter = day(a.dueAfter),
                )
            }
        }

        val votes = file.votes.map { v ->
            val w = snapshot(v.word)
            VoteEntity(
                wordId = w.id,
                word = w.word,
                pos = w.pos,
                wordLevel = w.level,
                definition = w.definition,
                up = v.up,
                notRelevantTags = v.notRelevantTags,
                firstCastAt = at(v.firstCastAt),
                lastChangedAt = at(v.lastChangedAt),
                source = v.source,
            )
        }

        return BackupTables(profile, levelEvents, placements, traces, records, reviewStates, reviewAnswers, votes)
    }
}
