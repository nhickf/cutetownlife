package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Proposal
import com.creativegrpcx.cutetownlife.core.sim.Rate
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.projectCost
import com.creativegrpcx.cutetownlife.core.sim.rateSeasonEstimate
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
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

/** The Chief's desk on screen (CTL-939, D-1402): the button, the rows, a rate, the next project, the vote's result. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChiefDeskViewModelTest {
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

    /** A worker on day 40 (Rainy 12), 10:00 (the Hall is open), elected Chief; the Fund holds ₱20,000. */
    @BeforeTest
    fun aChief() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        fake.update { it.copy(date = GameDate(40), villageFund = 20_000) }
        human { it.copy(clock = Clock.at(10, 0), stamina = 500) }
        chief()
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val state get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private fun chief() {
        val id = fake.game.value!!.player.id
        fake.update { it.copy(offices = it.offices.copy(chief = Holder.Player(id))) }
        human { it.copy(office = Office(Seat.CHIEF, 112)) }
    }

    private fun WorldViewModel.toDesk() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
    }

    private fun WorldViewModel.openDesk(): ChiefDeskUi {
        toDesk()
        assertTrue(ui.chiefDeskButton, "a player Chief gets the Chief's desk button")
        onAction(WorldAction.OpenChiefDesk)
        return assertNotNull(ui.chiefDesk)
    }

    // ---- Who sees the button ------------------------------------------------------------------------------------

    @Test
    fun onlyAPlayerChiefSeesTheDeskButton() = runTest {
        fake.update { it.copy(offices = it.offices.copy(chief = Holder.Villager("rosa"))) }
        human { it.copy(office = null) }
        val world = world()
        world.toDesk()
        assertTrue(world.ui.officesButton, "everyone sees Offices")
        assertFalse(world.ui.chiefDeskButton, "Rosa is Chief: no desk for you")
        world.onAction(WorldAction.OpenChiefDesk)
        assertNull(world.ui.chiefDesk, "the action does nothing without the button")

        chief()
        assertTrue(world.ui.chiefDeskButton, "the Chief gets it")
        world.onAction(WorldAction.OpenChiefDesk)
        assertNotNull(world.ui.chiefDesk)
        assertTrue(world.ui.sheetOpen)
        assertFalse(world.ui.chiefDeskButton, "the buttons go while the sheet is open")
        assertFalse(world.ui.officesButton)
    }

    @Test
    fun aCouncilorDoesNotSeeTheDesk() = runTest {
        val id = player.id
        fake.update {
            it.copy(
                offices = it.offices.copy(
                    chief = Holder.Villager("rosa"),
                    council = listOf(Holder.Player(id), Holder.Villager("iris"), Holder.Villager("dante")),
                ),
            )
        }
        human { it.copy(office = Office(Seat.COUNCILOR, 112)) }
        val world = world()
        world.toDesk()
        assertFalse(world.ui.chiefDeskButton)
    }

    // ---- The rows -----------------------------------------------------------------------------------------------

    @Test
    fun theDeskShowsTheFundAndARowEach() = runTest {
        val world = world()
        val desk = world.openDesk()
        assertEquals(DeskPage.Home, desk.page)
        assertEquals("Village Fund ₱20,000", desk.fund)
        assertNull(desk.open)
        assertEquals(
            // CTL-948 added the fiesta budget and the Treasurer after the rates.
            listOf(
                "Next project",
                "Stall rent",
                "Plot rent",
                "Sales tax",
                "Land tax",
                "Permits",
                "Fiesta budget",
                "Treasurer",
            ),
            desk.rows.map { it.title },
        )
        assertEquals("Rosa's order: Road repair", desk.rows.first().value)
        assertEquals(List(5) { "100%" }, desk.rows.drop(1).take(5).map { it.value })
    }

    @Test
    fun aPendingRateAndAChosenProjectShowOnTheirRows() = runTest {
        fake.update {
            it.copy(pendingRates = mapOf(Rate.STALL_RENT to 110), chosenProject = TownProject.WAITING_SHED)
        }
        val desk = world().openDesk()
        assertEquals("Chosen: Waiting shed", desk.rows.first().value)
        assertEquals("100% → 110% from Typhoon 1", desk.rows[1].value)
    }

    @Test
    fun aSkippedProjectGivesWayInRosasOrder() = runTest {
        fake.update { it.copy(skippedOnce = setOf(TownProject.QUARRY_ROAD)) }
        assertEquals("Rosa's order: Waiting shed", world().openDesk().rows.first().value)
    }

    // ---- A rate -------------------------------------------------------------------------------------------------

    @Test
    fun aRateStepsWithinTheBand() = runTest {
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskRate(Rate.STALL_RENT))
        var rate = assertNotNull(world.ui.chiefDesk?.rate)
        assertEquals("Stall rent", rate.title)
        assertEquals("100% → 100%", rate.percents)
        assertEquals("₱100 a night → ₱100", rate.amounts)
        assertEquals("−10%", rate.down.label)
        assertEquals("+10%", rate.up.label)
        assertNull(rate.limit)
        assertFalse(rate.send.enabled, "unchanged")
        assertEquals("Pick a new rate", rate.send.why)
        assertEquals(
            listOf(
                "Villagers like lower rates; the Fund likes higher ones.",
                "Reputation −1 a step up, +1 a step down.",
            ),
            rate.notes,
        )

        world.onAction(WorldAction.StepDeskRate(up = true))
        rate = assertNotNull(world.ui.chiefDesk?.rate)
        assertEquals("100% → 110%", rate.percents)
        assertEquals("₱100 a night → ₱110", rate.amounts)
        assertTrue(rate.send.enabled)

        world.onAction(WorldAction.StepDeskRate(up = true))
        rate = assertNotNull(world.ui.chiefDesk?.rate)
        assertEquals("100% → 120%", rate.percents)
        assertFalse(rate.up.enabled, "120% is the top")
        assertEquals("At most ±20%", rate.up.why)
        assertEquals("At most ±20%", rate.limit)
        assertTrue(rate.down.enabled)

        world.onAction(WorldAction.StepDeskRate(up = true))
        assertEquals("100% → 120%", world.ui.chiefDesk?.rate?.percents, "no step past the band")
        assertEquals("At most ±20%", world.ui.toast?.message)

        repeat(4) { world.onAction(WorldAction.StepDeskRate(up = false)) }
        rate = assertNotNull(world.ui.chiefDesk?.rate)
        assertEquals("100% → 80%", rate.percents)
        assertFalse(rate.down.enabled, "80% is the bottom")
        assertTrue(rate.up.enabled)
        assertEquals("₱100 a night → ₱80", rate.amounts)
        world.onAction(WorldAction.StepDeskRate(up = false))
        assertEquals("100% → 80%", world.ui.chiefDesk?.rate?.percents)
    }

    @Test
    fun eachRateSaysWhatItCosts() = runTest {
        val world = world()
        world.openDesk()
        fun amounts(rate: Rate): String {
            world.onAction(WorldAction.OpenDeskRate(rate))
            world.onAction(WorldAction.StepDeskRate(up = true))
            return assertNotNull(world.ui.chiefDesk?.rate).amounts.also { world.onAction(WorldAction.ChiefDeskBack) }
        }
        assertEquals("₱275 a plot a season → ₱303", amounts(Rate.PLOT_RENT))
        assertEquals("2% of stall sales → 2.2%", amounts(Rate.SALES_TAX))
        assertEquals("1% of property → 1.1%", amounts(Rate.LAND_TAX))
        assertEquals("₱2,500 livestock permit → ₱2,750", amounts(Rate.PERMITS))
    }

    @Test
    fun theEstimateLineIsTheEnginesAtTheDraft() = runTest {
        human { it.copy(stall = it.stall ?: state.players.firstNotNullOf { p -> p.stall }) }
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskRate(Rate.STALL_RENT))
        world.onAction(WorldAction.StepDeskRate(up = true))
        val estimate = state.rateSeasonEstimate(Rate.STALL_RENT, 110)
        assertTrue(estimate.payers > 1)
        assertEquals(estimate.payers.toLong() * 110 * 28, estimate.pesos)
        assertEquals(
            "≈ ${pesos(estimate.pesos)} a season to the Fund · ${estimate.payers} pay it",
            world.ui.chiefDesk?.rate?.estimate,
        )
    }

    @Test
    fun sendingARateProposesItAndTheDeskShowsItOpen() = runTest {
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskRate(Rate.STALL_RENT))
        world.onAction(WorldAction.StepDeskRate(up = true))
        world.onAction(WorldAction.SendToCouncil)
        assertEquals(Action.ProposeChange(Change.Rate(Rate.STALL_RENT, 110)), game.sent.last())
        assertEquals("Sent to the council. Votes close tonight.", world.ui.toast?.message)
        val desk = assertNotNull(world.ui.chiefDesk)
        assertEquals(DeskPage.Home, desk.page, "back to the rows")
        assertEquals("Sent: Stall rent 110%. Votes close tonight.", desk.open)

        // Every Send is Disabled while it waits.
        world.onAction(WorldAction.OpenDeskRate(Rate.SALES_TAX))
        world.onAction(WorldAction.StepDeskRate(up = false))
        val rate = assertNotNull(world.ui.chiefDesk?.rate)
        assertFalse(rate.send.enabled)
        assertEquals("One vote at a time", rate.send.why)
        world.onAction(WorldAction.ChiefDeskBack)
        world.onAction(WorldAction.OpenDeskProject)
        world.onAction(WorldAction.SelectDeskProject(TownProject.QUARRY_ROAD))
        val project = assertNotNull(world.ui.chiefDesk?.project)
        assertFalse(project.send.enabled)
        assertEquals("One vote at a time", project.send.why)
        val sent = game.sent.size
        world.onAction(WorldAction.SendToCouncil)
        assertEquals(sent, game.sent.size, "nothing sent")
        assertEquals("One vote at a time", world.ui.toast?.message)
    }

    @Test
    fun theHallClosedIsADisabledReason() = runTest {
        val world = world()
        world.openDesk()
        human { it.copy(clock = Clock.at(17, 30)) }
        world.onAction(WorldAction.OpenDeskRate(Rate.STALL_RENT))
        world.onAction(WorldAction.StepDeskRate(up = true))
        assertEquals("Hall open 8:00 to 17:00", world.ui.chiefDesk?.rate?.send?.why)
    }

    @Test
    fun backGoesToTheRowsThenClosesTheDesk() = runTest {
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskRate(Rate.LAND_TAX))
        world.onAction(WorldAction.Back)
        assertEquals(DeskPage.Home, world.ui.chiefDesk?.page)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.chiefDesk)
    }

    // ---- The next project ---------------------------------------------------------------------------------------

    @Test
    fun theProjectChipsSplitWhatTheFundCanPay() = runTest {
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskProject)
        var page = assertNotNull(world.ui.chiefDesk?.project)
        assertTrue(page.canPayOnly, "Can pay now first")
        assertEquals(
            listOf(TownProject.QUARRY_ROAD, TownProject.WAITING_SHED, TownProject.BASKETBALL_COURT),
            page.rows.map { it.project },
        )
        assertTrue(page.rows.all { it.affordable })
        val road = page.rows.first()
        assertEquals("Road repair", road.name)
        assertEquals(pesos(state.projectCost(TownProject.QUARRY_ROAD)), road.cost)
        assertEquals("Medium · +${state.projectResidents(TownProject.QUARRY_ROAD)} residents", road.detail)
        assertEquals("Opens the quarry", road.opens)
        assertFalse(page.send.enabled)
        assertEquals("Pick a project", page.send.why)

        world.onAction(WorldAction.FilterDeskProjects(canPayOnly = false))
        page = assertNotNull(world.ui.chiefDesk?.project)
        assertEquals(7, page.rows.size, "every project not built")
        assertFalse(page.rows.first { it.project == TownProject.PUBLIC_SCHOOL }.affordable)

        world.onAction(WorldAction.SelectDeskProject(TownProject.FISHING_PIER))
        page = assertNotNull(world.ui.chiefDesk?.project)
        assertTrue(page.rows.single { it.selected }.project == TownProject.FISHING_PIER)
        assertTrue(page.send.enabled)
        world.onAction(WorldAction.SendToCouncil)
        assertEquals(Action.ProposeChange(Change.NextProject(TownProject.FISHING_PIER)), game.sent.last())
        assertEquals("Sent: Fishing pier next. Votes close tonight.", world.ui.chiefDesk?.open)
    }

    @Test
    fun anEmptyFundCanPayForNone() = runTest {
        fake.update { it.copy(villageFund = 100) }
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskProject)
        val page = assertNotNull(world.ui.chiefDesk?.project)
        assertTrue(page.rows.isEmpty())
        assertEquals("The Fund can't pay for any yet. Try All.", page.empty)
    }

    // ---- The result ---------------------------------------------------------------------------------------------

    @Test
    fun theResultToastsTheMorningAfterTheVote() = runTest {
        // The Fund is low: the AI councilors back a raise (3–0).
        fake.update {
            it.copy(
                villageFund = 1_000,
                proposal = Proposal(1, Change.Rate(Rate.STALL_RENT, 110), by = player.id, day = it.date.day),
                nextProposalId = 2,
            )
        }
        val world = world()
        game.act(Action.Sleep)
        assertNotNull(world.ui.night)
        assertTrue(world.ui.toast?.message?.startsWith("The council") != true, "not over the night summary")
        world.onAction(WorldAction.DismissNight)
        assertTrue(world.ui.toast?.message?.startsWith("The council") != true, "not over the morning card")
        world.onAction(WorldAction.DismissMorning)
        val toast = assertNotNull(world.ui.toast)
        assertEquals("The council approved stall rent 110% (3–0). From Typhoon 1.", toast.message)
        assertEquals(ToastType.Positive, toast.type)
        assertNull(world.ui.councilToast, "once")
    }

    @Test
    fun aTurnedDownChangeToastsWithoutADate() = runTest {
        // The Fund is low: the AI councilors refuse a cut (0–3).
        fake.update {
            it.copy(
                villageFund = 1_000,
                proposal = Proposal(1, Change.Rate(Rate.SALES_TAX, 90), by = player.id, day = it.date.day),
            )
        }
        val world = world()
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        assertEquals("The council turned down sales tax 90% (0–3).", world.ui.toast?.message)
    }

    @Test
    fun theResultReachesMessages() = runTest {
        fake.update {
            it.copy(
                villageFund = 1_000,
                proposal = Proposal(1, Change.Rate(Rate.STALL_RENT, 110), by = player.id, day = it.date.day),
            )
        }
        game.act(Action.Sleep)
        val notice = player.inbox.last { it.kind == NoticeKind.COUNCIL_RESULT }
        assertEquals("The council approved stall rent 110% (3–0).", notice.text())
    }

    @Test
    fun aRatesFirstNightListsTheNewRates() = runTest {
        fake.update {
            it.copy(date = GameDate(57), pendingRates = mapOf(Rate.STALL_RENT to 110, Rate.LAND_TAX to 90))
        }
        human { it.copy(clock = Clock.at(21, 0)) }
        val world = world()
        game.act(Action.Sleep)
        val sheet = assertNotNull(world.ui.night)
        assertEquals(listOf("New rates: stall rent 110%, land tax 90%"), sheet.village.map { it.label })
        assertEquals(110, state.rates[Rate.STALL_RENT])
    }

    @Test
    fun anOrdinaryNightHasNoVillageLines() = runTest {
        val world = world()
        game.act(Action.Sleep)
        assertTrue(assertNotNull(world.ui.night).village.isEmpty())
        assertNull(world.ui.councilToast)
    }

    @Test
    fun theFirstDayOfNextSeasonIsTheSeasonAfter() {
        assertEquals(29, nextSeasonStart(GameDate(1)).day)
        assertEquals(29, nextSeasonStart(GameDate(28)).day)
        assertEquals(113, nextSeasonStart(GameDate(112)).day)
    }

    companion object {
        val ORE_ROW_DOOR = Tile(11, 0)

        val BY_THE_DESK = Tile(6, 2)
    }
}
