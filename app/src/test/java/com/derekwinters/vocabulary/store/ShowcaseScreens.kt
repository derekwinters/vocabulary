package com.derekwinters.vocabulary.store

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.derekwinters.vocabulary.ui.TabScaffold
import com.derekwinters.vocabulary.ui.TopTab
import com.derekwinters.vocabulary.today.TodayContent
import com.derekwinters.vocabulary.ui.review.ReviewContent
import com.derekwinters.vocabulary.ui.progress.ChartRange
import com.derekwinters.vocabulary.ui.progress.ProgressContent
import com.derekwinters.vocabulary.ui.settings.SettingsContent
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.robolectric.Shadows.shadowOf
import java.util.Locale
import java.util.TimeZone

/**
 * The app screen a store shot shows (STORE-SHOT-001 to STORE-SHOT-004), composed through its
 * stateless content composable with the state [ShowcaseFixture] built (STORE-SHOT-006 invariant),
 * in the shot's fixed theme with dynamic colour off. The store shots and the feature graphic's
 * phones (STORE-GRAPHIC-007) both draw their screens through this, so a phone on the graphic is
 * the same screen as its shot. [context] is the application context, for screens that format
 * text with it.
 *
 * A built tab is drawn by its stateless content composable fed from [ShowcaseFixture]; a tab not
 * yet built is its titled placeholder (HOME-003).
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ShowcaseShotScreen(shot: StoreShot, context: Context) {
    VocabularyTheme(darkTheme = shot.dark, dynamicColor = false) {
        val tab = when (shot) {
            StoreShot.TODAY -> TopTab.TODAY
            StoreShot.REVIEW -> TopTab.REVIEW
            StoreShot.PROGRESS -> TopTab.PROGRESS
            StoreShot.SETTINGS -> TopTab.SETTINGS
        }
        TabScaffold(selected = tab, onSelect = {}, reviewDueCount = ShowcaseFixture.REVIEW_DUE) {
            when (tab) {
                TopTab.TODAY -> TodayContent(ShowcaseFixture.todayState, onAnswer = {}, onWhy = {}, onPractice = {})
                TopTab.REVIEW -> ReviewContent(ShowcaseFixture.review, onStartReview = {}, onOpenWord = {})
                TopTab.PROGRESS -> ProgressContent(ShowcaseFixture.progress, ChartRange.DEFAULT, onRange = {})
                TopTab.SETTINGS -> SettingsContent(ShowcaseFixture.settings)
            }
        }
    }
}

/**
 * The frozen environment every composed store image runs in (STORE-SHOT-006): a compose rule on
 * a plain host activity, en-US, the fixture's zone, the 12-hour clock and no animations. The
 * store shots ([StoreScreenshotTest]) and the feature graphic ([FeatureGraphicTest]) extend it,
 * each with the STORE-SHOT-006 device in its own `@Config`.
 *
 * The application must be a plain [android.app.Application], not VocabularyApp, so nothing opens
 * the database or schedules anything (STORE-SHOT-006 invariant).
 */
abstract class ShowcaseComposeTest {

    protected val context: Context get() = ApplicationProvider.getApplicationContext()

    /** What `createComposeRule()` makes on Android, typed so [FeatureGraphicTest] can reach the window. */
    protected val composeRule = createAndroidComposeRule<ComponentActivity>()

    /**
     * The compose rule's host activity is declared by ui-test-manifest only in debug builds;
     * registering it here lets the release unit tests compose the images too.
     */
    private val hostActivity = object : ExternalResource() {
        override fun before() {
            shadowOf(context.packageManager)
                .addActivityIfNotPresent(ComponentName(context, ComponentActivity::class.java))
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(hostActivity).around(composeRule)

    private lateinit var savedLocale: Locale
    private lateinit var savedTimeZone: TimeZone

    /** STORE-SHOT-006: en-US, the fixture's zone, the 12-hour clock and no animations. */
    @Before
    fun freezeEnvironment() {
        savedLocale = Locale.getDefault()
        savedTimeZone = TimeZone.getDefault()
        Locale.setDefault(Locale.US)
        TimeZone.setDefault(TimeZone.getTimeZone(ShowcaseFixture.zone))
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "12")
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    @After
    fun restoreEnvironment() {
        Locale.setDefault(savedLocale)
        TimeZone.setDefault(savedTimeZone)
    }
}
