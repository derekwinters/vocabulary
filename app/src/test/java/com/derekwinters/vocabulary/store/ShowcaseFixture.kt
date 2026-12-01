package com.derekwinters.vocabulary.store

import com.derekwinters.vocabulary.ui.settings.SettingsUiState
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * STORE-SHOT-006: the showcase data behind every store shot, built straight into each screen's
 * state. No database, no `VocabularyApp`, no randomness: the time is a fixed clock
 * (CORE-CLOCK-001) and every value is written out here, so the same commit always draws the same
 * pixels. Each tab's showcase state is added here with its screen; the tabs not built yet are
 * still placeholders (HOME-001).
 */
object ShowcaseFixture {
    /** STORE-SHOT-006: a weekday (Friday 4 December 2026) at 9:40 AM in New York. */
    val zone: ZoneId = ZoneId.of("America/New_York")
    val now: LocalDateTime = LocalDateTime.of(2026, 12, 4, 9, 40)
    val clock: Clock = Clock.fixed(now.atZone(zone).toInstant(), zone)
    val today: LocalDate = now.toLocalDate()

    /** STORE-SHOT-004: the Settings tab, its subtitles formatted as en-US shows them (SETTINGS-008). */
    val settings = SettingsUiState(
        reminderEnabled = true,
        reminderTime = "9:00 AM",
        notificationsBlocked = false,
        contexts = "Family, Food, Work",
        level = "Level 6 · B2",
        tagReset = "Every tag at equal weight until you vote",
        versionName = "0.1.0",
    )
}
