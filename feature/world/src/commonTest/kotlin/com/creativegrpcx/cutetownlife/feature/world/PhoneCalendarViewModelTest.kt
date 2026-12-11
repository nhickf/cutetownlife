package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.BoardOrder
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Loan
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.landTax
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

/** The phone's Calendar app (CTL-822, D-301). */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneCalendarViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.calendar get() = (state.value.phone as PhoneSheet.CalendarApp).calendar

    private val WorldViewModel.home get() = (state.value.phone as PhoneSheet.Home).home

    private fun state(change: (GameState) -> GameState) = game.update(change)

    private fun human(change: (Player) -> Player) =
        state { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }

    private val humanId get() = game.game.value!!.state.players.first { it.human }.id

    private fun WorldViewModel.openCalendar() {
        onAction(WorldAction.OpenPhone)
        onAction(WorldAction.OpenPhoneApp(PhoneApp.Calendar))
    }

    private fun PhoneCalendar.marksOn(dayOfSeason: Int) = days[dayOfSeason - 1].marks

    @Test
    fun aSeasonsMarkersTwoFestivalsTwoPaydaysAndAStorm() = runTest {
        val world = world()
        // Rainy 9 (day 37); a typhoon announced last night lands on Rainy 11.
        state { s ->
            s.copy(date = GameDate(37), storms = listOf(Storm(StormStrength.TYPHOON, GameDate(39), GameDate(36), 40)))
        }
        world.openCalendar()
        val calendar = world.calendar
        assertEquals("Rainy · Year 1", calendar.title)
        assertEquals(listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"), calendar.weekdays)
        assertEquals(28, calendar.days.size)
        assertEquals((1..28).toList(), calendar.days.map { it.number })

        val marked = calendar.days.filter { it.marks.isNotEmpty() }.associate { it.number to it.marks }
        assertEquals(
            mapOf(
                // Raf's birthday is Rainy 1 (CTL-897).
                1 to listOf(CalendarMark.Birthday),
                3 to listOf(CalendarMark.Festival),
                // Mel's birthday is Rainy 11 too (CTL-864): the storm first.
                11 to listOf(CalendarMark.Storm, CalendarMark.Birthday),
                // Iris's (14) and Ben's (21) since CTL-920.
                14 to listOf(CalendarMark.Birthday),
                15 to listOf(CalendarMark.Payday),
                18 to listOf(CalendarMark.Festival),
                21 to listOf(CalendarMark.Birthday),
                28 to listOf(CalendarMark.Payday),
            ),
            marked,
        )
        // CTL-904: the wedding's mark joins the legend only once a wedding day is set (WeddingViewModelTest).
        // CTL-999: the fair's mark joins it only from Town (RegionalFairViewModelTest).
        assertEquals(
            CalendarMark.entries - CalendarMark.Wedding - CalendarMark.Arrival - CalendarMark.Fair,
            calendar.legend,
        )

        // Past days shaded, today outlined and selected when the app opens.
        assertTrue(calendar.days.take(8).all { it.past })
        assertFalse(calendar.days[8].past)
        assertTrue(calendar.days[8].today)
        assertTrue(calendar.days[8].selected)
        assertEquals("Rainy 9 · Tue · today", calendar.detail?.header)
        assertEquals(CALENDAR_EMPTY_DAY, calendar.detail?.empty)
        assertEquals("Next payday: Rainy 15 · in 6 days", calendar.nextPayday)

        world.onAction(WorldAction.SelectCalendarDay(39))
        val detail = world.calendar.detail!!
        assertEquals("Rainy 11 · Thu · in 2 days", detail.header)
        assertEquals(
            listOf(
                CalendarEntryUi(CalendarEntryKind.Birthday, "Mel's birthday"),
                CalendarEntryUi(CalendarEntryKind.Storm, "Typhoon · level 2 · harvest before it lands"),
            ),
            detail.entries,
        )
        assertTrue(world.calendar.days[10].selected)
        assertFalse(world.calendar.days[8].selected)

        world.onAction(WorldAction.SelectCalendarDay(46))
        assertEquals(
            listOf(
                CalendarEntryUi(
                    CalendarEntryKind.Festival,
                    "Rainy Day Bazaar",
                    "Best catch at the cooperative, 12:00 to 18:00 · more shoppers at the stalls\n" +
                        "Rent a festival stall from 12:00",
                ),
            ),
            world.calendar.detail!!.entries,
        )
    }

    @Test
    fun aStormOnAPaydayShowsBothMarkersStormFirst() = runTest {
        val world = world()
        state { s ->
            s.copy(date = GameDate(10), storms = listOf(Storm(StormStrength.STORM, GameDate(15), GameDate(9), 10)))
        }
        world.openCalendar()
        assertEquals(listOf(CalendarMark.Storm, CalendarMark.Payday), world.calendar.marksOn(15))
        world.onAction(WorldAction.SelectCalendarDay(15))
        assertEquals(
            listOf(
                CalendarEntryUi(CalendarEntryKind.Payday, "Payday · more shoppers at the stalls"),
                CalendarEntryUi(CalendarEntryKind.Storm, "Storm · level 1 · harvest before it lands"),
            ),
            world.calendar.detail!!.entries,
        )
    }

    @Test
    fun noFestivalMarkersWithEconomyEventsOff() = runTest {
        val world = world()
        state { s -> s.copy(date = GameDate(29), tunables = s.tunables.copy(economyEvents = EventFrequency.OFF)) }
        world.openCalendar()
        assertEquals(emptyList(), world.calendar.marksOn(3))
        assertEquals(listOf(CalendarMark.Payday), world.calendar.marksOn(15))
    }

    @Test
    fun theLandTaxEntryOnDay28() = runTest {
        val world = world()
        state { s -> s.copy(date = GameDate(50), storms = emptyList()) }
        val tax = game.game.value!!.state.let { s -> s.landTax(s.players.first { it.human }) }
        assertTrue(tax > 0)
        world.openCalendar()
        world.onAction(WorldAction.SelectCalendarDay(56))
        assertEquals(
            listOf(
                CalendarEntryUi(CalendarEntryKind.Payday, "Payday · more shoppers at the stalls"),
                CalendarEntryUi(
                    CalendarEntryKind.LandTax,
                    "Land tax that night · ${pesos(tax)}",
                    "From your property's value",
                ),
            ),
            world.calendar.detail!!.entries,
        )
        assertEquals(listOf(CalendarMark.Payday), world.calendar.marksOn(28))

        // On the night itself it says tonight, and the payday line says so.
        state { s -> s.copy(date = GameDate(56)) }
        val today = world.calendar.detail!!
        assertEquals("Rainy 28 · Sun · today", today.header)
        assertEquals("Land tax tonight · ${pesos(tax)}", today.entries[1].title)
        assertEquals("Payday today", world.calendar.nextPayday)
        // No land tax on other days.
        world.onAction(WorldAction.SelectCalendarDay(55))
        assertTrue(world.calendar.detail!!.entries.none { it.kind == CalendarEntryKind.LandTax })
    }

    @Test
    fun theBadgeCountsTodaysEntries() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        val badge = { world.home.tiles.first { it.app == PhoneApp.Calendar }.badge }
        assertEquals("1", badge(), "Dry 1 is Joel's birthday (CTL-864)")
        state { s -> s.copy(date = GameDate(2), storms = emptyList()) }
        assertNull(badge(), "Dry 2 has nothing on it")

        // Dry 28: a payday and the land tax; a board order of the player's ends tonight too.
        state { s ->
            s.copy(
                date = GameDate(28),
                storms = emptyList(),
                board = listOf(BoardOrder(1, humanId, OrderSide.SELL, "tomato", 20, 60, lastDay = 28)),
            )
        }
        assertEquals("3", badge())
        assertEquals(PhoneApp.Calendar, world.home.tiles[1].app)
    }

    @Test
    fun theDayDetailListsThePlayersOwnDeadlines() = runTest {
        val world = world()
        state { s ->
            s.copy(
                date = GameDate(2),
                storms = emptyList(),
                board = listOf(
                    BoardOrder(1, humanId, OrderSide.BUY, "cabbage", 10, 40, lastDay = 5),
                    BoardOrder(2, "someone-else", OrderSide.SELL, "tomato", 5, 60, lastDay = 5),
                ),
                contracts = listOf(
                    Contract(
                        id = 1,
                        offeredBy = "vendor",
                        side = OrderSide.BUY,
                        itemId = "tomato",
                        kgPerDay = 4,
                        price = 60,
                        days = 7,
                        startsIn = 2,
                        offeredOn = 1,
                        signedBy = humanId,
                        firstDay = 3,
                    ),
                ),
            )
        }
        // Four payments left: tonight's (Dry 2) is the first, the last on Dry 5.
        human { it.copy(loan = Loan(1_000, 38, paymentsLeft = 4, days = 28)) }
        world.openCalendar()
        world.onAction(WorldAction.SelectCalendarDay(5))
        assertEquals(
            listOf(
                // Dry 5 is Rosa's birthday (CTL-920: present).
                CalendarEntryUi(CalendarEntryKind.Birthday, "Rosa's birthday", null),
                CalendarEntryUi(
                    CalendarEntryKind.Order,
                    "Board order ends · Buying 10 kg Cabbage",
                    "Comes down that night",
                ),
                CalendarEntryUi(
                    CalendarEntryKind.Loan,
                    "Loan's last payment · ₱38",
                    "Then the loan is paid off",
                ),
            ),
            world.calendar.detail!!.entries,
        )
        world.onAction(WorldAction.SelectCalendarDay(9))
        assertEquals(
            listOf(
                CalendarEntryUi(CalendarEntryKind.Contract, "Contract's last delivery · Selling 4 kg Tomato a night"),
            ),
            world.calendar.detail!!.entries,
        )
        assertEquals("Dry 9 · Tue · in 7 days", world.calendar.detail!!.header)
    }

    @Test
    fun pagingRunsFromThisSeasonToThreeOnNeverIntoThePast() = runTest {
        val world = world()
        state { s -> s.copy(date = GameDate(100), storms = emptyList()) } // Cool 16, year 1
        world.openCalendar()
        assertEquals("Cool · Year 1", world.calendar.title)
        assertFalse(world.calendar.canPrevious)
        assertTrue(world.calendar.canNext)

        world.onAction(WorldAction.PageCalendar(-1))
        assertEquals("Cool · Year 1", world.calendar.title, "no paging into the past")

        world.onAction(WorldAction.PageCalendar(1))
        assertEquals("Dry · Year 2", world.calendar.title)
        assertTrue(world.calendar.canPrevious)
        assertTrue(world.calendar.days.none { it.past || it.today })
        assertEquals(113, world.calendar.days.first().day)
        assertTrue(world.calendar.days.first().selected, "another season opens on its first day")
        assertEquals("Dry 1 · Mon · in 13 days", world.calendar.detail?.header)

        world.onAction(WorldAction.PageCalendar(1))
        world.onAction(WorldAction.PageCalendar(1))
        assertEquals("Typhoon · Year 2", world.calendar.title)
        assertFalse(world.calendar.canNext)
        world.onAction(WorldAction.PageCalendar(1))
        assertEquals("Typhoon · Year 2", world.calendar.title, "three seasons on at most")

        world.onAction(WorldAction.PageCalendar(-1))
        world.onAction(WorldAction.PageCalendar(-1))
        world.onAction(WorldAction.PageCalendar(-1))
        assertEquals("Cool · Year 1", world.calendar.title)
        assertTrue(world.calendar.days[15].selected, "back on this season: today again")
    }

    @Test
    fun backGoesToTheHome() = runTest {
        val world = world()
        world.openCalendar()
        world.onAction(WorldAction.Back)
        assertTrue(world.state.value.phone is PhoneSheet.Home)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Calendar))
        world.onAction(WorldAction.PhoneBackToHome)
        assertTrue(world.state.value.phone is PhoneSheet.Home)
    }
}
