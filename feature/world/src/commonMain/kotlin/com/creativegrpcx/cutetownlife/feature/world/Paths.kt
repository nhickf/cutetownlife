package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Tile
import kotlin.math.abs

/** Tiles walked for each minute on the engine's clock (Design Review B6: walking is 1 min per 6 tiles). */
const val TILES_PER_WALK_MINUTE = 6

/**
 * The shortest walk from [from] to [to] on [grid] in 4 directions (A*, Manhattan distance), without [from] itself;
 * empty when already there, null when [to] can't be reached. A blocked [to] that holds a door is still a goal (the
 * walker bumps into it and goes through). [blocked] tiles are never walked (none of the farm's: crops are walk-through, CTL-989). The same input always
 * gives the same path.
 */
fun findPath(grid: CollisionGrid, from: Tile, to: Tile, blocked: Set<Tile> = emptySet()): List<Tile>? {
    if (from == to) return emptyList()
    if (to in blocked || (!grid.isWalkable(to) && grid.doorAt(to) == null)) return null
    val width = grid.width
    val size = width * grid.height
    val index = { t: Tile -> t.y * width + t.x }
    val cameFrom = IntArray(size) { -1 }
    val cost = IntArray(size) { Int.MAX_VALUE }
    val open = MinHeap()
    var order = 0L
    fun push(cell: Int, g: Int) {
        val f = g + abs(cell % width - to.x) + abs(cell / width - to.y)
        // f first, then insertion order: ties go to the tile queued first.
        open.push((f.toLong() shl 40) or (order++ shl 20) or cell.toLong())
    }
    val start = index(from)
    val goal = index(to)
    cost[start] = 0
    push(start, 0)
    while (open.isNotEmpty()) {
        val cell = (open.pop() and CELL_MASK).toInt()
        if (cell == goal) break
        val g = cost[cell]
        for ((dx, dy) in STEPS) {
            val next = Tile(cell % width + dx, cell / width + dy)
            if (next.x !in 0 until width || next.y !in 0 until grid.height) continue
            if (next != to && (!grid.isWalkable(next) || next in blocked)) continue
            val n = index(next)
            if (g + 1 < cost[n]) {
                cost[n] = g + 1
                cameFrom[n] = cell
                push(n, g + 1)
            }
        }
    }
    if (cameFrom[goal] == -1) return null
    val path = ArrayList<Tile>()
    var at = goal
    while (at != start) {
        path += Tile(at % width, at / width)
        at = cameFrom[at]
    }
    return path.asReversed()
}

private const val CELL_MASK = (1L shl 20) - 1

private val STEPS = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)

/** A binary min-heap of longs (common code has no priority queue). */
private class MinHeap {
    private var items = LongArray(64)
    private var count = 0

    fun isNotEmpty(): Boolean = count > 0

    fun push(value: Long) {
        if (count == items.size) items = items.copyOf(count * 2)
        var i = count++
        items[i] = value
        while (i > 0) {
            val parent = (i - 1) / 2
            if (items[parent] <= items[i]) break
            swap(i, parent)
            i = parent
        }
    }

    fun pop(): Long {
        val top = items[0]
        items[0] = items[--count]
        var i = 0
        while (true) {
            val l = 2 * i + 1
            val r = l + 1
            var smallest = i
            if (l < count && items[l] < items[smallest]) smallest = l
            if (r < count && items[r] < items[smallest]) smallest = r
            if (smallest == i) break
            swap(i, smallest)
            i = smallest
        }
        return top
    }

    private fun swap(a: Int, b: Int) {
        val t = items[a]
        items[a] = items[b]
        items[b] = t
    }
}
