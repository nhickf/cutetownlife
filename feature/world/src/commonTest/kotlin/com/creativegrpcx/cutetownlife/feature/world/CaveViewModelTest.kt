package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MiningDanger
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.build
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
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

/** The cave and its cave-ins through the world screen, on the real engine (CTL-805, D-1103, M12). */
@OptIn(ExperimentalCoroutinesApi::class)
class CaveViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()
        val outcomes = mutableListOf<Outcome>()

        override suspend fun act(action: Action): Outcome? {
            // Today's auto-claim (CTL-880) is not what these tests send.
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)?.also { outcomes += it }
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun aNewWorker() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        fake.update { it.build(TownProject.QUARRY_ROAD) }
        human { it.copy(stamina = 500, mining = it.mining.copy(pass = true)) }
        game.act(Action.Wait(Clock.at(6, 0).minutes - player.clock.minutes))
        game.sent.clear()
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun danger(danger: MiningDanger, injuryPercent: Int = 50) {
        fake.update { s: GameState ->
            s.copy(
                tunables = s.tunables.copy(
                    mining = s.tunables.mining.copy(danger = danger, keepSwingingInjuryPercent = injuryPercent),
                ),
            )
        }
    }

    /** Takes the jeep to the quarry and stands at the cave mouth. */
    private fun WorldViewModel.toTheCaveMouth() {
        onAction(WorldAction.Moved(Tile(13, 4)))
        onAction(WorldAction.Use)
        onAction(WorldAction.Travel(walk = false))
        assertEquals("quarry", ui.map?.id)
        onAction(WorldAction.Moved(CAVE_MOUTH))
        assertEquals(Verb.Cave, ui.inReach?.verb)
    }

    /** In the cave on floor 1. */
    private fun WorldViewModel.inTheCave() {
        toTheCaveMouth()
        onAction(WorldAction.Use)
        assertNotNull(ui.caveMouth)
        onAction(WorldAction.EnterCave(1))
        assertEquals(1, player.mining.floor)
    }

    @Test
    fun theCaveMouthSheetOffersFloorOneAndTheElevatorFloorsReached() = runTest {
        human { it.copy(mining = it.mining.copy(elevator = 10)) }
        val world = world()
        world.toTheCaveMouth()
        world.onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.caveMouth)
        assertEquals(listOf(1, 5, 10), sheet.floors)
        assertEquals("Danger: Mild (warnings, no injuries)", sheet.danger)
        assertTrue(sheet.note.contains("Closed on typhoon days"))
    }

    @Test
    fun goingDownShowsTheFloorFromTheEnginesRocksAndASwingBreaksOne() = runTest {
        val world = world()
        world.inTheCave()
        assertEquals(Action.EnterCave(1), game.sent.last())
        val cave = assertNotNull(world.ui.cave)
        val state = fake.game.value!!.state
        val total = state.tunables.mining.minRocks..state.tunables.mining.maxRocks
        assertTrue(cave.rocks.size in total)
        assertEquals("Floor 1 · ${cave.rocks.size} rocks left", cave.chip)
        assertEquals("Floor 1 · ${cave.rocks.size} rocks left", world.ui.quarry?.floor)
        assertEquals(Verb.Break, world.ui.inReach?.verb)

        val stamina = player.stamina
        world.onAction(WorldAction.Use)
        assertEquals(Action.MineRock, game.sent.last())
        assertEquals(1, player.mining.rocksBroken[1])
        assertEquals(stamina - 8, player.stamina)
        assertEquals(1, world.ui.cave?.rocks?.count { it.broken })
        assertTrue(assertNotNull(world.ui.feedback).floats.any { it.kind == FloatKind.Item })
    }

    @Test
    fun backUpLeavesTheCave() = runTest {
        val world = world()
        world.inTheCave()
        world.onAction(WorldAction.LeaveCave)
        assertEquals(Action.LeaveCave, game.sent.last())
        assertNull(world.ui.cave)
        assertNull(player.mining.floor)
    }

    @Test
    fun theCaveIsClosedWhenHurt() = runTest {
        human { it.copy(mining = it.mining.copy(atQuarry = true, injured = true)) }
        val world = world()
        val verb = fake.game.value!!.state.caveMouthVerb(player)
        assertEquals("Hurt", verb.blocked?.label)
        assertNull(world.ui.cave)
    }

    @Test
    fun aWarningBlocksWalkingAndEveryOtherActionUntilAnswered() = runTest {
        val world = world()
        world.inTheCave()
        human { it.copy(mining = it.mining.copy(warning = true)) }
        val prompt = assertNotNull(world.ui.caveIn)
        assertEquals("[The rock creaks]", prompt.caption)
        assertNull(world.ui.inReach, "no button while the prompt waits")

        val tile = world.ui.tile
        val clock = player.clock
        game.sent.clear()
        world.onAction(WorldAction.Moved(Tile(9, 1)))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.LeaveCave)
        world.onAction(WorldAction.OpenBag)
        assertEquals(tile, world.ui.tile, "walking waits")
        assertTrue(game.sent.isEmpty(), "nothing but the three answers reaches the engine")
        assertEquals(clock, player.clock)
        assertNotNull(world.ui.caveIn)

        // The engine refuses everything else too, so the clock really waits.
        val refused = game.act(Action.Walk(1))
        assertFalse(refused?.accepted == true)
        assertEquals(clock, player.clock)

        world.onAction(WorldAction.StepBack)
        assertEquals(Action.StepBack, game.sent.last())
        assertNull(world.ui.caveIn)
        assertNull(world.ui.cave, "stepping back leaves the cave")
    }

    @Test
    fun shoringUpNeedsABeamAndMakesTheFloorSafeToday() = runTest {
        val world = world()
        world.inTheCave()
        human { it.copy(mining = it.mining.copy(warning = true)) }
        val prompt = assertNotNull(world.ui.caveIn)
        assertFalse(prompt.canShore)
        assertEquals("No support beams", prompt.shoreNote)

        human { it.copy(inventory = it.inventory.add(ItemIds.SUPPORT_BEAM, 1, fake.game.value!!.state.date)) }
        assertTrue(assertNotNull(world.ui.caveIn).canShore)
        world.onAction(WorldAction.ShoreUp)
        assertEquals(Action.ShoreUp, game.sent.last())
        assertNull(world.ui.caveIn)
        assertTrue(1 in player.mining.shored)
        assertTrue(assertNotNull(world.ui.cave).chip.endsWith("· safe today"))
        assertEquals("Shored up. Floor 1 is safe today.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
    }

    @Test
    fun keepSwingingUnderMildNeverShowsAnInjury() = runTest {
        danger(MiningDanger.MILD, injuryPercent = 100)
        val world = world()
        world.inTheCave()
        human { it.copy(mining = it.mining.copy(warning = true)) }
        world.onAction(WorldAction.KeepSwinging)
        assertEquals(Action.KeepSwinging, game.sent.last())
        assertNull(world.ui.injury)
        assertFalse(player.mining.injured)
        assertEquals(1, player.mining.floor, "still in the cave")
        assertEquals(1, player.mining.rocksBroken[1], "the rock broke as usual")
        assertNull(world.ui.caveIn)
    }

    @Test
    fun hurtUnderRealShowsTheInjuryCardAndTheHealerTreatsIt() = runTest {
        danger(MiningDanger.REAL, injuryPercent = 100)
        val world = world()
        world.inTheCave()
        human { it.copy(mining = it.mining.copy(warning = true)) }
        assertTrue(assertNotNull(world.ui.caveIn).danger.orEmpty().contains("hurt"))
        world.onAction(WorldAction.KeepSwinging)

        val card = assertNotNull(world.ui.injury)
        assertTrue(player.mining.injured)
        assertEquals(20, player.stamina)
        assertEquals(20, card.stamina)
        assertTrue(card.canPay)
        assertEquals("village-v1", world.ui.map?.id, "carried out of the quarry")
        assertNull(world.ui.cave)

        val cash = player.cash
        world.onAction(WorldAction.TreatInjury)
        assertEquals(Action.TreatInjury, game.sent.last())
        assertNull(world.ui.injury)
        assertFalse(player.mining.injured)
        assertTrue(player.cash < cash)
    }

    @Test
    fun restingADayClosesTheCardAndKeepsTheInjury() = runTest {
        danger(MiningDanger.REAL, injuryPercent = 100)
        val world = world()
        world.inTheCave()
        human { it.copy(mining = it.mining.copy(warning = true)) }
        world.onAction(WorldAction.KeepSwinging)
        assertNotNull(world.ui.injury)
        game.sent.clear()
        world.onAction(WorldAction.RestADay)
        assertNull(world.ui.injury)
        assertTrue(game.sent.isEmpty())
        assertTrue(player.mining.injured, "the night heals it, waking at half stamina")
    }

    @Test
    fun theLadderShowsOnceABrokenRockHidesIt() = runTest {
        val world = world()
        world.inTheCave()
        // Break rocks until the engine's floor shows a ladder, as a player would; at most the floor's rocks.
        var swings = 0
        while (world.ui.cave?.ladderFound == false && world.ui.inReach?.blocked == null && swings < 12) {
            world.onAction(WorldAction.Use)
            swings++
        }
        val cave = assertNotNull(world.ui.cave)
        if (cave.ladderFound) {
            assertEquals(Verb.Down, world.ui.inReach?.verb)
            assertEquals("A ladder! Floor 2 is below.", world.ui.toast?.message)
            world.onAction(WorldAction.Use)
            assertEquals(Action.DescendLadder, game.sent.last())
            assertEquals(2, player.mining.floor)
        } else {
            assertEquals("No rocks", world.ui.inReach?.blocked?.label, "a floor without a ladder is done")
        }
    }

    private companion object {
        val CAVE_MOUTH = Tile(6, 6)
    }
}
