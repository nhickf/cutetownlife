package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.data.TutorialProgress
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tally
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.tool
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

/** CTL-607: Grandma Pilar's tips day by day and her first-season goals, on the real engine. */
@OptIn(ExperimentalCoroutinesApi::class)
class TutorialViewModelTest {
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

    /** Every tip shown today, in order, by tapping Next until none is left. */
    private fun WorldViewModel.readToday(): List<TutorialStep> {
        val shown = mutableListOf<TutorialStep>()
        while (true) {
            val tip = ui.tip ?: return shown
            shown += tip.step
            assertEquals(shown.size, tip.index)
            onAction(WorldAction.NextTip)
        }
    }

    /** Sleeps through the night and puts the night summary and the morning card away. */
    private suspend fun WorldViewModel.nextDay() {
        game.act(Action.Sleep)
        assertNull(ui.tip, "no tip over the night summary")
        onAction(WorldAction.DismissNight)
        assertNull(ui.tip, "no tip over the morning card")
        onAction(WorldAction.DismissMorning)
    }

    @Test
    fun eachStepShowsOnItsDayAndOnlyOnce() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.FARMER))
        val world = world()

        val day1 = world.readToday()
        assertEquals(listOf(TutorialStep.MOVE, TutorialStep.CONTEXT, TutorialStep.EATING, TutorialStep.GOALS), day1)
        assertTrue(day1.all { it.day == 1 })
        assertEquals(day1.map { it.id }.toSet(), running.tutorial.seen)
        // Shown once: the saved progress gives no more tips for day 1.
        assertNull(tipFor(running))

        val expected = mapOf(
            2 to listOf(TutorialStep.SPOILAGE, TutorialStep.STALL),
            3 to listOf(TutorialStep.MARKET),
            4 to listOf(TutorialStep.STORMS),
            5 to listOf(TutorialStep.PROJECT),
            6 to emptyList(),
            7 to emptyList(),
        )
        for ((day, steps) in expected) {
            world.nextDay()
            assertEquals(GameDate(day), running.state.date)
            assertEquals(steps, world.readToday(), "day $day")
        }
        assertEquals(TutorialStep.entries.map { it.id }.toSet(), running.tutorial.seen)
    }

    @Test
    fun aTipNotReadOnItsDayDoesntComeBackLater() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.FARMER))
        val world = world()
        assertEquals(TutorialStep.MOVE, world.ui.tip?.step)
        world.nextDay()
        assertEquals(TutorialStep.SPOILAGE, world.ui.tip?.step)
    }

    @Test
    fun theTipsNameThePlayerTheVillageAndTheRolesGoals() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.WORKER))
        val world = world()
        assertTrue(world.ui.tip!!.lines.first().contains("San Roque, Ana"))
        repeat(3) { world.onAction(WorldAction.NextTip) }
        val goals = world.ui.tip!!
        assertEquals(TutorialStep.GOALS, goals.step)
        assertTrue(goals.last)
        assertTrue(goals.lines.any { it.contains("Work 20 shifts") })
        assertTrue(goals.lines.any { it.contains("Reach Labor 3") })
        assertTrue(goals.lines.last().contains("₱1,000"))
    }

    @Test
    fun skippingAsksFirstThenNoTipShows() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.FARMER))
        val world = world()
        world.onAction(WorldAction.SkipTutorial)
        assertTrue(world.ui.skipConfirm)
        world.onAction(WorldAction.ConfirmSkip(skip = false))
        assertFalse(world.ui.skipConfirm)
        assertEquals(TutorialStep.MOVE, world.ui.tip?.step)

        world.onAction(WorldAction.SkipTutorial)
        world.onAction(WorldAction.ConfirmSkip(skip = true))
        assertNull(world.ui.tip)
        assertTrue(running.tutorial.skipped)
        world.nextDay()
        assertNull(world.ui.tip)
        // The goals stay.
        assertNotNull(world.ui.goals)
    }

    @Test
    fun aGoalCompletesFromEngineStateAndTheGiftComesOnce() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.FARMER))
        val world = world()
        val goals = world.ui.goals!!
        assertEquals("Goals 0/3", goals.chip)
        assertEquals(
            listOf("Harvest 50 kg", "Sell at your stall on 5 days", "Save ₱5,000"),
            goals.rows.map {
                it.label
            },
        )
        assertTrue(goals.gift.contains("a tier 2 watering can"))
        world.onAction(WorldAction.OpenGoals)
        assertTrue(world.ui.goalsOpen)
        world.onAction(WorldAction.CloseGoals)

        // The engine's tally moves the goals: 52 kg harvested is one done.
        human { it.copy(tally = Tally(harvestedKg = 52)) }
        assertEquals("Goals 1/3", world.ui.goals!!.chip)
        assertEquals("50 / 50 kg", world.ui.goals!!.rows[0].progress)
        assertTrue(world.ui.goals!!.rows[0].complete)

        // All three: Grandma Pilar's gift, and the chip goes.
        human { it.copy(tally = Tally(harvestedKg = 52, stallSaleDays = 5), cash = 5_000) }
        assertTrue(running.player.goalGiftClaimed)
        assertEquals(2, running.player.tool(Tool.WATERING_CAN).tier)
        assertNull(world.ui.goals)
        assertTrue(world.ui.toast!!.message.contains("a tier 2 watering can"))
    }

    @Test
    fun aFisherSeesItsGoalsAndGetsTheTier2Rod() = runTest {
        game.newGame(1, NewGame("Ana", "San Roque", Role.FISHER))
        val world = world()
        val goals = world.ui.goals!!
        assertEquals("Goals 0/3", goals.chip)
        assertEquals(listOf("Catch 60 kg of fish", "Reach Fishing 3", "Save ₱6,000"), goals.rows.map { it.label })
        assertTrue(goals.gift.contains("a tier 2 rod"))

        human { it.copy(tally = Tally(fishKg = 12)) }
        assertEquals("12 / 60 kg", world.ui.goals!!.rows[0].progress)
        assertEquals("Level 1 / 3", world.ui.goals!!.rows[1].progress)

        human {
            it.copy(
                tally = Tally(fishKg = 60),
                skillMilliXp = mapOf(Skill.FISHING to 10_000_000),
                cash = 6_000,
            )
        }
        assertTrue(running.player.goalGiftClaimed)
        assertEquals(2, running.player.tool(Tool.ROD).tier)
        assertNull(world.ui.goals)
        assertTrue(world.ui.toast!!.message.contains("a tier 2 rod"))
    }

    @Test
    fun aGameFromBeforeTheTutorialKeepsTheDefaultLook() = runTest {
        val world = world()
        assertTrue(world.ui.look.isEmpty())
        game.newGame(1, NewGame("Ana", "San Roque", Role.FARMER, look = listOf("body/3", "hair/bob-2")))
        assertEquals(listOf("body/3", "hair/bob-2"), world.ui.look)
    }
}
