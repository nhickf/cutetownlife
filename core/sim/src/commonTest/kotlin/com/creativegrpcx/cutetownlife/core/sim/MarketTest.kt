package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Design Review B2: NPC vendors compete, effective listings, one demand multiplier, NPC farms at wholesale. */
class MarketTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertEquals(null, outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    private fun base(itemId: String) = Catalog.item(itemId).basePrice.toDouble()

    @Test
    fun withNoPlayerListingNpcsBringEachWavesDemandAndThePriceIsBase() {
        val day = StallSales.resolve(GameState.new(seed = 1), withGoods = true)
        day.goods.forEach { good ->
            assertEquals(good.demand, good.npcBrought, good.itemId)
            assertEquals(base(good.itemId), good.price, 1e-9, good.itemId)
            assertEquals(base(good.itemId), StallSales.referencePrice(Balance.DEFAULT, good.itemId, listed = 0), 1e-9)
        }
    }

    @Test
    fun npcsFillTheGapDownToTheirFloor() {
        // The rule itself: 50% of D on display leaves 50% to the NPCs; 80% leaves only the 25% floor.
        assertEquals(50.0, StallSales.npcTopUp(waveDemand = 100.0, playerStock = 50.0, npcOnDisplay = 0.0, 25), 1e-9)
        assertEquals(25.0, StallSales.npcTopUp(100.0, playerStock = 80.0, npcOnDisplay = 0.0, 25), 1e-9)
        assertEquals(100.0, StallSales.npcTopUp(100.0, playerStock = 0.0, npcOnDisplay = 0.0, 25), 1e-9)
        // What they still hold counts, and they never take stock away.
        assertEquals(10.0, StallSales.npcTopUp(100.0, playerStock = 50.0, npcOnDisplay = 40.0, 25), 1e-9)
        assertEquals(0.0, StallSales.npcTopUp(100.0, playerStock = 50.0, npcOnDisplay = 70.0, 25), 1e-9)

        // In a one-wave day: a player showing 80% of tomato's D = 100 leaves the NPCs the 25 floor, and the price is
        // Pricing.retail on 105% of D.
        val oneWave = Balance.DEFAULT.copy(
            buyerWaves = listOf(BuyerWave(Clock.at(6, 0), Clock.at(19, 0), 100)),
            stallCap = 500,
            displayAllowance = 500,
        )
        fun dayWith(units: Long): GoodDay {
            val state = GameState.new(seed = 1, oneWave).withPlayer {
                it.copy(stall = Stall(), clock = Clock.at(5, 45), inventory = Inventory.of(TOMATO to units))
            }.act(Action.StockStall(TOMATO, units, Tier.FAIR))
            return StallSales.resolve(state, withGoods = true).goods.single { it.itemId == TOMATO }
        }
        val half = dayWith(50)
        assertEquals(50, half.npcBrought)
        assertEquals(base(TOMATO), half.price, 1e-9) // 100% of D on sale: exactly base
        val most = dayWith(80)
        assertEquals(25, most.npcBrought)
        assertEquals(Pricing.retail(80, 100.0, 25.0, 80.0), most.price, 1e-9)
        assertTrue(most.price < base(TOMATO))
    }

    @Test
    fun anEffectiveListingFollowsYesterdaysSales() {
        val t = Balance.DEFAULT
        assertEquals(20, t.displayLimit(TOMATO, soldYesterday = 0))
        assertEquals(30, t.displayLimit(TOMATO, soldYesterday = 20))
        assertEquals(35, t.displayLimit(TOMATO, soldYesterday = 30)) // 45, capped at 35 (Design Review E1)
        assertEquals(20, t.displayLimit(TOMATO, soldYesterday = 13)) // 19.5 rounds to 20, the allowance anyway
        assertEquals(30, t.copy(stallCapByGood = mapOf(TOMATO to 30)).displayLimit(TOMATO, 50))
        assertEquals(5, t.copy(displayAllowanceByGood = mapOf(TOMATO to 5)).displayLimit(TOMATO, 0))

        fun listed(soldYesterday: Long): GameState = GameState.new(seed = 1).noStorms().withPlayer {
            it.copy(
                stall = Stall(),
                inventory = Inventory.of(TOMATO to 100L),
                soldYesterday = mapOf(TOMATO to soldYesterday),
            )
        }.act(Action.StockStall(TOMATO, 100, Tier.FAIR))
        listOf(0L to 20L, 20L to 30L, 30L to 35L).forEach { (sold, shown) ->
            val state = listed(sold)
            assertEquals(shown, state.player.stall!!.listings.single().quantity, "sold $sold")
            assertEquals(100 - shown, state.player.inventory.count(TOMATO), "sold $sold")
        }
        // The unshown units stay in the inventory and spoil on their own schedule (tomatoes: 3 days).
        var state = listed(0)
        assertEquals(80, state.player.inventory.count(TOMATO))
        repeat(2) { state = state.act(Action.Sleep) }
        assertTrue(state.player.inventory.count(TOMATO) >= 80)
        state = state.act(Action.Sleep)
        assertEquals(0, state.player.inventory.count(TOMATO))

        // The room is per good and day: the second listing gets what's left, then none.
        val first = GameState.new(seed = 1).withPlayer {
            it.copy(stall = Stall(), inventory = Inventory.of(TOMATO to 100L))
        }.act(Action.StockStall(TOMATO, 15, Tier.FAIR))
        assertEquals(5, first.displayRoom(SOLO_PLAYER_ID, TOMATO))
        val second = first.act(Action.StockStall(TOMATO, 15, Tier.FAIR))
        assertEquals(5, second.player.stall!!.listings.last().quantity)
        assertEquals(
            Rejection.DisplayFull(TOMATO, 20),
            reduce(second, Action.StockStall(TOMATO, 1, Tier.FAIR)).rejection,
        )
        // Tonight's sales set tomorrow's room.
        val next = second.act(Action.Sleep)
        val sold = next.lastNight!!.players.single().sales.sumOf { it.sold }
        assertEquals(mapOf(TOMATO to sold), next.player.soldYesterday)
        assertEquals(emptyMap(), next.player.shownToday)
        assertEquals(Balance.DEFAULT.displayLimit(TOMATO, sold), next.displayRoom(SOLO_PLAYER_ID, TOMATO))
    }

    @Test
    fun demandMultipliersCombineCappedAtTwo() {
        val t = Balance.DEFAULT
        assertEquals(200, t.combinedMultiplierPercent(listOf(150, 170))) // 2.55×, capped
        assertEquals(150, t.combinedMultiplierPercent(listOf(150)))
        assertEquals(100, t.combinedMultiplierPercent(emptyList()))
        // A storm day alone keeps today's storm effect: 80% of the buyers, and of the NPC supply.
        val storm = GameState.new(seed = 1).copy(stormToday = Storm(StormStrength.STORM, GameDate(1), GameDate(1), 10))
        assertEquals(80, storm.demandMultiplierPercent())
        assertEquals(100, GameState.new(seed = 1).demandMultiplierPercent())
        val goods = StallSales.resolve(storm, withGoods = true).goods
        assertEquals(80, goods.single { it.itemId == TOMATO }.npcBrought)
    }

    @Test
    fun playersSalesIntoTheWholesaleMarketShrinkTheNpcTopUp() {
        val t = Balance.DEFAULT
        // Tomato's normal stock is 120; at 60 the NPC farms top up 30% of the gap (18)...
        assertEquals(60 + 18, Wholesale.drifted(t, t.basePopulation, TOMATO, 60))
        // ...and after players sold 10 kg into it, 10 less; never below nothing.
        assertEquals(60 + 8, Wholesale.drifted(t, t.basePopulation, TOMATO, 60, soldToday = 10))
        assertEquals(60, Wholesale.drifted(t, t.basePopulation, TOMATO, 60, soldToday = 60))
        // Above normal it drifts down as before.
        assertEquals(190, Wholesale.drifted(t, t.basePopulation, TOMATO, 220, soldToday = 60))

        // A day where players sold 60 kg of tomato: the night's top-up is 60 kg smaller than on a day without the
        // sale, from the same stock. (A full restock speed, so the top-up is big enough to show all 60.)
        val fast = t.copy(stockDriftPercent = 100)
        val low = GameState.new(seed = 1, fast).noStorms().copy(
            wholesaleStock =
                Wholesale.openingStock(fast, fast.basePopulation) + (TOMATO to 0L),
        )
        val sold = low.withPlayer {
            it.copy(inventory = Inventory.of(TOMATO to 60L))
        }.act(Action.SellWholesale(TOMATO, 60))
        assertEquals(mapOf(TOMATO to 60L), sold.wholesaleSoldToday)
        assertEquals(60, sold.wholesaleStock.getValue(TOMATO))
        val unsold = sold.copy(wholesaleSoldToday = emptyMap()) // the same stock of 60, nothing sold today
        val topUpAfterSale = sold.act(Action.Sleep).wholesaleStock.getValue(TOMATO) - 60
        val topUpWithout = unsold.act(Action.Sleep).wholesaleStock.getValue(TOMATO) - 60
        assertEquals(60, topUpWithout)
        assertEquals(topUpWithout - 60, topUpAfterSale)
        assertEquals(emptyMap(), sold.act(Action.Sleep).wholesaleSoldToday)
    }

    @Test
    fun aDumperCantCrashARivalsRice() {
        // One player stocks 500 kg of rice every morning, a farmer 30 kg; for 28 days the farmer's rice never sells
        // below 0.85× base.
        val two = GameState.new(seed = 2).noStorms().let { start ->
            start.copy(
                players = listOf(
                    start.player.copy(id = "dumper", stall = Stall()),
                    start.player.copy(id = "farmer", stall = Stall()),
                ),
            )
        }
        var state = two
        repeat(GameDate.DAYS_PER_SEASON) {
            state = state.copy(
                players = state.players.map {
                    val units = if (it.id == "dumper") 500L else 30L
                    it.copy(inventory = it.inventory.add(RICE, units, state.date))
                },
            )
            for (id in listOf("dumper", "farmer")) {
                val units = if (id == "dumper") 500L else 30L
                state = reduce(state, PlayerAction(id, Action.StockStall(RICE, units, Tier.FAIR))).state
            }
            state = reduce(state, PlayerAction("dumper", Action.Sleep)).state
            state = reduce(state, PlayerAction("farmer", Action.Sleep)).state
            val sale = state.lastNight!!.players.single { it.playerId == "farmer" }.sales.single()
            assertTrue(sale.sold > 0, "day ${state.date}")
            assertTrue(sale.income.toDouble() / sale.sold >= 0.85 * base(RICE), "day ${state.date}: $sale")
            // The dumper shows at most the stall cap, whatever it stocks.
            assertTrue(state.lastNight!!.players.single { it.playerId == "dumper" }.sales.single().stocked <= 60)
        }
    }
}
