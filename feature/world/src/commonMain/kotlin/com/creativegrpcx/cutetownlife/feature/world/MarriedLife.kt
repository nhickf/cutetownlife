package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.ChoreResult
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.choreRefusal
import com.creativegrpcx.cutetownlife.core.sim.choreTime
import com.creativegrpcx.cutetownlife.core.sim.stormWarnings
import com.creativegrpcx.cutetownlife.core.ui.GreetingWeather
import com.creativegrpcx.cutetownlife.core.ui.choreLines
import com.creativegrpcx.cutetownlife.core.ui.separationCard
import com.creativegrpcx.cutetownlife.core.ui.spouseGreeting

/** The spouse's **Chore** button in the talk box (CTL-906): it takes the Date slot. */
internal const val CHORE_BUTTON = "Chore"

/** The chore sheet's frequency chips and its button (CTL-906). */
internal const val EVERY_DAY = "Every day"
internal const val JUST_TODAY = "Just today"
internal const val CHORE_ASK = "Ask"

/** When the chore runs: before 06:00 on a day without one done it runs today, else tomorrow (core:sim setChore). */
internal const val CHORE_TODAY = "Today at 6:00"
internal const val CHORE_TOMORROW = "Tomorrow at 6:00"

/** A chore as the sheet and the profile name it. */
internal fun Chore.label(): String = when (this) {
    Chore.WATER_CROPS -> "Water the crops"
    Chore.FEED_ANIMALS -> "Feed the animals"
}

/** The engine's chore refusals as a Disabled option's reason (CTL-906); null for any other rejection. */
internal fun Rejection.choreReason(): String? = when (this) {
    Rejection.NotMarried -> "Not married"
    is Rejection.NotMovedIn -> "Moves in tonight"
    Rejection.NoCropsToWater -> "No crops planted"
    Rejection.NoAnimals -> "No animals"
    else -> null
}

/** One chore on the sheet: its [label], why it is [blocked] (the engine's choreRefusal; null when it can be asked). */
data class ChoreOptionUi(val chore: Chore, val label: String, val blocked: String?, val selected: Boolean)

/**
 * The chore sheet (CTL-906, D-1303) over the spouse's talk box: "A chore for Ivy", the [options] (one selected, the
 * others Disabled with why), [everyDay] (**Every day** / **Just today**), the chore asked now ([asked], "Asked: Water
 * the crops · every day"; null for none), [runs] ("Today at 6:00" / "Tomorrow at 6:00") and the [button] **Ask**,
 * Disabled while the selected chore is [blocked].
 */
data class ChoreSheetUi(
    val villagerId: String,
    val name: String,
    val title: String,
    val options: List<ChoreOptionUi>,
    val selected: Chore,
    val everyDay: Boolean,
    val asked: String?,
    val runs: String,
    val button: String = CHORE_ASK,
    val blocked: String?,
    /** CTL-972: a helper's full-chore note ("Does every plot left"); null for the spouse and a teen. */
    val note: String? = null,
)

/** True while [villagerId] is [player]'s spouse and has moved in: only then the talk box offers **Chore**. */
internal fun Player.canAskChoreOf(villagerId: String): Boolean =
    spouse?.let { it.villagerId == villagerId && it.movedIn } == true

/** "Water the crops · every day", "Feed the animals · just today": the chore [spouse] was asked, or null. */
internal fun Spouse.choreLine(): String? =
    chore?.let { "${it.label()} · ${if (choreEveryDay) "every day" else "just today"}" }

/** When a chore asked now runs: today before [choreTime] on a day the spouse did none, else tomorrow. */
internal fun GameState.choreRuns(player: Player): String {
    val spouse = player.spouse
    val today = player.clock < tunables.relationships.choreTime && spouse?.choreDoneOn != date
    return if (today) CHORE_TODAY else CHORE_TOMORROW
}

/**
 * The chore sheet for [player]'s moved-in spouse [villagerId], with [selected] and [everyDay] as chosen (null: the
 * chore asked now, else the first that can be asked; every day). Null for anyone else.
 */
internal fun GameState.choreSheet(
    player: Player,
    villagerId: String,
    selected: Chore?,
    everyDay: Boolean?,
): ChoreSheetUi? {
    // CTL-919: a teen's chore sheet is asked of the teen.
    player.family.children.firstOrNull { it.id == villagerId }?.let { child ->
        return if (canAskTeen(player, villagerId)) teenChoreSheet(player, child, selected, everyDay) else null
    }
    if (!player.canAskChoreOf(villagerId)) return null
    val spouse = player.spouse ?: return null
    val villager = Roster.byId(villagerId) ?: return null
    val reasons = Chore.entries.associateWith { chore ->
        choreRefusal(player, chore)?.let { it.choreReason() ?: it.message() }
    }
    val chosen = selected ?: spouse.chore ?: Chore.entries.firstOrNull { reasons[it] == null } ?: Chore.entries.first()
    return ChoreSheetUi(
        villagerId = villagerId,
        name = villager.name,
        title = "A chore for ${villager.name}",
        options = Chore.entries.map { ChoreOptionUi(it, it.label(), reasons[it], it == chosen) },
        selected = chosen,
        everyDay = everyDay ?: spouse.chore?.let { spouse.choreEveryDay } ?: true,
        asked = spouse.choreLine()?.let { "Asked: $it" },
        runs = choreRuns(player),
        blocked = reasons[chosen],
    )
}

/** The day's weather for the spouse's greeting: a storm on the way, rain, else clear. */
internal fun GameState.greetingWeather(): GreetingWeather = when {
    stormWarnings.any { it.landsOn > date } -> GreetingWeather.STORM
    weather == Weather.RAIN -> GreetingWeather.RAINY
    else -> GreetingWeather.CLEAR
}

/** The spouse's greeting in the talk box (CTL-906): core:ui's [spouseGreeting] for today's weather. */
internal fun GameState.spouseLine(player: Player, villagerId: String): String? =
    if (player.spouse?.villagerId == villagerId) spouseGreeting(villagerId, greetingWeather()) else null

/** What the spouse says when asked for [chore] (core:ui's choreLines' asked). */
internal fun choreAskedLine(villagerId: String, chore: Chore): String? = choreLines(villagerId, chore)?.asked

internal fun count(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

/**
 * The morning card's line for the spouse's chore (CTL-906): their done line and what it did ("Watered 6 plots.",
 * "Fed 3 animals."), or their short line and what lacked ("Fed 1 animal, 2 without feed."); when there was nothing to
 * do, a plain line. Null for a spouse without words.
 */
internal fun choreMorningLine(villagerId: String, result: ChoreResult): String? {
    val lines = choreLines(villagerId, result.chore) ?: return null
    val name = Roster.byId(villagerId)?.name ?: return null
    return when {
        result.short > 0 ->
            "$name: \"${lines.short}\" Fed ${result.done}, ${result.short} without feed."

        result.done == 0 && result.chore == Chore.WATER_CROPS -> "$name found the crops already watered."

        result.done == 0 -> "$name found the animals already fed."

        result.chore == Chore.WATER_CROPS ->
            "$name: \"${lines.done}\" Watered ${count(result.done, "plot", "plots")}."

        else -> "$name: \"${lines.done}\" Fed ${count(result.done, "animal", "animals")}."
    }
}

/**
 * The morning's chore lines come first (CTL-906, CTL-919): the spouse's, then a line for each teen's chore, the lines
 * at most [MORNING_LINES].
 */
internal fun MorningCard.withChore(player: Player, date: GameDate): MorningCard {
    val summary = player.morning?.takeIf { it.date == date } ?: return this
    val spouseLine = player.spouse?.let { spouse -> summary.chore?.let { choreMorningLine(spouse.villagerId, it) } }
    val teenLines = summary.teenChores.mapNotNull { result ->
        player.family.children.firstOrNull { it.id == result.childId }?.let { teenChoreMorningLine(it.name, result) }
    }
    val lines = listOfNotNull(spouseLine) + teenLines
    return if (lines.isEmpty()) this else copy(today = (lines + today).take(MORNING_LINES))
}

/** The profile's chore line for the spouse (CTL-906): what they were asked, or that nothing was. */
internal fun Spouse.profileChoreLine(): String = when {
    !movedIn -> "Moves in tonight"
    else -> choreLine()?.let { "Chore: $it" } ?: "No chore asked"
}

/** The People profile's **Separate** button (CTL-906). */
internal const val SEPARATE = "Separate"

/** The separation card (CTL-906): core:ui's [separationCard] as a ConfirmDialog. */
data class SeparateUi(
    val villagerId: String,
    val title: String,
    val message: String,
    val confirm: String,
    val dismiss: String,
)

/** The card for separating from [villagerId], or null for an unknown villager. */
internal fun separateUi(villagerId: String): SeparateUi? {
    if (Roster.byId(villagerId) == null) return null
    val card = separationCard(villagerId)
    return SeparateUi(villagerId, card.title, card.lines.joinToString(" "), card.confirm, card.cancel)
}

/** The toast after separating: "Ivy went back home." */
internal fun separatedToast(villagerId: String): String = "${Roster.byId(villagerId)?.name ?: "They"} went back home."
