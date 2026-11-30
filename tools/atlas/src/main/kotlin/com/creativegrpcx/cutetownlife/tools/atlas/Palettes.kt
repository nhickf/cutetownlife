package com.creativegrpcx.cutetownlife.tools.atlas

/**
 * The creator's colour tables (CTL-610). A style is cut once, as an index sheet: each pixel holds the index of
 * its colours across all the style's colour columns (0 transparent in all of them; index i is stored as opaque
 * `0xFF000000 or (i + 1)`), and each colour is a table from index to that colour's ARGB. The pack's colours don't
 * share one base: a darker colour merges shades another keeps apart (black hair), and a few columns differ in shape
 * (the suit, the sailor bow), so colour 0 can't be the base for every style; the index sheet always can.
 */
object Palettes {
    /** A style as an index sheet ([index], laid out like one column) and one table a colour ([colours]). */
    class Indexed(val index: Pixels, val colours: List<List<Int>>)

    /**
     * Indexes [columns] (an image and the x of its column) over [regions] (relative to a column). The index sheet is
     * [width] wide and as tall as the regions reach. Fails, naming the layer, when a region lies outside a column's
     * image; checks each table against the pack with [derive].
     */
    fun index(layers: List<String>, columns: List<Pair<Pixels, Int>>, regions: List<Rect>, width: Int): Indexed {
        for ((c, column) in columns.withIndex()) {
            val (image, x) = column
            for (r in regions) {
                if (x + r.x < 0 || r.y < 0 || x + r.x + r.w > image.width || r.y + r.h > image.height) {
                    throw AtlasException(
                        "${layers[c]}: ${x + r.x},${r.y} ${r.w}x${r.h} is outside its image " +
                            "(${image.width}x${image.height})",
                    )
                }
            }
        }
        val index = Pixels(width, regions.maxOf { it.y + it.h })
        val tuples = LinkedHashMap<List<Int>, Int>()
        for (r in regions) {
            for (py in r.y until r.y + r.h) {
                for (px in r.x until r.x + r.w) {
                    val tuple = columns.map { (image, x) -> clear(image[x + px, py]) }
                    if (tuple.all { it == 0 }) continue
                    val i = tuples.getOrPut(tuple) { tuples.size }
                    index[px, py] = indexColour(i)
                }
            }
        }
        val colours = columns.indices.map { c -> tuples.keys.map { it[c] } }
        // Each table reproduces its column: what derive finds from the index sheet is the table.
        for ((c, column) in columns.withIndex()) {
            val found = derive(layers[c], index, 0, column.first, column.second, regions)
            for ((from, to) in found) {
                if (colours[c][(from and 0xFFFFFF) - 1] != to) throw AtlasException("${layers[c]}: table mismatch")
            }
        }
        return Indexed(index, colours)
    }

    /** Index [i]'s pixel in an index sheet. */
    fun indexColour(i: Int): Int = (0xFF000000.toInt()) or (i + 1)

    /**
     * The table taking [base] (its column at [baseX]) to [target] (its column at [x]) over [regions] (relative to
     * the column): source ARGB -> target ARGB, without the colours that stay the same. Every fully transparent
     * pixel counts as one colour (0). Fails, naming [layer], when one source colour becomes two target colours, or a
     * region lies outside either image.
     */
    fun derive(layer: String, base: Pixels, baseX: Int, target: Pixels, x: Int, regions: List<Rect>): Map<Int, Int> {
        val table = HashMap<Int, Int>()
        for (r in regions) {
            for ((image, at) in listOf(base to baseX, target to x)) {
                if (at + r.x < 0 || r.y < 0 || at + r.x + r.w > image.width || r.y + r.h > image.height) {
                    throw AtlasException(
                        "$layer: ${at + r.x},${r.y} ${r.w}x${r.h} is outside its image (${image.width}x${image.height})",
                    )
                }
            }
            for (py in r.y until r.y + r.h) {
                for (px in r.x until r.x + r.w) {
                    val from = clear(base[baseX + px, py])
                    val to = clear(target[x + px, py])
                    val had = table.putIfAbsent(from, to)
                    if (had != null && had != to) {
                        throw AtlasException(
                            "$layer: colour ${hex(from)} of its base becomes both ${hex(had)} and ${hex(to)} " +
                                "(at $px,$py of its column): it doesn't map one to one",
                        )
                    }
                }
            }
        }
        return table.filter { (from, to) -> from != to }
    }

    /** An index sheet's [pixels] in one colour: index i -> [colours]`[i]` (what the app does once a look). */
    fun apply(pixels: Pixels, colours: List<Int>): Pixels = Pixels(
        pixels.width,
        pixels.height,
        IntArray(pixels.argb.size) { i ->
            val p = pixels.argb[i]
            if (p ushr 24 == 0) 0 else colours[(p and 0xFFFFFF) - 1]
        },
    )

    /** A colour as `aarrggbb`, as atlas.json writes it. */
    fun hex(argb: Int): String = "%08x".format(argb)

    /** Fully transparent pixels as one colour, 0. */
    fun clear(argb: Int): Int = if (argb ushr 24 == 0) 0 else argb
}
