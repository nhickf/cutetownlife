package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.data.TutorialProgress
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Bedtime
import com.creativegrpcx.cutetownlife.core.sim.DailyGoal
import com.creativegrpcx.cutetownlife.core.sim.DailyGoalKind
import com.creativegrpcx.cutetownlife.core.sim.DailyGoalTunables
import com.creativegrpcx.cutetownlife.core.sim.DailyGoals
import com.creativegrpcx.cutetownlife.core.sim.DailyReward
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.dailyGoalsOf
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMiddle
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

/** CTL-880: Today's chip and sheet, the auto-claim, and the phone's "Today in the village" lines. */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository(openTutorial = TutorialProgress())

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val running get() = game.game.value!!

    private fun human(change: (Player) -> Player) = game.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private val goalsToday get() = running.state.date.day

    private fun goals(vararg goal: DailyGoal) = DailyGoals(goalsToday, goal.toList())

    private val water = DailyGoal(DailyGoalKind.WATER_PLANTS, 4, DailyReward.XP)
    private val shift = DailyGoal(DailyGoalKind.WORK_SHIFT, 1, DailyReward.PESOS)
    private val talk = DailyGoal(DailyGoalKind.TALK_VILLAGERS, 2, DailyReward.FRIENDSHIP)

    @Test
    fun theChipCountsCompleteGoalsAndTheSheetListsThem() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.FARMER))
        val world = world()
        val today = assertNotNull(world.ui.today)
        assertEquals(3, today.goals.size)
        assertEquals("Today 0/3", today.chip)
        assertEquals("All three: +₱250", today.bonus)
        assertTrue(today.goals.all { it.where.isNotEmpty() && it.reward.isNotEmpty() })

        human { it.copy(daily = goals(water.copy(done = 2), shift, talk)) }
        val rows = world.ui.today!!.goals
        assertEquals(listOf("Water 4 plants", "Work a shift", "Talk to 2 villagers"), rows.map { it.label })
        assertEquals("2 / 4", rows[0].progress)
        assertEquals(0.5f, rows[0].fraction)
        assertEquals(listOf("+15 XP", "₱100", "Pilar's friendship"), rows.map { it.reward })
        assertEquals("Your field", rows[0].where)
    }

    @Test
    fun theFirstSeasonSectionIsOnlyInTheFirstSeason() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.FARMER))
        val world = world()
        val season = assertNotNull(world.ui.today!!.season)
        assertEquals(
            listOf("Harvest 50 kg", "Sell at your stall on 5 days", "Save ₱5,000"),
            season.rows.map {
                it.label
            },
        )
        assertEquals("Goals 0/3", season.chip)

        // After the gift the section goes; Today stays.
        human { it.copy(goalGiftClaimed = true) }
        assertNull(world.ui.today!!.season)
        assertNotNull(world.ui.today)
        assertNull(world.ui.goals)
    }

    @Test
    fun theSheetOpensAndBackClosesIt() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.WORKER))
        val world = world()
        world.onAction(WorldAction.OpenGoals)
        assertTrue(world.ui.goalsOpen)
        world.onAction(WorldAction.Back)
        assertFalse(world.ui.goalsOpen)
    }

    @Test
    fun aFinishedGoalIsClaimedOnceWithAToast() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.WORKER))
        val world = world()
        val before = running.player.cash
        human { it.copy(daily = goals(shift.copy(done = 1), talk, water)) }
        assertEquals(before + 100, running.player.cash)
        val daily = running.state.dailyGoalsOf(running.player.id)
        assertEquals(listOf(true, false, false), daily.goals.map { it.claimed })
        assertEquals("Today: Work a shift done · ₱100", world.ui.toast!!.message)
        assertEquals("Today 1/3", world.ui.today!!.chip)

        // Another state with the goal already paid sends nothing more.
        human { it.copy(cash = it.cash) }
        assertEquals(before + 100, running.player.cash)
    }

    @Test
    fun allThreePayTheBonusAndTheChipTicks() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.WORKER))
        val world = world()
        val before = running.player.cash
        val meal = shift.copy(kind = DailyGoalKind.EAT_MEAL)
        human {
            it.copy(
                daily = goals(
                    shift.copy(done = 1),
                    talk.copy(kind = DailyGoalKind.GIVE_GIFT, target = 1, done = 1),
                    meal.copy(done = 1),
                ),
            )
        }
        // Two pesos goals (₱100 each) and a friendship one, then the bonus.
        assertEquals(before + 100 + 100 + 250, running.player.cash)
        assertEquals("Today ✓", world.ui.today!!.chip)
        assertEquals("Bonus paid", world.ui.today!!.bonus)
        assertTrue(world.ui.toast!!.message.contains("All done! +₱250"))
    }

    @Test
    fun nothingIsClaimedWhileAsleep() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.WORKER))
        world()
        val before = running.player.cash
        human { it.copy(bedtime = Bedtime(Clock.DAY_START, passedOut = false), daily = goals(shift.copy(done = 1))) }
        assertEquals(before, running.player.cash)
        assertFalse(running.state.dailyGoalsOf(running.player.id).goals.first().claimed)
    }

    @Test
    fun theLabelsWheresAndRewardsReadWell() {
        val tunables = DailyGoalTunables()
        DailyGoalKind.entries.forEach {
            assertTrue(dailyGoalLabel(it, 3).length <= 50, it.name)
            assertTrue(dailyGoalWhere(it).length <= 50, it.name)
        }
        assertEquals("Water 1 plant", dailyGoalLabel(DailyGoalKind.WATER_PLANTS, 1))
        assertEquals("Break 3 rocks", dailyGoalLabel(DailyGoalKind.MINE_ROCKS, 3))
        assertEquals("The quarry or the cave", dailyGoalWhere(DailyGoalKind.MINE_ROCKS))
        assertEquals("₱100", dailyRewardLabel(DailyReward.PESOS, tunables))
        assertEquals("+15 XP", dailyRewardLabel(DailyReward.XP, tunables))
        assertEquals("Pilar's friendship", dailyRewardLabel(DailyReward.FRIENDSHIP, tunables))
    }

    // ---- The phone's "Today in the village" ----

    private suspend fun started(): GameState {
        game.newGame(1, NewGame("Ana", "San Roque", Role.FARMER))
        return running.state
    }

    private fun request(id: Int, taken: String? = null, due: Int = 3) = Request(
        id,
        requester = "mel",
        itemId = "tomato",
        count = 3,
        pay = 100,
        postedOn = 1,
        dueDay = due,
        takenBy = taken,
    )

    @Test
    fun aQuietDayHasOneLine() = runTest {
        val s = started().copy(requests = emptyList(), date = GameDate(2))
        assertEquals(listOf(VILLAGE_TODAY_QUIET), s.villageToday(s.players.first { it.human }))
    }

    @Test
    fun requestsAreCountedAndTheOnesDueToday() = runTest {
        val s0 = started()
        val me = s0.players.first { it.human }
        val s = s0.copy(
            date = GameDate(2),
            requests = listOf(request(1), request(2), request(3, taken = me.id, due = 2)),
        )
        assertEquals(
            listOf("2 requests on the board", "You have 1 request due today"),
            s.villageToday(me),
        )
        val one = s.copy(requests = listOf(request(1)))
        assertEquals("1 request on the board", one.villageToday(me).single())
    }

    @Test
    fun aBirthdayAFestivalAndPaydayShowUp() = runTest {
        val s0 = started().copy(requests = emptyList())
        val me = s0.players.first { it.human }
        // Joel's birthday: Dry 1.
        assertEquals(listOf("It's Joel's birthday"), s0.copy(date = GameDate(1)).villageToday(me))
        // The Summer Fruit Fair: Dry 10.
        // CTL-927: on a food-cart day the festival stalls are for rent.
        assertEquals(
            listOf("Summer Fruit Fair today · rent a festival stall from 12:00"),
            s0.copy(date = GameDate(10)).villageToday(me),
        )
        // Payday: Dry 15.
        assertEquals(listOf("Payday: the market is busy"), s0.copy(date = GameDate(15)).villageToday(me))
        // Mel's birthday: Rainy 11 = day 39.
        assertEquals(listOf("It's Mel's birthday"), s0.copy(date = GameDate(39)).villageToday(me))
    }

    @Test
    fun aPriceSpikeNamesTheBiggestRise() = runTest {
        val s0 = started().copy(requests = emptyList(), date = GameDate(2))
        val me = s0.players.first { it.human }
        val good = Wholesale.goods(s0.tunables).sorted().first()
        val now = s0.wholesaleMiddle(good)
        // Yesterday's middle was 80% of today's: +25%.
        val s = s0.copy(middleHistory = mapOf(good to listOf(now * 80 / 100, now)))
        val line = s.villageToday(me).single()
        assertTrue(line.endsWith("% at the market"), line)
        assertTrue(line.contains(" up "), line)
        // 10% is no spike.
        val calm = s0.copy(middleHistory = mapOf(good to listOf(now * 91 / 100, now)))
        assertEquals(VILLAGE_TODAY_QUIET, calm.villageToday(me).single())
    }

    @Test
    fun thePhoneHomeCarriesTheLines() = runTest {
        val s = started().copy(date = GameDate(15), requests = emptyList())
        val home = s.phoneHome(s.players.first { it.human }, unread = false)
        assertEquals(listOf("Payday: the market is busy"), home.village)
    }
}
