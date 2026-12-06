package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-519 (Design Review E4): meat and egg supply contracts between vendors and butchers. */
class AnimalContractsTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())

    /** A butcher ("p1") with [hens] laying hens, holding [inventory]. */
    private fun butcher(hens: Int = 8, inventory: Inventory = Inventory(), tunables: Tunables = t): Player =
        GameState.newButcher(seed = 1, tunables).players.single().copy(
            inventory = inventory,
            animals = List(hens) {
                Animal(it + 1, AnimalKind.CHICKEN, fedDays = tunables.livestock.chickenAdultFedDays)
            },
            feedGrams = 100_000,
        )

    private fun vendor(): Player = GameState.newVendor(seed = 1, t).players.single().copy(id = "p2")

    private fun world(vararg players: Player, tunables: Tunables = t, contracts: List<Contract> = emptyList()) =
        GameState(players = players.toList(), rngState = 1, tunables = tunables, contracts = contracts)
            .copy(nextContractId = 10)

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id $action")
        return outcome.state
    }

    private fun Brain.actions(): List<Action> = log.map { it.action }

    /**
     * Eggs a night [hens] laying hens can deliver for [days] nights from [startsIn] nights on: every night's eggs from
     * tonight to the night before the last delivery, spread over the deliveries (9 for 8 hens, 3 and 14).
     */
    private fun eggsFor(hens: Int, startsIn: Int, days: Int): Long = hens.toLong() * (startsIn - 1 + days) / days

    /** The vendor's open offer to buy [kgPerDay] eggs a night at [price] for 14 nights, from 3 nights on. */
    private fun eggOffer(world: GameState, kgPerDay: Long, price: Long = world.wholesaleMidPrice("p2", ItemIds.EGG)) =
        world.act("p2", Action.OfferContract(ItemIds.EGG, kgPerDay, price, 14, startsIn = 3))

    @Test
    fun aVendorThatSoldEggsLastWeekOffersAnEggContractOnlyWhenTheWorldHasAButcher() {
        val sold = mapOf(ItemIds.EGG to 70L)
        val withButcher = VendorBrain(Table(world(butcher(), vendor())), "p2").apply { offerAnimalProducts(sold) }
        val offer = withButcher.actions().filterIsInstance<Action.OfferContract>().single()
        assertEquals(ItemIds.EGG, offer.itemId)
        assertEquals(1 + t.brainContractSlackDays, offer.startsIn, "laid tonight, delivered from tomorrow night")
        assertEquals(t.brainContractDays, offer.days)
        // 10 eggs a night sold, 8 hens lay 8: the offer is what the butcher can sign, the eggs laid before the first
        // night included.
        assertEquals(eggsFor(8, offer.startsIn, offer.days), offer.kgPerDay)
        assertTrue(withButcher.rejections.isEmpty(), "${withButcher.rejections}")

        val alone = VendorBrain(Table(world(vendor())), "p2").apply { offerAnimalProducts(sold) }
        assertTrue(alone.actions().none { it is Action.OfferContract }, "${alone.actions()}")
        // A butcher without hens can't deliver eggs: no offer either.
        val noHens = VendorBrain(Table(world(butcher(hens = 0), vendor())), "p2").apply { offerAnimalProducts(sold) }
        assertTrue(noHens.actions().none { it is Action.OfferContract }, "${noHens.actions()}")
    }

    @Test
    fun aButcherSignsOnlyWhatItsHerdCanDeliver() {
        val start = eggOffer(world(butcher(hens = 8), vendor()), kgPerDay = 20)
        val brain = ButcherBrain(Table(start), "p1").apply { playDay() }
        val (open, signed) = brain.state.contracts.partition { !it.signed }
        assertEquals("p1" to eggsFor(8, 3, 14), signed.single().let { it.signedBy to it.kgPerDay })
        assertEquals(20 - eggsFor(8, 3, 14), open.single().kgPerDay, "the rest stays open")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aButcherKeepsAContractsUnitsBackFromTheMarketAndDelivers() {
        val price = world(butcher(), vendor()).wholesaleMidPrice("p2", ItemIds.EGG)
        // Signed for 5 eggs a night from tonight; it holds 20, and its 8 hens lay after the deliveries.
        val contract = Contract(1, "p2", OrderSide.BUY, ItemIds.EGG, 5, price, 14, 1, 1, signedBy = "p1", firstDay = 1)
        val start = world(butcher(inventory = Inventory.of(ItemIds.EGG to 20L)), vendor(), contracts = listOf(contract))
        assertEquals(5, start.contractKeep("p1", ItemIds.EGG), "tonight's 5; the hens cover the nights after")
        val table = Table(start)
        val brain = ButcherBrain(table, "p1").apply { playDay() }
        val out = brain.actions().sumOf { action ->
            when (action) {
                is Action.StockStall -> if (action.itemId == ItemIds.EGG) action.quantity else 0L
                is Action.SellWholesale -> if (action.itemId == ItemIds.EGG) action.quantity else 0L
                else -> 0L
            }
        }
        assertEquals(15, out, "the rest goes on sale: ${brain.actions()}")
        table.apply(PlayerAction("p2", Action.Sleep)) // the night
        val delivered = table.state.contracts.single()
        assertEquals(5L to 0L, delivered.delivered to delivered.missed)
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aButcherDeclinesAnOfferPricedBelowItsStallOrTheMarket() {
        // A coop whose eggs pay the stall on their own: the vendor's middle price is less than the stall pays.
        val big = t.copy(livestock = t.livestock.copy(coopCapacity = 60))
        val stallButcher = butcher(hens = 60, tunables = big)
        val stall = eggOffer(world(stallButcher, vendor(), tunables = big), kgPerDay = 5)
        val mid = stall.wholesaleMidPrice("p2", ItemIds.EGG)
        assertTrue(mid < stall.butcherAlternative("p1", ItemIds.EGG, 5), "the stall pays more than $mid")
        val declined = ButcherBrain(Table(stall), "p1").apply { playDay() }
        assertTrue(declined.state.contracts.none { it.signed }, "${declined.state.contracts}")

        // 8 hens' eggs go wholesale: an offer below the wholesale quote is declined, one at the middle price signed.
        val plain = world(butcher(hens = 8), vendor())
        val low = (mid * t.boardMinPricePercent + 99) / 100
        val cheap = ButcherBrain(Table(eggOffer(plain, kgPerDay = 5, price = low)), "p1").apply { playDay() }
        assertTrue(cheap.state.contracts.none { it.signed }, "${cheap.state.contracts}")
        val fair = ButcherBrain(Table(eggOffer(plain, kgPerDay = 5)), "p1").apply { playDay() }
        assertEquals(5, fair.state.contracts.single { it.signed }.kgPerDay)
    }

    @Test
    fun aVendorsEggBuyOrderCountsTheContractsEggsAsComing() {
        val price = world(butcher(), vendor()).wholesaleMidPrice("p2", ItemIds.EGG)
        // The butcher holds 100 eggs its stall won't sell (8 hens don't pay the rent): a surplus to fill orders with.
        val seller = butcher(inventory = Inventory.of(ItemIds.EGG to 100L))
        val buyer = vendor().copy(soldYesterday = mapOf(ItemIds.EGG to 10L))
        fun eggBuyOrders(contracts: List<Contract>): List<Action.PostOrder> {
            val start = world(seller, buyer, contracts = contracts)
            val brain = VendorBrain(Table(start), "p2").apply { playDay() }
            return brain.actions().filterIsInstance<Action.PostOrder>()
                .filter { it.itemId == ItemIds.EGG && it.side == OrderSide.BUY }
        }
        assertTrue(eggBuyOrders(emptyList()).isNotEmpty(), "without a contract it orders yesterday's eggs")
        val contract = Contract(1, "p2", OrderSide.BUY, ItemIds.EGG, 10, price, 28, 1, 1, signedBy = "p1", firstDay = 1)
        assertEquals(emptyList(), eggBuyOrders(listOf(contract)), "the contract brings them")
    }

    /** Plays [days] days of a butcher and a vendor brain at one table; returns the end state. */
    private fun play(days: Int, tunables: Tunables = t): GameState {
        val table = Table(world(butcher(), vendor(), tunables = tunables))
        val butcher = ButcherBrain(table, "p1")
        val vendor = VendorBrain(table, "p2")
        repeat(days) {
            vendor.playDay()
            butcher.playDay()
            vendor.wake()
            butcher.wake()
        }
        assertTrue(butcher.rejections.isEmpty() && vendor.rejections.isEmpty(), "${butcher.rejections}")
        return table.state
    }

    @Test
    fun theSameSeedGivesTheSameContracts() {
        val first = play(days = 30)
        assertEquals(first, play(days = 30))
        // Signed on day 8 for 14 nights from day 11. CTL-848: it isn't renewed, as the vendor didn't list eggs in the
        // week before its end (their eggs would spoil at home), so look while it runs.
        val running = play(days = 15)
        assertTrue(running.contracts.any { it.itemId == ItemIds.EGG && it.signed }, "${running.contracts}")
        assertEquals(emptyList(), play(days = 30, tunables = t.copy(brainContractDays = 0)).contracts)
    }
}
