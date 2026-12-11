package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-1016: hauling's and leasing out's words. */
class HaulTextsTest {
    @Test
    fun theHaulCard() {
        assertEquals("Haul 120 kg rice", haulTitle(120, "Rice"))
        assertEquals("Market → Eatery", haulRoute("Market", "Eatery"))
        assertEquals("Quarry", haulPlace("quarry"))
        assertEquals("Fits your tricycle (150 kg)", haulFitsLine(VehicleKind.TRICYCLE, 150))
        assertEquals("Needs 120 kg of cargo", haulNeedsCargo(120))
        assertEquals("Loaded · deliver to Eatery", haulLoadedLine("Eatery"))
    }

    @Test
    fun loadAndDeliver() {
        assertEquals("Delivered: Rosa paid ₱180. +10 Labor XP", haulDoneToast("Rosa", 180, 10))
        assertEquals("Cargo 120 / 150 kg", cargoChip(120, 150))
        assertEquals("Cargo 120 kg", cargoChip(120, null))
        assertEquals("Needs 120 kg of cargo; your bicycle holds 30 kg.", tooSmallDetail(120, VehicleKind.BICYCLE, 30))
    }

    @Test
    fun leasingOut() {
        assertEquals("Offered · ₱300 a day", leaseOfferedLine(300))
        assertEquals("Leased to Kai · ₱300 a day", leasedToLine("Kai", 300))
        assertEquals("Mara's tricycle", playersVehicle("Mara", VehicleKind.TRICYCLE))
        assertEquals("Fleet 2 of 3", fleetLine(2, 3))
        assertEquals("Condition 88% · 150 kg · ₱30 fuel a day ridden", playerLeaseLine(88, 150, 30))
        assertEquals("Buy another · ₱18,000", buyAnotherButton(18_000))
        assertEquals("−₱50", boundaryDown(50))
        assertEquals("Boundary from Kai", boundaryFromLine("Kai"))
        assertEquals("Boundary to Mara", boundaryToLine("Mara"))
    }

    @Test
    fun everyLineFits() {
        val name = "Sixteen letters!"
        val lines = listOf(
            ALL_REQUESTS, DELIVERIES, FITS_MY_VEHICLE, ALL_DELIVERIES, haulTitle(300, "Sweet potato"),
            haulRoute("Hardware Store", "Fishing dock"), haulFitsLine(VehicleKind.MOTORCYCLE, 400), haulNeedsCargo(300),
            RIDE_A_VEHICLE,
            endPlayerLeaseMessage(
                name,
                VehicleKind.TRICYCLE,
                4_000,
            ),
            tooSmallDetail(300, VehicleKind.MOTORCYCLE, 40), RIDE_TO_HAUL,
            haulLoadedLine("Hardware Store"), LOADED, NO_DELIVERIES, NO_DELIVERIES_FIT,
            haulLoadedToast(300, "Sweet potato", "Hardware Store"), haulDoneToast("Grandma Pilar", 9_990, 12),
            cargoChip(300, 400), notHereDetail("Hardware Store"), LEASE_IT_OUT, LEASE_OUT_LINE,
            leaseOutButton(4_000), boundaryRangeLine(2_000, 4_000), leaseOfferedLine(4_000), WITHDRAW,
            leasedToLine(name, 4_000), backTomorrowLine(name), playersVehicle(name, VehicleKind.TRICYCLE),
            leasingFromLine(name, 4_000), playerLeaseLine(100, 400, 2_000), buyAnotherButton(180_000), fleetLine(3, 3),
            leaseOfferedToast(VehicleKind.TRICYCLE, 4_000), LEASE_WITHDRAWN,
            leasedFromToast(name, VehicleKind.TRICYCLE, 4_000), boundaryFromLine(name), boundaryToLine(name),
            DELIVERIES_LINE,
        )
        val long = lines.filter { it.length > VEHICLE_MAX_LINE }
        assertTrue(long.isEmpty(), "longer than $VEHICLE_MAX_LINE: $long")
    }
}
