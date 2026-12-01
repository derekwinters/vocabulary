package com.derekwinters.vocabulary.ui.why

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/** Requirement IDs refer to docs/spec/transparency.md (WHY-). */
class WhyViewModelsTest {

    // WHY-007: every "How it works" ViewModel is read-only: its only public methods are the
    // getters of its state, so no screen there can change data.
    @Test
    fun viewModelsExposeNoWriteMethods() {
        val viewModels = listOf(
            WordChoicesViewModel::class.java,
            TraceViewModel::class.java,
            TagWeightsViewModel::class.java,
            TagVotesViewModel::class.java,
            LevelHistoryViewModel::class.java,
            PlacementsViewModel::class.java,
            PlacementDetailViewModel::class.java,
        )
        viewModels.forEach { cls ->
            val methods = cls.declaredMethods.filter { Modifier.isPublic(it.modifiers) && !it.isSynthetic }
            assertTrue("${cls.simpleName} has no state", methods.isNotEmpty())
            methods.forEach { m ->
                assertTrue("${cls.simpleName}.${m.name} is not a getter", m.name.startsWith("get"))
                assertEquals("${cls.simpleName}.${m.name} takes arguments", 0, m.parameterCount)
            }
        }
    }
}
