package com.derekwinters.vocabulary.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.ui.NavMotion

/**
 * PLACE-012, HOME-004: the retake as a full-window screen with a back arrow: the placement intro
 * (with no Skip), the test and the result, then [onClose] returns to Settings. Back and the arrow
 * ask to stop during the test (PLACE-008); stopping changes nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RetakePlacementScreen(
    onClose: () -> Unit,
    onSeeEveryQuestion: ((placementId: Long) -> Unit)?,
    viewModel: RetakeViewModel = viewModel(factory = RetakeViewModel.factory(LocalContext.current.vocabularyRepository)),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val slide = with(LocalDensity.current) { NavMotion.SLIDE.roundToPx() }

    LaunchedEffect(ui.closed) {
        if (ui.closed) onClose()
    }
    BackHandler(enabled = !ui.closed) { viewModel.controller.back() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.retake_title)) },
                navigationIcon = {
                    IconButton(onClick = { viewModel.controller.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                targetState = ui,
                contentKey = { it.screen },
                transitionSpec = {
                    val motion = if (targetState.screen.ordinal > initialState.screen.ordinal) {
                        NavMotion.SHARED_AXIS_FORWARD
                    } else {
                        NavMotion.SHARED_AXIS_BACK
                    }
                    motion.enter(slide) togetherWith motion.exit(slide)
                },
                label = "retake",
            ) { state ->
                val enabled = !state.busy && !state.closed
                when (state.screen) {
                    RetakeScreen.INTRO -> PlacementIntroContent(
                        showSkip = false,
                        enabled = enabled,
                        onStart = { viewModel.act { startTest() } },
                        onSkip = {},
                    )
                    RetakeScreen.TEST -> state.question?.let { question ->
                        PlacementQuestionContent(
                            question,
                            enabled = enabled && !state.confirmingStop,
                            onAnswer = { viewModel.act { answer(it) } },
                        )
                    }
                    RetakeScreen.RESULT -> state.result?.let { result ->
                        PlacementResultContent(
                            result = result,
                            enabled = enabled,
                            onSeeEveryQuestion = onSeeEveryQuestion?.let { open -> { open(result.placementId) } },
                            onContinue = { viewModel.controller.close() },
                        )
                    }
                }
            }
        }
    }

    if (ui.confirmingStop) {
        StopTestDialog(
            onConfirm = { viewModel.act { confirmStop() } },
            onDismiss = { viewModel.controller.cancelStop() },
        )
    }
}
