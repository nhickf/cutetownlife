package com.creativegrpcx.cutetownlife.core.sim

/**
 * The game's only source of randomness: mulberry32, ported from the web prototype so the same seed gives the
 * same numbers on every platform. Never use `kotlin.random` or the clock in game rules.
 *
 * The whole generator is one Int, [state], which is saved with the game so a loaded save continues
 * the same sequence.
 */
class SeededRandom(seed: Int) {
    var state: Int = seed
        private set

    /** A double in [0, 1). */
    fun nextDouble(): Double {
        state += GOLDEN_GAMMA
        var t = state
        t = (t xor (t ushr 15)) * (t or 1)
        t = t xor (t + (t xor (t ushr 7)) * (t or 61))
        return (t xor (t ushr 14)).toUInt().toDouble() / TWO_POW_32
    }

    /** An int in [from, until). */
    fun nextInt(from: Int, until: Int): Int {
        require(until > from) { "empty range $from until $until" }
        return from + (nextDouble() * (until - from)).toInt()
    }

    private companion object {
        const val GOLDEN_GAMMA = 0x6D2B79F5
        const val TWO_POW_32 = 4294967296.0
    }
}
