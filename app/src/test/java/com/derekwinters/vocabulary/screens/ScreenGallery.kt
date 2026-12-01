@file:OptIn(ExperimentalRoborazziApi::class)

package com.derekwinters.vocabulary.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import com.derekwinters.vocabulary.backup.BackupCodec
import com.derekwinters.vocabulary.steering.NotRelevantSheet
import com.derekwinters.vocabulary.steering.ResetTagPreferencesDialog
import com.derekwinters.vocabulary.store.ShowcaseFixture
import com.derekwinters.vocabulary.store.ShowcaseFullWindow
import com.derekwinters.vocabulary.store.ShowcaseReview
import com.derekwinters.vocabulary.store.ShowcaseTab
import com.derekwinters.vocabulary.store.ShowcaseToday
import com.derekwinters.vocabulary.store.ShowcaseVoteRow
import com.derekwinters.vocabulary.store.repoFile
import com.derekwinters.vocabulary.today.PracticeContent
import com.derekwinters.vocabulary.today.WordUiState
import com.derekwinters.vocabulary.ui.TopTab
import com.derekwinters.vocabulary.ui.backup.BackupExportContent
import com.derekwinters.vocabulary.ui.backup.BackupExportState
import com.derekwinters.vocabulary.ui.backup.BackupRestoreContent
import com.derekwinters.vocabulary.ui.backup.RestoreState
import com.derekwinters.vocabulary.ui.onboarding.ContextsStepContent
import com.derekwinters.vocabulary.ui.onboarding.PlacementIntroContent
import com.derekwinters.vocabulary.ui.onboarding.PlacementQuestionContent
import com.derekwinters.vocabulary.ui.onboarding.PlacementResultContent
import com.derekwinters.vocabulary.ui.onboarding.ReminderStepContent
import com.derekwinters.vocabulary.ui.onboarding.RetakePlacementDialog
import com.derekwinters.vocabulary.ui.onboarding.StopTestDialog
import com.derekwinters.vocabulary.ui.onboarding.WelcomeContent
import com.derekwinters.vocabulary.ui.progress.ChartRange
import com.derekwinters.vocabulary.ui.progress.ProgressContent
import com.derekwinters.vocabulary.ui.review.ReviewSessionContent
import com.derekwinters.vocabulary.ui.review.WordDetailContent
import com.derekwinters.vocabulary.ui.settings.AboutContent
import com.derekwinters.vocabulary.ui.settings.SettingsContent
import com.derekwinters.vocabulary.ui.why.HowItWorksScreen
import com.derekwinters.vocabulary.ui.why.RulesScreen
import com.derekwinters.vocabulary.ui.why.TagWeightsContent
import com.derekwinters.vocabulary.ui.why.TraceContent
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.roborazziSystemPropertyTaskType
import org.junit.Assume.assumeTrue
import java.io.File

/** SCREENS-001: the areas the gallery is grouped by, in page order, with their headings in docs/screens/index.md. */
enum class GalleryArea(val title: String) {
    ONBOARDING("Onboarding and placement"),
    TODAY("Today and practice"),
    REVIEW("Review"),
    PROGRESS("Progress"),
    SETTINGS("Settings"),
    BACKUP("Backup and restore"),
    HOW_IT_WORKS("How it works"),
}

/** SCREENS-001: each image is drawn twice, in the app's fixed light and dark colour schemes. */
enum class GalleryTheme(val suffix: String, val dark: Boolean) {
    LIGHT("light", dark = false),
    DARK("dark", dark = true),
}

/**
 * SCREENS-001: every screen and state of the app the gallery shows, in page order. [stem] names
 * its files, `docs/screens/<stem>-light.png` and `-dark.png`. [scrollToEnd] scrolls the screen's
 * vertical scroll to its end before the capture, to show the part of a long screen below the fold.
 */
enum class GalleryScreen(val stem: String, val area: GalleryArea, val scrollToEnd: Boolean = false) {
    ONBOARDING_WELCOME("onboarding-welcome", GalleryArea.ONBOARDING),
    ONBOARDING_CONTEXTS("onboarding-contexts", GalleryArea.ONBOARDING),
    PLACEMENT_INTRO("placement-intro", GalleryArea.ONBOARDING),
    PLACEMENT_QUESTION("placement-question", GalleryArea.ONBOARDING),
    PLACEMENT_STOP("placement-stop-dialog", GalleryArea.ONBOARDING),
    PLACEMENT_RESULT("placement-result", GalleryArea.ONBOARDING),
    ONBOARDING_REMINDER("onboarding-reminder", GalleryArea.ONBOARDING),

    TODAY_QUIZ("today-quiz", GalleryArea.TODAY),
    TODAY_REVEALED("today-revealed", GalleryArea.TODAY),
    TODAY_REVEALED_END("today-revealed-end", GalleryArea.TODAY, scrollToEnd = true),
    TODAY_UNAVAILABLE("today-unavailable", GalleryArea.TODAY),
    PRACTICE_QUIZ("practice-quiz", GalleryArea.TODAY),
    PRACTICE_REVEALED("practice-revealed", GalleryArea.TODAY),
    PRACTICE_REVEALED_END("practice-revealed-end", GalleryArea.TODAY, scrollToEnd = true),
    PRACTICE_TAG_PICKER("practice-tag-picker", GalleryArea.TODAY),

    REVIEW_TAB("review-tab", GalleryArea.REVIEW),
    REVIEW_EMPTY("review-empty", GalleryArea.REVIEW),
    REVIEW_SESSION_QUESTION("review-session-question", GalleryArea.REVIEW),
    REVIEW_SESSION_ANSWERED("review-session-answered", GalleryArea.REVIEW),
    REVIEW_SESSION_DONE("review-session-done", GalleryArea.REVIEW),
    WORD_DETAIL("word-detail", GalleryArea.REVIEW),
    WORD_DETAIL_END("word-detail-end", GalleryArea.REVIEW, scrollToEnd = true),

    PROGRESS_TAB("progress-tab", GalleryArea.PROGRESS),
    PROGRESS_TAB_END("progress-tab-end", GalleryArea.PROGRESS, scrollToEnd = true),

    SETTINGS_TAB("settings-tab", GalleryArea.SETTINGS),
    SETTINGS_TAB_END("settings-tab-end", GalleryArea.SETTINGS, scrollToEnd = true),
    SETTINGS_RETAKE("settings-retake-dialog", GalleryArea.SETTINGS),
    SETTINGS_RESET_TAGS("settings-reset-tags-dialog", GalleryArea.SETTINGS),
    ABOUT("about", GalleryArea.SETTINGS),

    BACKUP_EXPORT("backup-export", GalleryArea.BACKUP),
    RESTORE_PREVIEW("restore-preview", GalleryArea.BACKUP),
    RESTORE_CONFIRM("restore-confirm-dialog", GalleryArea.BACKUP),
    RESTORE_REFUSED("restore-refused", GalleryArea.BACKUP),

    HOW_IT_WORKS("how-it-works", GalleryArea.HOW_IT_WORKS),
    WHY_TRACE("why-trace", GalleryArea.HOW_IT_WORKS),
    WHY_TAG_WEIGHTS("why-tag-weights", GalleryArea.HOW_IT_WORKS),
    WHY_RULES("why-rules", GalleryArea.HOW_IT_WORKS),
    ;

    fun fileName(theme: GalleryTheme): String = "$stem-${theme.suffix}.png"
}

/**
 * SCREENS-003: [screen] as the app draws it, through its stateless content composable with the
 * state [ShowcaseFixture] built. Tabs have the bottom bar (HOME-001); full-window screens do not
 * (HOME-004). A dialog or bottom sheet is drawn over its screen, as in the app. The theme is set
 * by the caller.
 */
@Composable
fun GalleryContent(screen: GalleryScreen) {
    val fixture = ShowcaseFixture
    when (screen) {
        GalleryScreen.ONBOARDING_WELCOME -> ShowcaseFullWindow { WelcomeContent(enabled = true, onNext = {}) }
        GalleryScreen.ONBOARDING_CONTEXTS -> ShowcaseFullWindow {
            ContextsStepContent(fixture.topics, fixture.contexts.toSet(), enabled = true, onToggle = {}, onNext = {})
        }
        GalleryScreen.PLACEMENT_INTRO -> ShowcaseFullWindow {
            PlacementIntroContent(showSkip = true, enabled = true, onStart = {}, onSkip = {})
        }
        GalleryScreen.PLACEMENT_QUESTION -> ShowcaseFullWindow {
            PlacementQuestionContent(fixture.placementQuestion, enabled = true, onAnswer = {})
        }
        GalleryScreen.PLACEMENT_STOP -> ShowcaseFullWindow {
            PlacementQuestionContent(fixture.placementQuestion, enabled = false, onAnswer = {})
            StopTestDialog(onConfirm = {}, onDismiss = {})
        }
        GalleryScreen.PLACEMENT_RESULT -> ShowcaseFullWindow {
            PlacementResultContent(fixture.placementResult, enabled = true, onSeeEveryQuestion = null, onContinue = {})
        }
        GalleryScreen.ONBOARDING_REMINDER -> ShowcaseFullWindow {
            ReminderStepContent(ShowcaseFixture.REMINDER_TIME, enabled = true, onChangeTime = {}, onTurnOn = {}, onNotNow = {})
        }

        GalleryScreen.TODAY_QUIZ -> ShowcaseTab(TopTab.TODAY) { ShowcaseToday(fixture.todayQuiz) }
        GalleryScreen.TODAY_REVEALED, GalleryScreen.TODAY_REVEALED_END ->
            ShowcaseTab(TopTab.TODAY) { ShowcaseToday(fixture.todayState) }
        GalleryScreen.TODAY_UNAVAILABLE -> ShowcaseTab(TopTab.TODAY) { ShowcaseToday(WordUiState.Unavailable) }
        GalleryScreen.PRACTICE_QUIZ -> GalleryPractice(fixture.practiceQuiz)
        GalleryScreen.PRACTICE_REVEALED, GalleryScreen.PRACTICE_REVEALED_END -> GalleryPractice(fixture.practiceState)
        GalleryScreen.PRACTICE_TAG_PICKER -> Box {
            GalleryPractice(fixture.practiceState)
            NotRelevantSheet(
                tags = fixture.practiceVoteRow.sheetTags,
                initiallySelected = fixture.practiceVoteRow.notRelevantTags.toSet(),
                onDone = {},
                onDismiss = {},
            )
        }

        GalleryScreen.REVIEW_TAB -> ShowcaseTab(TopTab.REVIEW) { ShowcaseReview(fixture.review) }
        GalleryScreen.REVIEW_EMPTY -> ShowcaseTab(TopTab.REVIEW) { ShowcaseReview(fixture.reviewEmpty) }
        GalleryScreen.REVIEW_SESSION_QUESTION ->
            ReviewSessionContent(fixture.reviewSession, onAnswer = {}, onNext = {}, onClose = {})
        GalleryScreen.REVIEW_SESSION_ANSWERED ->
            ReviewSessionContent(fixture.reviewSessionAnswered, onAnswer = {}, onNext = {}, onClose = {})
        GalleryScreen.REVIEW_SESSION_DONE ->
            ReviewSessionContent(fixture.reviewSessionDone, onAnswer = {}, onNext = {}, onClose = {})
        GalleryScreen.WORD_DETAIL, GalleryScreen.WORD_DETAIL_END -> WordDetailContent(
            fixture.wordDetail,
            onBack = {},
            onWhy = {},
            voteRow = { ShowcaseVoteRow(fixture.wordDetailVoteRow) },
        )

        GalleryScreen.PROGRESS_TAB, GalleryScreen.PROGRESS_TAB_END -> ShowcaseTab(TopTab.PROGRESS) {
            ProgressContent(fixture.progress, ChartRange.DEFAULT, onRange = {})
        }

        GalleryScreen.SETTINGS_TAB, GalleryScreen.SETTINGS_TAB_END ->
            ShowcaseTab(TopTab.SETTINGS) { SettingsContent(fixture.settings) }
        GalleryScreen.SETTINGS_RETAKE -> {
            ShowcaseTab(TopTab.SETTINGS) { SettingsContent(fixture.settings) }
            RetakePlacementDialog(onConfirm = {}, onDismiss = {})
        }
        GalleryScreen.SETTINGS_RESET_TAGS -> {
            ShowcaseTab(TopTab.SETTINGS) { SettingsContent(fixture.settings) }
            ResetTagPreferencesDialog(onConfirm = {}, onDismiss = {})
        }
        GalleryScreen.ABOUT -> AboutContent(ShowcaseFixture.VERSION_NAME, fixture.datasetInfo, onBack = {})

        GalleryScreen.BACKUP_EXPORT ->
            BackupExportContent(BackupExportState(), onBack = {}, onIncludeTraces = {}, onSave = {})
        GalleryScreen.RESTORE_PREVIEW -> GalleryRestore(RestoreState.Preview(fixture.backupPreview))
        GalleryScreen.RESTORE_CONFIRM -> GalleryRestore(RestoreState.Preview(fixture.backupPreview, confirming = true))
        GalleryScreen.RESTORE_REFUSED -> GalleryRestore(RestoreState.Refused(BackupCodec.INVALID_MESSAGE))

        GalleryScreen.HOW_IT_WORKS -> HowItWorksScreen(onOpen = {}, onBack = {})
        GalleryScreen.WHY_TRACE -> TraceContent(fixture.trace, onBack = {})
        GalleryScreen.WHY_TAG_WEIGHTS -> TagWeightsContent(fixture.tagWeightsState, fixture.clock, onOpenTag = {}, onBack = {})
        GalleryScreen.WHY_RULES -> RulesScreen(onBack = {})
    }
}

/** BACKUP-005 to BACKUP-008: the restore screen in [state], in the fixture's zone. */
@Composable
private fun GalleryRestore(state: RestoreState) {
    BackupRestoreContent(
        state = state,
        zone = ShowcaseFixture.zone,
        onBack = {},
        onChooseAnother = {},
        onAskToReplace = {},
        onCancelReplace = {},
        onReplace = {},
    )
}

/** TODAY-012: the full-window practice screen; a revealed card shows the fixture's thumbs down (TAG-002). */
@Composable
private fun GalleryPractice(state: WordUiState) {
    PracticeContent(
        state = state,
        onAnswer = {},
        onWhy = {},
        onAnother = {},
        onDone = {},
        voteRow = { ShowcaseVoteRow(ShowcaseFixture.practiceVoteRow) },
    )
}

/** SCREENS-001: where the gallery's images are committed. */
object ScreenGalleryFiles {
    /** The gallery's docs page, which always exists; the images sit beside it. */
    const val PAGE = "docs/screens/index.md"

    fun dir(): File = repoFile(PAGE).parentFile

    fun file(screen: GalleryScreen, theme: GalleryTheme): File = File(dir(), screen.fileName(theme))

    /** Every committed PNG in the gallery's folder. */
    fun committed(): List<File> = dir().listFiles { f -> f.isFile && f.extension == "png" }.orEmpty().sortedBy { it.name }

    /** Every image file name the gallery draws, in page order. */
    fun expectedNames(): List<String> =
        GalleryScreen.entries.flatMap { screen -> GalleryTheme.entries.map { screen.fileName(it) } }
}

/**
 * SCREENS-006: before the gallery's first recording no image is committed, so a verify has
 * nothing to compare with. Until then the gallery still renders every image and then skips only
 * the comparison, as a skipped test rather than a pass. A recording is never skipped. Once any
 * image is committed, every image must exist and match.
 */
object ScreenGalleryGate {
    fun assumeImagesToCompare() {
        val task = roborazziSystemPropertyTaskType()
        val compares = (task.isVerifying() || task.isComparing()) && !task.isRecording()
        assumeTrue(
            "no screen gallery image is committed yet (SCREENS-006); record them with the " +
                "record-store-screenshots label or ./gradlew recordRoborazziDebug",
            !compares || ScreenGalleryFiles.committed().isNotEmpty(),
        )
    }
}
