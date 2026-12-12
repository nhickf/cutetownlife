package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.ProjectRun
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.townLevel
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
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

/** The town board, the level-up card, the Mayor's words and the town jobs on screen (CTL-996, D-1504). */
@OptIn(ExperimentalCoroutinesApi::class)
class TownBoardViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    @BeforeTest
    fun aNewWorker() = runTest {
        game.newGame(1, NewGame(role = Role.WORKER))
        game.update {
            it.copy(players = it.players.map { p -> if (p.human) p.copy(stamina = 500, cash = 5_000) else p })
        }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val engine get() = game.game.value!!.state
    private val me get() = game.game.value!!.player

    private fun WorldViewModel.openBoard() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
        assertTrue(ui.townBoardButton, "the desk shows the Town board button")
        onAction(WorldAction.OpenTownBoard)
    }

    @Test
    fun theTownBoardButtonShowsWhereTheFundBoardsDoes() = runTest {
        val world = world()
        assertFalse(world.ui.townBoardButton)
        world.onAction(WorldAction.Moved(ORE_ROW_DOOR))
        world.onAction(WorldAction.Moved(BY_THE_DESK))
        assertTrue(world.ui.fundBoardButton)
        assertTrue(world.ui.townBoardButton)
        world.onAction(WorldAction.OpenTownBoard)
        assertNotNull(world.ui.townBoard)
        assertFalse(world.ui.townBoardButton, "the buttons go while the board is open")
        assertTrue(world.ui.sheetOpen)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.townBoard)
    }

    @Test
    fun theBoardAtVillageShowsResidentsAndEachRequiredProject() = runTest {
        game.update {
            it.copy(
                population = 214,
                projects = it.projects + TownProject.QUARRY_ROAD,
                townProject = ProjectRun(TownProject.PUBLIC_SCHOOL, funded = 25_000, startedOn = 1),
            )
        }
        val world = world()
        world.openBoard()
        val board = assertNotNull(world.ui.townBoard)
        assertEquals("Village", board.heading.substringAfter(" · "))
        assertEquals("Town · 300 residents and 3 projects", board.next)
        assertEquals("214 of 300 residents", board.residents)
        assertEquals(214 / 300f, board.residentsFraction)
        assertEquals(listOf("Road repair", "Public school", "Health center"), board.rows.map { it.name })
        assertEquals("Built ✓", board.rows[0].status)
        assertTrue(board.rows[0].built)
        assertEquals("₱25,000 of ₱100,000", board.rows[1].status)
        assertEquals(0.25f, board.rows[1].fraction)
        assertEquals("Not started", board.rows[2].status)
        assertEquals("Normal pace: a Town in about two years.", board.pace)
        assertEquals("A Town opens a Mayor, two new jobs and the legacy projects.", board.opens)
        assertNull(board.topLine)
    }

    @Test
    fun theBoardAtTownLooksToTheCity() = runTest {
        game.update { it.copy(townLevel = TownLevel.TOWN, population = 412) }
        val world = world()
        world.openBoard()
        val board = assertNotNull(world.ui.townBoard)
        assertEquals("City · 1,000 residents and 3 legacy projects", board.next)
        assertEquals("412 of 1,000 residents", board.residents)
        assertEquals(listOf("Legacy projects"), board.rows.map { it.name })
        assertEquals("0 of 3 built", board.rows.single().status)
        assertEquals("A City opens room for more residents.", board.opens)
    }

    @Test
    fun theBoardAtTheTopHasNoNextRows() = runTest {
        game.update { it.copy(townLevel = TownLevel.CITY, population = 1_200) }
        val world = world()
        world.openBoard()
        val board = assertNotNull(world.ui.townBoard)
        assertNull(board.next)
        assertNull(board.residents)
        assertTrue(board.rows.isEmpty())
        assertEquals("A City: the village can't grow a level more.", board.topLine)
    }

    @Test
    fun giveToTheFundOpensTheDonateTab() = runTest {
        val world = world()
        world.openBoard()
        world.onAction(WorldAction.TownBoardGive)
        assertNull(world.ui.townBoard)
        val fund = assertNotNull(world.ui.fund)
        assertEquals(FundTab.Donate, fund.tab)
    }

    @Test
    fun projectsOpensTheProjectSheet() = runTest {
        val world = world()
        world.openBoard()
        world.onAction(WorldAction.TownBoardProjects)
        assertNull(world.ui.townBoard)
        assertNotNull(world.ui.projects)
    }

    // ---- The level-up card ------------------------------------------------------------------------------------------

    /** The village is ready to be a Town tonight: 300 residents and the three projects built. */
    private suspend fun readyForTown() {
        game.update {
            it.copy(
                population = 320,
                projects = it.projects + it.tunables.government.town.townProjects,
            )
        }
        game.update { s ->
            s.copy(players = s.players.map { p -> if (p.human) p.copy(clock = Clock.at(21, 0)) else p })
        }
    }

    @Test
    fun theCardComesAfterTheNightBeforeTheMorningCardAndOkPutsItAway() = runTest {
        val world = world()
        readyForTown()
        game.act(Action.Sleep)
        assertEquals(TownLevel.TOWN, engine.townLevel)
        val card = assertNotNull(world.ui.townLevelUp)
        assertTrue(card.title.startsWith("We're a Town!"), card.title)
        assertEquals("New: Mayor Rosa, the police and the firefighters,", card.lines.first())
        assertEquals("jobs at the restaurant, repair shop and barber shop; legacy projects.", card.lines[1])
        assertNotNull(world.ui.night)
        assertNotNull(world.ui.morning, "the morning card waits behind it")
        assertNull(world.ui.tip)

        world.onAction(WorldAction.DismissNight)
        assertNotNull(world.ui.townLevelUp)
        world.onAction(WorldAction.DismissTownLevelUp)
        assertNull(world.ui.townLevelUp)
        assertNotNull(world.ui.morning)
    }

    @Test
    fun aFirstStepPutsTheCardAwayBeforeTheMorningCard() = runTest {
        val world = world()
        readyForTown()
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.Moved(Tile(13, 3)))
        assertNull(world.ui.townLevelUp)
        assertNotNull(world.ui.morning, "the morning card is last")
        world.onAction(WorldAction.Moved(Tile(14, 3)))
        assertNull(world.ui.morning)
    }

    @Test
    fun noCardWithoutALevel() = runTest {
        val world = world()
        game.update { s ->
            s.copy(players = s.players.map { p -> if (p.human) p.copy(clock = Clock.at(21, 0)) else p })
        }
        game.act(Action.Sleep)
        assertNull(world.ui.townLevelUp)
    }

    @Test
    fun seeWhatOpenedShowsTheTwoJobsAndOpenTheJobsBoardOpensIt() = runTest {
        val world = world()
        readyForTown()
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.SeeWhatOpened)
        val card = assertNotNull(world.ui.townLevelUp)
        assertTrue(card.showing)
        assertEquals(
            listOf("Restaurant helper", "Repair shop helper", "Barber shop helper"),
            card.jobs.map { it.name },
        )
        assertEquals("Town restaurant · 11:00, 17:00", "${card.jobs[0].place} · ${card.jobs[0].starts}")
        world.onAction(WorldAction.OpenJobsFromLevelUp)
        assertNull(world.ui.townLevelUp)
        val board = assertNotNull(world.ui.jobs)
        assertTrue(board.rows.any { it.job == Job.RESTAURANT })
    }

    @Test
    fun theMorningAfterTheTownSaysThePolicePatrolOnce() = runTest {
        val world = world()
        readyForTown()
        game.act(Action.Sleep)
        assertNotNull(world.ui.townLevelUp)
        val morning = assertNotNull(world.ui.morning)
        assertTrue("The police patrol the village now." in morning.today, "${morning.today}")

        // The next morning, still a Town: no police line again.
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissTownLevelUp)
        game.update { s ->
            s.copy(players = s.players.map { p -> if (p.human) p.copy(clock = Clock.at(21, 0)) else p })
        }
        game.act(Action.Sleep)
        assertEquals(TownLevel.TOWN, engine.townLevel)
        assertNull(world.ui.townLevelUp)
        val next = assertNotNull(world.ui.morning)
        assertFalse("The police patrol the village now." in next.today, "${next.today}")
    }

    @Test
    fun noPoliceLineOnAVillageMorning() = runTest {
        val world = world()
        game.update { s ->
            s.copy(players = s.players.map { p -> if (p.human) p.copy(clock = Clock.at(21, 0)) else p })
        }
        game.act(Action.Sleep)
        val morning = assertNotNull(world.ui.morning)
        assertFalse("The police patrol the village now." in morning.today, "${morning.today}")
    }

    // ---- Mayor words --------------------------------------------------------------------------------------------------

    @Test
    fun theOfficesSheetSaysChiefAtVillageAndMayorAtTown() = runTest {
        val world = world()
        assertEquals("Chief: Rosa · to Cool 28", engine.officesSheet(me, OfficesView()).chief)
        game.update { it.copy(townLevel = TownLevel.TOWN) }
        val sheet = engine.officesSheet(me, OfficesView())
        assertEquals("Mayor: Rosa · to Cool 28", sheet.chief)
        assertEquals("Mayor", engine.roleWithOffice("rosa", "Mayor"))
        assertEquals("Village Mayor", engine.roleWithOffice("rosa", "Village Chief"))
        assertEquals("Mayor", chiefDeskTitle(TownLevel.TOWN).substringBefore("'"))
        assertEquals("Chief", chiefDeskTitle(TownLevel.VILLAGE).substringBefore("'"))
        world.openBoard()
    }

    @Test
    fun theDeskTitleAndTheCouncilLineFollowTheLevel() = runTest {
        game.update { it.copy(offices = it.offices.copy(chief = Holder.Player(me.id))) }
        val village = engine
        assertEquals("Chief's desk", village.chiefDesk(me, ChiefDeskView()).title)
        game.update { it.copy(townLevel = TownLevel.TOWN) }
        assertEquals("Mayor's desk", engine.chiefDesk(me, ChiefDeskView()).title)
        val world = world()
        world.onAction(WorldAction.Moved(ORE_ROW_DOOR))
        world.onAction(WorldAction.Moved(BY_THE_DESK))
        assertEquals("Mayor's desk", world.ui.chiefDeskLabel)
    }

    // ---- The town jobs ------------------------------------------------------------------------------------------------

    @Test
    fun theTownJobsAreLockedBelowTownAndOpenFromIt() = runTest {
        val locked = engine.jobsBoard(me).rows.filter { it.job.townLevel != null }
        assertEquals(listOf(Job.RESTAURANT, Job.REPAIR_SHOP, Job.BARBER_SHOP), locked.map { it.job })
        locked.forEach {
            assertFalse(it.enabled)
            assertEquals("Opens at Town level", it.button)
        }
        assertEquals(listOf("11:00", "17:00"), locked.first { it.job == Job.RESTAURANT }.starts.map { it.time })
        val barber = locked.first { it.job == Job.BARBER_SHOP }
        assertEquals("Barber shop helper · Barber shop", "${barber.name} · ${barber.place}")
        assertEquals(listOf("09:00", "14:00"), barber.starts.map { it.time })
        game.update { it.copy(townLevel = TownLevel.TOWN) }
        val open = engine.jobsBoard(me).rows.filter { it.job.townLevel != null }
        assertEquals(3, open.size)
        open.forEach { assertTrue(it.button != "Opens at Town level", it.button) }
        assertTrue(engine.jobsBoard(me).rows.any { it.job == Job.PORTER }, "the side jobs stay")
    }

    private companion object {
        /** The test Village Hall's tiles (as TownProjectsViewModelTest's). */
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_DESK = Tile(6, 2)
    }
}
