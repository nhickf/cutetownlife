package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.vehicleOfRepair

// The Trades words (sprint 28, CTL-1019): the materials, the course at the Village Hall, the class, the workbench and
// selling furniture. Every line ≤ TRADES_MAX_LINE characters (TradesTextsTest checks them). CTL-1020: the repair
// requests' words.

/** The longest line any Trades text may be. */
const val TRADES_MAX_LINE: Int = 70

// The Hardware Store.

/** The Tools tab's row group heading for lumber and spare parts. */
const val MATERIALS_HEADING: String = "Materials"

/** A material's price line: "₱60 a piece". */
fun materialPriceLine(pesos: Long): String = "${pesos(pesos)} a piece"

/** What a material is for, under its name. */
fun materialUseLine(itemId: String): String = when (itemId) {
    "lumber" -> "Build furniture at a workbench"
    "spare_parts" -> "Repairs for villagers"
    else -> ""
}

/** A material's buy button: "Buy · ₱120". */
fun buyMaterialButton(pesos: Long): String = "Buy · ${pesos(pesos)}"

/** The toast after buying: "Bought 3 lumber for ₱180." */
fun boughtMaterialToast(amount: Long, name: String, pesos: Long): String =
    "Bought $amount ${name.lowercase()} for ${pesos(pesos)}."

/** Under a furniture row with pieces you built waiting in the box. */
const val BUILT_BY_YOU: String = "Built by you"

/** The Furniture tab's sell button: "Sell · ₱480". */
fun sellFurnitureButton(pesos: Long): String = "Sell · ${pesos(pesos)}"

/** The toast after selling a piece: "Sold a table for ₱480." */
fun soldFurnitureToast(name: String, pesos: Long): String =
    "Sold ${article(name)} ${name.lowercase()} for ${pesos(pesos)}."

// The course at the Village Hall.

/** The chief desk's button and the card's title. */
const val TRADES_COURSE_BUTTON: String = "Trades course"

/**
 * The course card's intro (two lines): "Learn a trade. ₱1,500, then three evening classes at the Hall," and
 * "18:00 to 20:00, within 14 days. Needs Labor 2."
 */
fun tradesCourseIntro(
    pesos: Long,
    classes: Int,
    startHour: Int,
    endHour: Int,
    days: Int,
    laborLevel: Int,
): List<String> = listOf(
    "Learn a trade. ${pesos(pesos)}, then ${countWord(classes).lowercase()} evening classes at the Hall,",
    "${hour(startHour)} to ${hour(endHour)}, within $days days. Needs Labor $laborLevel.",
)

/** The card's enrol button: "Enrol · ₱1,500". */
fun enrolButton(pesos: Long): String = "Enrol · ${pesos(pesos)}"

/** While enrolled: "Classes 1 of 3 · next: today 18:00" (or "tomorrow 18:00"). */
fun classesLine(done: Int, of: Int, nextToday: Boolean, startHour: Int): String =
    "Classes $done of $of · next: ${if (nextToday) "today" else "tomorrow"} ${hour(startHour)}"

/** Under the classes line: the course's last day, "Finish by Rainy 16". */
fun finishByLine(date: String): String = "Finish by $date"

/** The toast after enrolling: "Enrolled. Your first class is at 18:00." */
fun enrolledToast(startHour: Int): String = "Enrolled. Your first class is at ${hour(startHour)}."

/** The toast after a class: "Class done · +40 Trades XP". */
fun classDoneToast(xp: Long): String = "Class done · +$xp Trades XP"

/** The toast after the last class, two lines. */
const val CERTIFIED_TOAST: String =
    "You're a certified tradesperson.\nBuild furniture at a workbench and take repair requests."

/** Today in the village on a day with a class left and none attended: "Trades class at 18:00". */
fun tradesClassToday(startHour: Int): String = "Trades class at ${hour(startHour)}"

// The workbench.

/** The workbench sheet's title. */
const val WORKBENCH_TITLE: String = "Workbench"

/** The sheet's header: "Trades 2 · next piece at 3" (or just "Trades 4" once nothing more opens). */
fun workbenchHeader(level: Int, nextLevel: Int?): String =
    if (nextLevel == null) "Trades $level" else "Trades $level · next piece at $nextLevel"

/** A build row's cost line: "2 lumber · 60 min · 10 stamina", "5 lumber + 1 iron bar · 120 min · 10 stamina". */
fun buildCostLine(lumber: Long, ironBars: Long, minutes: Int, stamina: Int): String {
    val bars = if (ironBars > 0) " + $ironBars iron bar${if (ironBars == 1L) "" else "s"}" else ""
    return "$lumber lumber$bars · $minutes min · $stamina stamina"
}

/** A have / need line: "Lumber 3 / 2". */
fun haveLine(name: String, have: Long, need: Long): String = "$name $have / $need"

/** A locked row's label: "Trades 3". */
fun tradesLevelLine(level: Int): String = "Trades $level"

/** The build button: "Build · 1 h", "Build · 90 min". */
fun buildButton(minutes: Int): String = "Build · ${duration(minutes)}"

/** The toast after a build: "Built a table · +60 Trades XP. It's in your furniture box." */
fun builtToast(name: String, xp: Long): String =
    "Built ${article(name)} ${name.lowercase()} · +$xp Trades XP. It's in your furniture box."

/** The workbench's tool repair section heading. */
const val REPAIR_TOOLS_HEADING: String = "Repair tools"

/** A tool's repair line: "Condition 40% · ₱75 · 30 min". */
fun workbenchRepairLine(condition: Int, pesos: Long, minutes: Int): String =
    "Condition $condition% · ${pesos(pesos)} · ${duration(minutes)}"

/** The toast after a tool repair at the bench: "Repaired the hoe · +20 Trades XP". */
fun benchRepairedToast(tool: String, xp: Long): String = "Repaired the ${tool.lowercase()} · +$xp Trades XP"

/** No worn tool to repair. */
const val NO_TOOLS_TO_REPAIR: String = "Your tools are in good shape."

// The refusals' words (the screen's buttons and toasts).

const val NOT_CERTIFIED: String = "Not certified"
const val NOT_CERTIFIED_LINE: String = "Take the Trades course at the Village Hall first."
const val NO_WORKBENCH_LINE: String = "Place a workbench in your house first."
const val NOT_ENROLLED_LINE: String = "Enrol on the Trades course at the Village Hall first."
const val ALREADY_ENROLLED_LINE: String = "You're on the course already."
const val ALREADY_CERTIFIED_LINE: String = "You're certified already."
const val CLASS_TODAY_LINE: String = "One class a day. The next is tomorrow at 18:00."

/** No class now: "The class starts at 18:00." / "The next class is tomorrow at 18:00." */
fun noClassLine(startHour: Int, tomorrow: Boolean): String =
    if (tomorrow) "The next class is tomorrow at ${hour(startHour)}." else "The class starts at ${hour(startHour)}."

/** A piece that can't be sold: "Teddy doesn't buy the bed." */
fun cantSellLine(name: String): String =
    "Teddy doesn't buy ${if (name.endsWith("s")) "" else "the "}${name.lowercase()}."

// Skills (the Skills panel's Trades lines).

/** The course's unlock line: "The Trades course at the Village Hall (Labor 2)". */
fun courseUnlock(laborLevel: Int): String = "The Trades course at the Village Hall (Labor $laborLevel)"

/** A build unlock: "Build a chair and a pet bed". */
fun buildUnlock(names: List<String>): String {
    val parts = names.map { "${article(it)} ${it.lowercase()}" }
    val list = if (parts.size <=
        1
    ) {
        parts.joinToString()
    } else {
        parts.dropLast(1).joinToString(", ") + " and " + parts.last()
    }
    return "Build $list"
}

/** A repair unlock: "Repairs: radio, electric fan and door hinge". */
fun repairUnlock(names: List<String>): String {
    val lower = names.map { it.lowercase() }
    val list = if (lower.size <=
        1
    ) {
        lower.joinToString()
    } else {
        lower.dropLast(1).joinToString(", ") + " and " + lower.last()
    }
    return "Repairs: $list"
}

/** A repair thing's name: "Water pump". */
fun repairThingName(id: String): String = vehicleOfRepair(id)?.title() ?: repairThingNameOf(id)

private fun repairThingNameOf(id: String): String = when (id) {
    "radio" -> "Radio"
    "electric_fan" -> "Electric fan"
    "door_hinge" -> "Door hinge"
    "water_pump" -> "Water pump"
    "roof_gutter" -> "Roof gutter"
    "wiring" -> "Wiring"
    else -> id.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

// Repair requests (CTL-1020): the board's cards, the context button at the place and the toast.

/** What a repair card says you do to a thing: "Fix", or "Mend" for the roof gutter. */
fun repairVerb(id: String): String = when (id) {
    "roof_gutter" -> "Mend"
    else -> "Fix"
}

/** A repair card's title: "Fix Rosa's water pump" (Grandma Pilar: "Fix Pilar's radio"). */
fun repairTitle(requesterId: String, thingId: String): String {
    // CTL-1021: a player's vehicle ("vehicle:TRICYCLE"); the owner's name is a player's, so the card passes it itself.
    vehicleOfRepair(thingId)?.let { return playerRepairTitle("a player", it) }
    val name = Villagers.byId(requesterId)?.name?.substringAfterLast(' ') ?: "a neighbour"
    return "${repairVerb(thingId)} $name's ${repairThingName(thingId).lowercase()}"
}

/** A repair's cost: "1 h · 10 stamina · 1 spare part · Trades 2". */
fun repairCostLine(minutes: Int, stamina: Int, level: Int): String =
    "${duration(minutes)} · $stamina stamina · 1 spare part · ${tradesLevelLine(level)}"

/** A repair card's line: "At the plaza · 1 h · 10 stamina · 1 spare part · Trades 2". */
fun repairLine(place: String, costLine: String): String = "At the ${place.lowercase()} · $costLine"

/** A repair card's note while the player isn't certified (taking it is still free, D-903). */
const val NEEDS_TRADES_COURSE: String = "Needs the Trades course"

/** The card's Trades tag beside the requester's name. */
const val TRADES_TAG: String = "Trades"

/** The context button's detail when the repair needs a higher level: "This repair needs Trades 2." */
fun repairLevelLine(level: Int): String = "This repair needs ${tradesLevelLine(level)}."

/** The context button's label without a spare part (short to fit the circle; the detail says the rest). */
const val NEEDS_SPARE_PART: String = "No part"

/** Its detail. */
const val NEEDS_SPARE_PART_LINE: String = "A repair takes 1 spare part. The Hardware Store sells them."

/** The toast after a repair: "Request done: Rosa paid ₱520 · +30 Trades XP". */
fun repairDoneToast(requesterId: String, pay: Long, xp: Long): String =
    "Request done: ${Villagers.byId(requesterId)?.name ?: "A neighbour"} paid ${pesos(pay)} · +$xp Trades XP"

// A player's vehicle repaired by another player (CTL-1021). Every line is at most 70 characters.

/** A card's title: "Fix Mara's tricycle". [owner] is the player's name (a name is 1 to 16 characters). */
fun playerRepairTitle(owner: String, kind: VehicleKind): String = "Fix $owner's ${kind.noun()}"

/** The breakdown card's third button: "Ask a player · ₱250". */
fun askPlayerButton(pay: Long): String = "Ask a player · ${pesos(pay)}"

/** The same button once asked (Disabled). */
const val ASKED_PLAYER_BUTTON: String = "Asked · a player will come"

/** The toast after asking. */
const val MECHANIC_ASKED_TOAST: String = "Asked the players: a mechanic will come to the jeep stop."

/** The mechanic's toast: "Fixed Mara's tricycle: +₱250." */
fun playerRepairDoneToast(owner: String, kind: VehicleKind, pay: Long): String =
    "Fixed $owner's ${kind.noun()}: +${pesos(pay)}."

/** The card's place line. */
const val JEEP_STOP_NAME: String = "jeep stop"

/** The VEHICLE_FIXED notice: "Kai fixed your tricycle at the jeep stop for ₱250." ([mechanic] null: "A player"). */
fun vehicleFixedNotice(kind: VehicleKind?, mechanic: String?, pay: Long): String =
    "${mechanic ?: "A player"} fixed your ${kind?.noun() ?: "vehicle"} at the $JEEP_STOP_NAME for ${pesos(pay)}."

/**
 * The REQUEST_EXPIRED notice for a player's vehicle repair. It goes to the request's taker (the mechanic), never the
 * owner: "The tricycle repair at the jeep stop ran out of days."
 */
fun mechanicAskExpired(kind: VehicleKind?): String =
    "The ${kind?.noun() ?: "vehicle"} repair at the $JEEP_STOP_NAME ran out of days."

private fun article(name: String): String = if (name.first().lowercaseChar() in "aeiou") "an" else "a"

private fun hour(h: Int): String = "${h.toString().padStart(2, '0')}:00"

private fun duration(minutes: Int): String = when {
    minutes % 60 == 0 -> "${minutes / 60} h"
    minutes > 60 && minutes % 30 == 0 -> "${minutes / 60}.5 h"
    else -> "$minutes min"
}
