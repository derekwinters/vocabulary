package com.derekwinters.vocabulary.rules

/**
 * Every number the app's decisions rest on, in one place. The algorithms read them from here, and
 * so does "The rules" page (WHY-006 invariant: its numbers are never typed into strings).
 */
object Rules {
    /** WORD-002: the level scale. */
    const val MIN_LEVEL = 1
    const val MAX_LEVEL = 10

    /** PLACE-010: skipping the placement test, and the level before any placement. */
    const val SKIP_LEVEL = 4

    /** NOTIF-002: the reminder's default time, minutes after local midnight (09:00). */
    const val DEFAULT_REMINDER_MINUTE_OF_DAY = 9 * 60

    fun clampLevel(level: Int): Int = level.coerceIn(MIN_LEVEL, MAX_LEVEL)
}
