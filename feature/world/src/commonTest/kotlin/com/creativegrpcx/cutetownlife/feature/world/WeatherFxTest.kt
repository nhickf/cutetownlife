package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** The weather FX layer's choice (CTL-813, D-206): what a day draws over the world, and where a storm scatters. */
class WeatherFxTest {
    private fun fx(mapId: String = WorldViewModel.VILLAGE, rain: Boolean = false, storm: StormStrength? = null) =
        weatherFx(mapId, rain, storm, day = 31, inCave = false)

    @Test
    fun aRainyDayDrawsLightRain() {
        val fx = fx(rain = true)!!
        assertEquals(listOf(FxLayer.RainLight), fx.layers)
        assertFalse(fx.tinted)
        assertFalse(fx.scattered)
    }

    @Test
    fun aTyphoonDayDrawsHeavyRainAndWindUnderADarkTint() {
        listOf(StormStrength.TYPHOON, StormStrength.SUPER_TYPHOON).forEach { strength ->
            val fx = fx(storm = strength)!!
            assertEquals(listOf(FxLayer.RainHeavy, FxLayer.Wind), fx.layers, "$strength")
            assertTrue(fx.tinted, "$strength")
            assertTrue(fx.scattered, "$strength")
        }
        // A storm: heavy rain and wind, no tint.
        val storm = fx(storm = StormStrength.STORM)!!
        assertEquals(listOf(FxLayer.RainHeavy, FxLayer.Wind), storm.layers)
        assertFalse(storm.tinted)
    }

    @Test
    fun nothingIndoorsInTheCaveOrOnAClearDay() {
        listOf("house-1", "market", "cooperative", "eatery").forEach {
            assertNull(fx(mapId = it, storm = StormStrength.TYPHOON), it)
            assertNull(fx(mapId = it, rain = true), it)
        }
        assertNull(weatherFx(QUARRY_MAP, rain = true, storm = StormStrength.TYPHOON, day = 31, inCave = true))
        assertEquals(listOf(FxLayer.RainLight), weatherFx(QUARRY_MAP, true, null, 31, inCave = false)?.layers)
        assertNull(fx())
    }

    @Test
    fun aStormsSpotsAreOnOpenGroundAndTheSameForTheSameDay() = runTest {
        val village = TiledMap.parse("village-v1", TestMaps.read("files/maps/village-v1.tmj").decodeToString())
        val grid = CollisionGrid.of(village)
        val spots = fxSpots(village, grid, seed = 31)
        val all = spots.leaves + spots.splashes + spots.puddles
        assertTrue(spots.puddles.isNotEmpty())
        all.forEach { tile ->
            assertTrue(grid.isWalkable(tile), "$tile walkable")
            assertNull(grid.doorAt(tile), "$tile no door")
            assertNull(grid.interactableAt(tile), "$tile nothing to use")
        }
        assertEquals(spots, fxSpots(village, grid, seed = 31))
        assertNotEquals(spots, fxSpots(village, grid, seed = 32))
    }
}
