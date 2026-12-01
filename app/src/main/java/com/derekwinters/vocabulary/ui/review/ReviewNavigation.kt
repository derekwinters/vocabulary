package com.derekwinters.vocabulary.ui.review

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

    fun word(recordId: Long): String = "review/word/$recordId"
}

/**
 * REVIEW-002, REVIEW-004: the word detail and the review session, each a full-window screen with
 * the shared motion (HOME-005). Back returns to the Review tab (HOME-004). [onWhy] opens a
 * word's selection trace (WHY-002), the same as Today's.
 */
fun NavGraphBuilder.reviewScreens(nav: NavHostController, slidePx: Int, onWhy: (traceId: Long) -> Unit) {
    destination(ReviewRoutes.SESSION, slidePx) {
        ReviewSessionRoute(onClose = { nav.popBackStack() })
    }
    destination(
        ReviewRoutes.WORD,
        slidePx,
        arguments = listOf(navArgument(ReviewRoutes.RECORD_ID) { type = NavType.LongType }),
    ) { entry ->
        val recordId = entry.arguments?.getLong(ReviewRoutes.RECORD_ID) ?: 0L
        WordDetailRoute(recordId = recordId, onBack = { nav.popBackStack() }, onWhy = onWhy)
    }
}
