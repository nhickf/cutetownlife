package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-310: plot leasing and rent, crop yields, harvest quality. */
class PlotsTest {
    private val t = Balance.DEFAULT
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private val rich = GameState.newFarmer(seed = 1).withPlayer { it.copy(cash = 100_000) }

    @Test
    fun theThirteenthPlotIsRejected() {
        var state = rich
        repeat(8) { state = state.act(Action.LeasePlot) } // 4 starting plots + 8 = 12
        assertEquals(12, state.player.plots.size)
        assertEquals(100_000 - 8 * t.plotLeasePrice, state.player.cash)
        assertEquals(-8 * t.plotLeasePrice, state.player.flowsToday[MoneyFlow.UPGRADES])
        assertEquals(Rejection.PlotCapReached(12), reduce(state, Action.LeasePlot).rejection)
        // The cap follows the size factor: 24 at 2.0 (Town 20 and City 30 are stored for later).
        assertEquals(24, rich.sizedFor(4).plotCap())
        assertEquals(20, t.townPlotCap)
        assertEquals(30, t.cityPlotCap)
        val poor = GameState.newFarmer(seed = 1).withPlayer { it.copy(cash = 100) }
        assertEquals(Rejection.NotEnoughCash(t.plotLeasePrice, 100), reduce(poor, Action.LeasePlot).rejection)
    }

    @Test
    fun rentIsChargedPerLeasedPlotEachSeason() {
        val six = rich.act(Action.LeasePlot).act(Action.LeasePlot).noStorms()
        assertEquals(6, six.player.plots.size)
        // Day 1 is the season's first night: rent on all 6 plots (the 4 starting ones are leased too).
        val night1 = six.act(Action.Sleep)
        assertEquals(6 * t.plotRentPerSeason, night1.lastNight!!.players.single().rent)
        assertEquals(-6 * t.plotRentPerSeason, night1.lastNight!!.players.single().flows[MoneyFlow.RENT])
        // No more until the next season's first night (day 29).
        var state = night1
        repeat(27) { state = state.act(Action.Sleep) }
        assertEquals(GameDate(29), state.date)
        assertEquals(0, state.lastNight!!.players.single().rent)
        state = state.act(Action.Sleep)
        assertEquals(6 * t.plotRentPerSeason, state.lastNight!!.players.single().rent)
        // Rent cash can't cover is debt, but it doesn't count toward suspending a stall.
        val broke = six.withPlayer { it.copy(cash = 0) }.act(Action.Sleep).player
        assertEquals(6 * t.plotRentPerSeason, broke.debt)
        assertEquals(0, broke.unpaidRentDays)
    }

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    @Test
    fun yieldsComeFromTheTunableTable() {
        val tomato = Catalog.item(ItemIds.TOMATO)
        assertEquals(t.cropYieldKg.getValue(ItemIds.TOMATO), t.yieldUnits(tomato, tomato.crop!!.bestSeason))
        assertEquals(
            50,
            t.copy(
                cropYieldKg = mapOf(ItemIds.TOMATO to 100),
                cropYieldPercent = 50,
            ).yieldUnits(tomato, tomato.crop!!.bestSeason),
        )
        assertEquals(Catalog.crops.map { it.id }.toSet(), t.cropYieldKg.keys)
    }

    @Test
    fun qualitySharesAtFarmingFiveMatchWithinAPoint() {
        val (silver, gold) = t.qualityChances(5)
        assertEquals(20.0, silver, 1e-9) // 5% + 3% x 5
        assertEquals(5.0, gold, 1e-9) // 1% at Farming 3, rising evenly to 15% at 10
        assertEquals(0.0, t.qualityChances(2).second, 1e-9)
        assertEquals(15.0, t.qualityChances(10).second, 1e-9)
        val random = SeededRandom(7)
        val rolls = List(10_000) { t.rollQuality(random, 5) }
        assertTrue(
            abs(
                rolls.count {
                    it == Quality.SILVER
                } / 100.0 - silver,
            ) <= 1.0,
            "${rolls.count { it == Quality.SILVER }}",
        )
        assertTrue(
            abs(
                rolls.count {
                    it == Quality.GOLD
                } / 100.0 - gold,
            ) <= 1.0,
            "${rolls.count { it == Quality.GOLD }}",
        )
    }

    @Test
    fun aHarvestRollsItsQualityFromTheGamesStream() {
        val ready = rich.withPlayer {
            it.copy(
                plots = List(4) {
                    Plot.Ready(ItemIds.TOMATO, 4, 10, 0)
                },
                skillMilliXp = mapOf(Skill.FARMING to 40_000_000),
            )
        }
        var state = ready
        (0..3).forEach { state = state.act(Action.Harvest(it)) }
        assertEquals(40, state.player.inventory.count(ItemIds.TOMATO))
        assertTrue(state.rngState != ready.rngState) // the rolls came from the game's stream
        // The same game harvests the same way.
        var again = ready
        (0..3).forEach { again = again.act(Action.Harvest(it)) }
        assertEquals(state.player.inventory, again.player.inventory)
    }

    @Test
    fun aGoldTomatoSellsForOneAndAHalfTimesANormalOne() {
        fun sale(quality: Quality): StallSale {
            val stall = GameState.new(seed = 1).withPlayer {
                it.copy(
                    clock = Clock.at(5, 45),
                    stall = Stall(),
                    inventory = Inventory().add(ItemIds.TOMATO, 10, GameDate.FIRST, quality),
                )
            }.act(Action.StockStall(ItemIds.TOMATO, 10, Tier.FAIR))
            return StallSales.resolve(stall).sales.single()
        }
        val normal = sale(Quality.NORMAL)
        val gold = sale(Quality.GOLD)
        assertEquals(normal.sold, gold.sold) // quality goods count toward the same demand
        assertEquals(10, gold.sold)
        assertEquals((normal.income * 1.5).roundToLong(), gold.income)
        assertEquals((normal.income * 1.25).roundToLong(), sale(Quality.SILVER).income)

        // The wholesale market pays the premium too.
        val price = Wholesale.sellPrice(t, t.basePopulation, ItemIds.TOMATO, 120)
        val lot = listOf(Batch(4, GameDate.FIRST, Quality.GOLD), Batch(6, GameDate.FIRST))
        val midpoint = (price + Wholesale.sellPrice(t, t.basePopulation, ItemIds.TOMATO, 130)) / 2
        assertEquals(
            total(midpoint * 1.5, 4) + total(midpoint, 6),
            Wholesale.sellTotal(t, t.basePopulation, ItemIds.TOMATO, 120, lot),
        )
    }

    @Test
    fun qualityIsSavedAndOldSavesLoadNormalGoods() {
        val gold = rich.withPlayer {
            it.copy(inventory = Inventory().add(ItemIds.TOMATO, 5, GameDate.FIRST, Quality.GOLD))
        }
        assertEquals(gold, assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(gold))).state)
        // A save from before CTL-310 has no quality on its batches: they load as normal goods.
        val plain = rich.withPlayer { it.copy(inventory = Inventory.of(ItemIds.TOMATO to 5L)) }
        val old = SaveCodec.encode(plain).replace(Regex(",?\"quality\":\"NORMAL\""), "")
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old)).state
        assertEquals(listOf(Batch(5, GameDate.FIRST, Quality.NORMAL)), loaded.player.inventory.batches[ItemIds.TOMATO])
    }
}
