package com.derekwinters.vocabulary.ui.settings

import android.Manifest
import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.steering.ResetTagPreferencesTags
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.store.StoreShotDevice
import com.derekwinters.vocabulary.ui.backup.BackupRoutes
import com.derekwinters.vocabulary.ui.onboarding.PlacementRoutes
import com.derekwinters.vocabulary.ui.onboarding.PlacementTags
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import com.derekwinters.vocabulary.ui.why.WhyRoutes
import com.derekwinters.vocabulary.words.TagGroup
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Requirement IDs refer to docs/spec/settings.md (SETTINGS-), notifications.md (NOTIF-),
 * placement.md (PLACE-) and steering.md (TAG-). The real Settings screen on an in-memory
 * repository with a fixed clock (CORE-CLOCK-001); navigation is recorded, not performed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class SettingsScreenTest : ShowcaseComposeTest() {

    private val db = RepositoryTestSupport.database()
    private val clock = RepositoryTestSupport.clock()
    private val repo = RepositoryTestSupport.repository(db, clock)
    private val opened = mutableListOf<String>()
    private var rescheduled = 0

    /** Closes the database after the compose rule has torn the activity and its ViewModels down. */
    @get:Rule(order = RepositoryTestSupport.OUTSIDE_COMPOSE_RULE)
    val closeDatabase = RepositoryTestSupport.closeAfterTest(db)

    private fun show() {
        runBlocking { repo.prepare() }
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                SettingsScreen(repo, clock, "1.2.3", onOpen = { opened += it }, reschedule = { rescheduled++ })
            }
        }
        waitForTag(SettingsItem.REMINDER.testTag)
    }

    private fun waitForTag(tag: String) =
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForNoTag(tag: String) =
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty() }

    /**
     * Waits for [condition] on data the screen's ViewModel writes. Under Robolectric, waitUntil
     * alone only sleeps and advances Compose's clock; it never runs the main looper, where the
     * ViewModel's coroutines resume between a read and a write. waitForIdle runs it.
     */
    private fun waitUntilSaved(condition: () -> Boolean) =
        composeRule.waitUntil(TIMEOUT) {
            composeRule.waitForIdle()
            condition()
        }

    /**
     * Waits until the node tagged [tag] shows [selected]. The screen re-renders from Room's
     * profile flow, whose change notice arrives on a background thread a little after the write.
     */
    private fun waitUntilSelected(tag: String, selected: Boolean) =
        composeRule.waitUntil(TIMEOUT) {
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes()
                .singleOrNull()?.config?.getOrNull(SemanticsProperties.Selected) == selected
        }

    private fun click(item: SettingsItem) {
        composeRule.onNodeWithTag(item.testTag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    // SETTINGS-001: every item present, labelled, in order, with its current value as subtitle.
    @Test
    fun everyItemIsLabelledInOrder() {
        runBlocking { repo.prepare(); repo.setReminderEnabled(true) }
        show()
        waitForTag(SettingsItem.REMINDER_TIME.testTag)
        val items = SettingsItem.entries.filter { it != SettingsItem.NOTIFICATIONS_BLOCKED }
        val tops = items.map { item ->
            composeRule.onNodeWithTag(item.testTag).assertTextContains(item.title)
            composeRule.onNodeWithTag(item.testTag).getUnclippedBoundsInRoot().top
        }
        assertEquals(tops.sorted(), tops)
        assertEquals(tops.size, tops.distinct().size)
        // Sections, in order (SETTINGS-001).
        val sections = listOf("Reminder", "Learning", "Your data", "Advanced", "About")
            .map { composeRule.onNode(hasText(it, substring = false)).getUnclippedBoundsInRoot().top }
        assertEquals(sections.sorted(), sections)
        // Subtitles show current values (SETTINGS-001, SETTINGS-008: en-US, 12-hour clock).
        composeRule.onNodeWithTag(SettingsItem.REMINDER_TIME.testTag).assertTextContains("9:00", substring = true)
        val level = runBlocking { repo.levelInfos().first { it.level == repo.currentProfile().level } }
        composeRule.onNodeWithTag(SettingsItem.RETAKE.testTag).assertTextContains(level.shortLabel)
        composeRule.onNodeWithTag(SettingsItem.CONTEXTS.testTag).assertTextContains("None chosen")
        composeRule.onNodeWithTag(SettingsItem.HOW_IT_WORKS.testTag).assertTextContains("See why each word was chosen")
        composeRule.onNodeWithTag(SettingsItem.ABOUT.testTag).assertTextContains("Version 1.2.3")
    }

    // SETTINGS-001: "Reminder time" is shown only while the reminder is on; turning it off
    // saves at once and re-arms the alarm (NOTIF-008).
    @Test
    fun reminderTimeIsHiddenWhileTheReminderIsOff() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        show()
        composeRule.onAllNodesWithTag(SettingsItem.REMINDER_TIME.testTag).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        click(SettingsItem.REMINDER)
        waitForTag(SettingsItem.REMINDER_TIME.testTag)
        assertTrue(runBlocking { repo.currentProfile().reminderEnabled })
        // NOTIF-009: granted and enabled, so no blocked row.
        assertTrue(composeRule.onAllNodesWithTag(SettingsItem.NOTIFICATIONS_BLOCKED.testTag).fetchSemanticsNodes().isEmpty())
        click(SettingsItem.REMINDER)
        waitForNoTag(SettingsItem.REMINDER_TIME.testTag)
        assertEquals(false, runBlocking { repo.currentProfile().reminderEnabled })
        waitUntilSaved { rescheduled == 2 }
    }

    // SETTINGS-002: turning the reminder on asks for POST_NOTIFICATIONS when it is not granted
    // (Android 13+); the reminder stays on whatever the answer (NOTIF-002), and NOTIF-009's
    // blocked row shows.
    @Test
    fun turningTheReminderOnAsksForThePermission() {
        show()
        click(SettingsItem.REMINDER)
        waitForTag(SettingsItem.REMINDER_TIME.testTag)
        val asked = shadowOf(composeRule.activity).lastRequestedPermission
        assertTrue(asked != null && Manifest.permission.POST_NOTIFICATIONS in asked.requestedPermissions)
        assertTrue(runBlocking { repo.currentProfile().reminderEnabled })
        // NOTIF-009: while the permission is not granted, the blocked row shows under the reminder.
        waitForTag(SettingsItem.NOTIFICATIONS_BLOCKED.testTag)
        // The row's text, and "Open settings" as its own button inside it (a clickable child keeps
        // its own semantics node, so it is not merged into the row's text).
        composeRule.onNodeWithTag(SettingsItem.NOTIFICATIONS_BLOCKED.testTag)
            .assertTextContains(SettingsItem.NOTIFICATIONS_BLOCKED.title)
        composeRule.onNode(hasText(OPEN_SETTINGS_LABEL) and hasAnyAncestor(hasTestTag(SettingsItem.NOTIFICATIONS_BLOCKED.testTag)))
            .assertIsDisplayed()
            .assertHasClickAction()
    }

    // SETTINGS-001: each item opens its screen; SETTINGS-005: the time opens the time picker.
    @Test
    fun itemsOpenTheirScreens() {
        runBlocking { repo.prepare(); repo.setReminderEnabled(true) }
        show()
        waitForTag(SettingsItem.REMINDER_TIME.testTag)
        click(SettingsItem.REMINDER_TIME)
        composeRule.onNodeWithTag(TIME_PICKER_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        click(SettingsItem.CONTEXTS)
        click(SettingsItem.BACKUP)
        click(SettingsItem.RESTORE)
        click(SettingsItem.HOW_IT_WORKS)
        click(SettingsItem.ABOUT)
        assertEquals(
            listOf(SettingsRoutes.CONTEXTS, BackupRoutes.EXPORT, BackupRoutes.RESTORE, WhyRoutes.HOME, SettingsRoutes.ABOUT),
            opened,
        )
    }

    // SETTINGS-004, PLACE-012: the retake confirms first, then opens the retake.
    @Test
    fun retakeConfirmsFirst() {
        show()
        click(SettingsItem.RETAKE)
        assertTrue(opened.isEmpty())
        composeRule.onNodeWithText(context.getString(R.string.retake_confirm_text)).assertIsDisplayed()
        composeRule.onNodeWithText("Retake").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(PlacementRoutes.RETAKE), opened)
    }

    // SETTINGS-004, TAG-005: the reset confirms first; cancel changes nothing, confirm stores the
    // reset time from the app clock.
    @Test
    fun resetTagPreferencesConfirmsFirst() {
        show()
        click(SettingsItem.RESET_TAGS)
        composeRule.onNodeWithText(context.getString(R.string.reset_tags_text)).assertIsDisplayed()
        composeRule.onNodeWithTag(ResetTagPreferencesTags.CANCEL).performClick()
        composeRule.waitForIdle()
        assertEquals(null, runBlocking { repo.currentProfile().tagResetAt })
        click(SettingsItem.RESET_TAGS)
        composeRule.onNodeWithTag(ResetTagPreferencesTags.CONFIRM).performClick()
        waitUntilSaved { runBlocking { repo.currentProfile().tagResetAt } != null }
        assertEquals(clock.instant(), runBlocking { repo.currentProfile().tagResetAt })
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodes(hasText("Last reset on", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    // SETTINGS-003, PLACE-002: the contexts picker shows every topic tag and saves on each tap.
    @Test
    fun contextsSaveOnEachTap() {
        runBlocking { repo.prepare() }
        val topic = runBlocking { repo.tagInfos().first { it.group == TagGroup.TOPIC } }
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) { ContextsScreen(repo, onBack = {}) }
        }
        waitForTag(PlacementTags.context(topic.id))
        composeRule.onNodeWithTag(PlacementTags.context(topic.id)).assertIsNotSelected().performClick()
        waitUntilSaved { runBlocking { repo.currentProfile().contexts } == listOf(topic.id) }
        // The saved choice is shown selected (SETTINGS-003: the current choice is selected).
        waitUntilSelected(PlacementTags.context(topic.id), selected = true)
        composeRule.onNodeWithTag(PlacementTags.context(topic.id)).assertIsSelected().performClick()
        waitUntilSaved { runBlocking { repo.currentProfile().contexts }.isEmpty() }
        waitUntilSelected(PlacementTags.context(topic.id), selected = false)
        composeRule.onNodeWithTag(PlacementTags.context(topic.id)).assertIsNotSelected()
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
