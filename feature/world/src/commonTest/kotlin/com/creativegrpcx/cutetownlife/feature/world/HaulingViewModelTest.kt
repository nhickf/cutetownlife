package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.DailyGoals
import com.creativegrpcx.cutetownlife.core.sim.Lease
import com.creativegrpcx.cutetownlife.core.sim.LeaseOffer
import com.creativegrpcx.cutetownlife.core.sim.LeasedOutTricycle
import com.creativegrpcx.cutetownlife.core.sim.License
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.NO_DELIVERIES
import com.creativegrpcx.cutetownlife.core.ui.NO_DELIVERIES_FIT
import com.creativegrpcx.cutetownlife.core.ui.RIDE_A_VEHICLE
import com.creativegrpcx.cutetownlife.core.ui.WITHDRAW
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
 * Hauling and leasing out on screen (CTL-1016, D-1503): the board's Deliveries chips, Load and Deliver, the cargo chip,
 * the Map app's marks, the Vehicles tab's lease-out, withdraw, leased-to, other players' offers and the fleet, and the
 * night's Deliveries and boundary lines, on the real engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HaulingViewModelTest {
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

    /**
     * A farmer (Labor isn't its core skill: a haul's XP is the plain 10) on day 40, 10:00, with cash, a license and no
     * Today's goals (their toasts would cover the haul's).
     */
    @BeforeTest
    fun aFarmer() = runTest {
        fake.newGame(1, NewGame(role = Role.FARMER))
        fake.update { it.copy(date = GameDate(DAY)) }
        human {
            it.copy(
                clock = Clock.at(10, 0),
                stamina = 500,
                cash = 100_000,
                license = License(sinceDay = 1),
                daily = DailyGoals(DAY, emptyList()),
            )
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
    private val neighbour get() = engine.players.first { !it.human }

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private fun other(change: (Player) -> Player) = fake.update { s ->
        val id = s.players.first { !it.human }.id
        s.copy(players = s.players.map { if (it.id == id) change(it) else it })
    }

    /** Riding [kind] (owned). */
    private fun riding(kind: VehicleKind) = human {
        it.copy(vehicles = it.vehicles + (kind to Vehicle(kind)), riding = kind)
    }

    private fun haul(id: Int = 1, kg: Long = 120, takenBy: String? = null, pickedUp: Boolean = false) = Request(
        id = id,
        kind = RequestKind.HAUL,
        requester = "rosa",
        itemId = "rice",
        count = kg,
        pay = 180,
        postedOn = engine.date.day,
        dueDay = engine.date.day + 1,
        takenBy = takenBy,
        place = "Market",
        to = "Plaza",
        pickedUp = pickedUp,
    )

    private fun bring(id: Int) = Request(
        id = id,
        requester = "mel",
        itemId = "tomato",
        count = 5,
        pay = 300,
        postedOn = engine.date.day,
        dueDay = engine.date.day + 2,
    )

    private fun board(vararg requests: Request) =
        fake.update { it.copy(requests = requests.toList(), nextRequestId = requests.size + 1) }

    private fun WorldViewModel.placeTile(place: String): Tile {
        val map = checkNotNull(ui.map)
        return checkNotNull(NeighbourPlaces(map, CollisionGrid.of(map)).placeTile(place))
    }

    private fun WorldViewModel.openRequests() {
        onAction(WorldAction.Moved(Tile(16, 1)))
        onAction(WorldAction.Use)
        onAction(WorldAction.ChooseJobsTab(JobsTab.Requests))
    }

    private fun WorldViewModel.openVehiclesTab() {
        onAction(WorldAction.Moved(Tile(4, 0)))
        assertEquals("hardware-store", ui.map?.id)
        onAction(WorldAction.Use)
        onAction(WorldAction.Shop)
        onAction(WorldAction.ChooseStoreTab(StoreTab.Vehicles))
    }

    // ---- The board ----

    @Test
    fun aHaulCardNamesTheLoadTheRouteThePayAndWhetherItFits() = runTest {
        board(haul())
        val onFoot = engine.requestsView(player).open.single()
        assertTrue(onFoot.haul)
        assertEquals("Haul 120 kg rice", onFoot.title)
        assertEquals("Market → Plaza", onFoot.where)
        assertEquals("₱180", onFoot.pay)
        assertEquals("Rosa", onFoot.name)
        assertEquals(RIDE_A_VEHICLE, onFoot.have)
        assertFalse(onFoot.ready)

        riding(VehicleKind.TRICYCLE)
        val fits = engine.requestsView(player).open.single()
        assertEquals("Fits your tricycle (150 kg)", fits.have)
        assertTrue(fits.ready)

        human {
            it.copy(
                riding = VehicleKind.BICYCLE,
                vehicles =
                    it.vehicles + (VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE)),
            )
        }
        assertEquals("Needs 120 kg of cargo", engine.requestsView(player).open.single().have)
        assertTrue(engine.requestMarks(player).isEmpty(), "a haul's requester carries no mark")
    }

    @Test
    fun theDeliveriesChipShowsHaulsAndFitsMyVehicleWhatTheRiddenVehicleHolds() = runTest {
        board(bring(1), haul(2, kg = 120), haul(3, kg = 200))
        riding(VehicleKind.TRICYCLE)
        val world = world()
        world.openRequests()
        val all = assertNotNull(world.ui.jobs?.requests)
        assertEquals(RequestFilter.All, all.filter)
        assertEquals(listOf(1, 2, 3), all.open.map { it.requestId })

        world.onAction(WorldAction.ChooseRequestFilter(RequestFilter.Deliveries))
        val fits = assertNotNull(world.ui.jobs?.requests)
        assertTrue(fits.fitsOnly, "riding: Fits my vehicle first")
        assertEquals(listOf(2), fits.open.map { it.requestId }, "the tricycle holds 150 kg")

        world.onAction(WorldAction.ChooseDeliveriesFit(false))
        val every = assertNotNull(world.ui.jobs?.requests)
        assertFalse(every.fitsOnly)
        assertEquals(listOf(2, 3), every.open.map { it.requestId })
    }

    @Test
    fun theDeliveriesEmptyLines() = runTest {
        board(bring(1))
        assertEquals(NO_DELIVERIES, engine.requestsView(player, RequestFilter.Deliveries).openEmpty)
        board(haul(kg = 200))
        riding(VehicleKind.BICYCLE)
        assertEquals(NO_DELIVERIES_FIT, engine.requestsView(player, RequestFilter.Deliveries).openEmpty)
        assertNull(engine.requestsView(player, RequestFilter.Deliveries, fits = false).openEmpty)
    }

    @Test
    fun aLoadedHaulCantBeDropped() = runTest {
        board(haul(takenBy = player.id, pickedUp = true))
        val card = engine.requestsView(player).mine.single()
        assertTrue(card.loaded)
        assertEquals("Loaded · deliver to Plaza", card.have)
    }

    // ---- Load and Deliver ----

    @Test
    fun loadThenDeliverWithTheCargoChip() = runTest {
        board(haul(takenBy = player.id))
        riding(VehicleKind.TRICYCLE)
        val world = world()
        val market = world.placeTile("Market")
        world.onAction(WorldAction.Moved(market))
        val load = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Load, load.verb)
        assertNull(load.blocked)
        assertNull(world.ui.hud?.cargoChip)

        world.onAction(WorldAction.Use)
        assertEquals(Action.PickUpHaul(1, "Market"), game.sent.filterIsInstance<Action.PickUpHaul>().single())
        assertEquals("Loaded 120 kg rice. Take it to Plaza.", world.ui.toast?.message)
        assertEquals("Cargo 120 / 150 kg", world.ui.hud?.cargoChip)

        val plaza = world.placeTile("Plaza")
        world.onAction(WorldAction.Moved(plaza))
        assertEquals(Verb.Deliver, world.ui.inReach?.verb)
        val cash = player.cash
        world.onAction(WorldAction.Use)
        assertEquals(Action.FinishRequest(1, "Plaza"), game.sent.filterIsInstance<Action.FinishRequest>().single())
        assertEquals("Delivered: Rosa paid ₱180. +10 Labor XP", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals(cash + 180, player.cash)
        assertNull(world.ui.hud?.cargoChip)
        assertTrue(engine.requests.none { it.id == 1 })
    }

    @Test
    fun loadIsDisabledOnFootAndWithTooSmallAVehicle() = runTest {
        board(haul(takenBy = player.id))
        val world = world()
        val market = world.placeTile("Market")
        world.onAction(WorldAction.Moved(market))
        assertEquals(Verb.Load, world.ui.inReach?.verb)
        assertEquals("Ride a vehicle", world.ui.inReach?.blocked?.label)

        human {
            it.copy(
                riding = VehicleKind.BICYCLE,
                vehicles =
                    it.vehicles + (VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE)),
            )
        }
        world.onAction(WorldAction.Moved(Tile(1, 2)))
        world.onAction(WorldAction.Moved(market))
        val blocked = assertNotNull(world.ui.inReach?.blocked)
        assertEquals("Needs cargo", blocked.label)
        assertEquals("Needs 120 kg of cargo; your bicycle holds 30 kg.", blocked.detail)
        world.onAction(WorldAction.Use)
        assertTrue(game.sent.none { it is Action.PickUpHaul })
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun noHaulSpotWithoutAHaulOfYours() = runTest {
        board(haul())
        riding(VehicleKind.TRICYCLE)
        val world = world()
        world.onAction(WorldAction.Moved(world.placeTile("Market")))
        assertTrue(world.ui.inReach?.verb != Verb.Load)
    }

    @Test
    fun theMapAppMarksTheHaulsPlaces() = runTest {
        board(haul(takenBy = player.id))
        val world = world()
        val village = checkNotNull(world.ui.map)
        val market = village.rectOf(world.placeTile("Market"))
        val plaza = village.rectOf(world.placeTile("Plaza"))
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Map))
        val marks = (world.ui.phone as PhoneSheet.MapApp).map.fixMarks
        assertEquals(
            listOf(
                PixelPoint(market.x + market.w / 2, market.y + market.h / 2),
                PixelPoint(plaza.x + plaza.w / 2, plaza.y + plaza.h / 2),
            ),
            marks,
        )
    }

    // ---- Leasing out ----

    private fun StoreSheet.row(item: StoreItem) = rows.single { it.item == item }

    @Test
    fun offerAtTheSteppersBoundaryThenWithdraw() = runTest {
        human { it.copy(vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE))) }
        val world = world()
        world.openVehiclesTab()
        val offer = assertNotNull(world.ui.store).row(StoreItem.LeaseOut(VehicleKind.TRICYCLE))
        assertEquals("Lease it out", offer.name)
        assertEquals(300L, offer.stepper?.value)
        assertEquals("₱200 to ₱400 a day", offer.stepper?.range)
        assertTrue(offer.enabled)

        world.onAction(WorldAction.StepLeaseBoundary(up = true))
        world.onAction(WorldAction.StepLeaseBoundary(up = true))
        world.onAction(WorldAction.StepLeaseBoundary(up = true))
        val top = assertNotNull(world.ui.store).row(StoreItem.LeaseOut(VehicleKind.TRICYCLE))
        assertEquals(400L, top.stepper?.value, "₱400 at most")
        assertFalse(top.stepper!!.canUp)
        assertEquals("Offer · ₱400 a day", top.action)
        world.onAction(WorldAction.StepLeaseBoundary(up = false))

        world.onAction(WorldAction.BuyAtStore(StoreItem.LeaseOut(VehicleKind.TRICYCLE)))
        assertEquals(
            Action.OfferLease(VehicleKind.TRICYCLE, 350),
            game.sent.filterIsInstance<Action.OfferLease>().single(),
        )
        assertEquals("Your tricycle is on offer at ₱350 a day.", world.ui.toast?.message)
        val offered = assertNotNull(world.ui.store).row(StoreItem.WithdrawLease)
        assertEquals("Offered · ₱350 a day", offered.line)
        assertEquals(WITHDRAW, offered.action)
        assertTrue(offered.enabled)

        world.onAction(WorldAction.BuyAtStore(StoreItem.WithdrawLease))
        assertTrue(Action.WithdrawLease in game.sent)
        assertTrue(engine.leaseOffers.isEmpty())
        assertNotNull(world.ui.store).row(StoreItem.LeaseOut(VehicleKind.TRICYCLE))
    }

    @Test
    fun noLeaseOutRowForATricycleRiddenToday() = runTest {
        human { it.copy(vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, riddenOn = DAY))) }
        val world = world()
        world.openVehiclesTab()
        assertTrue(assertNotNull(world.ui.store).rows.none { it.item is StoreItem.LeaseOut })
    }

    @Test
    fun aTricycleOutWithAnotherPlayerReadsLeasedTo() = runTest {
        val kai = neighbour
        human {
            it.copy(leasedOut = listOf(LeasedOutTricycle(VehicleKind.TRICYCLE, kai.id, 300, since = DAY - 2)))
        }
        val world = world()
        world.openVehiclesTab()
        val row = assertNotNull(world.ui.store).row(StoreItem.LeasedTo(kai.id))
        assertEquals("Leased to ${kai.name} · ₱300 a day", row.line)
        assertFalse(row.enabled)
        val tricycle = assertNotNull(world.ui.store).row(StoreItem.Vehicle(VehicleKind.TRICYCLE))
        assertEquals("Buy another · ₱18,000", tricycle.action)
        assertTrue(tricycle.note!!.startsWith("Fleet 1 of 3"))
    }

    @Test
    fun otherPlayersOffersComeBeforeRafs() = runTest {
        other { it.copy(vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE))) }
        fake.update { it.copy(leaseOffers = listOf(LeaseOffer(neighbour.id, VehicleKind.TRICYCLE, 250))) }
        val owner = neighbour
        val world = world()
        world.openVehiclesTab()
        val rows = assertNotNull(world.ui.store).rows
        val theirs = rows.indexOfFirst { it.item == StoreItem.Lease(VehicleKind.TRICYCLE, owner.id) }
        val rafs = rows.indexOfFirst { it.item == StoreItem.Lease(VehicleKind.TRICYCLE) }
        assertTrue(theirs in 0 until rafs, "$theirs before $rafs")
        val row = rows[theirs]
        assertEquals("${owner.name}'s tricycle", row.name)
        assertEquals("₱250 a day", row.price)
        assertEquals("Lease · ₱250 a day", row.action)
        assertTrue(row.enabled)

        world.onAction(WorldAction.BuyAtStore(StoreItem.Lease(VehicleKind.TRICYCLE, owner.id)))
        assertEquals(Action.LeaseTricycle(owner.id), game.sent.filterIsInstance<Action.LeaseTricycle>().single())
        assertEquals("You lease ${owner.name}'s tricycle at ₱250 a day.", world.ui.toast?.message)
        assertEquals(owner.id, player.lease?.owner)
    }

    @Test
    fun theFleetRowBuysAnotherUntilThree() = runTest {
        human { it.copy(vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE))) }
        val world = world()
        world.openVehiclesTab()
        val one = assertNotNull(world.ui.store).row(StoreItem.Vehicle(VehicleKind.TRICYCLE))
        assertEquals("Buy another · ₱18,000", one.action)
        assertEquals("Fleet 1 of 3", one.note)
        assertTrue(one.enabled)

        world.onAction(WorldAction.BuyAtStore(StoreItem.Vehicle(VehicleKind.TRICYCLE)))
        assertEquals(1, player.fleet.size)
        assertEquals("Fleet 2 of 3", assertNotNull(world.ui.store).row(StoreItem.Vehicle(VehicleKind.TRICYCLE)).note)

        world.onAction(WorldAction.BuyAtStore(StoreItem.Vehicle(VehicleKind.TRICYCLE)))
        val full = assertNotNull(world.ui.store).row(StoreItem.Vehicle(VehicleKind.TRICYCLE))
        assertEquals("Owned", full.action)
        assertEquals("Fleet 3 of 3", full.note)
        assertFalse(full.enabled)
    }

    // ---- The night ----

    @Test
    fun theNightNamesTheDeliveriesAndABoundaryFromALessee() = runTest {
        val kai = neighbour
        human {
            it.copy(leasedOut = listOf(LeasedOutTricycle(VehicleKind.TRICYCLE, kai.id, 300, since = DAY - 2)))
        }
        other {
            it.copy(
                lease = Lease(VehicleKind.TRICYCLE, since = DAY - 2, owner = player.id, pesos = 300),
                vehicles = mapOf(
                    VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, leased = true, owner = player.id),
                ),
            )
        }
        board(haul(takenBy = player.id))
        riding(VehicleKind.TRICYCLE)
        val world = world()
        world.onAction(WorldAction.Moved(world.placeTile("Market")))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Moved(world.placeTile("Plaza")))
        world.onAction(WorldAction.Use)
        game.act(Action.Sleep)
        val night = assertNotNull(world.ui.night)
        assertEquals(180L, night.today.single { it.label == "Deliveries" }.amount)
        assertTrue(night.today.none { it.label == "Requests" })
        assertEquals(300L, night.today.single { it.label == "Boundary from ${kai.name}" }.amount)
        assertTrue(night.today.none { it.label == "Tricycle boundary" })
        assertEquals(night.total.amount, night.moneyLines.sumOf { it.amount ?: 0L })
    }

    @Test
    fun theNightNamesABoundaryToAnOwner() = runTest {
        val mara = neighbour
        other {
            it.copy(leasedOut = listOf(LeasedOutTricycle(VehicleKind.TRICYCLE, player.id, 250, since = DAY - 1)))
        }
        human {
            it.copy(
                lease = Lease(VehicleKind.TRICYCLE, since = DAY - 1, owner = mara.id, pesos = 250),
                vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, leased = true, owner = mara.id)),
            )
        }
        val world = world()
        world.onAction(WorldAction.Moved(Tile(1, 2)))
        game.act(Action.Sleep)
        val night = assertNotNull(world.ui.night)
        assertEquals(-250L, night.today.single { it.label == "Boundary to ${mara.name}" }.amount)
        assertEquals(night.total.amount, night.moneyLines.sumOf { it.amount ?: 0L })
    }

    private companion object {
        const val DAY = 40
    }
}
