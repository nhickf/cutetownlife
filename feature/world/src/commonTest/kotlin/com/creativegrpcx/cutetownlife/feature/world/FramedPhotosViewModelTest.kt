package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.FrameSize
import com.creativegrpcx.cutetownlife.core.sim.FramedPhoto
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakePhotoRepository
import com.creativegrpcx.cutetownlife.core.ui.WALLS_ONLY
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

/** CTL-955 (D-1204): framed photos at home: the box, the back wall's green spots, hanging, moving, storing. */
@OptIn(ExperimentalCoroutinesApi::class)
class FramedPhotosViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()
    private val files = FakePhotoRepository()

    @BeforeTest
    fun openTheSlot() = runTest { game.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps, photos = files)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val WorldViewModel.decorate get() = assertNotNull(ui.decorate, "Decorate mode is open")
    private val WorldViewModel.held get() = assertNotNull(decorate.held, "a frame is in hand")
    private val player get() = game.game.value!!.player
    private val small = FurnitureKind.PHOTO_FRAME_SMALL
    private val large = FurnitureKind.PHOTO_FRAME_LARGE

    private fun human(change: (Player) -> Player) =
        game.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }

    private fun frame(id: String, size: FrameSize, photo: String, at: Tile? = null) =
        FramedPhoto(id, size, photo, at?.let { Placement(size.kind, it.x, it.y) })

    private fun placementOf(id: String) = player.furniture.framed.first { it.frameId == id }.placement

    /** [frames] arrived, the player inside house-1 (wall tiles x 1, 2, 4, 5, 6 on row 1) with Decorate open. */
    private fun TestScope.decorating(vararg frames: FramedPhoto): WorldViewModel {
        human { it.copy(furniture = it.furniture.copy(framed = frames.toList())) }
        val world = world()
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        assertEquals("house-1", world.ui.map?.id)
        world.onAction(WorldAction.OpenDecorate)
        return world
    }

    @Test
    fun theBoxListsEachArrivedFrameWithItsPhotoApartFromTheKinds() = runTest {
        files.files[1 to "photo-1"] = byteArrayOf(1, 2, 3)
        val world = decorating(
            frame("frame-1", FrameSize.SMALL, "photo-1"),
            frame("frame-2", FrameSize.LARGE, "photo-2"),
            frame("frame-3", FrameSize.SMALL, "photo-3", at = Tile(1, 1)),
        )

        assertEquals(
            listOf(
                BoxFrame("frame-1", "photo-1", FrameSize.SMALL, "Small photo frame"),
                BoxFrame("frame-2", "photo-2", FrameSize.LARGE, "Large photo frame"),
            ),
            world.decorate.frameBox,
        )
        assertTrue(world.decorate.box.isEmpty(), "frames are not in the kind counts")
        assertEquals(listOf("frame-3"), world.decorate.frames.map { it.frameId })
        // The files of the framed photos are read when Decorate opens (a missing one is kept as missing).
        assertNotNull(world.ui.photoFiles["photo-1"])
        assertTrue(world.ui.photoFiles.has("photo-2"))
        assertNull(world.ui.photoFiles["photo-2"])
    }

    @Test
    fun aFrameInHandIsGreenOnlyOnTheBackWall() = runTest {
        val world = decorating(
            frame("frame-1", FrameSize.SMALL, "photo-1"),
            frame("frame-2", FrameSize.LARGE, "photo-2"),
        )

        world.onAction(WorldAction.TakeFrame("frame-1"))
        assertEquals("frame-1", world.held.frameId)
        assertEquals("photo-1", world.held.photoId)
        assertTrue(world.held.fromBox)
        assertTrue(world.held.fits, "it starts on the wall")
        assertEquals(1, world.held.tile.y)
        assertEquals(setOf(1, 2, 4, 5, 6), world.decorate.wall.map { it.x }.toSet(), "the door's column stays bare")
        assertTrue(world.decorate.wall.all { it.y == 1 })
        assertEquals(
            listOf("frame-2"),
            world.decorate.frameBox.map { it.frameId },
            "the one in hand has left the box; the other stays",
        )

        world.onAction(WorldAction.HoverPiece(Tile(4, 1)))
        assertTrue(world.held.fits)
        world.onAction(WorldAction.HoverPiece(Tile(3, 1)))
        assertEquals(WALLS_ONLY, world.held.refusal, "the door's column is not wall")
        world.onAction(WorldAction.HoverPiece(Tile(3, 4)))
        assertEquals(WALLS_ONLY, world.held.refusal, "the floor is red")
        assertFalse(world.held.fits)

        // The large frame needs two wall tiles side by side.
        world.onAction(WorldAction.StorePiece)
        world.onAction(WorldAction.TakeFrame("frame-2"))
        world.onAction(WorldAction.HoverPiece(Tile(1, 1)))
        assertTrue(world.held.fits)
        assertEquals(2, world.held.footprint.size)
        world.onAction(WorldAction.HoverPiece(Tile(2, 1)))
        assertEquals(WALLS_ONLY, world.held.refusal, "it would cover the door's column")
    }

    @Test
    fun aFrameOnAnotherFrameIsRed() = runTest {
        val world = decorating(
            frame("frame-1", FrameSize.SMALL, "photo-1"),
            frame("frame-3", FrameSize.SMALL, "photo-3", at = Tile(1, 1)),
        )
        world.onAction(WorldAction.TakeFrame("frame-1"))
        world.onAction(WorldAction.HoverPiece(Tile(1, 1)))
        assertEquals(Rejection.SpotTaken.message(), world.held.refusal)
        assertFalse(world.held.fits)
    }

    @Test
    fun placingHangsTheFrameAndItShowsInHomeFrames() = runTest {
        val world = decorating(frame("frame-1", FrameSize.SMALL, "photo-1"))
        assertTrue(world.ui.homeFrames.isEmpty())

        world.onAction(WorldAction.TakeFrame("frame-1"))
        world.onAction(WorldAction.HoverPiece(Tile(4, 1)))
        world.onAction(WorldAction.PlacePiece)

        assertEquals(Placement(small, 4, 1), placementOf("frame-1"))
        assertNull(world.decorate.held)
        assertEquals(listOf(HomeFrameUi("frame-1", "photo-1", FrameSize.SMALL, 4, 1)), world.ui.homeFrames)
        assertEquals(listOf("frame-1"), world.decorate.frames.map { it.frameId })
        assertTrue(world.decorate.frameBox.isEmpty())
    }

    @Test
    fun aRedSpotToastsTheWallRuleAndSendsNothing() = runTest {
        val world = decorating(frame("frame-1", FrameSize.SMALL, "photo-1"))
        world.onAction(WorldAction.TakeFrame("frame-1"))
        world.onAction(WorldAction.HoverPiece(Tile(3, 4)))
        world.onAction(WorldAction.PlacePiece)

        assertEquals(WALLS_ONLY, world.ui.toast?.message)
        assertNull(placementOf("frame-1"))
        assertEquals(WALLS_ONLY, world.held.refusal, "still in hand")
    }

    @Test
    fun aHungFrameIsPickedUpMovedAndStored() = runTest {
        val world = decorating(frame("frame-3", FrameSize.SMALL, "photo-3", at = Tile(1, 1)))
        assertEquals(1, world.ui.homeFrames.size)

        // A tap on it picks it up; it leaves the wall while in hand.
        world.onAction(WorldAction.DecorateTap(Tile(1, 1)))
        assertEquals("frame-3", world.held.frameId)
        assertFalse(world.held.fromBox)
        assertTrue(world.decorate.frames.isEmpty())
        assertTrue(world.decorate.frameBox.isEmpty())

        // A tap on the wall puts it down there (HangFrame elsewhere).
        world.onAction(WorldAction.DecorateTap(Tile(5, 1)))
        assertEquals(Placement(small, 5, 1), placementOf("frame-3"))
        assertNull(world.decorate.held)

        // Picked up again and stored: back in the box, off the wall.
        world.onAction(WorldAction.DecorateTap(Tile(5, 1)))
        world.onAction(WorldAction.StorePiece)
        assertNull(placementOf("frame-3"))
        assertTrue(world.ui.homeFrames.isEmpty())
        assertEquals(listOf("frame-3"), world.decorate.frameBox.map { it.frameId })
    }

    @Test
    fun aFrameFromTheBoxGoesBackWithStoreAndNothingIsSent() = runTest {
        val world = decorating(frame("frame-1", FrameSize.SMALL, "photo-1"))
        world.onAction(WorldAction.TakeFrame("frame-1"))
        world.onAction(WorldAction.StorePiece)

        assertNull(world.decorate.held)
        assertEquals(listOf("frame-1"), world.decorate.frameBox.map { it.frameId })
        assertNull(placementOf("frame-1"))
    }

    @Test
    fun theHouseDrawsHungFramesAsWallSpritesThatNeverBlock() = runTest {
        val world = decorating(frame("frame-1", FrameSize.LARGE, "photo-1"))
        val before = assertNotNull(world.ui.map)
        world.onAction(WorldAction.TakeFrame("frame-1"))
        world.onAction(WorldAction.HoverPiece(Tile(1, 1)))
        world.onAction(WorldAction.PlacePiece)
        assertTrue(world.decorate.map.sprites.any { it.sprite == large.sprite }, "Decorate draws it too")
        world.onAction(WorldAction.CloseDecorate)

        val map = assertNotNull(world.ui.map)
        val sprite = assertNotNull(map.sprites.firstOrNull { it.sprite == large.sprite })
        assertEquals(com.creativegrpcx.cutetownlife.core.render.PixelRect(16, 16, 32, 16), sprite.rect)
        assertEquals(before.collision, map.collision, "no collider")
        assertEquals(before.interactables, map.interactables, "nothing to use")
        assertEquals(1, world.ui.homeFrames.size)
    }

    @Test
    fun noFramesShowAwayFromYourHouse() = runTest {
        human {
            it.copy(furniture = it.furniture.copy(framed = listOf(frame("frame-1", FrameSize.SMALL, "p", Tile(1, 1)))))
        }
        val world = world()
        assertEquals("village-v1", world.ui.map?.id)
        assertTrue(world.ui.homeFrames.isEmpty())
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        assertEquals(1, world.ui.homeFrames.size)
    }

    private companion object {
        val HOUSE_DOOR = Tile(6, 2)
    }
}
