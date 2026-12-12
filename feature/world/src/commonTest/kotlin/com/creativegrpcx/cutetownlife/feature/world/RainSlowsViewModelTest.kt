package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.License
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.build
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * CTL-1022: rain slows bicycles and karitons: the walker's speed and walk cadence, the riding chip, the trip sheet's row
 * and the Vehicles tab's note. Motor vehicles and a worn bicycle are unchanged.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RainSlowsViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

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
        human { it.copy(stamina = 500, cash = 30_000) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state
    private val tunables get() = engine.tunables

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun own(vararg vehicles: Vehicle, riding: VehicleKind? = null) = human {
        it.copy(
            vehicles = vehicles.associateBy { v -> v.kind },
            riding = riding,
            license = License(sinceDay = 1),
        )
    }

    private fun weather(rain: Boolean) = fake.update { it.copy(weather = if (rain) Weather.RAIN else Weather.CLEAR) }

    private suspend fun at(clock: Clock) {
        game.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    @Test
    fun theSpeedAndTheWalkCadenceFollowTheRainsCrossing() = runTest {
        own(Vehicle(VehicleKind.KARITON), Vehicle(VehicleKind.BICYCLE), Vehicle(VehicleKind.MOTORCYCLE))
        // footTilesPerWalk 6 × footCrossMinutes 20 / the rain's minutes across (bicycle 18, kariton 30), rounded.
        val wet = mapOf(
            VehicleKind.BICYCLE to (7 to 20f / 18),
            VehicleKind.KARITON to (4 to 20f / 30),
            VehicleKind.MOTORCYCLE to (17 to 20f / 7),
        )
        wet.forEach { (kind, numbers) ->
            human { it.copy(riding = kind) }
            assertEquals(numbers.first, tilesPerWalk(player, tunables, wet = true), "$kind tiles a walk")
            assertEquals(numbers.second, ridingSpeedFactor(player, tunables, wet = true), "$kind speed")
        }
        human { it.copy(riding = VehicleKind.BICYCLE) }
        assertEquals(10, tilesPerWalk(player, tunables, wet = false), "dry as before")
        // A worn bicycle stays at walking numbers.
        own(Vehicle(VehicleKind.BICYCLE, condition = 49), riding = VehicleKind.BICYCLE)
        assertEquals(6, tilesPerWalk(player, tunables, wet = true))
        assertEquals(1f, ridingSpeedFactor(player, tunables, wet = true))
    }

    @Test
    fun theHudsSpeedAndTheWalksSentFollowTheWeather() = runTest {
        at(Clock.at(9, 0))
        own(Vehicle(VehicleKind.BICYCLE), riding = VehicleKind.BICYCLE)
        weather(rain = true)
        val world = world()
        assertEquals(20f / 18, world.ui.hud!!.speedFactor)
        repeat(6) { world.step(it) }
        assertEquals(0, game.sent.count { it is Action.Walk })
        world.step(6)
        assertEquals(1, game.sent.count { it is Action.Walk }, "one Walk every 7 tiles in the rain")
        weather(rain = false)
        assertEquals(20f / 12, world.ui.hud!!.speedFactor)
    }

    @Test
    fun theChipSaysRainSlowerOnlyWhenTheRainSlowsTheRide() = runTest {
        at(Clock.at(9, 0))
        own(Vehicle(VehicleKind.BICYCLE), Vehicle(VehicleKind.MOTORCYCLE), riding = VehicleKind.BICYCLE)
        weather(rain = true)
        val world = world()
        assertEquals("On the bicycle · rain, slower", world.ui.hud!!.ridingChip)
        weather(rain = false)
        assertEquals("On the bicycle", world.ui.hud!!.ridingChip)
        // A storm day is wet too.
        fake.update { it.copy(stormToday = Storm(StormStrength.STORM, it.date, it.date, cropLossPercent = 10)) }
        assertEquals("On the bicycle · rain, slower", world.ui.hud!!.ridingChip)
        human { it.copy(riding = VehicleKind.MOTORCYCLE) }
        assertEquals("On the motorcycle", world.ui.hud!!.ridingChip)
        own(Vehicle(VehicleKind.BICYCLE, condition = 49), riding = VehicleKind.BICYCLE)
        assertEquals("On the bicycle", world.ui.hud!!.ridingChip, "a worn bicycle isn't slowed further")
    }

    @Test
    fun theTripSheetShowsTheRainMinutes() = runTest {
        fake.update { it.build(TownProject.QUARRY_ROAD) }
        human { it.copy(mining = it.mining.copy(pass = true)) }
        at(Clock.at(6, 0))
        own(Vehicle(VehicleKind.BICYCLE), Vehicle(VehicleKind.KARITON))
        weather(rain = true)
        assertEquals("Bicycle · 38 min · free · rain", engine.travelSheet(player).vehicle)
        human { it.copy(riding = VehicleKind.KARITON) }
        assertEquals("Kariton · 90 min · free · rain", engine.travelSheet(player).vehicle)
        human { it.copy(riding = null) }
        weather(rain = false)
        assertEquals("Bicycle · 25 min · free", engine.travelSheet(player).vehicle)

        weather(rain = true)
        val world = world()
        world.onAction(WorldAction.Travel(walk = false, by = VehicleKind.BICYCLE))
        assertEquals(Action.GoToQuarry(walk = false, by = VehicleKind.BICYCLE), game.sent.last())
        assertEquals(Clock.at(6, 38), player.clock)
    }

    @Test
    fun theVehiclesTabSaysWhichKindsTheRainSlows() = runTest {
        at(Clock.at(9, 0))
        own(Vehicle(VehicleKind.BICYCLE))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(4, 0)))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Shop)
        world.onAction(WorldAction.ChooseStoreTab(StoreTab.Vehicles))
        val sheet = assertNotNull(world.ui.store)
        fun note(kind: VehicleKind) = sheet.rows.single { it.item == StoreItem.Vehicle(kind) }.note
        assertEquals("Slower in the rain", note(VehicleKind.KARITON))
        assertEquals("Slower in the rain", note(VehicleKind.BICYCLE), "owned too")
        assertEquals(null, note(VehicleKind.MOTORCYCLE))
    }

    /** One tile crossed: alternates between two open village tiles, distinct each call. */
    private fun WorldViewModel.step(i: Int) = onAction(WorldAction.Moved(if (i % 2 == 0) Tile(13, 3) else Tile(13, 4)))
}
