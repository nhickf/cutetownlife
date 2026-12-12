package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.FairCategory
import com.creativegrpcx.cutetownlife.core.sim.FairVillage
import com.creativegrpcx.cutetownlife.core.sim.GrowingPain
import com.creativegrpcx.cutetownlife.core.sim.GrowthPace
import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.sim.Route
import com.creativegrpcx.cutetownlife.core.sim.RouteMode
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject

// The growing town's words (sprint 25, from CTL-994: ranks by net worth). Every line ≤ TOWN_MAX_LINE characters
// (TownTextsTest scans them all).

/** The longest line any town text may be. */
const val TOWN_MAX_LINE: Int = 70

/** The rank's name, as People shows it: "Known at the Market". */
fun Rank.title(): String = when (this) {
    Rank.NEWCOMER -> "Newcomer"
    Rank.KNOWN_AT_MARKET -> "Known at the Market"
    Rank.ENTREPRENEUR -> "Entrepreneur"
    Rank.VILLAGE_TYCOON -> "Village Tycoon"
}

/**
 * The morning card's and the RANK_UP notice's line for a rank reached at [pesos] net worth: "You're Known at the
 * Market now: net worth ₱50,000."; Village Tycoon's names its plaque: "Net worth ₱1,000,000. A plaque goes up in the
 * Hall of Fame."
 */
fun rankUpLine(rank: Rank, pesos: Long): String = when (rank) {
    Rank.VILLAGE_TYCOON -> "Net worth ${pesos(pesos)}. A plaque goes up in the Hall of Fame."
    Rank.ENTREPRENEUR -> "You're an Entrepreneur now: net worth ${pesos(pesos)}."
    else -> "You're ${rank.title()} now: net worth ${pesos(pesos)}."
}

/** The RANK_UP notice (args: the [Rank] name, the net worth it needs). An unknown name reads as a plain line. */
internal fun rankUp(args: List<String>): String {
    val rank = Rank.entries.firstOrNull { it.name == args.firstOrNull() }
    val pesos = args.getOrNull(1)?.toLongOrNull() ?: 0L
    return if (rank != null) rankUpLine(rank, pesos) else "Your net worth earned you a new rank."
}

/** The settlement level's name (CTL-995): "Village", "Town", "City". */
fun TownLevel.title(): String = when (this) {
    TownLevel.VILLAGE -> "Village"
    TownLevel.TOWN -> "Town"
    TownLevel.CITY -> "City"
}

/**
 * What the Chief is called at [level] (CTL-995, D-1504): "Chief" in a Village, "Mayor" from Town on. A title only:
 * the seat stays the engine's Seat.CHIEF.
 */
fun chiefTitle(level: TownLevel): String = if (level >= TownLevel.TOWN) "Mayor" else "Chief"

/** The TOWN_LEVEL notice's line for [level] reached (CTL-995). */
fun townLevelLine(level: TownLevel): String = when (level) {
    TownLevel.VILLAGE -> "We're a Village."
    TownLevel.TOWN -> "We're a Town! The Chief is the Mayor now, and town jobs open."
    TownLevel.CITY -> "We're a City! Our legacy projects made it."
}

/** The TOWN_LEVEL notice (args: the [TownLevel] name). An unknown name reads as a plain line. */
internal fun townLevel(args: List<String>): String =
    TownLevel.entries.firstOrNull { it.name == args.firstOrNull() }?.let(::townLevelLine) ?: "The village grew a level."

/**
 * The GROWING_PAIN notice's line (CTL-1024; CTL-1027 may reword it): [pain] started or, when [started] is false, ended.
 */
fun growingPainLine(pain: GrowingPain, started: Boolean): String = when (pain) {
    GrowingPain.COSTS -> if (started) {
        "Rents and land tax are rising. Affordable housing would ease them."
    } else {
        "Rents and land tax are back to normal."
    }

    GrowingPain.TRAFFIC -> if (started) {
        "Traffic slows every trip. A new terminal or a franchise cap helps."
    } else {
        "Traffic eased. Trips take their usual time again."
    }

    GrowingPain.POLLUTION -> if (started) {
        "The river is polluted: fewer bites, more colds. A clean-up helps."
    } else {
        "The river is clean again."
    }
}

/** The GROWING_PAIN notice (args: the pain's key, "started" or "ended"). An unknown key reads as a plain line. */
internal fun growingPain(args: List<String>): String = GrowingPain.entries.firstOrNull { it.key == args.firstOrNull() }
    ?.let { growingPainLine(it, args.getOrNull(1) != "ended") }
    ?: "The town has growing pains."

// The town board, the level-up card and the growth pace (CTL-996, D-1504).

/** The growth pace setting's label (Settings → World, character creation's World row). */
const val GROWTH_PACE_LABEL: String = "Growth pace"

/** The pace's chip: "Slow", "Normal", "Fast". */
fun GrowthPace.title(): String = when (this) {
    GrowthPace.SLOW -> "Slow"
    GrowthPace.NORMAL -> "Normal"
    GrowthPace.FAST -> "Fast"
}

/** The line under the pace chips and on the town board: "Normal pace: a Town in about two years." */
val GrowthPace.line: String
    get() = when (this) {
        GrowthPace.SLOW -> "Slow pace: a Town in about four years."
        GrowthPace.NORMAL -> "Normal pace: a Town in about two years."
        GrowthPace.FAST -> "Fast pace: a Town in a little over a year."
    }

/** The town board's button at the Hall's chief desk, and its sheet's title. */
const val TOWN_BOARD_BUTTON: String = "Town board"

/** The town board's heading: "Bagong Nayon · Village". */
fun townBoardHeading(village: String, level: TownLevel): String = "$village · ${level.title()}"

/** The residents against the next level: "214 of 300 residents". */
fun residentsLine(population: Int, needed: Int): String = "${count(population)} of ${count(needed)} residents"

/** What the next level needs: "Town · 300 residents and 3 projects", "City · 1,000 residents and 3 legacy projects". */
fun nextLevelLine(next: TownLevel, population: Int, projects: Int): String = when (next) {
    TownLevel.CITY -> "City · ${count(population)} residents and $projects legacy projects"
    else -> "${next.title()} · ${count(population)} residents and $projects projects"
}

/** The board's line at the top level. */
const val TOP_LEVEL_LINE: String = "A City: the village can't grow a level more."

/** What the next level opens, under the board's rows. */
fun levelOpensLine(next: TownLevel): String = when (next) {
    TownLevel.CITY -> "A City opens room for more residents."
    else -> "A Town opens a Mayor, two new jobs and the legacy projects."
}

/** A required project not running nor built. */
const val PROJECT_NOT_STARTED: String = "Not started"

/** A required project built. */
const val PROJECT_BUILT: String = "Built ✓"

/** The town board's two tabs from Town level (CTL-997). */
const val TOWN_TAB: String = "Town"
const val LEGACY_TAB: String = "Legacy"

/** The town board's third tab from Town (CTL-999): the regional fair. */
const val FAIR_TAB: String = "Fair"

/** The Legacy tab's intro: "Big projects that bring visitors: +2% buyers each." */
fun legacyIntroLine(percent: Int): String = "Big projects that bring visitors: +$percent% buyers each."

/** The Legacy tab's line in a Town's first year: "Open from year 2." */
fun legacyOpenFromLine(year: Int): String = "Open from year $year."

/** What a legacy project brings: "More visitors: +2% buyers". */
fun legacyVisitorsLine(percent: Int): String = "More visitors: +$percent% buyers"

/** A legacy row that is neither built nor running. */
const val LEGACY_NEXT: String = "The council picks the next one"

/** A running legacy project's status: "Funding · ₱9,200 of ₱200,000". */
fun legacyFundingLine(progress: String): String = "Funding · $progress"

/** A built legacy project's plaque (CTL-997). */
const val LEGACY_PLAQUE_THANKS: String = "Built by the town. Thank you to every donor."
const val LEGACY_PLAQUE_FUND_ONLY: String = "Built with the Village Fund."
const val LEGACY_PLAQUE_BACK: String = "Back"

/** The board's donation button (opens the Fund sheet's Donate tab). */
const val GIVE_TO_FUND: String = "Give to the Fund"

/** The level-up card's title: "We're a Town! 300 residents and three projects." */
fun townLevelUpTitle(level: TownLevel, population: Int): String = when (level) {
    TownLevel.VILLAGE -> "We're a Village."
    TownLevel.TOWN -> "We're a Town! ${count(population)} residents and three projects."
    TownLevel.CITY -> "We're a City! ${count(population)} residents and three legacy projects."
}

/**
 * The level-up card's "New:" lines, naming the Mayor: "New: Mayor Rosa, the police and the firefighters," then the
 * jobs (the restaurant, the repair shop and the barber shop, CTL-1033) and the legacy projects.
 */
fun townLevelUpNew(level: TownLevel, mayor: String): List<String> = when (level) {
    TownLevel.VILLAGE -> emptyList()

    TownLevel.TOWN -> listOf(
        "New: Mayor $mayor, the police and the firefighters,",
        "jobs at the restaurant, repair shop and barber shop; legacy projects.",
    )

    TownLevel.CITY -> listOf("New: room to grow, and Mayor $mayor runs a City.")
}

/** The level-up card's buttons. */
const val SEE_WHAT_OPENED: String = "See what opened"
const val OPEN_JOBS_BOARD: String = "Open the Jobs Board"

/** The morning card's line the morning after the Town is reached (CTL-1033): the police halve thefts from now on. */
const val POLICE_PATROL_LINE: String = "The police patrol the village now."

/** A town job's card on the jobs board below its level: "Opens at Town level". */
fun jobOpensAtLine(level: TownLevel): String = "Opens at ${level.title()} level"

private fun count(n: Int): String = n.toString().reversed().chunked(3).joinToString(",").reversed()

// The regional fair (CTL-998, D-1504; its screens CTL-999).

/** An AI village's name at the regional fair; the world's own village is "we" in the notice. */
fun FairVillage.title(): String = when (this) {
    FairVillage.HOME -> "Our village"
    FairVillage.SAN_ISIDRO -> "San Isidro"
    FairVillage.MALAYA -> "Malaya"
    FairVillage.BAGUMBAYAN -> "Bagumbayan"
}

/** The category's prize: "best crop", "best dish", "prize animal", "best stall". */
fun FairCategory.title(): String = when (this) {
    FairCategory.CROP -> "best crop"
    FairCategory.DISH -> "best dish"
    FairCategory.ANIMAL -> "prize animal"
    FairCategory.STALL -> "best stall"
}

/**
 * The FAIR_RESULTS notice: "Regional fair: we won best crop; Malaya took best dish.", "Regional fair: we won best crop
 * and best dish!", "Regional fair: San Isidro took best crop and best dish." Args, four a category: its name, the
 * village's place, the winning village's name, the winning player's id.
 */
internal fun fairResults(args: List<String>): String {
    val results = args.chunked(FAIR_ARGS).mapNotNull { chunk ->
        val category = FairCategory.entries.firstOrNull { it.name == chunk.getOrNull(0) } ?: return@mapNotNull null
        val winner = FairVillage.entries.firstOrNull { it.name == chunk.getOrNull(2) } ?: return@mapNotNull null
        category to winner
    }
    if (results.isEmpty()) return "The regional fair is over."
    val won = results.filter { it.second == FairVillage.HOME }.map { it.first.title() }
    val lost = results.filter { it.second != FairVillage.HOME }
    val wonLine = won.takeIf { it.isNotEmpty() }?.let { "we won ${it.joinToString(" and ")}" }
    val lostLine = lost.takeIf { it.isNotEmpty() }?.let { list ->
        if (list.map { it.second }.distinct().size == 1) {
            "${list.first().second.title()} took ${list.joinToString(" and ") { it.first.title() }}"
        } else {
            list.mapIndexed { i, (category, village) ->
                if (i == 0) "${village.title()} took ${category.title()}" else "${village.title()} ${category.title()}"
            }.joinToString(" and ")
        }
    }
    return when {
        lostLine == null -> "Regional fair: $wonLine!"
        wonLine == null -> "Regional fair: $lostLine."
        else -> "Regional fair: $wonLine; $lostLine."
    }
}

private const val FAIR_ARGS = 4

/** The town board's row and the results card's title. */
const val REGIONAL_FAIR_TITLE: String = "Regional fair"

/** A category's heading on the board and the results card: "Best crop". */
fun FairCategory.heading(): String = title().replaceFirstChar { it.uppercase() }

/** The fair row's first line: "Cool 20 · in the City · against 3 villages". */
fun fairWhenLine(day: Int, villages: Int): String = "Cool $day · in the City · against $villages villages"

/** The fair row's status: entries open until the day before the fair, the fair today, or when entries open. */
fun fairEntriesLine(day: Int, open: Boolean, today: Boolean, closes: String): String = when {
    today -> "The fair is today. Results tonight."
    open -> "Enter at the Village Hall until Cool ${day - 1}, $closes."
    else -> "Entries open Cool 1 to ${day - 1} at the Village Hall."
}

/** A category's entry so far when nobody entered: the village sends a villager's. */
const val FAIR_VILLAGER_ENTRY: String = "A villager's entry"

/** "Gold tomato", "Pork adobo": the entry's quality (silver and gold only) and item. */
fun fairItemLine(quality: String?, item: String): String = if (quality == null) item else "$quality ${item.lowercase()}"

/** The village's entry so far: "Gold tomato · Mara · 86". */
fun fairEntryLine(item: String, who: String, score: Int): String = "$item · $who · $score"

/** The player's own entry when another's is the village's: "Yours: Silver tomato · 64". */
fun fairYoursLine(item: String, score: Int): String = "Yours: $item · $score"

/** The fair row's Enter button. */
const val FAIR_ENTER: String = "Enter"

/** The entry sheet's title: "Regional fair · Best crop". */
fun fairEntryTitle(category: FairCategory): String = "$REGIONAL_FAIR_TITLE · ${category.heading()}"

/** The entry sheet's note: the best entry goes. */
const val FAIR_ENTRY_NOTE: String = "The village sends its best entry. The judges keep it."

/** The entry sheet with nothing to enter: "No crops in your bag.", "No dishes in your bag.", "No grown animals." */
fun fairNothingLine(category: FairCategory): String = when (category) {
    FairCategory.CROP -> "No crops in your bag."
    FairCategory.DISH -> "No dishes in your bag."
    FairCategory.ANIMAL -> "No grown animals."
    FairCategory.STALL -> "You have no stall."
}

/** The toast once entered: "Entered gold tomato in best crop · 86." */
fun fairEnteredToast(item: String, category: FairCategory, score: Int): String =
    "Entered ${item.lowercase()} in ${category.title()} · $score."

/** Today in the village, the day before the fair: "Regional fair tomorrow: enter at the Village Hall until 17:00." */
fun fairTomorrowLine(closes: String): String = "Regional fair tomorrow: enter at the Village Hall until $closes."

/** The Calendar's day detail on the fair's day. */
const val FAIR_CALENDAR_DETAIL: String = "In the City · crop, dish, prize animal and stall"

/** A won category on the results card: "Best crop went to Bagong Nayon. More visitors all next year." */
fun fairWonLine(category: FairCategory, village: String): String =
    "${category.heading()} went to $village. More visitors all next year."

/** A lost category on the results card: "San Isidro took best crop this year." */
fun fairLostLine(category: FairCategory, winner: FairVillage): String =
    "${winner.title()} took ${category.title()} this year."

// The prize animal and best stall (CTL-1029).

/** A prize animal's name at the fair: "Hen" (a grown chicken) or "Pig". */
fun fairAnimalName(kind: AnimalKind): String = when (kind) {
    AnimalKind.CHICKEN -> "Hen"
    AnimalKind.PIG -> "Pig"
}

/** The best stall's entry as the fair names it. */
const val FAIR_STALL_NAME: String = "Stall"

/** The fair row's preview before entering an animal: "Your best hen · 78". */
fun fairBestAnimalLine(animal: String, score: Int): String = "Your best ${animal.lowercase()} · $score"

/** The fair row's preview before entering the stall: "Your stall · 64". */
fun fairYourStallLine(score: Int): String = "Your stall · $score"

/** The best stall's two parts: "12 regulars +24 · 40 sold yesterday +8". */
fun fairStallPartsLine(regulars: Int, regularPoints: Int, sold: Long, soldPoints: Long): String =
    "$regulars ${if (regulars == 1) "regular" else "regulars"} +$regularPoints · $sold sold yesterday +$soldPoints"

/** A picker row's line: "Happiness 80 · fed two days +10" (the bonus only when it applies). */
fun fairAnimalPartsLine(happiness: Int, fedBonus: Int?): String =
    "Happiness $happiness" + (fedBonus?.let { " · fed two days +$it" } ?: "")

/** The animal picker's note under the rule. */
const val FAIR_ANIMAL_NOTE: String = "Happy animals score more, and one fed two days running more still."

/** An entered animal's line on the coop's or pen's sheet: "At the fair on Cool 20". */
fun atTheFairLine(day: Int): String = "At the fair on Cool $day"

/** The Butcher and Sell live buttons' reason while the animal is entered. */
const val AT_THE_FAIR: String = "At the fair"

/** Their detail: "Hen 3 is entered in the regional fair until Cool 20." */
fun atTheFairDetail(animal: String, day: Int): String = "$animal is entered in the regional fair until Cool $day."

/** The village's row on the results card when a villager entered: "Grandma Pilar's entry". */
fun fairVillagerEntryLine(villager: String): String = "$villager's entry"

// The region map (CTL-1000, D-1501).

/** A place beyond the village, as the region map names it: "Coast", "Quarry", "City", "Island". */
fun Route.title(): String = when (this) {
    Route.COAST -> "Coast"
    Route.QUARRY -> "Quarry"
    Route.CITY -> "City"
    Route.ISLAND -> "Island"
}

/** The village's own name on the region map. */
const val REGION_VILLAGE: String = "Village"

/** The village's (or wherever you are) mark on the region map. */
const val YOU_ARE_HERE: String = "You are here"

/** The region map's line with nothing selected. */
const val REGION_HINT: String = "Tap a place for the way there."

/** An open place with no map yet (the coast, the city). */
const val MAP_LATER: String = "Its map comes in a later update."

/** A place only a later update opens (the island). */
const val LATER_UPDATE: String = "A later update"

/** Under a closed place's project lines (D-1402: the desk and the Fund board). */
const val COUNCIL_PICKS: String = "The council picks projects; the Fund pays for them."

/** The quarry's way there: the trip sheet at the jeep stop. */
const val TRAVEL_FROM_STOP: String = "Travel from the jeep stop"

/** A project not running yet, on a closed place's card. */
const val ROUTE_PROJECT_NOT_STARTED: String = "not started"

private fun RouteMode.word(): String = when (this) {
    RouteMode.JEEP -> "jeep"
    RouteMode.BOAT -> "boat"
}

/** "06:00": a ride's time with the leading zero, as the timetable prints it. */
private fun Clock.timetable(): String = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

/**
 * The way there: "Quarry · 40 min by jeep · ₱25"; the city's fare "each way" (D-1501's words); the island by boat.
 */
fun routeTripLine(route: Route, minutes: Int, fare: Long, mode: RouteMode): String {
    val each = if (route == Route.CITY) " each way" else ""
    return "${route.title()} · $minutes min by ${mode.word()} · ${pesos(fare)}$each"
}

/** Where the rides leave: the city's from the waiting shed it needs, the island's from the pier, else the jeep stop. */
private fun Route.stop(): String = when (this) {
    Route.CITY -> "the waiting shed"
    Route.ISLAND -> "the pier"
    else -> "the jeep stop"
}

/** "Jeeps 06:00–18:00 from the jeep stop" ("Boats" for the island). */
fun ridesLine(route: Route, mode: RouteMode, first: Clock, last: Clock): String {
    val rides = if (mode == RouteMode.BOAT) "Boats" else "Jeeps"
    return "$rides ${first.timetable()}–${last.timetable()} from ${route.stop()}"
}

/** "the waiting shed and the road repair": projects in a sentence, lower case, "and" before the last. */
private fun projectList(projects: List<TownProject>): String {
    val names = projects.map { "the ${it.title.lowercase()}" }
    return if (names.size <=
        1
    ) {
        names.joinToString("")
    } else {
        names.dropLast(1).joinToString(", ") + " and " + names.last()
    }
}

/** A closed place's card title: "Coast · opens with the fishing pier". */
fun routeClosedTitle(route: Route, missing: List<TownProject>): String =
    "${route.title()} · opens with ${projectList(missing)}"

/** A closed place's label on the map: "Opens with the fishing pier". */
fun routeOpensWithLine(missing: List<TownProject>): String = "Opens with ${projectList(missing)}"

/** A project line on a closed place's card: "Fishing pier: ₱22,400 of ₱40,000" (or "not started", "building ..."). */
fun routeProjectLine(project: TownProject, status: String): String = "${project.title}: $status"

/** Who is where on a server (D-1501): "Kai is at the Quarry", "Lena is in the Village", "Mia is on the Island". */
fun whoIsAtLine(name: String, route: Route?): String = when (route) {
    null -> "$name is in the $REGION_VILLAGE"
    Route.CITY -> "$name is in the ${route.title()}"
    Route.ISLAND -> "$name is on the ${route.title()}"
    else -> "$name is at the ${route.title()}"
}

// Building upkeep and closures (CTL-1031, D-1504 "A building closes"; the engine's CTL-1030).

/** The town board's section title and the Fund board's Out line. */
const val UPKEEP_TITLE = "Upkeep"

/** The town board's Upkeep section while no upkeep building is built. */
const val UPKEEP_NONE = "No buildings to keep up yet."

/** "Every Sunday from the Fund: ₱1,000" (the week of every upkeep building). */
fun upkeepWeekLine(pesos: Long): String = "Every Sunday from the Fund: ${pesos(pesos)}"

/** A building's row status: "₱500 a week". */
fun upkeepRowLine(pesos: Long): String = "${pesos(pesos)} a week"

/** A closed building's row status: "Closed · owes ₱1,000". */
fun upkeepClosedRowLine(owed: Long): String = "Closed · owes ${pesos(owed)}"

/** The Chief's desk home: "Upkeep this Sunday: ₱1,000". */
fun upkeepDueLine(pesos: Long): String = "Upkeep this Sunday: ${pesos(pesos)}"

/** "The health center is closed until the Fund pays ₱500. Its jobs pause." (the toast, the Daily, the notice). */
fun buildingClosedLine(project: TownProject, owed: Long): String =
    "The ${project.title.lowercase()} is closed until the Fund pays ${pesos(owed)}. Its jobs pause."

/** "The health center is open again." (the Daily, the notice, the night summary). */
fun buildingReopenedLine(project: TownProject): String = "The ${project.title.lowercase()} is open again."

/** A closed building's short label (the jobs board's Disabled button, the refusal): "Health center closed". */
fun buildingClosedShort(project: TownProject): String = "${project.title} closed"

/** The night summary's village line: "Upkeep: ₱1,000 from the Fund". */
fun upkeepPaidLine(pesos: Long): String = "Upkeep: ${pesos(pesos)} from the Fund"

/** The night summary's closure line: "The health center closed: the Fund couldn't pay ₱500." */
fun buildingClosedNightLine(project: TownProject, owed: Long): String =
    "The ${project.title.lowercase()} closed: the Fund couldn't pay ${pesos(owed)}."
