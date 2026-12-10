package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Weather
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-879: the ambient life is seeded, follows the clock and the weather, and never blocks a tile. */
class AmbientTest {
    private val village = RealMaps.map("village-v1")
    private val grid = RealMaps.grid(village)

    private fun life(
        day: Int = 3,
        clock: Clock = Clock.at(9, 0),
        weather: Weather = Weather.CLEAR,
        storm: StormStrength? = null,
        inCave: Boolean = false,
        seed: Int = 1234,
    ) = ambientLife(village, grid, seed, day, clock, weather, storm, inCave)

    private fun AmbientLife.tiles(): List<Tile> =
        birds + chickens + butterflies + fireflies + pets.flatMap { listOf(it.bed, it.at) }

    @Test
    fun theSameDayHasTheSameLife() {
        assertEquals(life(), life())
        assertNotNull(life())
    }

    @Test
    fun anotherDayHasOtherTiles() {
        assertNotEquals(assertNotNull(life(day = 3)).birds, assertNotNull(life(day = 4)).birds)
    }

    @Test
    fun aClearDayHasBirdsChickensButterfliesAndAwakePets() {
        val day = assertNotNull(life())
        assertEquals(BIRDS, day.birds.size)
        assertEquals(CHICKENS, day.chickens.size)
        assertEquals(BUTTERFLIES, day.butterflies.size)
        assertEquals(2, day.pets.size)
        assertTrue(day.pets.none { it.asleep })
        assertTrue(day.windows.isEmpty())
        assertTrue(day.fireflies.isEmpty())
        assertTrue(!day.night && !day.tinted)
        assertNotNull(day.tricycle)
    }

    @Test
    fun rainKeepsBirdsButterfliesAndFirefliesAwayAndPetsInBed() {
        for (clock in listOf(Clock.at(9, 0), Clock.at(21, 0))) {
            val wet = assertNotNull(life(weather = Weather.RAIN, clock = clock))
            assertTrue(wet.birds.isEmpty() && wet.butterflies.isEmpty() && wet.fireflies.isEmpty())
            assertTrue(wet.pets.isNotEmpty() && wet.pets.all { it.asleep })
            assertEquals(CHICKENS.takeIf { !wet.night } ?: 0, wet.chickens.size)
        }
        assertNotNull(life(weather = Weather.RAIN)?.tricycle, "a tricycle drives in the rain")
    }

    @Test
    fun aStormKeepsTheTricycleAndTheChickensAway() {
        val storm = assertNotNull(life(weather = Weather.RAIN, storm = StormStrength.TYPHOON))
        assertNull(storm.tricycle)
        assertTrue(storm.chickens.isEmpty() && storm.birds.isEmpty() && storm.butterflies.isEmpty())
    }

    @Test
    fun nightHasWindowsAndFirefliesAndTheTint() {
        val night = assertNotNull(life(clock = Clock.at(21, 0)))
        assertTrue(night.night && night.tinted)
        assertEquals(FIREFLIES, night.fireflies.size)
        assertTrue(night.windows.isNotEmpty())
        assertTrue(night.birds.isEmpty() && night.butterflies.isEmpty() && night.chickens.isEmpty())
        assertTrue(night.pets.all { it.asleep })
        assertTrue(assertNotNull(life(clock = Clock.at(1, 0))).night, "after midnight is night")
        assertTrue(assertNotNull(life(clock = Clock.at(18, 0))).night)
        assertTrue(!assertNotNull(life(clock = Clock.at(17, 59))).night)
    }

    @Test
    fun aTyphoonNightLeavesTheTintToTheWeather() {
        assertTrue(!assertNotNull(life(clock = Clock.at(21, 0), storm = StormStrength.TYPHOON)).tinted)
        assertTrue(assertNotNull(life(clock = Clock.at(21, 0), storm = StormStrength.STORM)).tinted)
    }

    @Test
    fun roomsAndTheCaveHaveNone() {
        val room = RealMaps.map("house-1")
        assertNull(ambientLife(room, RealMaps.grid(room), 1, 3, Clock.at(9, 0), Weather.CLEAR, null, false))
        assertNull(life(inCave = true))
    }

    @Test
    fun theQuarryHasBirdsAndButterfliesOnly() {
        val quarry = RealMaps.map("quarry")
        val q =
            assertNotNull(ambientLife(quarry, RealMaps.grid(quarry), 1, 3, Clock.at(9, 0), Weather.CLEAR, null, false))
        assertTrue(q.birds.isNotEmpty() && q.butterflies.isNotEmpty())
        assertTrue(q.pets.isEmpty() && q.chickens.isEmpty() && q.tricycle == null && q.fireflies.isEmpty())
    }

    @Test
    fun theVillagesTricycleRoadIsRow21() {
        // CTL-914: the studio's village has its bridge on rows 21 to 23; row 21 is the one open edge to edge.
        assertEquals(21, assertNotNull(life()?.tricycle).row)
    }

    @Test
    fun aStudioVillageLightsTheWallBesideEachDoor() {
        // CTL-914: its buildings are tiles, not house/ sprites, so each door gets its two windows.
        val night = assertNotNull(life(clock = Clock.at(21, 0)))
        for (door in village.doors) {
            val mid = door.rect.x + door.rect.w / 2
            val y = door.rect.y - DOOR_WINDOW_DY
            assertTrue(PixelPoint(mid - DOOR_WINDOW_DX, y) in night.windows, door.name)
            assertTrue(PixelPoint(mid + DOOR_WINDOW_DX, y) in night.windows, door.name)
        }
    }

    @Test
    fun everyCreatureStandsOnOpenGround() {
        for (clock in listOf(Clock.at(9, 0), Clock.at(21, 0))) {
            for (day in 1..12) {
                val all = assertNotNull(life(day = day, clock = clock)).tiles()
                for (tile in all) {
                    assertTrue(grid.isWalkable(tile), "$tile walkable")
                    assertNull(grid.doorAt(tile), "$tile has no door")
                    assertNull(grid.interactableAt(tile), "$tile has nothing to use (no plot)")
                }
            }
        }
    }

    @Test
    fun theCollisionGridIsTheSameWithOrWithoutAmbientLife() {
        val before = CollisionGrid.of(village)
        val walkable = { g: CollisionGrid ->
            (0 until village.height).flatMap { y -> (0 until village.width).map { x -> g.isWalkable(Tile(x, y)) } }
        }
        val all = assertNotNull(life()).tiles() + assertNotNull(life(clock = Clock.at(21, 0))).tiles()
        assertTrue(all.isNotEmpty())
        assertEquals(walkable(before), walkable(CollisionGrid.of(village)))
        assertEquals(walkable(before), walkable(grid))
        assertTrue(all.all { before.isWalkable(it) }, "an ambient tile stays walkable")
    }

    @Test
    fun fxSpotsAreAsTheyWere() {
        // The shared hash must not change the storm's scatter: same seed, same tiles, twice and by hand.
        assertEquals(fxSpots(village, grid, 7), fxSpots(village, grid, 7))
        assertNotEquals(fxSpots(village, grid, 7).leaves, fxSpots(village, grid, 8).leaves)
    }

    @Test
    fun theFireflyBlinksByAlpha() {
        // CTL-977b: the pack's glow is one frame, so the firefly fades in and out instead of playing frames.
        assertEquals(0.25f, blink(0, 800))
        assertEquals(1f, blink(400, 800))
        assertEquals(blink(200, 800), blink(600, 800))
        assertEquals(blink(100, 800), blink(900, 800))
    }
}
