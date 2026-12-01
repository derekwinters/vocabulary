package com.derekwinters.vocabulary.store

/**
 * The six store screenshots in listing order (STORE-SHOT-001 to STORE-SHOT-005, STORE-SHOT-017): their shot ID,
 * their file in fastlane's phoneScreenshots folder (STORE-SHOT-007) and whether the screen inside
 * the frame is in the dark theme. Light and dark alternate.
 */
enum class StoreShot(val id: String, val fileName: String, val dark: Boolean) {
    TODAY("STORE-SHOT-001", "1_today.png", dark = false),
    QUIZ("STORE-SHOT-002", "2_quiz.png", dark = true),
    PLACEMENT("STORE-SHOT-003", "3_placement.png", dark = false),
    REVIEW("STORE-SHOT-004", "4_review.png", dark = true),
    PROGRESS("STORE-SHOT-005", "5_progress.png", dark = false),
    HOW_IT_WORKS("STORE-SHOT-017", "6_how_it_works.png", dark = true),
}

/** STORE-SHOT-006: the Robolectric device every store shot and caption measurement runs on. */
object StoreShotDevice {
    /**
     * Pinned rather than the target SDK: Robolectric runs SDK 35 and later only on Java 21, and
     * the build runs on Java 17.
     */
    const val SDK = 34

    /** en-US, a 411 x 891 dp screen at density 3 (xxhdpi). */
    const val QUALIFIERS = "en-rUS-w411dp-h891dp-xxhdpi"
}
