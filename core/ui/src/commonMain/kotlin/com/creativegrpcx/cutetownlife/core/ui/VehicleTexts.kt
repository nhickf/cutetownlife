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
 * The VEHICLE_STORM notice on a typhoon's eve (CTL-1005, CTL-1007): "Typhoon tomorrow: park the tricycle at home under
 * the carport." or "Typhoon tomorrow: no carport, so the tricycle may be damaged." With no [kind] (a notice read
 * without the player, or several vehicles) "your vehicles" stands in.
 */
fun vehicleStormNotice(strength: StormStrength?, carport: Boolean, kind: VehicleKind? = null): String {
    val storm = if (strength == StormStrength.SUPER_TYPHOON) "Super typhoon" else "Typhoon"
    val what = kind?.let { "the ${it.noun()}" } ?: "your vehicles"
    return if (carport) {
        "$storm tomorrow: park $what at home under the carport."
    } else {
        "$storm tomorrow: no carport, so $what may be damaged."
    }
}

// CTL-1007: the license test, the breakdown morning and the landfall line.

/** The chief desk's button. */
const val LICENSE_TEST_BUTTON: String = "License test"

/** The license card's title. */
const val LICENSE_TEST_TITLE: String = "Driver's license test"

/** The result card's close button. */
const val LICENSE_CLOSE: String = "Close"

/** The intro: "₱300: 5 quick questions about the road. Pass with 4." */
fun licenseIntro(price: Long, questions: Int, passScore: Int): String =
    "${pesos(price)}: $questions quick questions about the road. Pass with $passScore."

/** The intro's button: "Take the test · ₱300". */
fun takeTestButton(price: Long): String = "Take the test · ${pesos(price)}"

/** A question screen's counter: "Question 2 of 5". */
fun questionCounter(n: Int, of: Int): String = "Question $n of $of"

/** The result card's line: "4 of 5: you passed. Drive safe!" / "2 of 5: try again tomorrow." */
fun licenseResultLine(score: Int, of: Int, passed: Boolean): String =
    if (passed) "$score of $of: you passed. Drive safe!" else "$score of $of: try again tomorrow."

/** One license question's words: the [question] and its [answers] in the engine's order. */
data class LicenseQuestionText(val question: String, val answers: List<String>)

/** The words of the license question [id] (core:sim's LicenseQuiz.QUESTIONS), or null for an unknown id. */
fun licenseQuestion(id: String): LicenseQuestionText? = when (id) {
    "helmet" -> LicenseQuestionText(
        "When must you wear a helmet on a motorcycle?",
        listOf("Only on the highway", "Every ride, however short", "Only when it rains"),
    )

    "right-side" -> LicenseQuestionText(
        "Which side of the road do you drive on?",
        listOf("The right side", "The left side", "Down the middle"),
    )

    "school-zone" -> LicenseQuestionText(
        "What do you do near the school?",
        listOf("Honk to clear the way", "Drive as usual", "Slow down and watch for children"),
    )

    "crossing" -> LicenseQuestionText(
        "A villager is waiting at the crossing. You:",
        listOf("Drive on past quickly", "Stop and let them cross", "Flash your lights"),
    )

    "jeep-stop" -> LicenseQuestionText(
        "A jeep is loading at the stop. You:",
        listOf("Wait behind it", "Pass on the right", "Park in front of it"),
    )

    "night-lights" -> LicenseQuestionText(
        "When do you turn your lights on?",
        listOf("Never, it wastes fuel", "Only on the highway", "At dusk and in the dark"),
    )

    "rain" -> LicenseQuestionText(
        "The road is wet from rain. You:",
        listOf("Drive faster to get home", "Slow down and brake early", "Brake hard at corners"),
    )

    "passengers" -> LicenseQuestionText(
        "How many passengers can a tricycle carry?",
        listOf("3", "6", "10"),
    )

    "overtaking" -> LicenseQuestionText(
        "When is it safe to overtake?",
        listOf("Before a bend", "On the bridge", "On a clear, straight road"),
    )

    "typhoon" -> LicenseQuestionText(
        "A typhoon is coming. Where do you park?",
        listOf("Under a tree", "At home, under cover", "Beside the river"),
    )

    else -> null
}

/** The morning card's first line after a breakdown: "Your motorcycle broke down. Condition was 38%." */
fun brokeDownMorningLine(kind: VehicleKind, condition: Int): String =
    "Your ${kind.noun()} broke down. Condition was $condition%."

/** The breakdown card's title. */
const val BROKE_DOWN_TITLE: String = "Broke down"

/** The breakdown card's second line. */
const val BROKE_DOWN_CHOICE: String = "Walk it home, or call a mechanic to come."

/** The breakdown card's mechanic button before the mechanic's hours: "Wait 60 min, then call · ₱370". */
fun waitForMechanicButton(minutes: Int, price: Long): String = "Wait $minutes min, then call · ${pesos(price)}"

/** The breakdown card's walk button. */
const val WALK_IT_HOME: String = "Walk it home"

/** The landfall card's line: "Tricycle −20% condition". */
fun vehicleDamageLine(kind: VehicleKind, points: Int): String = "${kind.title()} −$points% condition"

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
