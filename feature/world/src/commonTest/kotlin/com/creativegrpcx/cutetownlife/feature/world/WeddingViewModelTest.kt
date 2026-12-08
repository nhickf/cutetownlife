package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Engagement
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Partner
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.WeddingPlace
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.weddingScene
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

/**
 * The wedding on screen (CTL-904, D-1303): the sheet that sets the day, the Calendar's heart and the phone's line, the
 * Wedding verb on the day, the scene with its guests, and the HoldWedding after it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WeddingViewModelTest {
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

    @BeforeTest
    fun openTheSlot() = runTest {
        fake.open(1)
        human { it.copy(cash = 20_000, stamina = 500) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state
    private val today get() = engine.date.day

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun hold(itemId: String, count: Long = 1) =
        human { it.copy(inventory = it.inventory.add(itemId, count, engine.date, Quality.NORMAL)) }

    private fun engagedToIvy(ring: RingTier = RingTier.SIMPLE, day: Int? = null, place: WeddingPlace? = null) = human {
        it.copy(
            partner = Partner("ivy", engine.date),
            engaged = Engagement("ivy", ring, engine.date, day?.let(::GameDate), place),
        )
    }

    private suspend fun at(clock: Clock) {
        fake.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    private suspend fun TestScope.talkingToIvy(): WorldViewModel {
        at(Clock.at(8, 30))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(8, 2)))
        world.onAction(WorldAction.Use)
        assertEquals("ivy", world.ui.talk?.villagerId, "the talk box is open with Ivy")
        game.sent.clear()
        return world
    }

    private suspend fun TestScope.sheetOpen(): WorldViewModel {
        val world = talkingToIvy()
        world.onAction(WorldAction.OpenWedding)
        assertNotNull(world.ui.weddingSheet)
        return world
    }

    private val WorldViewModel.sheet get() = assertNotNull(ui.weddingSheet)

    /** Pages the open sheet to the season that holds [day]. */
    private fun WorldViewModel.show(day: Int) {
        val page = engine.weddingPageOf(day)
        while (sheet.page < page) onAction(WorldAction.PageWedding(1))
        while (sheet.page > page) onAction(WorldAction.PageWedding(-1))
    }

    private fun WorldViewModel.cell(day: Int): WeddingDayUi {
        show(day)
        return sheet.days.first { it.day == day }
    }

    private fun firstDayFrom(from: Int, test: (Int) -> Boolean) =
        (from..from + 4 * GameDate.DAYS_PER_SEASON).first(test)

    // The Wedding button.

    @Test
    fun weddingSitsBesideDateOnlyWhileEngaged() = runTest {
        human { it.copy(partner = Partner("ivy", engine.date)) }
        val dating = talkingToIvy()
        assertEquals("Date", dating.ui.talk?.date)
        assertNull(dating.ui.talk?.wedding, "dating: no Wedding yet")
        dating.onAction(WorldAction.OpenWedding)
        assertNull(dating.ui.weddingSheet)

        engagedToIvy()
        assertEquals("Wedding", dating.ui.talk?.wedding)
        assertEquals("Date", dating.ui.talk?.date, "the date stays")
        dating.onAction(WorldAction.OpenWedding)
        assertNotNull(dating.ui.weddingSheet)
        dating.onAction(WorldAction.CloseWedding)
        assertNull(dating.ui.weddingSheet)
        assertNotNull(dating.ui.talk)
    }

    @Test
    fun backClosesTheSheetThenTheTalkBox() = runTest {
        engagedToIvy()
        val world = sheetOpen()
        world.onAction(WorldAction.Back)
        assertNull(world.ui.weddingSheet)
        assertNotNull(world.ui.talk)
    }

    // The sheet's days.

    @Test
    fun theSheetOpensOnTheEarliestAllowedDayAtThePlaza() = runTest {
        engagedToIvy()
        val world = sheetOpen()
        val sheet = world.sheet
        assertEquals("Your wedding with Ivy", sheet.title)
        assertEquals(listOf("The plaza", "The Village Hall"), sheet.places.map { it.label })
        assertEquals(WeddingPlace.PLAZA, sheet.place)
        assertEquals(engine.earliestWeddingDay(player, "ivy"), sheet.selected)
        assertTrue(sheet.selected!! >= today + 7)
        assertEquals(28, sheet.days.size)
        assertEquals(listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"), sheet.weekdays)
        assertFalse(sheet.canPrevious)
        assertTrue(sheet.canNext)
    }

    @Test
    fun daysBeforeTheLeadAreDimmedWithWhy() = runTest {
        engagedToIvy()
        val world = sheetOpen()
        val tooSoon = world.cell(today + 6)
        assertFalse(tooSoon.allowed)
        assertEquals("Too soon: from ${GameDate(today + 7).dayLabel}", tooSoon.why)
        assertFalse(world.cell(today).allowed)
        // The lead's day itself is open unless the calendar refuses it.
        val lead = world.cell(today + 7)
        assertEquals(engine.weddingDayWhy(player, "ivy", today + 7) == null, lead.allowed)

        // A tap on a dimmed day shows why and leaves the picked day.
        val picked = world.sheet.selected
        world.onAction(WorldAction.SelectWeddingDay(today + 6))
        assertEquals("Too soon: from ${GameDate(today + 7).dayLabel}", world.sheet.note)
        assertEquals(picked, world.sheet.selected)
    }

    @Test
    fun aFestivalDayIsDimmedWithItsName() = runTest {
        engagedToIvy()
        val world = sheetOpen()
        val day = firstDayFrom(today + 7) { Calendar.festivalOn(GameDate(it)) != null }
        val festival = checkNotNull(Calendar.festivalOn(GameDate(day)))
        val cell = world.cell(day)
        assertFalse(cell.allowed)
        assertEquals("Festival: ${festival.name}", cell.why)
        world.onAction(WorldAction.SelectWeddingDay(day))
        assertEquals("Festival: ${festival.name}", world.sheet.note)
    }

    @Test
    fun thePartnersBirthdayIsDimmed() = runTest {
        engagedToIvy()
        val world = sheetOpen()
        val birthday = checkNotNull(Villagers.byId("ivy")).birthday
        val day = firstDayFrom(today + 7) { birthday.matches(GameDate(it)) }
        val cell = world.cell(day)
        assertFalse(cell.allowed)
        assertEquals("Ivy's birthday", cell.why)
    }

    @Test
    fun anotherPlayersWeddingDayIsTaken() = runTest {
        engagedToIvy()
        val day = firstDayFrom(today + 7) { engine.weddingDayWhy(player, "ivy", it) == null }
        fake.update { s ->
            val rival = s.players.first { it.human }.copy(
                id = "rival",
                human = false,
                engaged = Engagement("dante", RingTier.SIMPLE, s.date, GameDate(day), WeddingPlace.PLAZA),
            )
            s.copy(players = s.players + rival)
        }
        val world = sheetOpen()
        val cell = world.cell(day)
        assertFalse(cell.allowed)
        assertEquals("Another wedding that day", cell.why)
        assertTrue(world.cell(day + 1).allowed || engine.weddingDayWhy(player, "ivy", day + 1) != null)
    }

    @Test
    fun anAllowedDayTapIsPickedAndTheGridPagesToThreeSeasonsOn() = runTest {
        engagedToIvy()
        val world = sheetOpen()
        val later = firstDayFrom(today + 20) { engine.weddingDayWhy(player, "ivy", it) == null }
        world.onAction(WorldAction.SelectWeddingDay(later))
        assertEquals(later, world.sheet.selected)
        assertNull(world.sheet.note)
        assertEquals("Set · ${GameDate(later).dayLabel}, plaza", world.sheet.button)

        repeat(5) { world.onAction(WorldAction.PageWedding(1)) }
        assertEquals(3, world.sheet.page, "up to three seasons on")
        assertFalse(world.sheet.canNext)
        repeat(5) { world.onAction(WorldAction.PageWedding(-1)) }
        assertEquals(0, world.sheet.page)
    }

    // The bands, the button and the sent action.

    @Test
    fun theBandsLineAndTheButtonsReasonFollowTheBag() = runTest {
        engagedToIvy()
        val world = sheetOpen()
        assertEquals(BANDS_MISSING, world.sheet.bands)
        assertEquals("Make or order the bands at Ramon's forge", world.sheet.bands)
        assertEquals(WEDDING_NEEDS_BANDS, world.sheet.blocked)
        world.onAction(WorldAction.SetWedding)
        assertTrue(game.sent.isEmpty(), "nothing is sent while Disabled")
        assertEquals(WEDDING_NEEDS_BANDS, world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)

        hold(ItemIds.WEDDING_BANDS)
        assertEquals(BANDS_IN_BAG, world.sheet.bands)
        assertEquals("Bands: in bag", world.sheet.bands)
        assertNull(world.sheet.blocked)
    }

    @Test
    fun aDimmedDayBlocksTheButtonWithItsWhy() = runTest {
        engagedToIvy()
        hold(ItemIds.WEDDING_BANDS)
        val world = sheetOpen()
        world.cell(today + 3)
        // A dimmed day can't be picked: the button keeps the earlier pick.
        world.onAction(WorldAction.SelectWeddingDay(today + 3))
        assertNull(world.sheet.blocked)
        assertEquals(engine.earliestWeddingDay(player, "ivy"), world.sheet.selected)
    }

    @Test
    fun setSendsSetWeddingDayToastsAndTheSheetReopensOnTheSetDay() = runTest {
        engagedToIvy()
        hold(ItemIds.WEDDING_BANDS)
        val world = sheetOpen()
        val day = checkNotNull(world.sheet.selected)
        assertEquals("Set · ${GameDate(day).dayLabel}, plaza", world.sheet.button)
        world.onAction(WorldAction.ChooseWeddingPlace(WeddingPlace.VILLAGE_HALL))
        assertEquals(WeddingPlace.VILLAGE_HALL, world.sheet.place)
        assertEquals("Set · ${GameDate(day).dayLabel}, Village Hall", world.sheet.button)
        world.onAction(WorldAction.SetWedding)

        assertEquals(listOf<Action>(Action.SetWeddingDay(GameDate(day), WeddingPlace.VILLAGE_HALL)), game.sent)
        assertEquals(GameDate(day), player.engaged?.day)
        assertEquals(WeddingPlace.VILLAGE_HALL, player.engaged?.place)
        assertEquals("Wedding set: ${GameDate(day).dayLabel}, Village Hall", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertNull(world.ui.weddingSheet)
        assertNotNull(world.ui.talk)

        // Moving it: the sheet starts on the set day and place; nothing to change yet.
        world.onAction(WorldAction.OpenWedding)
        assertEquals(day, world.sheet.selected)
        assertEquals(WeddingPlace.VILLAGE_HALL, world.sheet.place)
        assertEquals(WEDDING_ALREADY_SET, world.sheet.blocked)
        assertTrue(world.cell(day).set)
        world.onAction(WorldAction.ChooseWeddingPlace(WeddingPlace.PLAZA))
        assertNull(world.sheet.blocked)
    }

    // The Calendar and the phone.

    @Test
    fun theCalendarMarksTheWeddingDayFirstAfterTheStorm() = runTest {
        // Day 15 is a payday too: the heart comes before it.
        engagedToIvy(day = 15, place = WeddingPlace.PLAZA)
        assertEquals(listOf(CalendarMark.Wedding, CalendarMark.Payday), engine.calendarMarks(GameDate(15), player))
        assertEquals("Icon/Heart", CalendarMark.Wedding.sprite)
        assertEquals(listOf(CalendarMark.Payday), engine.calendarMarks(GameDate(15)), "nobody else's")
        val calendar = engine.phoneCalendar(player, 0, 15)
        val cell = calendar.days.first { it.day == 15 }
        assertEquals(listOf(CalendarMark.Wedding, CalendarMark.Payday), cell.marks)
        assertTrue(CalendarMark.Wedding in calendar.legend)
        assertEquals(
            CalendarEntryKind.Wedding to "Your wedding with Ivy · 10:00, plaza",
            calendar.detail?.entries?.first()?.let { it.kind to it.title },
        )
        assertTrue(engine.calendarMarks(GameDate(16), player).none { it == CalendarMark.Wedding })
    }

    @Test
    fun theDetailNamesTheVillageHallToo() = runTest {
        engagedToIvy(day = 20, place = WeddingPlace.VILLAGE_HALL)
        val entry = engine.calendarEntries(player, GameDate(20)).first { it.kind == CalendarEntryKind.Wedding }
        assertEquals("Your wedding with Ivy · 10:00, Village Hall", entry.title)
        assertTrue(engine.calendarEntries(player, GameDate(21)).none { it.kind == CalendarEntryKind.Wedding })
    }

    @Test
    fun theTodayCardNamesTheWeddingOnTheDayFirst() = runTest {
        engagedToIvy(day = today, place = WeddingPlace.PLAZA)
        assertEquals("Your wedding with Ivy today · 10:00, plaza", engine.villageToday(player).first())
        engagedToIvy(day = today + 1, place = WeddingPlace.PLAZA)
        assertTrue(engine.villageToday(player).none { it.startsWith("Your wedding") })
    }

    // The day: the verb, the scene, HoldWedding.

    private val plazaTile = Tile(7, 4)

    private suspend fun TestScope.onTheDay(
        clock: Clock = Clock.at(10, 0),
        place: WeddingPlace = WeddingPlace.PLAZA,
        ring: RingTier = RingTier.SIMPLE,
        tile: Tile = plazaTile,
    ): WorldViewModel {
        engagedToIvy(ring, today, place)
        at(clock)
        val world = world()
        world.onAction(WorldAction.Moved(tile))
        return world
    }

    @Test
    fun theVerbIsWeddingAtThePlazaInTheHours() = runTest {
        val world = onTheDay()
        // It wins over the stall that stands on the plaza.
        assertEquals(Verb.Wedding, world.ui.inReach?.verb)
        assertNull(world.ui.inReach?.blocked)
        assertEquals("Wedding", world.ui.inReach?.verb?.label)
        world.onAction(WorldAction.Moved(Tile(8, 4)))
        assertEquals(Verb.Wedding, world.ui.inReach?.verb)
    }

    @Test
    fun beforeTenItIsDisabledFromTen() = runTest {
        val world = onTheDay(clock = Clock.at(9, 30))
        assertEquals(Verb.Wedding, world.ui.inReach?.verb)
        assertEquals("From 10:00", world.ui.inReach?.blocked?.label)
        world.onAction(WorldAction.Use)
        assertNull(world.ui.heartScene, "a Disabled button starts nothing")
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun noButtonFromTwelveAtTheOtherPlaceOrOnAnotherDay() = runTest {
        val late = onTheDay(clock = Clock.at(12, 0))
        assertTrue(late.ui.inReach?.verb != Verb.Wedding, "from 12:00 the wedding is over")

        val elsewhere = onTheDay(tile = Tile(1, 1))
        assertTrue(elsewhere.ui.inReach?.verb != Verb.Wedding, "not at the plaza")

        val hall = onTheDay(place = WeddingPlace.VILLAGE_HALL)
        assertTrue(hall.ui.inReach?.verb != Verb.Wedding, "the plaza isn't the Village Hall")

        engagedToIvy(day = today + 1, place = WeddingPlace.PLAZA)
        val tomorrow = world()
        tomorrow.onAction(WorldAction.Moved(Tile(8, 4)))
        assertTrue(tomorrow.ui.inReach?.verb != Verb.Wedding, "not on another day")
    }

    @Test
    fun theVillageHallsWholeRoomIsThePlace() = runTest {
        engagedToIvy(day = today, place = WeddingPlace.VILLAGE_HALL)
        val hall = TiledMap.parse("village-hall", TestMaps.read("files/maps/village-hall.tmj").decodeToString())
        val village = TiledMap.parse("village-v1", TestMaps.read("files/maps/village-v1.tmj").decodeToString())
        at(Clock.at(9, 0))
        assertEquals("From 10:00", engine.weddingVerb(player, hall, Tile(3, 3))?.blocked?.label)
        at(Clock.at(10, 30))
        for (tile in listOf(Tile(0, 0), Tile(3, 3), Tile(7, 5))) {
            assertEquals(Verb.Wedding, engine.weddingVerb(player, hall, tile)?.verb, "hall tile $tile")
        }
        assertNull(engine.weddingVerb(player, village, plazaTile), "the plaza isn't the hall")
        at(Clock.at(12, 0))
        assertNull(engine.weddingVerb(player, hall, Tile(3, 3)), "over at 12:00")
    }

    @Test
    fun theSceneIsTheWeddingWithTwelveGuestsOnOpenTiles() = runTest {
        hold(ItemIds.WEDDING_BANDS)
        val world = onTheDay()
        game.sent.clear()
        world.onAction(WorldAction.Use)

        val scene = assertNotNull(world.ui.heartScene)
        assertEquals(WeddingPlace.PLAZA, scene.wedding)
        assertEquals(weddingScene("ivy", WeddingPlace.PLAZA, RingTier.SIMPLE, 12), scene.scene)
        assertTrue("12 guests" in scene.scene.setting)
        assertEquals("Ivy", scene.name)
        assertTrue(world.ui.holdsWalking)
        assertTrue(game.sent.isEmpty(), "nothing is sent until the scene ends")

        assertEquals(12, scene.guests.size)
        val map = checkNotNull(world.ui.map)
        val open = openTiles(map, CollisionGrid.of(map)).toSet()
        assertTrue(scene.guests.all { it.tile in open }, "every guest on open ground")
        assertEquals(12, scene.guests.map { it.tile }.toSet().size, "one guest a tile")
        assertTrue(plazaTile !in scene.guests.map { it.tile }, "not on the player")
        assertTrue(scene.guests.none { it.look == "ivy" || it.look == "pilar" })
    }

    @Test
    fun aFineRingBringsTwentyFourGuests() = runTest {
        hold(ItemIds.WEDDING_BANDS)
        val world = onTheDay(ring = RingTier.FINE)
        world.onAction(WorldAction.Use)
        val scene = assertNotNull(world.ui.heartScene)
        assertEquals(24, scene.guests.size)
        assertTrue("24 guests" in scene.scene.setting)
    }

    @Test
    fun theEndOfTheSceneSendsHoldWeddingAndToastsMarried() = runTest {
        hold(ItemIds.WEDDING_BANDS)
        val world = onTheDay()
        world.onAction(WorldAction.Use)
        game.sent.clear()
        world.onAction(WorldAction.FinishHeartScene(listOf(0)))

        assertEquals(listOf<Action>(Action.HoldWedding(WeddingPlace.PLAZA)), game.sent)
        assertNull(world.ui.heartScene)
        assertEquals(MARRIED_TOAST, world.ui.toast?.message)
        assertEquals("Married! You both wear the wedding bands now.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals("ivy", player.spouse?.villagerId)
        assertNull(player.engaged)
        assertEquals("Married", engine.talkUi(player, "ivy", null, null)?.bond)
    }

    @Test
    fun aRefusalToastsTheEnginesReasonAndLeavingSendsNothing() = runTest {
        hold(ItemIds.WEDDING_BANDS)
        val world = onTheDay()
        world.onAction(WorldAction.Use)
        // The bands go before the last line: the engine says so.
        human { it.copy(inventory = it.inventory.take(ItemIds.WEDDING_BANDS, 1).first) }
        game.sent.clear()
        world.onAction(WorldAction.FinishHeartScene(listOf(0)))
        assertEquals(listOf<Action>(Action.HoldWedding(WeddingPlace.PLAZA)), game.sent)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals("You need the wedding bands. Ramon's forge makes them.", world.ui.toast?.message)
        assertNull(player.spouse)

        hold(ItemIds.WEDDING_BANDS)
        world.onAction(WorldAction.Use)
        assertNotNull(world.ui.heartScene)
        game.sent.clear()
        world.onAction(WorldAction.Back)
        world.onAction(WorldAction.ConfirmLeaveScene(leave = true))
        assertNull(world.ui.heartScene)
        assertTrue(game.sent.isEmpty(), "leaving sends nothing")
        assertNull(player.spouse)
        assertNotNull(player.engaged)
    }
}
