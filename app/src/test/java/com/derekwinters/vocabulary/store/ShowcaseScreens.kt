package com.derekwinters.vocabulary.store

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.derekwinters.vocabulary.steering.VoteRow
import com.derekwinters.vocabulary.steering.VoteRowUi
import com.derekwinters.vocabulary.today.TodayContent
import com.derekwinters.vocabulary.today.WordUiState
import com.derekwinters.vocabulary.ui.TabScaffold
import com.derekwinters.vocabulary.ui.TopTab
import com.derekwinters.vocabulary.ui.onboarding.PlacementQuestionContent
import com.derekwinters.vocabulary.ui.progress.ChartRange
import com.derekwinters.vocabulary.ui.progress.ProgressContent
import com.derekwinters.vocabulary.ui.review.ReviewContent
import com.derekwinters.vocabulary.ui.review.ReviewTabState
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import com.derekwinters.vocabulary.ui.why.TraceContent
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.robolectric.Shadows.shadowOf
import java.util.Locale
import java.util.TimeZone

/**
 * The app screen a store shot shows (STORE-SHOT-001 to STORE-SHOT-005, STORE-SHOT-017), composed through its
 * stateless content composable with the state [ShowcaseFixture] built (STORE-SHOT-006 invariant),
 * in the shot's fixed theme with dynamic colour off. The store shots and the feature graphic's
 * phones (STORE-GRAPHIC-007) both draw their screens through this, so a phone on the graphic is
 * the same screen as its shot, and the screen gallery (SCREENS-001) draws the same screens
 * through the same building blocks below. [context] is the application context, for screens
 * that format text with it.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ShowcaseShotScreen(shot: StoreShot, context: Context) {
    VocabularyTheme(darkTheme = shot.dark, dynamicColor = false) {
        when (shot) {
            // STORE-SHOT-001: today's word revealed, as the Today tab (TODAY-004, HOME-001).
            StoreShot.TODAY -> ShowcaseTab(TopTab.TODAY) { ShowcaseToday(ShowcaseFixture.todayState) }
            // STORE-SHOT-002: today's word as a quiz, as the Today tab (TODAY-002, HOME-001).
            StoreShot.QUIZ -> ShowcaseTab(TopTab.TODAY) { ShowcaseToday(ShowcaseFixture.todayQuiz) }
            // STORE-SHOT-003: a placement question, a full-window onboarding step (PLACE-003).
            StoreShot.PLACEMENT -> ShowcaseFullWindow {
                PlacementQuestionContent(ShowcaseFixture.placementQuestion, enabled = true, onAnswer = {})
            }
            // STORE-SHOT-004: the Review tab with its due badge (REVIEW-001, REVIEW-005).
            StoreShot.REVIEW -> ShowcaseTab(TopTab.REVIEW) { ShowcaseReview(ShowcaseFixture.review) }
            // STORE-SHOT-005: the Progress tab (PROG-001 to PROG-006).
            StoreShot.PROGRESS -> ShowcaseTab(TopTab.PROGRESS) {
                ProgressContent(ShowcaseFixture.progress, ChartRange.DEFAULT, onRange = {})
            }
            // STORE-SHOT-017: why today's word was chosen, a full-window screen (WHY-003).
            StoreShot.HOW_IT_WORKS -> TraceContent(ShowcaseFixture.trace, onBack = {})
        }
    }
}

/** HOME-001: [tab]'s screen with the bottom bar, the Review item badged with the due count (REVIEW-005). */
@Composable
fun ShowcaseTab(tab: TopTab, content: @Composable () -> Unit) {
    TabScaffold(selected = tab, onSelect = {}, reviewDueCount = ShowcaseFixture.REVIEW_DUE, content = content)
}

/** HOME-004, HOME-006: a full-window screen without the bar, on the theme's background. */
@Composable
fun ShowcaseFullWindow(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
}

/** TODAY-001: the Today tab's content for [state]; a revealed card shows the fixture's thumbs up (TAG-001). */
@Composable
fun ShowcaseToday(state: WordUiState) {
    TodayContent(
        state,
        onAnswer = {},
        onWhy = {},
        onPractice = {},
        voteRow = { ShowcaseVoteRow(ShowcaseFixture.todayVoteRow) },
    )
}

/** TAG-001, TAG-002: a vote row as [ui] says, with no actions. */
@Composable
fun ShowcaseVoteRow(ui: VoteRowUi) {
    VoteRow(ui, onUp = {}, onDown = {}, onEditTags = {})
}

/** REVIEW-001: the Review tab's content for [state]. */
@Composable
fun ShowcaseReview(state: ReviewTabState) {
    ReviewContent(state, onStartReview = {}, onOpenWord = {})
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
