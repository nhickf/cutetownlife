package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.placementRefusal
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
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

/** CTL-855 (D-805): the Hardware Store's Furniture tab and your house drawn from the player's placements. */
@OptIn(ExperimentalCoroutinesApi::class)
class FurnitureViewModelTest {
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

    private fun human(change: (Player) -> Player) =
        game.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }

    /** Opens the Hardware Store's Furniture tab at 08:00. */
    private suspend fun WorldViewModel.furnitureTab(): List<StoreRow> {
        game.act(Action.Wait(3 * 60 - player.clock.minutes))
        onAction(WorldAction.Moved(STORE_DOOR))
        onAction(WorldAction.Use)
        onAction(WorldAction.Shop)
        onAction(WorldAction.ChooseStoreTab(StoreTab.Furniture))
        return assertNotNull(ui.store).rows
    }

    /** Places [layout] as the human's furniture in house-1, each checked against the engine's rules first. */
    private fun furnish(vararg layout: Placement) {
        val pieces = layout.toList()
        pieces.forEachIndexed { i, piece ->
            assertNull(placementRefusal(player.furniture.room, pieces, piece, moving = i), "$piece breaks a rule")
        }
        human { it.copy(furniture = it.furniture.copy(placed = pieces)) }
    }

    @Test
    fun theFurnitureTabComesAfterHouse() {
        assertEquals(
            listOf("Tools", "Stall", "House", "Furniture", "Vehicles", "Sell"),
            StoreTab.entries.map { it.label },
        )
    }

    @Test
    fun theTabListsEveryKindForSaleCheapestFirstWithWhatYouOwn() = runTest {
        human { it.copy(cash = 5_000) }
        val rows = world().furnitureTab()

        assertEquals(
            listOf(
                FurnitureKind.CHAIR,
                FurnitureKind.SMALL_PLANT,
                FurnitureKind.PET_BED, // CTL-907: ₱300, after the small plant (same price, kind order)
                FurnitureKind.PLANT,
                FurnitureKind.TABLE,
                FurnitureKind.CHEST,
                FurnitureKind.CHILD_BED, // CTL-915: ₱1,200
                FurnitureKind.WARDROBE,
                FurnitureKind.KITCHEN_COUNTER,
                FurnitureKind.WORKBENCH, // CTL-1017: ₱2,500
            ).map { StoreItem.Furniture(it) },
            rows.map { it.item },
            "the bed isn't for sale",
        )
        val chair = rows.first()
        assertEquals("Chair", chair.name)
        assertEquals("1 × 1 · Owned 0", chair.line)
        assertEquals(pesos(300), chair.price)
        assertEquals("Buy · ${pesos(300)}", chair.action)
        assertEquals("interior/chair-wood", chair.sprite)
        assertTrue(chair.enabled)
        assertNull(chair.note)

        val chest = rows.single { it.item == StoreItem.Furniture(FurnitureKind.CHEST) }
        assertEquals("Storage chest", chest.name)
        assertEquals("2 × 1 · Owned 1", chest.line, "the starter chest counts")
        assertNull(chest.note, "it stands in the house, not in the box")
        val counter = rows.single { it.item == StoreItem.Furniture(FurnitureKind.KITCHEN_COUNTER) }
        assertEquals("4 × 1 · Owned 0", counter.line)
        assertEquals(pesos(2_000), counter.price)
        // CTL-1017: the workbench is the dearest piece.
        assertEquals("2 × 1 · Owned 0", rows.last().line)
        assertEquals(pesos(2_500), rows.last().price)
    }

    @Test
    fun aBoughtPieceGoesToTheBoxAndTheRowSaysSo() = runTest {
        human { it.copy(cash = 5_000) }
        val world = world()
        world.furnitureTab()

        world.onAction(WorldAction.BuyAtStore(StoreItem.Furniture(FurnitureKind.TABLE)))

        assertEquals(1, player.furniture.box[FurnitureKind.TABLE])
        assertEquals(5_000 - 800L, player.cash)
        assertEquals("Table: ${pesos(800)}. It's in your furniture box.", world.ui.toast?.message)
        val table = assertNotNull(world.ui.store).rows.single { it.item == StoreItem.Furniture(FurnitureKind.TABLE) }
        assertEquals("2 × 1 · Owned 1", table.line)
        assertEquals(FURNITURE_IN_BOX, table.note)

        world.onAction(WorldAction.BuyAtStore(StoreItem.Furniture(FurnitureKind.TABLE)))
        val two = assertNotNull(world.ui.store).rows.single { it.item == StoreItem.Furniture(FurnitureKind.TABLE) }
        assertEquals("2 × 1 · Owned 2", two.line)
        assertEquals("$FURNITURE_IN_BOX: 2", two.note)
    }

    @Test
    fun shortOfCashTheRowSaysHowMuchMoreAndTheEngineRefuses() = runTest {
        human { it.copy(cash = 100) }
        val world = world()
        val chair = world.furnitureTab().first()

        assertEquals("Need ${pesos(200)} more", chair.action)
        assertFalse(chair.enabled)

        world.onAction(WorldAction.BuyAtStore(StoreItem.Furniture(FurnitureKind.CHAIR)))

        assertEquals("That costs ${pesos(300)}; you have ${pesos(100)}.", world.ui.toast?.message)
        assertTrue(player.furniture.box.isEmpty())
        assertEquals(100, player.cash)
    }

    @Test
    fun theStarterBedAndChestStandWhereTheEnginePutsThem() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        val house = assertNotNull(world.ui.map)
        assertEquals("house-1", house.id)

        assertEquals(
            listOf(
                "interior/bed-metal" to PixelRect(80, 32, 32, 32),
                "interior/chest-wood" to PixelRect(32, 32, 32, 16),
            ),
            house.sprites.map { it.sprite to it.rect },
            "the map's movable objects give way to the placements",
        )
        assertEquals(listOf("sleep", "storage"), house.interactables.map { it.kind })
        assertEquals(PixelPoint(72, 56), house.spawns["wake"], "beside the bed")
    }

    @Test
    fun theBedIsFoundWhereItWasPlaced() = runTest {
        furnish(Placement(FurnitureKind.BED, 2, 3), Placement(FurnitureKind.CHEST, 4, 2, flipped = true))
        val world = world()
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        val house = assertNotNull(world.ui.map)

        val bed = house.interactables.single { it.kind == "sleep" }
        assertEquals(PixelRect(32, 48, 32, 32), bed.rect)
        assertTrue(house.sprites.single { it.sprite == "interior/chest-wood" }.flipped)
        assertEquals(PixelPoint(24, 72), house.spawns["wake"], "the first free tile beside the moved bed")

        // Beside the bed's new spot, the context button sleeps (after 18:00 the door would too, so it's morning).
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        assertEquals(Verb.Sleep, world.ui.inReach?.verb)
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.ConfirmLateSleep(sleep = true)) // before 18:00 the bed asks first (CTL-876)
        assertNotNull(world.ui.night, "the night ran")

        // Where the map's bed stood, nothing sleeps now.
        val inside = assertNotNull(world.ui.map)
        assertTrue(CollisionGrid.of(inside).isWalkable(Tile(6, 3)), "the map's old bed spot is free floor")
    }

    @Test
    fun aPlacedTableBlocksWalking() = runTest {
        val starter = player.furniture.placed
        furnish(*(starter + Placement(FurnitureKind.TABLE, 3, 4)).toTypedArray())
        val world = world()
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        val house = assertNotNull(world.ui.map)
        val grid = CollisionGrid.of(house)

        assertEquals("interior/table-wood", house.sprites.last().sprite)
        assertFalse(grid.isWalkable(Tile(3, 4)))
        assertFalse(grid.isWalkable(Tile(4, 4)))
        assertTrue(grid.isWalkable(Tile(2, 4)))
        val path = assertNotNull(findPath(grid, Tile(3, 5), Tile(3, 3)), "around the table")
        assertTrue(path.none { it == Tile(3, 4) || it == Tile(4, 4) })
    }

    private companion object {
        val STORE_DOOR = Tile(4, 0)
        val HOUSE_DOOR = Tile(6, 2)
    }
}
