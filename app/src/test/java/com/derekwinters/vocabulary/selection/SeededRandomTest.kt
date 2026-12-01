package com.derekwinters.vocabulary.selection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Requirement IDs refer to docs/spec/selection.md. */
class SeededRandomTest {

    // SELECT-006: 64-bit FNV-1a, published test vectors.
    @Test
    fun fnv1a64Vectors() {
        assertEquals(0xcbf29ce484222325uL.toLong(), Fnv1a64.hash(""))
        assertEquals(0xaf63dc4c8601ec8cuL.toLong(), Fnv1a64.hash("a"))
        assertEquals(0x85944171f73967e8uL.toLong(), Fnv1a64.hash("foobar"))
    }

    // SELECT-006: FNV-1a runs over UTF-8 bytes.
    @Test
    fun fnv1a64HashesUtf8() {
        assertEquals(Fnv1a64.hash("café"), Fnv1a64.hash(String("café".toByteArray(Charsets.UTF_8), Charsets.UTF_8)))
        assertTrue(Fnv1a64.hash("é") != Fnv1a64.hash("e"))
    }

    // SELECT-006: SplitMix64 from seed 0, the reference outputs.
    @Test
    fun splitMix64Vectors() {
        val g = SplitMix64(0)
        assertEquals(0xe220a8397b1dcdafuL.toLong(), g.nextLong())
        assertEquals(0x6e789e6aa1b965f4uL.toLong(), g.nextLong())
        assertEquals(0x06c45d188009454fuL.toLong(), g.nextLong())
    }

    // SELECT-006: the seed string is `<installId>|<yyyy-MM-dd>|<purpose>`, and r = (next >>> 11) × 2⁻⁵³.
    @Test
    fun seedAndR() {
        val date = LocalDate.of(2026, 12, 4)
        val seed = Seeds.seed("install-1", date, "daily")
        assertEquals(0x7318b11413ebfb6euL.toLong(), seed)
        assertEquals(Fnv1a64.hash("install-1|2026-12-04|daily"), seed)
        val g = Seeds.generator("install-1", date, "daily")
        assertEquals(0.029280485929241595, g.nextDouble(), 0.0)
    }

    // SELECT-006: doubles lie in [0, 1); nextInt is floor(r × n).
    @Test
    fun ranges() {
        val g = SplitMix64(42)
        repeat(10_000) {
            val d = g.nextDouble()
            assertTrue(d >= 0.0 && d < 1.0)
            val i = g.nextInt(7)
            assertTrue(i in 0 until 7)
        }
        val a = SplitMix64(7)
        val b = SplitMix64(7)
        val expected = (a.nextDouble() * 5).toInt()
        assertEquals(expected, b.nextInt(5))
    }
}
