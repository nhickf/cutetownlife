package com.creativegrpcx.cutetownlife.core.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SeededRandomTest {
    @Test
    fun matchesTheWebPrototype() {
        // Values printed by the prototype's mulberry32 (JavaScript) for seed 42.
        val random = SeededRandom(42)
        assertEquals(0.6011037519201636, random.nextDouble())
        assertEquals(0.44829055899754167, random.nextDouble())
        assertEquals(0.8524657934904099, random.nextDouble())
    }

    @Test
    fun theSameStateContinuesTheSameSequence() {
        val first = SeededRandom(7)
        repeat(10) { first.nextDouble() }
        val resumed = SeededRandom(first.state)
        assertEquals(first.nextDouble(), resumed.nextDouble())
    }

    @Test
    fun intsStayInRange() {
        val random = SeededRandom(1)
        repeat(1_000) {
            val value = random.nextInt(50, 150)
            assertTrue(value in 50 until 150, "got $value")
        }
    }
}
