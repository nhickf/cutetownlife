package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Contest
import com.creativegrpcx.cutetownlife.core.model.ContestKind
import com.creativegrpcx.cutetownlife.core.model.Festival
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.ContestResult
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.contestCancelled
import com.creativegrpcx.cutetownlife.core.sim.contestEntryOf
import com.creativegrpcx.cutetownlife.core.sim.contestToday
import com.creativegrpcx.cutetownlife.core.sim.judgedScore
import com.creativegrpcx.cutetownlife.core.sim.playedScore
import com.creativegrpcx.cutetownlife.core.ui.INDOOR_FESTIVAL
import com.creativegrpcx.cutetownlife.core.ui.festivalVenue
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.math.abs

/** The map object kind of the contest table (CTL-868, `use: contest`). */
internal const val CONTEST = "contest"

/** The property that marks a festival's objects on the maps (bunting, parols, the table; gen_contest.py). */
internal const val FESTIVAL_PROPERTY = "festival"

/** What a festival adds to the village on its day (D-901): the [bunting] sprite, parols, and where the table stands. */
data class FestivalDress(
    val festival: String,
    val bunting: String,
    val parols: Boolean,
    val plazaTable: Boolean,
    val indoorTable: Boolean,
    /** The food cart stands on the plaza (CTL-890): a festival day, 12:00 to 21:00, carts running. */
    val cart: Boolean = false,
)

/** The map object kind of the food cart (CTL-890, `use: foodcart`; `use: cart` is the quarry's storage cart). */
internal const val FOOD_CART = "foodcart"

/** The cart's sprite, and the Christmas Festival's with the red bow (CTL-890, our art v25). */
internal fun cartSprite(festival: String): String =
    if (festival == "Christmas Festival") "Prop/Food cart christmas" else "Prop/Food cart"

/** The bunting sprite of [festival] (CTL-868): seasonal for planting, harvest and Christmas, else the plain one. */
internal fun buntingOf(festival: String): String = when (festival) {
    "Planting Festival" -> "Deco/Bunting planting"
    "Rice Harvest Thanksgiving", "Harvest Fair" -> "Deco/Bunting harvest"
    "Christmas Festival" -> "Deco/Bunting christmas"
    else -> "Deco/Bunting"
}

/**
 * The dress for [date] at [clock]: only on a festival day from the hour the contest opens ([opens], 12:00), whenever the
 * engine holds a contest; null otherwise (a normal market morning).
 */
fun festivalDress(
    date: GameDate,
    clock: Clock,
    opens: Clock = Clock.at(12, 0),
    carts: Boolean = false,
): FestivalDress? {
    val festival = Calendar.festivalOn(date) ?: return null
    if (clock < opens) return null
    val indoors = festival.name == INDOOR_FESTIVAL
    return FestivalDress(
        festival = festival.name,
        bunting = buntingOf(festival.name),
        parols = festival.name == "Christmas Festival",
        plazaTable = !indoors,
        indoorTable = indoors,
        cart = carts,
    )
}

private fun TiledMap.hasFestivalObjects(): Boolean =
    sprites.any { FESTIVAL_PROPERTY in it.properties } || interactables.any { FESTIVAL_PROPERTY in it.properties }

/** Whether this map carries festival objects (the village and the cooperative do). */
internal val TiledMap.hasFestival: Boolean get() = hasFestivalObjects()

/**
 * The map on a festival day (CTL-868): without a [dress] every object tagged `festival` goes; with one, the bunting is
 * the festival's, the parols stay only at Christmas, and the table stays where the contest is held (`at: plaza`, or
 * `at: indoor` in the cooperative for the Rainy Day Bazaar), and the food cart stays only while [FestivalDress.cart]
 * (CTL-890; its sprite is the festival's), and so do the festival stall slots, drawn as the market stall while they
 * are placeholders (CTL-927). Pure; a map without festival objects comes back as it is.
 */
internal fun TiledMap.withFestival(dress: FestivalDress?): TiledMap {
    if (!hasFestival) return this
    fun kept(properties: Map<String, String>): Boolean {
        val kind = properties[FESTIVAL_PROPERTY] ?: return true
        if (dress == null) return false
        return when (kind) {
            "bunting" -> true

            "parol" -> dress.parols

            "table" -> when (properties["at"]) {
                "indoor" -> dress.indoorTable
                else -> dress.plazaTable
            }

            "cart" -> dress.cart

            // The festival stall slots (CTL-927) stand while the food carts do.
            "stall" -> dress.cart

            else -> true
        }
    }
    val shown = interactables.filter { kept(it.properties) }
    return TiledMap(
        id = id,
        width = width,
        height = height,
        tileWidth = tileWidth,
        tileHeight = tileHeight,
        properties = properties,
        tilesets = tilesets,
        layers = layers,
        sprites = sprites.filter { kept(it.properties) }.map {
            when {
                dress != null && it.properties[FESTIVAL_PROPERTY] == "bunting" -> it.copy(sprite = dress.bunting)

                dress != null && it.properties[FESTIVAL_PROPERTY] == "cart" ->
                    it.copy(sprite = cartSprite(dress.festival))

                else -> it
            }
        } + festivalStallSprites(shown) + jewelerSprites(shown) + hallOfFameSprites(shown),
        collision = collision,
        doors = doors,
        interactables = shown,
        spawns = spawns,
        places = places,
        walkways = walkways,
    )
}

/** The HUD notice at noon on a festival day (CTL-868): where it is on. */
internal fun festivalStartedToast(festival: Festival): String =
    "The festival has started at ${festivalVenue(festival)}."

/** The HUD notice when a typhoon cancels the day's contest. */
internal const val CONTEST_CANCELLED_TOAST = "The contest is cancelled for the typhoon."

/** The note under a sheet while the contest is cancelled. */
internal const val CONTEST_CANCELLED_LINE = "Cancelled for the typhoon."

internal const val NOTHING_TO_ENTER = "Nothing in your bag for this contest."
internal const val ENTERED_LINE = "You're entered. Results tonight."
internal const val PLAYED_RULE = "Tap when the marker is over the zone. Ten beats."

/** One bag entry for a judged contest (D-901): the item at one quality, with the engine's score for it. */
data class ContestRow(
    val itemId: String,
    val quality: Quality,
    val name: String,
    val quantity: Long,
    val score: Int,
    val selected: Boolean,
)

/**
 * The mini-game in progress (D-902, CTL-868): [contest] names it (the dress), [rested] is the +4 bonus (stamina above
 * half at the start), [serial] restarts the Compose state, [runScore] is set once ten beats are in (the "Your run"
 * card), with [autoScore] what Auto would give.
 */
data class ContestPlay(
    val contest: String,
    val rested: Boolean,
    val serial: Int,
    val autoScore: Int,
    val runScore: Int? = null,
)

/**
 * The contest sheet (D-901): the [title] (the contest), the [subtitle] ("Planting Festival · run by Grandma Pilar"), the
 * [rule], the [prizes] and the [closes] line. Judged: [rows] (the bag's entries, the best preselected) or
 * [emptyLine]. Played: the [cost] and the [autoLabel] button. [status] says why nothing can be sent now (cancelled,
 * closed, too tired); [entered] with [enteredScore] once the player has entered. [play] while the mini-game runs.
 */
data class ContestSheet(
    val title: String,
    val subtitle: String,
    val kind: ContestKind,
    val rule: String,
    val prizes: String,
    val closes: String,
    val rows: List<ContestRow> = emptyList(),
    val emptyLine: String? = null,
    val cost: String? = null,
    val autoLabel: String? = null,
    val status: String? = null,
    val entered: String? = null,
    val enteredScore: Int? = null,
    val canAct: Boolean = false,
    val play: ContestPlay? = null,
    /** The photo contest's tab (CTL-955), only on a photo-contest day; [photoTab] when it is the one showing. */
    val photo: PhotoContestTabUi? = null,
    val photoTab: Boolean = false,
) {
    /** The row Enter would send, or null. */
    val choice: ContestRow? get() = rows.firstOrNull { it.selected }
}

/** The bag row picked on the sheet (a WorldAction), or none: the best is preselected. */
data class ContestChoice(val itemId: String, val quality: Quality)

/** The mini-game as the ViewModel keeps it: restarts with [serial]; [runScore] once ten beats are in. */
data class PlayView(val serial: Int, val rested: Boolean, val runScore: Int? = null)

/** The contest sheet's own state while it is open (CTL-868): the row [chosen] and the mini-game [play]. */
data class ContestView(
    val chosen: ContestChoice? = null,
    val play: PlayView? = null,
    /** CTL-955: the Photo contest tab shows, with [chosenPhoto] picked on it (null: the newest). */
    val photoTab: Boolean = false,
    val chosenPhoto: String? = null,
)

/** The contest's prizes line: "Prizes ₱800 · ₱400 · ₱200", doubled at the Fiesta. */
internal fun Tunables.prizesLine(contest: Contest): String {
    val percent = if (contest.fiesta) this.contest.fiestaPrizePercent else 100
    return "Prizes " + this.contest.prizes.joinToString(" · ") { pesos(it * percent / 100) }
}

/** The rule line of a judged contest, from the engine's numbers. */
internal fun Tunables.judgedRule(): String {
    val q = contest.qualityPoints
    return "Quality first, then freshness: Gold ${q[Quality.GOLD] ?: 0}, Silver ${q[Quality.SILVER] ?: 0}, " +
        "Normal ${q[Quality.NORMAL] ?: 0}, up to ${contest.freshnessMax} for freshness, ${contest.care} for care"
}

/**
 * The contest sheet for [playerId] now (D-901), or null on a day without a contest. [chosen] is the row picked (the
 * best otherwise), [play] the mini-game when it runs. Scores are the engine's own ([judgedScore]).
 */
internal fun GameState.contestSheet(
    playerId: String,
    chosen: ContestChoice? = null,
    play: PlayView? = null,
): ContestSheet? {
    val contest = contestToday() ?: return null
    val festival = Calendar.festivalOn(date) ?: return null
    val player = players.first { it.id == playerId }
    val c = tunables.contest
    val organiser = Roster.byId(contest.organiser)?.name ?: contest.organiser
    val entry = contestEntryOf(playerId)
    val cancelled = contestCancelled()
    val closed = player.clock < c.opens || player.clock >= c.closes
    val tired = contest.kind == ContestKind.PLAYED && player.stamina < c.playedStamina
    val status = when {
        entry != null -> null
        cancelled -> CONTEST_CANCELLED_LINE
        closed -> "Entries are open ${c.opens.short()} to ${c.closes.short()}."
        tired -> "Too tired: ${c.playedStamina} stamina needed."
        else -> null
    }
    val held = if (contest.kind == ContestKind.JUDGED) judgedRows(player, contest, chosen) else emptyList()
    return ContestSheet(
        title = contest.name,
        subtitle = "${festival.name} · run by $organiser",
        kind = contest.kind,
        rule = if (contest.kind == ContestKind.JUDGED) tunables.judgedRule() else PLAYED_RULE,
        prizes = tunables.prizesLine(contest),
        closes = "Entries close at ${c.closes.short()}",
        rows = held,
        emptyLine = if (contest.kind == ContestKind.JUDGED && held.isEmpty()) NOTHING_TO_ENTER else null,
        cost = if (contest.kind == ContestKind.PLAYED) "${c.playedMinutes} min · ${c.playedStamina} stamina" else null,
        autoLabel = if (contest.kind == ContestKind.PLAYED) "Auto (score ${tunables.playedScore(null)})" else null,
        status = status,
        entered = if (entry != null) ENTERED_LINE else null,
        enteredScore = entry?.score,
        canAct = entry == null && status == null,
        play = play?.let {
            ContestPlay(contest.name, it.rested, it.serial, tunables.playedScore(null), it.runScore)
        },
    )
}

private fun GameState.judgedRows(player: Player, contest: Contest, chosen: ContestChoice?): List<ContestRow> {
    val rows = Catalog.all.filter { contest.accepts(it) }.flatMap { item ->
        val batches = player.inventory.batches[item.id].orEmpty()
        Quality.entries.mapNotNull { quality ->
            val quantity = batches.filter { it.quality == quality }.sumOf { it.quantity }
            if (quantity <= 0) return@mapNotNull null
            val score = judgedScore(player.id, item.id, quality) ?: return@mapNotNull null
            ContestRow(item.id, quality, itemName(item.id), quantity, score, selected = false)
        }
    }
    if (rows.isEmpty()) return rows
    val pick = rows.firstOrNull { chosen != null && it.itemId == chosen.itemId && it.quality == chosen.quality }
        ?: rows.maxByOrNull { it.score }
    return rows.map { it.copy(selected = it === pick) }
}

// ---- The mini-game (D-902) -------------------------------------------------------------------------------------

/** One beat's grade: the marker's distance from the zone's centre decides it. */
enum class Beat(val points: Int) { Perfect(10), Good(6), Miss(0) }

/** The bar's length, and the zones' half widths, in art px (D-902: Perfect 6 px wide, Good 24 px wide). */
const val CONTEST_BAR_PX = 120
const val PERFECT_HALF_PX = 3f
const val GOOD_HALF_PX = 12f

/** Beats in a run, the bonus for starting rested, and the speed rule's numbers. */
const val CONTEST_BEATS = 10
const val RESTED_BONUS = 4
const val SPEED_UP = 1.15f
const val SPEED_MAX = 1.6f
const val PERFECTS_TO_SPEED_UP = 3

/** One sweep across the bar at base speed takes about 1.4 s. */
const val BASE_SWEEP_SECONDS = 1.4f

/** The grade of a tap with the marker [offsetFromCentrePx] from the zone's centre (either side). */
fun beatAt(offsetFromCentrePx: Float): Beat {
    val d = abs(offsetFromCentrePx)
    return when {
        d <= PERFECT_HALF_PX -> Beat.Perfect
        d <= GOOD_HALF_PX -> Beat.Good
        else -> Beat.Miss
    }
}

/** A run's score: the beats' points, +4 when the player started rested; ten Perfects rested make 104. */
fun contestRunScore(beats: List<Beat>, rested: Boolean): Int =
    beats.sumOf { it.points } + if (rested) RESTED_BONUS else 0

/** Whether a player with [stamina] of [max] starts the run rested (above half). */
fun contestRested(stamina: Int, max: Int): Boolean = stamina * 2 > max

/**
 * The marker's speed (a multiple of the base) after the latest beat: a Miss returns it to 1; the third Perfect in a row
 * (and each one after) speeds it up by 1.15, at most 1.6; a Good leaves it.
 */
fun nextSpeed(current: Float, beatsSoFar: List<Beat>): Float {
    val last = beatsSoFar.lastOrNull() ?: return current
    return when {
        last == Beat.Miss -> 1f

        beatsSoFar.size >= PERFECTS_TO_SPEED_UP && beatsSoFar.takeLast(PERFECTS_TO_SPEED_UP).all {
            it == Beat.Perfect
        } ->
            minOf(current * SPEED_UP, SPEED_MAX)

        else -> current
    }
}

// ---- The results card (D-901) ----------------------------------------------------------------------------------

/** One line of the results card: [place] 1.., the ribbon sprite for the top three, [name], [score]. */
data class ResultRow(val place: Int, val ribbon: String?, val name: String, val score: Int, val you: Boolean)

/**
 * The results card after the night (D-901, CTL-868): the [festival] and [contest], the [top] three, the [you] line
 * ("You placed 2nd · 78", "You came 5th · 61"), the [prize] and [reputation] lines for the top three.
 */
data class ContestResultsCard(
    val festival: String,
    val contest: String,
    val top: List<ResultRow>,
    val you: String,
    val prize: String?,
    val reputation: String?,
)

/** "1st", "2nd", "3rd", "5th", "11th". */
internal fun ordinal(place: Int): String {
    val suffix = if (place % 100 in 11..13) {
        "th"
    } else {
        when (place % 10) {
            1 -> "st"
            2 -> "nd"
            3 -> "rd"
            else -> "th"
        }
    }
    return "$place$suffix"
}

/** The ribbon sprite of a place in the top three (our art), or null. */
internal fun ribbonSprite(place: Int): String? = when (place) {
    1 -> "Icon/Ribbon first"
    2 -> "Icon/Ribbon second"
    3 -> "Icon/Ribbon third"
    else -> null
}

/** The results card for [playerId], or null when the player isn't in [result]'s ranking. */
internal fun contestResultsCard(result: ContestResult, playerId: String): ContestResultsCard? {
    val mine = result.placeOf(playerId) ?: return null
    val top = result.top.map { ResultRow(it.place, ribbonSprite(it.place), it.name, it.score, it.playerId == playerId) }
    val placed = mine.place <= result.top.size
    return ContestResultsCard(
        festival = result.festival,
        contest = result.contest,
        top = top,
        you = if (placed) {
            "You placed ${ordinal(mine.place)} · ${mine.score}"
        } else {
            "You came ${ordinal(mine.place)} · ${mine.score}"
        },
        prize = if (placed) {
            if (mine.prize >
                0
            ) {
                "Prize ${pesos(mine.prize)} from the Village Fund"
            } else {
                "The Village Fund had no prize left"
            }
        } else {
            null
        },
        reputation = mine.reputation.takeIf { placed && it > 0 }?.let { "+$it reputation" },
    )
}
