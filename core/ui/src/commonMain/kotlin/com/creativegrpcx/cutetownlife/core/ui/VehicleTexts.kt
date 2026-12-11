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
