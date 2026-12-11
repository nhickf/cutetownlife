package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.COPPER_BAR
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.COPPER_RING
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.GOLD_BAR
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.JADE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.JADE_CHARM
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.QUARTZ
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RUBY
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RUBY_RING
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SILVER_BAR
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SILVER_NECKLACE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SIMPLE_RING
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-969 (DECISIONS 2026-12-10): jewelry crafted at Ramon's forge, sold at festival stalls, given as gifts. */
class CraftingTest {
    private val fiesta = GameDate(22) // Dry 22, Village Fiesta
    private val neighborsDay = GameDate(76) // Typhoon 20, Neighbors' Day

    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.with(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    private fun miningXp(level: Int): Long = Balance.XP_FOR_LEVEL[level - 1] * 1_000L

    /** Farmer "p1" on [on] at [clock], Mining [level], ₱[cash], 80 stamina, an empty bag; no storms. */
    private fun forge(
        on: GameDate = GameDate(3),
        clock: Clock = Clock.at(9, 0),
        level: Int = 6,
        cash: Long = 10_000,
    ): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(date = on, tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap())).with {
            it.copy(
                clock = clock,
                stamina = 80,
                cash = cash,
                inventory = Inventory(),
                skillMilliXp = mapOf(Skill.MINING to miningXp(level)),
            )
        }
    }

    private fun GameState.holding(itemId: String, n: Long, on: GameDate = date) =
        with { it.copy(inventory = it.inventory.add(itemId, n, on)) }

    /** The goods for every piece once. */
    private fun GameState.stocked() = holding(COPPER_BAR, 1).holding(QUARTZ, 1).holding(SILVER_BAR, 3)
        .holding(JADE, 1).holding(RUBY, 1).holding(GOLD_BAR, 1)

    // The items and the recipes

    @Test
    fun theCatalogRowsAreTheDecision() {
        val expected = mapOf(COPPER_RING to 600, SILVER_NECKLACE to 1_800, JADE_CHARM to 1_800, RUBY_RING to 4_500)
        assertEquals(expected.keys.toList(), CRAFTED_JEWELRY)
        expected.forEach { (id, price) ->
            val item = Catalog.item(id)
            assertEquals(ItemCategory.JEWELRY, item.category, id)
            assertEquals(ItemUnit.PIECE, item.unit, id)
            assertEquals(price, item.basePrice, id)
            assertNull(item.shelfDays, id)
            assertTrue(item.weightKg in 0.01..0.05, id)
            assertTrue(isJewelry(id), id)
            assertTrue(isCraftedJewelry(id), id)
            assertFalse(isRing(id), "$id is not a proposal ring")
            assertFalse(id in Balance.DEFAULT.villageDemand, id)
            assertFalse(id in Wholesale.goods(Balance.DEFAULT), id)
            assertFalse(id in JEWELER_GOODS, id)
            assertFalse(id in Balance.DEFAULT.mining.junkshopBuys, id)
        }
    }

    @Test
    fun theRecipesAreTheDecision() {
        val crafted = Balance.DEFAULT.relationships.crafted
        assertEquals(CRAFTED_JEWELRY, crafted.keys.toList())
        fun line(id: String, n: Long = 1) = Ingredient(listOf(id), n)
        assertEquals(CraftSpec(listOf(line(COPPER_BAR), line(QUARTZ)), 50, 30, 3), crafted[COPPER_RING])
        assertEquals(CraftSpec(listOf(line(SILVER_BAR, 2)), 100, 30, 5), crafted[SILVER_NECKLACE])
        assertEquals(CraftSpec(listOf(line(JADE), line(SILVER_BAR)), 150, 30, 6), crafted[JADE_CHARM])
        assertEquals(CraftSpec(listOf(line(RUBY), line(GOLD_BAR)), 200, 45, 6), crafted[RUBY_RING])
        // Nested in relationships and festivalStalls: Tunables' constructor keeps its slots.
        assertEquals(0, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-980 took the last
    }

    // Crafting

    @Test
    fun eachRecipeCrafts() {
        data class Case(val id: String, val used: Map<String, Long>, val pesos: Long, val minutes: Int)
        listOf(
            Case(COPPER_RING, mapOf(COPPER_BAR to 1L, QUARTZ to 1L), 50, 30),
            Case(SILVER_NECKLACE, mapOf(SILVER_BAR to 2L), 100, 30),
            Case(JADE_CHARM, mapOf(JADE to 1L, SILVER_BAR to 1L), 150, 30),
            Case(RUBY_RING, mapOf(RUBY to 1L, GOLD_BAR to 1L), 200, 45),
        ).forEach { (id, used, pesos, minutes) ->
            val before = forge().stocked()
            val after = before.act(Action.CraftJewelry(id))
            assertEquals(1, after.p().inventory.count(id), id)
            used.forEach { (good, n) ->
                assertEquals(before.p().inventory.count(good) - n, after.p().inventory.count(good), "$id $good")
            }
            assertEquals(10_000L - pesos, after.p().cash, id)
            assertEquals(-pesos, after.p().flowsToday[MoneyFlow.JEWELRY], id)
            assertEquals(Clock.at(9, 0) + minutes, after.p().clock, id)
            assertEquals(80, after.p().stamina, "$id takes no stamina")
            // 2 × MINE's XP a piece, Mining for a farmer (no core-skill bonus).
            val xp = Balance.DEFAULT.xpFor(XpAction.MINE) * 2L * 1_000
            assertEquals(miningXp(6) + xp, after.p().skillMilliXp[Skill.MINING], id)
        }
    }

    @Test
    fun theGoodsGoOldestFirst() {
        val state = forge(on = GameDate(5))
            .holding(SILVER_BAR, 1, on = GameDate(2))
            .holding(SILVER_BAR, 2, on = GameDate(4))
            .holding(JADE, 1)
        val after = state.act(Action.CraftJewelry(JADE_CHARM))
        val left = after.p().inventory.batches.getValue(SILVER_BAR)
        assertEquals(listOf(GameDate(4).day), left.map { it.acquiredOn.day })
        assertEquals(2L, left.sumOf { it.quantity })
    }

    @Test
    fun thePriceIsInflated() {
        val state = forge().stocked().copy(priceIndexPermille = 1_100)
        assertEquals(220L, state.craftPrice(RUBY_RING))
        assertEquals(55L, state.craftPrice(COPPER_RING))
        assertEquals(10_000L - 220, state.act(Action.CraftJewelry(RUBY_RING)).p().cash)
        assertEquals(0L, state.craftPrice(SILVER_BAR))
    }

    @Test
    fun everyRefusalInOrder() {
        val ready = forge().stocked()
        assertEquals(Rejection.NotOnMenu(SILVER_BAR), ready.refused(Action.CraftJewelry(SILVER_BAR)))
        assertEquals(Rejection.NotOnMenu(SIMPLE_RING), ready.refused(Action.CraftJewelry(SIMPLE_RING)))
        // Closed comes before the level, the goods and the cash.
        val closed = forge(clock = Clock.at(7, 59), level = 1, cash = 0)
        assertEquals(Rejection.BlacksmithClosed, closed.refused(Action.CraftJewelry(RUBY_RING)))
        assertEquals(
            Rejection.BlacksmithClosed,
            forge(clock = Clock.at(16, 55)).stocked().refused(Action.CraftJewelry(COPPER_RING)),
        )
        // The level before the goods.
        assertEquals(
            Rejection.SkillTooLow(Skill.MINING, 6),
            forge(level = 5, cash = 0).refused(Action.CraftJewelry(JADE_CHARM)),
        )
        assertEquals(
            Rejection.SkillTooLow(Skill.MINING, 3),
            forge(level = 2).stocked().refused(Action.CraftJewelry(COPPER_RING)),
        )
        assertNull(forge(level = 3).stocked().refused(Action.CraftJewelry(COPPER_RING)))
        // The goods before the cash: the first line short.
        assertEquals(
            Rejection.NotEnoughGoods(RUBY, 0),
            forge(cash = 0).holding(GOLD_BAR, 1).refused(Action.CraftJewelry(RUBY_RING)),
        )
        assertEquals(
            Rejection.NotEnoughGoods(GOLD_BAR, 0),
            forge(cash = 0).holding(RUBY, 1).refused(Action.CraftJewelry(RUBY_RING)),
        )
        assertEquals(
            Rejection.NotEnoughGoods(SILVER_BAR, 1),
            forge().holding(SILVER_BAR, 1).refused(Action.CraftJewelry(SILVER_NECKLACE)),
        )
        // The cash before the clock.
        assertEquals(
            Rejection.NotEnoughCash(200, 199),
            forge(clock = Clock.at(16, 30), cash = 199).stocked().refused(Action.CraftJewelry(RUBY_RING)),
        )
        // The work ends by the forge's closing (17:00): 45 minutes from 16:15 fits, from 16:16 doesn't.
        assertNull(forge(clock = Clock.at(16, 15)).stocked().refused(Action.CraftJewelry(RUBY_RING)))
        assertEquals(
            Rejection.TooLate(Clock.at(17, 1).minutes),
            forge(clock = Clock.at(16, 16)).stocked().refused(Action.CraftJewelry(RUBY_RING)),
        )
        // craftRefusal is what the screen reads.
        assertNull(ready.craftRefusal(ready.p(), RUBY_RING))
    }

    @Test
    fun onePieceACall() {
        val after = forge().holding(SILVER_BAR, 4).act(Action.CraftJewelry(SILVER_NECKLACE))
        assertEquals(1, after.p().inventory.count(SILVER_NECKLACE))
        assertEquals(2, after.p().inventory.count(SILVER_BAR))
    }

    // Selling

    @Test
    fun neverTradedButAFestivalStallTakesThem() {
        val t = Balance.DEFAULT
        CRAFTED_JEWELRY.forEach { id ->
            assertTrue(t.festivalSellable(id), id)
            val holding = forge(clock = Clock.at(6, 0)).holding(id, 1)
            assertEquals(Rejection.NotTraded(id), holding.refused(Action.PostOrder(id, 1, 1_000, 3)), id)
            assertEquals(Rejection.NotTraded(id), holding.refused(Action.SellWholesale(id, 1)), id)
        }
        // The jeweler sells, never buys; the junkshop doesn't take them.
        assertIs<Rejection>(
            forge(clock = Clock.at(10, 0)).holding(RUBY_RING, 1).refused(Action.SellToJunkshop(RUBY_RING, 1)),
        )
    }

    /** "p1" with [n] of [id] made [on], a festival stall rented and stocked at [tier]; the night's sale and the bag. */
    private fun soldAt(on: GameDate, id: String, n: Long, tier: Tier = Tier.FAIR): Pair<StallSale, GameState> {
        val night = forge(on = on, clock = Clock.at(12, 0))
            .holding(id, n)
            .act(Action.RentFestivalStall(0))
            .act(Action.StockFestivalStall(id, n, tier))
            .act(Action.Sleep)
        return night.lastNight!!.players.single { it.playerId == "p1" }.festivalSales.single() to night
    }

    @Test
    fun aFestivalStallSellsTwoAPieceAFestivalAndFourAtTheFiestaAtTheCatalogPrice() {
        val t = Balance.DEFAULT.festivalStalls
        assertEquals(2L, t.craftedPool)
        assertEquals(4L, t.craftedFiestaPool)
        val (fiestaSale, fiestaNight) = soldAt(fiesta, RUBY_RING, 6)
        assertTrue(fiestaSale.festival)
        assertEquals(4L, fiestaSale.sold)
        // Fair tier: ₱4,500 each, the stall's 2% tax.
        assertEquals(18_000L, fiestaSale.income)
        assertEquals(360L, fiestaSale.tax)
        // Unsold pieces come home.
        assertEquals(2, fiestaNight.p().inventory.count(RUBY_RING))
        val (other, otherNight) = soldAt(neighborsDay, JADE_CHARM, 3)
        assertEquals(2L, other.sold)
        assertEquals(3_600L, other.income)
        assertEquals(1, otherNight.p().inventory.count(JADE_CHARM))
        // Premium: 115%.
        assertEquals(690L, soldAt(fiesta, COPPER_RING, 1, Tier.PREMIUM).first.income)
        // Each piece has its own pool.
        val day = forge(on = neighborsDay, clock = Clock.at(12, 0))
        CRAFTED_JEWELRY.forEach { assertEquals(2L, day.festivalPool(it), it) }
        assertEquals(0L, forge(on = GameDate(3)).festivalPool(RUBY_RING))
    }

    // Gifts

    @Test
    fun theLovesTheDefaultLikesAndAChild() {
        val loves = mapOf(
            JADE_CHARM to setOf("pilar", "mika"),
            RUBY_RING to setOf("ramon", "celine", "ivy"),
            SILVER_NECKLACE to setOf("rosa"),
            COPPER_RING to emptySet(),
        )
        Villagers.ALL.forEach { villager ->
            loves.forEach { (id, lovers) ->
                val reaction = reactionTo(villager, id)
                if (villager.id in lovers) {
                    assertEquals(GiftReaction.LOVED, reaction, "${villager.id} $id")
                } else if (!isRomanceCandidate(villager.id)) {
                    // A default like for every other adult; the romance candidates love all jewelry (CTL-899).
                    assertEquals(GiftReaction.LIKED, reaction, "${villager.id} $id")
                }
            }
        }
        // A default like: Teddy and Rudy like every piece.
        CRAFTED_JEWELRY.forEach { id ->
            assertEquals(GiftReaction.LIKED, reactionTo(Villagers.ALL.first { it.id == "teddy" }, id), id)
            assertEquals(GiftReaction.LIKED, reactionTo(Villagers.ALL.first { it.id == "rudy" }, id), id)
            assertTrue(VillagerTastes.DEFAULT_LIKES.any { it.matches(id, Quality.NORMAL) }, id)
            // A child stays neutral; other jewelry is as before.
            assertEquals(GiftReaction.NEUTRAL, childReactionTo(id), id)
            assertFalse(cantGive(id), id)
        }
        assertEquals(GiftReaction.LIKED, childReactionTo(SIMPLE_RING))
    }

    // Save

    @Test
    fun aVersion57SaveGetsTheCraftingNumbers() {
        assertEquals(70, SaveCodec.CURRENT_VERSION)
        val played = reduce(GameState.newFarmer(seed = 5), Action.Sleep).state
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val relationships = JsonObject(tunables.getValue("relationships").jsonObject - "crafted")
        val stalls = JsonObject(tunables.getValue("festivalStalls").jsonObject - "craftedPool" - "craftedFiestaPool")
        val older = JsonObject(
            state +
                (
                    "tunables" to JsonObject(
                        tunables + ("relationships" to relationships) + ("festivalStalls" to stalls),
                    )
                    ),
        )
        val text = JsonObject(mapOf("version" to JsonPrimitive(57), "state" to older)).toString()
        val result = SaveCodec.decode(text)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(57, result.fromVersion)
        assertEquals(played, result.state)
        assertEquals(CraftSpec.DEFAULTS, result.state.tunables.relationships.crafted)
        assertEquals(2L, result.state.tunables.festivalStalls.craftedPool)
        assertEquals(4L, result.state.tunables.festivalStalls.craftedFiestaPool)
    }
}
