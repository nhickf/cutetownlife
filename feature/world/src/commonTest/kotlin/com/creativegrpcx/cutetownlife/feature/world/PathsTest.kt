package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class PathsTest {
    private suspend fun load(id: String) = TiledMap.parse(id, TestMaps.read("files/maps/$id.tmj").decodeToString())

    @Test
    fun theShortestWalkGoesAroundTheWall() = runTest {
        val grid = CollisionGrid.of(load("village-v1"))
        // The wall fills column 10, rows 0..4: the way round is through row 5.
        val path = assertNotNull(findPath(grid, Tile(9, 2), Tile(11, 2)))
        assertEquals(Tile(11, 2), path.last())
        assertEquals(2 + 3 + 3, path.size)
        assertEquals(Tile(10, 5), path.first { it.x == 10 })
        // Every step is one tile in one of four directions.
        (listOf(Tile(9, 2)) + path).zipWithNext().forEach { (a, b) ->
            assertEquals(1, kotlin.math.abs(a.x - b.x) + kotlin.math.abs(a.y - b.y))
        }
    }

    @Test
    fun aWallIsNoGoalButADoorIs() = runTest {
        val grid = CollisionGrid.of(load("village-v1"))
        assertNull(findPath(grid, Tile(1, 2), Tile(10, 2)))
        assertEquals(emptyList(), findPath(grid, Tile(1, 2), Tile(1, 2)))
        assertEquals(Tile(6, 2), findPath(grid, Tile(1, 2), Tile(6, 2))?.last())
    }

    @Test
    fun plantedPlotsAreWalkedAround() = runTest {
        val grid = CollisionGrid.of(load("village-v1"))
        val planted = setOf(Tile(13, 2))
        assertNull(findPath(grid, Tile(12, 2), Tile(13, 2), planted), "a planted plot is no goal")
        val path = assertNotNull(findPath(grid, Tile(12, 2), Tile(14, 2), planted))
        assertEquals(4, path.size, "round it through row 1 or 3")
        assertNull(path.firstOrNull { it in planted })
        // The plots aren't things the bed's reach rule picks.
        assertNull(inReach(load("village-v1"), Tile(12, 3), Clock(0)))
    }

    @Test
    fun cropsAreWalkedThrough() = runTest {
        // CTL-989: the walker no longer passes planted plots to findPath, so a walk crosses the plot's tile.
        val grid = CollisionGrid.of(load("village-v1"))
        val path = assertNotNull(findPath(grid, Tile(12, 2), Tile(14, 2)))
        assertEquals(listOf(Tile(13, 2), Tile(14, 2)), path, "straight through the plot at (13, 2)")
        assertEquals(listOf(Tile(13, 2)), findPath(grid, Tile(12, 2), Tile(13, 2)), "a planted plot is a goal too")
    }

    @Test
    fun theHouseDoorIsSleepFromExactly18() = runTest {
        // The minute it turns (WorldViewModelTest checks the screen later, once the villagers have gone home).
        val village = load("village-v1")
        // (5, 2) is next to the door at (6, 2).
        assertEquals(Verb.Enter, inReach(village, Tile(5, 2), Clock(SLEEP_AT_DOOR_FROM.minutes - 1))?.verb)
        assertEquals(Verb.Sleep, inReach(village, Tile(5, 2), SLEEP_AT_DOOR_FROM)?.verb)
    }

    @Test
    fun theBedIsInReachBesideIt() = runTest {
        val house = load("house-1")
        assertEquals(Verb.Sleep, inReach(house, Tile(5, 3), Clock(0))?.verb)
        assertNull(inReach(house, Tile(1, 5), Clock(0)))
    }
}
