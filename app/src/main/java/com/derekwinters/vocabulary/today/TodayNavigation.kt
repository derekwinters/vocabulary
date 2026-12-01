package com.derekwinters.vocabulary.today

import androidx.navigation.NavHostController

/** The routes the Today tab opens. */
object TodayRoutes {
    /** TODAY-012, HOME-004: the full-window practice screen. */
    const val PRACTICE = "practice"

    /**
     * WHY-002: a word's selection trace (WHY-003), at `why/trace/{traceId}`. The How it works
     * screens register that destination; Today only navigates to it.
     */
    fun whyTrace(traceId: Long): String = "why/trace/$traceId"
}

/**
 * Navigates to [route] when the graph has a destination for it, and returns whether it did. A
 * route not registered (yet) is ignored instead of throwing, so a button can never crash the app.
 */
fun NavHostController.navigateIfPresent(route: String): Boolean = try {
    navigate(route) { launchSingleTop = true }
    true
} catch (e: IllegalArgumentException) {
    false
}
