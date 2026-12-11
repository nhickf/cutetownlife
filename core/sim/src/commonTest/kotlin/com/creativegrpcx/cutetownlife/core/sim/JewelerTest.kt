package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.FINE_RING
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.FRIENDSHIP_BRACELET
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.GOLD_BAR
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RUBY
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SILVER_BAR
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SIMPLE_RING
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.WEDDING_BANDS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** CTL-928 (D-904, D-1104): the traveling jeweler's menu and prices, buying, gold bars and rubies, the save. */
class JewelerTest {
    private val fiesta = GameDate(22) // Dry 22, Village Fiesta
    private val ordinary = GameDate(23)

    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = players.map(change))

    private fun GameState.act(action: Action): Outcome {
        val outcome = reduce(this, PlayerAction("p1", action))
        assertNull(outcome.rejection, "$action")
        return outcome
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, PlayerAction("p1", action)).rejection

    /** A farmer "p1" on [on] at [clock] with [cash] and 80 stamina; no storms. */
    private fun world(on: GameDate = fiesta, clock: Clock = Clock.at(12, 0), cash: Long = 20_000): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(
            date = on,
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap()),
        ).withPlayer { it.copy(clock = clock, cash = cash, stamina = 80) }
    }

    @Test
    fun theCatalogRowsAreTheDecision() {
        val gold = Catalog.item(GOLD_BAR)
        assertEquals(ItemCategory.MINED, gold.category)
        assertEquals(ItemUnit.PIECE, gold.unit)
        assertEquals(2_200, gold.basePrice)
        val ruby = Catalog.item(RUBY)
        assertEquals(ItemCategory.MINED, ruby.category)
        assertEquals(ItemUnit.PIECE, ruby.unit)
        assertEquals(900, ruby.basePrice)
        assertEquals(150, Balance.DEFAULT.festivalStalls.jewelerPercent)
    }

    @Test
    fun theMenuIsOneAndAHalfTimesTheCatalogAfterInflation() {
        val expected = mapOf(
            FRIENDSHIP_BRACELET to 375L,
            SIMPLE_RING to 4_500L,
            FINE_RING to 9_000L,
            WEDDING_BANDS to 3_750L,
            GOLD_BAR to 3_300L,
            RUBY to 1_350L,
        )
        assertEquals(expected, world().jewelerMenu())
        assertEquals(expected.keys.toList(), world().jewelerMenu().keys.toList())
        // After inflation: 150% first, then the price index.
        val inflated = world().copy(priceIndexPermille = 1_040)
        assertEquals(4_680L, inflated.jewelerMenu()[SIMPLE_RING])
        assertEquals(1_404L, inflated.jewelerMenu()[RUBY])
        // Never cheaper than Ramon's.
        val state = world()
        assertTrue(state.jewelerPrice(SIMPLE_RING) > state.ringPrice(RingTier.SIMPLE))
        assertTrue(state.jewelerPrice(FINE_RING) > state.ringPrice(RingTier.FINE))
        assertTrue(state.jewelerPrice(WEDDING_BANDS) > state.bandsOrderPrice())
        assertTrue(state.jewelerPrice(FRIENDSHIP_BRACELET) > state.braceletPrice())
        // The tunable moves every price.
        val dearer = state.copy(
            tunables = state.tunables.copy(festivalStalls = FestivalStallTunables(jewelerPercent = 200)),
        )
        assertEquals(4_400L, dearer.jewelerPrice(GOLD_BAR))
    }

    @Test
    fun theJewelerStandsWhenTheFoodCartsDo() {
        assertTrue(world().jewelerStockToday())
        assertFalse(world(ordinary).jewelerStockToday())
        assertEquals(emptyMap(), world(ordinary).jewelerMenu())
        val off = world().let { it.copy(tunables = it.tunables.copy(economyEvents = EventFrequency.OFF)) }
        assertFalse(off.jewelerStockToday())
        val typhoon = world().copy(stormToday = Storm(StormStrength.TYPHOON, fiesta, GameDate(20), 40))
        assertFalse(typhoon.jewelerStockToday())
        listOf(world(), world(ordinary), off, typhoon).forEach {
            assertEquals(it.foodCartsToday(), it.jewelerStockToday())
        }
    }

    @Test
    fun buyingARingIsAnErrandAndAJewelrySink() {
        val outcome = world().act(Action.BuyFromJeweler(SIMPLE_RING))
        val p = outcome.state.p()
        assertEquals(20_000L - 4_500, p.cash)
        assertEquals(1L, p.inventory.count(SIMPLE_RING))
        assertEquals(-4_500L, p.flowsToday[MoneyFlow.JEWELRY])
        assertEquals(FlowClass.SINK, MoneyFlow.JEWELRY.flowClass)
        // An errand: 10 minutes, no stamina.
        assertEquals(Clock.at(12, 10), p.clock)
        assertEquals(80, p.stamina)
        // More than one at once.
        val gems = world().act(Action.BuyFromJeweler(RUBY, 3)).state.p()
        assertEquals(3L, gems.inventory.count(RUBY))
        assertEquals(20_000L - 3 * 1_350, gems.cash)
    }

    @Test
    fun everyRefusalInOrder() {
        val buy = Action.BuyFromJeweler(GOLD_BAR)
        val closed = Rejection.JewelerClosed(Clock.at(12, 0), Clock.at(21, 0))
        // Not a festival afternoon: an ordinary day, events off, a typhoon landed.
        assertEquals(Rejection.NoFestivalToday, world(ordinary).refused(buy))
        val off = world().let { it.copy(tunables = it.tunables.copy(economyEvents = EventFrequency.OFF)) }
        assertEquals(Rejection.NoFestivalToday, off.refused(buy))
        val typhoon = world().copy(stormToday = Storm(StormStrength.TYPHOON, fiesta, GameDate(20), 40))
        assertEquals(Rejection.NoFestivalToday, typhoon.refused(buy))
        // The hours: from 12:00, an errand that ends by 21:00; before the menu, amount and cash are looked at.
        assertEquals(closed, world(clock = Clock.at(11, 50), cash = 0).refused(Action.BuyFromJeweler(TOMATO, 0)))
        assertNull(world(clock = Clock.at(20, 50)).jewelerRefusal(world().p(), GOLD_BAR, 1))
        assertEquals(closed, world(clock = Clock.at(20, 55)).refused(buy))
        // Not on the menu: anything else, even another mined good.
        assertEquals(Rejection.NotOnMenu(SILVER_BAR), world(cash = 0).refused(Action.BuyFromJeweler(SILVER_BAR, 0)))
        assertEquals(Rejection.NotOnMenu(TOMATO), world().refused(Action.BuyFromJeweler(TOMATO)))
        // An amount below 1, before the cash.
        assertEquals(Rejection.InvalidQuantity(0), world(cash = 0).refused(Action.BuyFromJeweler(GOLD_BAR, 0)))
        assertEquals(Rejection.InvalidQuantity(-2), world().refused(Action.BuyFromJeweler(GOLD_BAR, -2)))
        // Not enough cash for all of it.
        assertEquals(
            Rejection.NotEnoughCash(needed = 6_600, available = 5_000),
            world(cash = 5_000).refused(Action.BuyFromJeweler(GOLD_BAR, 2)),
        )
        assertNull(world(cash = 6_600).refused(Action.BuyFromJeweler(GOLD_BAR, 2)))
    }

    @Test
    fun aRingFromTheJewelerProposesAsRamonsDoes() {
        val bought = world().act(Action.BuyFromJeweler(SIMPLE_RING)).state
            .withPlayer {
                it.copy(
                    partner = Partner("ivy", since = GameDate(1)),
                    friendship = it.friendship + ("ivy" to Friendship(points = 1_000, met = true)),
                )
            }
        val outcome = bought.act(Action.GiveGift("ivy", SIMPLE_RING))
        val gift = assertNotNull(outcome.gift)
        assertTrue(gift.proposed)
        assertEquals(Engagement("ivy", RingTier.SIMPLE, since = fiesta), outcome.state.p().engaged)
        assertEquals(0L, outcome.state.p().inventory.count(SIMPLE_RING))
        // The bracelet asks out and the bands count for the wedding as Ramon's do: the same catalog items.
        assertTrue(isJewelry(FRIENDSHIP_BRACELET))
        assertTrue(isJewelry(WEDDING_BANDS))
        assertEquals(1L, world().act(Action.BuyFromJeweler(WEDDING_BANDS)).state.p().inventory.count(WEDDING_BANDS))
    }

    @Test
    fun theTastes() {
        fun reaction(villager: String, item: String) = reactionTo(Villagers.byId(villager)!!, item)
        assertEquals(GiftReaction.LOVED, reaction("ramon", GOLD_BAR))
        // Ramon's silver bar stand-in is a like now.
        assertEquals(GiftReaction.LIKED, reaction("ramon", SILVER_BAR))
        assertEquals(GiftReaction.LIKED, reaction("ramon", RUBY))
        assertEquals(GiftReaction.LOVED, reaction("celine", RUBY))
        assertEquals(GiftReaction.LOVED, reaction("ivy", RUBY))
        assertEquals(GiftReaction.LIKED, reaction("celine", GOLD_BAR))
        assertEquals(GiftReaction.LIKED, reaction("ivy", GOLD_BAR))
        // Everyone else likes both.
        Villagers.ALL.filter { it.id !in setOf("ramon", "celine", "ivy") }.forEach {
            assertEquals(GiftReaction.LIKED, reactionTo(it, GOLD_BAR), it.id)
            assertEquals(GiftReaction.LIKED, reactionTo(it, RUBY), it.id)
        }
        // A child keeps disliking mined goods.
        assertEquals(GiftReaction.DISLIKED, childReactionTo(GOLD_BAR))
        assertEquals(GiftReaction.DISLIKED, childReactionTo(RUBY))
        // A gift, not a tool.
        assertFalse(cantGive(GOLD_BAR))
        assertFalse(cantGive(RUBY))
    }

    @Test
    fun goldBarsAndRubiesAreNeverTraded() {
        val t = Balance.DEFAULT
        listOf(GOLD_BAR, RUBY).forEach { id ->
            assertFalse(id in t.villageDemand, id)
            assertFalse(id in Wholesale.goods(t), id)
            assertFalse(t.festivalSellable(id), id)
        }
        val holding = world(clock = Clock.at(9, 0)).withPlayer {
            it.copy(inventory = it.inventory.add(GOLD_BAR, 2, fiesta))
        }
        assertEquals(Rejection.NotTraded(GOLD_BAR), holding.refused(Action.PostOrder(GOLD_BAR, 1, 3_000, 3)))
        assertEquals(Rejection.NotTraded(RUBY), holding.refused(Action.PostOrder(RUBY, 1, 1_000, 3, OrderSide.BUY)))
    }

    @Test
    fun theJunkshopBuysThemAtItsReducedPrice() {
        val t = Balance.DEFAULT
        assertTrue(GOLD_BAR in t.mining.junkshopBuys)
        assertTrue(RUBY in t.mining.junkshopBuys)
        assertFalse(GOLD_BAR in t.mining.hardwareBuys)
        listOf(GOLD_BAR to 2_200, RUBY to 900).forEach { (id, base) ->
            val wholesale = Pricing.wholesaleSell(base, 1.0, 1.0, t.wholesaleSellDiscountPercent)
            assertEquals(wholesale * 60 / 100.0, t.shopPrice(id), id)
        }
        val holding = world(clock = Clock.at(9, 0)).withPlayer {
            it.copy(cash = 0, inventory = it.inventory.add(GOLD_BAR, 2, fiesta).add(RUBY, 1, fiesta))
        }
        val sold = holding.act(Action.SellToJunkshop(GOLD_BAR, 2)).state.p()
        assertEquals(0L, sold.inventory.count(GOLD_BAR))
        assertTrue(sold.cash > 0)
        assertTrue(sold.cash < 2 * 2_200)
        assertEquals(sold.cash, sold.flowsToday[MoneyFlow.SHOP_SALES])
        assertIs<Rejection>(holding.refused(Action.SellToHardware(GOLD_BAR, 1)))
    }

    /** [played] as a version 39 save wrote it: no `jewelerPercent`, the junkshop lists without gold bars and rubies. */
    private fun asVersion39(played: GameState, junkshop: (List<String>) -> List<String>): String {
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val stalls = JsonObject(tunables.getValue("festivalStalls").jsonObject - "jewelerPercent")
        val mining = tunables.getValue("mining").jsonObject
        val olderMining = listOf("junkshopBuys", "junkshopReducedGoods").fold(mining) { acc, key ->
            val ids = acc.getValue(key).jsonArray.map { it.jsonPrimitive.content }
            JsonObject(acc + (key to JsonArray(junkshop(ids).map { JsonPrimitive(it) })))
        }
        val olderState = JsonObject(
            state + ("tunables" to JsonObject(tunables + ("festivalStalls" to stalls) + ("mining" to olderMining))),
        )
        return JsonObject(mapOf("version" to JsonPrimitive(39), "state" to olderState)).toString()
    }

    @Test
    fun aVersion39SaveGetsTheJewelerAndTheJunkshopsNewGoods() {
        assertEquals(81, SaveCodec.CURRENT_VERSION)
        val played = reduce(GameState.newFarmer(seed = 5), Action.Sleep).state
        val result = SaveCodec.decode(asVersion39(played) { it - setOf(GOLD_BAR, RUBY) - deepGoods })
        assertIs<DecodeResult.Ok>(result)
        assertEquals(39, result.fromVersion)
        assertEquals(played, result.state)
        assertEquals(150, result.state.tunables.festivalStalls.jewelerPercent)
    }

    @Test
    fun aVersion39SaveKeepsItsOwnJunkshopList() {
        val played = reduce(GameState.newFarmer(seed = 5), Action.Sleep).state
        // A what-if junkshop that buys only copper ore: the new goods join it, nothing else comes back.
        val result = SaveCodec.decode(asVersion39(played) { listOf("copper_ore") })
        val mining = assertIs<DecodeResult.Ok>(result).state.tunables.mining
        // Save 55 (CTL-962) appends the deep cave's goods after them.
        assertEquals(listOf("copper_ore", GOLD_BAR, RUBY) + deepGoods, mining.junkshopBuys)
        assertEquals(listOf("copper_ore", GOLD_BAR, RUBY) + deepGoods, mining.junkshopReducedGoods)
        // A current world passes through the migration unchanged and round-trips.
        val state = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject.getValue("state").jsonObject
        assertEquals(state, SaveCodec.jeweler(state))
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
    }

    /** The goods save 55 (CTL-962) adds to the junkshop lists: a version 39 save never had them. */
    private val deepGoods = listOf(ItemIds.GOLD_ORE, ItemIds.JADE, ItemIds.SHELL_FOSSIL, ItemIds.FERN_FOSSIL)
}
