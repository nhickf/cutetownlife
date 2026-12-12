package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.DramaTunables
import com.creativegrpcx.cutetownlife.core.sim.Evidence
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.Theft
import com.creativegrpcx.cutetownlife.core.sim.TownProject

// Incident and scandal words (CTL-959, D-1404): the world settings, the night's theft and cold, lost things (FIND
// requests), the skim card, scandal stories, the hearing and its outcome. English, sentence case, every line at most
// DRAMA_MAX_LINE characters after its templates are filled with the longest names and amounts.

/** The longest an incident or scandal line may be (cards, toasts and the paper's column). */
const val DRAMA_MAX_LINE = 70

// --- World settings (Settings' World tab, the creation screen's World row) ---

/** The Politics row's label. */
const val POLITICS_LABEL = "Politics"

/** The Incidents row's label. */
const val INCIDENTS_LABEL = "Incidents"

/** A Politics chip: "Clean", "Drama", "AI only". */
val Politics.title: String
    get() = when (this) {
        Politics.CLEAN -> "Clean"
        Politics.DRAMA -> "Drama"
        Politics.AI_ONLY -> "AI only"
    }

/** The line under the Politics chips for the chosen setting (D-1404's). */
val Politics.line: String
    get() = when (this) {
        Politics.CLEAN -> "No shady options. Reporters still write good news."
        Politics.DRAMA -> "Officials can skim the Fund. Every shady act leaves evidence."
        Politics.AI_ONLY -> "Only AI officials can be corrupt. You investigate."
    }

/** An Incidents chip: "Normal", "Low", "Off". */
val IncidentLevel.title: String
    get() = when (this) {
        IncidentLevel.NORMAL -> "Normal"
        IncidentLevel.LOW -> "Low"
        IncidentLevel.OFF -> "Off"
    }

/** The line under the Incidents chips for the chosen setting. */
val IncidentLevel.line: String
    get() = when (this) {
        IncidentLevel.NORMAL -> "A theft or a cold now and then. Never in your first week."
        IncidentLevel.LOW -> "Thefts and colds come half as often."
        IncidentLevel.OFF -> "No thefts and no colds."
    }

// --- Theft and sickness ---

/**
 * The morning card's theft line (CTL-956's PlayerNight.theft): "Overnight: 4 kg tomato went missing from your chest."
 * or "... from your bag.".
 */
fun theftMorningLine(theft: Theft): String {
    val where = if (theft.fromChest) "chest" else "bag"
    return "Overnight: ${units(theft.itemId, theft.units)} went missing from your $where."
}

/** What keeps thieves away, under the theft line. */
const val THEFT_PREVENTION = "A door lock or a dog keeps thieves away."

/** The morning card's cold line: "You caught a cold. −20 max stamina until Rainy 12." ([until]: the last sick day). */
fun sickMorningLine(until: Int, t: DramaTunables): String =
    "You caught a cold. −${t.sickStamina} max stamina until ${GameDate(until).dayLabel}."

/** The sick card's cure button: "See the healer · ₱300". */
fun seeHealerButton(fee: Long): String = "See the healer · ${pesos(fee)}"

/** The toast once the cold is treated. */
const val FEELING_BETTER = "Feeling better."

/** The THEFT notice: "A thief took 4 kg tomato from your house." Args: item, units. */
internal fun theftNotice(itemId: String, count: Long): String = "A thief took ${units(itemId, count)} from your house."

/** The SICK notice: "You caught a cold until Rainy 12. The healer can cure it." Args: the last sick day. */
internal fun sickNotice(until: Int): String =
    "You caught a cold until ${GameDate(until).dayLabel}. The healer can cure it."

// --- Fire (CTL-966) ---

/** The morning card's fire line (CTL-965's PlayerNight.fire), and the FIRE notice's words. */
fun fireMorningLine(): String = "A kitchen fire in the night. Nobody was hurt."

/** What keeps kitchen fires away, under the fire line. */
const val FIRE_PREVENTION = "An extinguisher from the Hardware Store stops kitchen fires."

/** The scorched kitchen's line: the Scorched card's and the Kitchen sheet's. */
const val SCORCHED_LINE = "Your kitchen is scorched: repair it at the Hardware Store."

/** What the scorch costs until the repair: "−10 max stamina until the kitchen is repaired." */
fun scorchedStaminaLine(t: DramaTunables): String = "−${t.scorchStamina} max stamina until the kitchen is repaired."

/** The Hardware Store's kitchen repair button: "Repair · ₱500". */
fun repairKitchenButton(pesos: Long): String = "Repair · ${pesos(pesos)}"

/** The toast once the kitchen is repaired. */
const val REPAIRED_TOAST = "Your kitchen is good as new."

/** The FIRE notice (CTL-965). No args. */
internal val FIRE_NOTICE: String get() = fireMorningLine()

// --- Lost things (FIND requests) ---

/** A lost thing's name, lower case, for the middle of a sentence: "camera", "keys". */
fun lostThingName(thing: String): String = thing.lowercase()

/** Where a FIND place lies, for the middle of a sentence: "by the river", "at the plaza". */
fun findPlacePhrase(place: String): String = when (place) {
    "River" -> "by the river"
    "Plaza" -> "at the plaza"
    "Playground" -> "at the playground"
    "Fishing dock" -> "at the fishing dock"
    else -> "near the ${place.lowercase()}"
}

/** A FIND request's line: "Mika lost her camera by the river." */
fun findLine(requesterId: String, thing: String, place: String): String {
    val villager = Villagers.byId(requesterId)
    val name = villager?.name ?: "A neighbour"
    val their = villager?.pronoun?.possessive ?: "their"
    return "$name lost $their ${lostThingName(thing)} ${findPlacePhrase(place)}."
}

/** A FIND card's title: "Find the camera". */
fun findTitle(thing: String): String = "Find the ${lostThingName(thing)}"

/** A FIND card's cost line: "30 min · 5 stamina". */
fun findCostLine(t: DramaTunables): String = "${durationLabel(t.findMinutes)} · ${t.findStamina} stamina"

/** The toast after a found thing: "Found it! Mika paid ₱300." */
fun findDoneToast(requesterId: String, pay: Long): String =
    "Found it! ${Villagers.byId(requesterId)?.name ?: "A neighbour"} paid ${pesos(pay)}."

/** REQUEST_EXPIRED for a FIND: "Mika found her camera herself." */
internal fun findExpired(requesterId: String, thing: String): String {
    val villager = Villagers.byId(requesterId)
    val name = villager?.name ?: "A neighbour"
    val their = villager?.pronoun?.possessive ?: "their"
    val self = when (villager?.pronoun?.objective) {
        "her" -> "herself"
        "him" -> "himself"
        else -> "after all"
    }
    return "$name found $their ${lostThingName(thing)} $self."
}

// --- The skim (the Chief's desk) ---

/** The Chief's desk row that opens the skim card while a project is building. */
const val PROJECT_FUNDS_ROW = "Project funds"

/** The skim card's first button, the default: it closes the card. */
const val KEEP_IT_CLEAN = "Keep it clean"

/** The skim card's other button: "Skim ₱1,500". */
fun skimButton(pesos: Long): String = "Skim ${pesos(pesos)}"

/**
 * The skim card's lines (D-1404): "Skim 10%?", "₱1,500 of the road repair goes to you.", "The road repair is finished
 * 2 days later.", and the evidence it leaves (no hidden traps).
 */
fun skimCardLines(project: TownProject, pesos: Long, t: DramaTunables): List<String> {
    val name = project.title.lowercase()
    return listOf(
        "Skim ${t.skimPercent}%?",
        "${pesos(pesos)} of the $name goes to you.",
        "The $name is finished ${t.skimDelayDays} days later.",
        "It leaves a gap in the ledger, a witness and a photo at the Hall.",
    )
}

/** The toast after a skim: "₱1,500 is in your pocket." */
fun skimToast(pesos: Long): String = "${pesos(pesos)} is in your pocket."

// --- Scandal leads, evidence and stories ---

/** The facts of a scandal: the official's [name], the [project] and the [pesos] skimmed. */
fun scandalFacts(name: String, project: TownProject?, pesos: Long): NewsFacts =
    NewsFacts(name = name, project = project?.fundName ?: "town project", pesos = pesos)

/**
 * The project as a scandal names its fund ("the road repair fund"): the title in lower case, affordable housing's
 * "housing" (CTL-1024), so the strong headline fits.
 */
internal val TownProject.fundName: String
    get() = if (this == TownProject.AFFORDABLE_HOUSING) "housing" else title.lowercase()

/** An evidence chip: "Ledger", "Witness", "Photo". */
val Evidence.title: String
    get() = when (this) {
        Evidence.LEDGER -> "Ledger"
        Evidence.WITNESS -> "Witness"
        Evidence.PHOTO -> "Photo"
    }

/** The Notebook's line under a scandal lead's chips: "2 of 3 for a fair story, 3 for a strong one." */
fun scandalEvidenceLine(t: DramaTunables): String =
    "${t.scandalFairPieces} of ${t.scandalStrongPieces} for a fair story, ${t.scandalStrongPieces} for a strong one."

/**
 * The toast after noting a piece on a scandal lead, [have] pieces now: "Evidence: a photo (3 of 3 for a strong story)."
 * Below the fair count it counts toward a fair story, then toward a strong one.
 */
fun scandalEvidenceToast(evidence: Evidence, have: Int, t: DramaTunables): String {
    val piece = when (evidence) {
        Evidence.LEDGER -> "the ledger"
        Evidence.WITNESS -> "a witness"
        Evidence.PHOTO -> "a photo"
    }
    val count = if (have < t.scandalFairPieces) {
        "$have of ${t.scandalFairPieces} for a fair story"
    } else {
        "$have of ${t.scandalStrongPieces} for a strong story"
    }
    return "Evidence: $piece ($count)."
}

/** The Fund board's tag on a skim's entry (no receipt). */
const val NO_RECEIPT = "No receipt"

/** Photo mode's card button when the shot proves an open scandal lead. */
const val USE_AS_EVIDENCE = "Use as evidence"

/** People: an AI official caught twice. */
const val WONT_RUN_AGAIN = "Won't run again"

/** A scandal story by Nora herself (no reporter filed it in time). */
const val NORA_BYLINE = "By Nora, editor of the Daily"

/** The morning toast on the day a scandal story runs. */
const val HEARING_TONIGHT = "Hearing tonight at the Hall."

/** True when a scandal story with [evidence] pieces is strong (the hearing claws the money back). */
fun scandalStrong(evidence: Int, t: DramaTunables): Boolean = evidence >= t.scandalStrongPieces

// --- The hearing ---

/**
 * The hearing (D-1404, CTL-937's oath scene): the senior councilor (the scene's villager) reads the outcome for the
 * [project]'s [pesos] skim. [strong]: return the pesos and the [fine], one reply "Pay back and the fine"; fair: no
 * claw-back, one reply "Accept".
 */
fun hearingScene(project: TownProject, pesos: Long, fine: Long, strong: Boolean): HeartScene {
    val name = project.title.lowercase()
    val beat = if (strong) {
        SceneBeat(
            line = "Return the ${pesos(pesos)} and a ${pesos(fine)} fine to the Fund.",
            replies = listOf("Pay back and the fine"),
            better = 0,
        )
    } else {
        SceneBeat(
            line = "The evidence is fair, not strong. No money comes back.",
            replies = listOf("Accept"),
            better = 0,
        )
    }
    val closing = if (strong) HEARING_CLOSING_STRONG else HEARING_CLOSING_FAIR
    val evidence = if (strong) HEARING_EVIDENCE_STRONG else HEARING_EVIDENCE_FAIR
    return HeartScene(
        setting = "The Village Hall · the hearing",
        opening = listOf(
            SceneLine(SceneSpeaker.VILLAGER, "The council hears the Chief on the $name fund."),
            SceneLine(SceneSpeaker.VILLAGER, evidence),
        ),
        beats = listOf(beat),
        closingBetter = closing,
        closingOther = closing,
    )
}

private const val HEARING_EVIDENCE_STRONG = "The ledger, a witness and a photo all say the same."
private const val HEARING_EVIDENCE_FAIR = "The Daily's story is on the table."
private const val HEARING_CLOSING_STRONG = "The Fund is whole again. The village will decide the rest."
private const val HEARING_CLOSING_FAIR = "Your name carries this now. The village will decide the rest."

/** The hearing's outcome toast, strong: "Returned ₱1,500 and a ₱750 fine to the Fund. Reputation −15." */
fun hearingPaidToast(pesos: Long, fine: Long, t: DramaTunables): String =
    "Returned ${pesos(pesos)} and a ${pesos(fine)} fine to the Fund. Reputation −${t.scandalReputation}."

/** The hearing's outcome toast, fair: "No money back. Reputation −15." */
fun hearingFairToast(t: DramaTunables): String = "No money back. Reputation −${t.scandalReputation}."

/** The second outcome toast: "Villagers buy less at your stall for 7 days." */
fun scandalSalesToast(t: DramaTunables): String = "Villagers buy less at your stall for ${t.scandalSalesDays} days."

/**
 * The HEARING notice (to every human). Args: the official's holder id, the project, the pesos, the fine. "Hearing:
 * Rosa repaid ₱1,500 and a ₱750 fine." or "Hearing on the road repair fund: no money came back." A player official
 * reads "the Chief" (notices carry no players' names).
 */
internal fun hearingNotice(officialId: String, project: TownProject?, pesos: Long, fine: Long): String {
    val name = project?.title?.lowercase() ?: "town project"
    val who = Villagers.byId(officialId)?.name ?: "the Chief"
    return if (fine > 0) {
        "Hearing: $who repaid ${pesos(pesos)} and a ${pesos(fine)} fine."
    } else {
        "Hearing on the $name fund: no money came back."
    }
}

/** "30 min", "1 h", "1 h 30 min". */
private fun durationLabel(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}
