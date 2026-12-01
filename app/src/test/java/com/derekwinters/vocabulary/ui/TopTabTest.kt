package com.derekwinters.vocabulary.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Requirement IDs refer to docs/spec/screens.md. */
class TopTabTest {

    // HOME-001: four items in the order Today, Review, Progress, Settings, each labelled
    // (HOME-001 invariant: no unlabelled tab).
    @Test
    fun fourLabelledTabsInOrder() {
        assertEquals(
            listOf("Today", "Review", "Progress", "Settings"),
            TopTab.entries.map { it.label },
        )
        assertTrue(TopTab.entries.all { it.label.isNotBlank() })
    }

    // HOME-001: Today is the start destination; every tab has its own route.
    @Test
    fun todayIsTheStartAndRoutesAreDistinct() {
        assertEquals(Routes.TODAY, TopTab.TODAY.route)
        assertEquals(TopTab.entries.size, TopTab.entries.map { it.route }.toSet().size)
    }

    // HOME-001: only the four top-level routes show the bar; screens opened above them do not.
    @Test
    fun tabForRouteFindsOnlyTopLevelRoutes() {
        TopTab.entries.forEach { assertEquals(it, TopTab.forRoute(it.route)) }
        listOf("placement", "word/1", null).forEach { assertEquals(null, TopTab.forRoute(it)) }
    }
}
