package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.growDays
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-511 (Design Review E4, choice a): vendors offer supply contracts, farmers sign, grow for them and deliver. */
class ContractBrainsTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())

    private fun farmer(inventory: Inventory = Inventory()): Player =
        GameState.newFarmer(seed = 1, t).players.single().copy(inventory = inventory)

    private fun vendor(): Player = GameState.newVendor(seed = 1, t).players.single().copy(id = "p2")

    private fun world(vararg players: Player, tunables: Tunables = t, contracts: List<Contract> = emptyList()) =
        GameState(players = players.toList(), rngState = 1, tunables = tunables, contracts = contracts)

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id $action")
        return outcome.state
    }

    /** Tomato's grow days for a farmer in the dry season (day 1), what a vendor's offer gives it to plant. */
    private val tomatoGrow = t.growDays(Catalog.item(ItemIds.TOMATO), GameState.newFarmer(1).date.season, Role.FARMER)

    @Test
    fun aFarmerSignsAnOfferItCanGrowInTimeAndPlantsForItFirst() {
        val start = world(farmer(), vendor()).let {
            val price = it.wholesaleMidPrice("p2", ItemIds.TOMATO)
            it.act("p2", Action.OfferContract(ItemIds.TOMATO, 10, price, 14, startsIn = tomatoGrow + 2))
        }
        val brain = FarmerBrain(Table(start), "p1").apply { playDay() }
        val contract = brain.state.contracts.single()
        assertEquals("p1", contract.signedBy)
        val accept = brain.log.indexOfFirst { it.action is Action.AcceptContract }
        val planted = brain.log.filter { (it.action as? Action.Plant)?.cropId == ItemIds.TOMATO }
        assertTrue(accept >= 0 && planted.isNotEmpty(), "${brain.log.map { it.action }}")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aFarmerTurnsDownAnOfferThatStartsBeforeItsCropCouldBeReady() {
        val start = world(farmer(), vendor()).let {
            val price = it.wholesaleMidPrice("p2", ItemIds.TOMATO)
            it.act("p2", Action.OfferContract(ItemIds.TOMATO, 10, price, 14, startsIn = tomatoGrow - 1))
        }
        val brain = FarmerBrain(Table(start), "p1").apply { playDay() }
        assertNull(brain.state.contracts.single().signedBy)
    }

    @Test
    fun aFarmerKeepsTheContractsKgBackFromTheMarketForTheNightsUntilItsNextHarvest() {
        val price = world(farmer(), vendor()).wholesaleMidPrice("p2", ItemIds.TOMATO)
        // Signed, delivering 5 kg a night from tonight for 14 nights; the farmer holds 40 kg.
        val contract =
            Contract(1, "p2", OrderSide.BUY, ItemIds.TOMATO, 5, price, 14, 1, 1, signedBy = "p1", firstDay = 1)
        val start = world(farmer(Inventory.of(ItemIds.TOMATO to 40L)), vendor(), contracts = listOf(contract))
        val brain = FarmerBrain(Table(start), "p1").apply { playDay() }
        val kept = 5L * minOf(tomatoGrow, Catalog.item(ItemIds.TOMATO).shelfDays!!)
        assertEquals(kept, brain.state.players.first { it.id == "p1" }.inventory.count(ItemIds.TOMATO))
    }

    /** Pesos the farmer's contract deliveries earned over the last [play]. */
    private var contractSales = 0L

    /** Plays [days] days of a farmer and a vendor brain at one table; returns the vendor's brain. */
    private fun play(days: Int, tunables: Tunables = t): VendorBrain {
        val table = Table(world(farmer(), vendor(), tunables = tunables))
        val farmer = FarmerBrain(table, "p1")
        val vendor = VendorBrain(table, "p2")
        contractSales = 0
        repeat(days) {
            farmer.playDay()
            vendor.playDay()
            farmer.wake()
            vendor.wake()
            contractSales += table.state.lastNight!!.players.first { it.playerId == "p1" }.contractSales
        }
        return vendor
    }

    @Test
    fun aVendorOffersForTheCropsItSoldMostOnceItRemembersAWeekAndTheFarmerDelivers() {
        val vendor = play(days = 8)
        val offers = vendor.log.mapNotNull { it.action as? Action.OfferContract }
        assertTrue(offers.isNotEmpty(), "no offer after a week")
        offers.forEach { offer ->
            assertEquals(t.brainContractDays, offer.days)
            assertEquals(OrderSide.BUY, offer.side)
            assertEquals(null, offer.to)
            val grow = t.growDays(Catalog.item(offer.itemId), vendor.state.date.season, Role.FARMER)
            assertEquals(grow + t.brainContractSlackDays, offer.startsIn)
        }
        assertTrue(vendor.log.none { it.action is Action.OfferContract && it.date.day < 8 }, "a week first")

        val later = play(days = 40)
        assertTrue(contractSales > 0, "the farmer grew for it and delivered: ${later.state.contracts}")
        assertTrue(later.rejections.isEmpty(), "${later.rejections}")
    }

    @Test
    fun theSameSeedGivesTheSameContracts() {
        assertEquals(play(days = 40).state, play(days = 40).state)
    }

    @Test
    fun withBrainContractDaysZeroNoBrainOffersOne() {
        val vendor = play(days = 10, tunables = t.copy(brainContractDays = 0))
        assertEquals(emptyList(), vendor.state.contracts)
    }

    @Test
    fun aVendorRenewsAContractThatDeliveredWellToTheSameFarmerFromTheNightAfterItEnds() {
        val price = world(farmer(), vendor()).wholesaleMidPrice("p2", ItemIds.TOMATO)
        // Its last night is tonight + 2, every delivery so far made.
        val ending = Contract(1, "p2", OrderSide.BUY, ItemIds.TOMATO, 5, price, 7, 1, 1, signedBy = "p1", firstDay = -3)
            .copy(delivered = 20)
        val start = world(farmer(), vendor(), contracts = listOf(ending)).copy(nextContractId = 2)
        val brain = VendorBrain(Table(start), "p2").apply { playDay() }
        val renewal = brain.state.contracts.single { it.id == 2 }
        assertEquals("p1", renewal.to)
        assertEquals(ending.lastDay + 1 - start.date.day, renewal.startsIn)
        assertEquals(5, renewal.kgPerDay)
    }
}
