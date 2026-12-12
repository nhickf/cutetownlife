package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.EconomyEvent
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.License
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.build
import com.creativegrpcx.cutetownlife.core.sim.inflated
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

/**
 * Vehicles on screen (CTL-1006, D-1502): the Hardware Store's Vehicles tab and the lease, the bag's Vehicle tab with
 * every owned vehicle, speeds and the walk cadence for each kind, the HUD chip, the first rides, the trip sheet and the
 * night's fuel and lease lines.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VehiclesViewModelTest {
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

    private fun own(vararg vehicles: Vehicle, riding: VehicleKind? = null, licensed: Boolean = false) = human {
        it.copy(
            vehicles = vehicles.associateBy { v -> v.kind },
            riding = riding,
            license = if (licensed) License(sinceDay = 4 + 28) else null,
        )
    }

    private suspend fun at(clock: Clock) {
        game.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    private fun WorldViewModel.openVehiclesTab() {
        onAction(WorldAction.Moved(Tile(4, 0)))
        assertEquals("hardware-store", ui.map?.id)
        onAction(WorldAction.Use)
        onAction(WorldAction.Shop)
        onAction(WorldAction.ChooseStoreTab(StoreTab.Vehicles))
    }

    private fun StoreSheet.row(item: StoreItem) = rows.single { it.item == item }

    // The Vehicles tab.

    @Test
    fun theVehiclesTabComesAfterFurniture() {
        val tabs = StoreTab.entries
        assertEquals(tabs.indexOf(StoreTab.Furniture) + 1, tabs.indexOf(StoreTab.Vehicles))
        assertEquals("Vehicles", StoreTab.Vehicles.label)
    }

    @Test
    fun theTabListsEveryKindWithItsLineAndPrice() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.openVehiclesTab()
        val sheet = assertNotNull(world.ui.store)
        assertEquals(StoreTab.Vehicles, sheet.tab)
        assertEquals(
            listOf(
                StoreItem.Vehicle(VehicleKind.KARITON),
                StoreItem.Vehicle(VehicleKind.BICYCLE),
                StoreItem.Vehicle(VehicleKind.MOTORCYCLE),
                StoreItem.Vehicle(VehicleKind.TRICYCLE),
                StoreItem.Lease(VehicleKind.TRICYCLE),
                // CTL-1015: the Town vehicles, greyed below Town.
                StoreItem.Vehicle(VehicleKind.MULTICAB),
                StoreItem.Vehicle(VehicleKind.JEEPNEY),
            ),
            sheet.rows.map { it.item },
        )
        val kariton = sheet.row(StoreItem.Vehicle(VehicleKind.KARITON))
        assertEquals("Kariton", kariton.name)
        assertEquals("60 kg · 20 min across the village · no fuel", kariton.line)
        assertEquals("Buy · ₱600", kariton.action)
        assertTrue(kariton.enabled)
        assertEquals("Slower in the rain", kariton.note, "CTL-1022")

        val motorcycle = sheet.row(StoreItem.Vehicle(VehicleKind.MOTORCYCLE))
        assertEquals("40 kg · 7 min · ₱20 fuel a day ridden", motorcycle.line)
        assertEquals("Buy · ₱12,000", motorcycle.action)
        assertEquals("License needed", motorcycle.note)
        assertTrue(motorcycle.enabled, "the button still buys without a license")

        val tricycle = sheet.row(StoreItem.Vehicle(VehicleKind.TRICYCLE))
        assertEquals("150 kg · 8 min · ₱30 fuel a day ridden", tricycle.line)
        assertEquals("Buy · ₱18,000", tricycle.action)

        val lease = sheet.row(StoreItem.Lease(VehicleKind.TRICYCLE))
        assertEquals("Lease · ₱300 a day", lease.action)
        assertTrue(lease.enabled)
        assertNull(sheet.note, "no fuel hike today")

        // Buying the motorcycle: Owned afterwards.
        world.onAction(WorldAction.BuyAtStore(StoreItem.Vehicle(VehicleKind.MOTORCYCLE)))
        assertEquals(Action.BuyVehicle(VehicleKind.MOTORCYCLE), game.sent.last())
        val owned = world.ui.store!!.row(StoreItem.Vehicle(VehicleKind.MOTORCYCLE))
        assertEquals("Owned", owned.action)
        assertFalse(owned.enabled)
    }

    @Test
    fun aLicenseTakesTheNoteAwayAndShortCashSaysWhy() = runTest {
        at(Clock.at(9, 0))
        own(licensed = true)
        human { it.copy(cash = 5_000) }
        val sheet = engine.storeSheet(player, StoreTab.Vehicles)
        val motorcycle = sheet.row(StoreItem.Vehicle(VehicleKind.MOTORCYCLE))
        assertFalse(motorcycle.enabled)
        assertEquals("That costs ₱12,000; you have ₱5,000.", motorcycle.note)
        assertEquals("Buy · ₱600", sheet.row(StoreItem.Vehicle(VehicleKind.KARITON)).action)
    }

    @Test
    fun aFuelHikeRaisesTheFuelAndSaysPricesFollowTheFuelIndex() = runTest {
        at(Clock.at(9, 0))
        fake.update {
            it.copy(economyEvents = listOf(EconomyEvent(EconomyEventKind.FUEL_HIKE, it.date.day, 7, 20)))
        }
        val sheet = engine.storeSheet(player, StoreTab.Vehicles)
        assertEquals("Prices follow the fuel index.", sheet.note)
        assertEquals("40 kg · 7 min · ₱26 fuel a day ridden", sheet.row(StoreItem.Vehicle(VehicleKind.MOTORCYCLE)).line)
        assertNull(engine.storeSheet(player, StoreTab.Tools).note, "only on the Vehicles tab")
    }

    @Test
    fun leasingThenEndingTheLeaseAsksFirst() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.openVehiclesTab()
        world.onAction(WorldAction.BuyAtStore(StoreItem.Lease(VehicleKind.TRICYCLE)))
        assertEquals(Action.LeaseTricycle(), game.sent.last())
        assertEquals(VehicleKind.TRICYCLE, player.lease?.kind)
        assertEquals("You lease Raf's tricycle: ₱300 a night.", world.ui.toast?.message)

        val leasing = world.ui.store!!.row(StoreItem.Lease(VehicleKind.TRICYCLE))
        assertEquals("End lease", leasing.action)
        assertEquals("Leasing · ₱300 a night to Raf", leasing.line)
        assertTrue(leasing.enabled)
        val buy = world.ui.store!!.row(StoreItem.Vehicle(VehicleKind.TRICYCLE))
        assertFalse(buy.enabled)
        assertTrue(buy.note!!.contains("You lease a tricycle already."))

        // End lease asks; Keep it (or Back) keeps it.
        game.sent.clear()
        world.onAction(WorldAction.BuyAtStore(StoreItem.Lease(VehicleKind.TRICYCLE)))
        val ask = assertNotNull(world.ui.store?.endLease)
        assertEquals("End the lease?", ask.title)
        assertEquals("Raf takes the tricycle back. Today's ₱300 is still paid tonight.", ask.message)
        assertTrue(game.sent.isEmpty(), "nothing sent before the answer")
        world.onAction(WorldAction.ConfirmEndLease(end = false))
        assertNull(world.ui.store?.endLease)
        assertNotNull(player.lease)

        world.onAction(WorldAction.BuyAtStore(StoreItem.Lease(VehicleKind.TRICYCLE)))
        world.onAction(WorldAction.Back)
        assertNull(world.ui.store?.endLease)
        assertNotNull(world.ui.store, "Back answers the question, the sheet stays")

        world.onAction(WorldAction.BuyAtStore(StoreItem.Lease(VehicleKind.TRICYCLE)))
        world.onAction(WorldAction.ConfirmEndLease(end = true))
        assertEquals(Action.EndLease, game.sent.last())
        assertNull(player.lease)
        assertEquals("Raf has the tricycle back.", world.ui.toast?.message)
    }

    @Test
    fun repairRowsForEveryOwnedVehicleBelow100OrBroken() = runTest {
        at(Clock.at(9, 0))
        own(
            Vehicle(VehicleKind.BICYCLE, condition = 100),
            Vehicle(VehicleKind.MOTORCYCLE, condition = 38, broken = true),
        )
        val sheet = engine.storeSheet(player, StoreTab.Vehicles)
        assertTrue(sheet.rows.none { it.item == StoreItem.RepairVehicle(VehicleKind.BICYCLE) })
        val repair = sheet.row(StoreItem.RepairVehicle(VehicleKind.MOTORCYCLE))
        assertEquals("Broken down · condition 38%", repair.line)
        assertEquals("Repair · ₱270", repair.action)
        assertTrue(repair.enabled)
    }

    // The bag's Vehicle tab.

    @Test
    fun theVehicleTabListsEveryVehicleOneBroken() = runTest {
        at(Clock.at(9, 0))
        own(
            Vehicle(VehicleKind.BICYCLE, condition = 86),
            Vehicle(VehicleKind.MOTORCYCLE, condition = 38, broken = true),
            licensed = true,
        )
        val panel = engine.vehiclePanel(player, indoors = false)
        assertNull(panel.empty)
        assertEquals("Driver's license · since Rainy 4", panel.license)
        assertEquals(listOf(VehicleKind.BICYCLE, VehicleKind.MOTORCYCLE), panel.cards.map { it.kind })

        val bike = panel.cards[0]
        assertEquals("Condition 86%", bike.conditionLine)
        assertEquals(Tone.Info, bike.tone)
        assertEquals("No fuel", bike.fuelLine)
        assertEquals("Carries 30 kg · 12 min across the village", bike.cargoLine)
        assertEquals("Not covered", bike.parked)
        assertEquals(VehicleButton("Ride", enabled = true), bike.ride)
        assertEquals("Repair at the Hardware Store · ₱120", bike.repair?.label)
        assertNull(bike.mechanic)

        val motorcycle = panel.cards[1]
        assertTrue(motorcycle.broken)
        assertEquals(Tone.Danger, motorcycle.tone)
        assertEquals("Broken down · condition 38%", motorcycle.conditionLine)
        assertEquals("₱20 fuel a day ridden", motorcycle.fuelLine)
        assertEquals("Carries 40 kg · 7 min across the village", motorcycle.cargoLine)
        assertEquals("Broken down", motorcycle.ride.label)
        assertFalse(motorcycle.ride.enabled)
        assertEquals("Repair at the Hardware Store · ₱270", motorcycle.repair?.label)
        assertEquals(VehicleButton("Call a mechanic · ₱370", enabled = true), motorcycle.mechanic)
    }

    @Test
    fun theCardsStatesWornLicenseCarportAndLeased() = runTest {
        at(Clock.at(9, 0))
        own(
            Vehicle(VehicleKind.KARITON, condition = 40),
            Vehicle(VehicleKind.MOTORCYCLE),
            Vehicle(VehicleKind.TRICYCLE, leased = true),
        )
        human { it.copy(lease = com.creativegrpcx.cutetownlife.core.sim.Lease(VehicleKind.TRICYCLE, since = 1)) }
        var panel = engine.vehiclePanel(player, indoors = false)
        assertEquals("No license: test at the Village Hall", panel.license)
        val kariton = panel.cards[0]
        assertEquals(Tone.Warning, kariton.tone, "amber below 50")
        assertEquals("Worn: repair it to ride fast", kariton.wornLine)
        val motorcycle = panel.cards[1]
        assertEquals("License needed", motorcycle.ride.label)
        assertFalse(motorcycle.ride.enabled)
        assertEquals("A motorcycle needs a driver's license.", motorcycle.ride.why)
        assertNull(motorcycle.repair, "at 100 nothing to repair")
        val tricycle = panel.cards[2]
        assertEquals("Leased from Raf · ₱300 a night", tricycle.leasedLine)
        assertNull(tricycle.repair, "Raf keeps the leased one up")

        // A house with upgrade 1 has the carport.
        human { it.copy(houseUpgrade1 = true) }
        panel = engine.vehiclePanel(player, indoors = true)
        assertEquals("Covered at home", panel.cards[0].parked)
        assertEquals("Ride outdoors", panel.cards[0].ride.label)
    }

    @Test
    fun theMechanicAndTheRepairFromTheBag() = runTest {
        at(Clock.at(9, 0))
        own(Vehicle(VehicleKind.MOTORCYCLE, condition = 38, broken = true), licensed = true)
        val world = world()
        world.onAction(WorldAction.OpenBag)
        world.onAction(WorldAction.ChooseBagTab(BagTab.Vehicle))
        assertEquals("Call a mechanic · ₱370", world.ui.vehicle?.cards?.single()?.mechanic?.label)
        val cash = player.cash
        world.onAction(WorldAction.CallMechanic(VehicleKind.MOTORCYCLE))
        assertEquals(Action.CallMechanic(VehicleKind.MOTORCYCLE), game.sent.last())
        assertEquals(cash - 370, player.cash)
        assertFalse(player.vehicles.getValue(VehicleKind.MOTORCYCLE).broken)
        assertEquals("The mechanic fixed your motorcycle for ₱370.", world.ui.toast?.message)
        assertNull(world.ui.vehicle?.cards?.single()?.mechanic)

        own(Vehicle(VehicleKind.BICYCLE, condition = 60))
        world.onAction(WorldAction.RepairVehicle(VehicleKind.BICYCLE))
        assertEquals(Action.RepairVehicle(VehicleKind.BICYCLE), game.sent.last())
        assertEquals(100, player.vehicles.getValue(VehicleKind.BICYCLE).condition)
    }

    @Test
    fun theMechanicIsDisabledWithTheEnginesWordsAfterHours() = runTest {
        at(Clock.at(20, 0))
        own(Vehicle(VehicleKind.MOTORCYCLE, condition = 38, broken = true))
        val mechanic = engine.vehiclePanel(player, indoors = false).cards.single().mechanic!!
        assertFalse(mechanic.enabled)
        assertEquals("No mechanic answers now: call from 06:00 to 20:00.", mechanic.why)
    }

    // Riding.

    @Test
    fun speedsAndTheWalkCadenceComeFromEachKindsRow() = runTest {
        own(
            Vehicle(VehicleKind.KARITON),
            Vehicle(VehicleKind.BICYCLE),
            Vehicle(VehicleKind.MOTORCYCLE),
            Vehicle(VehicleKind.TRICYCLE),
            licensed = true,
        )
        // footTilesPerWalk 6 × footCrossMinutes 20 / minutesAcross, rounded; speed 20 / minutesAcross.
        val expected = mapOf(
            VehicleKind.KARITON to (6 to 1f),
            VehicleKind.BICYCLE to (10 to 20f / 12),
            VehicleKind.MOTORCYCLE to (17 to 20f / 7),
            VehicleKind.TRICYCLE to (15 to 20f / 8),
        )
        expected.forEach { (kind, numbers) ->
            human { it.copy(riding = kind) }
            assertEquals(numbers.first, tilesPerWalk(player, tunables), "$kind tiles a walk")
            assertEquals(numbers.second, ridingSpeedFactor(player, tunables), "$kind speed")
        }
    }

    @Test
    fun theMotorcycleSendsOneWalkEvery17Tiles() = runTest {
        at(Clock.at(9, 0))
        own(Vehicle(VehicleKind.MOTORCYCLE), riding = VehicleKind.MOTORCYCLE, licensed = true)
        val world = world()
        repeat(16) { world.step(it) }
        assertEquals(0, game.sent.count { it is Action.Walk })
        world.step(16)
        assertEquals(1, game.sent.count { it is Action.Walk })
    }

    @Test
    fun theHudChipNamesTheVehicleAndEachKindToastsItsFirstRide() = runTest {
        at(Clock.at(9, 0))
        own(Vehicle(VehicleKind.BICYCLE), Vehicle(VehicleKind.TRICYCLE), licensed = true)
        val world = world()
        assertNull(world.ui.hud!!.ridingChip)

        world.onAction(WorldAction.Ride(VehicleKind.TRICYCLE))
        assertEquals("On the tricycle", world.ui.hud!!.ridingChip)
        assertEquals("On the tricycle: 8 min across the village.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        world.onAction(WorldAction.ToastShown)

        world.onAction(WorldAction.Ride(VehicleKind.BICYCLE))
        assertEquals("On the bicycle", world.ui.hud!!.ridingChip)
        assertEquals("On the bicycle: 12 min across the village.", world.ui.toast?.message)
        world.onAction(WorldAction.ToastShown)

        // Back on the tricycle: its toast showed already.
        world.onAction(WorldAction.Ride(VehicleKind.TRICYCLE))
        assertNull(world.ui.toast)
        world.onAction(WorldAction.Ride(null))
        assertNull(world.ui.hud!!.ridingChip)
    }

    @Test
    fun theTripSheetListsTheRiddenVehicle() = runTest {
        fake.update { it.build(TownProject.QUARRY_ROAD) }
        human { it.copy(mining = it.mining.copy(pass = true)) }
        at(Clock.at(6, 0))
        own(
            Vehicle(VehicleKind.BICYCLE),
            Vehicle(VehicleKind.MOTORCYCLE),
            riding = VehicleKind.MOTORCYCLE,
            licensed = true,
        )
        val sheet = engine.travelSheet(player)
        assertEquals("Motorcycle · 15 min · ₱20 fuel", sheet.vehicle)
        assertEquals(VehicleKind.MOTORCYCLE, sheet.vehicleKind)

        // Not riding: the bicycle's row as before (CTL-1001).
        human { it.copy(riding = null) }
        assertEquals("Bicycle · 25 min · free", engine.travelSheet(player).vehicle)

        val world = world()
        world.onAction(WorldAction.Travel(walk = false, by = VehicleKind.MOTORCYCLE))
        assertEquals(Action.GoToQuarry(walk = false, by = VehicleKind.MOTORCYCLE), game.sent.last())
        assertEquals(Clock.at(6, 15), player.clock)
    }

    // The night.

    @Test
    fun theNightSummaryShowsFuelAndTheTricycleLease() = runTest {
        at(Clock.at(9, 0))
        own(Vehicle(VehicleKind.MOTORCYCLE), licensed = true)
        val world = world()
        world.onAction(WorldAction.Ride(VehicleKind.MOTORCYCLE))
        game.act(Action.LeaseTricycle())
        game.act(Action.Sleep)

        val lines = assertNotNull(world.ui.night).today
        assertEquals(-engine.inflated(20), lines.single { it.label == "Fuel" }.amount)
        assertEquals(-engine.inflated(300), lines.single { it.label == "Tricycle lease" }.amount)
    }

    /** One tile crossed: alternates between two open village tiles, distinct each call. */
    private fun WorldViewModel.step(i: Int) = onAction(WorldAction.Moved(if (i % 2 == 0) Tile(13, 3) else Tile(13, 4)))
}
