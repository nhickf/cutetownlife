package com.creativegrpcx.cutetownlife.tools.atlas

/** Where a sprite sits in the atlas. */
data class Rect(val x: Int, val y: Int, val w: Int, val h: Int) {
    fun overlaps(o: Rect) = x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
}

/** A packed atlas: its power-of-two size and each sprite's place. */
data class Packing(val width: Int, val height: Int, val places: Map<String, Rect>)

/**
 * Shelf packing: sprites sorted by height (tallest first) then name, laid left to right in shelves with a [gap] of
 * transparent pixels between them. Tries every power-of-two width up to [maxSize] and keeps the smallest area
 * (then the squarer, then the narrower), so the result depends only on the sizes and names.
 */
object Packer {
    const val MAX_SIZE = 2048
    const val GAP = 1

    fun pack(sizes: Map<String, Pair<Int, Int>>, maxSize: Int = MAX_SIZE, gap: Int = GAP): Packing {
        val order = sizes.entries.sortedWith(
            compareByDescending<Map.Entry<String, Pair<Int, Int>>> { it.value.second }.thenBy { it.key },
        )
        var best: Packing? = null
        var width = 1
        while (width <= maxSize) {
            val packing = shelves(order, width, gap)
            if (packing != null && packing.height <= maxSize && (best == null || better(packing, best))) best = packing
            width *= 2
        }
        return best ?: throw AtlasException("the sprites don't fit in $maxSize x $maxSize")
    }

    private fun better(a: Packing, b: Packing): Boolean {
        val areaA = a.width.toLong() * a.height
        val areaB = b.width.toLong() * b.height
        if (areaA != areaB) return areaA < areaB
        val sideA = maxOf(a.width, a.height)
        val sideB = maxOf(b.width, b.height)
        if (sideA != sideB) return sideA < sideB
        return a.width < b.width
    }

    private fun shelves(order: List<Map.Entry<String, Pair<Int, Int>>>, width: Int, gap: Int): Packing? {
        val places = LinkedHashMap<String, Rect>()
        var x = 0
        var y = 0
        var shelf = 0
        for ((name, size) in order) {
            val (w, h) = size
            if (w > width) return null
            if (x > 0 && x + w > width) {
                y += shelf + gap
                x = 0
                shelf = 0
            }
            places[name] = Rect(x, y, w, h)
            x += w + gap
            shelf = maxOf(shelf, h)
        }
        return Packing(width, nextPowerOfTwo(maxOf(1, y + shelf)), places)
    }

    private fun nextPowerOfTwo(n: Int): Int {
        var p = 1
        while (p < n) p *= 2
        return p
    }
}
