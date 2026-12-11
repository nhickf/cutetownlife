package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** CTL-1010: the multicab and the jeepney (Town, ordered from the City) and the professional license. */
class TownVehiclesTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.acted(action: Action): Outcome {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome
    }

    private fun GameState.act(action: Action): GameState = acted(action).state

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private val GameState.night: PlayerNight get() = assertNotNull(lastNight).players.single()

    /** A farmer in a Village at 09:00 with cash for a jeepney. */
    private val village = GameState.newFarmer(seed = 1).withPlayer { it.copy(clock = Clock.at(9, 0), cash = 200_000) }

    /** The same at Town level. */
    private val town = village.copy(townLevel = TownLevel.TOWN)

    private val licensed = town.withPlayer { it.copy(license = License(sinceDay = 1)) }

    private val professional = town.withPlayer { it.copy(license = License(sinceDay = 1, professional = true)) }

    private fun GameState.owning(kind: VehicleKind) =
        withPlayer { it.copy(vehicles = it.vehicles + (kind to Vehicle(kind))) }

    private fun GameState.proAnswers(right: Int): List<Int> = proLicenseQuestions(SOLO_PLAYER_ID).mapIndexed { i, q ->
        if (i < right) q.correct else (q.correct + 1) % q.answers
    }

    @Test
    fun theMulticabAndTheJeepneyRows() {
        val table = VehicleTunables().table
        assertEquals(
            VehicleSpec(
                pricePesos = 60_000,
                minutesAcross = 6,
                cargoKg = 400,
                fuelPesosPerDay = 50,
                needsLicense = true,
                wearPerDay = 3,
                quarryMinutes = 15,
                townLevel = TownLevel.TOWN,
            ),
            table[VehicleKind.MULTICAB],
        )
        assertEquals(
            VehicleSpec(
                pricePesos = 120_000,
                minutesAcross = 8,
                cargoKg = 300,
                fuelPesosPerDay = 80,
                needsLicense = true,
                wearPerDay = 3,
                quarryMinutes = 20,
                townLevel = TownLevel.TOWN,
                professional = true,
            ),
            table[VehicleKind.JEEPNEY],
        )
        // Neither is leased; the Village's rows stay Village and need no professional license.
        assertNull(table.getValue(VehicleKind.MULTICAB).leasePesosPerDay)
        assertNull(table.getValue(VehicleKind.JEEPNEY).leasePesosPerDay)
        listOf(VehicleKind.KARITON, VehicleKind.BICYCLE, VehicleKind.MOTORCYCLE, VehicleKind.TRICYCLE).forEach {
            assertEquals(TownLevel.VILLAGE, table.getValue(it).townLevel)
            assertFalse(table.getValue(it).professional)
        }
        assertEquals(listOf(VehicleKind.MULTICAB, VehicleKind.JEEPNEY), VehicleTunables.TOWN_KINDS)
        assertTrue(Tunables().isMotor(VehicleKind.MULTICAB))
        assertTrue(Tunables().isMotor(VehicleKind.JEEPNEY))
    }

    @Test
    fun aTownVehicleBelowTownIsNotTown() {
        assertEquals(Rejection.NotTown, village.refused(Action.BuyVehicle(VehicleKind.MULTICAB)))
        assertEquals(Rejection.NotTown, village.refused(Action.BuyVehicle(VehicleKind.JEEPNEY)))
        assertEquals(Rejection.NotTown, village.buyVehicleRefusal(SOLO_PLAYER_ID, VehicleKind.JEEPNEY))
        // The Village's kinds are bought as before.
        assertNull(village.buyVehicleRefusal(SOLO_PLAYER_ID, VehicleKind.TRICYCLE))
        // At Town, and at City, it is sold.
        assertNull(town.buyVehicleRefusal(SOLO_PLAYER_ID, VehicleKind.MULTICAB))
        assertNull(village.copy(townLevel = TownLevel.CITY).buyVehicleRefusal(SOLO_PLAYER_ID, VehicleKind.JEEPNEY))
    }

    @Test
    fun orderedFromTheCityPaidNowThereTheNextMorning() {
        val ordered = town.act(Action.BuyVehicle(VehicleKind.JEEPNEY))
        val p = ordered.player
        assertEquals(200_000 - 120_000L, p.cash)
        assertEquals(-120_000L, p.flowsToday[MoneyFlow.VEHICLES])
        assertEquals(VehicleOrder(VehicleKind.JEEPNEY, town.date.day), p.vehicleOrder)
        assertTrue(VehicleKind.JEEPNEY !in p.vehicles, "not there yet")
        assertEquals(town.player.clock + town.tunables.errandCost.minutes, p.clock)
        // Waiting: another Town vehicle or the same kind is VehicleOrdered; a Village vehicle is still bought.
        assertEquals(
            Rejection.VehicleOrdered(VehicleKind.JEEPNEY),
            ordered.refused(Action.BuyVehicle(VehicleKind.JEEPNEY)),
        )
        assertEquals(
            Rejection.VehicleOrdered(VehicleKind.JEEPNEY),
            ordered.refused(Action.BuyVehicle(VehicleKind.MULTICAB)),
        )
        assertNull(ordered.buyVehicleRefusal(SOLO_PLAYER_ID, VehicleKind.BICYCLE))
        // The night brings it: fresh, the order cleared, the night and a notice say so.
        val morning = ordered.act(Action.Sleep)
        val vehicle = assertNotNull(morning.player.vehicles[VehicleKind.JEEPNEY])
        assertEquals(Vehicle(VehicleKind.JEEPNEY), vehicle)
        assertNull(morning.player.vehicleOrder)
        assertEquals(VehicleKind.JEEPNEY, morning.night.vehicleArrived)
        val notice = morning.player.inbox.single { it.kind == NoticeKind.VEHICLE_ARRIVED }
        assertEquals(listOf("JEEPNEY"), notice.args)
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        // Owned now: buying it again is AlreadyOwnsVehicle, and the multicab can be ordered.
        val open = morning.withPlayer { it.copy(clock = Clock.at(9, 0)) }
        assertEquals(
            Rejection.AlreadyOwnsVehicle(VehicleKind.JEEPNEY),
            open.refused(Action.BuyVehicle(VehicleKind.JEEPNEY)),
        )
        assertNull(open.buyVehicleRefusal(SOLO_PLAYER_ID, VehicleKind.MULTICAB))
    }

    @Test
    fun aNightWithoutAnOrderBringsNothing() {
        val morning = town.act(Action.Sleep)
        assertNull(morning.night.vehicleArrived)
        assertTrue(morning.player.inbox.none { it.kind == NoticeKind.VEHICLE_ARRIVED })
    }

    @Test
    fun theVillagesKindsStayBoughtOnTheSpot() {
        val bought = town.act(Action.BuyVehicle(VehicleKind.TRICYCLE))
        assertNull(bought.player.vehicleOrder)
        assertEquals(Vehicle(VehicleKind.TRICYCLE), bought.player.vehicles[VehicleKind.TRICYCLE])
    }

    @Test
    fun theTownPriceIsInflatedAndCashIsChecked() {
        val inflated = town.copy(priceIndexPermille = 1_100)
        assertEquals(66_000L, inflated.vehiclePrice(VehicleKind.MULTICAB))
        val poor = town.withPlayer { it.copy(cash = 59_999) }
        assertEquals(
            Rejection.NotEnoughCash(needed = 60_000, available = 59_999),
            poor.refused(Action.BuyVehicle(VehicleKind.MULTICAB)),
        )
    }

    @Test
    fun theJeepneyNeedsTheProfessionalLicenseTheMulticabOnlyTheDriversLicense() {
        // No license at all: both refused.
        val none = town.owning(VehicleKind.MULTICAB).owning(VehicleKind.JEEPNEY)
        assertEquals(
            Rejection.NeedsLicense(VehicleKind.MULTICAB),
            none.refused(Action.RideVehicle(VehicleKind.MULTICAB)),
        )
        assertEquals(Rejection.NeedsLicense(VehicleKind.JEEPNEY), none.refused(Action.RideVehicle(VehicleKind.JEEPNEY)))
        // A driver's license: the multicab rides, the jeepney doesn't, nor goes to the quarry.
        val driver = licensed.owning(VehicleKind.MULTICAB).owning(VehicleKind.JEEPNEY)
        assertEquals(VehicleKind.MULTICAB, driver.act(Action.RideVehicle(VehicleKind.MULTICAB)).player.riding)
        assertEquals(
            Rejection.NeedsLicense(VehicleKind.JEEPNEY),
            driver.refused(Action.RideVehicle(VehicleKind.JEEPNEY)),
        )
        val trip = driver.withPlayer { it.copy(clock = Clock.at(6, 0), mining = it.mining.copy(pass = true)) }
            .copy(projects = town.projects + TownProject.QUARRY_ROAD)
        assertEquals(
            Rejection.NeedsLicense(VehicleKind.JEEPNEY),
            trip.refused(Action.GoToQuarry(by = VehicleKind.JEEPNEY)),
        )
        val proTrip = trip.withPlayer { it.copy(license = License(sinceDay = 1, professional = true)) }
        assertEquals(proTrip.player.clock + 20, proTrip.act(Action.GoToQuarry(by = VehicleKind.JEEPNEY)).player.clock)
        // Professional: the jeepney rides.
        val pro = professional.owning(VehicleKind.JEEPNEY)
        assertEquals(VehicleKind.JEEPNEY, pro.act(Action.RideVehicle(VehicleKind.JEEPNEY)).player.riding)
    }

    @Test
    fun theProTestsQuestions() {
        assertEquals(12, LicenseQuiz.PRO_QUESTIONS.size)
        assertEquals((1..12).map { "pro-$it" }, LicenseQuiz.PRO_QUESTIONS.map { it.id })
        assertTrue(LicenseQuiz.PRO_QUESTIONS.all { it.answers == 3 && it.correct in 0 until 3 })
        val today = proLicenseQuestions(worldSeed = 7, day = 3, playerId = "p1", count = 8)
        assertEquals(8, today.size)
        assertEquals(8, today.toSet().size)
        assertEquals(today, proLicenseQuestions(7, 3, "p1", 8))
        assertTrue((1..10).map { proLicenseQuestions(7, it, "p1", 8) }.toSet().size > 1)
        assertTrue((1..10).map { proLicenseQuestions(7, 3, "p$it", 8) }.toSet().size > 1)
        assertEquals(8, licensed.proLicenseQuestions(SOLO_PLAYER_ID).size)
    }

    @Test
    fun theProTestsRefusals() {
        val pro = Action.TakeLicenseTest(licensed.proAnswers(8), professional = true)
        // The driver's license first, then Town.
        assertEquals(Rejection.NeedsLicense(VehicleKind.JEEPNEY), town.refused(pro))
        assertEquals(
            Rejection.NeedsLicense(VehicleKind.JEEPNEY),
            village.refused(Action.TakeLicenseTest(emptyList(), professional = true)),
        )
        val villageDriver = licensed.copy(townLevel = TownLevel.VILLAGE)
        assertEquals(Rejection.NotTown, villageDriver.refused(pro))
        // The hall's hours and the quarry.
        val night = licensed.withPlayer { it.copy(clock = Clock.at(19, 0)) }
        assertIs<Rejection.HallClosed>(night.refused(pro))
        val quarry = licensed.withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }
        assertEquals(Rejection.NotHere(VILLAGE_HALL_PLACE), quarry.refused(pro))
        // Already professional, and short of cash.
        assertEquals(Rejection.AlreadyLicensed, professional.proLicenseRefusal(SOLO_PLAYER_ID))
        val poor = licensed.withPlayer { it.copy(cash = 799) }
        assertEquals(Rejection.NotEnoughCash(needed = 800, available = 799), poor.refused(pro))
        // Wrong number of answers.
        assertEquals(
            Rejection.InvalidAnswers(8),
            licensed.refused(Action.TakeLicenseTest(listOf(0, 0, 0, 0, 0), professional = true)),
        )
    }

    @Test
    fun sevenOrEightRightPassAndMakeTheLicenseProfessional() {
        listOf(7, 8).forEach { right ->
            val outcome = licensed.acted(Action.TakeLicenseTest(licensed.proAnswers(right), professional = true))
            assertEquals(LicenseTestResult(score = right, passed = true), outcome.licenseTest)
            assertEquals(License(sinceDay = 1, professional = true), outcome.state.player.license)
            val p = outcome.state.player
            assertEquals(200_000 - 800L, p.cash)
            assertEquals(-800L, p.flowsToday[MoneyFlow.PERMITS])
            assertEquals(Clock.at(9, 30), p.clock)
            assertEquals(licensed.player.stamina, p.stamina)
        }
    }

    @Test
    fun sixRightFailsKeepsTheDriversLicenseAndTheFee() {
        val outcome = licensed.acted(Action.TakeLicenseTest(licensed.proAnswers(6), professional = true))
        assertEquals(LicenseTestResult(score = 6, passed = false), outcome.licenseTest)
        assertEquals(License(sinceDay = 1), outcome.state.player.license)
        assertEquals(200_000 - 800L, outcome.state.player.cash)
        assertEquals(licensed.date.day, outcome.state.player.licenseTestedOn)
    }

    @Test
    fun theFeeIsInflated() {
        val inflated = licensed.copy(priceIndexPermille = 1_100)
        assertEquals(880L, inflated.proLicensePrice())
    }

    @Test
    fun oneTryADaySharedWithTheDriversTest() {
        // A driver's test passed today: no professional test until tomorrow.
        val noLicense = town.withPlayer { it.copy(cash = 5_000) }
        val driverAnswers = noLicense.licenseQuestions(SOLO_PLAYER_ID).map { it.correct }
        val passed = noLicense.act(Action.TakeLicenseTest(driverAnswers))
        assertNotNull(passed.player.license)
        assertEquals(Rejection.TestedToday, passed.proLicenseRefusal(SOLO_PLAYER_ID))
        // A failed professional test: again tomorrow, not today.
        val failed = licensed.act(Action.TakeLicenseTest(licensed.proAnswers(0), professional = true))
        assertEquals(
            Rejection.TestedToday,
            failed.refused(Action.TakeLicenseTest(failed.proAnswers(8), professional = true)),
        )
        val tomorrow = failed.act(Action.Sleep).withPlayer { it.copy(clock = Clock.at(9, 0)) }
        assertNull(tomorrow.proLicenseRefusal(SOLO_PLAYER_ID))
        val pro = tomorrow.act(Action.TakeLicenseTest(tomorrow.proAnswers(8), professional = true))
        assertTrue(assertNotNull(pro.player.license).professional)
    }

    @Test
    fun netWorthAndThePropertyValueCountAMulticab() {
        val owned = town.owning(VehicleKind.MULTICAB)
        assertEquals(30_000L, owned.netWorth(SOLO_PLAYER_ID) - town.netWorth(SOLO_PLAYER_ID))
        assertEquals(30_000L, owned.propertyValue(owned.player) - town.propertyValue(town.player))
        assertEquals(60_000L, town.owning(VehicleKind.JEEPNEY).netWorth(SOLO_PLAYER_ID) - town.netWorth(SOLO_PLAYER_ID))
        // On order (paid, there tonight) it counts already, so buying moves cash into the vehicle at half its price.
        val ordered = town.act(Action.BuyVehicle(VehicleKind.MULTICAB))
        assertEquals(town.netWorth(SOLO_PLAYER_ID) - 30_000L, ordered.netWorth(SOLO_PLAYER_ID))
        assertEquals(
            ordered.netWorth(SOLO_PLAYER_ID),
            ordered.withPlayer {
                it.vehicleArrived().first
            }.netWorth(SOLO_PLAYER_ID),
        )
    }

    @Test
    fun saveRoundTrip() {
        val state = town.act(Action.BuyVehicle(VehicleKind.JEEPNEY))
            .withPlayer { it.copy(license = License(sinceDay = 2, professional = true)) }
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(state)))
        assertEquals(state, loaded.state)
    }

    @Test
    fun aVersion75SaveGetsTheTownRowsAndNoOrder() {
        val root = Json.parseToJsonElement(SaveCodec.encode(licensed)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = government.getValue("town").jsonObject
        val vehicles = town.getValue("vehicles").jsonObject
        val table = vehicles.getValue("table").jsonObject
        // A v75 row has no townLevel or professional key; the saved tricycle row is kept as saved.
        val oldTrike = Json.encodeToJsonElement(
            VehicleSpec.serializer(),
            VehicleSpec(pricePesos = 20_000, minutesAcross = 8, cargoKg = 150, wearPerDay = 3, quarryMinutes = 18),
        ).jsonObject.let { JsonObject(it - "townLevel" - "professional") }
        val oldTable = JsonObject(table - "MULTICAB" - "JEEPNEY" + ("TRICYCLE" to oldTrike))
        val oldVehicles = JsonObject(
            vehicles - "proLicensePesos" - "proLicenseQuestions" - "proLicensePassScore" - "proLicenseMinutes" +
                ("table" to oldTable),
        )
        val players = JsonArray(
            state.getValue("players").jsonArray.map { p ->
                val player = p.jsonObject
                val license = JsonObject(player.getValue("license").jsonObject - "professional")
                JsonObject(player - "vehicleOrder" + ("license" to license))
            },
        )
        val old = JsonObject(
            state + ("players" to players) + (
                "tunables" to JsonObject(
                    tunables + (
                        "government" to JsonObject(
                            government + ("town" to JsonObject(town + ("vehicles" to oldVehicles))),
                        )
                        ),
                )
                ),
        )
        val v75 = JsonObject(root + ("version" to JsonPrimitive(75)) + ("state" to old))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v75.toString()))
        assertEquals(75, loaded.fromVersion)
        assertNull(loaded.state.player.vehicleOrder)
        assertEquals(License(sinceDay = 1), loaded.state.player.license)
        val loadedVehicles = loaded.state.tunables.government.town.vehicles
        val loadedTable = loadedVehicles.table
        assertEquals(20_000L, loadedTable.getValue(VehicleKind.TRICYCLE).pricePesos, "a saved row is kept")
        assertEquals(TownLevel.VILLAGE, loadedTable.getValue(VehicleKind.TRICYCLE).townLevel)
        assertEquals(VehicleTunables.DEFAULT_TABLE[VehicleKind.MULTICAB], loadedTable[VehicleKind.MULTICAB])
        assertEquals(VehicleTunables.DEFAULT_TABLE[VehicleKind.JEEPNEY], loadedTable[VehicleKind.JEEPNEY])
        assertEquals(800L, loadedVehicles.proLicensePesos)
        assertEquals(8, loadedVehicles.proLicenseQuestions)
        assertEquals(7, loadedVehicles.proLicensePassScore)
        assertEquals(30, loadedVehicles.proLicenseMinutes)
    }
}
