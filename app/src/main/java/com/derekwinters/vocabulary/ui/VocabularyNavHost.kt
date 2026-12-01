package com.derekwinters.vocabulary.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.derekwinters.vocabulary.today.TodayRoute
import com.derekwinters.vocabulary.today.TodayRoutes
import com.derekwinters.vocabulary.today.navigateIfPresent
import com.derekwinters.vocabulary.today.practiceDestination
import com.derekwinters.vocabulary.ui.backup.backupGraph
import com.derekwinters.vocabulary.ui.common.PlaceholderScreen
import com.derekwinters.vocabulary.ui.onboarding.placementGraph
import com.derekwinters.vocabulary.ui.review.ReviewRoutes
import com.derekwinters.vocabulary.ui.review.ReviewTab
import com.derekwinters.vocabulary.ui.review.rememberReviewDueCount
import com.derekwinters.vocabulary.ui.review.reviewScreens
import com.derekwinters.vocabulary.ui.settings.SettingsRoute
import com.derekwinters.vocabulary.ui.settings.openFromSettings
import com.derekwinters.vocabulary.ui.settings.settingsGraph
import com.derekwinters.vocabulary.ui.why.whyGraph

object Routes {
    const val TODAY = "today"
    const val REVIEW = "review"
    const val PROGRESS = "progress"
    const val SETTINGS = "settings"
}

/**
 * The screens [VocabularyNavHost] shows, each given only its navigation callbacks. [AppScreens]
 * is the app's own; the navigation tests pass their own, so they run without the database.
 */
interface VocabularyScreens {
    /** [onPractice] opens practice (TODAY-012); [onWhy] a word's selection trace (WHY-002). */
    @Composable fun Today(onPractice: () -> Unit, onWhy: (traceId: Long) -> Unit)

    /** REVIEW-001; [navigate] opens a full-window screen by route (HOME-004). */
    @Composable fun Review(navigate: (route: String) -> Unit)

    /** REVIEW-005: the due count on the Review bar item's badge. */
    @Composable fun reviewDueCount(): Int

    @Composable fun Progress()

    /** [onOpen] opens a full-window screen by route (SETTINGS-001). */
    @Composable fun Settings(onOpen: (route: String) -> Unit)
}

/**
 * The app's screens. A tab not yet built is a titled placeholder; Today's title is the app's name
 * and every other tab's its label (HOME-003).
 */
object AppScreens : VocabularyScreens {
    @Composable
    override fun Today(onPractice: () -> Unit, onWhy: (traceId: Long) -> Unit) = TodayRoute(onPractice, onWhy)

    @Composable
    override fun Review(navigate: (route: String) -> Unit) = ReviewTab(
        onStartReview = { navigate(ReviewRoutes.SESSION) },
        onOpenWord = { navigate(ReviewRoutes.word(it)) },
    )

    @Composable
    override fun reviewDueCount(): Int = rememberReviewDueCount()

    @Composable
    override fun Progress() = PlaceholderScreen(TopTab.PROGRESS.label)

    @Composable
    override fun Settings(onOpen: (route: String) -> Unit) = SettingsRoute(onOpen)
}

/**
 * HOME-002: opens [tab] the standard bottom-bar way: everything above Today is popped (its state
 * saved), so Back from any tab returns to Today and tabs never stack; the tab's own saved state
 * is restored; and re-selecting the shown tab opens no second copy.
 */
fun NavHostController.navigateToTab(tab: TopTab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** HOME-005: [NavMotion.SLIDE] in this window's pixels. */
@Composable
private fun slidePx(): Int = with(LocalDensity.current) { NavMotion.SLIDE.roundToPx() }

/** A value kept across recompositions that is only ever read where it is written. */
private class Kept<T>(var value: T)

/**
 * HOME-001: the bar under the top-level screens ([selected] is the shown tab, or null for a
 * screen opened above one, which has no bar). The bar is drawn once, here, outside the screens,
 * so a tab switch never moves or fades it (HOME-005 second invariant); it leaves and returns with
 * the shared axis X motion of the tab screen it belongs to (HOME-005).
 *
 * [content] fills the whole window, so it never changes height when the bar goes, and is handed
 * the padding a tab screen reserves for the bar ([TabPane]), kept while the bar is away.
 */
@Composable
fun BarScaffold(
    selected: TopTab?,
    onSelect: (TopTab) -> Unit,
    reviewDueCount: Int = 0,
    content: @Composable (tabPadding: PaddingValues) -> Unit,
) {
    val slide = slidePx()
    // While leaving, the bar still shows the tab it left from.
    val lastTab = remember { Kept(selected ?: TopTab.TODAY) }
    if (selected != null) lastTab.value = selected
    val barHeight = remember { Kept(0.dp) }
    Scaffold(
        bottomBar = {
            AnimatedVisibility(
                visible = selected != null,
                // The bar only ever leaves forward into a full-window screen and returns by Back.
                enter = NavMotion.SHARED_AXIS_BACK.enter(slide),
                exit = NavMotion.SHARED_AXIS_FORWARD.exit(slide),
            ) {
                VocabularyBottomBar(selected ?: lastTab.value, onSelect, reviewDueCount)
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        val bottom: Dp = padding.calculateBottomPadding()
        if (bottom > 0.dp) barHeight.value = bottom
        content(PaddingValues(bottom = barHeight.value))
    }
}

/**
 * HOME-001: a top-level screen inside [BarScaffold], kept clear of the bar by [tabPadding]. The
 * screen handles its own system-bar insets; only what the bar covers is consumed.
 */
@Composable
fun TabPane(tabPadding: PaddingValues, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(tabPadding).consumeWindowInsets(tabPadding)) { content() }
}

/**
 * HOME-001: one top-level screen with the bar, standing still. The store shots draw their tab
 * screens through this, the same frame and bar the navigation host draws.
 */
@Composable
fun TabScaffold(
    selected: TopTab,
    onSelect: (TopTab) -> Unit,
    reviewDueCount: Int = 0,
    content: @Composable () -> Unit,
) {
    BarScaffold(selected, onSelect, reviewDueCount) { tabPadding -> TabPane(tabPadding, content) }
}

/**
 * HOME-005: a destination with its enter, exit, pop-enter and pop-exit motion set explicitly
 * from [NavMotion], never the library's default cross-fade.
 */
internal fun NavGraphBuilder.destination(
    route: String,
    slidePx: Int,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable(
        route,
        arguments = arguments,
        enterTransition = { NavMotion.of(this, pop = false).enter(slidePx) },
        exitTransition = { NavMotion.of(this, pop = false).exit(slidePx) },
        popEnterTransition = { NavMotion.of(this, pop = true).enter(slidePx) },
        popExitTransition = { NavMotion.of(this, pop = true).exit(slidePx) },
    ) { content(it) }
}

/** The bar's space, for the tab destinations of [VocabularyNavHost] (from [BarScaffold]). */
private val LocalTabPadding = compositionLocalOf { PaddingValues(0.dp) }

/** HOME-001: a top-level destination, drawn in a [TabPane] clear of the bar. */
private fun NavGraphBuilder.tab(tab: TopTab, slidePx: Int, content: @Composable () -> Unit) =
    destination(tab.route, slidePx) { TabPane(LocalTabPadding.current, content) }

/**
 * The app's navigation: the four tabs of HOME-001 under one bottom bar, Today first.
 * [pendingRoute] is a screen requested from outside the UI (for example a notification); it is
 * opened on top of Today and then reported back through [onPendingRouteHandled].
 * [startDestination] is Today, or onboarding while it is not complete (HOME-006, `AppStart`).
 */
@Composable
fun VocabularyNavHost(
    pendingRoute: String? = null,
    startDestination: String = Routes.TODAY,
    onPendingRouteHandled: () -> Unit = {},
    navController: NavHostController = rememberNavController(),
    screens: VocabularyScreens = AppScreens,
) {
    val nav = navController
    val entry by nav.currentBackStackEntryAsState()
    val slide = slidePx()
    // WHY-002: a word's trace; ignored while no How it works destination is registered.
    val openWhy: (Long) -> Unit = { traceId -> nav.navigateIfPresent(TodayRoutes.whyTrace(traceId)) }
    BarScaffold(
        selected = TopTab.forRoute(entry?.destination?.route),
        onSelect = { nav.navigateToTab(it) },
        reviewDueCount = screens.reviewDueCount(),
    ) { tabPadding ->
        // Read by each tab destination's TabPane, so the graph itself never depends on it.
        CompositionLocalProvider(LocalTabPadding provides tabPadding) {
            NavHost(
                navController = nav,
                startDestination = startDestination,
                modifier = Modifier.fillMaxSize(),
                // HOME-005: the same motion as every destination's own, so nothing falls back to
                // the library's cross-fade.
                enterTransition = { NavMotion.of(this, pop = false).enter(slide) },
                exitTransition = { NavMotion.of(this, pop = false).exit(slide) },
                popEnterTransition = { NavMotion.of(this, pop = true).enter(slide) },
                popExitTransition = { NavMotion.of(this, pop = true).exit(slide) },
            ) {
                tab(TopTab.TODAY, slide) {
                    screens.Today(onPractice = { nav.navigate(TodayRoutes.PRACTICE) { launchSingleTop = true } }, onWhy = openWhy)
                }
                tab(TopTab.REVIEW, slide) { screens.Review(navigate = { nav.navigate(it) }) }
                tab(TopTab.PROGRESS, slide) { screens.Progress() }
                tab(TopTab.SETTINGS, slide) { screens.Settings(onOpen = { nav.openFromSettings(it) }) }
                placementGraph(nav, slide)
                practiceDestination(slide, onDone = { nav.popBackStack(TodayRoutes.PRACTICE, inclusive = true) }, onWhy = openWhy)
                reviewScreens(nav, slide)
                settingsGraph(nav, slide)
                whyGraph(nav, slide)
                backupGraph(nav)
            }
        }
    }

    LaunchedEffect(pendingRoute) {
        val route = pendingRoute ?: return@LaunchedEffect
        // Start from Today, closing any other tab and any screen above it, so Back from the
        // requested screen lands on Today and the bar shows Today selected.
        nav.popBackStack(Routes.TODAY, inclusive = false)
        val tab = TopTab.forRoute(route)
        when {
            tab == TopTab.TODAY -> Unit
            tab != null -> nav.navigateToTab(tab)
            else -> nav.navigate(route) { launchSingleTop = true }
        }
        onPendingRouteHandled()
    }
}
