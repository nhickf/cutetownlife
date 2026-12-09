package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.FrameSize
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Photo
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.framePrice
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakePhotoRepository
import com.creativegrpcx.cutetownlife.core.testing.FakeSettingsRepository
import com.creativegrpcx.cutetownlife.core.ui.ALBUM_EMPTY
import com.creativegrpcx.cutetownlife.core.ui.DAILY_WEEKDAYS
import com.creativegrpcx.cutetownlife.core.ui.FRAMED_OVERNIGHT
import com.creativegrpcx.cutetownlife.core.ui.ONE_A_WEEK
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_ENTERED
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_MISSING
import com.creativegrpcx.cutetownlife.core.ui.PhotoSaveResult
import com.creativegrpcx.cutetownlife.core.ui.PhotoTab
import com.creativegrpcx.cutetownlife.core.ui.SAVED_TO_FILE
import com.creativegrpcx.cutetownlife.core.ui.SENT_THIS_WEEK
import com.creativegrpcx.cutetownlife.core.ui.SENT_TO_DAILY
import com.creativegrpcx.cutetownlife.core.ui.photoLine
import com.creativegrpcx.cutetownlife.core.ui.photoRefusalLine
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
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

/** The album on screen (CTL-954, D-1203, D-1204), on the real engine: grouping, Mark, Frame it, the Daily, the contest. */
@OptIn(ExperimentalCoroutinesApi::class)
class AlbumViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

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
    private val settings = FakeSettingsRepository()

    @BeforeTest
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps, photos = files, settings = settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val WorldViewModel.photo get() = assertNotNull(ui.photo)
    private val WorldViewModel.album get() = assertNotNull(photo.album)
    private val WorldViewModel.open get() = assertNotNull(album.open)
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state
    private val png = byteArrayOf(1, 2, 3, 4)

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun photoOf(
        n: Int,
        day: Int = engine.date.day,
        festival: String? = null,
        people: List<String> = emptyList(),
    ) = Photo("photo-$n", day, Clock.at(13, 0), "village-v1", "Plaza", festival, people)

    /** An album of [photos] (their files too, unless [withFiles] is false) and cash enough for frames. */
    private fun album(vararg photos: Photo, withFiles: Boolean = true, cash: Long = 100_000) {
        human { it.copy(album = photos.toList(), photosTaken = photos.size, cash = cash) }
        if (withFiles) photos.forEach { files.files[1 to it.id] = png }
    }

    private suspend fun TestScope.ready(): WorldViewModel {
        fake.act(Action.Wait(3 * 60 - player.clock.minutes))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        game.sent.clear()
        return world
    }

    private suspend fun TestScope.openAlbum(): WorldViewModel {
        val world = ready()
        world.onAction(WorldAction.OpenPhotoMode)
        world.onAction(WorldAction.SelectPhotoTab(PhotoTab.ALBUM))
        return world
    }

    private suspend fun TestScope.openPhoto(id: String = "photo-1"): WorldViewModel {
        val world = openAlbum()
        world.onAction(WorldAction.OpenAlbumPhoto(id))
        return world
    }

    private fun GameDate.festivalName() = Calendar.festivalOn(this)!!.name

    private fun festivalDay(): GameDate =
        (1..4 * GameDate.DAYS_PER_SEASON).map { GameDate(it) }.first { Calendar.festivalOn(it) != null }

    // ---- Opening, grouping and closing -----------------------------------------------------------------------

    @Test
    fun theAlbumTabOpensTheAlbumGroupedBySeasonNewestFirst() = runTest {
        album(photoOf(1, day = 1), photoOf(2, day = 2), photoOf(3, day = 30))
        val world = openAlbum()

        assertEquals(PhotoTab.ALBUM, world.photo.tab)
        assertEquals(listOf("Rainy · Year 1", "Dry · Year 1"), world.album.groups.map { it.header })
        assertEquals(listOf(listOf("photo-3"), listOf("photo-2", "photo-1")), world.album.groups.map { it.photos })
        assertEquals(3, world.album.total)
        // Their files were read for the grid.
        assertContentEquals(png, world.album.files["photo-3"])
    }

    @Test
    fun anEmptyAlbumSaysSo() = runTest {
        val world = openAlbum()

        assertTrue(world.album.empty)
        assertTrue(world.album.groups.isEmpty())
        assertEquals("No photos yet. Open the camera to take one.", ALBUM_EMPTY)
    }

    @Test
    fun theShutterCardsAlbumAndTheThumbnailOpenIt() = runTest {
        val world = ready()
        world.onAction(WorldAction.OpenPhotoMode)
        assertNull(world.photo.last, "no thumbnail with an empty album")
        world.onAction(WorldAction.Shutter(com.creativegrpcx.cutetownlife.core.render.PixelRect(0, 32, 64, 48), png))
        val taken = assertNotNull(world.photo.card?.photoId)
        assertEquals(taken, world.photo.last?.id)
        assertContentEquals(png, world.photo.last?.png)

        world.onAction(WorldAction.PhotoCardAlbum)

        assertEquals(listOf(taken), world.album.groups.single().photos)
        // Back goes out of the album first, then the card, then the mode.
        world.onAction(WorldAction.Back)
        assertNull(world.photo.album)
        assertNotNull(world.photo.card)
        world.onAction(WorldAction.OpenAlbum)
        assertNotNull(world.photo.album)
    }

    @Test
    fun backClosesTheQuestionTheChoicesThePhotoThenTheAlbumThenTheMode() = runTest {
        album(photoOf(1))
        val world = openPhoto()
        world.onAction(WorldAction.ShowFrameChoices(true))
        world.onAction(WorldAction.AskDeletePhoto("photo-1"))
        assertEquals("photo-1", world.album.deleting)

        world.onAction(WorldAction.Back)
        assertNull(world.album.deleting)
        assertTrue(world.album.framing)
        world.onAction(WorldAction.Back)
        assertTrue(!world.album.framing)
        assertEquals("photo-1", world.album.openId)
        world.onAction(WorldAction.Back)
        assertNull(world.album.openId)
        world.onAction(WorldAction.Back)
        assertNull(world.photo.album)
        assertEquals(PhotoTab.POSE, world.photo.tab)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.photo)
    }

    @Test
    fun tabCyclesIntoTheAlbumAndOut() = runTest {
        val world = ready()
        world.onAction(WorldAction.OpenPhotoMode)
        repeat(PhotoTab.entries.indexOf(PhotoTab.ALBUM)) { world.onAction(WorldAction.CyclePhotoTab) }
        assertNotNull(world.photo.album)

        world.onAction(WorldAction.CyclePhotoTab)

        assertNull(world.photo.album)
        assertEquals(PhotoTab.POSE, world.photo.tab)
    }

    @Test
    fun aPageOfPhotosShowsAndShowOlderAddsMore() = runTest {
        album(*(1..ALBUM_PAGE + 4).map { photoOf(it) }.toTypedArray())
        val world = openAlbum()

        assertEquals(ALBUM_PAGE, world.album.groups.sumOf { it.photos.size })
        assertEquals(4, world.album.older)
        assertNull(world.album.files["photo-1"], "the oldest isn't read yet")

        world.onAction(WorldAction.ShowOlderPhotos)

        assertEquals(0, world.album.older)
        assertContentEquals(png, world.album.files["photo-1"])
    }

    // ---- A photo open ----------------------------------------------------------------------------------------

    @Test
    fun anOpenPhotoHasItsLine() = runTest {
        album(photoOf(1, people = listOf("pilar")))
        val world = openPhoto()

        val expected = engine.photoLine(player.id, player.album.single())
        assertEquals(expected, world.open.line)
        assertTrue(world.open.line.startsWith("At the plaza"), world.open.line)
        assertTrue("Pilar" in world.open.line, world.open.line)
    }

    @Test
    fun aMissingFileShowsTheBlankCardAndSavesNothing() = runTest {
        album(photoOf(1), withFiles = false)
        val world = openPhoto()

        assertTrue(world.album.files.has("photo-1"))
        assertNull(world.album.openPng)
        assertEquals("Photo missing", PHOTO_MISSING)

        world.onAction(WorldAction.FileAlbumPhoto(PhotoFileKind.SAVE))

        assertNull(world.album.request)
        assertEquals(PHOTO_MISSING, world.ui.toast?.message)
    }

    // ---- Mark, Save and Share --------------------------------------------------------------------------------

    @Test
    fun theMarkIsStoredInTheSettings() = runTest {
        album(photoOf(1))
        val world = openPhoto()
        assertTrue(world.album.mark, "On by default")

        world.onAction(WorldAction.SetPhotoMark(false))

        assertTrue(!world.album.mark)
        assertTrue(!settings.settings.value.photoMark)
        assertEquals(1, settings.updates)
        world.onAction(WorldAction.ClosePhotoMode)
        world.onAction(WorldAction.OpenPhotoMode)
        world.onAction(WorldAction.OpenAlbum)
        assertTrue(!world.album.mark, "read back from the settings")
    }

    @Test
    fun aMarkStartsFromTheStoredSetting() = runTest {
        settings.update { it.copy(photoMark = false) }
        album(photoOf(1))
        val world = openAlbum()

        assertTrue(!world.album.mark)
        assertEquals(DeviceSettings().copy(photoMark = false), settings.settings.value)
    }

    @Test
    fun aSaveRequestCarriesTheMarkAndPhotoFileDoneClearsIt() = runTest {
        album(photoOf(1))
        val world = openPhoto()

        world.onAction(WorldAction.FileAlbumPhoto(PhotoFileKind.SAVE))

        val request = assertNotNull(world.album.request)
        assertEquals(PhotoFileKind.SAVE, request.kind)
        assertEquals("photo-1", request.photoId)
        assertContentEquals(png, request.png)
        assertTrue(request.mark)
        // Only one at a time.
        world.onAction(WorldAction.FileAlbumPhoto(PhotoFileKind.SHARE))
        assertEquals(PhotoFileKind.SAVE, world.album.request?.kind)

        world.onAction(WorldAction.PhotoFileDone(request.serial, PhotoSaveResult.SAVED, desktop = true))

        assertNull(world.album.request)
        assertEquals(SAVED_TO_FILE, world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertTrue(game.sent.isEmpty(), "saving never reaches the engine")
    }

    @Test
    fun aShareWithTheMarkOffCarriesIt() = runTest {
        album(photoOf(1))
        val world = openPhoto()
        world.onAction(WorldAction.SetPhotoMark(false))

        world.onAction(WorldAction.FileAlbumPhoto(PhotoFileKind.SHARE))

        val request = assertNotNull(world.album.request)
        assertEquals(PhotoFileKind.SHARE, request.kind)
        assertTrue(!request.mark)
        // A share sheet that was only shown, or a cancelled dialog, says nothing.
        world.onAction(WorldAction.PhotoFileDone(request.serial, PhotoSaveResult.SHARED))
        assertNull(world.album.request)
        assertNull(world.ui.toast)
    }

    // ---- Frame it --------------------------------------------------------------------------------------------

    @Test
    fun frameItOrdersTheFrameAndThenRefusesItAgain() = runTest {
        album(photoOf(1))
        val world = openPhoto()
        world.onAction(WorldAction.ShowFrameChoices(true))
        assertTrue(world.album.framing)
        assertEquals(listOf(null, null), world.open.frames.map { it.refusal })
        val price = engine.framePrice(FrameSize.SMALL)
        assertEquals("Small · ₱$price", world.open.frames.first().label)

        world.onAction(WorldAction.FrameAlbumPhoto(FrameSize.SMALL))

        assertEquals(Action.FramePhoto("photo-1", FrameSize.SMALL), game.sent.single())
        assertEquals(100_000 - price, player.cash)
        assertEquals(FRAMED_OVERNIGHT, world.ui.toast?.message)
        assertTrue(!world.album.framing)
        world.onAction(WorldAction.ShowFrameChoices(true))
        assertEquals("Already framed small", world.open.frames.first().refusal)
        assertNull(world.open.frames.last().refusal)
    }

    @Test
    fun frameItIsRefusedWithoutTheCash() = runTest {
        album(photoOf(1), cash = 0)
        val world = openPhoto()
        world.onAction(WorldAction.ShowFrameChoices(true))

        assertEquals(listOf("Not enough cash", "Not enough cash"), world.open.frames.map { it.refusal })

        world.onAction(WorldAction.FrameAlbumPhoto(FrameSize.LARGE))

        assertEquals(0, player.cash)
        assertEquals("Not enough cash", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertTrue(world.album.framing, "the choices stay for another try")
    }

    // ---- The Village Daily -----------------------------------------------------------------------------------

    @Test
    fun sendToTheDailyAndItsStates() = runTest {
        album(photoOf(1), photoOf(2))
        val world = openPhoto("photo-1")
        assertNull(world.open.daily.refusal)
        assertEquals(2, world.open.daily.rule.size)

        world.onAction(WorldAction.SendAlbumPhotoToDaily)

        assertEquals(Action.SendToDaily("photo-1"), game.sent.single())
        assertEquals(SENT_TO_DAILY, world.ui.toast?.message)
        assertEquals(SENT_THIS_WEEK, world.open.daily.refusal)
        world.onAction(WorldAction.CloseAlbumPhoto)
        world.onAction(WorldAction.OpenAlbumPhoto("photo-2"))
        assertEquals(ONE_A_WEEK, world.open.daily.refusal)
    }

    @Test
    fun theDailyTakesNoPhotosAtTheWeekend() = runTest {
        album(photoOf(1))
        fake.update { it.copy(date = GameDate(6)) }
        val world = openPhoto()

        assertEquals(DAILY_WEEKDAYS, world.open.daily.refusal)
        assertEquals("Monday to Friday", DAILY_WEEKDAYS)
    }

    // ---- The photo contest -----------------------------------------------------------------------------------

    @Test
    fun noContestButtonOnAnOrdinaryDay() = runTest {
        album(photoOf(1))
        val world = openPhoto()

        assertNull(world.open.contest)
    }

    @Test
    fun theContestButtonIsOnlyForTodaysFestivalPhoto() = runTest {
        val day = festivalDay()
        val name = day.festivalName()
        fake.update { it.copy(date = day) }
        album(
            photoOf(1, festival = name),
            photoOf(2, festival = null),
            photoOf(3, day = day.day - 1, festival = name),
            photoOf(4, festival = "Some Other Festival"),
        )
        human { it.copy(clock = Clock.at(13, 0)) }
        val world = openPhoto("photo-1")

        assertEquals(AlbumContestUi(refusal = null), world.open.contest)
        listOf("photo-2", "photo-3", "photo-4").forEach { id ->
            world.onAction(WorldAction.CloseAlbumPhoto)
            world.onAction(WorldAction.OpenAlbumPhoto(id))
            assertNull(world.open.contest, id)
        }
    }

    @Test
    fun enteringSendsEnterPhotoAndThenSaysSo() = runTest {
        val day = festivalDay()
        fake.update { it.copy(date = day) }
        album(photoOf(1, festival = day.festivalName()), photoOf(2, festival = day.festivalName()))
        human { it.copy(clock = Clock.at(13, 0)) }
        val world = openPhoto("photo-1")

        world.onAction(WorldAction.EnterAlbumPhoto)

        assertEquals(Action.EnterPhoto("photo-1"), game.sent.single())
        assertEquals(PHOTO_ENTERED, world.ui.toast?.message)
        assertEquals("photo-1", engine.photoEntries.single().photoId)
        assertEquals(PHOTO_ENTERED, world.open.contest?.refusal)
        world.onAction(WorldAction.CloseAlbumPhoto)
        world.onAction(WorldAction.OpenAlbumPhoto("photo-2"))
        assertEquals("Already entered", world.open.contest?.refusal)
    }

    @Test
    fun theContestIsClosedBeforeNoon() = runTest {
        val day = festivalDay()
        fake.update { it.copy(date = day) }
        album(photoOf(1, festival = day.festivalName()))
        human { it.copy(clock = Clock.at(9, 0)) }
        val world = openPhoto()

        assertEquals("The contest is closed", world.open.contest?.refusal)
    }

    // ---- Delete ----------------------------------------------------------------------------------------------

    @Test
    fun deleteAsksThenRemovesTheMetadataAndTheFile() = runTest {
        album(photoOf(1), photoOf(2))
        val world = openAlbum()

        world.onAction(WorldAction.AskDeletePhoto("photo-2"))
        assertEquals("photo-2", world.album.deleting)
        assertTrue(game.sent.isEmpty(), "asking sends nothing")

        world.onAction(WorldAction.AnswerDeletePhoto(false))
        assertNull(world.album.deleting)
        assertEquals(2, player.album.size)
        assertEquals(0, files.deletes)

        world.onAction(WorldAction.AskDeletePhoto("photo-2"))
        world.onAction(WorldAction.AnswerDeletePhoto(true))

        assertEquals(Action.DeletePhoto("photo-2"), game.sent.single())
        assertEquals(listOf("photo-1"), player.album.map { it.id })
        assertEquals(listOf(1 to "photo-1"), files.files.keys.toList())
        assertEquals(1, files.deletes)
        assertEquals(listOf(listOf("photo-1")), world.album.groups.map { it.photos })
    }

    @Test
    fun deletingTheOpenPhotoGoesBackToTheGrid() = runTest {
        album(photoOf(1))
        val world = openPhoto()

        world.onAction(WorldAction.AskDeletePhoto("photo-1"))
        world.onAction(WorldAction.AnswerDeletePhoto(true))

        assertNull(world.album.openId)
        assertTrue(world.album.empty)
        assertNull(world.photo.last)
    }

    @Test
    fun aFramedPhotoCantBeDeleted() = runTest {
        album(photoOf(1))
        val world = openPhoto()
        world.onAction(WorldAction.FrameAlbumPhoto(FrameSize.SMALL))
        world.onAction(WorldAction.AskDeletePhoto("photo-1"))

        world.onAction(WorldAction.AnswerDeletePhoto(true))

        assertEquals(1, player.album.size)
        assertEquals(1, files.files.size, "the file stays")
        assertEquals(0, files.deletes)
        assertEquals(
            photoRefusalLine(com.creativegrpcx.cutetownlife.core.sim.Rejection.PhotoInUse("photo-1")),
            world.ui.toast?.message,
        )
    }

    // ---- The phone's Camera tile -----------------------------------------------------------------------------

    @Test
    fun theCameraTileShowsTheNewestPhoto() = runTest {
        val newest = byteArrayOf(9, 9, 9)
        album(photoOf(1), photoOf(2))
        files.files[1 to "photo-2"] = newest
        val world = ready()

        world.onAction(WorldAction.OpenPhone)

        val camera = (assertNotNull(world.ui.phone) as PhoneSheet.Home).home.tiles.single { it.app == PhoneApp.Camera }
        assertEquals("photo-2", camera.picture?.id)
        assertContentEquals(newest, camera.picture?.png)
    }

    @Test
    fun theCameraTileKeepsItsGlyphWithoutPhotosOrFiles() = runTest {
        val world = ready()
        world.onAction(WorldAction.OpenPhone)
        assertNull((world.ui.phone as PhoneSheet.Home).home.tiles.single { it.app == PhoneApp.Camera }.picture)
        world.onAction(WorldAction.OpenPhone)

        album(photoOf(1), withFiles = false)
        world.onAction(WorldAction.OpenPhone)

        val picture = (world.ui.phone as PhoneSheet.Home).home.tiles.single { it.app == PhoneApp.Camera }.picture
        assertNull(picture?.png, "the tile draws the glyph for a missing file")
    }

    // ---- The held world --------------------------------------------------------------------------------------

    @Test
    fun theAlbumTakesNoClockAndOnlyItsOwnActionsReachTheEngine() = runTest {
        album(photoOf(1))
        val world = openPhoto()
        val clock = player.clock

        world.onAction(WorldAction.Moved(Tile(5, 5)))
        world.onAction(WorldAction.OpenBag)
        world.onAction(WorldAction.SendAlbumPhotoToDaily)

        assertEquals(listOf<Action>(Action.SendToDaily("photo-1")), game.sent)
        assertEquals(clock, player.clock)
        assertNotNull(world.ui.photo)
        assertEquals(photoLine("At the plaza", emptyList()), world.open.line)
    }
}
