package com.derekwinters.vocabulary.why

import com.derekwinters.vocabulary.data.DatasetInfoEntity

/** A bundled open-source library and its licence (SETTINGS-009). */
data class LibraryLicence(val name: String, val licence: String, val url: String)

/**
 * SETTINGS-009: the text of "About and licences".
 *
 * SETTINGS-009 invariant: the dataset credit is read from the bundled file (through
 * [DatasetInfoEntity], seeded from it), never typed here, so a new dataset's attribution shows
 * without a code change. Only the fixed statement the spec words is typed.
 */
object AboutText {
    const val STATEMENT =
        "Word frequencies from wordfreq 3.1 by Robyn Speer (CC BY-SA 4.0), which includes data derived from " +
            "SUBTLEX and OpenSubtitles. Definitions from Open English WordNet 2024 (CC BY 4.0), based on " +
            "Princeton WordNet 3.0 (WordNet License). Informal, colloquial and slang labels from English " +
            "Wiktionary (CC BY-SA 4.0), extracted by Kaikki.org. The word list is shared under CC BY-SA 4.0."

    /** docs/licenses.md: the repository grants no open-source licence for the app's own code. */
    const val APP_LICENCE = "The app's own code is not open source: no licence is granted for it."

    const val CC_BY_SA_URL = "https://creativecommons.org/licenses/by-sa/4.0/"
    const val CC_BY_URL = "https://creativecommons.org/licenses/by/4.0/"
    const val WORDNET_LICENSE_URL = "https://wordnet.princeton.edu/license-and-commercial-use"
    private const val APACHE_2 = "Apache License 2.0"
    private const val APACHE_2_URL = "https://www.apache.org/licenses/LICENSE-2.0"

    /** The open-source libraries bundled in the app (app/build.gradle.kts `implementation`). */
    val LIBRARIES: List<LibraryLicence> = listOf(
        LibraryLicence("AndroidX (Core, Activity, Lifecycle, Navigation, Room)", APACHE_2, APACHE_2_URL),
        LibraryLicence("Jetpack Compose and Material 3", APACHE_2, APACHE_2_URL),
        LibraryLicence("Material icons", APACHE_2, APACHE_2_URL),
        LibraryLicence("Kotlin standard library", APACHE_2, APACHE_2_URL),
        LibraryLicence("kotlinx.coroutines", APACHE_2, APACHE_2_URL),
        LibraryLicence("kotlinx.serialization", APACHE_2, APACHE_2_URL),
    )

    /** "Simple Vocabulary 0.1.0". */
    fun appLine(appName: String, versionName: String): String = "$appName $versionName"

    /** "Words: dataset *datasetVersion*, *license*" (SETTINGS-009). */
    fun datasetLine(info: DatasetInfoEntity): String = "Words: dataset ${info.datasetVersion}, ${info.license}"

    /** Each `attribution` line verbatim, as seeded from the bundled file (WORD-001). */
    fun attributionLines(info: DatasetInfoEntity): List<String> = info.attribution

    private val URL = Regex("""https?://[^\s·]+""")

    /** The first web address in [line], to open in the browser; null when it has none. */
    fun linkIn(line: String): String? = URL.find(line)?.value?.trimEnd('.', ',', ')')
}
