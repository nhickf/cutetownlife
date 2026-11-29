package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PackerTest {
    @Test
    fun shelves_keep_a_gap_and_never_overlap() {
        val sizes = (1..60).associate { "s$it" to ((it * 7) % 41 + 1 to (it * 13) % 37 + 1) }
        val packing = Packer.pack(sizes)
        val rects = packing.places.values.toList()
        assertEquals(sizes.keys, packing.places.keys)
        for (i in rects.indices) {
            val r = rects[i]
            assertTrue(r.x + r.w <= packing.width && r.y + r.h <= packing.height)
            // Grown by the 1 px gap, no two rectangles touch either.
            for (j in i + 1 until rects.size) {
                val o = rects[j]
                assertFalse(grow(r).overlaps(o) || grow(o).overlaps(r), "$r and $o")
            }
        }
        assertEquals(packing, Packer.pack(sizes.entries.reversed().associate { it.key to it.value }), "order-free")
    }

    private fun grow(r: Rect) = Rect(r.x, r.y, r.w + Packer.GAP, r.h + Packer.GAP)

    @Test
    fun too_much_art_for_2048_fails() {
        assertFailsWith<AtlasException> { Packer.pack((1..5).associate { "big$it" to (1500 to 1500) }) }
        assertFailsWith<AtlasException> { Packer.pack(mapOf("wide" to (2049 to 1))) }
    }

    @Test
    fun png_round_trips_and_has_no_extra_chunks() {
        val pixels =
            Pixels(3, 2, intArrayOf(0, 0x80FF0000.toInt(), -1, 0xFF00FF00.toInt(), 0x12345678, 0xFF0000FF.toInt()))
        val bytes = encodePng(pixels)
        val file = File(Files.createTempDirectory("png").toFile(), "p.png").apply { writeBytes(bytes) }
        assertContentEquals(pixels.argb, readPng(file).argb)
        val text = String(bytes, Charsets.ISO_8859_1)
        for (chunk in listOf("tIME", "tEXt", "iTXt", "zTXt", "gAMA", "pHYs")) assertFalse(chunk in text, chunk)
    }
}
