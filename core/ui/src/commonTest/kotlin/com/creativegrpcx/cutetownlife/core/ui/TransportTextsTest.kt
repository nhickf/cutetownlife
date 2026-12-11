package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.LicenseQuiz
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-1015: the Town vehicles', the professional test's, the route's and the driver's words. */
class TransportTextsTest {
    @Test
    fun theTownRowsAndTheArrival() {
        assertEquals("Order · ₱60,000", orderVehicleButton(60_000))
        assertEquals("Ordered: your jeepney arrives tomorrow morning.", orderedToast(VehicleKind.JEEPNEY))
        assertEquals("Your jeepney arrived from the City.", vehicleArrivedLine(VehicleKind.JEEPNEY))
    }

    @Test
    fun theProfessionalTest() {
        assertEquals("₱800: 8 questions. Pass with 7. It lets you drive a jeepney.", proLicenseIntro(800, 8, 7))
        assertEquals("7 of 8: you passed. The jeepney is yours to drive.", proLicenseResultLine(7, 8, true))
        assertEquals("5 of 8: try again tomorrow.", proLicenseResultLine(5, 8, false))
    }

    @Test
    fun everyProQuestionHasWords() {
        LicenseQuiz.PRO_QUESTIONS.forEach { q ->
            val words = assertNotNull(proLicenseQuestion(q.id), q.id)
            assertEquals(q.answers, words.answers.size, q.id)
            assertTrue(q.correct in words.answers.indices, q.id)
        }
        assertNull(proLicenseQuestion("helmet"))
    }

    @Test
    fun theRouteAndTheTrips() {
        assertEquals("₱5,000 at the Hall, then ₱500 a season.", routeFranchiseCostLine(5_000, 500))
        assertEquals(
            "Drive Village–City: trips at 6, 9, 12, 15 and 18.",
            routeFranchiseTripsLine(listOf(18, 6, 9, 12, 15)),
        )
        assertEquals("Drive 9:00 trip", driveTripLabel("9:00"))
        assertEquals("Next trip 12:00", nextTripLabel("12:00"))
        assertEquals("Village → City → Village · 2 h · 14 riders out", jeepneyTripTitle(120, 14))
    }

    @Test
    fun theDriver() {
        assertEquals("Hire a driver · ₱250 a day", hireDriverButton(250))
        assertEquals("Driver: 8 rides · ₱120 − ₱250 wage", driverNightLine(VehicleKind.TRICYCLE, 8, 0, 120, 250))
        assertEquals("Driver: 3 trips · ₱1,920 − ₱250 wage", driverNightLine(VehicleKind.JEEPNEY, 0, 3, 1_920, 250))
        assertEquals("Jeepney trips · 3", jeepneyTripsLine(3))
    }

    @Test
    fun everyLineFits() {
        val kinds = VehicleKind.entries
        val lines = listOf(
            TOWN_ONLY, TOWN_ONLY_NOTE, orderVehicleButton(1_200_000), FROM_THE_CITY, ORDERED, PRO_LICENSE_NEEDED,
            PRO_TEST_BUTTON, PRO_TEST_TITLE,
            proLicenseLine(
                "Typhoon 28, year 10",
            ),
            proLicenseIntro(10_000, 8, 7), proLicenseResultLine(8, 8, true),
            ROUTE_FRANCHISE_BUTTON, ROUTE_FRANCHISE_TITLE, routeFranchiseCostLine(50_000, 5_000),
            routeFranchiseTripsLine(listOf(6, 9, 12, 15, 18)), ROUTE_FRANCHISE_BOUGHT, driveTripLabel("15:00"),
            nextTripLabel("15:00"), TRIP_TAKEN, STORM_DAY, NO_MORE_TRIPS, jeepneyTripTitle(120, 16),
            hireDriverButton(2_500), DRIVER_HIRED, LET_DRIVER_GO, WITH_DRIVER, jeepneyTripsLine(5),
            driverNightLine(VehicleKind.JEEPNEY, 0, 5, 12_000, 2_500),
        ) +
            kinds.flatMap {
                listOf(orderedToast(it), vehicleArrivedLine(it), driverHiredToast(it), driverGoneToast(it))
            } +
            LicenseQuiz.PRO_QUESTIONS.flatMap { q ->
                proLicenseQuestion(q.id)!!.let { listOf(it.question) + it.answers }
            }
        val long = lines.filter { it.length > VEHICLE_MAX_LINE }
        assertTrue(long.isEmpty(), "longer than $VEHICLE_MAX_LINE: $long")
    }
}
