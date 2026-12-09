package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.DailyEntry
import com.creativegrpcx.cutetownlife.core.sim.Photo
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.ReaderPhoto
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakePhotoRepository
import com.creativegrpcx.cutetownlife.core.ui.READER_PHOTO_YOURS
import com.creativegrpcx.cutetownlife.core.ui.readerPhotoCredit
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

/** CTL-955 (D-1204): the Village Daily's reader photo on Saturday and the morning card's line. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReaderPhotoViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()
    private val files = FakePhotoRepository()
    private val png = byteArrayOf(9, 8, 7)

    @BeforeTest
    fun openTheSlot() = runTest { game.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps, photos = files)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val WorldViewModel.paper get() = (ui.phone as PhoneSheet.Paper).paper
    private val player get() = game.game.value!!.player
    private val engine get() = game.game.value!!.state

    private val shot = Photo("photo-1", 5, Clock.at(13, 0), "village-v1", "Your farm")

    private fun human(change: (Player) -> Player) =
        game.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }

    private fun otherPlayer(change: (Player) -> Player) =
        game.update { s -> s.copy(players = s.players.map { if (!it.human) change(it) else it }) }

    /** The paper of [day] printing [by]'s photo-1 (Saturday is day 6). */
    private fun printed(day: Int, by: String = player.id, printedOn: Int = 6) = game.update { s ->
        s.copy(date = GameDate(day), readerPhoto = ReaderPhoto(by, "photo-1", printedOn))
    }

    private fun TestScope.paperOf(world: WorldViewModel): VillageDaily {
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        return world.paper
    }

    @Test
    fun saturdayOpensWithTheReadersPhotoAndItsCredit() = runTest {
        human { it.copy(album = listOf(shot), photosTaken = 1) }
        files.files[1 to "photo-1"] = png
        printed(day = 6)
        val world = world()

        val reader = assertNotNull(paperOf(world).readerPhoto)
        assertEquals("photo-1", reader.photoId)
        assertTrue(reader.yours)
        val pesos = engine.inflated(engine.tunables.photos.readerPhotoPesos)
        assertEquals(readerPhotoCredit(shot, "you", pesos), reader.credit)
        assertTrue(reader.credit.contains("by you"))
        // The picture is the viewer's own PNG, read when the paper opened.
        assertContentEquals(png, reader.png)
        assertTrue(reader.loaded)
    }

    @Test
    fun aMissingFileShowsAsLoadedButEmpty() = runTest {
        human { it.copy(album = listOf(shot), photosTaken = 1) }
        printed(day = 6)
        val world = world()

        val reader = assertNotNull(paperOf(world).readerPhoto)
        assertNull(reader.png)
        assertTrue(reader.loaded, "looked for, and not there")
    }

    @Test
    fun anotherPlayersPhotoNamesThemAndHasNoFileHere() = runTest {
        otherPlayer { it.copy(album = listOf(shot), photosTaken = 1) }
        val other = game.game.value!!.state.players.first { !it.human }
        files.files[1 to "photo-1"] = png
        printed(day = 6, by = other.id)
        val world = world()

        val reader = assertNotNull(paperOf(world).readerPhoto)
        assertFalse(reader.yours)
        assertNull(reader.png, "their file isn't read from this slot")
        assertTrue(reader.credit.contains("by ${other.name}"))
    }

    @Test
    fun noPaperOnAnotherDayOrWithNoPickHasNoReaderPhoto() = runTest {
        human { it.copy(album = listOf(shot), photosTaken = 1) }
        val world = world()
        assertNull(paperOf(world).readerPhoto, "nothing was picked")
        world.onAction(WorldAction.CloseSheet)

        // Printed for Saturday 6; the paper of Friday 5 or Sunday 7 doesn't carry it.
        printed(day = 7)
        assertNull(paperOf(world).readerPhoto, "Sunday")
        world.onAction(WorldAction.CloseSheet)
        printed(day = 5)
        assertNull(paperOf(world).readerPhoto, "Friday")
    }

    @Test
    fun aPhotoNoLongerInTheAlbumIsNotPrinted() = runTest {
        printed(day = 6)
        val world = world()
        assertNull(paperOf(world).readerPhoto)
    }

    @Test
    fun theMorningCardNamesYourPhotoOnlyWhenItIsYours() {
        val card = MorningCard("Rainy 6 · Sat", WeatherIcon.Clear, "Clear", listOf("A payday"))
        val mine = card.withReaderPhoto(ReaderPhoto("p1", "photo-1", 6), "p1")
        assertEquals(listOf(READER_PHOTO_YOURS, "A payday"), mine.today)
        assertEquals(card, card.withReaderPhoto(ReaderPhoto("p2", "photo-1", 6), "p1"))
        assertEquals(card, card.withReaderPhoto(null, "p1"))

        val full = card.copy(today = List(MORNING_LINES) { "line $it" })
        assertEquals(MORNING_LINES, full.withReaderPhoto(ReaderPhoto("p1", "photo-1", 6), "p1").today.size)
    }

    @Test
    fun fridayNightsPickIsTheMorningsFirstLine() = runTest {
        // Friday (day 5): a photo sent to the Daily is the only entry, so it is picked tonight.
        human { it.copy(album = listOf(shot), photosTaken = 1) }
        game.update { s -> s.copy(date = GameDate(5), dailyEntries = listOf(DailyEntry(player.id, "photo-1", 5))) }
        val world = world()
        game.act(Action.Sleep)

        assertEquals(6, engine.date.day)
        assertEquals(ReaderPhoto(player.id, "photo-1", 6), engine.readerPhoto)
        assertEquals(READER_PHOTO_YOURS, assertNotNull(world.ui.morning).today.first())
    }
}
