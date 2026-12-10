package com.creativegrpcx.cutetownlife.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** A QR symbol's modules, [size] x [size]; true = dark. */
class QrMatrix(val size: Int, private val dark: BooleanArray) {
    init {
        require(dark.size == size * size) { "A $size x $size symbol needs ${size * size} modules, got ${dark.size}" }
    }

    operator fun get(x: Int, y: Int): Boolean = dark[y * size + x]

    /** Each row as a string, `#` for a dark module and `.` for a light one. */
    fun rows(): List<String> = List(size) { y -> String(CharArray(size) { x -> if (get(x, y)) '#' else '.' }) }

    override fun equals(other: Any?): Boolean =
        other is QrMatrix && size == other.size && dark.contentEquals(other.dark)

    override fun hashCode(): Int = 31 * size + dark.contentHashCode()

    override fun toString(): String = rows().joinToString("\n")
}

/** A small QR encoder: byte mode, error correction M, versions 1 to 7 (ISO/IEC 18004). */
object QrCode {
    /** The most bytes a symbol holds here: version 7 at error correction M (122). */
    const val MAX_BYTES: Int = 122

    private const val MAX_VERSION = 7

    // Per version 1..7 at level M: data codewords, error correction codewords a block, blocks.
    private val DATA_WORDS = intArrayOf(16, 28, 44, 64, 86, 108, 124)
    private val EC_WORDS = intArrayOf(10, 16, 26, 18, 24, 16, 18)
    private val BLOCKS = intArrayOf(1, 1, 1, 2, 2, 4, 4)
    private val ALIGNMENT = listOf(
        emptyList(),
        listOf(6, 18),
        listOf(6, 22),
        listOf(6, 26),
        listOf(6, 30),
        listOf(6, 34),
        listOf(6, 22, 38),
    )

    /**
     * Encodes [text] (UTF-8) in byte mode, error correction M, the smallest version 1–7 that fits; [mask] null picks
     * the mask by the standard's penalty rules (ISO/IEC 18004 §8.8.2), else 0..7. Throws IllegalArgumentException when
     * it doesn't fit.
     */
    fun encode(text: String, mask: Int? = null): QrMatrix {
        require(mask == null || mask in 0..7) { "Mask must be 0..7, was $mask" }
        val bytes = text.encodeToByteArray()
        require(bytes.size <= MAX_BYTES) { "${bytes.size} bytes don't fit a QR code here (at most $MAX_BYTES)" }
        val version = (1..MAX_VERSION).first { bytes.size <= DATA_WORDS[it - 1] - 2 }
        val codewords = interleave(version, dataWords(version, bytes))
        val size = 17 + 4 * version
        val base = Grid(size)
        base.drawFunctionPatterns(version)
        base.place(codewords)
        val chosen = mask ?: (0..7).minBy { m -> base.withMask(m).penalty() }
        return base.withMask(chosen).toMatrix()
    }

    private fun dataWords(version: Int, bytes: ByteArray): ByteArray {
        val capacity = DATA_WORDS[version - 1] * 8
        val bits = ArrayList<Boolean>()
        fun put(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value shr i) and 1 == 1)
        }
        put(0b0100, 4)
        put(bytes.size, 8)
        for (b in bytes) put(b.toInt() and 0xFF, 8)
        put(0, minOf(4, capacity - bits.size))
        while (bits.size % 8 != 0) bits.add(false)
        val out = ByteArray(DATA_WORDS[version - 1])
        for (i in 0 until bits.size / 8) {
            var v = 0
            for (j in 0 until 8) v = (v shl 1) or (if (bits[i * 8 + j]) 1 else 0)
            out[i] = v.toByte()
        }
        var pad = 0xEC
        for (i in bits.size / 8 until out.size) {
            out[i] = pad.toByte()
            pad = pad xor (0xEC xor 0x11)
        }
        return out
    }

    private fun interleave(version: Int, data: ByteArray): ByteArray {
        val blocks = BLOCKS[version - 1]
        val ecLen = EC_WORDS[version - 1]
        val per = data.size / blocks
        val dataBlocks = List(blocks) { data.copyOfRange(it * per, (it + 1) * per) }
        val generator = reedSolomonGenerator(ecLen)
        val ecBlocks = dataBlocks.map { reedSolomonRemainder(it, generator) }
        val out = ArrayList<Byte>()
        for (i in 0 until per) for (b in dataBlocks) out.add(b[i])
        for (i in 0 until ecLen) for (b in ecBlocks) out.add(b[i])
        return out.toByteArray()
    }

    private val EXP = IntArray(512)
    private val LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            EXP[i] = x
            LOG[x] = i
            x = x shl 1
            if (x >= 256) x = x xor 0x11D
        }
        for (i in 255 until 512) EXP[i] = EXP[i - 255]
    }

    private fun multiply(a: Int, b: Int): Int = if (a == 0 || b == 0) 0 else EXP[LOG[a] + LOG[b]]

    /** The generator polynomial's coefficients below its leading 1, highest power first. */
    private fun reedSolomonGenerator(degree: Int): IntArray {
        val result = IntArray(degree)
        result[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in 0 until degree) {
                result[j] = multiply(result[j], root)
                if (j + 1 < degree) result[j] = result[j] xor result[j + 1]
            }
            root = multiply(root, 2)
        }
        return result
    }

    private fun reedSolomonRemainder(data: ByteArray, generator: IntArray): ByteArray {
        val result = IntArray(generator.size)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor result[0]
            for (i in 0 until result.size - 1) result[i] = result[i + 1]
            result[result.size - 1] = 0
            for (i in result.indices) result[i] = result[i] xor multiply(generator[i], factor)
        }
        return ByteArray(result.size) { result[it].toByte() }
    }

    /** The modules while they are built; [isFunction] marks what data and masks must leave alone. */
    private class Grid(val size: Int, val dark: BooleanArray = BooleanArray(size * size)) {
        val isFunction = BooleanArray(size * size)
        var version = 0

        fun fn(x: Int, y: Int, value: Boolean) {
            dark[y * size + x] = value
            isFunction[y * size + x] = true
        }

        fun drawFunctionPatterns(version: Int) {
            this.version = version
            for (i in 0 until size) {
                fn(6, i, i % 2 == 0)
                fn(i, 6, i % 2 == 0)
            }
            for ((cx, cy) in listOf(3 to 3, size - 4 to 3, 3 to size - 4)) {
                for (dy in -4..4) {
                    for (dx in -4..4) {
                        val x = cx + dx
                        val y = cy + dy
                        if (x !in 0 until size || y !in 0 until size) continue
                        val d = max(abs(dx), abs(dy))
                        fn(x, y, d != 2 && d != 4)
                    }
                }
            }
            val positions = ALIGNMENT[version - 1]
            for (cx in positions) {
                for (cy in positions) {
                    val onFinder = (cx == positions.first() && cy == positions.first()) ||
                        (cx == positions.first() && cy == positions.last()) ||
                        (cx == positions.last() && cy == positions.first())
                    if (onFinder) continue
                    for (dy in -2..2) for (dx in -2..2) fn(cx + dx, cy + dy, max(abs(dx), abs(dy)) != 1)
                }
            }
            drawFormat(0)
            drawVersion()
        }

        fun drawFormat(mask: Int) {
            val data = mask // error correction M is 00
            var rem = data
            for (i in 0 until 10) rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
            val bits = ((data shl 10) or rem) xor 0x5412
            fun bit(i: Int) = (bits ushr i) and 1 == 1
            for (i in 0..5) fn(8, i, bit(i))
            fn(8, 7, bit(6))
            fn(8, 8, bit(7))
            fn(7, 8, bit(8))
            for (i in 9..14) fn(14 - i, 8, bit(i))
            for (i in 0..7) fn(size - 1 - i, 8, bit(i))
            for (i in 8..14) fn(8, size - 15 + i, bit(i))
            fn(8, size - 8, true)
        }

        private fun drawVersion() {
            if (version < 7) return
            var rem = version
            for (i in 0 until 12) rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
            val bits = (version shl 12) or rem
            for (i in 0 until 18) {
                val bit = (bits ushr i) and 1 == 1
                val a = size - 11 + i % 3
                val b = i / 3
                fn(a, b, bit)
                fn(b, a, bit)
            }
        }

        fun place(codewords: ByteArray) {
            var i = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (vert in 0 until size) {
                    for (j in 0..1) {
                        val x = right - j
                        val upward = ((right + 1) and 2) == 0
                        val y = if (upward) size - 1 - vert else vert
                        if (!isFunction[y * size + x] && i < codewords.size * 8) {
                            dark[y * size + x] = (codewords[i ushr 3].toInt() ushr (7 - (i and 7))) and 1 == 1
                            i++
                        }
                    }
                }
                right -= 2
            }
        }

        fun withMask(mask: Int): Grid {
            val g = Grid(size, dark.copyOf())
            isFunction.copyInto(g.isFunction)
            g.version = version
            for (y in 0 until size) {
                for (x in 0 until size) {
                    if (isFunction[y * size + x]) continue
                    val invert = when (mask) {
                        0 -> (x + y) % 2 == 0
                        1 -> y % 2 == 0
                        2 -> x % 3 == 0
                        3 -> (x + y) % 3 == 0
                        4 -> (x / 3 + y / 2) % 2 == 0
                        5 -> x * y % 2 + x * y % 3 == 0
                        6 -> (x * y % 2 + x * y % 3) % 2 == 0
                        else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                    }
                    if (invert) g.dark[y * size + x] = !g.dark[y * size + x]
                }
            }
            g.drawFormat(mask)
            return g
        }

        fun toMatrix() = QrMatrix(size, dark.copyOf())

        fun penalty(): Int {
            var total = 0
            fun at(x: Int, y: Int) = dark[y * size + x]
            // Rule 1: runs of five or more.
            for (horizontal in listOf(true, false)) {
                for (a in 0 until size) {
                    var run = 1
                    for (b in 1 until size) {
                        val same = if (horizontal) at(b, a) == at(b - 1, a) else at(a, b) == at(a, b - 1)
                        if (same) {
                            run++
                        } else {
                            if (run >= 5) total += 3 + (run - 5)
                            run = 1
                        }
                    }
                    if (run >= 5) total += 3 + (run - 5)
                }
            }
            // Rule 2: 2 x 2 blocks of one colour.
            for (y in 0 until size - 1) {
                for (x in 0 until size - 1) {
                    val c = at(x, y)
                    if (c == at(x + 1, y) && c == at(x, y + 1) && c == at(x + 1, y + 1)) total += 3
                }
            }
            // Rule 3: the finder-like pattern with four light modules on one side.
            val a = booleanArrayOf(true, false, true, true, true, false, true, false, false, false, false)
            val b = a.reversedArray()
            for (horizontal in listOf(true, false)) {
                for (line in 0 until size) {
                    for (start in 0..size - 11) {
                        var matchA = true
                        var matchB = true
                        for (k in 0 until 11) {
                            val v = if (horizontal) at(start + k, line) else at(line, start + k)
                            if (v != a[k]) matchA = false
                            if (v != b[k]) matchB = false
                        }
                        if (matchA) total += 40
                        if (matchB) total += 40
                    }
                }
            }
            // Rule 4: the share of dark modules away from half.
            val darkCount = dark.count { it }
            val percent = darkCount * 100 / (size * size)
            total += abs(percent - 50) / 5 * 10
            return total
        }
    }
}

/**
 * Draws [text]'s QR code as whole art-px squares: [moduleArtPx] art px a module, a [quietZone]-module light border,
 * dark on light.
 */
@Composable
fun QrCodeView(
    text: String,
    modifier: Modifier = Modifier,
    moduleArtPx: Int = 2,
    quietZone: Int = 4,
    dark: Color = Color.Black,
    light: Color = Color.White,
) {
    val matrix = remember(text) { QrCode.encode(text) }
    val scale = CuteTown.scale
    val modules = matrix.size + 2 * quietZone
    Canvas(
        modifier
            .size(scale.dp(modules * moduleArtPx))
            .semantics { contentDescription = "QR code" },
    ) {
        val unit = max(1, (moduleArtPx * scale.px(this)).roundToInt()).toFloat()
        drawRect(light, Offset.Zero, Size(unit * modules, unit * modules))
        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (matrix[x, y]) {
                    drawRect(
                        dark,
                        Offset((x + quietZone) * unit, (y + quietZone) * unit),
                        Size(unit, unit),
                    )
                }
            }
        }
    }
}
