package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.PlayerNight
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.StallListing
import com.creativegrpcx.cutetownlife.core.sim.StallSale
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-515: operating income counts held inputs (feed, a butcher's feed corn) when they are used, not when bought. */
class HeldInputsTest {
    private val butcher: Player = GameState.newButcher(seed = 1).players.single()
        .copy(feedGrams = 0, inventory = Inventory.of(), flowsToday = emptyMap())

    private fun Player.paid(kind: MoneyFlow, pesos: Long) =
        copy(cash = cash - pesos, flowsToday = flowsToday + (kind to (flowsToday[kind] ?: 0) - pesos))

    private fun day(income: Long, kept: Long) = mapOf("income" to "$income", "inputs_kept" to "$kept")

    @Test
    fun feedBoughtAndPartlyUsedCountsOnlyWhatWasUsedThatDay() {
        // 10 kg of feed for ₱1,000, 3 kg eaten the same day: ₱300 spent that day, ₱700 kept.
        val held = HeldInputs(butcher)
        val bought = butcher.paid(MoneyFlow.FEED_AND_SEED, 1_000).copy(feedGrams = 10_000)
        held.byDay(butcher, bought, fed = false)
        val fed = bought.copy(feedGrams = 7_000)
        held.byDay(bought, fed, fed = true)
        assertEquals(700, held.value)
        assertEquals(-300.0, day(income = -1_000, kept = held.value).operatingIncome())

        // The next day the other 7 kg are eaten: ₱700 spent then, with nothing bought.
        val before = held.value
        held.byDay(fed, fed.copy(feedGrams = 0), fed = true)
        assertEquals(-700.0, day(income = 0, kept = held.value - before).operatingIncome())
        assertEquals(0, held.value)
    }

    @Test
    fun lotsAreUsedFirstInFirstOutAtWhatEachCost() {
        val held = HeldInputs(butcher)
        val first = butcher.paid(MoneyFlow.FEED_AND_SEED, 500).copy(feedGrams = 5_000)
        held.byDay(butcher, first, fed = false)
        val second = first.paid(MoneyFlow.FEED_AND_SEED, 600).copy(feedGrams = 10_000)
        held.byDay(first, second, fed = false)
        held.byDay(second, second.copy(feedGrams = 4_000), fed = true)
        // 6 kg used: all of the ₱100/kg lot, 1 kg of the ₱120/kg one.
        assertEquals(480, held.value)
    }

    @Test
    fun aButchersCornIsHeldAtCostUntilItSpoilsOrIsFed() {
        val held = HeldInputs(butcher)
        val bought = butcher.paid(MoneyFlow.WHOLESALE_BUY, 120).copy(inventory = Inventory.of(ItemIds.CORN to 4L))
        held.byDay(butcher, bought, fed = false)
        assertEquals(120, held.value)

        // 1 kg spoils in the night: ₱30 spent.
        val morning = bought.copy(inventory = Inventory.of(ItemIds.CORN to 3L), flowsToday = emptyMap())
        held.byNight(bought, morning, spoiledCorn = 1, boardPurchases = 0)
        assertEquals(90, held.value)

        // Fed: 2.5 kg needed and no feed, so all 3 kg go and 500 g stay in the stock at the corn's price.
        val fed = morning.copy(inventory = Inventory.of(), feedGrams = 500)
        held.byDay(morning, fed, fed = true)
        assertEquals(15, held.value)
    }

    @Test
    fun cornDeliveredInTheNightIsHeldAtTheContractPrice() {
        val held = HeldInputs(butcher)
        val morning = butcher.copy(inventory = Inventory.of(ItemIds.CORN to 5L))
        held.byNight(butcher, morning, spoiledCorn = 0, boardPurchases = -150)
        assertEquals(150, held.value)
    }

    @Test
    fun aFarmersCornIsGoodsNotAnInput() {
        val farmer = GameState.newFarmer(
            seed = 1,
        ).players.single().copy(flowsToday = emptyMap(), inventory = Inventory.of())
        val held = HeldInputs(farmer, startStock = mapOf(ItemIds.CORN to 4L))
        val bought = farmer.paid(MoneyFlow.WHOLESALE_BUY, 120).copy(inventory = Inventory.of(ItemIds.CORN to 4L))
        held.byDay(farmer, bought, fed = false)
        assertEquals(0, held.value)
        assertTrue(held.stock.isEmpty(), "only a vendor's goods are stock")
    }

    private val vendor: Player = GameState.newVendor(seed = 1).players.single()
        .copy(inventory = Inventory.of(), flowsToday = emptyMap())

    private fun night(sold: Long = 0, spoiled: Long = 0) = PlayerNight(
        playerId = vendor.id,
        sales = if (sold > 0) {
            listOf(StallSale(vendor.id, ItemIds.TOMATO, Tier.FAIR, stocked = sold, sold = sold, income = 0, tax = 0))
        } else {
            emptyList()
        },
        rent = 0,
        spoiled = if (spoiled > 0) mapOf(ItemIds.TOMATO to spoiled) else emptyMap(),
    )

    @Test
    fun aVendorsStockIsSpentWhenItIsSoldNotWhenBought() {
        // CTL-842: 20 units bought on day 1 for ₱600, 10 sold on the night of day 2 and 10 on the night of day 3.
        val held = HeldInputs(vendor)
        var before = held.value
        held.stockByDay(emptyMap(), mapOf(ItemIds.TOMATO to 20L), paid = 600)
        val day1 = day(income = -600, kept = held.value - before).operatingIncome()
        assertEquals(0.0, day1, "day 1: the purchase is held, not spent")

        before = held.value
        held.stockByNight(mapOf(ItemIds.TOMATO to 20L), mapOf(ItemIds.TOMATO to 10L), night(sold = 10), paid = 0)
        assertEquals(-300.0, day(income = 0, kept = held.value - before).operatingIncome(), "day 2: half the cost")

        before = held.value
        held.stockByNight(mapOf(ItemIds.TOMATO to 10L), emptyMap(), night(sold = 10), paid = 0)
        assertEquals(-300.0, day(income = 0, kept = held.value - before).operatingIncome(), "day 3: the other half")
        assertEquals(0, held.value)
    }

    @Test
    fun aVendorsNightSellsAndSpoilsTheOldestThenHoldsWhatIsDelivered() {
        // 10 at ₱20 held; the night sells 6, 2 spoil, and a contract delivers 5 for ₱150 (₱30 each).
        val held = HeldInputs(vendor)
        held.stockByDay(emptyMap(), mapOf(ItemIds.TOMATO to 10L), paid = 200)
        held.stockByNight(
            mapOf(ItemIds.TOMATO to 10L),
            mapOf(ItemIds.TOMATO to 7L),
            night(sold = 6, spoiled = 2),
            paid = 150,
        )
        assertEquals(2 * 20 + 150L, held.value)
    }

    @Test
    fun aDeliveryThatSpoilsTheSameNightLeavesNoStockBehind() {
        // CTL-846: 35 listed sell, a contract delivers 34 for ₱1,452 and 34 spoil; the vendor holds nothing in the
        // morning, so nothing is held at cost (before, the 34 delivered stayed in the lots for good).
        val held = HeldInputs(vendor)
        held.stockByDay(emptyMap(), mapOf(ItemIds.TOMATO to 35L), paid = 1_050)
        held.stockByNight(
            mapOf(ItemIds.TOMATO to 35L),
            emptyMap(),
            night(sold = 35, spoiled = 34),
            paid = 1_452,
        )
        assertEquals(0, held.value)
        assertEquals(0, held.stock.getValue(ItemIds.TOMATO).quantity)
    }

    @Test
    fun aVendorsStockMovingToItsStallOrTheBoardChangesNothing() {
        val start = GameState.newVendor(seed = 1)
        val id = start.players.single().id
        val bag = start.copy(
            players = start.players.map { it.copy(inventory = Inventory.of(ItemIds.TOMATO to 8L)) },
        )
        val listed = start.copy(
            players = start.players.map {
                it.copy(
                    inventory = Inventory.of(ItemIds.TOMATO to 3L),
                    stall = Stall(
                        listOf(
                            StallListing(
                                ItemIds.TOMATO,
                                Inventory.of(ItemIds.TOMATO to 5L).batches.getValue(ItemIds.TOMATO),
                                Tier.FAIR,
                                Clock.at(6, 0),
                            ),
                        ),
                    ),
                )
            },
        )
        assertEquals(mapOf(ItemIds.TOMATO to 8L), bag.vendorStock(id))
        assertEquals(mapOf(ItemIds.TOMATO to 8L), listed.vendorStock(id))
    }

    @Test
    fun theWatchedTableHoldsAVendorsWholesaleBuyOnTheRealEngine() {
        val start = GameState.newVendor(seed = 1).let { state ->
            state.copy(players = state.players.map { it.copy(clock = Clock.at(6, 0)) })
        }
        val id = start.players.single().id
        val watched = WatchedTable(Table(start))
        assertNull(watched.apply(PlayerAction(id, Action.BuyWholesale(ItemIds.TOMATO, 10))).rejection)
        val paid = -(watched.state.players.single().flowsToday[MoneyFlow.WHOLESALE_BUY] ?: 0)
        assertTrue(paid > 0)
        assertEquals(paid, watched.inputs.getValue(id).value)
    }

    @Test
    fun aVendorsDaysCarryItsStockUntilSold() {
        val world = World(listOf(ActorSpec(Kind.HUMAN, Role.VENDOR)), seed = 1)
        val recorder = Recorder("t", 1, daily = true)
        recorder.begin(world)
        world.play(10, recorder::afterNight)
        val days = recorder.days.records()
        assertEquals(world.heldInputs("p1").toDouble(), days.sumOf { it.num("inputs_kept") })
        assertTrue(days.any { it.num("inputs_kept") != 0.0 }, "a vendor buys stock and sells it over the days")
    }

    @Test
    fun theWatchedTableHoldsFeedBoughtOnTheRealEngine() {
        val start = GameState.newButcher(seed = 1).let { state ->
            state.copy(players = state.players.map { it.copy(feedGrams = 0, clock = Clock.at(7, 0)) })
        }
        val id = start.players.single().id
        val watched = WatchedTable(Table(start))
        assertNull(watched.apply(PlayerAction(id, Action.BuyFeed(10))).rejection)
        val paid = -(watched.state.players.single().flowsToday[MoneyFlow.FEED_AND_SEED] ?: 0)
        assertEquals(paid, watched.inputs.getValue(id).value)

        assertNull(watched.apply(PlayerAction(id, Action.FeedAnimals)).rejection)
        val left = watched.state.players.single().feedGrams
        assertTrue(left in 1 until 10_000, "the hens ate some of it")
        // What was eaten is spent (rounded down), the rest is kept.
        assertEquals(paid - paid * (10_000 - left) / 10_000, watched.inputs.getValue(id).value)
    }

    @Test
    fun aDaysRowCarriesWhatItsInputsKept() {
        val world = World(listOf(ActorSpec(Kind.HUMAN, Role.BUTCHER)), seed = 1)
        val recorder = Recorder("t", 1, daily = true)
        recorder.begin(world)
        world.play(10, recorder::afterNight)
        val days = recorder.days.records()
        assertEquals(world.heldInputs("p1").toDouble(), days.sumOf { it.num("inputs_kept") })
        assertEquals(world.heldInputs("p1").toDouble(), days.last().num("inputs_held"))
        assertTrue(days.any { it.num("inputs_kept") != 0.0 }, "a butcher buys and feeds feed in its first days")
    }

    @Test
    fun aChicksFeedIsCountedWithTheChickUntilItsFirstEggThenAsCost() {
        // CTL-520: one chick, no hens. 10 kg of feed at ₱100/kg; a chick eats 200 g (₱20) a day.
        val t = Balance.DEFAULT
        val chick = Animal(id = 1, kind = AnimalKind.CHICKEN)
        val start = butcher.copy(animals = listOf(chick))
        val held = HeldInputs(start, t)
        val bought = start.paid(MoneyFlow.FEED_AND_SEED, 1_000).copy(feedGrams = 10_000)
        held.byDay(start, bought, fed = false)

        // While it grows, what it eats stays held with the chick: no cost.
        val eat = t.livestock.chickenFeedGrams
        val growingDay = bought.copy(feedGrams = bought.feedGrams - eat)
        var before = held.value
        held.byDay(bought, growingDay, fed = true)
        assertEquals(0.0, day(income = 0, kept = held.value - before).operatingIncome())
        assertEquals(eat * 100 / 1_000, held.growing.getValue(1))

        // Grown, it lays from that day on: its feed is spent as it is eaten; what it ate growing stays with it.
        val hen = chick.copy(fedDays = t.livestock.chickenAdultFedDays)
        val laying = growingDay.copy(animals = listOf(hen))
        before = held.value
        held.byDay(laying, laying.copy(feedGrams = laying.feedGrams - eat), fed = true)
        assertEquals(-(eat * 100 / 1_000).toDouble(), day(income = 0, kept = held.value - before).operatingIncome())
        assertEquals(eat * 100 / 1_000, held.growing.getValue(1))

        // Butchered: its counted feed leaves with it, spent that day.
        val fed = laying.copy(feedGrams = laying.feedGrams - eat)
        before = held.value
        held.byDay(fed, fed.copy(animals = emptyList()), fed = false)
        assertEquals(-(eat * 100 / 1_000).toDouble(), day(income = 0, kept = held.value - before).operatingIncome())
        assertTrue(held.growing.isEmpty())
    }

    @Test
    fun aGrowingAnimalsShareIsByWhatItEats() {
        // A hen and a piglet fed together: the hen's 200 g spent, the piglet's 2 kg held with it.
        val t = Balance.DEFAULT
        val hen = Animal(id = 1, kind = AnimalKind.CHICKEN, fedDays = t.livestock.chickenAdultFedDays)
        val piglet = Animal(id = 2, kind = AnimalKind.PIG)
        val start = butcher.copy(animals = listOf(hen, piglet))
        val held = HeldInputs(start, t)
        val bought = start.paid(MoneyFlow.FEED_AND_SEED, 1_000).copy(feedGrams = 10_000)
        held.byDay(start, bought, fed = false)
        val eaten = t.livestock.chickenFeedGrams + t.livestock.pigFeedGrams
        held.byDay(bought, bought.copy(feedGrams = 10_000 - eaten), fed = true)
        assertEquals(mapOf(2 to t.livestock.pigFeedGrams * 100 / 1_000), held.growing)
        assertEquals(1_000 - t.livestock.chickenFeedGrams * 100 / 1_000, held.value)
    }
}
