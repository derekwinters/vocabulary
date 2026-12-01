package com.derekwinters.vocabulary.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.ui.NavMotion
import com.derekwinters.vocabulary.ui.VocabularyNavHost
import com.derekwinters.vocabulary.ui.destination

/** The routes this package registers in [VocabularyNavHost]. */
object PlacementRoutes {
    /** PLACE-001, HOME-006: onboarding, the start destination until it is complete. */
    const val ONBOARDING = "onboarding"

    /** PLACE-012, HOME-004: the retake, opened from Settings after [RetakePlacementDialog]. */
    const val RETAKE = "placement/retake"
}

/**
 * WHY-005: the placement record screen's route, registered by the transparency screens. Until it
 * is registered, "See every question" is left out (PLACE-009).
 */
object PlacementRecordRoute {
    const val PATTERN = "why/placement/{placementId}"

    fun of(placementId: Long): String = "why/placement/$placementId"
}

/** Opens a placement record, or null while the graph has no placement record screen. */
private fun NavHostController.placementRecordOpener(): ((Long) -> Unit)? =
    if (graph.findNode(PlacementRecordRoute.PATTERN) != null) {
        { id -> navigate(PlacementRecordRoute.of(id)) }
    } else {
        null
    }

/**
 * PLACE-001, PLACE-012: onboarding and the retake, each a full-window destination with the shared
 * motion of [NavMotion] (HOME-005); onboarding's own steps move with shared axis X (HOME-006).
 */
fun NavGraphBuilder.placementGraph(nav: NavHostController, slidePx: Int) {
    destination(PlacementRoutes.ONBOARDING, slidePx) {
        OnboardingFlow(onSeeEveryQuestion = nav.placementRecordOpener())
    }
    destination(PlacementRoutes.RETAKE, slidePx) {
        RetakePlacementScreen(
            onClose = { nav.popBackStack(PlacementRoutes.RETAKE, inclusive = true) },
            onSeeEveryQuestion = nav.placementRecordOpener(),
        )
    }
}

/**
 * HOME-006: the app's root. Routes by state ([StartRouting.start]): onboarding at the step reached
 * while it is not complete, with no bar and no tab in reach; the tabs, Today first, once it is.
 * Onboarding's end moves to Today with shared axis X. A route requested from outside (a
 * notification, NOTIF-007) opens over Today, and while onboarding runs it is dropped: onboarding is
 * what opens.
 */
@Composable
fun AppStart(
    pendingRoute: String? = null,
    onPendingRouteHandled: () -> Unit = {},
    viewModel: AppStartViewModel = viewModel(factory = AppStartViewModel.factory(LocalContext.current.vocabularyRepository)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val slide = with(LocalDensity.current) { NavMotion.SLIDE.roundToPx() }
    AnimatedContent(
        targetState = state,
        transitionSpec = {
            if (initialState == AppStartState.ONBOARDING && targetState == AppStartState.MAIN) {
                NavMotion.SHARED_AXIS_FORWARD.enter(slide) togetherWith NavMotion.SHARED_AXIS_FORWARD.exit(slide)
            } else {
                EnterTransition.None togetherWith ExitTransition.None
            }
        },
        label = "start",
    ) { shown ->
        when (shown) {
            AppStartState.LOADING -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            AppStartState.FAILED -> Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.dataset_failed), style = MaterialTheme.typography.bodyLarge)
            }
            AppStartState.ONBOARDING -> {
                LaunchedEffect(pendingRoute) {
                    if (pendingRoute != null) onPendingRouteHandled()
                }
                VocabularyNavHost(startDestination = PlacementRoutes.ONBOARDING)
            }
            AppStartState.MAIN -> VocabularyNavHost(
                pendingRoute = pendingRoute,
                onPendingRouteHandled = onPendingRouteHandled,
            )
        }
    }
}
