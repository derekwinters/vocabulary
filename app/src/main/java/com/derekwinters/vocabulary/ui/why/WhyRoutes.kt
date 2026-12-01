package com.derekwinters.vocabulary.ui.why

import android.net.Uri
import com.derekwinters.vocabulary.ui.onboarding.PlacementRecordRoute

/** "How it works" and its pages (WHY-001 to WHY-006), each a full-window screen (HOME-004). */
object WhyRoutes {
    const val HOME = "why"
    const val WORD_CHOICES = "why/choices"

    /** WHY-002, WHY-003: one selection trace; "Why this word?" opens [trace]. */
    const val TRACE = "why/trace/{traceId}"
    const val TRACE_ARG = "traceId"
    const val TAG_WEIGHTS = "why/tags"
    const val TAG_VOTES = "why/tags/{tagId}"
    const val TAG_ARG = "tagId"
    const val LEVEL_HISTORY = "why/levels"
    const val PLACEMENTS = "why/placements"
    /** WHY-005: one placement record, at the route the placement result links to (PLACE-009). */
    const val PLACEMENT = PlacementRecordRoute.PATTERN
    const val PLACEMENT_ARG = "placementId"
    const val RULES = "why/rules"

    /** The route of the trace with id [traceId] (WHY-002). */
    fun trace(traceId: Long): String = "why/trace/$traceId"

    fun tagVotes(tagId: String): String = "why/tags/${Uri.encode(tagId)}"

    fun placement(placementId: Long): String = PlacementRecordRoute.of(placementId)
}
