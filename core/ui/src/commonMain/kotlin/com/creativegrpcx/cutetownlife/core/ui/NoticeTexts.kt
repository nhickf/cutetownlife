package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.FixSpots
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.LOST_THINGS
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Rate
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.repairThing
import com.creativegrpcx.cutetownlife.core.sim.vehicleOfRepair

/** A thread's name in the Messages app (CTL-858): "Village Hall", "Cooperative". */
val NoticeFrom.title: String
    get() = when (this) {
        NoticeFrom.VILLAGE_HALL -> "Village Hall"
        NoticeFrom.COOPERATIVE -> "Cooperative"
        NoticeFrom.DAILY -> "Village Daily"
        NoticeFrom.FAMILY -> "Family"
    }

/** The line under an opened thread's title: "Notices from the Village Hall". */
val NoticeFrom.subtitle: String
    get() = "Notices from the $title"

/** The thread's avatar letter: "V", "C", "D" (the Village Daily), "F" (the family, CTL-971). */
val NoticeFrom.initial: String get() = if (this == NoticeFrom.DAILY) "D" else title.take(1)

/** What the notice says, in English, from its kind and [Notice.args] (CTL-858; the args are in core:sim's NoticeKind). */
fun Notice.text(): String = when (kind) {
    NoticeKind.STORM_WARNING -> stormWarning(args)

    NoticeKind.FESTIVAL_TOMORROW -> festivalTomorrow(args)

    NoticeKind.LAND_TAX_DUE -> landTaxDue(args)

    NoticeKind.CONTRACT_DELIVERED -> contractDelivered(args)

    NoticeKind.CONTRACT_SHORT -> contractShort(args)

    NoticeKind.ORDER_ENDED -> orderEnded(args)

    NoticeKind.LOAN_MISSED -> loanMissed(args)

    NoticeKind.INSURANCE_PAID -> insurancePaid(args)

    NoticeKind.BIRTHDAY_TOMORROW -> birthdayTomorrow(args)

    NoticeKind.REQUEST_EXPIRED -> requestExpired(args)

    NoticeKind.CONTEST_RESULTS -> contestResults(args)

    NoticeKind.WEDDING_TOMORROW -> weddingTomorrow(args)

    NoticeKind.WEDDING_MOVED -> weddingMoved(args)

    NoticeKind.PET_AT_PILAR -> petAtPilar(args)

    NoticeKind.NEEDS_BED -> needsBedNotice(args.arg(1))

    NoticeKind.PROJECT_STARTED -> "The Village Chief started a new project: the ${projectName(args)}."

    NoticeKind.PROJECT_FUNDED ->
        "The ${projectName(args)} is funded. The builders finish on ${GameDate(args.number(1).toInt()).dayLabel}."

    NoticeKind.PROJECT_FINISHED -> "The ${projectName(args)} is finished.".replaceFirstChar { it.uppercase() }

    NoticeKind.ELECTION_RESULTS -> electionResults(args)

    NoticeKind.COUNCIL_RESULT -> councilResult(args)

    NoticeKind.STORY_RUNS -> storyRuns(args)

    NoticeKind.RECALL_OPEN -> recallOpen(args)

    NoticeKind.RECALL_RESULT -> recallResult(args)

    NoticeKind.PLAQUE_EARNED -> plaqueEarned(args)

    NoticeKind.RANK_UP -> rankUp(args)

    NoticeKind.TOWN_LEVEL -> townLevel(args)

    // CTL-1024: a growing pain started or ended (args: key, "started" | "ended").
    NoticeKind.GROWING_PAIN -> growingPain(args)

    NoticeKind.PHOTO_CONTEST_RESULTS -> photoContestResults(args)

    NoticeKind.FAIR_RESULTS -> fairResults(args)

    // CTL-1030: a building closed for want of upkeep (args: project, owed) or reopened (args: project).
    // CTL-1031: the toast's and the Daily's words.
    NoticeKind.BUILDING_CLOSED -> upkeepProject(args)?.let { buildingClosedLine(it, args.number(1)) }
        ?: "The ${projectName(args)} is closed until the Fund pays ${pesos(args.number(1))}. Its jobs pause."

    NoticeKind.BUILDING_REOPENED -> upkeepProject(args)?.let { buildingReopenedLine(it) }
        ?: "The ${projectName(args)} is open again."

    NoticeKind.READER_PHOTO_PICKED -> readerPhotoPicked(args)

    // CTL-959's words (DramaTexts.kt).
    NoticeKind.THEFT -> theftNotice(args.arg(0), args.number(1))

    NoticeKind.SICK -> sickNotice(args.number(0).toInt())

    NoticeKind.FIRE -> FIRE_NOTICE

    NoticeKind.HEARING -> hearingNotice(
        args.arg(0),
        TownProject.entries.firstOrNull { it.name == args.arg(1) },
        args.number(2),
        args.number(3),
    )

    // CTL-971: the moved-out children. CTL-972: the screen words them by pronoun (movedOutNotice, familyLetterNotice)
    // when it knows the child; these are the fallback.
    NoticeKind.MOVED_OUT -> "${args.arg(1)} moved out to a home in the village."

    NoticeKind.FAMILY_LETTER -> "A letter from ${args.arg(1)} with ${pesos(args.number(2))}."

    // CTL-980: the helpers stopped, out of money (args: the day) or after 7 days away (args: "7 days").
    NoticeKind.HELPERS_STOPPED -> if (args.arg(0).endsWith("days")) {
        "Your helpers stopped after ${args.arg(0)} away. Your things wait for you."
    } else {
        "Your helpers stopped: no money left to pay them."
    }

    // CTL-1012: the hired driver stopped, out of money (args: kind, the day) or after 7 days away (kind, "7 days").
    NoticeKind.DRIVER_STOPPED -> driverStoppedNotice(
        VehicleKind.entries.firstOrNull { it.name == args.arg(0) },
        awayFor = args.arg(1).takeIf { it.endsWith("days") },
    )

    // CTL-1005: a breakdown in the night, and a typhoon's eve for vehicle owners (VehicleTexts.kt).
    NoticeKind.VEHICLE_BROKE ->
        vehicleBrokeNotice(VehicleKind.entries.firstOrNull { it.name == args.arg(0) }, args.number(1).toInt())

    // CTL-1010: a Town vehicle ordered from the City arrived in the night.
    NoticeKind.VEHICLE_ARRIVED -> vehicleArrivedNotice(VehicleKind.entries.firstOrNull { it.name == args.arg(0) })

    NoticeKind.VEHICLE_STORM ->
        vehicleStormNotice(StormStrength.entries.firstOrNull { it.name == args.arg(0) }, args.arg(1) == "true")

    // CTL-1021: a player mechanic fixed your vehicle (args: kind, the mechanic's player id, pesos); no names here.
    NoticeKind.VEHICLE_FIXED ->
        vehicleFixedNotice(VehicleKind.entries.firstOrNull { it.name == args.arg(0) }, null, args.number(2))

    // CTL-1017: an unfinished Trades course ran out of days.
    NoticeKind.COURSE_LAPSED -> COURSE_LAPSED_NOTICE
}

/** The COURSE_LAPSED notice (CTL-1017); CTL-1019's TradesTexts may reword it. */
const val COURSE_LAPSED_NOTICE: String = "Your Trades course lapsed. Enrol again at the Village Hall."

/**
 * "Players asked to recall the Chief. Vote by Rainy 20." (CTL-947; CTL-948 words the card). Args: the Chief's player id,
 * the closing day.
 */
private fun recallOpen(args: List<String>): String =
    "Players asked to recall the Chief. Vote by ${GameDate(args.number(1).toInt()).dayLabel}."

/**
 * "The Chief was recalled (3–1). Chief now: Ben." or "The Chief stays (1–2)." (CTL-947). Args: "passed" or "kept", the
 * Chief's id, recall votes, keep votes, the new Chief's holder id.
 */
private fun recallResult(args: List<String>): String {
    val count = "(${args.arg(2)}–${args.arg(3)})"
    if (args.arg(0) != "passed") return "The Chief stays $count."
    val next = Villagers.byId(args.arg(4))?.name ?: "a neighbour"
    return "The Chief was recalled $count. Chief now: $next."
}

/**
 * "Your story on the road repair ran on page one: ₱630." or "Your story on Lita's tip ran inside: ₱250." (CTL-941,
 * the words CTL-942's, NewsTexts.kt). Args: the lead kind, the subject, "ONE" or "INSIDE", the pesos.
 */
private fun storyRuns(args: List<String>): String {
    val kind = LeadKind.entries.firstOrNull { it.name == args.arg(0) }
    val topic = kind?.let { storyTopic(it, args.arg(1)) } ?: "the news"
    val page = if (args.arg(2) == "ONE") "on page one" else "inside"
    return "Your story on $topic ran $page: ${pesos(args.number(3))}."
}

/**
 * "The council approved stall rent 110% (2–1)." or "The council turned down the waiting shed (1–2)." (CTL-938). Args:
 * "rate" or "project", the rate's or project's name, the percent, yes, no, abstained, "passed" or "rejected".
 */
private fun councilResult(args: List<String>): String {
    val what = when (args.arg(0)) {
        "rate" -> {
            val rate = Rate.entries.firstOrNull {
                it.name == args.arg(1)
            }?.let { it.name.lowercase().replace('_', ' ') }
            "${rate ?: "a rate"} ${args.arg(2)}%"
        }

        "fiesta" -> "a ${pesos(args.number(1))} fiesta budget"

        "treasurer" -> "${Villagers.byId(args.arg(1))?.name ?: "a neighbour"} as Treasurer"

        // CTL-1025: the franchise cap ("on" | "off").
        "franchiseCap" -> if (args.arg(1) == "on") "a franchise cap" else "lifting the franchise cap"

        // CTL-1026: the quarry quota ("on" | "off").
        "quarryQuota" -> if (args.arg(1) == "on") "a quarry quota" else "lifting the quarry quota"

        else -> "the ${projectName(args.drop(1))}"
    }
    return councilResultLine(what, args.arg(6) == "passed", args.number(3).toInt(), args.number(4).toInt())
}

/**
 * "You won a council seat. Chief: Rosa (58%).", "You were elected Chief (55%)." or "The votes are counted. Chief: Rosa
 * (58%)." (CTL-936; CTL-937 shows the results card). Another player as Chief reads "a neighbour": the notice carries no
 * players' names.
 */
private fun electionResults(args: List<String>): String {
    val share = "${args.arg(1)}%"
    if (args.arg(2) == "CHIEF") return "You were elected Chief ($share)."
    val chief = Villagers.byId(args.arg(0))?.name ?: "a neighbour"
    val head = if (args.arg(2) == "COUNCILOR") "You won a council seat." else "The votes are counted."
    return "$head Chief: $chief ($share)."
}

/** A town project's name (CTL-932): "Road repair", "Fishing pier". */
val TownProject.title: String
    get() = when (this) {
        TownProject.QUARRY_ROAD -> "Road repair"
        TownProject.WAITING_SHED -> "Waiting shed"
        TownProject.FISHING_PIER -> "Fishing pier"
        TownProject.BASKETBALL_COURT -> "Basketball court"
        TownProject.COVERED_MARKET -> "Covered market"
        TownProject.HEALTH_CENTER -> "Health center"
        TownProject.PUBLIC_SCHOOL -> "Public school"
        TownProject.CENTRAL_PARK -> "Central park"
        TownProject.OWN_FESTIVAL -> "Our own festival"
        TownProject.FOUNDERS_STATUE -> "Founder's statue"
        TownProject.SPORTS_COURT -> "Sports fest court"
        TownProject.BEACH_RESORT -> "Beach resort"
        TownProject.NEW_TERMINAL -> "New terminal"
        TownProject.WASTE_FACILITY -> "Waste facility"
        TownProject.AFFORDABLE_HOUSING -> "Affordable housing"
    }

/** The project named by a notice's first arg, lower case for the middle of a sentence ("road repair"). */
private fun upkeepProject(args: List<String>): TownProject? = TownProject.entries.firstOrNull { it.name == args.arg(0) }

private fun projectName(args: List<String>): String =
    TownProject.entries.firstOrNull { it.name == args.arg(0) }?.title?.lowercase() ?: "town project"

/** "Mochi is staying with Grandma Pilar. Bring a pet treat to take Mochi home." (CTL-907; the words CTL-908's). */
private fun petAtPilar(args: List<String>): String {
    val name = args.arg(0)
    return "$name is staying with Grandma Pilar. Bring a pet treat to take $name home."
}

private fun List<String>.arg(index: Int): String = getOrElse(index) { "" }

private fun List<String>.number(index: Int): Long = getOrNull(index)?.toLongOrNull() ?: 0L

internal fun units(itemId: String, count: Long): String {
    val unit = if (Catalog.item(itemId).unit == ItemUnit.KG) " kg" else ""
    return "$count$unit ${itemName(itemId).lowercase()}"
}

private fun stormWarning(args: List<String>): String {
    val level = when (StormStrength.entries.firstOrNull { it.name == args.arg(0) }) {
        StormStrength.TYPHOON -> 2
        StormStrength.SUPER_TYPHOON -> 3
        else -> 1
    }
    val lands = GameDate(args.number(1).toInt()).dayLabel
    val loss = args.number(2)
    // CTL-1036: at most 70 characters; with a loss the loss is the advice (was 104 with both).
    val then = if (loss > 0) "Crops could lose $loss%." else "Harvest before then."
    return "Storm warning · level $level. Lands on $lands. $then"
}

/**
 * "Planting Festival is tomorrow: Rice-planting race at the plaza, 12:00." (CTL-868; CTL-1036: at most 70 characters);
 * unknown names: the plain line.
 */
private fun festivalTomorrow(args: List<String>): String {
    val name = args.arg(0)
    val festival = festivalNamed(name) ?: return "$name is tomorrow."
    return "$name is tomorrow: ${festival.contest.name} at ${festivalVenue(festival)}, 12:00."
}

/** "Your wedding with Ivy is tomorrow at 10:00, at the plaza." (CTL-902, words CTL-903). */
private fun weddingTomorrow(args: List<String>): String {
    val name = Villagers.byId(args.arg(0))?.name ?: args.arg(0)
    val place = if (args.arg(1) == "VILLAGE_HALL") "the Village Hall" else "the plaza"
    return "Your wedding with $name is tomorrow at 10:00, at $place."
}

/** "Your wedding with Ivy was missed. It moved to Dry 9, 10:00." (CTL-902, words CTL-903). */
private fun weddingMoved(args: List<String>): String {
    val name = Villagers.byId(args.arg(0))?.name ?: args.arg(0)
    val day = GameDate(args.number(1).toInt()).dayLabel
    return "Your wedding with $name was missed. It moved to $day, 10:00."
}

private fun birthdayTomorrow(args: List<String>): String {
    val name = Villagers.byId(args.arg(0))?.name ?: args.arg(0)
    return "$name's birthday is tomorrow."
}

/** "Mel found her tomatoes elsewhere." (CTL-865; CTL-866 puts it on screen). */
private fun requestExpired(args: List<String>): String {
    val id = args.arg(0)
    // CTL-1021: a player's vehicle repair the taker didn't finish (the second arg is "vehicle:<KIND>").
    vehicleOfRepair(args.arg(1))?.let { return mechanicAskExpired(it) }
    val name = Villagers.byId(id)?.name ?: id
    // A fix request (CTL-891): no item, the fix spot third. "Rudy found someone else to fix the market roof."
    FixSpots.byId(args.arg(2))?.let { return "$name found someone else to fix ${it.name}." }
    // A FIND (CTL-957): the lost thing second, the place third. "Mika found her camera herself."
    if (args.arg(1) in LOST_THINGS) return findExpired(id, args.arg(1))
    val their = villagerLines(id)?.possessive?.lowercase() ?: "their"
    // A repair (CTL-1018): the thing second, the place third. "Mel found someone else to fix her radio."
    if (repairThing(args.arg(1)) != null) {
        return "$name found someone else to fix $their ${args.arg(1).replace('_', ' ')}."
    }
    // A haul (CTL-1014): the good second, from and to third and fourth. "Rosa found someone else to haul her rice."
    if (args.size >= 4) return "$name found someone else to haul $their ${itemName(args.arg(1)).lowercase()}."
    return "$name found $their ${itemName(args.arg(1)).lowercase()} elsewhere."
}

/** "Best fruit: Juan won with 86. You placed 2nd with 72 and won ₱400." (CTL-867; CTL-868 puts it on screen). */
private fun contestResults(args: List<String>): String {
    val head = "${args.arg(0)}: ${args.arg(1)} won with ${args.number(2)}."
    val place = args.number(3)
    if (place <= 0) return head
    val prize = args.number(5)
    val won = if (prize > 0) " and won ${pesos(prize)}" else ""
    return "$head You placed ${ordinal(place)} with ${args.number(4)}$won."
}

private fun ordinal(n: Long): String = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1L -> "st"
    n % 10 == 2L -> "nd"
    n % 10 == 3L -> "rd"
    else -> "th"
}

private fun landTaxDue(args: List<String>) =
    "Land tax of ${pesos(args.number(0))} is due tomorrow night, the season's last."

private fun contractDelivered(args: List<String>): String {
    val verb = if (args.arg(3) == "buyer") "received" else "delivered"
    return "Contract: $verb ${units(args.arg(0), args.number(1))} · ${pesos(args.number(2))}"
}

private fun contractShort(args: List<String>): String {
    val whose = if (args.arg(4) == "buyer") "penalty to you" else "penalty"
    return "Contract: short ${units(args.arg(0), args.number(2))} · $whose ${pesos(args.number(3))}"
}

/** CTL-1036: at most 70 characters (the unfilled buy order's line was 73 with pork). */
private fun orderEnded(args: List<String>): String {
    val sell = args.arg(0) == "SELL"
    val good = itemName(args.arg(1)).lowercase()
    val left = args.number(2)
    val back = args.number(3)
    return if (sell) {
        if (left > 0) {
            "Your sell order ended: ${units(args.arg(1), left)} back in your bag."
        } else {
            "Your sell order for $good ended. All of it sold."
        }
    } else {
        if (left > 0) {
            "Your buy order ended: ${units(args.arg(1), left)} unfilled, ${pesos(back)} back."
        } else {
            "Your buy order for $good ended. All of it filled."
        }
    }
}

private fun loanMissed(args: List<String>) =
    "Missed loan payment: ${pesos(args.number(0))} due, ${pesos(args.number(1))} unpaid became debt. " +
        "Credit score ${args.arg(2)} / 10."

private fun insurancePaid(args: List<String>) = "Insurance paid ${pesos(args.number(0))} for the storm."
