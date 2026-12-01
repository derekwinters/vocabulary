package com.derekwinters.vocabulary

import org.junit.Assert.assertEquals
import org.junit.Test

/** Guards the application ID, which no spec page names. */
class ApplicationIdTest {

    // Invariant: the application ID is exactly `io.github.derekwinters.simple_vocabulary_android`.
    // It matches the Play Console registration and can never change after the first Play upload.
    // The Kotlin namespace (com.derekwinters.vocabulary) is deliberately different and is not
    // what this checks.
    @Test
    fun applicationIdMatchesThePlayConsoleRegistration() {
        assertEquals("io.github.derekwinters.simple_vocabulary_android", BuildConfig.APPLICATION_ID)
    }
}
