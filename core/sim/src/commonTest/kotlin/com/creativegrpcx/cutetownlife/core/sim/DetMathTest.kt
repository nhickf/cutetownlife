package com.creativegrpcx.cutetownlife.core.sim

import kotlin.math.abs
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DetMathTest {
    @Test
    fun powIsWithinAFewBitsOfThePlatformPow() {
        var x = 0.01
        while (x < 50.0) {
            for (y in listOf(0.45, -4.0, 0.5, 2.5)) {
                val expected = x.pow(y)
                val error = abs(DetMath.pow(x, y) - expected) / expected
                assertTrue(error < 1e-14, "pow($x, $y): relative error $error")
            }
            x *= 1.07
        }
    }

    @Test
    fun wholePowersAreRepeatedMultiplication() {
        assertEquals(1.0 / (1.2 * 1.2 * (1.2 * 1.2)), DetMath.pow(1.2, -4))
        assertEquals(1.0, DetMath.pow(3.7, 0))
        assertEquals(0.0, DetMath.pow(0.0, 0.45))
    }

    /**
     * The point of [DetMath]: these bits are pinned, so the JVM (this Mac's arm64 and CI's x86) and Kotlin/Native
     * (`iosSimulatorArm64Test`) must all compute exactly them. A platform `pow` doesn't promise that.
     */
    @Test
    fun theBitsAreTheSameOnEveryPlatform() {
        val got = PINNED.keys.map { (x, y) -> DetMath.pow(x, y).toRawBits() }
        assertEquals(PINNED.values.toList(), got)
    }

    private companion object {
        val PINNED: Map<Pair<Double, Double>, Long> = mapOf(
            (0.8 to 0.45) to 4606321892167482316L,
            (1.0 to 0.45) to 4607182418800017408L,
            (1.25 to 0.45) to 4607658130492551096L,
            (2.0 / 3.0 to 0.45) to 4605680185105152976L,
            (37.0 / 41.0 to 0.45) to 4606775800943675377L,
            (3.5 to 0.45) to 4610592716188958516L,
            (0.85 to -4.0) to 4611306301367295914L,
        )
    }
}
