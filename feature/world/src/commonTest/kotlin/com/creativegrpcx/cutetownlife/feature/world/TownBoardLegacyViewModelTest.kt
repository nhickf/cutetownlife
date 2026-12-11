package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.ProjectDonor
import com.creativegrpcx.cutetownlife.core.sim.ProjectRun
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.projectCost
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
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

/** The town board's Legacy tab, a plaque and the desk's lists (CTL-997, D-1504). */
@OptIn(ExperimentalCoroutinesApi::class)
class TownBoardLegacyViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    @BeforeTest
    fun aNewWorker() = runTest {
        game.newGame(1, NewGame(role = Role.WORKER))
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val engine get() = game.game.value!!.state
    private val me get() = game.game.value!!.player

    private suspend fun townInYear2(donors: List<ProjectDonor> = emptyList()) {
        game.update {
            it.copy(
                townLevel = TownLevel.TOWN,
                date = GameDate(113),
                projects = it.projects + TownProject.CENTRAL_PARK,
                legacyDonors = if (donors.isEmpty()) emptyMap() else mapOf(TownProject.CENTRAL_PARK to donors),
                townProject = ProjectRun(TownProject.OWN_FESTIVAL, funded = 9_200, startedOn = 113),
            )
        }
    }

    private fun WorldViewModel.openBoard() {
        onAction(WorldAction.Moved(Tile(11, 0)))
        onAction(WorldAction.Moved(Tile(6, 2)))
        onAction(WorldAction.OpenTownBoard)
    }

    @Test
    fun theLegacyTabListsEachProjectWithItsStatus() = runTest {
        townInYear2()
        val legacy = assertNotNull(engine.townBoard(me).legacy)
        assertEquals("Big projects that bring visitors: +2% buyers each.", legacy.intro)
        assertNull(legacy.openLine)
        assertEquals(
            listOf("Central park", "Our own festival", "Founder's statue", "Sports fest court", "Beach resort"),
            legacy.rows.map { it.name },
        )
        val park = legacy.rows[0]
        assertEquals("Built ✓", park.status)
        assertTrue(park.built)
        assertEquals(pesos(engine.projectCost(TownProject.CENTRAL_PARK)), park.cost)
        val festival = legacy.rows[1]
        assertEquals(
            "Funding · ${pesos(9_200)} of ${pesos(engine.projectCost(TownProject.OWN_FESTIVAL))}",
            festival.status,
        )
        assertNotNull(festival.fraction)
        legacy.rows.drop(2).forEach { assertEquals("The council picks the next one", it.status) }
    }

    @Test
    fun aBuildingProjectSaysWhenItIsDone() = runTest {
        townInYear2()
        game.update {
            it.copy(
                townProject = ProjectRun(
                    TownProject.OWN_FESTIVAL,
                    funded = 250_000,
                    startedOn = 113,
                    buildingFrom = 120,
                    doneOn = 125,
                ),
            )
        }
        val row = engine.townBoard(me).legacy!!.rows[1]
        assertTrue(row.status.startsWith("Building · done "), row.status)
    }

    @Test
    fun noTabsAtVillageAndAYearOneTownSaysWhenItOpens() = runTest {
        assertNull(engine.townBoard(me).legacy)
        game.update { it.copy(townLevel = TownLevel.TOWN) }
        val legacy = assertNotNull(engine.townBoard(me).legacy)
        assertEquals("Open from year 2.", legacy.openLine)
    }

    @Test
    fun thePlaqueNamesDonorsInOrderAndMarksYou() = runTest {
        townInYear2(listOf(ProjectDonor("p9", 8_000), ProjectDonor(me.id, 5_000)))
        game.update { it.copy(players = it.players + me.copy(id = "p9", name = "Mara", human = false)) }
        val view = TownBoardView(TownBoardTab.Legacy, TownProject.CENTRAL_PARK)
        val plaque = assertNotNull(engine.townBoard(me, view = view).legacy?.plaque)
        assertEquals("Central park", plaque.title)
        assertEquals(listOf("Mara", "${me.name} (you)"), plaque.donors.map { it.name })
        assertEquals(listOf(false, true), plaque.donors.map { it.you })
        assertEquals(listOf(pesos(8_000), pesos(5_000)), plaque.donors.map { it.pesos })
        assertNull(plaque.fundOnly)
    }

    @Test
    fun aPlaqueWithNoDonorsSaysTheFundBuiltIt() = runTest {
        townInYear2()
        val plaque = engine.townBoard(
            me,
            view = TownBoardView(TownBoardTab.Legacy, TownProject.CENTRAL_PARK),
        ).legacy!!.plaque!!
        assertTrue(plaque.donors.isEmpty())
        assertEquals("Built with the Village Fund.", plaque.fundOnly)
    }

    @Test
    fun tabsPlaqueAndBackGoThroughTheViewModel() = runTest {
        townInYear2()
        val world = world()
        world.openBoard()
        assertEquals(TownBoardTab.Town, world.ui.townBoard?.tab)
        world.onAction(WorldAction.SelectTownBoardTab(TownBoardTab.Legacy))
        assertEquals(TownBoardTab.Legacy, world.ui.townBoard?.tab)
        world.onAction(WorldAction.OpenLegacyPlaque(TownProject.CENTRAL_PARK))
        assertNotNull(world.ui.townBoard?.legacy?.plaque)
        world.onAction(WorldAction.Back)
        assertNotNull(world.ui.townBoard, "back goes to the list first")
        assertNull(world.ui.townBoard?.legacy?.plaque)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.townBoard)
        world.openBoard()
        assertEquals(TownBoardTab.Town, world.ui.townBoard?.tab, "the tab resets when the board closes")
    }

    @Test
    fun theDeskListsLegacyProjectsOnlyOnceTheyAreOpen() = runTest {
        game.update { it.copy(townLevel = TownLevel.TOWN) }
        assertFalse(engine.deskProjects().contains(TownProject.OWN_FESTIVAL))
        assertFalse(engine.promisable().contains(TownProject.OWN_FESTIVAL))
        game.update { it.copy(date = GameDate(113)) }
        assertTrue(engine.deskProjects().contains(TownProject.OWN_FESTIVAL))
        assertTrue(engine.promisable().contains(TownProject.OWN_FESTIVAL))
    }
}
