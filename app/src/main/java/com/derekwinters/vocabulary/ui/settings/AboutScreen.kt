package com.derekwinters.vocabulary.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.data.DatasetInfoEntity
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.ui.common.FullWindowScreen
import com.derekwinters.vocabulary.why.AboutText

/** Identifies the [index]th attribution line in tests. */
fun attributionTag(index: Int): String = "about-attribution-$index"

/**
 * SETTINGS-009: "About and licences" on [repository]'s seeded dataset. The dataset credit is read
 * from the bundled file (SETTINGS-009 invariant).
 */
@Composable
fun AboutScreen(repository: VocabularyRepository, versionName: String, onBack: () -> Unit) {
    val info by repository.datasetInfo.collectAsStateWithLifecycle(initialValue = null)
    AboutContent(versionName, info, onBack)
}

/**
 * SETTINGS-009: name and version; the dataset line and each attribution line verbatim; the fixed
 * statement; the app's own licence; the bundled libraries' licences. Links open in the user's
 * browser; the app itself makes no connection (PRIV-001).
 */
@Composable
fun AboutContent(versionName: String, info: DatasetInfoEntity?, onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val open: (String) -> Unit = { url ->
        // No browser is not an error worth a crash; the address is on screen to copy.
        runCatching { uriHandler.openUri(url) }
    }
    FullWindowScreen(SettingsItem.ABOUT.title, onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(AboutText.appLine(stringResource(R.string.app_name), versionName), style = MaterialTheme.typography.titleLarge)

            Heading("Words")
            SelectionContainer {
                Column {
                    if (info != null) {
                        Text(AboutText.datasetLine(info), style = MaterialTheme.typography.bodyLarge)
                        AboutText.attributionLines(info).forEachIndexed { i, line ->
                            Text(
                                line,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .testTag(attributionTag(i)),
                            )
                        }
                    }
                    Text(AboutText.STATEMENT, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
                }
            }
            info?.attribution?.mapNotNull { AboutText.linkIn(it) }?.distinct()?.forEach { Link(it, open) }
            Link(AboutText.CC_BY_SA_URL, open)
            Link(AboutText.CC_BY_URL, open)
            Link(AboutText.WORDNET_LICENSE_URL, open)

            Heading("This app")
            Text(AboutText.APP_LICENCE, style = MaterialTheme.typography.bodyMedium)

            Heading("Open-source libraries")
            AboutText.LIBRARIES.forEach { lib ->
                Text(lib.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
                Text(lib.licence, style = MaterialTheme.typography.bodyMedium)
            }
            AboutText.LIBRARIES.map { it.url }.distinct().forEach { Link(it, open) }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 24.dp, bottom = 4.dp),
    )
}

/** A web address that opens in the browser. */
@Composable
private fun Link(url: String, open: (String) -> Unit) {
    Text(
        url,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Open in browser") { open(url) }
            .padding(vertical = 8.dp),
    )
}
