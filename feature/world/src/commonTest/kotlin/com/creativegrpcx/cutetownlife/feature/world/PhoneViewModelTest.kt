package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Forecast
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMiddle
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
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

/** The phone's home and the Village Daily (CTL-819, D-202). */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneViewModelTest {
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

    private val WorldViewModel.ui get() = state.value

    private val WorldViewModel.home get() = (ui.phone as PhoneSheet.Home).home

    private val WorldViewModel.paper get() = (ui.phone as PhoneSheet.Paper).paper

    private fun state(change: (GameState) -> GameState) = game.update(change)

    @Test
    fun theButtonOpensTheHomeWithElevenTilesCalendarSecond() = runTest {
        val world = world()
        assertNull(world.ui.phone)
        world.onAction(WorldAction.OpenPhone)

        assertEquals(PhoneApp.entries, world.home.tiles.map { it.app })
        assertEquals(
            listOf(
                "Village Daily",
                "Calendar",
                "Market board",
                "Bank",
                "Map",
                "Messages",
                "Village Guide",
                "People",
                "Notebook",
                "Collection",
                "Camera",
            ),
            world.home.tiles.map { it.app.label },
        )
        // The Notebook is a reporter's (CTL-943): muted until the player takes Nora's job.
        assertEquals(List(8) { false } + true + false + false, world.home.tiles.map { it.muted })
        assertTrue(world.ui.sheetOpen)
        assertNull(world.ui.toast)
        // The title: the season and day, the year, the clock without a leading zero.
        assertEquals("Dry 1 · Year 1 · 5:00", world.home.title)

        world.onAction(WorldAction.OpenPhone)
        assertNull(world.ui.phone, "Tab again closes it")
    }

    @Test
    fun everyAppOpens() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertEquals(emptyList(), PhoneApp.entries.filter { !it.opens })
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        assertNotNull(world.paper)
        assertNull(world.ui.toast)
    }

    @Test
    fun closeAndBackWalkOutOfThePhone() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        assertTrue(world.ui.phone is PhoneSheet.Paper)

        world.onAction(WorldAction.PhoneBackToHome)
        assertTrue(world.ui.phone is PhoneSheet.Home)

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        world.onAction(WorldAction.Back)
        assertTrue(world.ui.phone is PhoneSheet.Home, "Esc on the paper goes home first")
        world.onAction(WorldAction.Back)
        assertNull(world.ui.phone, "then closes")
        assertNull(world.ui.pause)

        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.phone, "Close shuts it from the paper too")
    }

    private fun stormOnDay5() = state { s ->
        s.copy(
            date = GameDate(5),
            storms = listOf(Storm(StormStrength.TYPHOON, GameDate(8), GameDate(4), 40)),
        )
    }

    @Test
    fun aStormWarningOnTheHomeAndInThePaper() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertEquals("Nothing new today.", world.home.empty)

        stormOnDay5()
        val warning = StormWarningUi("Storm warning · level 2", "Lands on Dry 8. Harvest before then.")
        assertEquals(listOf(warning), world.home.storms)
        assertNull(world.home.empty)

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        assertEquals(listOf(warning), world.paper.storms)
    }

    @Test
    fun stormLevelsFollowTheStrength() = runTest {
        val world = world()
        state { s ->
            s.copy(
                date = GameDate(5),
                storms = listOf(
                    Storm(StormStrength.STORM, GameDate(6), GameDate(4), 10),
                    Storm(StormStrength.SUPER_TYPHOON, GameDate(9), GameDate(4), 60),
                ),
            )
        }
        world.onAction(WorldAction.OpenPhone)
        assertEquals(
            listOf("Storm warning · level 1", "Storm warning · level 3"),
            world.home.storms.map { it.title },
        )
    }

    @Test
    fun theWeatherTomorrow() = runTest {
        val world = world()
        state { s -> s.copy(forecast = listOf(Forecast(s.date.next(), Weather.RAIN))) }
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        assertEquals(
            WeatherTomorrow(WeatherIcon.Rain, "Rain all day · crops get watered for free"),
            world.paper.weather,
        )

        state { s -> s.copy(forecast = listOf(Forecast(s.date.next(), Weather.CLEAR))) }
        assertEquals(WeatherTomorrow(WeatherIcon.Clear, "Clear"), world.paper.weather)

        state { s -> s.copy(forecast = emptyList()) }
        assertNull(world.paper.weather, "no forecast, no section")
    }

    @Test
    fun theMarketShowsTodaysMiddlesAndTheChange() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        val rows = world.paper.market
        assertTrue(rows.isNotEmpty())
        assertTrue(rows.any { it.itemId == ItemIds.TOMATO } && rows.none { it.itemId == ItemIds.PORK })
        assertTrue(rows.all { it.change == null && it.move == PriceMove.Flat }, "no yesterday, no change")

        val s = game.game.value!!.state
        val tomato = s.wholesaleMiddle(ItemIds.TOMATO)
        val cabbage = s.wholesaleMiddle(ItemIds.CABBAGE)
        val rice = s.wholesaleMiddle(ItemIds.RICE)
        state {
            it.copy(
                middleHistory = mapOf(
                    ItemIds.TOMATO to listOf(tomato - 2, tomato),
                    ItemIds.CABBAGE to listOf(cabbage + 3, cabbage),
                    ItemIds.RICE to listOf(rice, rice),
                ),
            )
        }
        val now = world.paper.market.associateBy { it.itemId }
        val tomatoRow = now.getValue(ItemIds.TOMATO)
        assertEquals("₱$tomato", tomatoRow.price)
        assertEquals("+₱2", tomatoRow.change)
        assertEquals(PriceMove.Up, tomatoRow.move)
        assertEquals("−₱3", now.getValue(ItemIds.CABBAGE).change)
        assertEquals(PriceMove.Down, now.getValue(ItemIds.CABBAGE).move)
        assertEquals("±₱0", now.getValue(ItemIds.RICE).change)
        assertEquals(PriceMove.Flat, now.getValue(ItemIds.RICE).move)
        assertNull(now.values.first { it.itemId !in setOf(ItemIds.TOMATO, ItemIds.CABBAGE, ItemIds.RICE) }.change)
    }

    @Test
    fun theNewsHasTheFestival() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        // CTL-821: the doc's calendar, by name.
        assertEquals(listOf("Summer Fruit Fair on Dry 10"), world.paper.news)
        assertNull(world.paper.newsEmpty)

        state { it.copy(date = GameDate(10)) }
        assertEquals(listOf("Summer Fruit Fair today: more shoppers in the village"), world.paper.news)

        state { it.copy(date = GameDate(11)) }
        assertEquals(listOf("Village Fiesta on Dry 22"), world.paper.news)

        // After the season's last festival, none until the next season.
        state { it.copy(date = GameDate(23)) }
        assertEquals("No news today.", world.paper.newsEmpty)
        assertEquals(emptyList(), world.paper.news)
    }

    @Test
    fun theNewBadgeAndTheGlowClearWhenThePaperIsReadAndReturnTheNextMorning() = runTest {
        val world = world()
        assertTrue(world.ui.phoneGlow)
        world.onAction(WorldAction.OpenPhone)
        assertEquals("NEW", world.home.tiles.first().badge)
        // The Village Guide has its own NEW for day 1's unread tips (CTL-857), and the Calendar counts Joel's birthday
        // on Dry 1 (CTL-864); no other tile has a badge.
        assertNull(
            world.home.tiles.drop(1).filter {
                it.app != PhoneApp.VillageGuide && it.app != PhoneApp.Calendar
            }.firstNotNullOfOrNull { it.badge },
        )

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        assertEquals(false, world.ui.phoneGlow)
        world.onAction(WorldAction.PhoneBackToHome)
        assertNull(world.home.tiles.first().badge)

        world.onAction(WorldAction.CloseSheet)
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        assertEquals(GameDate(2), game.game.value!!.state.date)
        assertTrue(world.ui.phoneGlow, "a new paper is out")
        world.onAction(WorldAction.OpenPhone)
        assertEquals("NEW", world.home.tiles.first().badge)
    }
}
