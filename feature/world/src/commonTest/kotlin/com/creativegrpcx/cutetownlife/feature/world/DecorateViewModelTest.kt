package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Furnishings
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.placementRefusal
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

/** CTL-856 (D-805): Decorate mode: picking up, green and red from the engine's rule, placing, flipping, storing. */
@OptIn(ExperimentalCoroutinesApi::class)
class DecorateViewModelTest {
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
    private val WorldViewModel.decorate get() = assertNotNull(ui.decorate, "Decorate mode is open")
    private val WorldViewModel.held get() = assertNotNull(decorate.held, "a piece is in hand")
    private val player get() = game.game.value!!.player
    private val room get() = player.furniture.room

    private fun human(change: (Player) -> Player) =
        game.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }

    /** A table in the box, the player inside house-1 with Decorate open. */
    private fun TestScope.decorating(box: Map<FurnitureKind, Int> = mapOf(FurnitureKind.TABLE to 1)): WorldViewModel {
        human { it.copy(furniture = it.furniture.copy(box = box)) }
        val world = world()
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        assertEquals("house-1", world.ui.map?.id)
        world.onAction(WorldAction.OpenDecorate)
        return world
    }

    /** The engine's own answer for the piece in hand (out of the box), as the screen's green and red must read. */
    private fun WorldViewModel.engineSays(): Rejection? {
        val h = held
        assertTrue(h.fromBox)
        return placementRefusal(room, player.furniture.placed, Placement(h.kind, h.tile.x, h.tile.y, h.flipped))
    }

    @Test
    fun theButtonShowsOnlyInYourOwnHouseWithNothingOpen() = runTest {
        val world = world()
        assertEquals("village-v1", world.ui.map?.id)
        assertFalse(world.ui.canDecorate, "not in the village")
        world.onAction(WorldAction.OpenDecorate)
        assertNull(world.ui.decorate, "F does nothing outside")

        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        assertEquals("house-1", world.ui.map?.id)
        assertTrue(world.ui.canDecorate)

        world.onAction(WorldAction.OpenBag)
        assertFalse(world.ui.canDecorate, "hidden while a sheet is open")
        world.onAction(WorldAction.CloseSheet)
        assertTrue(world.ui.canDecorate)

        world.onAction(WorldAction.OpenDecorate)
        val decorate = world.decorate
        assertFalse(world.ui.canDecorate, "the button hides in Decorate mode")
        assertEquals(room.floor.map { Tile(it.x, it.y) }.toSet(), decorate.floor)
        assertNull(decorate.held)
    }

    @Test
    fun aPieceFromTheBoxIsGreenOrRedAsTheEngineSays() = runTest {
        val world = decorating()
        assertEquals(listOf(BoxPiece(FurnitureKind.TABLE, "Table", "interior/table-wood", 1)), world.decorate.box)

        world.onAction(WorldAction.TakeFromBox(FurnitureKind.TABLE))
        assertTrue(world.held.fromBox)
        assertTrue(world.held.fits, "it starts on a free spot")
        assertNull(world.engineSays())
        assertTrue(world.decorate.box.isEmpty(), "the one table is in hand")

        // The pointer on a tile anchors the footprint's bottom row there (left of the middle on an even width).
        world.onAction(WorldAction.HoverPiece(Tile(3, 5)))
        assertEquals(Tile(3, 5), world.held.tile)
        assertEquals(Rejection.KeepDoorPath, world.engineSays())
        assertEquals("Keep a path to the door.", world.held.refusal)
        assertFalse(world.held.fits)

        world.onAction(WorldAction.HoverPiece(Tile(5, 3)))
        assertEquals(Rejection.SpotTaken, world.engineSays())
        assertEquals("That spot is taken.", world.held.refusal)

        world.onAction(WorldAction.HoverPiece(Tile(0, 4)))
        assertEquals("Not on the wall.", world.held.refusal)

        // Two chairs beside the bed's left side: the table under it shuts the last way in.
        human {
            it.copy(
                furniture = it.furniture.copy(
                    placed = it.furniture.placed +
                        Placement(FurnitureKind.CHAIR, 4, 2) +
                        Placement(FurnitureKind.CHAIR, 4, 3),
                ),
            )
        }
        world.onAction(WorldAction.HoverPiece(Tile(5, 4)))
        assertEquals(Rejection.KeepBedPath, world.engineSays())
        assertEquals("Keep a path to your bed.", world.held.refusal)
        world.onAction(WorldAction.HoverPiece(Tile(1, 4)))
        assertNull(world.engineSays())
        assertTrue(world.held.fits)
    }

    @Test
    fun ctl871_aPieceThatCutsTheStoveOffIsRedAndATapSaysWhy() = runTest {
        // The kitchen counter along the back wall (1..4, 2), chairs under it on (1..3, 3), the chest moved to (5..6, 5):
        // a chair on (4, 3) would leave the counter no way in from the door.
        human {
            it.copy(
                furniture = it.furniture.copy(
                    placed = listOf(
                        Placement(FurnitureKind.BED, 5, 2),
                        Placement(FurnitureKind.CHEST, 5, 5),
                        Placement(FurnitureKind.KITCHEN_COUNTER, 1, 2),
                        Placement(FurnitureKind.CHAIR, 1, 3),
                        Placement(FurnitureKind.CHAIR, 2, 3),
                        Placement(FurnitureKind.CHAIR, 3, 3),
                    ),
                ),
            )
        }
        val world = decorating(box = mapOf(FurnitureKind.CHAIR to 1))
        world.onAction(WorldAction.TakeFromBox(FurnitureKind.CHAIR))
        world.onAction(WorldAction.HoverPiece(Tile(4, 3)))
        assertEquals(Rejection.KeepUsePath(FurnitureKind.KITCHEN_COUNTER), world.engineSays())
        assertEquals("Keep a path to your kitchen counter.", world.held.refusal)
        assertFalse(world.held.fits)

        world.onAction(WorldAction.DecorateTap(Tile(4, 3)))
        assertEquals("Keep a path to your kitchen counter.", world.ui.toast?.message)
        assertEquals(1, player.furniture.box[FurnitureKind.CHAIR], "nothing placed")
    }

    @Test
    fun placeSendsTheEngineAndARedTapToastsWhy() = runTest {
        val world = decorating()
        world.onAction(WorldAction.TakeFromBox(FurnitureKind.TABLE))

        // A tap on a red spot: the reason toasts, nothing is placed, the piece stays in hand.
        world.onAction(WorldAction.DecorateTap(Tile(3, 5)))
        assertEquals("Keep a path to the door.", world.ui.toast?.message)
        assertEquals(1, player.furniture.box[FurnitureKind.TABLE])
        assertNotNull(world.decorate.held)

        world.onAction(WorldAction.HoverPiece(Tile(2, 4)))
        assertTrue(world.held.fits)
        world.onAction(WorldAction.FlipPiece)
        assertTrue(world.held.flipped)
        world.onAction(WorldAction.PlacePiece)

        assertEquals(Placement(FurnitureKind.TABLE, 2, 4, flipped = true), player.furniture.placed.last())
        assertNull(player.furniture.box[FurnitureKind.TABLE])
        assertNull(world.decorate.held)
        assertTrue(world.decorate.map.sprites.any { it.sprite == "interior/table-wood" && it.flipped })
    }

    @Test
    fun aPlacedPieceIsPickedUpAndMoved() = runTest {
        val world = decorating()
        val chest = player.furniture.placed.indexOfFirst { it.kind == FurnitureKind.CHEST }
        val at = player.furniture.placed[chest]

        world.onAction(WorldAction.DecorateTap(Tile(at.tileX + 1, at.tileY)))
        assertEquals(FurnitureKind.CHEST, world.held.kind)
        assertFalse(world.held.fromBox)
        assertTrue(world.decorate.map.sprites.none { it.sprite == "interior/chest-wood" }, "lifted off the floor")

        world.onAction(WorldAction.HoverPiece(Tile(1, 5)))
        assertTrue(world.held.fits)
        world.onAction(WorldAction.PlacePiece)

        assertEquals(Placement(FurnitureKind.CHEST, 1, 5), player.furniture.placed[chest])
        assertNull(world.decorate.held)
    }

    @Test
    fun theBedAndTheLastChestCantBeStoredButAPieceFromTheBoxGoesBack() = runTest {
        val world = decorating()
        val bed = player.furniture.placed.single { it.kind == FurnitureKind.BED }

        world.onAction(WorldAction.DecorateTap(Tile(bed.tileX, bed.tileY + 1)))
        assertEquals(FurnitureKind.BED, world.held.kind)
        assertEquals("You need your bed", world.held.storeBlocked)
        world.onAction(WorldAction.StorePiece)
        assertEquals("You need your bed.", world.ui.toast?.message, "the engine refuses it too")
        assertTrue(player.furniture.placed.any { it.kind == FurnitureKind.BED })

        world.onAction(WorldAction.CloseDecorate)
        world.onAction(WorldAction.OpenDecorate)
        val chest = player.furniture.placed.single { it.kind == FurnitureKind.CHEST }
        world.onAction(WorldAction.DecorateTap(Tile(chest.tileX, chest.tileY)))
        assertEquals("Your things live here", world.held.storeBlocked)

        world.onAction(WorldAction.TakeFromBox(FurnitureKind.TABLE))
        assertNull(world.held.storeBlocked)
        world.onAction(WorldAction.StorePiece)
        assertNull(world.decorate.held)
        assertEquals(1, world.decorate.box.single().count, "back in the box, nothing sent")
        assertEquals(1, player.furniture.box[FurnitureKind.TABLE])
    }

    @Test
    fun aSecondChestIsStoredThroughTheEngine() = runTest {
        human {
            it.copy(furniture = it.furniture.copy(placed = it.furniture.placed + Placement(FurnitureKind.CHEST, 1, 5)))
        }
        val world = decorating(box = emptyMap())
        world.onAction(WorldAction.DecorateTap(Tile(1, 5)))
        assertNull(world.held.storeBlocked)

        world.onAction(WorldAction.StorePiece)

        assertEquals(1, player.furniture.box[FurnitureKind.CHEST])
        assertEquals(1, player.furniture.placed.count { it.kind == FurnitureKind.CHEST })
        assertEquals(listOf(FurnitureKind.CHEST), world.decorate.box.map { it.kind })
    }

    @Test
    fun doneWithAPieceInHandSendsNothingAndItStaysWhereItWas() = runTest {
        val world = decorating()
        val before: Furnishings = player.furniture
        val chest = before.placed.single { it.kind == FurnitureKind.CHEST }
        world.onAction(WorldAction.DecorateTap(Tile(chest.tileX, chest.tileY)))
        world.onAction(WorldAction.HoverPiece(Tile(2, 5)))

        world.onAction(WorldAction.CloseDecorate)

        assertNull(world.ui.decorate)
        assertEquals(before, player.furniture)
        assertTrue(world.ui.canDecorate)
        val house = assertNotNull(world.ui.map)
        assertEquals(
            rectOf(chest),
            house.sprites.single { it.sprite == "interior/chest-wood" }.rect,
            "the room is drawn as it stands",
        )

        // A piece out of the box that is still in hand goes back in the box.
        world.onAction(WorldAction.OpenDecorate)
        world.onAction(WorldAction.TakeFromBox(FurnitureKind.TABLE))
        world.onAction(WorldAction.CloseDecorate)
        assertEquals(1, player.furniture.box[FurnitureKind.TABLE])
    }

    @Test
    fun doneDrawsTheRoomAgainAndAPiecePutOnThePlayerSendsThemBesideTheBed() = runTest {
        val world = decorating()
        world.onAction(WorldAction.CloseDecorate)
        world.onAction(WorldAction.Moved(Tile(2, 4)))
        world.onAction(WorldAction.OpenDecorate)
        world.onAction(WorldAction.TakeFromBox(FurnitureKind.TABLE))
        world.onAction(WorldAction.HoverPiece(Tile(2, 4)))
        world.onAction(WorldAction.PlacePiece)
        assertEquals(Placement(FurnitureKind.TABLE, 2, 4), player.furniture.placed.last())

        world.onAction(WorldAction.CloseDecorate)

        val grid = CollisionGrid.of(assertNotNull(world.ui.map))
        assertFalse(grid.isWalkable(Tile(2, 4)), "the table blocks walking")
        assertFalse(grid.isWalkable(Tile(3, 4)))
        val tile = assertNotNull(world.ui.tile)
        assertTrue(grid.isWalkable(tile), "the player moved off the table to free floor")
        assertEquals(world.ui.map?.spawns?.get(WorldViewModel.WAKE_SPAWN)?.let { Tile(it.x / 16, it.y / 16) }, tile)
    }

    @Test
    fun backLeavesDecorateBeforeThePauseMenu() = runTest {
        val world = decorating()
        world.onAction(WorldAction.TakeFromBox(FurnitureKind.TABLE))

        world.onAction(WorldAction.Back)
        assertNull(world.ui.decorate)
        assertNull(world.ui.pause)
        assertEquals(1, player.furniture.box[FurnitureKind.TABLE])

        world.onAction(WorldAction.Back)
        assertNotNull(world.ui.pause)
    }

    @Test
    fun theMorningSaysWhenFurnitureWentBackInTheBox() = runTest {
        // Upgrade 1 built tonight: a chair where house-2's door needs its front tile can't come along.
        human {
            it.copy(
                houseUpgrade1 = true,
                furniture = Furnishings.starter(0).copy(
                    placed = Furnishings.starter(0).placed + Placement(FurnitureKind.CHAIR, 5, 6),
                ),
            )
        }
        val world = world()
        game.act(Action.Sleep)

        val morning = assertNotNull(world.ui.morning)
        assertEquals(FURNITURE_BOXED_LINE, morning.today.first())
        assertEquals(1, player.furniture.box[FurnitureKind.CHAIR])
        assertEquals("house-2", player.furniture.room.map)
    }

    @Test
    fun aQuietMorningHasNoFurnitureLine() = runTest {
        val world = world()
        game.act(Action.Sleep)

        assertFalse(FURNITURE_BOXED_LINE in assertNotNull(world.ui.morning).today)
    }

    private companion object {
        val HOUSE_DOOR = Tile(6, 2)

        fun rectOf(p: Placement) =
            com.creativegrpcx.cutetownlife.core.render.PixelRect(p.tileX * 16, p.tileY * 16, p.kind.width * 16, 16)
    }
}
