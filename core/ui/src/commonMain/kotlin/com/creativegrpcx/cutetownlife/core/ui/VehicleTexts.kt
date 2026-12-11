package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind

// The vehicles' words (sprint 26, from CTL-1005: breakdowns and storms). Every line ≤ VEHICLE_MAX_LINE characters
// (VehicleTextsTest checks them). CTL-1006 and CTL-1007 add the shop's, the bag's and the license test's.

/** The longest line any vehicle text may be. */
const val VEHICLE_MAX_LINE: Int = 70

/** The vehicle's name in a sentence: "tricycle". */
fun VehicleKind.noun(): String = name.lowercase()

/**
 * The VEHICLE_BROKE notice (CTL-1005): "Your motorcycle broke down (condition 38). Repair it before you ride." Args: the
 * kind's name, its condition.
 */
fun vehicleBrokeNotice(kind: VehicleKind?, condition: Int): String =
    "Your ${kind?.noun() ?: "vehicle"} broke down (condition $condition). Repair it before you ride."

/**
 * The VEHICLE_STORM notice on a typhoon's eve (CTL-1005): "A typhoon lands tomorrow. Your carport keeps your vehicles
 * safe." or "A typhoon lands tomorrow: vehicles out in the open take damage."
 */
fun vehicleStormNotice(strength: StormStrength?, carport: Boolean): String {
    val storm = if (strength == StormStrength.SUPER_TYPHOON) "A super typhoon" else "A typhoon"
    return if (carport) {
        "$storm lands tomorrow. Your carport keeps your vehicles safe."
    } else {
        "$storm lands tomorrow: vehicles out in the open take damage."
    }
}

// CTL-1006: the Hardware Store's Vehicles tab, the bag's Vehicle tab, the HUD chip and the first ride.

/** The vehicle's name on a row or card: "Tricycle". */
fun VehicleKind.title(): String = noun().replaceFirstChar { it.uppercase() }

/**
 * A Vehicles tab row's line (CTL-1006): "60 kg · 20 min across the village · no fuel" without fuel, "40 kg · 7 min ·
 * ₱20 fuel a day ridden" with [fuelPesos] (today's, after inflation and any fuel hike).
 */
fun vehicleShopLine(cargoKg: Int, minutesAcross: Int, fuelPesos: Long): String = if (fuelPesos > 0) {
    "$cargoKg kg · $minutesAcross min · ${pesos(fuelPesos)} fuel a day ridden"
} else {
    "$cargoKg kg · $minutesAcross min across the village · no fuel"
}

/** Under a motor vehicle's row while the player has no driver's license (the button still buys). */
const val LICENSE_NEEDED: String = "License needed"

/** The Vehicles tab's note while a fuel hike (or a conflict overseas) runs. */
const val FUEL_INDEX_LINE: String = "Prices follow the fuel index."

/** The tricycle's lease button: "Lease · ₱300 a day". */
fun leaseButton(pesosPerDay: Long): String = "Lease · ${pesos(pesosPerDay)} a day"

/** The lease row's button while leasing. */
const val END_LEASE: String = "End lease"

/** The lease row's line while leasing: "Leasing · ₱300 a night to Raf". */
fun leasingLine(pesosPerDay: Long): String = "Leasing · ${pesos(pesosPerDay)} a night to Raf"

/** The lease row's line before leasing: "Raf's spare · 150 kg · ₱30 fuel a day ridden". */
fun leaseOfferLine(cargoKg: Int, fuelPesos: Long): String =
    "Raf's spare · $cargoKg kg · ${pesos(fuelPesos)} fuel a day ridden"

/** The question before a lease ends. */
const val END_LEASE_TITLE: String = "End the lease?"

/** The question's words: "Raf takes the tricycle back. Today's ₱300 is still paid tonight." */
fun endLeaseMessage(kind: VehicleKind, pesosPerDay: Long): String =
    "Raf takes the ${kind.noun()} back. Today's ${pesos(pesosPerDay)} is still paid tonight."

/** The question's keep button. */
const val KEEP_LEASE: String = "Keep it"

/** The toast after a lease starts: "You lease Raf's tricycle: ₱300 a night." */
fun leasedToast(kind: VehicleKind, pesosPerDay: Long): String =
    "You lease Raf's ${kind.noun()}: ${pesos(pesosPerDay)} a night."

/** The toast after a lease ends: "Raf has the tricycle back." */
fun leaseEndedToast(kind: VehicleKind): String = "Raf has the ${kind.noun()} back."

/** The bag's Vehicle tab with nothing owned or leased. */
const val NO_VEHICLE_LINE: String = "No vehicle yet. Teddy sells them at the Hardware Store."

/** A broken vehicle's condition line and its Ride button. */
const val BROKEN_DOWN: String = "Broken down"

/** A card's fuel line: "₱20 fuel a day ridden", or "No fuel". */
fun vehicleFuelLine(fuelPesos: Long): String = if (fuelPesos > 0) "${pesos(fuelPesos)} fuel a day ridden" else "No fuel"

/** A card's cargo and speed line: "Carries 40 kg · 7 min across the village". */
fun vehicleCargoLine(cargoKg: Int, minutesAcross: Int): String =
    "Carries $cargoKg kg · $minutesAcross min across the village"

/** Where a vehicle stands at night (the carport, CTL-1005). */
fun parkedLine(carport: Boolean): String = if (carport) "Covered at home" else "Not covered"

/** A leased card's line: "Leased from Raf · ₱300 a night". */
fun leasedFromLine(pesosPerDay: Long): String = "Leased from Raf · ${pesos(pesosPerDay)} a night"

/** The bag's license line with one: "Driver's license · since Rainy 4". */
fun licenseLine(since: String): String = "Driver's license · since $since"

/** The bag's license line without one. */
const val NO_LICENSE_LINE: String = "No license: test at the Village Hall"

/** A card's repair button: "Repair at the Hardware Store · ₱120". */
fun repairVehicleButton(price: Long): String = "Repair at the Hardware Store · ${pesos(price)}"

/** A broken card's mechanic button: "Call a mechanic · ₱370". */
fun mechanicButton(price: Long): String = "Call a mechanic · ${pesos(price)}"

/** The toast after a mechanic's visit: "The mechanic fixed your motorcycle for ₱370." */
fun mechanicDoneToast(kind: VehicleKind, price: Long): String =
    "The mechanic fixed your ${kind.noun()} for ${pesos(price)}."

/** The HUD chip while riding: "On the motorcycle". */
fun ridingChip(kind: VehicleKind): String = "On the ${kind.noun()}"

/** The first ride's toast for each kind: "On the tricycle: 8 min across the village." */
fun firstRideLine(kind: VehicleKind, minutesAcross: Int): String =
    "On the ${kind.noun()}: $minutesAcross min across the village."

/** The quarry trip sheet's row for a vehicle: "Motorcycle · 15 min · ₱20 fuel", "Bicycle · 60 min · free · worn". */
fun tripVehicleLine(kind: VehicleKind, minutes: Int, fuelPesos: Long, worn: Boolean): String {
    val cost = if (fuelPesos > 0) "${pesos(fuelPesos)} fuel" else "free"
    return "${kind.title()} · $minutes min · $cost" + if (worn) " · worn" else ""
}
