package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.CHEST
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CTL-888 (D-805; DECISIONS 2026-12-08): the chest holds things. One store for the house, 24 slots a placed chest (a
 * slot is one item at one quality), goods age and spoil there as in the bag.
 */
class StorageTest {
    private val t = Balance.DEFAULT
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refusal(action: Action): Rejection? = reduce(this, action).rejection

    private val home = GameState.newFarmer(seed = 1)

    /** [home] with [items] in the bag (normal quality, today) and nothing in storage. */
    private fun holding(vararg items: Pair<String, Long>) =
        home.withPlayer { it.copy(inventory = Inventory.of(*items)) }

    /** [inventory] with one slot each of the first [n] catalog items that can be stored. */
    private fun manySlots(n: Int): Inventory = Catalog.all.map { it.id }
        .filterNot { cantStore(it) || it == ItemIds.TOMATO || it == ItemIds.EGG }.take(n)
        .fold(Inventory()) { inventory, id -> inventory.add(id, 1, GameDate.FIRST) }

    @Test
    fun theNumbersAreTheTickets() {
        assertEquals(24, t.storage.slotsPerChest)
        assertEquals(1, home.player.chestsPlaced())
        assertEquals(24, home.player.storageSlots(t))
        assertEquals(Inventory(), home.player.storage)
    }

    @Test
    fun storeAndTakeMoveUnitsOldestFirstKeepingTheirDaysAndCostNothing() {
        val start = home.withPlayer {
            it.copy(
                inventory = Inventory()
                    .add(ItemIds.TOMATO, 3, GameDate(1))
                    .add(ItemIds.TOMATO, 5, GameDate(2))
                    .add(ItemIds.TOMATO, 2, GameDate(2), Quality.GOLD),
            )
        }.copy(date = GameDate(2))
        val stored = start.act(Action.StoreItems(ItemIds.TOMATO, Quality.NORMAL, 4))
        assertEquals(
            listOf(Batch(3, GameDate(1)), Batch(1, GameDate(2))),
            stored.player.storage.batches[ItemIds.TOMATO],
        )
        assertEquals(
            listOf(Batch(4, GameDate(2)), Batch(2, GameDate(2), Quality.GOLD)),
            stored.player.inventory.batches[ItemIds.TOMATO],
        )
        // No clock or stamina.
        assertEquals(start.player.clock, stored.player.clock)
        assertEquals(start.player.stamina, stored.player.stamina)

        val taken = stored.act(Action.TakeItems(ItemIds.TOMATO, Quality.NORMAL, 3))
        assertEquals(listOf(Batch(1, GameDate(2))), taken.player.storage.batches[ItemIds.TOMATO])
        assertEquals(9, taken.player.inventory.count(ItemIds.TOMATO))
        assertEquals(
            listOf(Batch(3, GameDate(1)), Batch(4, GameDate(2)), Batch(2, GameDate(2), Quality.GOLD)),
            taken.player.inventory.batches[ItemIds.TOMATO],
        )
        val back = taken.act(Action.TakeItems(ItemIds.TOMATO, Quality.NORMAL, 1))
        assertEquals(Inventory(), back.player.storage)
        assertEquals(start.player.inventory, back.player.inventory)
    }

    @Test
    fun aSlotIsOneItemAtOneQualityAndAddingToOneAlwaysFits() {
        val full = home.withPlayer {
            it.copy(
                storage = manySlots(23).add(ItemIds.EGG, 1, GameDate.FIRST, Quality.SILVER),
                inventory = Inventory()
                    .add(ItemIds.EGG, 5, GameDate.FIRST, Quality.SILVER)
                    .add(ItemIds.EGG, 5, GameDate.FIRST, Quality.GOLD),
            )
        }
        assertEquals(24, full.player.storageSlotsUsed())
        // A new quality of an item already stored is a new slot.
        assertEquals(Rejection.StorageFull(24), full.refusal(Action.StoreItems(ItemIds.EGG, Quality.GOLD, 1)))
        // More of a slot in use fits.
        val more = full.act(Action.StoreItems(ItemIds.EGG, Quality.SILVER, 5))
        assertEquals(6, more.player.storage.countOf(ItemIds.EGG, Quality.SILVER))
        assertEquals(24, more.player.storageSlotsUsed())
    }

    @Test
    fun aSecondPlacedChestAddsItsSlotsAndOneInTheBoxDoesNot() {
        val full = home.withPlayer {
            it.copy(storage = manySlots(24), inventory = Inventory.of(ItemIds.TOMATO to 1))
        }
        val tomato = Action.StoreItems(ItemIds.TOMATO, Quality.NORMAL, 1)
        assertEquals(0, full.player.storage.count(ItemIds.TOMATO))
        assertEquals(Rejection.StorageFull(24), full.refusal(tomato))
        val boxed = full.withPlayer { it.copy(furniture = it.furniture.copy(box = mapOf(CHEST to 1))) }
        assertEquals(24, boxed.player.storageSlots(t))
        assertEquals(Rejection.StorageFull(24), boxed.refusal(tomato))
        val placed = boxed.act(Action.PlaceFurniture(CHEST, 1, 4))
        assertEquals(2, placed.player.chestsPlaced())
        assertEquals(48, placed.player.storageSlots(t))
        assertEquals(25, placed.act(tomato).player.storageSlotsUsed())
    }

    @Test
    fun aChestCantGoInTheBoxWhileTheOthersCantHoldWhatStorageKeeps() {
        val twoChests = home.withPlayer {
            it.copy(furniture = it.furniture.copy(placed = it.furniture.placed + Placement(CHEST, 1, 4)))
        }
        // 25 slots need both chests.
        val busy = twoChests.withPlayer { it.copy(storage = manySlots(25)) }
        assertEquals(Rejection.StorageInUse, busy.refusal(Action.StoreFurniture(2)))
        assertEquals(Rejection.StorageInUse, busy.refusal(Action.StoreFurniture(1)))
        // 24 fit in one: either chest may go.
        val fits = twoChests.withPlayer { it.copy(storage = manySlots(24)) }
        val stored = fits.act(Action.StoreFurniture(2))
        assertEquals(1, stored.player.chestsPlaced())
        assertEquals(mapOf(CHEST to 1), stored.player.furniture.box)
        // The starter chest still can't be stored as today (the last one).
        assertEquals(Rejection.NeedYourChest, stored.refusal(Action.StoreFurniture(1)))
    }

    @Test
    fun everyRefusal() {
        val start = holding(ItemIds.TOMATO to 2, ItemIds.BAIT to 3)
        assertEquals(
            Rejection.InvalidQuantity(0),
            start.refusal(Action.StoreItems(ItemIds.TOMATO, Quality.NORMAL, 0)),
        )
        assertEquals(
            Rejection.InvalidQuantity(-1),
            start.refusal(Action.TakeItems(ItemIds.TOMATO, Quality.NORMAL, -1)),
        )
        assertEquals(
            Rejection.CantStore(ItemIds.BAIT),
            start.refusal(Action.StoreItems(ItemIds.BAIT, Quality.NORMAL, 1)),
        )
        assertEquals(
            Rejection.NotInBag(ItemIds.TOMATO, Quality.NORMAL),
            start.refusal(Action.StoreItems(ItemIds.TOMATO, Quality.NORMAL, 3)),
        )
        assertEquals(
            Rejection.NotInBag(ItemIds.TOMATO, Quality.GOLD),
            start.refusal(Action.StoreItems(ItemIds.TOMATO, Quality.GOLD, 1)),
        )
        val stored = start.act(Action.StoreItems(ItemIds.TOMATO, Quality.NORMAL, 2))
        assertEquals(
            Rejection.NotInStorage(ItemIds.TOMATO, Quality.NORMAL),
            stored.refusal(Action.TakeItems(ItemIds.TOMATO, Quality.NORMAL, 3)),
        )
        assertEquals(
            Rejection.NotInStorage(ItemIds.EGG, Quality.NORMAL),
            stored.refusal(Action.TakeItems(ItemIds.EGG, Quality.NORMAL, 1)),
        )
        // No chest placed (a test-made house: the game never stores the last one).
        val noChest = stored.withPlayer { p ->
            p.copy(furniture = p.furniture.copy(placed = p.furniture.placed.filter { it.kind != CHEST }))
        }
        // Tools are refused first; a storable good meets NoChest.
        assertEquals(
            Rejection.CantStore(ItemIds.BAIT),
            noChest.refusal(Action.StoreItems(ItemIds.BAIT, Quality.NORMAL, 1)),
        )
        assertEquals(Rejection.NoChest, noChest.refusal(Action.StoreItems(ItemIds.TOMATO, Quality.NORMAL, 1)))
        assertEquals(Rejection.NoChest, noChest.refusal(Action.TakeItems(ItemIds.TOMATO, Quality.NORMAL, 1)))
    }

    @Test
    fun storedGoodsAgeAndSpoilAsInTheBag() {
        // Tomatoes keep 3 days: from day 1, they spoil on day 3's night, in the chest as in the bag.
        val start = home.withPlayer {
            it.copy(
                inventory = Inventory.of(ItemIds.TOMATO to 4),
                storage = Inventory.of(ItemIds.TOMATO to 6, ItemIds.RICE to 2),
            )
        }
        val day2 = nightOf(start)
        assertEquals(6, day2.player.storage.count(ItemIds.TOMATO))
        val day3 = nightOf(day2)
        assertEquals(6, day3.player.storage.count(ItemIds.TOMATO))
        val day4 = nightOf(day3)
        assertEquals(0, day4.player.storage.count(ItemIds.TOMATO))
        assertEquals(0, day4.player.inventory.count(ItemIds.TOMATO))
        assertEquals(2, day4.player.storage.count(ItemIds.RICE))
    }

    @Test
    fun aNightSpoilingStoredGoodsCountsThemWithTheBags() {
        val start = home.withPlayer {
            it.copy(
                inventory = Inventory.of(ItemIds.TOMATO to 4, on = GameDate(1)),
                storage = Inventory.of(ItemIds.TOMATO to 6, on = GameDate(1)),
            )
        }.copy(date = GameDate(3))
        val night = checkNotNull(nightOf(start).lastNight).players.single()
        assertEquals(10, night.spoiled[ItemIds.TOMATO])
    }

    @Test
    fun netWorthCountsStoredGoodsLikeTheBags() {
        val inBag = holding(ItemIds.TOMATO to 10)
        val inChest = inBag.act(Action.StoreItems(ItemIds.TOMATO, Quality.NORMAL, 6))
        assertEquals(inBag.netWorth("p1"), inChest.netWorth("p1"))
        assertTrue(inBag.netWorth("p1") > home.netWorth("p1"))
    }

    @Test
    fun storageRoundTripsAndAnOlderSaveStartsEmpty() {
        val state = holding(ItemIds.TOMATO to 5).act(Action.StoreItems(ItemIds.TOMATO, Quality.NORMAL, 3))
        assertEquals(28, SaveCodec.CURRENT_VERSION)
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
        val custom = home.copy(tunables = t.copy(storage = StorageTunables(slotsPerChest = 10)))
        assertEquals(DecodeResult.Ok(custom, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(custom)))

        val old = SaveCodec.encode(home)
            .replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":26")
            .replace(",\"storage\":{\"batches\":{}}", "")
            .replace(",\"storage\":{\"slotsPerChest\":24}", "")
        assertTrue("\"storage\":{\"batches\"" !in old && "slotsPerChest" !in old, old)
        val decoded = SaveCodec.decode(old)
        assertEquals(DecodeResult.Ok(home, 26), decoded)
    }

    /** [state] after its player sleeps and the night runs (the next morning). */
    private fun nightOf(state: GameState): GameState = state.act(Action.Sleep)
}
