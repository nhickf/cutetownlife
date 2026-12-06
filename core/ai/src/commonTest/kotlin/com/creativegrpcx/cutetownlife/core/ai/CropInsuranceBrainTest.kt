package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * CTL-843: the farmer buys crop insurance on the first day of a season with a typhoon chance, never in a season with
 * only storms (Rainy) or none (auto-PO on PR #239).
 */
class CropInsuranceBrainTest {
    private fun farmer(cash: Long, tunables: com.creativegrpcx.cutetownlife.core.sim.Tunables = Balance.DEFAULT) =
        FarmerBrain(
            Table(
                GameState.newFarmer(seed = 1, tunables).let { s ->
                    s.copy(date = GameDate(28), players = s.players.map { it.copy(cash = cash) })
                },
            ),
            SOLO_PLAYER_ID,
        )

    private fun FarmerBrain.insuredOn(): List<Int> =
        log.filter { it.action == Action.BuyCropInsurance }.map { it.date.day }

    @Test
    fun itInsuresOnTheFirstDayOfATyphoonSeasonOnly() {
        // Dry's last day (28), then the Rainy season (29–56, storms only) and the Typhoon season (57–84).
        assertTrue(Balance.DEFAULT.stormTenthsPerSeason[Season.DRY].orEmpty().values.none { it > 0 })
        val brain = farmer(cash = 20_000).apply { play(57) }
        assertEquals(listOf(57), brain.insuredOn())
        assertTrue(brain.rejections.none { it.first == Action.BuyCropInsurance }, "${brain.rejections}")
    }

    @Test
    fun noStormChanceNoPolicy() {
        val calm = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())
        assertEquals(emptyList(), farmer(cash = 20_000, tunables = calm).apply { play(30) }.insuredOn())
        val storms = Balance.DEFAULT.copy(
            stormTenthsPerSeason = mapOf(Season.RAINY to mapOf(StormStrength.STORM to 25)),
        )
        assertEquals(emptyList(), farmer(cash = 20_000, tunables = storms).apply { play(30) }.insuredOn())
        val typhoons = Balance.DEFAULT.copy(
            stormTenthsPerSeason = mapOf(Season.RAINY to mapOf(StormStrength.TYPHOON to 1)),
        )
        assertEquals(listOf(29), farmer(cash = 20_000, tunables = typhoons).apply { play(30) }.insuredOn())
    }

    @Test
    fun theReserveStaysInCash() {
        // ₱100 can't cover the premium and the reserve: no policy, and no refusal either (a Rainy typhoon chance).
        val typhoons = Balance.DEFAULT.copy(
            stormTenthsPerSeason = mapOf(Season.RAINY to mapOf(StormStrength.TYPHOON to 1)),
        )
        val brain = farmer(cash = 100, tunables = typhoons).apply { play(4) }
        assertEquals(emptyList(), brain.insuredOn())
        assertTrue(brain.rejections.none { it.first == Action.BuyCropInsurance })
    }
}
