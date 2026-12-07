package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.countOf
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** CTL-888: the chest's context button and sheet: the grids, the stepper, Store and Take. */
@OptIn(ExperimentalCoroutinesApi::class)
class StorageViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    @BeforeTest
    fun openTheSlot() = runTest { game.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = game.game.value!!.player
    private val engine get() = game.game.value!!.state

    private fun human(change: (Player) -> Player) =
        game.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }

    private fun bag(change: (Inventory) -> Inventory) = human { it.copy(inventory = change(it.inventory)) }

    private fun Inventory.stock(vararg goods: Pair<String, Long>): Inventory =
        goods.fold(this) { bag, (id, n) -> bag.add(id, n, engine.date) }

    private fun WorldViewModel.openChest(): StorageSheet {
        onAction(WorldAction.Moved(HOUSE_DOOR))
        onAction(WorldAction.Moved(BESIDE_CHEST))
        assertEquals(Verb.Open, ui.inReach?.verb)
        onAction(WorldAction.Use)
        return assertNotNull(ui.storage)
    }

    private fun WorldViewModel.pick(itemId: String, fromChest: Boolean, quality: Quality = Quality.NORMAL) =
        onAction(WorldAction.SelectStorage(itemId, quality, fromChest))

    @Test
    fun openAtTheChestOpensTheSheetAndBackClosesIt() = runTest {
        val world = world()
        val sheet = world.openChest()
        assertEquals("0 of 24 slots", sheet.chestLine)
        assertTrue(world.ui.sheetOpen)
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.storage)
        assertFalse(world.ui.sheetOpen)
    }

    @Test
    fun theGridsHaveACellPerItemAndQuality() = runTest {
        bag { it.stock(ItemIds.RICE to 3, ItemIds.EGG to 4).add(ItemIds.EGG, 2, engine.date, Quality.GOLD) }
        human { it.copy(storage = Inventory().add(ItemIds.TOMATO, 5, engine.date)) }
        val sheet = world().openChest()

        assertEquals("1 of 24 slots", sheet.chestLine)
        assertEquals(listOf(ItemIds.TOMATO to 5L), sheet.chest.map { it.itemId to it.count })
        val eggs = sheet.bag.filter { it.itemId == ItemIds.EGG }
        assertEquals(listOf(Quality.NORMAL to 4L, Quality.GOLD to 2L), eggs.map { it.quality to it.count })
        assertNull(sheet.selected)
        assertFalse(sheet.canMove)
    }

    @Test
    fun aSecondChestDoublesTheSlots() = runTest {
        human {
            it.copy(furniture = it.furniture.copy(placed = it.furniture.placed + Placement(FurnitureKind.CHEST, 5, 5)))
        }
        assertEquals("0 of 48 slots", world().openChest().chestLine)
    }

    @Test
    fun toolsAreDimmedAndCantBeSelected() = runTest {
        bag { it.stock(ItemIds.BAIT to 3, ItemIds.RICE to 1) }
        val world = world()
        val sheet = world.openChest()
        assertFalse(sheet.bag.single { it.itemId == ItemIds.BAIT }.enabled)
        assertTrue(sheet.bag.single { it.itemId == ItemIds.RICE }.enabled)

        world.pick(ItemIds.BAIT, fromChest = false)
        assertNull(world.ui.storage?.selected)
        assertFalse(world.ui.storage!!.canMove)
    }

    @Test
    fun theStepperRunsToWhatTheCellHoldsAndAllSendsIt() = runTest {
        bag { it.stock(ItemIds.RICE to 7) }
        val world = world()
        world.openChest()
        world.pick(ItemIds.RICE, fromChest = false)
        var sheet = assertNotNull(world.ui.storage)
        assertEquals(1, sheet.amount)
        assertEquals(7, sheet.max)
        assertEquals("Store", sheet.button)

        world.onAction(WorldAction.SetStorageAmount(99))
        assertEquals(7, world.ui.storage!!.amount, "clamped to what the cell holds")
        world.onAction(WorldAction.SetStorageAmount(3))
        sheet = world.ui.storage!!
        assertEquals(3, sheet.amount)
    }

    @Test
    fun storeSendsTheAmountAndTheGridsUpdate() = runTest {
        bag { it.stock(ItemIds.RICE to 7) }
        val world = world()
        world.openChest()
        world.pick(ItemIds.RICE, fromChest = false)
        world.onAction(WorldAction.SetStorageAmount(3))
        world.onAction(WorldAction.MoveStorage)

        assertEquals(3L, player.storage.countOf(ItemIds.RICE, Quality.NORMAL))
        assertEquals(4L, player.inventory.countOf(ItemIds.RICE, Quality.NORMAL))
        val sheet = world.ui.storage!!
        assertEquals("1 of 24 slots", sheet.chestLine)
        assertEquals(3L, sheet.chest.single().count)
        assertEquals(4L, sheet.bag.single().count)
        assertNotNull(sheet.selected, "units are left, so the choice stays")

        world.onAction(WorldAction.SetStorageAmount(4))
        world.onAction(WorldAction.MoveStorage)
        assertNull(world.ui.storage!!.selected, "nothing left: the choice goes")
        assertTrue(world.ui.storage!!.bag.isEmpty())
    }

    @Test
    fun takeSendsTakeItems() = runTest {
        human { it.copy(storage = Inventory().add(ItemIds.TOMATO, 5, engine.date)) }
        val world = world()
        world.openChest()
        world.pick(ItemIds.TOMATO, fromChest = true)
        assertEquals("Take", world.ui.storage!!.button)
        world.onAction(WorldAction.SetStorageAmount(2))
        world.onAction(WorldAction.MoveStorage)

        assertEquals(3L, player.storage.countOf(ItemIds.TOMATO, Quality.NORMAL))
        assertEquals(2L, player.inventory.countOf(ItemIds.TOMATO, Quality.NORMAL))
        assertEquals(3L, world.ui.storage!!.chest.single().count)
    }

    @Test
    fun aFullChestDisablesStoreWithTheReasonAndSendsNothing() = runTest {
        val full = Catalog.all.filter { it.category != com.creativegrpcx.cutetownlife.core.model.ItemCategory.TOOL }
            .take(24).fold(Inventory()) { inv, item -> inv.add(item.id, 1, engine.date) }
        val spare = Catalog.all.filter {
            it.category != com.creativegrpcx.cutetownlife.core.model.ItemCategory.TOOL
        }[24]
        human { it.copy(storage = full, inventory = it.inventory.add(spare.id, 1, engine.date)) }
        val world = world()
        val sheet = world.openChest()
        assertEquals("24 of 24 slots", sheet.chestLine)

        world.pick(spare.id, fromChest = false)
        val chosen = world.ui.storage!!
        assertFalse(chosen.canMove)
        assertEquals("The chests are full: all 24 slots are in use.", chosen.why)

        world.onAction(WorldAction.MoveStorage) // a stale tap: the engine refuses and the toast says why
        assertEquals(0L, player.storage.countOf(spare.id, Quality.NORMAL))
        assertEquals("The chests are full: all 24 slots are in use.", world.ui.toast?.message)
    }

    @Test
    fun aBatchThatSpoilsTonightIsMarked() = runTest {
        val shelf = Catalog.item(ItemIds.TILAPIA).shelfDays!!
        game.update { it.copy(date = GameDate(10)) }
        val today = engine.date.day
        val acquired = today + 1 - shelf
        bag { it.add(ItemIds.TILAPIA, 2, GameDate(acquired)).add(ItemIds.RICE, 1, engine.date) }
        val sheet = world().openChest()
        assertTrue(sheet.bag.single { it.itemId == ItemIds.TILAPIA }.spoilsTonight)
        assertFalse(sheet.bag.single { it.itemId == ItemIds.RICE }.spoilsTonight)
    }

    private companion object {
        val HOUSE_DOOR = Tile(6, 2)
        val BESIDE_CHEST = Tile(2, 3)
    }
}
