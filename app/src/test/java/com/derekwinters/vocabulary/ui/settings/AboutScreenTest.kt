package com.derekwinters.vocabulary.ui.settings

import android.app.Application
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.store.StoreShotDevice
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import com.derekwinters.vocabulary.why.AboutText
import com.derekwinters.vocabulary.words.WordFixtures
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Requirement IDs refer to docs/spec/settings.md (SETTINGS-009) and words.md (WORD-001). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class AboutScreenTest : ShowcaseComposeTest() {

    /** A word list whose credit no code knows: About can only show it by reading the file. */
    private val json = WordFixtures.mutate { root ->
        root["datasetVersion"] = JsonPrimitive("test-credit-1")
        root["attribution"] = JsonArray(
            listOf(
                JsonPrimitive("A credit line only this test's file has"),
                JsonObject(mapOf("name" to JsonPrimitive("Second source"), "license" to JsonPrimitive("CC0"), "url" to JsonPrimitive("https://example.org/src"))),
            ),
        )
    }
    private val db = RepositoryTestSupport.database()
    private val repo = RepositoryTestSupport.repository(db, json = json)

    /** Closes the database after the compose rule has torn the activity and its ViewModels down. */
    @get:Rule(order = RepositoryTestSupport.OUTSIDE_COMPOSE_RULE)
    val closeDatabase = RepositoryTestSupport.closeAfterTest(db)

    // SETTINGS-009 invariant: the dataset credit is read from the bundled file, so a new
    // dataset's attribution shows without a code change. WORD-001: an object line is
    // "name · license · note · url" with absent parts left out.
    @Test
    fun aboutShowsTheDatasetsOwnAttributionLines() {
        runBlocking { repo.prepare() }
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) { AboutScreen(repo, "1.2.3", onBack = {}) }
        }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(attributionTag(1)).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("Simple Vocabulary 1.2.3").performScrollTo()
        composeRule.onNodeWithText("Words: dataset test-credit-1, CC BY-SA 4.0").performScrollTo()
        composeRule.onNodeWithTag(attributionTag(0)).performScrollTo().assertTextEquals("A credit line only this test's file has")
        composeRule.onNodeWithTag(attributionTag(1)).performScrollTo().assertTextEquals("Second source · CC0 · https://example.org/src")
        composeRule.onNodeWithText(AboutText.STATEMENT).performScrollTo()
        composeRule.onNodeWithText(AboutText.APP_LICENCE).performScrollTo()
        AboutText.LIBRARIES.forEach { composeRule.onNodeWithText(it.name).performScrollTo() }
        // The object line's web address is offered as a link (opened in the browser, PRIV-001).
        composeRule.onNodeWithText("https://example.org/src").performScrollTo()
    }
}
