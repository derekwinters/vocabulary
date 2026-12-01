package com.derekwinters.vocabulary.store

import android.app.Application
import androidx.compose.ui.test.onNodeWithTag
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.roborazziSystemPropertyOutputDirectory
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Requirement IDs refer to docs/spec/store-listing.md. Renders the Google Play phone
 * screenshots from [ShowcaseFixture] on the JVM.
 *
 * - `./gradlew verifyRoborazziDebug` (what CI runs) compares each shot with the committed image
 *   in fastlane/metadata/android/en-US/images/phoneScreenshots/ and fails on any change or on a
 *   missing image; the actual and `_compare` images land in app/build/outputs/roborazzi/.
 * - `./gradlew recordRoborazziDebug` re-records them, only when a person asks: locally, or via
 *   the `record-store-screenshots` label on a pull request (STORE-SHOT-009).
 * - Under plain `./gradlew test` each shot is still composed and its caption checked, but no
 *   image is written or compared.
 *
 * The application is a plain [Application], not VocabularyApp, so nothing opens the database or
 * schedules anything (STORE-SHOT-006 invariant); the frozen environment is [ShowcaseComposeTest]'s
 * and each screen is [ShowcaseShotScreen], shared with the feature graphic (STORE-GRAPHIC-007).
 * Until the first recording no image is committed, and the comparison is skipped
 * (STORE-SHOT-016).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class StoreScreenshotTest : ShowcaseComposeTest() {

    // STORE-SHOT-001: the Today tab with the bottom bar (HOME-001). Light.
    @Test
    fun today() = shoot(StoreShot.TODAY)

    // STORE-SHOT-002: the Review tab with the bottom bar (HOME-001). Dark.
    @Test
    fun review() = shoot(StoreShot.REVIEW)

    // STORE-SHOT-003: the Progress tab with the bottom bar (HOME-001). Light.
    @Test
    fun progress() = shoot(StoreShot.PROGRESS)

    // STORE-SHOT-004: the Settings tab with the bottom bar (HOME-001). Dark.
    @Test
    fun settings() = shoot(StoreShot.SETTINGS)

    /**
     * Checks the caption fits (STORE-SHOT-014 invariant: a long one fails here, it is never
     * shrunk), composes the shot with its screen in the shot's fixed theme, dynamic colour off
     * (STORE-SHOT-006), and captures it as the shot's file (STORE-SHOT-007), unless no store
     * image is committed yet to compare it with (STORE-SHOT-016).
     */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun shoot(shot: StoreShot) {
        val caption = Captions.of(shot)
        CaptionFit.require(caption, CaptionMeasure.lines(context, caption))

        composeRule.setContent {
            StoreShotFrame(caption) { ShowcaseShotScreen(shot, context) }
        }
        composeRule.waitForIdle()
        StoreImageGate.assumeImagesToCompare()
        composeRule.onNodeWithTag(StoreShotSpec.TAG)
            .captureRoboImage("${roborazziSystemPropertyOutputDirectory()}/${shot.fileName}")
    }
}
