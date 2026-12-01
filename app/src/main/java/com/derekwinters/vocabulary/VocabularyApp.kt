package com.derekwinters.vocabulary

import android.app.Application
import com.derekwinters.vocabulary.data.AppDatabase
import java.time.Clock

open class VocabularyApp : Application() {
    /**
     * CORE-CLOCK-001: the one clock every screen, ViewModel, repository, scheduler and receiver
     * reads the current date, time and zone from. Its zone is the device's default at each call.
     * A test or screenshot application can override it with `Clock.fixed(instant, zone)`.
     */
    open val clock: Clock = AppClock()

    /** The on-device database (PRIV-002), opened on first use. */
    val database: AppDatabase by lazy { AppDatabase.build(this) }
}
