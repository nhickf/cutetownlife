package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.build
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

/** The bicycle on screen (CTL-1001, D-1502): the store, the Vehicle tab, riding, the trip sheet and the HUD chip. */
@OptIn(ExperimentalCoroutinesApi::class)
class BicycleViewModelTest {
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
        fake.update {
            it.copy(players = it.players.map { p -> if (p.human) p.copy(stamina = 500, cash = 5_000) else p })
        }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val tunables get() = fake.game.value!!.state.tunables

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun bike(condition: Int = 100, riding: Boolean = false) = human {
        it.copy(
            vehicles = mapOf(VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE, condition = condition)),
            riding = if (riding) VehicleKind.BICYCLE else null,
        )
    }

    private suspend fun at(clock: Clock) {
        game.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    @Test
    fun theStoreSellsTheBicycleAndSaysOwnedAfterwards() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(4, 0)))
        assertEquals("hardware-store", world.ui.map?.id)
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Shop)
        // CTL-1006: vehicles moved from Tools to their own tab.
        assertTrue(world.ui.store!!.rows.none { it.item is StoreItem.Vehicle })
        world.onAction(WorldAction.ChooseStoreTab(StoreTab.Vehicles))
        val row = assertNotNull(world.ui.store).rows.single { it.item == StoreItem.Vehicle(VehicleKind.BICYCLE) }
        assertEquals("Bicycle", row.name)
        assertEquals("30 kg · 12 min across the village · no fuel", row.line)
        assertEquals("Buy · ₱1,200", row.action)
        assertTrue(row.enabled)

        val cash = player.cash
        world.onAction(WorldAction.BuyAtStore(row.item))
        assertEquals(Action.BuyVehicle(VehicleKind.BICYCLE), game.sent.last())
        assertEquals(cash - 1_200, player.cash)
        assertEquals(setOf(VehicleKind.BICYCLE), player.vehicles.keys)
        val owned = assertNotNull(world.ui.store).rows.single { it.item == StoreItem.Vehicle(VehicleKind.BICYCLE) }
        assertEquals("Owned", owned.action)
        assertFalse(owned.enabled)
        // At 100 there is nothing to repair.
        assertTrue(world.ui.store!!.rows.none { it.item == StoreItem.RepairVehicle(VehicleKind.BICYCLE) })
    }

    @Test
    fun theBuyRowIsDisabledWithTheEnginesWordsWhenCashIsShort() = runTest {
        at(Clock.at(9, 0))
        human { it.copy(cash = 500) }
        val sheet = fake.game.value!!.state.storeSheet(player, StoreTab.Vehicles)
        val row = sheet.rows.single { it.item == StoreItem.Vehicle(VehicleKind.BICYCLE) }
        assertFalse(row.enabled)
        // CTL-1022: the bicycle row says it is slower in the rain first.
        assertEquals("Slower in the rain · That costs ₱1,200; you have ₱500.", row.note)
    }

    @Test
    fun aWornBicycleHasARepairRowThatRestoresIt() = runTest {
        at(Clock.at(9, 0))
        bike(condition = 40)
        val world = world()
        world.onAction(WorldAction.Moved(Tile(4, 0)))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Shop)
        world.onAction(WorldAction.ChooseStoreTab(StoreTab.Vehicles))
        val repair = assertNotNull(world.ui.store).rows.single {
            it.item == StoreItem.RepairVehicle(VehicleKind.BICYCLE)
        }
        assertEquals("Repair · ₱120", repair.action)
        assertTrue(repair.worn)
        val cash = player.cash
        world.onAction(WorldAction.BuyAtStore(StoreItem.RepairVehicle(VehicleKind.BICYCLE)))
        assertEquals(Action.RepairVehicle(VehicleKind.BICYCLE), game.sent.last())
        assertEquals(100, player.vehicles[VehicleKind.BICYCLE]?.condition)
        assertEquals(cash - 120, player.cash)
    }

    @Test
    fun theVehicleTabModel() = runTest {
        at(Clock.at(9, 0))
        val state = fake.game.value!!.state
        assertEquals(
            VehiclePanel(
                empty = "No vehicle yet. Teddy sells them at the Hardware Store.",
                license = "No license: test at the Village Hall",
            ),
            state.vehiclePanel(player, indoors = false),
        )

        bike(condition = 86)
        val s = fake.game.value!!.state
        val outdoors = s.vehiclePanel(player, indoors = false).cards.single()
        assertEquals("Bicycle", outdoors.name)
        assertEquals("Condition 86%", outdoors.conditionLine)
        assertEquals("Carries 30 kg · 12 min across the village", outdoors.cargoLine)
        assertNull(outdoors.wornLine)
        assertEquals("Repair at the Hardware Store · ₱120", outdoors.repair?.label)
        assertEquals(VehicleButton("Ride", enabled = true), outdoors.ride)

        val indoors = s.vehiclePanel(player, indoors = true).cards.single()
        assertEquals("Ride outdoors", indoors.ride.label)
        assertFalse(indoors.ride.enabled)

        bike(condition = 40, riding = true)
        val worn = fake.game.value!!.state.vehiclePanel(player, indoors = true).cards.single()
        assertEquals("Worn: repair it to ride fast", worn.wornLine)
        assertEquals("Get off", worn.ride.label, "getting off always works")
        assertTrue(worn.ride.enabled)

        bike(condition = 100)
        assertNull(fake.game.value!!.state.vehiclePanel(player, indoors = false).cards.single().repair)
    }

    @Test
    fun theBagsVehicleTabRidesAndGetsOff() = runTest {
        at(Clock.at(9, 0))
        bike()
        val world = world()
        world.onAction(WorldAction.OpenBag)
        world.onAction(WorldAction.ChooseBagTab(BagTab.Vehicle))
        assertEquals("Ride", assertNotNull(world.ui.vehicle).cards.single().ride.label)

        world.onAction(WorldAction.Ride(VehicleKind.BICYCLE))
        assertEquals(Action.RideVehicle(VehicleKind.BICYCLE), game.sent.last())
        assertEquals(VehicleKind.BICYCLE, player.riding)
        assertEquals("Get off", world.ui.vehicle?.cards?.single()?.ride?.label)
        assertEquals("On the bicycle: 12 min across the village.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)

        world.onAction(WorldAction.Ride(null))
        assertEquals(Action.RideVehicle(null), game.sent.last())
        assertNull(player.riding)
        // The first ride's toast shows once.
        world.onAction(WorldAction.ToastShown)
        world.onAction(WorldAction.Ride(VehicleKind.BICYCLE))
        assertNull(world.ui.toast)
    }

    @Test
    fun theHudChipAndTheWalkerSpeedFollowRiding() = runTest {
        at(Clock.at(9, 0))
        bike()
        val world = world()
        assertFalse(world.ui.hud!!.riding)
        assertEquals(1f, world.ui.hud!!.speedFactor)
        world.onAction(WorldAction.Ride(VehicleKind.BICYCLE))
        assertTrue(world.ui.hud!!.riding)
        assertEquals("On the bicycle", world.ui.hud!!.ridingChip)
        assertEquals(20f / 12f, world.ui.hud!!.speedFactor)

        // Worn: still on the bicycle, but at walking pace.
        bike(condition = 40, riding = true)
        assertTrue(world.ui.hud!!.riding)
        assertEquals(1f, world.ui.hud!!.speedFactor)
    }

    @Test
    fun ridingSendsOneWalkForEveryTenTilesAndWalkingEverySix() = runTest {
        at(Clock.at(9, 0))
        bike(riding = true)
        assertEquals(10, tilesPerWalk(player, tunables))
        val world = world()
        repeat(9) { world.step(it) }
        assertEquals(0, game.sent.count { it is Action.Walk })
        world.step(9)
        assertEquals(1, game.sent.count { it is Action.Walk })

        // Worn: six tiles a walk, counted from the last Walk.
        bike(condition = 40, riding = true)
        assertEquals(6, tilesPerWalk(player, tunables))
        repeat(5) { world.step(it) }
        assertEquals(1, game.sent.count { it is Action.Walk })
        world.step(5)
        assertEquals(2, game.sent.count { it is Action.Walk })
    }

    @Test
    fun onFootOrWithoutABicycleItIsSixTiles() = runTest {
        assertEquals(6, tilesPerWalk(player, tunables))
        bike()
        assertEquals(6, tilesPerWalk(player, tunables), "owned but not ridden")
        assertEquals(TILES_PER_WALK_MINUTE, tilesPerWalk(player, tunables))
    }

    @Test
    fun enteringARoomGetsYouOff() = runTest {
        at(Clock.at(9, 0))
        bike(riding = true)
        val world = world()
        world.onAction(WorldAction.Moved(Tile(4, 0)))
        assertEquals("hardware-store", world.ui.map?.id)
        assertTrue(game.sent.contains(Action.RideVehicle(null)))
        assertNull(player.riding)
        assertFalse(world.ui.hud!!.riding)

        // Indoors the bag's Ride is disabled with its reason, and a tap toasts it.
        world.onAction(WorldAction.OpenBag)
        world.onAction(WorldAction.ChooseBagTab(BagTab.Vehicle))
        assertEquals("Ride outdoors", world.ui.vehicle?.cards?.single()?.ride?.label)
        assertFalse(world.ui.vehicle!!.cards.single().ride.enabled)
        game.sent.clear()
        world.onAction(WorldAction.Ride(VehicleKind.BICYCLE))
        assertTrue(game.sent.none { it is Action.RideVehicle })
        assertEquals("Ride outdoors", world.ui.toast?.message)
    }

    @Test
    fun theTripSheetOffersTheBicycleFor25MinutesAndNoFare() = runTest {
        fake.update { it.build(TownProject.QUARRY_ROAD) }
        human { it.copy(mining = it.mining.copy(pass = true)) }
        bike()
        at(Clock.at(6, 0))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(13, 4)))
        assertEquals(Verb.Travel, world.ui.inReach?.verb)
        world.onAction(WorldAction.Use)
        assertEquals("Bicycle · 25 min · free", assertNotNull(world.ui.travel).vehicle)

        val cash = player.cash
        world.onAction(WorldAction.Travel(walk = false, by = VehicleKind.BICYCLE))
        assertEquals(Action.GoToQuarry(walk = false, by = VehicleKind.BICYCLE), game.sent.last())
        assertEquals("quarry", world.ui.map?.id)
        assertEquals(Clock.at(6, 25), player.clock)
        assertEquals(cash, player.cash, "no fare")
    }

    @Test
    fun aWornBicycleTakesTheWalkingTimeOnTheSheet() = runTest {
        at(Clock.at(6, 0))
        assertNull(fake.game.value!!.state.travelSheet(player).vehicle)
        bike(condition = 30)
        assertEquals("Bicycle · 60 min · free · worn", fake.game.value!!.state.travelSheet(player).vehicle)
    }

    /** One tile crossed: alternates between two open village tiles, distinct each call. */
    private fun WorldViewModel.step(i: Int) = onAction(WorldAction.Moved(if (i % 2 == 0) Tile(13, 3) else Tile(13, 4)))

    @Test
    fun aKaritonGoesAtWalkingPaceAndShowsWhenItIsTheOnlyVehicle() = runTest {
        // CTL-1002: the panel, the speed and the walk cadence come from the ridden kind's row of the vehicle table.
        at(Clock.at(9, 0))
        human {
            it.copy(
                vehicles = mapOf(VehicleKind.KARITON to Vehicle(VehicleKind.KARITON, condition = 90)),
                riding = VehicleKind.KARITON,
            )
        }
        val panel = fake.game.value!!.state.vehiclePanel(player, indoors = false).cards.single()
        assertEquals(VehicleKind.KARITON, panel.kind)
        assertEquals("Kariton", panel.name)
        assertEquals("Carries 60 kg · 20 min across the village", panel.cargoLine)
        assertEquals("Get off", panel.ride.label)
        assertEquals(1f, ridingSpeedFactor(player, tunables))
        assertEquals(6, tilesPerWalk(player, tunables))
        assertEquals("On the kariton: 20 min across the village.", firstRideToast(tunables, VehicleKind.KARITON))
    }
}
