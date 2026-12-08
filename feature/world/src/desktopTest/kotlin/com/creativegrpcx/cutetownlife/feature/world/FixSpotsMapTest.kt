package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FixSpots
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * CTL-892: the village map (docs/design/maps, docs/design/tools/gen_fix_spots.py) has exactly one `use: fix` object per
 * fix spot, and each is the context button's target from some tile the player walks to from the start.
 */
class FixSpotsMapTest {
    private val map: TiledMap = TiledMap.parse(
        "village-v1",
        File(repoRoot(), "docs/design/maps/village-v1.tmj").readText(),
    )
        .withFestival(null)

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    @Test
    fun oneFixObjectPerSpot() {
        val spots = map.interactables.filter { it.kind == FIX }.map { it.fixSpot }
        assertEquals(FixSpots.ALL.map { it.id }.sorted(), spots.filterNotNull().sorted())
    }

    @Test
    fun eachSpotIsReachableOnFoot() {
        val grid = CollisionGrid.of(map)
        val start = map.tileAt(map.spawns.getValue("player-start"))
        for (spot in FixSpots.ALL) {
            val thing = assertNotNull(map.interactables.firstOrNull { it.fixSpot == spot.id }, spot.id)
            val tiles = (0 until map.height).flatMap { y -> (0 until map.width).map { x -> Tile(x, y) } }
                .filter { grid.isWalkable(it) }
                .filter { inReach(map, it, Clock.at(12, 0))?.interactable == thing }
            assertTrue(tiles.isNotEmpty(), "${spot.id}: some tile has it in reach")
            assertTrue(tiles.any { findPath(grid, start, it) != null }, "${spot.id}: a walk from the start gets there")
        }
    }
}
