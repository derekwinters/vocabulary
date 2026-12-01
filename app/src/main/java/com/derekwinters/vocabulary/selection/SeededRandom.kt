package com.derekwinters.vocabulary.selection

import java.time.LocalDate

/**
 * A source of random numbers that can be injected (PLACE-006) and repeated exactly (SELECT-006).
 */
interface RandomSource {
    /** The next 64 random bits. */
    fun nextLong(): Long

    /** SELECT-006: (next >>> 11) × 2⁻⁵³, uniform in [0, 1). */
    fun nextDouble(): Double = (nextLong() ushr 11) * DOUBLE_UNIT

    /** A uniform index in 0 until [bound]: floor(nextDouble() × bound). */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive: $bound" }
        return (nextDouble() * bound).toInt().coerceAtMost(bound - 1)
    }

    companion object {
        /** 2⁻⁵³. */
        const val DOUBLE_UNIT = 1.0 / (1L shl 53)
    }
}

/**
 * SplitMix64 (Steele, Lea and Flood, 2014), the generator SELECT-006 names. Each output adds the
 * golden-ratio increment to the state and mixes it.
 */
class SplitMix64(seed: Long) : RandomSource {
    private var state: ULong = seed.toULong()

    override fun nextLong(): Long {
        state += GOLDEN_GAMMA
        var z = state
        z = (z xor (z shr 30)) * MIX_1
        z = (z xor (z shr 27)) * MIX_2
        return (z xor (z shr 31)).toLong()
    }

    private companion object {
        const val GOLDEN_GAMMA: ULong = 0x9E3779B97F4A7C15uL
        const val MIX_1: ULong = 0xBF58476D1CE4E5B9uL
        const val MIX_2: ULong = 0x94D049BB133111EBuL
    }
}

/** 64-bit FNV-1a over UTF-8 bytes (SELECT-006). */
object Fnv1a64 {
    private const val OFFSET_BASIS: ULong = 0xcbf29ce484222325uL
    private const val PRIME: ULong = 0x100000001b3uL

    fun hash(text: String): Long {
        var h = OFFSET_BASIS
        for (b in text.toByteArray(Charsets.UTF_8)) {
            h = (h xor (b.toUByte().toULong())) * PRIME
        }
        return h.toLong()
    }
}

/** SELECT-006: the seed of a draw, and its generator. */
object Seeds {
    /** FNV-1a 64 of `<installId>|<yyyy-MM-dd>|<purpose>`. */
    fun seed(installId: String, date: LocalDate, purpose: String): Long = Fnv1a64.hash("$installId|$date|$purpose")

    fun generator(installId: String, date: LocalDate, purpose: String): SplitMix64 = SplitMix64(seed(installId, date, purpose))
}
