package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.HeldTool
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.WakeChoice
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

@OptIn(ExperimentalCoroutinesApi::class)
class WorldViewModelTest {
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

    /** Walks [tiles] tiles east along [row] from column [fromX] (the start is (1, 2); the house door is at (6, 2)). */
    private fun WorldViewModel.walkEast(tiles: Int, fromX: Int = 1, row: Int = 2) {
        for (x in fromX + 1..fromX + tiles) onAction(WorldAction.Moved(Tile(x, row)))
    }

    @Test
    fun opensInTheVillageWithTheHud() = runTest {
        val world = world()
        assertEquals("village-v1", world.ui.map?.id)
        assertEquals(Tile(1, 2), world.ui.tile)
        val hud = assertNotNull(world.ui.hud)
        assertEquals("05:00", hud.time)
        assertEquals("Dry 1 · Mon", hud.date, "the HUD names the weekday (CTL-605)")
        assertEquals(pesos(game.game.value!!.player.cash), hud.cash)
        assertEquals(WeatherIcon.Clear, hud.weather)
    }

    @Test
    fun walking12TilesAdvancesTheClockBy2Minutes() = runTest {
        val world = world()
        world.walkEast(5, row = 4)
        assertEquals(Clock(0), game.game.value!!.player.clock, "5 tiles: no minute yet")
        world.walkEast(1, fromX = 6, row = 4)
        assertEquals(Clock(1), game.game.value!!.player.clock, "the 6th tile is a minute")
        world.walkEast(6, fromX = 7, row = 4)
        assertEquals(Clock(2), game.game.value!!.player.clock)
        assertEquals("05:02", world.ui.hud?.time)
    }

    @Test
    fun theSameTileTwiceIsOneTile() = runTest {
        val world = world()
        repeat(12) { world.onAction(WorldAction.Moved(Tile(2, 2))) }
        assertEquals(Clock(0), game.game.value!!.player.clock)
    }

    @Test
    fun theHouseDoorOffersEnterByDayAndSleepFrom18() = runTest {
        val world = world()
        // (5, 2) is next to the door at (6, 2).
        world.walkEast(4)
        assertEquals(Verb.Enter, world.ui.inReach?.verb)
        // Late enough that nobody gathers on the plaza beside the door (CTL-897: thirteen walk their days).
        game.act(Action.Wait(maxOf(SLEEP_AT_DOOR_FROM.minutes, Clock.at(21, 0).minutes)))
        assertEquals(Verb.Sleep, world.ui.inReach?.verb)
    }

    @Test
    fun walkingIntoTheDoorGoesHomeAndBackOut() = runTest {
        val world = world()
        world.walkEast(5)
        assertEquals("house-1", world.ui.map?.id)
        assertEquals(Tile(3, 5), world.ui.tile, "at the house's door spawn")
        world.onAction(WorldAction.Bumped(Tile(3, 6)))
        assertEquals("village-v1", world.ui.map?.id)
        assertEquals(Tile(5, 3), world.ui.tile, "at the village's house-door spawn")
    }

    @Test
    fun sleepingRunsTheNightOnceAndSaves() = runTest {
        val world = world()
        world.walkEast(5)
        // In the house, beside the bed.
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        world.onAction(WorldAction.Moved(Tile(5, 3)))
        assertEquals(Verb.Sleep, world.ui.inReach?.verb)
        world.onAction(WorldAction.Use)
        // Before 18:00 the bed asks first (CTL-876).
        assertEquals(GameDate(1), game.game.value!!.state.date, "nothing runs until the answer")
        world.onAction(WorldAction.ConfirmLateSleep(sleep = true))

        assertEquals(GameDate(2), game.game.value!!.state.date)
        assertEquals(1, game.saves, "the night autosaves once")
        val card = assertNotNull(world.ui.night)
        assertEquals("Dry 1 is done", card.title)
        assertEquals("house-1", world.ui.map?.id)
        assertEquals(Tile(4, 3), world.ui.tile, "woken at the wake spawn, beside the bed (CTL-855)")
        assertEquals("05:00", world.ui.hud?.time)

        world.onAction(WorldAction.DismissNight)
        assertNull(world.ui.night)
        assertEquals("Dry 2 · Tue", world.ui.morning?.title, "then the morning card")
        assertEquals(1, game.saves)
        assertEquals(GameDate(2), game.game.value!!.state.date, "one night, not two")
    }

    @Test
    fun passingOutAt2RunsTheNightAndAsksHowToWake() = runTest {
        val world = world()
        game.act(Action.Wait(Clock.DAY_LENGTH - 1))
        assertEquals("01:59", world.ui.hud?.time)
        assertTrue(world.ui.hud!!.afterMidnight)
        world.walkEast(6, row = 4)

        assertEquals(GameDate(2), game.game.value!!.state.date)
        assertNotNull(world.ui.night)
        val wake = assertNotNull(world.ui.wake, "passing out asks how to wake")
        assertEquals(70, wake.restStamina)
        assertEquals(90, wake.healerStamina)
        // 1% of a new farmer's net worth is under the ₱100 floor.
        assertEquals("₱100", wake.healerFee)

        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.ChooseWake(WakeChoice.REST))
        assertNull(world.ui.wake)
        assertEquals(70, game.game.value!!.player.stamina)
    }

    @Test
    fun thePhoneOpensAndAHotbarSlotIsHeld() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertNotNull(world.ui.phone)
        assertNull(world.ui.toast)
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.phone)
        world.onAction(WorldAction.Hold(1))
        assertEquals(1, world.ui.held)
        assertEquals(Tool.WATERING_CAN, world.ui.hotbar[1].tool)
        assertNull(world.ui.toast)
    }

    /** Back in the village (after a night at home) and below plot 0 at (12, 2), facing it. */
    private fun WorldViewModel.toPlot0() {
        if (ui.map?.id != "village-v1") onAction(WorldAction.Bumped(Tile(3, 6)))
        onAction(WorldAction.Moved(Tile(12, 4)))
        onAction(WorldAction.Moved(Tile(12, 3)))
    }

    private val plot0 get() = game.game.value!!.player.plots[0]

    @Test
    fun theContextVerbForAnEmptyAGrowingADryAndAReadyPlot() = runTest {
        val world = world()
        world.toPlot0()
        assertEquals(Facing.Up, world.ui.facing)
        val empty = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Plant, empty.verb)
        assertEquals(0, empty.plot)
        assertNull(empty.blocked)
        assertEquals("5 min · 3 stamina", empty.cost)

        world.onAction(WorldAction.Use)
        val picker = assertNotNull(world.ui.seedPicker, "Plant opens the seed picker")
        assertEquals("Plot 1 · Empty", picker.title)
        world.onAction(WorldAction.PlantSeed("tomato"))
        assertNull(world.ui.seedPicker)
        assertTrue(plot0 is Plot.Growing)

        // Dry, holding the hoe: the can is needed. Holding the can: Water.
        assertEquals(Verb.Water, world.ui.inReach?.verb)
        assertEquals("Needs can", world.ui.inReach?.blocked?.label)
        world.onAction(WorldAction.Hold(1))
        val dry = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Water, dry.verb)
        assertNull(dry.blocked)

        world.onAction(WorldAction.Use)
        val growing = assertNotNull(world.ui.inReach)
        assertEquals("Watered", growing.blocked?.label, "a watered crop waits for the night")
        world.onAction(WorldAction.Use)
        assertEquals(ToastType.Warning, world.ui.toast?.type, "a tap on the disabled button says why")

        while (plot0 !is Plot.Ready) {
            if ((plot0 as Plot.Growing).wateredToday.not()) game.act(Action.Water(0))
            game.act(Action.Sleep)
        }
        world.toPlot0()
        assertEquals(Verb.Harvest, world.ui.inReach?.verb)
        assertNull(world.ui.inReach?.blocked)
    }

    @Test
    fun aWornToolShowsTheHigherStaminaCost() = runTest {
        val world = world()
        world.toPlot0()
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.PlantSeed("tomato"))
        world.onAction(WorldAction.Hold(1))
        assertEquals("5 min · 3 stamina", world.ui.inReach?.cost)
        assertFalse(world.ui.hotbar[1].worn)

        game.update { state ->
            state.copy(
                players = state.players.map {
                    if (it.id ==
                        "p1"
                    ) {
                        it.copy(tools = it.tools + (Tool.WATERING_CAN to HeldTool(condition = 40)))
                    } else {
                        it
                    }
                },
            )
        }
        // 3 x 120% = 3.6, rounded half up.
        assertEquals("5 min · 4 stamina", world.ui.inReach?.cost)
        assertTrue(world.ui.hotbar[1].worn)
        assertEquals(40, world.ui.hotbar[1].condition)

        val stamina = game.game.value!!.player.stamina
        world.onAction(WorldAction.Use)
        assertEquals(stamina - 4, game.game.value!!.player.stamina)
        assertEquals("Worn watering can: +20% stamina. Repair at the Hardware Store.", world.ui.toast?.message)
        assertEquals(FloatText(FloatKind.Cost, -4), world.ui.feedback?.floats?.last())
    }

    @Test
    fun harvestingAddsTheYieldAndItsQualityToTheBag() = runTest {
        val world = world()
        world.toPlot0()
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.PlantSeed("tomato"))
        while (plot0 !is Plot.Ready) {
            if ((plot0 as Plot.Growing).wateredToday.not()) game.act(Action.Water(0))
            game.act(Action.Sleep)
        }
        val ready = plot0 as Plot.Ready
        world.onAction(WorldAction.DismissNight)
        world.toPlot0()
        assertEquals(0L, game.game.value!!.player.inventory.count("tomato"))

        world.onAction(WorldAction.Use)
        val bag = game.game.value!!.player.inventory
        assertEquals(ready.yieldUnits, bag.count("tomato"))
        val batch = bag.batches.getValue("tomato").single()
        assertEquals(game.game.value!!.state.date, batch.acquiredOn)
        val feedback = assertNotNull(world.ui.feedback)
        val name = if (batch.quality == Quality.NORMAL) "Tomato" else "Tomato (${batch.quality.name.lowercase()})"
        assertEquals(FloatText(FloatKind.Item, ready.yieldUnits, name), feedback.floats.first())
        assertTrue(feedback.floats.any { it.kind == FloatKind.Xp && it.label == "Farming XP" })
        assertEquals(Fx("FX/Pop", Tile(12, 2)), feedback.fx)
        assertEquals(Plot.Empty, plot0, "tomatoes don't regrow")

        world.onAction(WorldAction.FeedbackShown)
        assertNull(world.ui.feedback)
    }

    @Test
    fun plantedPlotsBlockWalkingAndOnlyLeasedPlotsShow() = runTest {
        val world = world()
        world.toPlot0()
        assertEquals(4, world.ui.plots.size, "a new farmer leases 4 plots")
        assertTrue(world.ui.plots.none { it.planted })
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.PlantSeed("tomato"))
        val planted = world.ui.plots.single { it.planted }
        assertEquals(PlotUi(0, Tile(12, 2), PlotStage.Dry, "tomato"), planted)
        assertEquals(-3, world.ui.feedback?.floats?.single { it.kind == FloatKind.Cost }?.amount)
        assertTrue(world.ui.feedback!!.floats.any { it.kind == FloatKind.Money && it.amount < 0 }, "the seed pack")
    }

    @Test
    fun tappingAPlotNextToThePlayerActsOnIt() = runTest {
        val world = world()
        world.toPlot0()
        world.onAction(WorldAction.UseAt(Tile(13, 2)))
        assertEquals(1, world.ui.seedPicker?.plot, "the corner tile's plot")
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.seedPicker)
        world.onAction(WorldAction.UseAt(Tile(15, 2)))
        assertNull(world.ui.seedPicker, "out of reach")
    }
}
