package com.derekwinters.vocabulary.ui.common

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.derekwinters.vocabulary.VocabularyApp

/** Identifies a full-window screen's back arrow in tests. */
const val BACK_BUTTON_TAG = "full-window-back"

/**
 * HOME-004: a full-window screen: the whole window, no bottom bar, a top bar with [title] and a
 * back arrow that calls [onBack].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullWindowScreen(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag(BACK_BUTTON_TAG)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding -> content(padding) }
}

/** The running app, for screens the navigation host opens (CORE-CLOCK-001: its clock). */
@Composable
fun vocabularyApp(): VocabularyApp = LocalContext.current.applicationContext as VocabularyApp
