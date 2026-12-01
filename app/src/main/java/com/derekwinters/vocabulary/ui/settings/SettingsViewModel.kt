package com.derekwinters.vocabulary.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.derekwinters.vocabulary.data.ProfileEntity
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.words.LevelInfo
import com.derekwinters.vocabulary.words.TagGroup
import com.derekwinters.vocabulary.words.TagInfo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

/** What Settings shows, before formatting (SETTINGS-001). */
data class SettingsData(
    val reminderEnabled: Boolean,
    val reminderMinuteOfDay: Int,
    /** The user's contexts (PLACE-002), by id. */
    val contexts: Set<String>,
    /** Every topic tag, by label (PLACE-002). */
    val topics: List<TagInfo>,
    val level: Int,
    val levelInfo: LevelInfo?,
    val tagResetAt: Instant?,
) {
    /** "Work, Family, Food": the chosen contexts' labels, in label order. */
    val contextLabels: List<String> get() = topics.filter { it.id in contexts }.map { it.label }

    companion object {
        fun from(profile: ProfileEntity, tags: List<TagInfo>, levels: List<LevelInfo>): SettingsData = SettingsData(
            reminderEnabled = profile.reminderEnabled,
            reminderMinuteOfDay = profile.reminderMinuteOfDay,
            contexts = profile.contexts.toSet(),
            topics = tags.filter { it.group == TagGroup.TOPIC }.sortedBy { it.label.lowercase() },
            level = profile.level,
            levelInfo = levels.firstOrNull { it.level == profile.level },
            tagResetAt = profile.tagResetAt,
        )
    }
}

/**
 * SETTINGS-001 to SETTINGS-004: the Settings tab and its daily contexts screen. Every change is
 * written through the repository at once (no Save button). [onReminderChanged] re-arms or cancels
 * the reminder alarm after the reminder is turned on or off or its time changes (NOTIF-008).
 */
class SettingsViewModel(
    private val repository: VocabularyRepository,
    private val onReminderChanged: () -> Unit,
) : ViewModel() {

    private val contextsMutex = Mutex()

    /** Null until the profile is loaded. */
    val state: StateFlow<SettingsData?> =
        combine(repository.profile, repository.tags, repository.levels) { profile, tags, levels ->
            profile?.let { SettingsData.from(it, tags, levels) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    init {
        viewModelScope.launch { repository.prepare() }
    }

    /** NOTIF-002, SETTINGS-001. */
    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setReminderEnabled(enabled)
            onReminderChanged()
        }
    }

    /** NOTIF-003, SETTINGS-005. */
    fun setReminderTime(minuteOfDay: Int) {
        viewModelScope.launch {
            repository.setReminderTime(minuteOfDay)
            onReminderChanged()
        }
    }

    /** SETTINGS-003: each tap saves at once. Taps are applied one at a time, so none is lost. */
    fun toggleContext(tagId: String) {
        viewModelScope.launch {
            contextsMutex.withLock {
                val current = repository.currentProfile().contexts
                repository.setContexts(if (tagId in current) current - tagId else current + tagId)
            }
        }
    }

    /** TAG-005, after the confirm (SETTINGS-004). */
    fun resetTagPreferences() {
        viewModelScope.launch { repository.resetTagPreferences() }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
