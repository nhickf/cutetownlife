package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-850: the weather and the storms roll from the world seed and the day, never from the game's shared stream. */
class WeatherSeedTest {
    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.sleep(): GameState = act(Action.Sleep)

    /** Every forecast and storm seen over [days] nights, by the day it is for. */
    private fun GameState.weatherOver(
        days: Int,
        morning: (GameState) -> GameState = { it },
    ): Pair<Map<Int, Weather>, List<Storm>> {
        var state = this
        val weather = mutableMapOf<Int, Weather>()
        val storms = mutableMapOf<Int, Storm>()
        repeat(days) {
            state = morning(state).sleep()
            state.forecast.forEach { weather.getOrPut(it.date.day) { it.weather } }
            state.storms.forEach { storms.getOrPut(it.landsOn.day) { it } }
            state.stormToday?.let { storms.getOrPut(it.landsOn.day) { it } }
        }
        return weather to storms.values.sortedBy { it.landsOn.day }
    }

    /** A world in the Rainy season's run-up, so the 60 days hold storms. */
    private fun world(seed: Int) = GameState.new(seed).copy(date = GameDate(20))

    @Test
    fun playersActingDifferentlyGetTheSameWeatherAndStorms() {
        val waits = world(seed = 5)
        // The other world plants each morning it can, and its game stream starts elsewhere, as another brain's would.
        val plants = waits.copy(rngState = waits.rngState xor 0x5A5A_1234)
        val (waitWeather, waitStorms) = waits.weatherOver(60)
        val (plantWeather, plantStorms) = plants.weatherOver(60) { state ->
            val player = state.players.single()
            val free = player.plots.indexOfFirst { it is Plot.Empty }
            if (free >= 0 && reduce(state, Action.Plant(free, ItemIds.TOMATO)).rejection == null) {
                state.act(Action.Plant(free, ItemIds.TOMATO))
            } else {
                state
            }
        }
        assertTrue(waitWeather.size >= 60, "$waitWeather")
        assertTrue(waitStorms.isNotEmpty(), "the 60 days hold storms")
        assertTrue(Weather.RAIN in waitWeather.values && Weather.CLEAR in waitWeather.values, "$waitWeather")
        assertEquals(waitWeather, plantWeather)
        assertEquals(waitStorms, plantStorms)
    }

    @Test
    fun aDaysWeatherDoesNotDependOnTheNightThatRolledIt() {
        val start = world(seed = 9)
        val ahead = start.tunables.weatherDaysAhead
        assertTrue(ahead > 1, "the default rolls more than a night early")
        val (early, earlyStorms) = start.weatherOver(60)
        val late = start.copy(tunables = start.tunables.copy(weatherDaysAhead = 1))
        val (lastNight, lateStorms) = late.weatherOver(60)
        // The days both rolled: the early run rolled `ahead` nights before each, the late run the night before.
        val days = lastNight.keys
        assertEquals(early.filterKeys { it in days }, lastNight)
        fun List<Storm>.rolled() = filter {
            it.landsOn.day in days
        }.map { Triple(it.landsOn, it.strength, it.cropLossPercent) }
        assertTrue(earlyStorms.isNotEmpty(), "the 60 days hold storms")
        assertEquals(earlyStorms.rolled(), lateStorms.rolled())
        // Only the announcement moves: a night before landing, not `ahead` nights.
        assertTrue(lateStorms.all { it.landsOn.day - it.announcedOn.day == 1 }, "$lateStorms")
    }

    @Test
    fun anotherWorldSeedRollsOtherWeather() {
        assertTrue(world(seed = 5).weatherOver(60) != world(seed = 6).weatherOver(60))
    }
}
