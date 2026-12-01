package com.derekwinters.vocabulary.data

import com.derekwinters.vocabulary.words.DatasetLimits
import com.derekwinters.vocabulary.words.WordFixtures
import org.junit.rules.ExternalResource
import org.junit.rules.TestRule
import org.robolectric.RuntimeEnvironment
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** A clock the tests can move (CORE-CLOCK-001: tests replace the app clock). */
class MutableClock(var current: Instant, private val zoneId: ZoneId) : Clock() {
    override fun getZone(): ZoneId = zoneId

    override fun withZone(zone: ZoneId): Clock = MutableClock(current, zone)

    override fun instant(): Instant = current

    fun set(local: LocalDateTime) {
        current = local.atZone(zoneId).toInstant()
    }

    fun plusDays(days: Long) {
        current = current.plusSeconds(days * 86_400)
    }
}

object RepositoryTestSupport {
    val zone: ZoneId = ZoneId.of("America/New_York")

    /** Friday 4 December 2026, 9:40 AM in New York. */
    fun clock(): MutableClock = MutableClock(LocalDateTime.of(2026, 12, 4, 9, 40).atZone(zone).toInstant(), zone)

    fun database(): AppDatabase = AppDatabase.inMemory(RuntimeEnvironment.getApplication())

    /**
     * Closes [db] once everything inside this rule has finished. Compose screen tests declare it
     * with `@get:Rule(order = OUTSIDE_COMPOSE_RULE)` so it wraps the compose rule: the activity is
     * destroyed and its ViewModels' coroutines (Room flows, writes) are cancelled before the
     * database closes. An `@After` close runs inside the compose rule, while those coroutines
     * still use the database, and their failure leaks into the next test.
     */
    fun closeAfterTest(db: AppDatabase): TestRule = object : ExternalResource() {
        override fun after() = db.close()
    }

    /** A rule order outside every rule with the default order (JUnit's `Rule.DEFAULT_ORDER`, -1). */
    const val OUTSIDE_COMPOSE_RULE = -2

    fun repository(
        db: AppDatabase,
        clock: Clock = clock(),
        json: String = WordFixtures.text,
        strict: Boolean = true,
        limits: DatasetLimits = WordFixtures.LIMITS,
        installId: String = "install-1",
    ): VocabularyRepository = VocabularyRepository(
        db = db,
        clock = clock,
        datasetText = { json },
        strictDataset = strict,
        datasetLimits = limits,
        newInstallId = { installId },
    )
}
