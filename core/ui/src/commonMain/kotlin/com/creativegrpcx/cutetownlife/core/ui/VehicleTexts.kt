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
 * The VEHICLE_ARRIVED notice (CTL-1010): "Your jeepney arrived from the City. It waits at home." Args: the kind's name.
 */
fun vehicleArrivedNotice(kind: VehicleKind?): String =
    "Your ${kind?.noun() ?: "vehicle"} arrived from the City. It waits at home."

/**
 * The DRIVER_STOPPED notice (CTL-1012): "Your jeepney driver stopped: no money left for the wage." or, after the away
 * days ([awayFor], "7 days"), "Your jeepney driver stopped after 7 days away." Args: the kind's name, the day or
 * "7 days".
 */
fun driverStoppedNotice(kind: VehicleKind?, awayFor: String?): String {
    val who = "Your ${kind?.noun() ?: "vehicle"} driver"
    return if (awayFor != null) "$who stopped after $awayFor away." else "$who stopped: no money left for the wage."
}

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

/** The HUD chip while riding: "On the motorcycle"; CTL-1022: "On the bicycle · rain, slower" when [rainSlowed]. */
fun ridingChip(kind: VehicleKind, rainSlowed: Boolean = false): String =
    "On the ${kind.noun()}" + if (rainSlowed) " · rain, slower" else ""

/** A rain-slowed kind's note on the Vehicles tab (CTL-1022). */
const val RAIN_SLOWER: String = "Slower in the rain"

/** The first ride's toast for each kind: "On the tricycle: 8 min across the village." */
fun firstRideLine(kind: VehicleKind, minutesAcross: Int): String =
    "On the ${kind.noun()}: $minutesAcross min across the village."

/**
 * The quarry trip sheet's row for a vehicle: "Motorcycle · 15 min · ₱20 fuel", "Bicycle · 60 min · free · worn";
 * CTL-1022: "Bicycle · 38 min · free · rain" when the rain slows it ([rain]).
 */
fun tripVehicleLine(kind: VehicleKind, minutes: Int, fuelPesos: Long, worn: Boolean, rain: Boolean = false): String {
    val cost = if (fuelPesos > 0) "${pesos(fuelPesos)} fuel" else "free"
    return "${kind.title()} · $minutes min · $cost" + (if (worn) " · worn" else "") + if (rain) " · rain" else ""
}

// CTL-1009: the tricycle franchise, the terminal line, a passenger, the drive and the night's transport lines.

/** The chief desk's button. */
const val FRANCHISE_BUTTON: String = "Tricycle franchise"

/** The franchise card's title. */
const val FRANCHISE_TITLE: String = "Tricycle franchise"

/** The franchise card's first line: "₱1,500 at the Village Hall, then ₱150 a season." */
fun franchiseCostLine(price: Long, seasonPesos: Long): String =
    "${pesos(price)} at the Village Hall, then ${pesos(seasonPesos)} a season."

/** The franchise card's second line. */
const val FRANCHISE_WHAT: String = "It lets you carry passengers and join the terminal line."

/** The franchise card's buy button: "Get it · ₱1,500". */
fun franchiseBuyButton(price: Long): String = "Get it · ${pesos(price)}"

/** The franchise card's close button. */
const val FRANCHISE_NOT_NOW: String = "Not now"

/** The toast after buying the franchise. */
const val FRANCHISE_BOUGHT: String = "Franchise bought. Join the line at the jeep stop on your tricycle."

/** "1st", "2nd", "3rd", "4th", ... "11th", "12th", "13th", "21st". */
fun lineOrdinal(n: Int): String {
    val suffix = when {
        n % 100 in 11..13 -> "th"
        n % 10 == 1 -> "st"
        n % 10 == 2 -> "nd"
        n % 10 == 3 -> "rd"
        else -> "th"
    }
    return "$n$suffix"
}

/** The HUD chip while in the terminal line: "Line · 2nd". */
fun lineChip(place: Int): String = "Line · ${lineOrdinal(place)}"

/** The terminal's hint after joining. */
const val RAINY_RIDERS: String = "Rainy days bring more riders."

/**
 * The toast after joining the line: "You're 2nd in line, behind Raf. Rainy days bring more riders." ([ahead]: who is
 * just ahead; null when first: "You're 1st in line. Rainy days bring more riders.").
 */
fun joinedLineToast(place: Int, ahead: String?): String {
    val line = "You're ${lineOrdinal(place)} in line" + (ahead?.let { ", behind $it" } ?: "") + "."
    // A long name ahead leaves the hint out rather than run past the line's length.
    return "$line $RAINY_RIDERS".takeIf { it.length <= VEHICLE_MAX_LINE } ?: line
}

/** The toast after leaving the line by walking away or getting off. */
const val LEFT_LINE: String = "You left the terminal line."

/** Where a passenger rides, in a sentence: "the market", "the Hardware Store" (village `places` names). */
fun ridePlacePhrase(place: String): String = when (place) {
    "Hardware Store" -> "the Hardware Store"
    else -> "the ${place.lowercase()}"
}

/** The passenger card's title. */
const val PASSENGER_TITLE: String = "A passenger"

/** The passenger card's first line: "Celine, to the market." */
fun passengerLine(name: String, place: String): String = "$name, to ${ridePlacePhrase(place)}."

/** The passenger card's second line: "₱15 inside the village; she pays when you arrive." ([subject]: she / he). */
fun passengerFareLine(fare: Long, subject: String): String =
    "${pesos(fare)} inside the village; $subject pays when you arrive."

/** The passenger card's pass button. */
const val PASS_RIDE: String = "Pass"

/** The passenger card's take button: "Take her" / "Take him" ([objective] the villager's pronoun). */
fun takeRideButton(objective: String): String = "Take $objective"

/** The drive card's title: "To the market · 3 min". */
fun driveTitle(place: String, minutes: Int): String =
    "To ${ridePlacePhrase(place)} · $minutes min".replaceFirstChar { it.uppercase() }

/** The drive card's button. */
const val DRIVE_BUTTON: String = "Drive"

/** After a ride: "+₱15 · +6 Labor XP". */
fun rideDoneToast(fare: Long, xp: Long): String = "+${pesos(fare)} · +$xp Labor XP"

/** The toast after passing a passenger: "Celine goes to the next driver." / "... to Raf." */
fun passedToast(name: String, toRaf: Boolean): String =
    if (toRaf) "$name rides with Raf." else "$name goes to the next driver."

/** The context button's words while in line with nobody to drive yet. */
const val WAIT_RIDER: String = "Wait"

/** The wait's toast detail: "Next rider in about 12 min." */
fun nextRiderLine(minutes: Int): String = "Next rider in about $minutes min."

/** Why the line has nothing more today: riders come from 06:00 to 20:00. */
fun noRidersLine(from: String, until: String): String = "No more riders today: they come $from to $until."

/** The night summary's section title. */
const val TRANSPORT_SECTION: String = "Transport"

/** The night summary's rides line: "Tricycle rides · 9". */
fun tricycleRidesLine(rides: Int): String = "Tricycle rides · $rides"

/** The night summary's transport total. */
const val TRANSPORT_NET: String = "Transport net"
