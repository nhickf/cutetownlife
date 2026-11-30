package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.ui.graphics.ImageBitmap
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * A look ready to draw (CTL-610): its creator layers recoloured once from their index sheets into one image of its
 * own, its plain layers straight from the atlas. Make it when the look is set ([Atlas.prepare], remembered), never
 * per frame; [characterSprites] and [CharacterPortrait] draw from it.
 */
class PreparedLook internal constructor(
    val look: CharacterLook,
    internal val image: ImageBitmap?,
    internal val sprites: Map<String, AtlasSprite>,
) {
    /** A recoloured layer's sprite by its name (`char/<layer>/<animation>-<direction>`), or null: draw from the atlas. */
    internal fun recoloured(name: String): AtlasSprite? = if (image == null) null else sprites[name]
}

/**
 * Prepares [look] (CTL-610): each layer the atlas lists as a creator layer is read from its index sheet, put in its
 * colours and packed into one image, made by [decode] (once a look). Plain layers, and every layer when the atlas
 * is a placeholder, draw by name from the atlas as before.
 */
@OptIn(ExperimentalResourceApi::class)
fun Atlas.prepare(
    look: CharacterLook,
    decode: (ByteArray) -> ImageBitmap = { it.decodeToImageBitmap() },
): PreparedLook {
    val atlasImage = image ?: return PreparedLook(look, null, emptyMap())

    // Every sprite of each creator layer: its own name, the index sheet's sprite and the layer's colours.
    class Job(val name: String, val from: AtlasSprite, val palette: List<Int>)
    val jobs = look.drawOrder.distinct().flatMap { id ->
        val layer = layers[id] ?: return@flatMap emptyList()
        val prefix = "char/${layer.sheet}/"
        sprites.filterKeys { it.startsWith(prefix) }.entries.sortedBy { it.key }.map { (key, s) ->
            Job("char/$id/${key.removePrefix(prefix)}", s, layer.palette)
        }
    }
    if (jobs.isEmpty()) return PreparedLook(look, null, emptyMap())

    // Shelves PREPARED_WIDTH px wide, in the order above.
    val places = ArrayList<AtlasSprite>(jobs.size)
    var x = 0
    var y = 0
    var shelf = 0
    for (job in jobs) {
        val s = job.from
        if (x > 0 && x + s.w > PREPARED_WIDTH) {
            y += shelf
            x = 0
            shelf = 0
        }
        places += s.copy(x = x, y = y)
        x += s.w
        shelf = maxOf(shelf, s.h)
    }
    val width = maxOf(PREPARED_WIDTH, jobs.maxOf { it.from.w })
    val height = y + shelf
    val pixels = IntArray(width * height)
    for ((job, place) in jobs.zip(places)) {
        val s = job.from
        val buffer = IntArray(s.w * s.h)
        atlasImage.readPixels(buffer, s.x, s.y, s.w, s.h)
        for (row in 0 until s.h) {
            for (col in 0 until s.w) {
                pixels[(place.y + row) * width + place.x + col] = indexToColour(buffer[row * s.w + col], job.palette)
            }
        }
    }
    val recoloured = decode(encodePng(width, height, pixels))
    return PreparedLook(look, recoloured, jobs.zip(places).associate { (job, place) -> job.name to place })
}

/** An index sheet's pixel in [palette]'s colours: transparent stays, index i (stored as i + 1) -> palette[i]. */
internal fun indexToColour(pixel: Int, palette: List<Int>): Int {
    if (pixel ushr 24 == 0) return 0
    return palette.getOrNull((pixel and 0xFFFFFF) - 1) ?: 0
}

/** How wide a prepared look's image is: two walk strips side by side. */
private const val PREPARED_WIDTH = 512

/**
 * An 8-bit RGBA PNG of [argb] (row by row), its pixels in stored (uncompressed) deflate blocks: no zlib in common
 * code, and the image only lives in memory until [Atlas.prepare] decodes it.
 */
internal fun encodePng(width: Int, height: Int, argb: IntArray): ByteArray {
    val raw = ByteArray(height * (1 + width * 4))
    var i = 0
    for (yy in 0 until height) {
        raw[i++] = 0 // filter: none
        for (xx in 0 until width) {
            val p = argb[yy * width + xx]
            raw[i++] = (p ushr 16).toByte()
            raw[i++] = (p ushr 8).toByte()
            raw[i++] = p.toByte()
            raw[i++] = (p ushr 24).toByte()
        }
    }
    val zlib = Bytes()
    zlib.byte(0x78)
    zlib.byte(0x01)
    var at = 0
    do {
        val n = minOf(65_535, raw.size - at)
        zlib.byte(if (at + n == raw.size) 1 else 0)
        zlib.byte(n and 0xFF)
        zlib.byte(n ushr 8)
        zlib.byte(n.inv() and 0xFF)
        zlib.byte((n.inv() ushr 8) and 0xFF)
        zlib.bytes(raw, at, n)
        at += n
    } while (at < raw.size)
    zlib.int(adler32(raw))

    val ihdr = Bytes().apply {
        int(width)
        int(height)
        byte(8) // bit depth
        byte(6) // colour type: RGBA
        byte(0)
        byte(0)
        byte(0)
    }
    val out = Bytes()
    out.bytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A), 0, 8)
    out.chunk("IHDR", ihdr.toByteArray())
    out.chunk("IDAT", zlib.toByteArray())
    out.chunk("IEND", ByteArray(0))
    return out.toByteArray()
}

/** A growing byte buffer (common code has no ByteArrayOutputStream). */
private class Bytes {
    private var data = ByteArray(1024)
    private var size = 0

    private fun room(n: Int) {
        if (size + n > data.size) data = data.copyOf(maxOf(data.size * 2, size + n))
    }

    fun byte(b: Int) {
        room(1)
        data[size++] = b.toByte()
    }

    fun bytes(src: ByteArray, from: Int, n: Int) {
        room(n)
        src.copyInto(data, size, from, from + n)
        size += n
    }

    fun int(v: Int) {
        byte(v ushr 24)
        byte(v ushr 16)
        byte(v ushr 8)
        byte(v)
    }

    fun chunk(type: String, body: ByteArray) {
        val typeBytes = type.encodeToByteArray()
        int(body.size)
        bytes(typeBytes, 0, 4)
        bytes(body, 0, body.size)
        int(crc32(typeBytes + body))
    }

    fun toByteArray(): ByteArray = data.copyOf(size)
}

private val CRC_TABLE = IntArray(256) { n ->
    var c = n
    repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
    c
}

private fun crc32(bytes: ByteArray): Int {
    var c = -1
    for (b in bytes) c = CRC_TABLE[(c xor b.toInt()) and 0xFF] xor (c ushr 8)
    return c.inv()
}

private fun adler32(bytes: ByteArray): Int {
    var a = 1
    var b = 0
    for (byte in bytes) {
        a = (a + (byte.toInt() and 0xFF)) % 65_521
        b = (b + a) % 65_521
    }
    return (b shl 16) or a
}
