package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.KITCHEN_COUNTER
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CRAB
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGG
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.FRIED_EGG_RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.GIANT_GROUPER
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PUMPKIN
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TILAPIA
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.VEGETABLE_STEW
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

/** CTL-944: the collection book in the engine (D-1201): what counts, the sets, the first-find outcome, the bonuses. */
class CollectionTest {
    private val GameState.player: Player get() = players.first()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(
        players =
            listOf(change(player)) + players.drop(1),
    )

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.actFor(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id $action")
        return outcome.state
    }

    private fun GameState.p(id: String): Player = players.first { it.id == id }

    /** A book holding every entry of [set] except [without]. */
    private fun bookOf(set: CollectionSet, without: String? = null): Map<String, BookEntry> =
        collectionEntries(set).filter { it != without }.associateWith { BookEntry(1, Quality.NORMAL, 1) }

    private fun Player.complete(vararg sets: CollectionSet) = copy(
        setsComplete =
            setsComplete + sets.associateWith { 1 },
    )

    // ---- the sets

    @Test
    fun theSetsAreDerivedFromTheCatalogTheMiningTablesAndTheRecipes() {
        assertEquals(7, collectionEntries(CollectionSet.CROPS).size)
        assertEquals(7, collectionEntries(CollectionSet.FISH).size)
        assertTrue(
            CRAB in collectionEntries(CollectionSet.FISH) && GIANT_GROUPER in collectionEntries(CollectionSet.FISH),
        )
        assertEquals(
            setOf(
                "stone", "gravel", "clay", "coal", "copper_ore", "iron_ore", "silver_ore", "quartz", "amethyst",
                // CTL-962: the deep cave's floors 21–40.
                "gold_ore", "jade", "ruby", "shell_fossil", "fern_fossil",
            ),
            collectionEntries(CollectionSet.MINED).toSet(),
        )
        assertEquals(14, collectionEntries(CollectionSet.MINED).size)
        assertEquals(8, collectionEntries(CollectionSet.DISHES).size)
        assertFalse(ItemIds.FRUIT_SHAKE in collectionEntries(CollectionSet.DISHES))
        assertTrue(ItemIds.WHOLE_ROAST_PIG in collectionEntries(CollectionSet.DISHES))
        assertEquals(CollectionSet.CROPS, collectionSetOf(TOMATO))
        assertNull(collectionSetOf(ItemIds.COPPER_BAR))
        assertNull(collectionSetOf(ItemIds.GOLD_BAR))
        // CTL-962: floors 31–40 mine rubies, so the ruby joined the mined set.
        assertEquals(CollectionSet.MINED, collectionSetOf(ItemIds.RUBY))
    }

    @Test
    fun theTunablesCarryOneMoreNestedGroup() {
        assertEquals(0, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-980 took the last
        assertEquals(CollectionTunables(5, 5, 110, 110), Balance.DEFAULT.collection)
    }

    // ---- the sources

    private val farmer = GameState.newFarmer(seed = 1)

    private fun GameState.withReady(cropId: String = TOMATO, units: Long = 10) = withPlayer {
        it.copy(plots = listOf(Plot.Ready(cropId, 4, units, 0), Plot.Ready(cropId, 4, units, 0)) + it.plots.drop(2))
    }

    @Test
    fun aHarvestCountsInTheBookWithItsQuality() {
        val outcome = reduce(farmer.withReady(), Action.Harvest(0))
        val entry = assertNotNull(bookEntry(outcome.state.player, TOMATO))
        assertEquals(10L, entry.count)
        assertEquals(farmer.date.day, entry.firstFoundOn)
        assertEquals(listOf(NewFind(TOMATO, CollectionSet.CROPS, entry.best)), outcome.found)
        assertEquals(emptyList(), outcome.setsCompleted)
    }

    @Test
    fun anEarlyHarvestCountsToo() {
        val warned = farmer.copy(
            date = GameDate(57),
            storms = listOf(
                Storm(StormStrength.TYPHOON, landsOn = GameDate(59), announcedOn = GameDate(56), cropLossPercent = 70),
            ),
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap()),
        ).withPlayer {
            it.copy(plots = listOf(Plot.Growing(PUMPKIN, 80, false, 100, 10, 0)) + it.plots.drop(1))
        }
        val outcome = reduce(warned, Action.EarlyHarvest(0))
        assertNull(outcome.rejection)
        assertEquals(NewFind(PUMPKIN, CollectionSet.CROPS, Quality.NORMAL), outcome.found.single())
        assertTrue(bookEntry(outcome.state.player, PUMPKIN)!!.count > 0)
    }

    @Test
    fun theBestQualityIsKeptAndTheCountAdds() {
        val p = farmer.player
            .bookFound(TOMATO, Quality.SILVER, 4, day = 3)
            .bookFound(TOMATO, Quality.NORMAL, 5, day = 4)
            .bookFound(TOMATO, Quality.GOLD, 1, day = 5)
            .bookFound(TOMATO, Quality.SILVER, 2, day = 6)
        assertEquals(BookEntry(firstFoundOn = 3, best = Quality.GOLD, count = 12), p.book.getValue(TOMATO))
        assertEquals(CollectionProgress(1, 7, 1), collectionProgress(p, CollectionSet.CROPS))
        // Items in no set change nothing.
        assertEquals(p, p.bookFound(ItemIds.COPPER_BAR, Quality.GOLD, 1, 7))
    }

    private val asRolled = Balance.DEFAULT.copy(fishing = Balance.DEFAULT.fishing.copy(fishKgPercent = 100))

    private fun fisher(seed: Int, level: Int = 1): GameState = GameState.newFisher(seed, asRolled).withPlayer {
        it.copy(
            clock = Clock.at(6, 0),
            skillMilliXp = it.skillMilliXp + (Skill.FISHING to Balance.XP_FOR_LEVEL[level - 1] * 1_000),
        )
    }

    @Test
    fun aCastThatBitsCountsTheWholeKgAndTheCreelCountsAtNight() {
        // A bite of 0.5..1 kg: no whole kg reaches the bag, the entry is there at once, the night adds the rounded kg.
        val cast = (1..3_000).map { fisher(it) }.first { s ->
            val r = reduce(s, Action.Cast(FishingSpot.POND, CastTiming.Auto, false)).state.player.fishing.lastCast!!
            r.itemId != null && r.grams in 500..999
        }
        val outcome = reduce(cast, Action.Cast(FishingSpot.POND, CastTiming.Auto, false))
        assertEquals(NewFind(TILAPIA, CollectionSet.FISH, Quality.NORMAL), outcome.found.single())
        assertEquals(0L, outcome.state.player.book.getValue(TILAPIA).count)
        val night = outcome.state.act(Action.Sleep)
        assertEquals(1L, night.player.book.getValue(TILAPIA).count)
        assertEquals(1L, night.player.inventory.count(TILAPIA))
    }

    @Test
    fun aMissCountsNothing() {
        val miss = (1..3_000).map { fisher(it) }.first { s ->
            reduce(s, Action.Cast(FishingSpot.POND, CastTiming.Auto, false)).state.player.fishing.lastCast!!.itemId ==
                null
        }
        assertTrue(miss.act(Action.Cast(FishingSpot.POND, CastTiming.Auto, false)).player.book.isEmpty())
    }

    @Test
    fun collectingTrapsCountsTheCrabKgThatReachTheBag() {
        val set = fisher(1, level = 5).withPlayer {
            it.copy(clock = Clock.at(9, 0), fishing = it.fishing.copy(trapGrams = 2_500))
        }
        val outcome = reduce(set, Action.CollectTraps)
        assertEquals(NewFind(CRAB, CollectionSet.FISH, Quality.NORMAL), outcome.found.single())
        assertEquals(2L, outcome.state.player.book.getValue(CRAB).count)
        // The 500 g left in the creel round up at night and join the count.
        assertEquals(3L, outcome.state.act(Action.Sleep).player.book.getValue(CRAB).count)
    }

    private val mining = Balance.DEFAULT.copy(
        mining = Balance.DEFAULT.mining.copy(mineKgPercent = 100, deepFindPercent = 100),
    )

    private fun atQuarry(seed: Int = 1, tunables: Tunables = mining): GameState =
        GameState.newWorker(seed, tunables).build(TownProject.QUARRY_ROAD)
            .withPlayer { it.copy(clock = Clock.at(6, 0), stamina = 500, cash = 10_000) }
            .withPlayer { it.copy(mining = it.mining.copy(pass = true, atQuarry = true)) }

    @Test
    fun aNodeCountsEvenWhatOverflowedToQuarryStorage() {
        val noCarry = mining.copy(mining = mining.mining.copy(carryKg = 0, backpackKg = 0))
        val outcome = reduce(atQuarry(tunables = noCarry), Action.MineNode)
        val p = outcome.state.player
        val (id, entry) = p.book.entries.single()
        assertEquals(0L, p.inventory.count(id))
        assertEquals(p.mining.storage.getValue(id), entry.count)
        assertEquals(listOf(id), outcome.found.map { it.itemId })
        assertEquals(CollectionSet.MINED, outcome.found.single().set)
    }

    @Test
    fun aRockCounts() {
        val cave = atQuarry().withPlayer { it.copy(mining = it.mining.copy(floor = 1)) }
        val outcome = reduce(cave, Action.MineRock)
        assertNull(outcome.rejection)
        val (id, entry) = outcome.state.player.book.entries.single()
        assertTrue(id in listOf("stone", "coal", "copper_ore"))
        assertTrue(entry.count > 0)
    }

    private val kitchen = GameState.newFarmer(seed = 1).withPlayer {
        it.copy(
            clock = Clock.at(12, 0),
            stamina = 80,
            inventory = Inventory.of(RICE to 1L, EGG to 4L),
            skillMilliXp = mapOf(Skill.COOKING to 1_000_000L),
            furniture = it.furniture.copy(placed = it.furniture.placed + Placement(KITCHEN_COUNTER, 3, 4)),
        )
    }

    @Test
    fun cookingCountsThePortionsMadeAtTheBatchQuality() {
        val outcome = reduce(kitchen, Action.Cook(FRIED_EGG_RICE))
        assertNull(outcome.rejection)
        val entry = outcome.state.player.book.getValue(FRIED_EGG_RICE)
        assertEquals(3L, entry.count)
        assertEquals(NewFind(FRIED_EGG_RICE, CollectionSet.DISHES, entry.best), outcome.found.single())
    }

    // ---- what never counts

    @Test
    fun buyingWholesaleNeverCounts() {
        val market = farmer.withPlayer { it.copy(clock = Clock.at(6, 0), cash = 5_000) }
        val outcome = reduce(market, Action.BuyWholesale(TOMATO, 5))
        assertNull(outcome.rejection)
        assertEquals(5L, outcome.state.player.inventory.count(TOMATO))
        assertTrue(outcome.state.player.book.isEmpty())
        assertTrue(outcome.found.isEmpty())
    }

    @Test
    fun aBoardFillNeverCounts() {
        val vendor = GameState.newVendor(seed = 1).players.single().copy(id = "p2", name = "Vendor")
        val world = farmer.copy(
            players = listOf(farmer.player.copy(inventory = Inventory.of(TOMATO to 20L)), vendor),
        ).actFor("p1", Action.PostOrder(TOMATO, quantity = 20, price = 80, days = 1))
        val filled = world.actFor("p2", Action.FillOrder(1, 10))
        assertEquals(10L, filled.p("p2").inventory.count(TOMATO))
        assertTrue(filled.p("p2").book.isEmpty())
    }

    @Test
    fun aContractDeliveryNeverCounts() {
        val vendor = GameState.newVendor(seed = 1).players.single().copy(id = "p2", name = "Vendor")
        val seller = farmer.player.copy(inventory = Inventory().add(TOMATO, 40, GameDate(3)))
        val world = farmer.copy(players = listOf(seller, vendor))
        val price = world.wholesaleMidPrice("p2", TOMATO)
        val contract = Contract(1, "p2", OrderSide.BUY, TOMATO, 10, price, 7, 1, 2, signedBy = "p1", firstDay = 3)
        val tonight = world.copy(date = GameDate(3), contracts = listOf(contract), nextContractId = 2)
        val after = tonight.players.fold(tonight) { s, p -> s.actFor(p.id, Action.Sleep) }
        assertTrue(after.p("p2").inventory.count(TOMATO) > 0, "the contract delivered")
        assertTrue(after.p("p2").book.isEmpty())
    }

    @Test
    fun aGiftNeverAddsToTheBook() {
        val gifted = farmer.withPlayer { it.copy(inventory = Inventory.of(TOMATO to 2L)) }
            .act(Action.GiveGift("rudy", TOMATO))
        assertTrue(gifted.player.book.isEmpty())
    }

    @Test
    fun aPetsFindNeverCounts() {
        val calm = farmer.copy(
            forecast = emptyList(),
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
            ),
        )
        fun owner(seed: Int) = calm.copy(worldSeed = seed).withPlayer {
            it.withNewPet(PetKind.DOG, "Bantay", 1)
                .copy(clock = Clock.at(9, 0), inventory = Inventory().add(ItemIds.PET_TREAT, 3, GameDate(1)))
        }
        val seed = (1..500).first { owner(it).copy(date = GameDate(2)).petFind("p1", PetKind.DOG) != null }
        val morning = owner(seed).act(Action.CarePet(ItemIds.PET_TREAT)).act(Action.Sleep)
        val find = assertNotNull(morning.player.morning?.petFind)
        assertEquals(1L, morning.player.inventory.count(find))
        assertTrue(morning.player.book.isEmpty())
    }

    @Test
    fun theJewelerNeverCounts() {
        val fiesta = farmer.copy(
            date = GameDate(22),
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap()),
        ).withPlayer { it.copy(clock = Clock.at(12, 0), cash = 20_000, stamina = 80) }
        val bought = fiesta.act(Action.BuyFromJeweler(ItemIds.RUBY, 2))
        assertEquals(2L, bought.player.inventory.count(ItemIds.RUBY))
        assertTrue(bought.player.book.isEmpty())
    }

    // ---- completing a set

    @Test
    fun aSetCompletesOnceAndOnlyTheFirstFindOfAnEntryIsNew() {
        val almost = farmer.withReady(PUMPKIN).withPlayer {
            it.copy(book = bookOf(CollectionSet.CROPS, without = PUMPKIN))
        }
        val first = reduce(almost, Action.Harvest(0))
        assertEquals(
            listOf(NewFind(PUMPKIN, CollectionSet.CROPS, first.state.player.book.getValue(PUMPKIN).best)),
            first.found,
        )
        assertEquals(listOf(CollectionSet.CROPS), first.setsCompleted)
        assertEquals(almost.date.day, first.state.player.setsComplete[CollectionSet.CROPS])
        val second = reduce(first.state, Action.Harvest(1))
        assertNull(second.rejection)
        assertEquals(emptyList(), second.found)
        assertEquals(emptyList(), second.setsCompleted)
        assertEquals(20L, second.state.player.book.getValue(PUMPKIN).count)
        assertEquals(CollectionProgress(7, 7, 0), collectionProgress(second.state.player, CollectionSet.CROPS))
    }

    // ---- the bonuses

    @Test
    fun seedsCostFivePercentLessOnlyWithTheCropsSetComplete() {
        val plain = farmer
        val done = farmer.withPlayer { it.complete(CollectionSet.CROPS) }
        val price = plain.seedPrice(TOMATO)
        assertEquals(price, plain.seedPrice(plain.player, TOMATO))
        val discounted = (price * 95 + 50) / 100
        assertEquals(discounted, done.seedPrice(done.player, TOMATO))
        assertTrue(discounted < price)
        val planted = done.act(Action.Plant(0, TOMATO))
        assertEquals(done.player.cash - discounted, planted.player.cash)
        assertEquals(plain.player.cash - price, plain.act(Action.Plant(0, TOMATO)).player.cash)
        // Another set's completion changes nothing.
        assertEquals(
            price,
            farmer.withPlayer {
                it.complete(CollectionSet.FISH)
            }.let { it.seedPrice(it.player, TOMATO) },
        )
    }

    @Test
    fun rareRowsWeighFivePercentMoreOnlyWithTheFishSetComplete() {
        fun groupers(done: Boolean): Int {
            val base = fisher(1, level = 9)
            val s = if (done) base.withPlayer { it.complete(CollectionSet.FISH) } else base
            return (1..20_000).count {
                s.pickCatch(s.player, FishingSpot.DEEP_SEA, SeededRandom(it)).itemId ==
                    GIANT_GROUPER
            }
        }
        val without = groupers(false) // the fisher's perk: 6 of 105 at the deep sea
        val with = groupers(true) // 11 of 110
        assertEquals(20_000 * 6 / 105.0, without.toDouble(), 150.0)
        assertEquals(20_000 * 11 / 110.0, with.toDouble(), 150.0)
        assertTrue(with > without + 500)
    }

    @Test
    fun minedFindsAreAQuarterTenthMoreRoundedDownOnlyWithTheMinedSetComplete() {
        fun kg(done: Boolean, seed: Int): Long {
            val s = atQuarry(seed, Balance.DEFAULT).let {
                if (done) it.withPlayer { p -> p.complete(CollectionSet.MINED) } else it
            }
            val p = s.act(Action.MineNode).player
            return p.book.values.single().count
        }
        (1..12).forEach { seed ->
            val base = kg(false, seed)
            assertEquals(base * 110 / 100, kg(true, seed), "seed $seed")
        }
        assertTrue((1..12).any { kg(true, it) != kg(false, it) })
    }

    @Test
    fun dishesRestoreTenPercentMoreOnlyWithTheDishesSetCompleteAfterTheGoldRule() {
        val hungry = farmer.withPlayer {
            it.copy(clock = Clock.at(12, 0), stamina = 10, inventory = Inventory.of(VEGETABLE_STEW to 5L))
        }
        assertEquals(35, hungry.act(Action.Eat(VEGETABLE_STEW)).player.stamina) // +25
        val done = hungry.withPlayer { it.complete(CollectionSet.DISHES) }
        assertEquals(37, done.act(Action.Eat(VEGETABLE_STEW)).player.stamina) // 25 * 110 / 100 = 27
        // Gold first (25 * 120 / 100 = 30), then the set (33).
        val gold = done.withPlayer { it.copy(inventory = Inventory().add(VEGETABLE_STEW, 2, done.date, Quality.GOLD)) }
        assertEquals(43, gold.act(Action.Eat(VEGETABLE_STEW)).player.stamina)
        // The meal cap comes after: a fourth meal is 25% of the raised value, rounded down (27 / 4 = 6).
        val fourth = done.withPlayer { it.copy(mealsToday = 3) }
        assertEquals(16, fourth.act(Action.Eat(VEGETABLE_STEW)).player.stamina)
        // A plain ingredient is no dish.
        assertEquals(Balance.DEFAULT.foodStamina(VEGETABLE_STEW), 25)
    }

    // ---- the save

    @Test
    fun aVersion46SaveLoadsWithAnEmptyBookAndTheDefaults() {
        assertEquals(65, SaveCodec.CURRENT_VERSION)
        val state = GameState.newFarmer(seed = 3)
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val stateJson = root.getValue("state").jsonObject
        val players = JsonArray(
            stateJson.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "book" - "setsComplete") },
        )
        val tunables = JsonObject(stateJson.getValue("tunables").jsonObject - "collection")
        val old = JsonObject(
            root + ("version" to JsonPrimitive(46)) +
                ("state" to JsonObject(stateJson + ("players" to players) + ("tunables" to tunables))),
        )
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(46, result.fromVersion)
        assertTrue(result.state.players.all { it.book.isEmpty() && it.setsComplete.isEmpty() })
        assertEquals(CollectionTunables(), result.state.tunables.collection)
        assertEquals(state, result.state)
        // A book with a set complete survives a round trip.
        val found = state.withPlayer {
            it.copy(book = bookOf(CollectionSet.FISH)).complete(CollectionSet.FISH)
        }
        assertEquals(DecodeResult.Ok(found, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(found)))
    }
}
