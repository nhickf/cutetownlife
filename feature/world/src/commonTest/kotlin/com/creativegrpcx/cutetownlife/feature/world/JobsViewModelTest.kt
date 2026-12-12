package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.shiftCost
import com.creativegrpcx.cutetownlife.core.sim.shiftPay
import com.creativegrpcx.cutetownlife.core.sim.townLevel
import com.creativegrpcx.cutetownlife.core.sim.xp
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

/** The jobs board and a shift through the world screen, on the real engine (CTL-810, D-204). */
@OptIn(ExperimentalCoroutinesApi::class)
class JobsViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            // Today's auto-claim (CTL-880) is not what these tests send.
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun aNewWorker() = runTest { fresh(Role.WORKER) }

    private suspend fun fresh(role: Role) {
        fake.newGame(1, NewGame(role = role))
        fake.update {
            it.copy(players = it.players.map { p -> if (p.human) p.copy(stamina = 500, cash = 1_000) else p })
        }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private suspend fun at(clock: Clock) {
        game.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    /** Beside the jobs board with its sheet open. */
    private fun WorldViewModel.openBoard() {
        onAction(WorldAction.Moved(BY_THE_BOARD))
        assertEquals(Verb.Jobs, ui.inReach?.verb)
        assertNull(ui.inReach?.blocked)
        onAction(WorldAction.Use)
        assertNotNull(ui.jobs)
    }

    private fun WorldViewModel.row(job: Job) = assertNotNull(ui.jobs).rows.single { it.job == job }

    private fun expectedPay(): Long =
        engine.tunables.shiftPay(player.level(Skill.LABOR), player.role, engine.wageIndexPermille)

    @Test
    fun choosingAJobBeforeItsStartWaitsThenWorks() = runTest {
        at(Clock.at(12, 40))
        val vm = world()
        vm.openBoard()
        val row = vm.row(Job.CONSTRUCTION)
        assertEquals("Wait 20 min, then work", row.button)
        assertTrue(row.enabled)
        assertEquals(listOf("07:00", "13:00"), row.starts.map { it.time })
        assertEquals(listOf(true, false), row.starts.map { it.past })

        val before = player
        vm.onAction(WorldAction.WorkJob(Job.CONSTRUCTION))

        assertEquals(listOf(Action.Wait(20), Action.WorkShift(Job.CONSTRUCTION)), game.sent)
        assertEquals(Clock.at(17, 0), player.clock)
        assertEquals(1, player.shiftsToday)
        assertEquals(expectedPay(), player.wagesDue)
        assertEquals(before.stamina - engine.tunables.shiftCost(1).stamina, player.stamina)
        assertNull(vm.ui.jobs, "the board closes")
        val card = assertNotNull(vm.ui.shift)
        assertEquals("Construction helper", card.job)
        assertEquals("13:00", card.start.toString())
        assertEquals("17:00", card.end.toString())
    }

    @Test
    fun atAStartTimeTheButtonJustSaysWork() = runTest {
        at(Clock.at(7, 0))
        val vm = world()
        vm.openBoard()
        assertEquals("Work", vm.row(Job.CONSTRUCTION).button)
        vm.onAction(WorldAction.WorkJob(Job.CONSTRUCTION))
        assertEquals(listOf<Action>(Action.WorkShift(Job.CONSTRUCTION)), game.sent)
    }

    @Test
    fun afterTwoShiftsTheBoardShowsTheLimit() = runTest {
        at(Clock.at(7, 0))
        val vm = world()
        vm.openBoard()
        vm.onAction(WorldAction.WorkJob(Job.CONSTRUCTION))
        vm.onAction(WorldAction.DismissShift)
        // 11:00: a delivery starts every hour.
        vm.openBoard()
        vm.onAction(WorldAction.WorkJob(Job.DELIVERY))
        assertEquals(2, player.shiftsToday)
        vm.onAction(WorldAction.DismissShift)

        vm.openBoard()
        val board = assertNotNull(vm.ui.jobs)
        assertEquals("Both shifts done today", board.shifts)
        // The town jobs are still locked at Village (CTL-996): the lock reads before the day's limit.
        val (town, side) = board.rows.partition { it.job.townLevel != null }
        assertTrue(side.all { !it.enabled && it.button == "Worked today" }, "$side")
        assertTrue(town.all { !it.enabled && it.button == "Opens at Town level" }, "$town")

        val wages = player.wagesDue
        game.sent.clear()
        vm.onAction(WorldAction.WorkJob(Job.PORTER))
        assertEquals("You've worked both shifts today (2 a day).", vm.ui.toast?.message)
        assertEquals(wages, player.wagesDue)
        assertEquals(2, player.shiftsToday)
        assertTrue(game.sent.isEmpty(), "nothing reaches the engine: ${game.sent}")
    }

    @Test
    fun theHeaderCountsTheShiftsAndShowsTheWorkersPay() = runTest {
        val vm = world()
        vm.openBoard()
        val board = assertNotNull(vm.ui.jobs)
        assertEquals("Shift 1 of 2", board.shifts)
        assertEquals("+19% pay (worker)", board.perk) // CTL-851: the perk 15 -> 19
        assertEquals("Now 05:00", board.clock)
        assertEquals(pesos(expectedPay()), board.rows.first().pay)
        assertEquals("4 h · 25 stamina · paid tonight", board.rows.first().cost)
    }

    @Test
    fun aFarmerHasNoWorkerPerkAndTheBasePay() = runTest {
        fresh(Role.FARMER)
        val vm = world()
        vm.openBoard()
        assertNull(assertNotNull(vm.ui.jobs).perk)
        vm.onAction(WorldAction.WorkJob(Job.PORTER))
        val card = assertNotNull(vm.ui.shift)
        assertEquals("+${pesos(expectedPay())} tonight", card.pay)
        assertEquals(engine.tunables.shiftRate, expectedPay())
    }

    @Test
    fun theDoneCardsPayIsTheEnginesAtTheBaseAndAtAnotherWageIndex() = runTest {
        val vm = world()
        vm.openBoard()
        vm.onAction(WorldAction.WorkJob(Job.PORTER))
        assertEquals("+${pesos(expectedPay())} tonight", assertNotNull(vm.ui.shift).pay)
        // The worker's 19% (CTL-851, was 15): 375 x 1.19 = 446.25 -> 446 at the base index.
        assertEquals(446L, expectedPay())

        fake.update { it.copy(wageIndexPermille = 1_100) }
        vm.onAction(WorldAction.DismissShift)
        vm.openBoard()
        vm.onAction(WorldAction.WorkJob(Job.CORNER_STORE))
        assertEquals(1_100, engine.wageIndexPermille)
        val card = assertNotNull(vm.ui.shift)
        assertEquals(engine.tunables.shiftPay(1, Role.WORKER, 1_100), expectedPay())
        assertEquals("+${pesos(expectedPay())} tonight", card.pay)
        assertTrue(expectedPay() > 431L)
    }

    @Test
    fun theNightSummaryShowsTheWagesAsTheFlow() = runTest {
        val vm = world()
        vm.openBoard()
        vm.onAction(WorldAction.WorkJob(Job.PORTER))
        val pay = expectedPay()
        assertEquals(pay, player.wagesDue)
        game.act(Action.Sleep)

        val sheet = assertNotNull(vm.ui.night)
        val wages = sheet.today.single { it.label == "Wages" }
        assertEquals(pay, wages.amount)
        assertEquals(0L, player.wagesDue)
    }

    @Test
    fun reachingLaborTwoSaysWhatItGives() = runTest {
        fake.update { s ->
            s.copy(
                players = s.players.map {
                    if (it.human) it.copy(skillMilliXp = it.skillMilliXp + (Skill.LABOR to 99_000L)) else it
                },
            )
        }
        assertEquals(1, player.level(Skill.LABOR))
        val vm = world()
        vm.openBoard()
        vm.onAction(WorldAction.WorkJob(Job.PORTER))

        assertEquals(2, player.level(Skill.LABOR))
        val card = assertNotNull(vm.ui.shift)
        assertEquals(listOf("Labor level 2! Shifts now cost 10% less stamina"), card.levelUps)
        assertEquals("${player.xp(Skill.LABOR)} / ${Balance.XP_FOR_LEVEL[2]} to level 3", card.bar)
        assertTrue(card.xp.endsWith("(core +25%)"), card.xp)
        // The next shift costs less stamina: the board says so.
        vm.onAction(WorldAction.DismissShift)
        vm.openBoard()
        assertEquals("4 h · 23 stamina · paid tonight", vm.row(Job.CORNER_STORE).cost)
    }

    @Test
    fun aPorterWhoMissedTheStartWaitsUntilTomorrow() = runTest {
        at(Clock.at(6, 0))
        val vm = world()
        vm.openBoard()
        val porter = vm.row(Job.PORTER)
        assertFalse(porter.enabled)
        assertEquals("Next: 05:00 tomorrow", porter.button)
        assertTrue(porter.starts.single().past)
        vm.onAction(WorldAction.WorkJob(Job.PORTER))
        assertTrue(game.sent.isEmpty())
        assertNotNull(vm.ui.toast)
    }

    @Test
    fun tooTiredAndTooLate() = runTest {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(stamina = 20) else it }) }
        val vm = world()
        vm.openBoard()
        assertEquals("Too tired", vm.row(Job.PORTER).button)
        assertFalse(vm.row(Job.PORTER).enabled)

        fake.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(stamina = 500) else it }) }
        // The default starts all end in time; a late start (23:00 + 4 h = 03:00) is after the day's 02:00.
        fake.update {
            it.copy(
                tunables = it.tunables.copy(
                    shiftStarts =
                        it.tunables.shiftStarts + (Job.DELIVERY to listOf(Clock.at(23, 0))),
                ),
            )
        }
        at(Clock.at(22, 30))
        assertEquals("Too late", vm.row(Job.DELIVERY).button)
        assertFalse(vm.row(Job.DELIVERY).enabled)
    }

    private companion object {
        val BY_THE_BOARD = Tile(16, 1)
    }
}
