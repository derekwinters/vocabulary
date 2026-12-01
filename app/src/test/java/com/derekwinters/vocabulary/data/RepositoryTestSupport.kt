package com.derekwinters.vocabulary.data

import com.derekwinters.vocabulary.words.DatasetLimits
import com.derekwinters.vocabulary.words.WordFixtures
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
