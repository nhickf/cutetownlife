package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.ui.geometry.Offset
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Photo
import com.creativegrpcx.cutetownlife.core.sim.PhotoFilter
import com.creativegrpcx.cutetownlife.core.sim.PhotoFrame
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakePhotoRepository
import com.creativegrpcx.cutetownlife.core.ui.ALBUM_FULL
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_NOT_SAVED
import com.creativegrpcx.cutetownlife.core.ui.PhotoPose
import com.creativegrpcx.cutetownlife.core.ui.PhotoSticker
import com.creativegrpcx.cutetownlife.core.ui.PhotoTab
import com.creativegrpcx.cutetownlife.core.ui.SAVED_TO_ALBUM
import com.creativegrpcx.cutetownlife.core.ui.clockStoppedChip
import com.creativegrpcx.cutetownlife.core.ui.seasonFilterName
import com.creativegrpcx.cutetownlife.core.ui.stickerLimitLine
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

/** Photo mode on screen (CTL-953, D-1203), on the real engine: opening, the held world, the tabs, the shutter. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhotoModeViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)
    private val files = FakePhotoRepository()

    @BeforeTest
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps, photos = files)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val WorldViewModel.photo get() = assertNotNull(ui.photo)
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state
    private val png = byteArrayOf(1, 2, 3, 4)

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    /** 08:00, standing at tile (2, 3), beside Grandma Pilar (tile (3, 3)). */
    private suspend fun TestScope.besidePilar(): WorldViewModel {
        fake.act(Action.Wait(3 * 60 - player.clock.minutes))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        game.sent.clear()
        return world
    }

    private fun WorldViewModel.open() = onAction(WorldAction.OpenPhotoMode)

    private fun WorldViewModel.shutter(shot: PixelRect = AROUND_PILAR, bytes: ByteArray? = png) =
        onAction(WorldAction.Shutter(shot, bytes))

    private fun festivalDay(): GameDate =
        (1..4 * GameDate.DAYS_PER_SEASON).map { GameDate(it) }.first { Calendar.festivalOn(it) != null }

    // ---- Opening and closing ---------------------------------------------------------------------------------

    @Test
    fun theCameraTileClosesThePhoneAndOpensPhotoMode() = runTest {
        val world = besidePilar()
        world.onAction(WorldAction.OpenPhone)
        val tiles = (world.ui.phone as PhoneSheet.Home).home.tiles
        assertEquals(PhoneApp.Camera, tiles.last().app)
        assertFalse(tiles.last().muted)

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Camera))

        assertNull(world.ui.phone)
        assertEquals(clockStoppedChip(player.clock), world.photo.chip)
        assertTrue(world.ui.holdsWalking)
    }

    @Test
    fun theOpenActionOpensItAndCloseAndBackLeaveIt() = runTest {
        val world = besidePilar()
        world.open()
        assertNotNull(world.ui.photo)

        world.onAction(WorldAction.ClosePhotoMode)
        assertNull(world.ui.photo)
        assertFalse(world.ui.holdsWalking)

        world.open()
        world.onAction(WorldAction.Back)
        assertNull(world.ui.photo)
        // Back never opened the pause menu on its way out.
        assertNull(world.ui.pause)
    }

    @Test
    fun photoModeDoesNotOpenOverASheet() = runTest {
        val world = besidePilar()
        world.onAction(WorldAction.OpenBag)
        world.open()
        assertNull(world.ui.photo)
    }

    @Test
    fun backClosesTheCardThenTheSelectionThenTheMode() = runTest {
        val world = besidePilar()
        world.open()
        world.onAction(WorldAction.AddSticker(PhotoSticker.HEART))
        assertEquals(0, world.photo.selected)
        world.shutter()
        assertNotNull(world.photo.card)

        world.onAction(WorldAction.Back)
        assertNull(world.photo.card)
        assertEquals(0, world.photo.selected)
        world.onAction(WorldAction.Back)
        assertNull(world.photo.selected)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.photo)
    }

    @Test
    fun noPauseMenuOverPhotoMode() = runTest {
        val world = besidePilar()
        world.open()
        world.onAction(WorldAction.OpenPause)
        assertNull(world.ui.pause)
        assertNotNull(world.ui.photo)
    }

    // ---- The clock stops -------------------------------------------------------------------------------------

    @Test
    fun noActionReachesTheEngineWhileItIsOpen() = runTest {
        val world = besidePilar()
        world.open()
        val clock = player.clock
        val cash = player.cash

        world.onAction(WorldAction.Moved(Tile(5, 5)))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.UseAt(Tile(3, 3)))
        world.onAction(WorldAction.OpenBag)
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.Hold(2))
        world.onAction(WorldAction.OpenGoals)

        assertTrue(game.sent.isEmpty(), "sent ${game.sent}")
        assertEquals(clock, player.clock)
        assertEquals(cash, player.cash)
        assertNull(world.ui.bag)
        assertNull(world.ui.phone)
        assertEquals(Tile(2, 3), world.ui.tile, "the player didn't move")
    }

    // ---- The tabs --------------------------------------------------------------------------------------------

    @Test
    fun eachTabKeepsItsPick() = runTest {
        val world = besidePilar()
        world.open()
        assertEquals(PhotoTab.POSE, world.photo.tab)

        world.onAction(WorldAction.PickPose(PhotoPose.WAVE))
        world.onAction(WorldAction.SelectPhotoTab(PhotoTab.FILTER))
        world.onAction(WorldAction.PickFilter(PhotoFilter.OLD))
        world.onAction(WorldAction.SelectPhotoTab(PhotoTab.FRAME))
        world.onAction(WorldAction.PickFrame(PhotoFrame.BUNTING))

        val photo = world.photo
        assertEquals(PhotoTab.FRAME, photo.tab)
        assertEquals(PhotoPose.WAVE, photo.pose)
        assertEquals(PhotoFilter.OLD, photo.filter)
        assertEquals(PhotoFrame.BUNTING, photo.frame)
        assertTrue(game.sent.isEmpty())
    }

    @Test
    fun tabCyclesThroughTheTabsAndWraps() = runTest {
        val world = besidePilar()
        world.open()
        val seen = (1..PhotoTab.entries.size).map {
            world.onAction(WorldAction.CyclePhotoTab)
            world.photo.tab
        }
        assertEquals(
            listOf(PhotoTab.FILTER, PhotoTab.FRAME, PhotoTab.STICKERS, PhotoTab.ALBUM, PhotoTab.POSE),
            seen,
        )
    }

    @Test
    fun theFilterStripIsNoneTheSeasonsAndOld() = runTest {
        val world = besidePilar()
        world.open()
        val season = engine.date.season
        assertEquals(
            listOf("None", seasonFilterName(season), "Old"),
            world.photo.filters.map { it.title },
        )
        assertEquals(PhotoFilter.entries, world.photo.filters.map { it.value })
    }

    @Test
    fun theFestivalFrameOnlyOnAFestivalDay() = runTest {
        val plain = besidePilar()
        plain.open()
        assertEquals(listOf(PhotoFrame.NONE, PhotoFrame.PLAIN, PhotoFrame.BUNTING), plain.photo.frames.map { it.value })
        plain.onAction(WorldAction.PickFrame(PhotoFrame.FESTIVAL))
        assertEquals(PhotoFrame.NONE, plain.photo.frame, "not offered, so not picked")
        plain.onAction(WorldAction.ClosePhotoMode)

        val day = festivalDay()
        fake.update { it.copy(date = day) }
        val festival = Calendar.festivalOn(day)!!
        val world = world()
        world.open()
        assertEquals(PhotoFrame.entries, world.photo.frames.map { it.value })
        assertEquals(festival.name, world.photo.festival)
        assertTrue(world.photo.frames.last().title.endsWith("frame"))
        world.onAction(WorldAction.PickFrame(PhotoFrame.FESTIVAL))
        assertEquals(PhotoFrame.FESTIVAL, world.photo.frame)
    }

    // ---- Stickers --------------------------------------------------------------------------------------------

    @Test
    fun theNinthStickerIsRefused() = runTest {
        val world = besidePilar()
        world.open()
        val max = engine.tunables.photos.maxStickers
        repeat(max) { world.onAction(WorldAction.AddSticker(PhotoSticker.STAR)) }
        assertEquals(max, world.photo.stickers.size)

        world.onAction(WorldAction.AddSticker(PhotoSticker.HEART))

        assertEquals(max, world.photo.stickers.size)
        assertEquals(stickerLimitLine(max), world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun aStickerMovesSizesAndGoesToTheBin() = runTest {
        val world = besidePilar()
        world.open()
        world.onAction(WorldAction.AddSticker(PhotoSticker.RIBBON))
        world.onAction(WorldAction.AddSticker(PhotoSticker.PAROL))
        assertEquals(0.5f, world.photo.stickers[0].x)

        world.onAction(WorldAction.MoveSticker(0, 1.4f, 0.25f))
        world.onAction(WorldAction.ResizeSticker(0, 9f))
        assertEquals(1f, world.photo.stickers[0].x, "clamped to the shot")
        assertEquals(0.25f, world.photo.stickers[0].y)
        assertEquals(STICKER_MAX_SCALE, world.photo.stickers[0].scale)

        world.onAction(WorldAction.RemoveSticker(0))
        assertEquals(listOf(PhotoSticker.PAROL), world.photo.stickers.map { it.kind })
        assertNull(world.photo.selected)
    }

    @Test
    fun hideAndShowTheControls() = runTest {
        val world = besidePilar()
        world.open()
        world.onAction(WorldAction.HidePhotoControls)
        assertTrue(world.photo.controlsHidden)
        world.onAction(WorldAction.ShowPhotoControls)
        assertFalse(world.photo.controlsHidden)
    }

    // ---- The shutter -----------------------------------------------------------------------------------------

    private fun takenWith(): Action.TakePhoto = game.sent.filterIsInstance<Action.TakePhoto>().single()

    @Test
    fun peopleInTheShotAreCountedAndThoseOutsideAreNot() = runTest {
        val world = besidePilar()
        val pilar = world.ui.clerks.single { it.villagerId == "pilar" }
        assertEquals(Tile(3, 3), world.ui.map!!.tileAt(pilar.at), "the fixture: Pilar stands at (3, 3)")
        world.open()

        world.shutter(AROUND_PILAR)
        assertEquals(listOf(player.id, "pilar"), takenWith().people)
        assertEquals("village-v1", takenWith().map)
        assertEquals(1, player.album.size)
        assertEquals(listOf(player.id, "pilar"), player.album.single().people)

        game.sent.clear()
        world.onAction(WorldAction.TakeAnother)
        world.shutter(PixelRect(0, 32, 48, 48))
        assertEquals(listOf(player.id), takenWith().people, "Pilar's tile is outside this shot")

        game.sent.clear()
        world.onAction(WorldAction.TakeAnother)
        world.shutter(PixelRect(112, 56, 48, 32))
        assertTrue(takenWith().people.isEmpty(), "nobody in the plaza's east corner (Joel stands at (6, 4))")
    }

    @Test
    fun theShotsPlaceFrameFilterAndStickersGoWithIt() = runTest {
        val world = besidePilar()
        world.open()
        world.onAction(WorldAction.PickFrame(PhotoFrame.BUNTING))
        world.onAction(WorldAction.PickFilter(PhotoFilter.SEASON))
        world.onAction(WorldAction.AddSticker(PhotoSticker.HEART))
        world.onAction(WorldAction.AddSticker(PhotoSticker.STAR))

        // Its middle, (128, 72), is in the plaza.
        world.shutter(PixelRect(96, 56, 64, 32))

        val taken = takenWith()
        assertEquals("Plaza", taken.place)
        assertEquals(PhotoFrame.BUNTING, taken.frame)
        assertEquals(PhotoFilter.SEASON, taken.filter)
        assertEquals(2, taken.stickers)
        val photo = player.album.single()
        assertEquals(engine.date.day, photo.day)
        assertEquals(PhotoFrame.BUNTING, photo.frame)
    }

    @Test
    fun theFestivalFrameGoesToTheEngineOnAFestivalDay() = runTest {
        val day = festivalDay()
        fake.update { it.copy(date = day) }
        val world = world()
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        world.open()
        world.onAction(WorldAction.PickFrame(PhotoFrame.FESTIVAL))
        game.sent.clear()

        world.shutter()

        assertEquals(PhotoFrame.FESTIVAL, takenWith().frame)
        assertNotNull(world.photo.card?.photoId)
    }

    @Test
    fun aSavedPhotoKeepsItsPngAndShowsTheCard() = runTest {
        val world = besidePilar()
        world.open()

        world.shutter()

        val card = assertNotNull(world.photo.card)
        val id = assertNotNull(card.photoId)
        assertEquals(SAVED_TO_ALBUM, card.line)
        assertTrue(card.saved)
        assertTrue(card.albumEnabled, "Album opens the album (CTL-954)")
        assertContentEquals(png, files.files[1 to id])
        assertEquals(id, player.album.single().id)
        assertEquals(0, game.sent.count { it is Action.DeletePhoto })
        // The shutter takes no time.
        world.onAction(WorldAction.TakeAnother)
        assertNull(world.photo.card)
    }

    @Test
    fun aFullAlbumShowsItsWordsOnTheCard() = runTest {
        val world = besidePilar()
        val filler = List(engine.tunables.photos.albumMax) { Photo("photo-${it + 1}", 1, player.clock, "village-v1") }
        human { it.copy(album = filler) }
        world.open()

        world.shutter()

        val card = assertNotNull(world.photo.card)
        assertEquals(ALBUM_FULL, card.line)
        assertNull(card.photoId)
        assertEquals(filler.size, player.album.size)
        assertTrue(files.files.isEmpty())
    }

    @Test
    fun aFailedWriteTakesThePhotoBackOut() = runTest {
        val world = besidePilar()
        world.open()
        files.failWrites = true

        world.shutter()

        assertTrue(player.album.isEmpty(), "the metadata went with the file")
        assertEquals(1, game.sent.count { it is Action.DeletePhoto })
        assertNull(world.photo.card)
        assertEquals(PHOTO_NOT_SAVED, world.ui.toast?.message)
        assertTrue(files.files.isEmpty())
    }

    @Test
    fun aPictureThatCouldNotBeEncodedIsTakenBackOutToo() = runTest {
        val world = besidePilar()
        world.open()

        world.shutter(bytes = null)

        assertTrue(player.album.isEmpty())
        assertEquals(PHOTO_NOT_SAVED, world.ui.toast?.message)
    }

    // ---- The pure rules --------------------------------------------------------------------------------------

    @Test
    fun filtersAreColourMatricesExceptNone() {
        assertNull(photoFilterMatrix(PhotoFilter.NONE, Season.DRY))
        Season.entries.forEach { season ->
            assertEquals(20, assertNotNull(photoFilterMatrix(PhotoFilter.SEASON, season)).values.size)
        }
        assertNotNull(photoFilterMatrix(PhotoFilter.OLD, Season.COOL))
    }

    @Test
    fun theCameraCantLeaveTheMap() {
        // A 100 x 60 view on a 320 x 160 map: the focus stays 50 / 30 px in.
        assertEquals(Offset(50f, 30f), clampFocus(Offset(-20f, 5f), 100f, 60f, 320, 160))
        assertEquals(Offset(270f, 130f), clampFocus(Offset(400f, 900f), 100f, 60f, 320, 160))
        assertEquals(Offset(160f, 80f), clampFocus(Offset(1f, 1f), 400f, 200f, 320, 160), "a small map stays centred")
    }

    private companion object {
        /** Tiles (0..3, 2..4): the player at (2, 3) and Pilar at (3, 3). */
        val AROUND_PILAR = PixelRect(0, 32, 64, 48)
    }
}
