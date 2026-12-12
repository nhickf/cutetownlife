package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.BuildingClosures
import com.creativegrpcx.cutetownlife.core.sim.ClosedBuilding
import com.creativegrpcx.cutetownlife.core.sim.FundEntry
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Post
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.UPKEEP_NONE
import com.creativegrpcx.cutetownlife.core.ui.buildingClosedLine
import com.creativegrpcx.cutetownlife.core.ui.buildingClosedNightLine
import com.creativegrpcx.cutetownlife.core.ui.buildingReopenedLine
import com.creativegrpcx.cutetownlife.core.ui.text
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
 * Building upkeep and closures on screen (CTL-1031, D-1504): the town board's Upkeep section, the Fund board's Upkeep
 * entries, the Chief's desk line, the jobs board's closed Health desk, the Daily's, the night's and Messages' words and
 * the morning toast after a closure.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UpkeepViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    /** A worker on Rainy 7 (day 35, a Sunday), 10:00; a Town with the school and the health center built. */
    @BeforeTest
    fun aTown() = runTest {
        game.newGame(1, NewGame(role = Role.WORKER))
        game.update {
            it.copy(
                date = GameDate(SUNDAY),
                villageFund = 20_000,
                townLevel = TownLevel.TOWN,
                projects = it.projects + TownProject.PUBLIC_SCHOOL + TownProject.HEALTH_CENTER,
            )
        }
        human { it.copy(clock = Clock.at(10, 0), stamina = 500, cash = 5_000) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val engine get() = game.game.value!!.state
    private val player get() = game.game.value!!.player

    private fun human(change: (Player) -> Player) = game.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private fun closeHealthCenter(owed: Long = 500) = game.update {
        it.copy(closedBuildings = mapOf(TownProject.HEALTH_CENTER to ClosedBuilding(since = 28, owed = owed)))
    }

    /** A week's upkeep far above the Fund: ₱50,000 for the health center and the school each. */
    private fun dearUpkeep() = game.update { s ->
        val g = s.tunables.government
        s.copy(
            villageFund = 1_000,
            tunables = s.tunables.copy(
                government = g.copy(town = g.town.copy(upkeep = g.town.upkeep.copy(permillePerWeek = 500))),
            ),
        )
    }

    private fun WorldViewModel.atTheDesk() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
    }

    // ---- The town board ----

    @Test
    fun theTownTabListsEachUpkeepBuildingAndItsWeek() = runTest {
        val world = world()
        world.atTheDesk()
        world.onAction(WorldAction.OpenTownBoard)
        val upkeep = assertNotNull(assertNotNull(world.ui.townBoard).upkeep)
        assertEquals("Upkeep", upkeep.title)
        assertEquals("Every Sunday from the Fund: ₱1,000", upkeep.week)
        assertEquals(
            listOf("Health center" to "₱500 a week", "Public school" to "₱500 a week"),
            upkeep.rows.map { it.name to it.status },
        )
        assertTrue(upkeep.rows.none { it.closed })
        assertNull(upkeep.none)
    }

    @Test
    fun aClosedBuildingSaysWhatItOwes() {
        closeHealthCenter(owed = 1_000)
        val row = engine.upkeepSection()!!.rows.first { it.project == TownProject.HEALTH_CENTER }
        assertEquals("Closed · owes ₱1,000", row.status)
        assertTrue(row.closed)
        assertFalse(engine.upkeepSection()!!.rows.first { it.project == TownProject.PUBLIC_SCHOOL }.closed)
    }

    @Test
    fun theSectionIsATownsAndOnlyWhileUpkeepIsOn() {
        game.update { it.copy(projects = it.projects - TownProject.PUBLIC_SCHOOL - TownProject.HEALTH_CENTER) }
        assertEquals(UPKEEP_NONE, engine.upkeepSection()?.none)
        assertEquals("Every Sunday from the Fund: ₱0", engine.upkeepSection()?.week)
        game.update { it.copy(townLevel = TownLevel.VILLAGE) }
        assertNull(engine.upkeepSection(), "below Town there is no section")
        assertNull(engine.townBoard(player).upkeep)
        game.update { s ->
            val g = s.tunables.government
            s.copy(
                townLevel = TownLevel.TOWN,
                tunables = s.tunables.copy(
                    government = g.copy(town = g.town.copy(upkeep = g.town.upkeep.copy(enabled = false))),
                ),
            )
        }
        assertNull(engine.upkeepSection(), "upkeep off")
    }

    // ---- The Fund board ----

    @Test
    fun theFundBoardsUpkeepLineListsEachPayment() = runTest {
        val entry = FundEntry(SUNDAY, FundLine.UPKEEP, 500, "village", TownProject.HEALTH_CENTER)
        game.update { s ->
            s.copy(
                fundBook = s.fundBook.copy(
                    thisSeason = s.fundBook.thisSeason.copy(
                        firstDay = 29,
                        lines = s.fundBook.thisSeason.lines + (FundLine.UPKEEP to 500L),
                    ),
                    entries = s.fundBook.entries + entry,
                ),
            )
        }
        val board = engine.fundBoard(player, FundBoardView(line = FundLine.UPKEEP))
        assertTrue(board.outLines.any { it.label == "Upkeep" && it.pesos == "₱500" })
        val open = assertNotNull(board.open)
        assertEquals("Upkeep · ₱500", open.title)
        assertEquals(listOf("Rainy 7 · health center · ₱500"), open.entries)
    }

    // ---- The Chief's desk ----

    @Test
    fun theDeskHomeSaysTheUpkeepDueThisSunday() = runTest {
        val id = player.id
        game.update { it.copy(offices = it.offices.copy(chief = Holder.Player(id))) }
        human { it.copy(office = Office(Seat.CHIEF, 112)) }
        val world = world()
        world.atTheDesk()
        world.onAction(WorldAction.OpenChiefDesk)
        assertEquals("Upkeep this Sunday: ₱1,000", world.ui.chiefDesk?.upkeep)
        closeHealthCenter(owed = 1_500)
        assertEquals("Upkeep this Sunday: ₱2,000", world.ui.chiefDesk?.upkeep, "the arrears and the school's week")
        game.update { it.copy(projects = it.projects - TownProject.PUBLIC_SCHOOL - TownProject.HEALTH_CENTER) }
        assertNull(world.ui.chiefDesk?.upkeep, "nothing due")
    }

    // ---- The jobs board ----

    @Test
    fun theHealthDeskCardIsDisabledWhileTheHealthCenterIsClosed() {
        human { it.copy(post = Post.HEALTH_WORKER) }
        assertTrue(engine.jobsBoard(player).post!!.enabled)
        closeHealthCenter()
        val card = engine.jobsBoard(player).post!!
        assertEquals(Job.HEALTH_DESK, card.job)
        assertFalse(card.enabled)
        assertEquals("Health center closed", card.button)
        assertEquals(buildingClosedLine(TownProject.HEALTH_CENTER, 500), card.detail)
        game.update { it.copy(townLevel = TownLevel.VILLAGE) }
        assertTrue(engine.jobsBoard(player).post!!.enabled, "in a Village the desk has no building")
    }

    // ---- The Daily, the night and Messages ----

    @Test
    fun theDailySaysWhatIsClosedAndWhatReopened() {
        closeHealthCenter()
        val news = engine.villageDaily().news
        assertTrue("The health center is closed until the Fund pays ₱500. Its jobs pause." in news, news.toString())
        game.update {
            it.copy(
                closedBuildings = emptyMap(),
                lastNight = NightSummary(
                    night = it.date,
                    players = emptyList(),
                    weatherTomorrow = Weather.CLEAR,
                    closures = BuildingClosures(reopened = listOf(TownProject.HEALTH_CENTER)),
                ),
            )
        }
        assertTrue("The health center is open again." in engine.villageDaily().news)
        assertTrue("The health center is open again." in engine.upkeepNews(), "the away card's news too")
    }

    @Test
    fun theNightSaysWhatTheFundPaidAndWhatClosed() {
        game.update { s ->
            s.copy(
                fundBook = s.fundBook.copy(
                    entries = s.fundBook.entries +
                        FundEntry(SUNDAY, FundLine.UPKEEP, 500, "village", TownProject.PUBLIC_SCHOOL) +
                        FundEntry(SUNDAY - 7, FundLine.UPKEEP, 500, "village", TownProject.PUBLIC_SCHOOL),
                ),
            )
        }
        closeHealthCenter()
        val summary = NightSummary(
            night = GameDate(SUNDAY),
            players = emptyList(),
            weatherTomorrow = Weather.CLEAR,
            closures = BuildingClosures(closed = listOf(TownProject.HEALTH_CENTER)),
        )
        assertEquals(
            listOf("Upkeep: ₱500 from the Fund", buildingClosedNightLine(TownProject.HEALTH_CENTER, 500)),
            engine.nightUpkeepLines(summary).map { it.label },
        )
        assertEquals(LineKind.Danger, engine.nightUpkeepLines(summary)[1].kind)
        assertEquals(buildingClosedLine(TownProject.HEALTH_CENTER, 500), engine.closureToastLine(summary))
    }

    @Test
    fun bothNoticesReachTheVillageHallThreadInTheirWords() = runTest {
        val closed = Notice(SUNDAY, NoticeFrom.VILLAGE_HALL, NoticeKind.BUILDING_CLOSED, listOf("HEALTH_CENTER", "500"))
        val reopened =
            Notice(SUNDAY + 1, NoticeFrom.VILLAGE_HALL, NoticeKind.BUILDING_REOPENED, listOf("HEALTH_CENTER"))
        assertEquals(buildingClosedLine(TownProject.HEALTH_CENTER, 500), closed.text())
        assertEquals(buildingReopenedLine(TownProject.HEALTH_CENTER), reopened.text())
        human { it.copy(inbox = listOf(closed, reopened)) }
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Messages))
        val thread = (world.ui.phone as PhoneSheet.MessagesApp).messages.threads.single()
        assertEquals(NoticeFrom.VILLAGE_HALL, thread.from)
        assertEquals(reopened.text(), thread.lastLine)
    }

    @Test
    fun aSundayClosureShowsInTheNightAndToastsAWarningAfterTheCards() = runTest {
        dearUpkeep()
        val world = world()
        game.act(Action.Sleep)
        val night = assertNotNull(world.ui.night)
        assertTrue(
            night.village.any { it.label == buildingClosedNightLine(TownProject.HEALTH_CENTER, 50_000) },
            night.village.map { it.label }.toString(),
        )
        assertTrue(TownProject.HEALTH_CENTER in engine.closedBuildings)
        val line = buildingClosedLine(TownProject.HEALTH_CENTER, 50_000)
        assertNotNull(world.ui.closureToast, "waits while the night summary is up")
        assertFalse(world.ui.toast?.message.orEmpty().startsWith(line), "not over the night summary")
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        val toast = assertNotNull(world.ui.toast)
        assertTrue(toast.message.startsWith(line), toast.message)
        assertEquals(ToastType.Warning, toast.type)
        assertNull(world.ui.closureToast, "once")
    }

    @Test
    fun anOrdinaryMorningHasNoClosureToast() = runTest {
        game.update { it.copy(date = GameDate(SUNDAY - 1)) }
        val world = world()
        game.act(Action.Sleep)
        assertNull(world.ui.closureToast)
        assertTrue(world.ui.night!!.village.none { it.label.contains("closed") })
    }

    private companion object {
        /** Rainy 7: every season starts on a Monday. */
        const val SUNDAY = 35
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_DESK = Tile(6, 2)
    }
}
