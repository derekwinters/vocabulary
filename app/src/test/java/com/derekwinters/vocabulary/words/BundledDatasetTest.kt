package com.derekwinters.vocabulary.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.File

/** Requirement IDs refer to docs/spec/words.md. Loads the real bundled asset, not the fixture. */
class BundledDatasetTest {

    /** Unit tests normally run in the module directory (app/); the repository root is tried too. */
    private fun asset(): File {
        val candidates = listOf("src/main/assets/vocabulary/words.json", "app/src/main/assets/vocabulary/words.json").map { File(it) }
        val found = candidates.firstOrNull { it.isFile }
        assertNotNull("words.json not found; tried ${candidates.joinToString { it.absolutePath }}", found)
        return found!!
    }

    // WORD-008 invariant: the shipped file passes strict validation with the spec's minimums, so a
    // release never relies on WORD-007's dropping.
    @Test
    fun bundledAssetPassesStrictValidation() {
        val load = DatasetParser.load(asset().readText(Charsets.UTF_8), strict = true, limits = DatasetLimits.SPEC)
        load as DatasetLoad.Loaded
        assertEquals(DatasetParser.SCHEMA_VERSION, load.dataset.schemaVersion)
        assertEquals(emptyList<DatasetIssue>(), load.dropped)
    }
}
