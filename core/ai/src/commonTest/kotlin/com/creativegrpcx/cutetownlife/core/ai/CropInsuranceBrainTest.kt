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

/** CTL-843: the farmer buys crop insurance on a stormy season's first day, never in a season without storms. */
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
    fun itInsuresOnTheFirstDayOfAStormySeasonOnly() {
        // Dry's last day (28), then the Rainy season (29–56) and the Typhoon season (57–84); Dry has no storm chance.
        assertTrue(Balance.DEFAULT.stormTenthsPerSeason[Season.DRY].orEmpty().values.none { it > 0 })
        val brain = farmer(cash = 20_000).apply { play(57) }
        assertEquals(listOf(29, 57), brain.insuredOn())
        assertTrue(brain.rejections.none { it.first == Action.BuyCropInsurance }, "${brain.rejections}")
    }

    @Test
    fun noStormChanceNoPolicy() {
        val calm = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())
        assertEquals(emptyList(), farmer(cash = 20_000, tunables = calm).apply { play(30) }.insuredOn())
        val stormy = Balance.DEFAULT.copy(stormTenthsPerSeason = mapOf(Season.RAINY to mapOf(StormStrength.STORM to 1)))
        assertEquals(listOf(29), farmer(cash = 20_000, tunables = stormy).apply { play(30) }.insuredOn())
    }

    @Test
    fun theReserveStaysInCash() {
        // ₱100 can't cover the premium and the reserve: no policy, and no refusal either.
        val brain = farmer(cash = 100).apply { play(4) }
        assertEquals(emptyList(), brain.insuredOn())
        assertTrue(brain.rejections.none { it.first == Action.BuyCropInsurance })
    }
}
