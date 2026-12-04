package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.growDays
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * CTL-807: a butcher's feed corn contract starts no later than an offer may wait ([Tunables.contractMaxStartDays]),
 * as long as a farmer can grow the corn in that time. Off corn's best season the lead (27 grow days + 2 slack) was past
 * the 28 allowed, so the offer was dropped and no corn contract was ever offered outside the dry season.
 */
class CornContractLeadTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())
    private val corn = Catalog.item(ItemIds.CORN)

    /** The first day of [season] in year 1. */
    private fun firstDay(season: Season) = GameDate(season.ordinal * GameDate.DAYS_PER_SEASON + 1)

    /**
     * A farmer (p1) and a butcher (p2) with a full coop and pen of grown animals on the first day of [season], the
     * wholesale market holding twice its normal corn so corn at the board's middle price beats feed.
     */
    private fun world(season: Season): GameState {
        val farmer = GameState.newFarmer(seed = 1, t).players.single()
        val butcher = GameState.newButcher(seed = 1, t).players.single().let { player ->
            val hens = List(t.livestock.coopCapacity) { Animal(id = it + 1, kind = AnimalKind.CHICKEN, fedDays = 30) }
            val pigs = List(t.livestock.penCapacity) { Animal(id = 100 + it, kind = AnimalKind.PIG, fedDays = 1) }
            player.copy(id = "p2", animals = hens + pigs, feedGrams = 0)
        }
        val start = GameState(players = listOf(farmer, butcher), rngState = 1, tunables = t)
        val normal = Wholesale.normalStock(t, start.population, ItemIds.CORN)
        return start.copy(date = firstDay(season), wholesaleStock = start.wholesaleStock + (ItemIds.CORN to normal * 2))
    }

    private fun cornOffer(season: Season): Action.OfferContract? {
        val brain = ButcherBrain(Table(world(season)), "p2").apply { playDay() }
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
        return brain.log.map { it.action }.filterIsInstance<Action.OfferContract>().singleOrNull {
            it.itemId == ItemIds.CORN
        }
    }

    @Test
    fun theLeadIsGrowDaysPlusSlackInCornsBestSeason() {
        val grow = t.growDays(corn, Season.DRY, Role.FARMER)
        assertEquals(grow + t.brainContractSlackDays, ButcherBrain.cornContractLead(t, Season.DRY))
        assertEquals(grow + t.brainContractSlackDays, cornOffer(Season.DRY)?.startsIn)
    }

    @Test
    fun offSeasonTheLeadIsCappedAtTheLongestAnOfferMayWait() {
        listOf(Season.RAINY, Season.TYPHOON, Season.COOL).forEach { season ->
            val grow = t.growDays(corn, season, Role.FARMER)
            // 27 days: inside the 28 an offer may wait, but not with the 2 days of slack on top.
            assertTrue(grow <= t.contractMaxStartDays && grow + t.brainContractSlackDays > t.contractMaxStartDays)
            assertEquals(t.contractMaxStartDays, ButcherBrain.cornContractLead(t, season), "$season")
            assertEquals(t.contractMaxStartDays, cornOffer(season)?.startsIn, "$season: the offer is made")
        }
    }

    @Test
    fun aCornThatCantGrowInTimeKeepsItsFullLead() {
        val slow = t.copy(contractMaxStartDays = 10)
        val grow = slow.growDays(corn, Season.RAINY, Role.FARMER)
        assertEquals(grow + slow.brainContractSlackDays, ButcherBrain.cornContractLead(slow, Season.RAINY))
    }
}
