package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.ContestPlace
import com.creativegrpcx.cutetownlife.core.sim.ContestResult
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Photo
import com.creativegrpcx.cutetownlife.core.sim.PhotoFilter
import com.creativegrpcx.cutetownlife.core.sim.PhotoFrame
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.photoEntryOf
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakePhotoRepository
import com.creativegrpcx.cutetownlife.core.ui.CONTEST_CANCELLED
import com.creativegrpcx.cutetownlife.core.ui.CONTEST_CLOSED_NOW
import com.creativegrpcx.cutetownlife.core.ui.NO_FESTIVAL_PHOTO
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_CONTEST_TITLE
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_ENTERED
import com.creativegrpcx.cutetownlife.core.ui.photoContestRule
import com.creativegrpcx.cutetownlife.core.ui.photoPlaceLine
import com.creativegrpcx.cutetownlife.core.ui.photoWinnerLine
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
 * The photo contest at the festival's table (CTL-955, D-1204): the Photo contest tab and its states, Enter, and the
 * results cards in their order, on the real engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PhotoContestViewModelTest {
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
    private val png = byteArrayOf(1, 2, 3, 4)

    @BeforeTest
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps, photos = files)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    /** Today is [festival]'s day, [at] on the clock. */
    private suspend fun festivalDay(festival: String, at: Clock) {
        val day = Calendar.festivals.first { it.name == festival }.let { f ->
            (0 until 4 * GameDate.DAYS_PER_SEASON).map { GameDate(it + 1) }.first { Calendar.festivalOn(it) == f }
        }
        fake.update { it.copy(date = day) }
        fake.act(Action.Wait(at.minutes - player.clock.minutes))
        game.sent.clear()
    }

    private fun WorldViewModel.byTheTable(): WorldViewModel {
        onAction(WorldAction.Moved(BY_THE_TABLE))
        return this
    }

    /** A photo from the Planting Festival's afternoon today, unless [festival] or [day] say otherwise. */
    private fun photoOf(
        n: Int,
        festival: String? = "Planting Festival",
        day: Int = engine.date.day,
        people: List<String> = emptyList(),
        frame: PhotoFrame = PhotoFrame.NONE,
        filter: PhotoFilter = PhotoFilter.NONE,
    ) = Photo("photo-$n", day, Clock.at(13, 0), "village-v1", "Plaza", festival, people, frame, filter)

    private fun album(vararg photos: Photo, withFiles: Boolean = true) {
        human { it.copy(album = photos.toList(), photosTaken = photos.size) }
        if (withFiles) photos.forEach { files.files[1 to it.id] = png }
    }

    private fun WorldViewModel.openPhotoTab(): PhotoContestTabUi {
        byTheTable().onAction(WorldAction.Use)
        onAction(WorldAction.SelectContestTab(photo = true))
        return assertNotNull(ui.contest?.photo)
    }

    // ---- The tab ------------------------------------------------------------------------------------------------

    @Test
    fun theTabIsThereOnlyOnAPhotoContestDay() = runTest {
        val world = world()
        assertNull(engine.photoContestTab(player.id), "no festival, no photo contest")
        festivalDay("Planting Festival", Clock.at(12, 30))
        world.byTheTable().onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.contest)
        assertNotNull(sheet.photo)
        assertFalse(sheet.photoTab, "the festival's own contest comes first")
        assertEquals("Rice-planting race", sheet.title)

        world.onAction(WorldAction.CloseSheet)
        fake.update { it.copy(tunables = it.tunables.copy(economyEvents = EventFrequency.OFF)) }
        world.onAction(WorldAction.Use)
        assertNotNull(world.ui.contest, "the festival's contest still runs")
        assertNull(world.ui.contest?.photo, "but its photo contest needs the festival's day")
    }

    @Test
    fun switchingTabsKeepsTheSheetOpenAndBackCloses() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        val tab = world.openPhotoTab()
        assertTrue(world.ui.contest?.photoTab == true)
        assertEquals(photoContestRule(engine.tunables.contest.closes), tab.rule)
        assertEquals("Prizes ₱500 · ₱250 · ₱100", tab.prizes)
        world.onAction(WorldAction.SelectContestTab(photo = false))
        assertFalse(world.ui.contest?.photoTab == true)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.contest)
    }

    @Test
    fun theFiestaDoublesThePhotoPrizes() = runTest {
        val world = world()
        festivalDay("Village Fiesta", Clock.at(12, 30))
        assertEquals("Prizes ₱1,000 · ₱500 · ₱200", world.openPhotoTab().prizes)
    }

    @Test
    fun noFestivalPhotoTodaySaysSoAndEnterIsClosed() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        // Yesterday's photo, another festival's and a plain one are not today's festival photos.
        album(
            photoOf(1, day = engine.date.day - 1),
            photoOf(2, festival = "Village Fiesta"),
            photoOf(3, festival = null),
        )
        val tab = world.openPhotoTab()
        assertEquals(emptyList(), tab.rows)
        assertEquals(NO_FESTIVAL_PHOTO, tab.status)
        assertFalse(tab.canEnter)
        assertNull(tab.entered)
        world.onAction(WorldAction.EnterContestPhoto)
        assertTrue(game.sent.none { it is Action.EnterPhoto }, "nothing to send")
    }

    @Test
    fun todaysFestivalPhotosAreListedNewestFirstWithTheFirstPicked() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        album(photoOf(1, people = listOf("pilar", "rudy")), photoOf(2), photoOf(9, festival = null))
        val tab = world.openPhotoTab()
        assertEquals(listOf("photo-2", "photo-1"), tab.rows.map { it.id })
        assertEquals(listOf(true, false), tab.rows.map { it.selected })
        assertEquals("13:00 at the plaza · 0 people", tab.rows[0].details)
        assertEquals("13:00 at the plaza · 2 people", tab.rows[1].details)
        assertTrue(tab.canEnter)
        assertNull(tab.status)
        assertEquals("photo-2", tab.choice)

        world.onAction(WorldAction.SelectContestPhoto("photo-1"))
        assertEquals("photo-1", assertNotNull(world.ui.contest?.photo).choice)
        // The tab keeps the pick when it is left and come back to.
        world.onAction(WorldAction.SelectContestTab(photo = false))
        world.onAction(WorldAction.SelectContestTab(photo = true))
        assertEquals("photo-1", assertNotNull(world.ui.contest?.photo).choice)
    }

    @Test
    fun theThumbnailsComeFromThePhotoFilesAndAMissingFileIsKept() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        album(photoOf(1), photoOf(2), withFiles = false)
        files.files[1 to "photo-1"] = png
        val tab = world.openPhotoTab()
        assertContentEquals(png, tab.files["photo-1"])
        assertTrue(tab.files.has("photo-2"), "read once")
        assertNull(tab.files["photo-2"], "the file is gone")
        assertEquals(setOf("photo-1", "photo-2"), world.ui.photoFiles.files.keys)
    }

    @Test
    fun enterSendsThePickedPhotoAndSaysItIsEntered() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        album(photoOf(1), photoOf(2))
        world.openPhotoTab()
        world.onAction(WorldAction.SelectContestPhoto("photo-1"))
        world.onAction(WorldAction.EnterContestPhoto)
        assertEquals(Action.EnterPhoto("photo-1"), game.sent.last())
        assertEquals("photo-1", engine.photoEntryOf(player.id)?.photoId)
        assertEquals(PHOTO_ENTERED, world.ui.toast?.message)

        val tab = assertNotNull(world.ui.contest?.photo)
        assertEquals(PHOTO_ENTERED, tab.entered)
        assertFalse(tab.canEnter)
        assertNull(tab.status)
        assertEquals(listOf("photo-1"), tab.rows.map { it.id }, "only the entered photo stays")
        assertNull(tab.choice)
        world.onAction(WorldAction.EnterContestPhoto)
        assertEquals(1, game.sent.count { it is Action.EnterPhoto })
    }

    @Test
    fun afterClosingTimeTheTabSaysClosedAndEnterIsDisabled() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(18, 30))
        album(photoOf(1))
        val tab = world.openPhotoTab()
        assertEquals(CONTEST_CLOSED_NOW, tab.status)
        assertFalse(tab.canEnter)
        assertEquals(listOf("photo-1"), tab.rows.map { it.id }, "the photo still shows")
        world.onAction(WorldAction.EnterContestPhoto)
        assertTrue(game.sent.none { it is Action.EnterPhoto })
    }

    @Test
    fun aTyphoonCancelsThePhotoContestToo() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        album(photoOf(1))
        fake.update { it.copy(stormToday = Storm(StormStrength.TYPHOON, it.date, it.date, 40)) }
        val tab = world.openPhotoTab()
        assertEquals(CONTEST_CANCELLED, tab.status)
        assertFalse(tab.canEnter)
    }

    // ---- The results cards --------------------------------------------------------------------------------------

    /** A winning photo entered, the main contest entered on Auto, then the night. */
    private suspend fun TestScope.enterBothAndSleep(): WorldViewModel {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        album(
            photoOf(
                1,
                people = listOf("pilar", "rudy", "mel", "teddy", "carmen"),
                frame = PhotoFrame.FESTIVAL,
                filter = PhotoFilter.SEASON,
            ),
        )
        fake.update { it.copy(villageFund = 50_000) }
        world.byTheTable().onAction(WorldAction.Use)
        world.onAction(WorldAction.AutoContest)
        world.onAction(WorldAction.SelectContestTab(photo = true))
        world.onAction(WorldAction.EnterContestPhoto)
        world.onAction(WorldAction.CloseSheet)
        game.act(Action.Sleep)
        return world
    }

    @Test
    fun theResultsCardsComeInOrderAndEachGoesAway() = runTest {
        val world = enterBothAndSleep()
        assertNotNull(world.ui.night)
        assertNotNull(world.ui.contestResults, "the festival's own results first")
        val card = assertNotNull(world.ui.photoContestResults)
        assertEquals(PHOTO_CONTEST_TITLE, card.title)
        assertEquals("Planting Festival", card.festival)
        assertTrue(card.top.any { it.name == "Mika" }, "Mika enters every photo contest")
        assertEquals(photoWinnerLine("anyone", yours = true), card.headline)
        assertTrue(card.top.first().you)

        world.onAction(WorldAction.DismissNight)
        assertNotNull(world.ui.contestResults)
        assertNotNull(world.ui.photoContestResults, "after the summary")
        world.onAction(WorldAction.Moved(Tile(1, 3)))
        assertNull(world.ui.contestResults, "the first step puts the main results away")
        assertNotNull(world.ui.photoContestResults, "the photo results wait their turn")
        world.onAction(WorldAction.Moved(Tile(1, 2)))
        assertNull(world.ui.photoContestResults)
        assertNotNull(world.ui.morning, "the morning card waits for the next step")
        world.onAction(WorldAction.Moved(Tile(1, 1)))
        assertNull(world.ui.morning)
    }

    @Test
    fun theOkDismissesThePhotoResultsOnItsOwn() = runTest {
        val world = enterBothAndSleep()
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissContestResults)
        assertNotNull(world.ui.photoContestResults)
        world.onAction(WorldAction.DismissPhotoContestResults)
        assertNull(world.ui.photoContestResults)
    }

    @Test
    fun theWinningPhotoPaysAndTheNightSummaryNamesThePrize() = runTest {
        val world = enterBothAndSleep()
        val night = assertNotNull(world.ui.night)
        val line = night.today.single { it.label == PHOTO_PRIZE_LINE }
        assertEquals(500L, line.amount)
        assertEquals(photoPlaceLine(1, 500), assertNotNull(world.ui.photoContestResults).you)
        // Every line is one of the day's flows: the prize is not counted twice.
        assertEquals(night.total.amount, night.moneyLines.sumOf { it.amount ?: 0L })
    }

    @Test
    fun noPhotoEntryNoPhotoCard() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        game.act(Action.Sleep)
        assertNull(world.ui.photoContestResults)
    }

    @Test
    fun theCardNamesMikaAsWinnerAndYourPlace() {
        val result = ContestResult(
            festival = "Village Fiesta",
            contest = "Photo contest",
            organiser = "mika",
            ranking = listOf(
                ContestPlace("mika", "Mika", 72, 1),
                ContestPlace("p1", "Juan", 60, 2, 250, 2),
                ContestPlace("b", "Ben", 55, 3, 100, 1),
                ContestPlace("c", "Cora", 40, 4),
            ),
        )
        val card = assertNotNull(photoContestResultsCard(result, "p1"))
        assertEquals("Mika's photo won the photo contest.", card.headline)
        assertEquals("Your photo placed 2nd · ₱250", card.you)
        assertEquals("+2 reputation", card.reputation)
        assertEquals(listOf("Icon/Ribbon first", "Icon/Ribbon second", "Icon/Ribbon third"), card.top.map { it.ribbon })
        assertEquals(listOf("Mika", "Juan", "Ben"), card.top.map { it.name })
        assertEquals(listOf(false, true, false), card.top.map { it.you })

        val fourth = assertNotNull(photoContestResultsCard(result, "c"))
        assertEquals("Your photo didn't place this time.", fourth.you)
        assertNull(fourth.reputation)
        assertNull(photoContestResultsCard(result, "nobody"))
    }

    private companion object {
        val BY_THE_TABLE = Tile(18, 1)
    }
}
