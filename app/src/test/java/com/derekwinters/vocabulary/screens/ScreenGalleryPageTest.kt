package com.derekwinters.vocabulary.screens

import com.derekwinters.vocabulary.store.repoFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Requirement IDs refer to docs/spec/screenshots.md. The gallery's docs page and its folder stay
 * in step with the screens the gallery draws ([GalleryScreen]).
 */
class ScreenGalleryPageTest {

    private val image = Regex("""!\[[^\]]*]\(([^)\s]+)\)""")

    /** Each image the page shows, with the `## ` heading it is under, in page order. */
    private fun pageImages(): List<Pair<String, String>> {
        var heading = ""
        val images = mutableListOf<Pair<String, String>>()
        for (line in repoFile(ScreenGalleryFiles.PAGE).readLines(Charsets.UTF_8)) {
            if (line.startsWith("## ")) heading = line.removePrefix("## ").trim()
            image.findAll(line).forEach { images += heading to it.groupValues[1] }
        }
        return images
    }

    // SCREENS-007: the page shows every gallery image exactly once, light then dark, by its file
    // name beside the page, under its area's heading, in the gallery's order, and nothing else.
    @Test
    fun pageShowsEveryImageUnderItsArea() {
        val expected = GalleryScreen.entries.flatMap { screen ->
            GalleryTheme.entries.map { theme -> screen.area.title to screen.fileName(theme) }
        }
        assertEquals(expected, pageImages())
    }

    // SCREENS-001: the image names are unique and every area has at least one screen.
    @Test
    fun namesAreUniqueAndEveryAreaIsUsed() {
        val names = ScreenGalleryFiles.expectedNames()
        assertEquals(names.size, names.toSet().size)
        GalleryArea.entries.forEach { area ->
            assertTrue("$area has no screen", GalleryScreen.entries.any { it.area == area })
        }
    }

    // SCREENS-006: the folder holds only gallery images: a PNG no screen draws (a renamed or
    // removed screen's leftover) fails, so it is deleted in the same pull request.
    @Test
    fun folderHoldsOnlyGalleryImages() {
        val expected = ScreenGalleryFiles.expectedNames().toSet()
        val stray = ScreenGalleryFiles.committed().map { it.name }.filter { it !in expected }
        assertEquals("images in docs/screens/ that no gallery screen draws", emptyList<String>(), stray)
    }
}
