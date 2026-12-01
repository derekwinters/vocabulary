package com.derekwinters.vocabulary.screens

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performSemanticsAction
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Requirement IDs refer to docs/spec/screenshots.md. Renders every screen and state of the app
 * ([GalleryScreen]) in the light and dark themes into the screen gallery, `docs/screens/`, so a
 * change to any screen shows up as an image diff in the pull request that made it.
 *
 * - `./gradlew verifyRoborazziDebug` (what CI runs) compares each image with the committed one
 *   and fails on any change or on a missing image (SCREENS-004); the actual and `_compare`
 *   images land in app/build/outputs/roborazzi/ with the store screenshots' (STORE-SHOT-008).
 * - `./gradlew recordRoborazziDebug` re-records them, only when a person asks (SCREENS-005).
 * - Under plain `./gradlew test` each image is still composed, but nothing is written or compared.
 *
 * Every input is frozen as for the store shots ([ShowcaseComposeTest], SCREENS-002), and every
 * screen's state comes from the showcase fixture (SCREENS-003). The capture is the whole window,
 * so a dialog or bottom sheet shows over its screen. Until the first recording no gallery image
 * is committed, and the comparison is skipped (SCREENS-006).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [ScreenGalleryDevice.SDK], qualifiers = ScreenGalleryDevice.QUALIFIERS, application = Application::class)
class ScreenGalleryTest(
    private val screen: GalleryScreen,
    private val theme: GalleryTheme,
) : ShowcaseComposeTest() {

    // SCREENS-001, SCREENS-002, SCREENS-003: one image per screen and theme.
    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun capture() {
        composeRule.setContent {
            VocabularyTheme(darkTheme = theme.dark, dynamicColor = false) {
                GalleryContent(screen)
            }
        }
        composeRule.waitForIdle()
        if (screen.scrollToEnd) {
            // SCREENS-001: the screen's one vertical scroll, scrolled as far as it goes.
            composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                .performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy -> scrollBy(0f, SCROLL_TO_END_PX) }
            composeRule.waitForIdle()
        }
        ScreenGalleryGate.assumeImagesToCompare()
        captureScreenRoboImage(ScreenGalleryFiles.file(screen, theme).path)
    }

    companion object {
        /** Far beyond any screen's height; a scroll stops at its end. */
        private const val SCROLL_TO_END_PX = 100_000f

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}")
        fun parameters(): List<Array<Any>> =
            GalleryScreen.entries.flatMap { screen -> GalleryTheme.entries.map { theme -> arrayOf<Any>(screen, theme) } }
    }
}

/** SCREENS-002: the Robolectric device every gallery image is drawn on. */
object ScreenGalleryDevice {
    /** The store shots' pinned SDK (STORE-SHOT-006). */
    const val SDK = 34

    /** en-US, the store shots' 411 x 891 dp screen, at density 2 (xhdpi): 822 x 1782 px. */
    const val QUALIFIERS = "en-rUS-w411dp-h891dp-xhdpi"
}
