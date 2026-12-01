package com.derekwinters.vocabulary

import android.app.Application
import com.derekwinters.vocabulary.data.AppDatabase
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.notifications.ReminderNotifications
import com.derekwinters.vocabulary.notifications.ReminderScheduler
import java.time.Clock

open class VocabularyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // NOTIF-001: the reminder's channel exists from the first start.
        ReminderNotifications.ensureChannel(this)
        // NOTIF-008: the alarm is recomputed at every app start, in the background.
        ReminderScheduler.reschedule(this)
    }

    /**
     * CORE-CLOCK-001: the one clock every screen, ViewModel, repository, scheduler and receiver
     * reads the current date, time and zone from. Its zone is the device's default at each call.
     * A test or screenshot application can override it with `Clock.fixed(instant, zone)`.
     */
    open val clock: Clock = AppClock()

    /** The on-device database (PRIV-002), opened on first use. */
    val database: AppDatabase by lazy { AppDatabase.build(this) }

    /**
     * All app data goes through here. The word list is read from the bundled asset (WORD-001) and
     * validated strictly in debug builds (WORD-007). Nothing is loaded until first use.
     */
    val repository: VocabularyRepository by lazy {
        VocabularyRepository(
            db = database,
            clock = clock,
            datasetText = {
                assets.open(VocabularyRepository.ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
            },
            strictDataset = BuildConfig.DEBUG,
        )
    }
}
