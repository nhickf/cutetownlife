package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.VehicleKind

// The Town vehicles', the professional test's, the jeepney route's and the hired driver's words (CTL-1015, D-1502,
// D-1503). Every line ≤ VEHICLE_MAX_LINE characters (TransportTextsTest checks them).

// ---- The Hardware Store's Town rows ----

/** A Town vehicle's button below Town (greyed). */
const val TOWN_ONLY: String = "Town"

/** A Town vehicle's note below Town. */
const val TOWN_ONLY_NOTE: String = "Sold once the village is a Town"

/** A Town vehicle's button from Town: "Order · ₱60,000". */
fun orderVehicleButton(price: Long): String = "Order · ${pesos(price)}"

/** A Town vehicle's note from Town, before ordering. */
const val FROM_THE_CITY: String = "From the City motor shop · here tomorrow"

/** A Town vehicle's button while its order waits. */
const val ORDERED: String = "Ordered · arrives tomorrow"

/** Under the jeepney's row without the professional license (the order still goes through). */
const val PRO_LICENSE_NEEDED: String = "Professional license needed"

/** The toast after an order: "Ordered: your jeepney arrives tomorrow morning." */
fun orderedToast(kind: VehicleKind): String = "Ordered: your ${kind.noun()} arrives tomorrow morning."

/** The morning card's first line the morning it comes: "Your jeepney arrived from the City." */
fun vehicleArrivedLine(kind: VehicleKind): String = "Your ${kind.noun()} arrived from the City."

// ---- The professional test ----

/** The chief desk's button once the driver's license is held (from Town). */
const val PRO_TEST_BUTTON: String = "Professional test"

/** The bag's license line with the professional license: "Professional license · since Rainy 4". */
fun proLicenseLine(since: String): String = "Professional license · since $since"

/** The professional card's title. */
const val PRO_TEST_TITLE: String = "Professional license test"

/** The intro: "₱800: 8 questions. Pass with 7. It lets you drive a jeepney." */
fun proLicenseIntro(price: Long, questions: Int, passScore: Int): String =
    "${pesos(price)}: $questions questions. Pass with $passScore. It lets you drive a jeepney."

/** The result card's line: "7 of 8: you passed. The jeepney is yours to drive." / "5 of 8: try again tomorrow." */
fun proLicenseResultLine(score: Int, of: Int, passed: Boolean): String =
    if (passed) "$score of $of: you passed. The jeepney is yours to drive." else "$score of $of: try again tomorrow."

/** The words of the professional question [id] (core:sim's LicenseQuiz.PRO_QUESTIONS, `pro-1..pro-12`), or null. */
fun proLicenseQuestion(id: String): LicenseQuestionText? = when (id) {
    "pro-1" -> LicenseQuestionText(
        "How many riders may a jeepney carry?",
        listOf("16, one a seat", "As many as fit inside", "20, some standing"),
    )

    "pro-2" -> LicenseQuestionText(
        "Where do riders get on and off?",
        listOf("Anywhere they wave", "In the middle of the road", "At the stops along the route"),
    )

    "pro-3" -> LicenseQuestionText(
        "A rider pays ₱50 for a ₱30 fare. You:",
        listOf("Keep the change", "Give back ₱20", "Ask for more"),
    )

    "pro-4" -> LicenseQuestionText(
        "Before the first trip of the day you:",
        listOf("Check the brakes, tyres and lights", "Wash the seats", "Honk to wake the village"),
    )

    "pro-5" -> LicenseQuestionText(
        "The jeepney is full at a stop. You:",
        listOf("Squeeze one more in", "Say the next trip comes soon", "Let them hang on the back"),
    )

    "pro-6" -> LicenseQuestionText(
        "When may you leave the route?",
        listOf("To pass a slow cart", "When riders ask nicely", "Only when the road is closed"),
    )

    "pro-7" -> LicenseQuestionText(
        "An elder is getting off. You:",
        listOf("Roll on slowly", "Honk to hurry them", "Wait until they are safely down"),
    )

    "pro-8" -> LicenseQuestionText(
        "A typhoon lands today. The jeepney:",
        listOf("Stays home: no trips", "Runs the first trip only", "Runs every trip, faster"),
    )

    "pro-9" -> LicenseQuestionText(
        "How long may you drive without a rest?",
        listOf("All day if you feel fine", "Rest after a few trips", "Stop only for fuel"),
    )

    "pro-10" -> LicenseQuestionText(
        "The brakes feel soft on the road. You:",
        listOf("Stop safely and get them fixed", "Drive on to the City", "Pump them and keep going"),
    )

    "pro-11" -> LicenseQuestionText(
        "Riders are quarrelling in the back. You:",
        listOf("Drive faster to get there", "Turn the radio up", "Pull over and calm them"),
    )

    "pro-12" -> LicenseQuestionText(
        "What must the jeepney show on its front?",
        listOf("Your name", "Its route: Village–City", "The fare to the City"),
    )

    else -> null
}

// ---- The route franchise ----

/** The chief desk's button (from Town, with a jeepney, until held). */
const val ROUTE_FRANCHISE_BUTTON: String = "Route franchise"

/** The route franchise card's title. */
const val ROUTE_FRANCHISE_TITLE: String = "Route franchise"

/** The card's first line: "₱5,000 at the Hall, then ₱500 a season." */
fun routeFranchiseCostLine(price: Long, seasonPesos: Long): String =
    "${pesos(price)} at the Hall, then ${pesos(seasonPesos)} a season."

/** The card's second line: "Drive Village–City: trips at 6, 9, 12, 15 and 18." */
fun routeFranchiseTripsLine(hours: List<Int>): String {
    val sorted = hours.sorted().map { it.toString() }
    val list = when (sorted.size) {
        0 -> ""
        1 -> sorted.single()
        else -> sorted.dropLast(1).joinToString(", ") + " and " + sorted.last()
    }
    return "Drive Village–City: trips at $list."
}

/** The toast after buying the route franchise. */
const val ROUTE_FRANCHISE_BOUGHT: String = "Route franchise bought. Drive from the jeep stop on your jeepney."

// ---- The jeepney's trips ----

/** The jeep stop's button inside a trip's boarding minutes: "Drive 9:00 trip". */
fun driveTripLabel(time: String): String = "Drive $time trip"

/** The jeep stop's Disabled button before the next trip: "Next trip 12:00". */
fun nextTripLabel(time: String): String = "Next trip $time"

/** The jeep stop's Disabled button when another jeepney took the trip. */
const val TRIP_TAKEN: String = "Trip taken"

/** The jeep stop's Disabled button on a typhoon day. */
const val STORM_DAY: String = "Storm"

/** The jeep stop's Disabled button after the day's last trip. */
const val NO_MORE_TRIPS: String = "No trips"

/** The trip card's title: "Village → City → Village · 2 h · 14 riders out". */
fun jeepneyTripTitle(minutes: Int, ridersOut: Int): String {
    val time = if (minutes % 60 == 0) "${minutes / 60} h" else "$minutes min"
    return "Village → City → Village · $time · $ridersOut riders out"
}

// ---- Hired drivers ----

/** A tricycle's or jeepney's card: "Hire a driver · ₱250 a day". */
fun hireDriverButton(wage: Long): String = "Hire a driver · ${pesos(wage)} a day"

/** The card's line while a driver is hired for it. */
const val DRIVER_HIRED: String = "Driver hired"

/** The button that lets the driver go. */
const val LET_DRIVER_GO: String = "Let go"

/** The card's Ride button while the driver has the vehicle out. */
const val WITH_DRIVER: String = "With driver"

/** The toast after hiring: "A driver takes the jeepney out from tomorrow." */
fun driverHiredToast(kind: VehicleKind): String = "A driver takes the ${kind.noun()} out from tomorrow."

/** The toast after letting the driver go: "Your driver went home. The jeepney is yours again." */
fun driverGoneToast(kind: VehicleKind): String = "Your driver went home. The ${kind.noun()} is yours again."

// ---- The night's transport lines ----

/** The night summary's jeepney line: "Jeepney trips · 3". */
fun jeepneyTripsLine(trips: Int): String = "Jeepney trips · $trips"

/**
 * The night summary's driver line: "Driver: 8 rides · ₱120 − ₱250 wage" (a tricycle) or "Driver: 3 trips · ₱1,920 −
 * ₱250 wage" (a jeepney).
 */
fun driverNightLine(kind: VehicleKind, rides: Int, trips: Int, fares: Long, wage: Long): String {
    val work = when (kind) {
        VehicleKind.JEEPNEY -> "$trips ${if (trips == 1) "trip" else "trips"}"
        else -> "$rides ${if (rides == 1) "ride" else "rides"}"
    }
    return "Driver: $work · ${pesos(fares)} − ${pesos(wage)} wage"
}
