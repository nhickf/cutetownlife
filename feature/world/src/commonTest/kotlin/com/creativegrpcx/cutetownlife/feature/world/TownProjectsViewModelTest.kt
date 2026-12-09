package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.ProjectRun
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.build
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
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

/** Town projects on screen (CTL-933): the Fund's Donate tab, the chief desk's project sheet, the bar's lines. */
@OptIn(ExperimentalCoroutinesApi::class)
class TownProjectsViewModelTest {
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

    @BeforeTest
    fun aNewWorker() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        human { it.copy(stamina = 500, cash = 10_000) }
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

    /** The road repair running with [funded] pesos in it. */
    private fun road(funded: Long = 9_200, buildingFrom: Int? = null, doneOn: Int? = null) = fake.update {
        it.copy(
            townProject = ProjectRun(
                TownProject.QUARRY_ROAD,
                funded = funded,
                startedOn = 1,
                buildingFrom = buildingFrom,
                doneOn = doneOn,
            ),
        )
    }

    /** Into the ore row (the test's Village Hall), beside the fund, the Donate tab open. */
    private fun WorldViewModel.openDonate() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_FUND))
        assertEquals(Verb.Fund, ui.inReach?.verb)
        onAction(WorldAction.Use)
        onAction(WorldAction.ChooseFundTab(FundTab.Donate))
    }

    @Test
    fun theDonateTabShowsTheRunningProjectAndItsBar() = runTest {
        road()
        val world = world()
        world.openDonate()
        val donate = assertNotNull(world.ui.fund).donate
        val card = assertNotNull(donate.card)
        assertEquals("Road repair", card.name)
        assertEquals("Opens the quarry", card.opens)
        assertEquals("₱9,200 of ₱15,000", card.progress)
        assertEquals(61, card.percent)
        assertNull(donate.empty)
        assertEquals(1_000, donate.amount)
        assertEquals(5_800, donate.max)
        assertEquals("Donate · ₱1,000", donate.button)
        assertTrue(donate.enabled)
    }

    @Test
    fun theAmountIsCappedByCashAndByWhatIsMissing() = runTest {
        road()
        val world = world()
        world.openDonate()
        world.onAction(WorldAction.SetDonateAmount(9_000))
        assertEquals(5_800, world.ui.fund?.donate?.amount, "at most what the road still needs")
        world.onAction(WorldAction.SetDonateAmount(500))
        assertEquals("Donate · ₱500", world.ui.fund?.donate?.button)

        human { it.copy(cash = 700) }
        world.onAction(WorldAction.SetDonateAmount(5_800))
        assertEquals(700, world.ui.fund?.donate?.amount, "at most the cash")
        assertEquals(700, world.ui.fund?.donate?.max)
    }

    @Test
    fun aDonationThanksThePlayerAndCountsReputationOnTheRunningTotal() = runTest {
        road()
        val world = world()
        world.openDonate()
        world.onAction(WorldAction.SetDonateAmount(600))
        world.onAction(WorldAction.DonateMoney)
        assertEquals(Action.Donate(600), game.sent.last())
        assertEquals(9_400, player.cash)
        assertEquals("Thank you! ₱600 to the road repair.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)

        world.onAction(WorldAction.SetDonateAmount(400))
        world.onAction(WorldAction.DonateMoney)
        assertEquals("Thank you! ₱400 to the road repair. +1 reputation", world.ui.toast?.message)
        assertEquals(1, player.reputation)
        assertEquals("₱10,200 of ₱15,000", world.ui.fund?.donate?.card?.progress)
    }

    @Test
    fun refusalsAreDisabledReasons() = runTest {
        // No cash: the engine's NotEnoughCash.
        road()
        human { it.copy(cash = 0) }
        val world = world()
        world.openDonate()
        val broke = assertNotNull(world.ui.fund).donate
        assertFalse(broke.enabled)
        assertEquals("Not enough cash", broke.why)
        assertEquals("Donate", broke.button)
        world.onAction(WorldAction.DonateMoney)
        assertTrue(game.sent.none { it is Action.Donate }, "nothing is sent")
        assertEquals("Not enough cash", world.ui.toast?.message)

        // Funded: the builders are on it.
        human { it.copy(cash = 10_000) }
        road(funded = 15_000, buildingFrom = 2, doneOn = 8)
        val building = assertNotNull(world.ui.fund).donate
        assertEquals("Building · done ${GameDate(8).dayLabel}", building.card?.progress)
        assertEquals(100, building.card?.percent)
        assertEquals("Fully funded", building.why)
        assertFalse(building.enabled)

        // No project at all.
        fake.update { it.copy(townProject = null) }
        assertEquals("No project", world.ui.fund?.donate?.why)
        assertEquals(NO_PROJECT_LINE, world.ui.fund?.donate?.empty)
    }

    @Test
    fun stoneAndGravelRowsGiveWhatTheProjectStillNeeds() = runTest {
        road(funded = 14_900)
        human {
            it.copy(inventory = it.inventory.add(ItemIds.STONE, 50, GameDate(1)).add(ItemIds.GRAVEL, 10, GameDate(1)))
        }
        val world = world()
        world.openDonate()
        val rows = assertNotNull(world.ui.fund).donate.goods
        val stone = rows.first { it.itemId == ItemIds.STONE }
        assertEquals("Give 20 kg stone · worth ₱100", stone.label, "₱100 missing at ₱5 a kg")
        assertTrue(stone.enabled)
        val gravel = rows.first { it.itemId == ItemIds.GRAVEL }
        assertEquals("Give 10 kg gravel · worth ₱40", gravel.label)

        world.onAction(WorldAction.DonateGoods(ItemIds.STONE))
        assertEquals(Action.DonateGoods(ItemIds.STONE, 20), game.sent.last())
        assertEquals(30, player.inventory.count(ItemIds.STONE))
        assertEquals("Thank you! 20 kg stone to the road repair.", world.ui.toast?.message)
        val after = assertNotNull(world.ui.fund).donate.goods.first { it.itemId == ItemIds.STONE }
        assertFalse(after.enabled)
        assertEquals("Fully funded", after.why)
    }

    @Test
    fun theChiefDeskHasProjectsBesidePermits() = runTest {
        road()
        fake.update { it.build(TownProject.WAITING_SHED) }
        human { it.copy(cash = 10_000) }
        val world = world()
        world.openDonate()
        world.onAction(WorldAction.SetDonateAmount(1_000))
        world.onAction(WorldAction.DonateMoney)
        world.onAction(WorldAction.CloseSheet)

        world.onAction(WorldAction.Moved(BY_THE_DESK))
        assertEquals(Verb.Pass, world.ui.inReach?.verb, "the context button stays Permits")
        assertTrue(world.ui.projectsButton)
        world.onAction(WorldAction.OpenProjects)
        val sheet = assertNotNull(world.ui.projects)
        assertFalse(world.ui.projectsButton, "the button goes while the sheet is open")
        assertEquals("₱10,200 of ₱15,000", sheet.card?.progress)
        assertEquals(listOf(DonorRow("${player.name} (you)", "₱1,000", you = true)), sheet.donors)
        assertEquals(
            listOf(
                TownProject.FISHING_PIER,
                TownProject.BASKETBALL_COURT,
                TownProject.COVERED_MARKET,
                TownProject.HEALTH_CENTER,
                TownProject.PUBLIC_SCHOOL,
            ),
            sheet.nextUp.map { it.project },
            "the AI Chief's order, without the running and the built",
        )
        val pier = sheet.nextUp.first()
        assertEquals("₱40,000", pier.cost)
        assertEquals("+20 residents", pier.residents)
        assertEquals("Opens the coast", pier.opens)
        assertEquals("+10 residents", sheet.nextUp[1].residents)
        assertNull(sheet.nextUp[1].opens)
        assertEquals("+40 residents", sheet.nextUp.last().residents)
        assertEquals(listOf("Waiting shed"), sheet.built)

        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.projects)
        world.onAction(WorldAction.Moved(BY_THE_FUND))
        assertFalse(world.ui.projectsButton, "only at the chief desk")
    }

    @Test
    fun theTopDonorsAreTheFiveBiggest() {
        val s = fake.game.value!!.state
        val donors = (1..7).associate { "p$it" to it * 100L }
        val sheet = s.copy(townProject = ProjectRun(TownProject.QUARRY_ROAD, 2_800, donors, startedOn = 1))
            .projectSheet(s.players.first { it.human })
        assertEquals(listOf("₱700", "₱600", "₱500", "₱400", "₱300"), sheet.donors.map { it.pesos })
        assertTrue(sheet.donors.none { it.you })
    }

    @Test
    fun theMorningAfterAProjectIsFinishedSaysSo() = runTest {
        val day = state.date.day
        road(funded = 15_000, buildingFrom = day, doneOn = day)
        val world = world()
        game.act(Action.Sleep)
        assertEquals(
            "The road repair is finished. The jeep runs to the quarry now.",
            world.ui.morning?.today?.first(),
        )
        assertTrue(TownProject.QUARRY_ROAD in state.projects)
        assertEquals(listOf("The road repair is finished."), state.projectNews(), "the paper the morning after")
    }

    @Test
    fun eachProjectHasItsMorningLine() {
        val s = fake.game.value!!.state
        assertEquals(
            "The fishing pier is finished. Fishing at the coast is open.",
            s.projectFinishedLine(TownProject.FISHING_PIER),
        )
        assertEquals(
            "The basketball court is finished. The village grew: +10 residents.",
            s.projectFinishedLine(TownProject.BASKETBALL_COURT),
        )
        assertEquals(
            "The health center is finished. The village grew: +40 residents.",
            s.projectFinishedLine(TownProject.HEALTH_CENTER),
        )
        TownProject.entries.forEach { assertTrue(s.projectFinishedLine(it).length <= 70, it.name) }
    }

    @Test
    fun theBarShowsOnThePhoneAndInThePaper() {
        val s0 = fake.game.value!!.state
        val me = s0.players.first { it.human }
        assertNull(s0.projectBarLine())
        assertTrue(s0.villageToday(me).none { it.startsWith("Road repair") })

        val funding = s0.withRoad(9_200)
        assertEquals("Road repair: 61% funded", funding.projectBarLine())
        assertTrue("Road repair: 61% funded" in funding.villageToday(me))
        assertTrue("Road repair: 61% funded" in funding.villageDaily().news)
        assertNull(funding.villageDaily().newsEmpty)

        val day = s0.date.day
        val building = s0.withRoad(15_000, buildingFrom = day, doneOn = day + 2)
        assertEquals("Road repair: building, 3 days left", building.projectBarLine())
        assertTrue("Road repair: building, 3 days left" in building.villageToday(me))
        assertEquals("Road repair: building, done tonight", s0.withRoad(15_000, day, day).projectBarLine())

        val after = s0.copy(
            lastNight = NightSummary(
                night = s0.date,
                players = emptyList(),
                weatherTomorrow = Weather.CLEAR,
                projectFinished = TownProject.QUARRY_ROAD,
            ),
        )
        assertTrue("The road repair is finished." in after.villageDaily().news)
    }

    @Test
    fun theQuarryStopSaysHowTheRoadIsGoing() {
        val s0 = fake.game.value!!.state
        val me = s0.players.first { it.human }
        val blocked = assertNotNull(s0.withRoad(9_200).stopVerb(me).blocked)
        assertEquals("No road", blocked.label)
        assertTrue(blocked.detail.endsWith("Road repair: 61% funded."), blocked.detail)
        assertFalse(assertNotNull(s0.stopVerb(me).blocked).detail.contains("funded"))
    }

    private fun GameState.withRoad(funded: Long, buildingFrom: Int? = null, doneOn: Int? = null) = copy(
        townProject = ProjectRun(
            TownProject.QUARRY_ROAD,
            funded,
            startedOn = 1,
            buildingFrom = buildingFrom,
            doneOn = doneOn,
        ),
    )

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_FUND = Tile(9, 1)
        val BY_THE_DESK = Tile(6, 2)
    }
}
