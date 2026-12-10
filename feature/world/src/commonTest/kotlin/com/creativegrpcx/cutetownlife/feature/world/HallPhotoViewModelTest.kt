package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.HallPhoto
import com.creativegrpcx.cutetownlife.core.sim.MIKA
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakePhotoRepository
import com.creativegrpcx.cutetownlife.core.ui.hallPhotoLine
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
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

/**
 * The winning photo at the Village Hall (CTL-955, D-1204): **Look** at the records shelf only while one hangs, the
 * card for Mika's and for your own, and the shelf's Fund verb staying first.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HallPhotoViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val fake = FakeGameRepository()
    private val files = FakePhotoRepository()
    private val png = byteArrayOf(9, 8, 7)

    @BeforeTest
    fun openTheSlot() = runTest {
        fake.open(1)
        fake.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(strayAnswered = true) else it }) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = fake, resources = TestMaps, photos = files)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun hang(playerId: String, photoId: String?) {
        fake.update { it.copy(hallPhoto = HallPhoto(playerId, photoId, "Village Fiesta", it.date.day)) }
    }

    /** Through the test village's door to the ore row (the Village Hall), then beside the records shelf. */
    private fun WorldViewModel.atTheShelf(): WorldViewModel {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        assertEquals("ore-row", ui.map?.id)
        onAction(WorldAction.Moved(BY_THE_FUND))
        return this
    }

    @Test
    fun noLookWhileNothingHangs() = runTest {
        val world = world().atTheShelf()
        assertEquals(Verb.Fund, world.ui.inReach?.verb)
        assertFalse(world.ui.hallPhotoButton)
        world.onAction(WorldAction.OpenHallPhoto)
        assertNull(world.ui.hallPhotoCard)
        assertFalse(world.ui.sheetOpen)
    }

    @Test
    fun lookIsOnlyAtTheShelfAndFundStaysTheContextButton() = runTest {
        hang(MIKA, null)
        val world = world()
        world.onAction(WorldAction.Moved(ORE_ROW_DOOR))
        assertFalse(world.ui.hallPhotoButton, "not beside the shelf yet")
        world.onAction(WorldAction.Moved(BY_THE_FUND))
        assertTrue(world.ui.hallPhotoButton)
        assertEquals(Verb.Fund, world.ui.inReach?.verb, "Fund first")
        world.onAction(WorldAction.Use)
        assertNotNull(world.ui.fund, "the context button still opens the Fund")
        assertFalse(world.ui.hallPhotoButton, "the Fund sheet is over it")
    }

    @Test
    fun mikasPhotoShowsTheFramesSceneAndTheHallLine() = runTest {
        hang(MIKA, null)
        val world = world().atTheShelf()
        world.onAction(WorldAction.OpenHallPhoto)
        val card = assertNotNull(world.ui.hallPhotoCard)
        assertNull(card.photoId, "Mika's photo has no file: the scene")
        assertFalse(card.yours)
        assertEquals("Winning photo, Fiesta · by Mika", card.line)
        assertEquals(engine.hallPhotoLine(player.id), card.line)
        assertTrue(world.ui.sheetOpen)
        assertFalse(world.ui.hallPhotoButton, "the card is over the button")
        assertEquals(emptySet(), world.ui.photoFiles.files.keys, "nothing to read")

        world.onAction(WorldAction.Back)
        assertNull(world.ui.hallPhotoCard)
        assertTrue(world.ui.hallPhotoButton, "Look comes back")
    }

    @Test
    fun yourOwnPhotoIsReadFromItsFile() = runTest {
        files.files[1 to "photo-4"] = png
        hang(player.id, "photo-4")
        val world = world().atTheShelf()
        world.onAction(WorldAction.OpenHallPhoto)
        val card = assertNotNull(world.ui.hallPhotoCard)
        assertEquals("photo-4", card.photoId)
        assertTrue(card.yours)
        assertEquals("Winning photo, Fiesta · by you", card.line)
        assertContentEquals(png, world.ui.photoFiles["photo-4"])
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.hallPhotoCard)
    }

    @Test
    fun yourOwnPhotoWithItsFileGoneIsKeptAsMissing() = runTest {
        hang(player.id, "photo-5")
        val world = world().atTheShelf()
        world.onAction(WorldAction.OpenHallPhoto)
        assertEquals("photo-5", world.ui.hallPhotoCard?.photoId)
        assertTrue(world.ui.photoFiles.has("photo-5"))
        assertNull(world.ui.photoFiles["photo-5"], "the card shows Photo missing")
    }

    @Test
    fun aNeighboursPhotoShowsTheSceneToo() = runTest {
        val neighbour = engine.players.first { !it.human }
        hang(neighbour.id, "photo-1")
        val world = world().atTheShelf()
        world.onAction(WorldAction.OpenHallPhoto)
        val card = assertNotNull(world.ui.hallPhotoCard)
        assertNull(card.photoId, "their file isn't on this device")
        assertEquals("Winning photo, Fiesta · by ${neighbour.name}", card.line)
    }

    private companion object {
        /** The test Village Hall's tiles (as FundBoardViewModelTest's). */
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_FUND = Tile(9, 1)
    }
}
