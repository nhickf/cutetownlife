package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Tile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * CTL-877: the neighbours' spots in village-v1.tmj (docs/design/tools/gen_neighbours.py): every `nb-*` spawn is a
 * walkable tile the walk from `player-start` reaches, sits on no other spawn or door, and the spots the ticket names
 * are all there.
 */
class NeighbourSpotsTest {
    private val village = RealMaps.map("village-v1")
    private val grid: CollisionGrid = RealMaps.grid(village)
    private val spots = village.spawns.filterKeys { it.startsWith("nb-") }

    @Test
    fun everySpotTheTicketNamesIsThere() {
        val expected = listOf("nb-farm", "nb-animals", "nb-jobs", "nb-pond", "nb-river", "nb-pier") +
            (1..4).map { "nb-stall-$it" } + (1..4).map { "nb-home-$it" }
        assertEquals(expected.sorted(), spots.keys.sorted())
    }

    @Test
    fun everySpotIsAWalkableTileReachedFromTheStart() {
        val start = village.tileAt(assertNotNull(village.spawns["player-start"]))
        for ((name, at) in spots) {
            val tile = village.tileAt(at)
            assertTrue(grid.isWalkable(tile), "$name at $tile is blocked")
            assertNotNull(findPath(grid, start, tile), "$name at $tile can't be reached from the start")
        }
    }

    @Test
    fun everySpotHasATileOfItsOwn() {
        val others = village.spawns.filterKeys { !it.startsWith("nb-") }.values.map(village::tileAt).toSet()
        val tiles = spots.values.map(village::tileAt)
        assertEquals(tiles.size, tiles.toSet().size, "two spots share a tile")
        assertTrue(tiles.none { it in others }, "a spot is on another spawn")
        assertTrue(tiles.none { grid.doorAt(it) != null }, "a spot is on a door")
    }

    @Test
    fun theFishingSpotsFaceWater() {
        // CTL-914: whichever side the studio's village puts the water on.
        fun near(name: String): Boolean {
            val t = village.tileAt(spots.getValue(name))
            return listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0).any { (dx, dy) ->
                !grid.isWalkable(Tile(t.x + dx, t.y + dy))
            }
        }
        assertTrue(near("nb-pond"), "the pond's bank faces the water")
        assertTrue(near("nb-river"), "the river's bank faces the water")
    }
}
