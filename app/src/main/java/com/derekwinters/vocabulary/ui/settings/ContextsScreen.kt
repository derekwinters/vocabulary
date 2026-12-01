package com.derekwinters.vocabulary.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.ui.common.FullWindowScreen
import com.derekwinters.vocabulary.ui.onboarding.ContextChips

/**
 * SETTINGS-003: the PLACE-002 chip picker as a full-window screen, with the current choice
 * selected. Each tap saves at once; the choice only decides which examples are shown (TODAY-005).
 */
@Composable
fun ContextsScreen(repository: VocabularyRepository, onBack: () -> Unit) {
    val vm: SettingsViewModel = viewModel(
        factory = viewModelFactory { initializer { SettingsViewModel(repository, onReminderChanged = {}) } },
    )
    val data by vm.state.collectAsStateWithLifecycle()
    FullWindowScreen(SettingsItem.CONTEXTS.title, onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            val current = data ?: return@Column
            // PLACE-002: the same prompt and chips as onboarding's contexts step.
            Text(stringResource(R.string.onboarding_contexts_body), style = MaterialTheme.typography.titleMedium)
            ContextChips(
                topics = current.topics,
                selected = current.contexts,
                modifier = Modifier.padding(top = 12.dp),
                onToggle = vm::toggleContext,
            )
            Text(
                "These choose which example sentences you see for each word. They never change which word is chosen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
