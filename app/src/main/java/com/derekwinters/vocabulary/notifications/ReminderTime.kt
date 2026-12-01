package com.derekwinters.vocabulary.notifications

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * NOTIF-003: the next local date-time strictly after [now] at the reminder time [minuteOfDay]
 * (minutes after local midnight, 0..1439) in [zone].
 *
 * The time is local wall-clock time, so 09:00 stays 09:00 in whatever zone is passed. On a day
 * where the time does not exist (a daylight saving gap) the result is the first instant after the
 * gap; on a day where it happens twice (an overlap) it is the first occurrence, and once that has
 * passed the next one is tomorrow's, never the second occurrence.
 */
fun nextTriggerTime(now: Instant, zone: ZoneId, minuteOfDay: Int): ZonedDateTime {
    require(minuteOfDay in 0 until MINUTES_PER_DAY) { "minuteOfDay out of range: $minuteOfDay" }
    val time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
    var date = now.atZone(zone).toLocalDate()
    // Today, else tomorrow; a third day only if both of those somehow fall at or before now.
    repeat(3) {
        val candidate = occurrence(date, time, zone)
        if (candidate.toInstant().isAfter(now)) return candidate
        date = date.plusDays(1)
    }
    return occurrence(date, time, zone)
}

private const val MINUTES_PER_DAY = 24 * 60

private fun occurrence(date: LocalDate, time: LocalTime, zone: ZoneId): ZonedDateTime {
    val local = LocalDateTime.of(date, time)
    val rules = zone.rules
    val offsets = rules.getValidOffsets(local)
    if (offsets.isEmpty()) {
        // Gap: the transition instant is the first instant after it.
        val transition = checkNotNull(rules.getTransition(local)) { "no transition for a gap at $local in $zone" }
        return transition.instant.atZone(zone)
    }
    // One offset, or an overlap, where ofLocal with no preferred offset keeps the earlier one:
    // the first occurrence.
    return ZonedDateTime.ofLocal(local, zone, null)
}
