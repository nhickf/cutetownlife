package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Franchise
import com.creativegrpcx.cutetownlife.core.sim.HiredDriver
import com.creativegrpcx.cutetownlife.core.sim.JeepneyLeg
import com.creativegrpcx.cutetownlife.core.sim.License
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.jeepneyFare
import com.creativegrpcx.cutetownlife.core.sim.jeepneyRiders
import com.creativegrpcx.cutetownlife.core.sim.proLicenseQuestions
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.FROM_THE_CITY
import com.creativegrpcx.cutetownlife.core.ui.LET_DRIVER_GO
import com.creativegrpcx.cutetownlife.core.ui.ORDERED
import com.creativegrpcx.cutetownlife.core.ui.PRO_LICENSE_NEEDED
import com.creativegrpcx.cutetownlife.core.ui.ROUTE_FRANCHISE_BOUGHT
import com.creativegrpcx.cutetownlife.core.ui.TOWN_ONLY
import com.creativegrpcx.cutetownlife.core.ui.TOWN_ONLY_NOTE
import com.creativegrpcx.cutetownlife.core.ui.WITH_DRIVER
import com.creativegrpcx.cutetownlife.core.ui.proLicenseQuestion
import com.creativegrpcx.cutetownlife.core.ui.rideDoneToast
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
 * Town vehicles, the professional test and the jeepney on screen (CTL-1015, D-1502, D-1503): the Hardware Store's Town
 * rows and the order, the professional test, the route franchise card, the jeep stop's Drive button and the trip card,
 * hiring and letting a driver go, the night's jeepney and driver lines, on the real engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TownVehiclesViewModelTest {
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

    /** A farmer (Labor isn't its core skill: a trip's XP is the plain 20) on day 40, 10:00, with cash. */
    @BeforeTest
    fun aFarmer() = runTest {
        fake.newGame(1, NewGame(role = Role.FARMER))
        fake.update { it.copy(date = GameDate(DAY)) }
        human { it.copy(clock = Clock.at(10, 0), stamina = 500, cash = 300_000) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private fun town() = fake.update { it.copy(townLevel = TownLevel.TOWN) }

    /** On the jeepney with the professional license and the route franchise, at [clock], in Town. */
    private fun jeepneyDriver(clock: Clock) {
        town()
        human {
            it.copy(
                clock = clock,
                license = License(sinceDay = 1, professional = true),
                routeFranchise = Franchise(sinceDay = 1),
                vehicles = mapOf(VehicleKind.JEEPNEY to Vehicle(VehicleKind.JEEPNEY, riddenOn = DAY)),
                riding = VehicleKind.JEEPNEY,
            )
        }
    }

    private fun WorldViewModel.openVehiclesTab() {
        onAction(WorldAction.Moved(Tile(4, 0)))
        assertEquals("hardware-store", ui.map?.id)
        onAction(WorldAction.Use)
        onAction(WorldAction.Shop)
        onAction(WorldAction.ChooseStoreTab(StoreTab.Vehicles))
    }

    private fun WorldViewModel.toDesk() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
    }

    private fun StoreSheet.row(kind: VehicleKind) = rows.single { it.item == StoreItem.Vehicle(kind) }

    // ---- The Hardware Store's Town rows ----

    @Test
    fun belowTownTheTownRowsAreGreyed() = runTest {
        val world = world()
        world.openVehiclesTab()
        val sheet = assertNotNull(world.ui.store)
        for (kind in listOf(VehicleKind.MULTICAB, VehicleKind.JEEPNEY)) {
            val row = sheet.row(kind)
            assertEquals(TOWN_ONLY, row.action)
            assertFalse(row.enabled)
            assertEquals(TOWN_ONLY_NOTE, row.note)
        }
        assertEquals("₱60,000", sheet.row(VehicleKind.MULTICAB).price)
        assertEquals("₱120,000", sheet.row(VehicleKind.JEEPNEY).price)
    }

    @Test
    fun atTownTheyAreOrderedFromTheCityAndArriveInTheMorning() = runTest {
        town()
        human { it.copy(license = License(sinceDay = 1)) }
        val world = world()
        world.openVehiclesTab()
        val multicab = world.ui.store!!.row(VehicleKind.MULTICAB)
        assertEquals("Order · ₱60,000", multicab.action)
        assertTrue(multicab.enabled)
        assertEquals(FROM_THE_CITY, multicab.note)
        val jeepney = world.ui.store!!.row(VehicleKind.JEEPNEY)
        assertEquals("Order · ₱120,000", jeepney.action)
        assertEquals("$FROM_THE_CITY · $PRO_LICENSE_NEEDED", jeepney.note, "the order still goes through")
        assertTrue(jeepney.enabled)

        world.onAction(WorldAction.BuyAtStore(StoreItem.Vehicle(VehicleKind.JEEPNEY)))
        assertTrue(game.sent.contains(Action.BuyVehicle(VehicleKind.JEEPNEY)))
        assertEquals("Ordered: your jeepney arrives tomorrow morning.", world.ui.toast?.message)
        val ordered = world.ui.store!!.row(VehicleKind.JEEPNEY)
        assertEquals(ORDERED, ordered.action)
        assertFalse(ordered.enabled)
        val other = world.ui.store!!.row(VehicleKind.MULTICAB)
        assertFalse(other.enabled, "one Town vehicle on order at a time")
        assertEquals(
            "Your jeepney comes from the City tomorrow morning.",
            other.note,
        )

        fake.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        val morning = assertNotNull(world.ui.morning)
        assertEquals("Your jeepney arrived from the City.", morning.today.first())
        assertTrue(VehicleKind.JEEPNEY in player.vehicles)
    }

    // ---- The professional test ----

    @Test
    fun theProfessionalTestReplacesTheLicenseTestFromTown() = runTest {
        human { it.copy(license = License(sinceDay = 1)) }
        val world = world()
        world.toDesk()
        assertFalse(world.ui.licenseButton, "licensed, below Town: no test to take")
        town()
        assertTrue(world.ui.licenseButton)
        assertTrue(world.ui.licenseProfessional)
        world.onAction(WorldAction.OpenLicenseTest)
        val intro = assertNotNull(world.ui.licenseTest)
        assertEquals("Professional license test", intro.title)
        assertEquals("₱800: 8 questions. Pass with 7. It lets you drive a jeepney.", intro.intro)
        assertEquals("Take the test · ₱800", intro.takeButton)
        assertNull(intro.blocked)
        assertEquals(8, intro.questions.size)
        val asked = engine.proLicenseQuestions(player.id)
        assertEquals("Question 1 of 8", intro.questions.first().counter)
        assertEquals(proLicenseQuestion(asked.first().id)?.question, intro.questions.first().question)

        world.onAction(WorldAction.StartLicenseTest)
        assertEquals(LicenseStage.Questions, world.ui.licenseTest?.stage)
        world.onAction(WorldAction.SubmitLicenseTest(asked.map { it.correct }))
        assertTrue(game.sent.contains(Action.TakeLicenseTest(asked.map { it.correct }, professional = true)))
        assertEquals("8 of 8: you passed. The jeepney is yours to drive.", world.ui.licenseTest?.result)
        assertEquals(true, player.license?.professional)
        world.onAction(WorldAction.CloseLicenseTest)
        assertFalse(world.ui.licenseButton, "the professional license held: no button")
    }

    @Test
    fun aFailedProfessionalTestSaysTryAgain() = runTest {
        town()
        human { it.copy(license = License(sinceDay = 1)) }
        val world = world()
        world.toDesk()
        world.onAction(WorldAction.OpenLicenseTest)
        world.onAction(WorldAction.StartLicenseTest)
        val wrong = engine.proLicenseQuestions(player.id).map { (it.correct + 1) % it.answers }
        world.onAction(WorldAction.SubmitLicenseTest(wrong))
        assertEquals("0 of 8: try again tomorrow.", world.ui.licenseTest?.result)
        assertEquals(false, player.license?.professional)
    }

    // ---- The route franchise ----

    @Test
    fun theRouteFranchiseCardFromTownWithAJeepney() = runTest {
        val world = world()
        world.toDesk()
        assertFalse(world.ui.routeFranchiseButton, "below Town, no jeepney")
        town()
        assertFalse(world.ui.routeFranchiseButton, "no jeepney yet")
        human { it.copy(vehicles = mapOf(VehicleKind.JEEPNEY to Vehicle(VehicleKind.JEEPNEY))) }
        assertTrue(world.ui.routeFranchiseButton)
        world.onAction(WorldAction.OpenRouteFranchise)
        val card = assertNotNull(world.ui.routeFranchiseCard)
        assertEquals("Route franchise", card.title)
        assertEquals(
            listOf("₱5,000 at the Hall, then ₱500 a season.", "Drive Village–City: trips at 6, 9, 12, 15 and 18."),
            card.lines,
        )
        assertEquals("Get it · ₱5,000", card.buyButton)
        assertNull(card.blocked)
        assertTrue(card.route)
        assertTrue(world.ui.holdsWalking)

        world.onAction(WorldAction.BuyRouteFranchise)
        assertTrue(game.sent.contains(Action.BuyRouteFranchise))
        assertNotNull(player.routeFranchise)
        assertNull(world.ui.routeFranchiseCard)
        assertEquals(ROUTE_FRANCHISE_BOUGHT, world.ui.toast?.message)
        assertFalse(world.ui.routeFranchiseButton, "held: the button goes")
    }

    @Test
    fun backClosesTheRouteFranchiseCard() = runTest {
        town()
        human { it.copy(vehicles = mapOf(VehicleKind.JEEPNEY to Vehicle(VehicleKind.JEEPNEY))) }
        val world = world()
        world.toDesk()
        world.onAction(WorldAction.OpenRouteFranchise)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.routeFranchiseCard)
        assertFalse(game.sent.contains(Action.BuyRouteFranchise))
    }

    // ---- The jeep stop ----

    @Test
    fun theStopOffersTheTripInsideItsBoardingMinutes() = runTest {
        jeepneyDriver(Clock.at(9, 5))
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.DriveTrip, reach.verb)
        assertEquals("Drive 9:00 trip", reach.label)
        assertNull(reach.blocked)
    }

    @Test
    fun outsideTheMinutesItNamesTheNextTrip() = runTest {
        jeepneyDriver(Clock.at(10, 0))
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        assertEquals("Next trip 12:00", world.ui.inReach?.blocked?.label)
        human { it.copy(clock = Clock.at(19, 0)) }
        assertEquals("No trips", world.ui.inReach?.blocked?.label)
    }

    @Test
    fun aTripAnotherJeepneyTookAndAStormDay() = runTest {
        jeepneyDriver(Clock.at(12, 3))
        fake.update { s -> s.copy(players = s.players.map { if (it.human) it else it.copy(tripsToday = listOf(12)) }) }
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        assertEquals("Trip taken", world.ui.inReach?.blocked?.label)
        fake.update {
            it.copy(stormToday = Storm(StormStrength.TYPHOON, it.date, it.date, cropLossPercent = 10))
        }
        assertEquals("Storm", world.ui.inReach?.blocked?.label)
    }

    @Test
    fun withoutTheRouteFranchiseTheStopStaysTravel() = runTest {
        jeepneyDriver(Clock.at(9, 5))
        human { it.copy(routeFranchise = null) }
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        assertEquals(Verb.Travel, world.ui.inReach?.verb)
    }

    @Test
    fun driveOpensTheTripCardAndItsBarSendsTheTrip() = runTest {
        jeepneyDriver(Clock.at(9, 5))
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        world.onAction(WorldAction.Use)
        val card = assertNotNull(world.ui.jeepneyTrip)
        val out = engine.jeepneyRiders(9, JeepneyLeg.OUT)
        val back = engine.jeepneyRiders(9, JeepneyLeg.BACK)
        assertEquals("Village → City → Village · 2 h · $out riders out", card.title)
        assertTrue(world.ui.holdsWalking)
        assertTrue(game.sent.none { it is Action.DriveJeepneyTrip }, "nothing until the bar filled")

        val cash = player.cash
        world.onAction(WorldAction.DriveJeepneyTrip(9))
        assertTrue(game.sent.contains(Action.DriveJeepneyTrip("stop")))
        assertNull(world.ui.jeepneyTrip)
        val pesos = (out + back) * engine.jeepneyFare()
        assertEquals(cash + pesos, player.cash)
        assertEquals(rideDoneToast(pesos, 20), world.ui.toast?.message)
        assertEquals(Clock.at(11, 5), player.clock)
    }

    @Test
    fun backOnTheTripCardSendsNothing() = runTest {
        jeepneyDriver(Clock.at(9, 5))
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        world.onAction(WorldAction.Use)
        assertNotNull(world.ui.jeepneyTrip)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.jeepneyTrip)
        world.onAction(WorldAction.DriveJeepneyTrip(9))
        assertTrue(game.sent.none { it is Action.DriveJeepneyTrip })
    }

    // ---- Hired drivers ----

    @Test
    fun hireAndLetGoFromTheVehicleCard() = runTest {
        jeepneyDriver(Clock.at(10, 0))
        val world = world()
        var card = engine.vehiclePanel(player, indoors = false).cards.single()
        val hire = assertNotNull(card.driver)
        assertEquals("Hire a driver · ₱250 a day", hire.label)
        assertTrue(hire.enabled)
        assertFalse(card.driverHired)

        world.onAction(WorldAction.HireDriver(VehicleKind.JEEPNEY))
        assertTrue(game.sent.contains(Action.HireDriver(VehicleKind.JEEPNEY)))
        assertEquals("A driver takes the jeepney out from tomorrow.", world.ui.toast?.message)
        card = engine.vehiclePanel(player, indoors = false).cards.single()
        assertEquals(LET_DRIVER_GO, card.driver?.label)
        assertTrue(card.driverHired)
        assertEquals("Driver hired", card.driverLine)

        world.onAction(WorldAction.FireDriver)
        assertTrue(game.sent.contains(Action.FireDriver))
        assertNull(player.driver)
        assertEquals("Your driver went home. The jeepney is yours again.", world.ui.toast?.message)
    }

    @Test
    fun hiringNeedsTheFranchiseAndOtherKindsHaveNoButton() = runTest {
        jeepneyDriver(Clock.at(10, 0))
        human {
            it.copy(
                routeFranchise = null,
                vehicles = it.vehicles + (VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE)),
            )
        }
        val cards = engine.vehiclePanel(player, indoors = false).cards
        assertNull(cards.single { it.kind == VehicleKind.BICYCLE }.driver)
        val hire = assertNotNull(cards.single { it.kind == VehicleKind.JEEPNEY }.driver)
        assertFalse(hire.enabled)
        assertEquals("You need the route franchise: the Village Hall sells it.", hire.why)
    }

    @Test
    fun theDriverHasTheVehicleOutFromTheDayAfter() = runTest {
        jeepneyDriver(Clock.at(10, 0))
        human { it.copy(riding = null, driver = HiredDriver(VehicleKind.JEEPNEY, since = DAY - 1)) }
        val card = engine.vehiclePanel(player, indoors = false).cards.single()
        assertEquals(WITH_DRIVER, card.ride.label)
        assertFalse(card.ride.enabled)
    }

    // ---- The night ----

    @Test
    fun theNightHasTheJeepneyAndDriverLines() = runTest {
        jeepneyDriver(Clock.at(9, 5))
        human {
            it.copy(
                franchise = Franchise(sinceDay = 1),
                vehicles = it.vehicles + (VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE)),
                driver = HiredDriver(VehicleKind.TRICYCLE, since = DAY - 1),
            )
        }
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.DriveJeepneyTrip(9))
        val trip = (engine.jeepneyRiders(9, JeepneyLeg.OUT) + engine.jeepneyRiders(9, JeepneyLeg.BACK)) *
            engine.jeepneyFare()
        game.act(Action.Sleep)
        val night = assertNotNull(world.ui.night)
        assertEquals(
            listOf("Jeepney trips · 1", "Driver: 8 rides · ₱120 − ₱250 wage", "Fuel"),
            night.transport.map { it.label },
        )
        assertEquals(trip, night.transport[0].amount)
        assertEquals(120L - 250L, night.transport[1].amount)
        assertEquals(-110L, night.transport[2].amount, "the jeepney's ₱80 and the tricycle's ₱30")
        assertTrue(night.today.none { it.label == "Helper wages" }, "the driver's wage is in the driver's line")
        assertEquals(night.total.amount, night.moneyLines.sumOf { it.amount ?: 0L })
    }

    private companion object {
        const val DAY = 40
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_DESK = Tile(6, 2)
        val BY_THE_STOP = Tile(13, 4)
    }
}
