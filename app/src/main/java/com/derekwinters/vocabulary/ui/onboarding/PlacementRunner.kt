package com.derekwinters.vocabulary.ui.onboarding

import com.derekwinters.vocabulary.data.PlacementEntity
import com.derekwinters.vocabulary.data.PlacementSource
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.placement.LevelTally
import com.derekwinters.vocabulary.placement.PlacementAnswer
import com.derekwinters.vocabulary.placement.PlacementEstimator
import com.derekwinters.vocabulary.placement.PlacementQuestion
import com.derekwinters.vocabulary.placement.PlacementSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** PLACE-003, PLACE-008: one question as the test screen shows it. */
data class PlacementQuestionUi(
    val number: Int,
    val total: Int,
    val word: String,
    val pos: String,
    /** The four definitions, in shown order. */
    val options: List<String>,
)

/** PLACE-009: a stored placement test's result as the result screen shows it. */
data class PlacementResultUi(
    val placementId: Long,
    val level: Int,
    /** WORD-012: the level's CEFR label and name, e.g. "B2 · Articulate"; null if unknown. */
    val levelDescription: String?,
    /** Every level asked, ascending, with asked, correct and accuracy. */
    val tallies: List<LevelTally>,
)

/**
 * PLACE-005 to PLACE-008, PLACE-012: one run of the placement test, shared by onboarding and the
 * retake. The [PlacementSession] stays in memory until [finish]; [discard] drops it and nothing is
 * stored (PLACE-008, "Stopping a retake changes nothing").
 */
class PlacementRunner(private val repository: VocabularyRepository) {
    private var session: PlacementSession? = null

    val isRunning: Boolean get() = session != null

    /** PLACE-005, PLACE-006: starts a new test; returns its first question. */
    suspend fun start(): PlacementQuestionUi {
        val started = withContext(Dispatchers.Default) { repository.startPlacement() }
        session = started
        return ui(checkNotNull(started.current), started.questionCount)
    }

    /**
     * PLACE-005, PLACE-007: answers the current question with option [chosenOption] (0..3), or
     * null for "I don't know". Returns the next question, or null when that was the last.
     */
    suspend fun answer(chosenOption: Int?): PlacementQuestionUi? {
        val running = checkNotNull(session) { "no test is running" }
        return withContext(Dispatchers.Default) {
            running.answer(chosenOption)
            running.current?.let { ui(it, running.questionCount) }
        }
    }

    /** PLACE-009, PLACE-011, PLACE-013: stores the finished test with [source] and returns its result. */
    suspend fun finish(source: String): PlacementResultUi {
        val running = checkNotNull(session) { "no test is running" }
        check(running.isFinished) { "the test is not finished" }
        val placement = repository.finishPlacement(running, source)
        session = null
        return PlacementResults.load(repository, placement)
    }

    /** PLACE-008, PLACE-012: drops the test; nothing is stored. */
    fun discard() {
        session = null
    }

    private fun ui(question: PlacementQuestion, total: Int) = PlacementQuestionUi(
        number = question.number,
        total = total,
        word = question.quiz.word.word,
        pos = question.quiz.word.pos,
        options = question.quiz.options.map { it.definition },
    )
}

/** PLACE-009: builds a result screen from a stored placement record (PLACE-013). */
object PlacementResults {

    suspend fun load(repository: VocabularyRepository, placement: PlacementEntity): PlacementResultUi {
        val questions = repository.placementQuestions(placement.id)
        val tallies = PlacementEstimator.tallies(questions.map { PlacementAnswer(it.askedLevel, it.correct) })
        val info = repository.levelInfos().firstOrNull { it.level == placement.placedLevel }
        return PlacementResultUi(
            placementId = placement.id,
            level = placement.placedLevel,
            levelDescription = info?.let { "${it.cefr} · ${it.name}" },
            tallies = tallies,
        )
    }

    /** The newest placement record's result when it is a taken test; null when none or skipped. */
    suspend fun latestTest(repository: VocabularyRepository): PlacementResultUi? {
        repository.prepare()
        val latest = repository.placements.first().firstOrNull() ?: return null
        if (latest.source == PlacementSource.SKIPPED) return null
        return load(repository, latest)
    }
}
