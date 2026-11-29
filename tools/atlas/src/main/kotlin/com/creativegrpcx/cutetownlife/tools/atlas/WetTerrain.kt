package com.creativegrpcx.cutetownlife.tools.atlas

/**
 * The wet terrain recipe (docs/design/tools/wet_terrain.py, ported): a recoloured copy of the Cozy Farm terrain
 * sheet, used while it rains and for a while after. Same size and tile numbers as the source.
 */
object WetTerrain {
    /** Only the spring/summer terrain block is wet: tile columns 0..12, rows 0..17 (16 px tiles). */
    const val BLOCK_WIDTH = 13 * 16
    const val BLOCK_HEIGHT = 18 * 16

    /** Wet dirt goes darker than wet grass. */
    const val DIRT_FACTOR = 0.86
    const val GRASS_FACTOR = 0.95

    /** A hint of sky in the mud. */
    const val DIRT_BLUE = 6

    fun apply(source: Pixels): Pixels {
        val out = source.copy()
        val w = minOf(BLOCK_WIDTH, out.width)
        val h = minOf(BLOCK_HEIGHT, out.height)
        for (y in 0 until h) for (x in 0 until w) out[x, y] = wet(out[x, y])
        // Sheen: one light pixel on dirt, every 53rd step of a diagonal, so wet roads glint.
        for (y in 0 until h) {
            for (x in 0 until w) {
                val p = out[x, y]
                val (a, r, g, b) = channels(p)
                if (a != 0 && isDirt(r, g, b) && (x * 3 + y * 5) % 53 == 0) {
                    out[x, y] = argb(a, minOf(255, r + 40), minOf(255, g + 40), minOf(255, b + 55))
                }
            }
        }
        return out
    }

    /** One pixel through the recolour (without the sheen). */
    fun wet(p: Int): Int {
        val (a, r, g, b) = channels(p)
        if (a == 0) return p
        val dirt = isDirt(r, g, b) // brown family: roads, soil, banks
        val k = if (dirt) DIRT_FACTOR else GRASS_FACTOR
        val nr = (r * k).toInt()
        val ng = (g * k).toInt()
        var nb = (b * k).toInt()
        if (dirt) nb = minOf(255, nb + DIRT_BLUE)
        return argb(a, nr, ng, nb)
    }

    private fun isDirt(r: Int, g: Int, b: Int) = r > g && r > b

    private fun channels(p: Int) = listOf(p ushr 24 and 0xFF, p ushr 16 and 0xFF, p ushr 8 and 0xFF, p and 0xFF)
}

/** Packs four 0..255 channels into an ARGB int. */
fun argb(a: Int, r: Int, g: Int, b: Int): Int = (a shl 24) or (r shl 16) or (g shl 8) or b
