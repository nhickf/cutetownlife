package com.creativegrpcx.cutetownlife.core.sim

import kotlin.math.roundToLong

/**
 * Powers that give the same bits on every platform the engine runs on (the JVM on x86 and arm64, Kotlin/Native on
 * iOS). They use only `+ − × ÷`, which IEEE 754 rounds the same way everywhere; `kotlin.math.pow` is a platform call
 * whose last bit may differ between CPUs, and one bit is enough to move a stall's price tier or a save hash.
 */
internal object DetMath {
    // ln 2 split in two (fdlibm's split): HI has its low 32 bits zero, so k × HI is exact for any k used here.
    private const val LN2_HI = 6.93147180369123816490e-01
    private const val LN2_LO = 1.90821492927058770002e-10
    private const val SQRT_2 = 1.4142135623730951
    private const val LN_TERMS = 16 // |s| ≤ 0.172, so s^33 / 33 is far below a double's last bit
    private const val EXP_TERMS = 24 // |r| ≤ 0.347, so r^25 / 25! is far below it too

    /** [x] to the whole power [n], by repeated squaring (exact steps, a fixed order). */
    fun pow(x: Double, n: Int): Double {
        var result = 1.0
        var base = x
        var e = if (n < 0) -n.toLong() else n.toLong()
        while (e > 0) {
            if (e and 1L == 1L) result *= base
            base *= base
            e = e shr 1
        }
        return if (n < 0) 1.0 / result else result
    }

    /** [x] (≥ 0) to the power [y] (> 0 when [x] is 0): `exp(y × ln x)`. */
    fun pow(x: Double, y: Double): Double {
        require(x >= 0.0 && x.isFinite()) { "pow needs a finite x ≥ 0, got $x" }
        if (x == 0.0) {
            require(y > 0.0) { "pow(0, $y) is undefined here" }
            return 0.0
        }
        return exp(y * ln(x))
    }

    /** The natural log of [x] (finite, > 0). */
    fun ln(x: Double): Double {
        require(x > 0.0 && x.isFinite()) { "ln needs a finite x > 0, got $x" }
        // x = m × 2^k with m in [√2/2, √2]: halving and doubling are exact.
        var m = x
        var k = 0
        while (m >= 2.0) {
            m /= 2.0
            k++
        }
        while (m < 1.0) {
            m *= 2.0
            k--
        }
        if (m > SQRT_2) {
            m /= 2.0
            k++
        }
        // ln m = 2 atanh(s) = 2 (s + s³/3 + s⁵/5 + …), s = (m − 1) / (m + 1).
        val s = (m - 1.0) / (m + 1.0)
        val s2 = s * s
        var term = s
        var sum = 0.0
        for (i in 0 until LN_TERMS) {
            sum += term / (2 * i + 1)
            term *= s2
        }
        val kLn2 = k * LN2_HI + k * LN2_LO
        return kLn2 + 2.0 * sum
    }

    /** e to the power [z]. */
    fun exp(z: Double): Double {
        require(!z.isNaN()) { "exp of NaN" }
        if (z > 709.78) return Double.POSITIVE_INFINITY
        if (z < -745.13) return 0.0
        // z = k ln 2 + r with |r| ≤ ln 2 / 2; e^z = 2^k × e^r.
        val k = (z / (LN2_HI + LN2_LO)).roundToLong()
        val r = (z - k * LN2_HI) - k * LN2_LO
        var p = 1.0
        for (i in EXP_TERMS downTo 1) p = 1.0 + p * r / i
        var result = p
        repeat(if (k < 0) (-k).toInt() else k.toInt()) { result = if (k < 0) result / 2.0 else result * 2.0 }
        return result
    }
}
