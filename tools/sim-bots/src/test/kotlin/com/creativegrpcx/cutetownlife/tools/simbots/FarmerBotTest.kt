package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FarmerBotTest {
    @Test
    fun theSameSeedPlaysTheSameSeason() {
        assertEquals(FarmerBot(seed = 42).play(28), FarmerBot(seed = 42).play(28))
    }

    @Test
    fun aSeasonEndsOnTheLastDryDay() {
        val reports = FarmerBot(seed = 42).play(GameDate.DAYS_PER_SEASON)
        assertEquals(Season.DRY, reports.last().date.season)
        assertEquals(GameDate.DAYS_PER_SEASON, reports.last().date.dayOfSeason)
    }

    @Test
    fun wholesalePricesStayInsideTheFormulaBounds() {
        // Tomato base 80: wholesale sell is 0.55 * 80 * [0.5, 2] * 0.95.
        FarmerBot(seed = 7).play(GameDate.DAYS_PER_YEAR).forEach { day ->
            assertTrue(day.pricePerKg in 20.9..83.6, "price ${day.pricePerKg} on ${day.date}")
        }
    }
}
