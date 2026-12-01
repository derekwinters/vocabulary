package com.derekwinters.vocabulary.ui.why

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.derekwinters.vocabulary.ui.common.vocabularyApp
import com.derekwinters.vocabulary.ui.destination

/** WHY-001 to WHY-006: "How it works" and its pages, each full-window (HOME-004). */
fun NavGraphBuilder.whyGraph(navController: NavController, slidePx: Int) {
    val back: () -> Unit = { navController.popBackStack() }
    destination(WhyRoutes.HOME, slidePx) {
        HowItWorksScreen(onOpen = { navController.navigate(it) }, onBack = back)
    }
    destination(WhyRoutes.WORD_CHOICES, slidePx) {
        WordChoicesScreen(vocabularyApp().repository, onOpenTrace = { navController.navigate(WhyRoutes.trace(it)) }, onBack = back)
    }
    destination(
        WhyRoutes.TRACE,
        slidePx,
        arguments = listOf(navArgument(WhyRoutes.TRACE_ARG) { type = NavType.LongType }),
    ) { entry ->
        val traceId = entry.arguments?.getLong(WhyRoutes.TRACE_ARG) ?: -1L
        TraceScreen(vocabularyApp().repository, traceId, onBack = back)
    }
    destination(WhyRoutes.TAG_WEIGHTS, slidePx) {
        val app = vocabularyApp()
        TagWeightsScreen(app.repository, app.clock, onOpenTag = { navController.navigate(WhyRoutes.tagVotes(it)) }, onBack = back)
    }
    destination(
        WhyRoutes.TAG_VOTES,
        slidePx,
        arguments = listOf(navArgument(WhyRoutes.TAG_ARG) { type = NavType.StringType }),
    ) { entry ->
        val app = vocabularyApp()
        TagVotesScreen(app.repository, app.clock, entry.arguments?.getString(WhyRoutes.TAG_ARG).orEmpty(), onBack = back)
    }
    destination(WhyRoutes.LEVEL_HISTORY, slidePx) {
        val app = vocabularyApp()
        LevelHistoryScreen(app.repository, app.clock, onBack = back)
    }
    destination(WhyRoutes.PLACEMENTS, slidePx) {
        val app = vocabularyApp()
        PlacementsScreen(app.repository, app.clock, onOpenPlacement = { navController.navigate(WhyRoutes.placement(it)) }, onBack = back)
    }
    destination(
        WhyRoutes.PLACEMENT,
        slidePx,
        arguments = listOf(navArgument(WhyRoutes.PLACEMENT_ARG) { type = NavType.LongType }),
    ) { entry ->
        val app = vocabularyApp()
        PlacementDetailScreen(app.repository, app.clock, entry.arguments?.getLong(WhyRoutes.PLACEMENT_ARG) ?: -1L, onBack = back)
    }
    destination(WhyRoutes.RULES, slidePx) { RulesScreen(onBack = back) }
}
