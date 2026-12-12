package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Door
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.ui.CLEAN_UP_VERB

/** From this time the house door offers Sleep instead of Enter (CTL-506). */
val SLEEP_AT_DOOR_FROM: Clock = Clock.at(18, 0)

/** What the context button does with the thing in reach. Open and Use don't act yet. */
enum class Verb(val label: String) {
    Sleep("Sleep"),
    Enter("Enter"),
    Open("Open"),
    Shop("Shop"),

    /** A villager in reach, or an open counter's owner: the talk box (D-701, CTL-863). */
    Talk("Talk"),

    /** Your market stall: the stall sheet (CTL-604). */
    Stall("Stall"),
    Use("Use"),
    Plant("Plant"),
    Water("Water"),
    Harvest("Harvest"),

    /** An early harvest while a typhoon is announced (Design Review B8). */
    PickEarly("Pick early"),

    /** Cast at a fishing spot (D-1101): the timing bar follows. */
    Fish("Fish"),

    /** The crab traps on the river bank (D-1101). */
    Traps("Traps"),

    /** While a cast's bar runs: stop the marker (D-1101). */
    ReelIn("Reel in"),

    /** The jeep stop and the quarry's exit: the trip sheet (D-1102). */
    Travel("Travel"),

    /** Swing the pickaxe at a rock node in the open quarry (D-1102). */
    Break("Break"),

    /** The mine cart by the quarry's exit: quarry storage (D-1102). */
    Cart("Storage"),

    /** The Village Hall's desk: the quarry pass (D-1102). */
    Pass("Permits"),

    /** The cave mouth under the quarry's rock face: the cave sheet (D-1103). */
    Cave("Enter"),

    /** The ladder down in the cave, once a broken rock showed it (D-1103). */
    Down("Down"),

    /** Ramon's forge: the Smelt sheet (D-1104). */
    Smelt("Smelt"),

    /** Joel's junkshop: its sell sheet (D-1104). */
    Sell("Sell"),

    /** The Village Fund in the Village Hall: Sell and Donate (D-1104). */
    Fund("Fund"),

    /** The butcher's coop and pen: feed every animal not fed today (D-203). */
    FeedAll("Feed all"),

    /** The jobs board beside the Village Hall: the side jobs' sheet (D-204). */
    Jobs("Jobs"),

    /** The marketplace board in the Village Hall: other players' orders and your own (D-302). */
    Board("Board"),

    /** Your placed kitchen counter: the cook sheet (CTL-887). */
    Cook("Cook"),

    /** The festival food cart on the plaza: its snack sheet (CTL-890). */
    Snacks("Snacks"),

    /** The traveling jeweler's stand on the plaza: its sheet (CTL-929). */
    Jeweler("Jeweler"),

    /** The Hall of Fame's wall on the plaza: its plaques (CTL-949). */
    Read("Read"),

    /** A fix spot you took a request for: hammer it, 1 h and 15 stamina (CTL-892, D-602). */
    Fix("Fix"),

    /** Your wedding at its place, from 10:00 to 12:00 on the day (CTL-904): the scene, then HoldWedding. */
    Wedding("Wedding"),

    /** Your pet at home: the care sheet (CTL-908). */
    Pet("Pet"),

    /** A free festival stall slot on the plaza: the rent confirm (CTL-927). Your own slot is [Stall]. */
    Rent("Rent"),

    /** The river's clean-up spot while it is polluted (CTL-1027). */
    CleanUp(CLEAN_UP_VERB),

    /** The search spot of a lost thing you took a request for (CTL-960). */
    Search("Search"),

    /** The jeep stop on a tricycle with a franchise (CTL-1009): join the terminal line. */
    JoinLine("Join line"),

    /** In the terminal line with nobody to drive yet (CTL-1009): wait for the next rider. */
    WaitRider("Wait"),

    /** The jeep stop on the jeepney with the route franchise (CTL-1015): "Drive 9:00 trip" ([InReach.label]). */
    DriveTrip("Drive"),

    /** Where a haul you took waits (CTL-1016): load it on the vehicle you ride. */
    Load("Load"),

    /** Where your loaded haul goes (CTL-1016): hand it over. */
    Deliver("Deliver"),

    /** The chief desk from 18:00 to 18:30 while enrolled on the Trades course: the evening class, 2 h (CTL-1019). */
    Class("Class"),

    /** Your placed workbench: its sheet (CTL-1019). */
    Build("Build"),

    /** The place of a repair request you took (CTL-1020): repair it, 1 h, 10 stamina and a spare part. */
    Repair("Repair"),
}

/** Why the context button can't act (D-603): [label] on the button, [detail] in the Warning toast a tap shows. */
data class Blocked(val label: String, val detail: String)

/**
 * The thing in reach of the player and what the context button does with it: an [interactable] (a plot when [plot]
 * is set, the index into the player's plots) or a [door]. [blocked] says why it can't happen now (the button is
 * Disabled and the cursor red); [cost] is the action's time and stamina ("5 min · 3 stamina"). [label] replaces the
 * verb's word on the button when set (CTL-1015: "Drive 9:00 trip").
 */
data class InReach(
    val verb: Verb,
    val interactable: Interactable? = null,
    val door: Door? = null,
    val plot: Int? = null,
    val blocked: Blocked? = null,
    val cost: String? = null,
    val label: String? = null,
)

/**
 * The interactable (not a plot) or door nearest the player's [tile] (its centre to the thing's nearest edge) among
 * those touching it or the 8 tiles around it, and its verb at [clock] (an interactable [hidden] doesn't count: a
 * rock mined today; [people] are the standing villagers' one-tile interactables, Talk, CTL-863): a bed is Sleep, your
 * house's door is Sleep from [SLEEP_AT_DOOR_FROM] and Enter before, other doors Enter. Null when nothing is in reach.
 */
fun inReach(
    map: TiledMap,
    tile: Tile,
    clock: Clock,
    hidden: (Interactable) -> Boolean = { false },
    people: List<Interactable> = emptyList(),
): InReach? {
    val reach = PixelRect(
        (tile.x - 1) * map.tileWidth,
        (tile.y - 1) * map.tileHeight,
        3 * map.tileWidth,
        3 * map.tileHeight,
    )
    val cx = tile.x * map.tileWidth + map.tileWidth / 2
    val cy = tile.y * map.tileHeight + map.tileHeight / 2
    // To the rectangle's nearest edge, not its centre: a wide bed is as near as the chest you stand beside.
    val distance = { r: PixelRect ->
        val dx = maxOf(r.x - cx, 0, cx - (r.right - 1))
        val dy = maxOf(r.y - cy, 0, cy - (r.bottom - 1))
        dx * dx + dy * dy
    }
    // Plots have their own reach and verbs (plotInReach).
    val things = (map.interactables + people).filter { it.kind != PLOT && !hidden(it) && it.rect.intersects(reach) }
        .map { thing -> distance(thing.rect) to InReach(verbOf(thing.kind), interactable = thing) }
    val doors = map.doors.filter { it.rect.intersects(reach) }.map { door ->
        val home = door.targetMap.startsWith(HOUSE_MAP_PREFIX)
        distance(door.rect) to InReach(if (home && clock >= SLEEP_AT_DOOR_FROM) Verb.Sleep else Verb.Enter, door = door)
    }
    // Ties go to things before doors, then the map's order; minBy keeps the first of equals.
    return (things + doors).minByOrNull { it.first }?.second
}

/** Maps whose id starts with this are your house (house-1, house-2, ...). */
internal const val HOUSE_MAP_PREFIX = "house-"

private fun verbOf(kind: String): Verb = when (kind) {
    "sleep" -> Verb.Sleep
    "storage" -> Verb.Open
    "cook" -> Verb.Cook
    "workbench" -> Verb.Build
    "shop" -> Verb.Shop
    VILLAGER, NEIGHBOUR -> Verb.Talk
    STALL -> Verb.Stall
    FISH -> Verb.Fish
    TRAPS -> Verb.Traps
    STOP -> Verb.Travel
    ROCK -> Verb.Break
    CART -> Verb.Cart
    CHIEF_DESK -> Verb.Pass
    CAVE -> Verb.Cave
    BLACKSMITH -> Verb.Smelt
    JUNKSHOP -> Verb.Sell
    FUND -> Verb.Fund
    JOBS -> Verb.Jobs
    MARKET_BOARD -> Verb.Board
    CONTEST -> Verb.Talk
    FOOD_CART -> Verb.Snacks
    JEWELER -> Verb.Jeweler
    HALL_OF_FAME -> Verb.Read
    FESTIVAL_STALL -> Verb.Rent
    FIX -> Verb.Fix
    SEARCH -> Verb.Search
    CLEAN_UP -> Verb.CleanUp
    REPAIR -> Verb.Repair
    HAUL -> Verb.Load
    PET -> Verb.Pet
    CHILD_KIND -> Verb.Talk
    COOP, PEN -> Verb.FeedAll
    else -> Verb.Use
}
