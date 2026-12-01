package com.derekwinters.vocabulary.ui.review

import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.derekwinters.vocabulary.ui.destination

/** The Review tab's full-window screens (HOME-004). */
object ReviewRoutes {
    /** REVIEW-004. */
    const val SESSION = "review/session"

    /** REVIEW-002. */
    const val WORD = "review/word/{recordId}"

    const val RECORD_ID = "recordId"

    /** WHY-002: How it works' trace screen, registered by its own screens when they exist. */
    const val WHY_TRACE = "why/trace/{traceId}"

    fun word(recordId: Long): String = "review/word/$recordId"

    fun whyTrace(traceId: Long): String = "why/trace/$traceId"
}

/**
 * REVIEW-002, REVIEW-004: the word detail and the review session, each a full-window screen with
 * the shared motion (HOME-005). Back returns to the Review tab (HOME-004).
 */
fun NavGraphBuilder.reviewScreens(nav: NavHostController, slidePx: Int) {
    destination(ReviewRoutes.SESSION, slidePx) {
        ReviewSessionRoute(onClose = { nav.popBackStack() })
    }
    destination(
        ReviewRoutes.WORD,
        slidePx,
        arguments = listOf(navArgument(ReviewRoutes.RECORD_ID) { type = NavType.LongType }),
    ) { entry ->
        val recordId = entry.arguments?.getLong(ReviewRoutes.RECORD_ID) ?: 0L
        // WHY-002: "Why this word?" only while the trace screen is part of the graph.
        val whyAvailable = remember(nav) { nav.graph.findNode(ReviewRoutes.WHY_TRACE) != null }
        WordDetailRoute(
            recordId = recordId,
            onBack = { nav.popBackStack() },
            onOpenWhy = if (whyAvailable) { traceId -> nav.navigate(ReviewRoutes.whyTrace(traceId)) } else null,
        )
    }
}
