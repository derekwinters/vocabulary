package com.derekwinters.vocabulary.store

import com.derekwinters.vocabulary.backup.BackupPreview
import com.derekwinters.vocabulary.data.DatasetInfoEntity
import com.derekwinters.vocabulary.data.HistoryItem
import com.derekwinters.vocabulary.data.LevelEventSource
import com.derekwinters.vocabulary.data.ProgressStats
import com.derekwinters.vocabulary.data.ReviewAnswerEntity
import com.derekwinters.vocabulary.data.ReviewOutcome
import com.derekwinters.vocabulary.data.ReviewQuestion
import com.derekwinters.vocabulary.data.ReviewStateEntity
import com.derekwinters.vocabulary.data.SelectionTraceEntity
import com.derekwinters.vocabulary.data.TagWeightRow
import com.derekwinters.vocabulary.data.TraceCandidateEntity
import com.derekwinters.vocabulary.selection.TagWeightUse
import com.derekwinters.vocabulary.steering.TagWeights
import com.derekwinters.vocabulary.ui.why.TagWeightsState
import com.derekwinters.vocabulary.ui.why.TraceState
import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.WordRecordKind
import com.derekwinters.vocabulary.placement.LevelTally
import com.derekwinters.vocabulary.progress.AccuracyRow
import com.derekwinters.vocabulary.progress.LevelEventPoint
import com.derekwinters.vocabulary.progress.ProgressMath
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.selection.Quiz
import com.derekwinters.vocabulary.steering.VoteRowUi
import com.derekwinters.vocabulary.steering.VoteRows
import com.derekwinters.vocabulary.today.TodayCards
import com.derekwinters.vocabulary.today.WordUiState
import com.derekwinters.vocabulary.ui.onboarding.PlacementQuestionUi
import com.derekwinters.vocabulary.ui.onboarding.PlacementResultUi
import com.derekwinters.vocabulary.ui.progress.ProgressTabState
import com.derekwinters.vocabulary.ui.review.ReviewButton
import com.derekwinters.vocabulary.ui.review.ReviewFeedback
import com.derekwinters.vocabulary.ui.review.ReviewModels
import com.derekwinters.vocabulary.ui.review.ReviewSessionState
import com.derekwinters.vocabulary.ui.review.ReviewTabState
import com.derekwinters.vocabulary.ui.review.WordDetailState
import com.derekwinters.vocabulary.ui.settings.SettingsUiState
import com.derekwinters.vocabulary.words.Example
import com.derekwinters.vocabulary.words.LevelInfo
import com.derekwinters.vocabulary.words.TagGroup
import com.derekwinters.vocabulary.words.TagInfo
import com.derekwinters.vocabulary.words.Word
import com.derekwinters.vocabulary.words.WordSnapshot
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * STORE-SHOT-006, SCREENS-003: the showcase data behind every store shot and every image of the
 * screen gallery, built straight into each screen's state. No database, no `VocabularyApp`, no
 * randomness: the time is a fixed clock (CORE-CLOCK-001) and every value is written out here, so
 * the same commit always draws the same pixels.
 *
 * The user is at level 5 ("Expressive"), placed at level 4 two months ago, and has chosen the
 * daily contexts Family, Social and Entertainment. Every word, definition, example and tag is
 * copied from the bundled word list (app/src/main/assets/vocabulary/words.json, CC BY-SA 4.0,
 * docs/licenses.md); the word of the day is at the user's target level, 6 (SELECT-001).
 */
object ShowcaseFixture {
    /** STORE-SHOT-006: a weekday (Friday 4 December 2026) at 9:40 AM in New York. */
    val zone: ZoneId = ZoneId.of("America/New_York")
    val now: LocalDateTime = LocalDateTime.of(2026, 12, 4, 9, 40)
    val clock: Clock = Clock.fixed(now.atZone(zone).toInstant(), zone)
    val today: LocalDate = now.toLocalDate()

    /** WORD-002: the word list's fifteen levels, names and CEFR labels. */
    val levels: List<LevelInfo> = listOf(
        LevelInfo(1, "Everyday", "A1–B1", 4.2, 8.0),
        LevelInfo(2, "Solid", "B1", 3.8, 4.2),
        LevelInfo(3, "Confident", "B2", 3.4, 3.8),
        LevelInfo(4, "Articulate", "B2", 3.2, 3.4),
        LevelInfo(5, "Expressive", "B2", 3.0, 3.2),
        LevelInfo(6, "Eloquent", "C1", 2.8, 3.0),
        LevelInfo(7, "Polished", "C1", 2.6, 2.8),
        LevelInfo(8, "Refined", "C1", 2.4, 2.6),
        LevelInfo(9, "Cultivated", "C1", 2.2, 2.4),
        LevelInfo(10, "Erudite", "C2", 2.0, 2.2),
        LevelInfo(11, "Literary", "C2", 1.8, 2.0),
        LevelInfo(12, "Rare gems", "C2", 1.6, 1.8),
        LevelInfo(13, "Arcane", "C2", 1.4, 1.6),
        LevelInfo(14, "Scholarly", "C2+", 1.2, 1.4),
        LevelInfo(15, "Lexicographer", "C2+", 1.0, 1.2),
    )

    /** WORD-003: the word list's tags, in its order. */
    val tags: List<TagInfo> = listOf(
        topic("everyday", "Everyday"),
        topic("home", "Home"),
        topic("family", "Family"),
        topic("food", "Food"),
        topic("work", "Work"),
        topic("money", "Money"),
        topic("tech", "Tech"),
        topic("health", "Health"),
        topic("body", "Body"),
        topic("emotions", "Emotions"),
        topic("relationships", "Relationships"),
        topic("social", "Social"),
        topic("communication", "Communication"),
        topic("travel", "Travel"),
        topic("nature", "Nature"),
        topic("weather", "Weather"),
        topic("time", "Time"),
        topic("shopping", "Shopping"),
        topic("entertainment", "Entertainment"),
        topic("sports", "Sports"),
        topic("school", "School & learning"),
        topic("politics", "Politics"),
        topic("law", "Law"),
        topic("science", "Science"),
        topic("arts", "Arts"),
        TagInfo("casual", "Casual", TagGroup.REGISTER),
        TagInfo("formal", "Formal", TagGroup.REGISTER),
        TagInfo("written", "Written", TagGroup.REGISTER),
        TagInfo("slang", "Slang", TagGroup.REGISTER),
    )

    private fun topic(id: String, label: String) = TagInfo(id, label, TagGroup.TOPIC)

    /** PLACE-002: the topics as onboarding and Settings list them, by label. */
    val topics: List<TagInfo> = tags.filter { it.group == TagGroup.TOPIC }.sortedBy { it.label.lowercase() }

    /** PLACE-002: the user's daily contexts. */
    val contexts: List<String> = listOf("family", "social", "entertainment")

    /** STORE-SHOT-004, REVIEW-005: three words due. */
    const val REVIEW_DUE = 3

    // ---- Words, as in the bundled word list -------------------------------------------------

    /** The word of the day (level 6, the user's target level, SELECT-001). */
    val exuberant = Word(
        id = "exuberant",
        word = "exuberant",
        level = 6,
        zipf = 2.97,
        pos = "adjective",
        ipa = "ɪɡˈzuːbəɹənt",
        definition = "joyously unrestrained",
        otherDefinitions = listOf(
            "unrestrained, especially with regard to feelings",
            "produced or growing in extreme abundance",
        ),
        forms = emptyList(),
        examples = listOf(
            Example("The kids were exuberant on the first day of summer break.", listOf("family", "school")),
            Example("She's got an exuberant personality, never a dull dinner with her.", listOf("social")),
            Example("The garden is exuberant this year, everything's blooming.", listOf("nature")),
        ),
        usageTip = "Use for joyful, energetic people or moods; more positive than 'over the top'.",
        synonyms = listOf("ebullient", "high-spirited"),
        tags = listOf("emotions", "social", "casual"),
        placementEligible = true,
    )

    /** Today's practice word (TODAY-012), answered wrong. */
    val lackluster = Word(
        id = "lackluster",
        word = "lackluster",
        level = 6,
        zipf = 2.99,
        pos = "adjective",
        ipa = null,
        definition = "lacking brilliance or vitality",
        otherDefinitions = listOf("lacking luster or shine"),
        forms = emptyList(),
        examples = listOf(
            Example("The new season of that show was pretty lackluster.", listOf("entertainment")),
            Example("Our team's lackluster effort in the second half cost us the game.", listOf("sports")),
            Example("Sales were lackluster this quarter, so expect a tense meeting.", listOf("work", "money")),
        ),
        usageTip = "Use it for performances, efforts or results that are dull and unimpressive, not truly bad.",
        synonyms = listOf("lacklustre"),
        tags = listOf("entertainment", "work", "casual"),
        placementEligible = true,
    )

    /** Yesterday's word of the day, now in review (REVIEW-003). */
    val hospitable = Word(
        id = "hospitable",
        word = "hospitable",
        level = 6,
        zipf = 2.96,
        pos = "adjective",
        ipa = "hɑsˈpɪtəbl̩",
        definition = "friendly and generous toward guests or visitors",
        otherDefinitions = listOf(
            "disposed to treat guests and strangers with cordiality and generosity",
            "having an open mind",
        ),
        forms = emptyList(),
        examples = listOf(
            Example("Her family was so hospitable, they fed us three times.", listOf("family", "food")),
            Example("The locals were really hospitable when our car broke down.", listOf("travel")),
            Example("We try to be hospitable when new coworkers join.", listOf("work", "social")),
        ),
        usageTip = "Use for people who welcome guests warmly; it can also mean a place where life can survive.",
        synonyms = emptyList(),
        tags = listOf("social", "travel", "casual"),
        placementEligible = true,
    )

    /** A level-6 adjective known only by its stored snapshot fields, as quiz options use it. */
    private fun adjective(id: String, level: Int, definition: String) = Word(
        id = id,
        word = id,
        level = level,
        zipf = 3.0,
        pos = "adjective",
        ipa = null,
        definition = definition,
        otherDefinitions = emptyList(),
        forms = emptyList(),
        examples = emptyList(),
        usageTip = "",
        synonyms = emptyList(),
        tags = emptyList(),
        placementEligible = true,
    )

    private val monotonous = adjective("monotonous", 6, "tediously repetitious or lacking in variety")
    private val painstaking = adjective("painstaking", 6, "characterized by extreme care and great effort")
    private val resentful = adjective("resentful", 6, "full of or marked by resentment or indignant ill will")
    private val inquisitive = adjective("inquisitive", 6, "showing curiosity")
    private val mortified = adjective("mortified", 6, "extremely embarrassed or ashamed")
    private val brash = adjective("brash", 6, "offensively bold")
    private val elated = adjective("elated", 6, "exultantly proud and joyful; in high spirits")
    private val livid = adjective("livid", 6, "extremely angry; furious")

    // ---- Records and votes ------------------------------------------------------------------

    private fun at(date: LocalDate, hour: Int, minute: Int): Instant = date.atTime(hour, minute).atZone(zone).toInstant()

    private fun record(
        id: Long,
        date: LocalDate,
        word: Word,
        options: List<Word>,
        correct: Int,
        chosen: Int?,
        practice: Boolean = false,
        answered: Boolean = true,
    ): WordRecordEntity {
        val chosenAt = at(date, 9, 30)
        return WordRecordEntity(
            id = id,
            date = date,
            kind = if (practice) WordRecordKind.PRACTICE else WordRecordKind.DAILY,
            purpose = if (practice) Rules.practicePurpose(1) else Rules.PURPOSE_DAILY,
            wordId = word.id,
            word = word.word,
            pos = word.pos,
            wordLevel = word.level,
            definition = word.definition,
            options = options.map { it.snapshot() },
            correctOption = correct,
            chosenAt = chosenAt,
            traceId = id,
            answeredAt = if (answered) chosenAt.plusSeconds(60) else null,
            chosenOption = if (answered) chosen else null,
            correct = if (answered) chosen == correct else null,
        )
    }

    private fun vote(record: WordRecordEntity, up: Boolean, notRelevant: List<String> = emptyList(), source: String): VoteEntity {
        val at = record.answeredAt!!.plusSeconds(30)
        return VoteEntity(
            wordId = record.wordId,
            word = record.word,
            pos = record.pos,
            wordLevel = record.wordLevel,
            definition = record.definition,
            up = up,
            notRelevantTags = notRelevant,
            firstCastAt = at,
            lastChangedAt = at,
            source = source,
        )
    }

    /** Today's word of the day, answered correctly a few minutes ago (TODAY-003). */
    private val todayRecord = record(12, today, exuberant, listOf(monotonous, painstaking, exuberant, resentful), correct = 2, chosen = 2)

    /** Today's practice word (TODAY-012), answered wrong. */
    private val practiceRecord = record(13, today, lackluster, listOf(brash, elated, lackluster, livid), correct = 2, chosen = 0, practice = true)

    private val hospitableRecord = record(11, today.minusDays(1), hospitable, listOf(hospitable, monotonous, livid, painstaking), correct = 0, chosen = 0)
    private val inquisitiveRecord = record(10, today.minusDays(2), inquisitive, listOf(resentful, elated, brash, inquisitive), correct = 3, chosen = null)
    private val mortifiedRecord = record(9, today.minusDays(3), mortified, listOf(livid, mortified, monotonous, painstaking), correct = 1, chosen = 1)

    private val todayVote = vote(todayRecord, up = true, source = VoteSource.TODAY)
    private val practiceVote = vote(practiceRecord, up = false, notRelevant = listOf("work"), source = VoteSource.PRACTICE)

    // ---- Today (TODAY-001 to TODAY-012) -----------------------------------------------------

    /** STORE-SHOT-002: today's word as a quiz, before it is answered (TODAY-002). */
    val todayQuiz: WordUiState = WordUiState.Quiz(
        today,
        TodayCards.quiz(todayRecord.copy(answeredAt = null, chosenOption = null, correct = null)),
    )

    /** STORE-SHOT-001: the Today tab, its word revealed (TODAY-004), examples ranked for the user's contexts (TODAY-005). */
    val todayState: WordUiState = WordUiState.Revealed(
        today,
        TodayCards.card(todayRecord, exuberant, levels, tags, contexts),
    )

    /** TAG-001: the thumbs up on today's word. */
    val todayVoteRow: VoteRowUi = VoteRows.ui(todayVote, exuberant.tags, tags)

    /** TODAY-012: the practice word as a quiz. */
    val practiceQuiz: WordUiState = WordUiState.Quiz(
        today,
        TodayCards.quiz(practiceRecord.copy(answeredAt = null, chosenOption = null, correct = null)),
    )

    /** TODAY-012: the practice word revealed after a wrong answer (TODAY-003). */
    val practiceState: WordUiState = WordUiState.Revealed(
        today,
        TodayCards.card(practiceRecord, lackluster, levels, tags, contexts),
    )

    /** TAG-001, TAG-002: the thumbs down on the practice word, with "work" not relevant. */
    val practiceVoteRow: VoteRowUi = VoteRows.ui(practiceVote, lackluster.tags, tags)

    // ---- Onboarding and placement (PLACE-001 to PLACE-012) ----------------------------------

    /** PLACE-003, PLACE-008: question 8 of 20, at level 4. */
    val placementQuestion = PlacementQuestionUi(
        number = 8,
        total = Rules.PLACEMENT_QUESTIONS,
        word = "conspicuous",
        pos = "adjective",
        options = listOf(
            "completely free from dirt or contamination",
            "obvious to the eye or mind",
            "producing no result or effect",
            "strange and slightly frightening",
        ),
    )

    /** PLACE-009: placed at level 5 from 20 answers. */
    val placementResult = PlacementResultUi(
        placementId = 1,
        level = 5,
        levelDescription = "B2 · Expressive",
        tallies = listOf(
            LevelTally(3, 3, 3),
            LevelTally(4, 4, 4),
            LevelTally(5, 6, 5),
            LevelTally(6, 5, 2),
            LevelTally(7, 2, 0),
        ),
    )

    /** NOTIF-002: the reminder's default time, as en-US with the 12-hour clock shows it. */
    const val REMINDER_TIME = "9:00 AM"

    // ---- Review (REVIEW-001 to REVIEW-005) --------------------------------------------------

    /**
     * STORE-SHOT-004: the Review tab: today's word of the day (the Today shot's) right with a
     * thumbs up, today's practice word wrong with a thumbs down, and earlier words right and
     * "I don't know", unvoted.
     */
    val review: ReviewTabState by lazy {
        val history = listOf(
            HistoryItem(practiceRecord, practiceVote),
            HistoryItem(todayRecord, todayVote),
            HistoryItem(hospitableRecord, null),
            HistoryItem(inquisitiveRecord, null),
            HistoryItem(mortifiedRecord, null),
        )
        ReviewTabState(ReviewButton.Due(REVIEW_DUE), ReviewModels.groupByDate(history), levels.associateBy { it.level })
    }

    /** REVIEW-001: nothing answered yet. */
    val reviewEmpty = ReviewTabState(ReviewButton.NothingYet, emptyList(), levels.associateBy { it.level })

    private fun reviewState(word: Word, box: Int, due: LocalDate, entered: LocalDate) = ReviewStateEntity(
        wordId = word.id,
        word = word.word,
        pos = word.pos,
        wordLevel = word.level,
        definition = word.definition,
        box = box,
        dueDate = due,
        enteredDate = entered,
    )

    /** REVIEW-004: the three due words, each with fresh distractors. */
    private val reviewQuestions = listOf(
        ReviewQuestion(
            reviewState(hospitable, box = 1, due = today, entered = today.minusDays(1)),
            Quiz(hospitable, listOf(resentful, hospitable, monotonous, brash), correctIndex = 1),
        ),
        ReviewQuestion(
            reviewState(inquisitive, box = 1, due = today, entered = today.minusDays(2)),
            Quiz(inquisitive, listOf(painstaking, livid, inquisitive, elated), correctIndex = 2),
        ),
        ReviewQuestion(
            reviewState(mortified, box = 2, due = today, entered = today.minusDays(6)),
            Quiz(mortified, listOf(mortified, brash, resentful, monotonous), correctIndex = 0),
        ),
    )

    /** REVIEW-004: the first due word, not answered yet. */
    val reviewSession = ReviewSessionState(reviewQuestions)

    /** REVIEW-004: the first due word answered right: box 1 to 2, next due in 3 days. */
    val reviewSessionAnswered = ReviewSessionState(
        reviewQuestions,
        feedback = ReviewFeedback(1, ReviewOutcome(correct = true, boxBefore = 1, boxAfter = 2, dueAfter = today.plusDays(3))),
        asked = 1,
        right = 1,
    )

    /** REVIEW-004: the session's end, "2 of 3 right". */
    val reviewSessionDone = ReviewSessionState(reviewQuestions, index = reviewQuestions.size, asked = 3, right = 2)

    /** REVIEW-002: yesterday's word, reviewed right this morning. */
    val wordDetail = WordDetailState(
        date = hospitableRecord.date,
        card = TodayCards.card(hospitableRecord, hospitable, levels, tags, contexts),
        reviewState = reviewState(hospitable, box = 2, due = today.plusDays(3), entered = today.minusDays(1)),
        reviewAnswers = listOf(
            ReviewAnswerEntity(
                id = 1,
                wordId = hospitable.id,
                date = today,
                answeredAt = at(today, 9, 35),
                options = reviewQuestions[0].quiz.options.map { it.snapshot() },
                correctOption = 1,
                chosenOption = 1,
                correct = true,
                boxBefore = 1,
                boxAfter = 2,
                dueAfter = today.plusDays(3),
            ),
        ),
    )

    // ---- How it works (WHY-001 to WHY-006) -------------------------------------------------

    /**
     * TAG-003: the counted votes per tag, as up and down counts: the showcase user's thumbs up
     * lean towards emotions, social and casual words; "work" was marked not relevant twice.
     */
    private val voteCounts: Map<String, Pair<Int, Int>> = mapOf(
        "casual" to (4 to 0),
        "emotions" to (3 to 0),
        "social" to (2 to 0),
        "entertainment" to (2 to 0),
        "family" to (1 to 0),
        "travel" to (1 to 0),
        "sports" to (0 to 1),
        "money" to (0 to 1),
        "work" to (0 to 2),
    )

    /** TAG-003: each voted tag's weight, by the app's own formula. */
    private val tagWeights: Map<String, Double> =
        voteCounts.mapValues { (_, c) -> TagWeights.weight(c.first, c.second) }

    /** WHY-004: every tag, heaviest first (ties by label). */
    val tagWeightsState = TagWeightsState(
        rows = tags.map { tag ->
            val (ups, downs) = voteCounts[tag.id] ?: (0 to 0)
            TagWeightRow(tag, TagWeights.weight(ups, downs), ups, downs)
        }.sortedWith(compareByDescending<TagWeightRow> { it.weight }.thenBy { it.tag.label }),
        resetAt = null,
    )

    /** SELECT-004: the level-6 pool words the trace lists, with their tags, as in the word list. */
    private val traceWords: List<Pair<String, List<String>>> = listOf(
        "exuberant" to listOf("emotions", "social", "casual"),
        "brash" to listOf("social", "casual"),
        "bossy" to listOf("family", "social", "casual"),
        "elated" to listOf("emotions", "casual"),
        "perky" to listOf("emotions", "casual"),
        "exasperated" to listOf("emotions", "casual"),
        "melodramatic" to listOf("emotions", "entertainment", "casual"),
        "empathetic" to listOf("emotions", "relationships", "casual"),
        "apologetic" to listOf("communication", "emotions", "casual"),
        "mesmerizing" to listOf("entertainment", "arts", "casual"),
    )

    /** SELECT-009: the pool's score sum and size, for the probabilities and the facts. */
    private const val POOL_SIZE = 536
    private const val SCORE_SUM = 512.3718

    /**
     * WHY-003, SELECT-004: the candidates of today's trace, scored by the SELECT-004 formula
     * from the weights above (levelFit 1 at the target level, novelty 1 for words never shown),
     * highest first.
     */
    private val traceCandidates: List<TraceCandidateEntity> = traceWords
        .map { (word, wordTags) ->
            val uses = wordTags.map { TagWeightUse(it, tagWeights[it] ?: 1.0) }
            val tagFactor = Math.pow(uses.fold(1.0) { acc, u -> acc * u.weight }, 1.0 / uses.size)
            Triple(word, uses, tagFactor)
        }
        .sortedWith(compareByDescending<Triple<String, List<TagWeightUse>, Double>> { it.third }.thenBy { it.first })
        .mapIndexed { index, (word, uses, tagFactor) ->
            TraceCandidateEntity(
                id = index + 1L,
                traceId = 12,
                poolRank = index + 1,
                wordId = word,
                word = word,
                pos = "adjective",
                wordLevel = 6,
                definition = "",
                levelFit = 1.0,
                tags = uses,
                tagFactor = tagFactor,
                noveltyFactor = 1.0,
                score = tagFactor,
                probability = tagFactor / SCORE_SUM,
                chosen = word == exuberant.id,
            )
        }

    /** WHY-003: why "exuberant" was today's word. */
    val trace: TraceState = TraceState.Shown(
        trace = SelectionTraceEntity(
            id = 12,
            date = today,
            purpose = Rules.PURPOSE_DAILY,
            at = at(today, 0, 1),
            algorithmVersion = Rules.SELECTION_ALGORITHM_VERSION,
            level = 5,
            levelScore = 5.3,
            targetLevel = 6,
            rangeMin = 5,
            rangeMax = 7,
            poolSize = POOL_SIZE,
            poolExhausted = false,
            seed = 7_340_215_118_902_331_457L,
            r = 0.218406,
            scoreSum = SCORE_SUM,
            tagWeights = tagWeights,
            chosenWordId = exuberant.id,
            chosenWord = exuberant.word,
            chosenPos = exuberant.pos,
            chosenLevel = exuberant.level,
            chosenDefinition = exuberant.definition,
        ),
        candidates = traceCandidates,
        tagLabels = tags.associate { it.id to it.label },
    )

    // ---- Settings (SETTINGS-001 to SETTINGS-009) -------------------------------------------

    /** SETTINGS-001: the Settings tab, its subtitles formatted as en-US shows them (SETTINGS-008). */
    val settings = SettingsUiState(
        reminderEnabled = true,
        reminderTime = "9:00 AM",
        notificationsBlocked = false,
        contexts = "Entertainment, Family, Social",
        level = "Level 5 · B2",
        tagReset = "Every tag at equal weight until you vote",
        versionName = VERSION_NAME,
    )

    /** TAG-001: yesterday's word has no vote yet. */
    val wordDetailVoteRow: VoteRowUi = VoteRows.ui(null, hospitable.tags, tags)

    /** SETTINGS-009: the bundled word list's version, licence and attribution, as seeded. */
    val datasetInfo = DatasetInfoEntity(
        datasetVersion = "2026.12.04",
        schemaVersion = 1,
        license = "CC BY-SA 4.0",
        attribution = listOf(
            "wordfreq · CC BY-SA 4.0 · Word frequencies (Zipf scale, wordfreq 3.1.1 by Robyn Speer) used to assign levels. · https://github.com/rspeer/wordfreq",
            "Open English WordNet 2024 · CC BY 4.0 · Definitions, parts of speech, synonyms, word forms and pronunciations; some definitions edited. · https://github.com/globalwordnet/english-wordnet",
            "Princeton WordNet 3.0 · WordNet 3.0 License · Open English WordNet is derived from Princeton WordNet. WordNet 3.0 Copyright 2006 by Princeton University. · https://wordnet.princeton.edu/",
            "English Wiktionary · CC BY-SA 4.0 · Informal, colloquial and slang labels, extracted by Kaikki.org (wiktextract), used to move spoken words to easier levels. · https://en.wiktionary.org/",
        ),
    )

    /** SETTINGS-009: the version the About screen shows. */
    const val VERSION_NAME = "0.1.0"

    // ---- Backup (BACKUP-003 to BACKUP-008) -------------------------------------------------

    /** BACKUP-006: a backup made on the user's old phone last night. */
    val backupPreview = BackupPreview(
        exportedAt = at(today.minusDays(1), 21, 15),
        appVersion = VERSION_NAME,
        level = 5,
        levelLabel = "Level 5 · B2 · Expressive",
        days = 64,
        practiceWords = 11,
        votes = 23,
        reviewWords = 48,
        unmatchedWords = 0,
    )

    // ---- Progress (PROG-001 to PROG-006) ----------------------------------------------------

    /**
     * STORE-SHOT-005: level 5 (score 5.3) after a placement at level 4 two months ago and one
     * step up since, a 12-day streak (longest 21), 48 words learned, accuracy for levels 4 to 6.
     * The chart points come from level events through ProgressMath, as in the app (PROG-003).
     */
    val progress: ProgressTabState by lazy {
        val events = listOf(
            LevelEventPoint(today.minusDays(60), LevelEventSource.PLACEMENT, levelBefore = 3, levelAfter = 4),
            LevelEventPoint(today.minusDays(40), LevelEventSource.DAILY, levelBefore = 4, levelAfter = 4),
            LevelEventPoint(today.minusDays(23), LevelEventSource.DAILY, levelBefore = 4, levelAfter = 5),
        )
        ProgressTabState(
            stats = ProgressStats(
                level = 5,
                levelScore = 5.3,
                nextChangeDate = null,
                currentStreak = 12,
                longestStreak = 21,
                wordsLearned = 48,
                mastered = 9,
                dueForReview = REVIEW_DUE,
                accuracy = listOf(AccuracyRow(4, 14, 13), AccuracyRow(5, 25, 19), AccuracyRow(6, 9, 5)),
                levelPoints = ProgressMath.levelPoints(events, currentLevel = 5, today = today),
            ),
            levels = levels.associateBy { it.level },
        )
    }
}
