package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.model.Weekday
import com.creativegrpcx.cutetownlife.core.render.CharacterFacing
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.isSchoolDay
import kotlin.math.max
import kotlin.math.min

/*
 * The present villagers walk their day (CTL-878): each has a schedule (home, their counter or post, lunch, the plaza in
 * the evening, home at night) that the weather, the rest day (Sunday) and a festival change. They walk between the
 * stops on the map's paths, as the AI neighbours do (CTL-877: [NeighbourPlaces], [findPath], [TILES_PER_WALK_MINUTE]).
 * Pure and deterministic: the same state and clock give the same answer; nothing goes to the engine. The times are the
 * PO's stand-ins where the design doc is silent (its NPC schedules name the places, not the minutes).
 */

/** Where a villager can be during their day; [dest] is how they get there (shared with the neighbours' places). */
enum class Haunt(
    internal val dest: Dest,
    val work: Boolean = false,
    val counter: Counter? = null,
    /** In a room: the room's spawn they stand on (CTL-922: Rosa at `chief`), instead of a free tile. */
    val roomSpawn: String? = null,
) {
    HOME(Dest("home", "home", hidden = true)),
    MARKET(Dest("market", "the market", "market-door", room = "market"), work = true, Counter.WHOLESALE_MARKET),
    HARDWARE(
        Dest("hardware", "the Hardware Store", "hardware-door", room = "hardware-store"),
        work = true,
        Counter.HARDWARE_STORE,
    ),
    COOPERATIVE(
        Dest("cooperative", "the cooperative", "coop-door", room = "cooperative"),
        work = true,
        Counter.COOP_BANK,
    ),
    EATERY_COUNTER(Dest("eatery-counter", "the eatery", "eatery-door", room = "eatery"), work = true, Counter.EATERY),
    FORGE(Dest("forge", "the forge", "ramon"), work = true),
    JUNKSHOP(Dest("junkshop", "the junkshop", "joel"), work = true),

    /** Grandma Pilar's post beside the fountain (she minds the plaza and the chapel's flowers). */
    FOUNTAIN(Dest("fountain", "the fountain", "pilar"), work = true),

    /** The evening gathering around the fountain (the same spot; each villager on a tile of their own). */
    PLAZA(Dest("plaza", "the plaza", "pilar")),
    EATERY(Dest("eatery", "the eatery", "eatery-door", room = "eatery")),
    HALL(Dest("hall", "the Village Hall", "hall-door", room = "village-hall")),

    // CTL-897: the romance candidates' posts. None keeps a counter, so they are never behind one.

    /** Dante's post outside the Hardware Store. */
    DANTE_POST(Dest("dante-post", "outside the Hardware Store", "dante"), work = true),

    /** Ivy's health desk, beside the Village Hall's door. */
    IVY_POST(Dest("ivy-post", "the health desk", "ivy"), work = true),

    /** Celine's bread stand by the market stalls on the plaza. */
    CELINE_POST(Dest("celine-post", "the bread stand", "celine"), work = true),

    /** Paolo's post beside the Library. */
    LIBRARY(Dest("library", "the Library", "library"), work = true),

    /** Raf's post at the bridge's foot. */
    BRIDGE(Dest("bridge", "the bridge", "bridge"), work = true),

    /** A visit to the market room (Mika's afternoon): no counter, drawn on the room's free tiles like lunch. */
    MARKET_HALL(Dest("market", "the market", "market-door", room = "market")),

    // CTL-922: the last seven villagers' posts. None keeps a counter.

    /** Rosa at the Chief's desk in the Village Hall: drawn at the room's `chief` spawn, not on its free tiles. */
    CHIEF(Dest("chief", "the Village Hall", "hall-door", room = "village-hall"), work = true, roomSpawn = "chief"),

    /** Lita's post beside Ivy's health desk. */
    LITA_POST(Dest("lita-post", "the health desk", "lita"), work = true),

    /** Tomas's night watch on the plaza's south side: work, so rain doesn't move it. */
    WATCH(Dest("watch", "the night watch", "tomas"), work = true),

    /** Joy at the School's door on school days. */
    JOY_POST(Dest("joy-post", "the School", "joy"), work = true),

    /** The Playground: the place's nearest walkable tile. */
    PLAYGROUND(Dest("playground", "the Playground", place = "Playground")),
    ;

    /** Outdoors: the weather moves this stop indoors. */
    val outdoors: Boolean get() = dest.room == null && !dest.hidden

    /** Where this stop goes on a wet day: the plaza to the eatery, Pilar's post into the Village Hall. */
    val indoors: Haunt
        get() = when (this) {
            PLAZA -> EATERY
            FOUNTAIN -> HALL
            else -> this
        }
}

/** One stop of a villager's day: from [at] they are at [haunt]; [arriveBy] means they leave early enough to be there at [at]. */
data class ScheduleStop(val at: Clock, val haunt: Haunt, val arriveBy: Boolean = false)

/**
 * The kind of day a schedule is for: the weather and the calendar decide it ([dayKind]). [schoolDay] (CTL-922, Joy's
 * day): core:sim's [isSchoolDay], Monday to Friday and never a festival.
 */
data class DayKind(
    val restDay: Boolean,
    val wet: Boolean,
    val festival: Boolean,
    val schoolDay: Boolean = !restDay && !festival,
)

/**
 * The day [state] is on: Sunday is the rest day; rain or a storm today is wet; a festival day (the calendar's, only with
 * economy events on, as the Calendar app shows it) follows the festival; a school day is CTL-918's.
 */
fun GameState.dayKind(date: GameDate = this.date): DayKind = DayKind(
    restDay = date.weekday == Weekday.SUNDAY,
    wet = weather == Weather.RAIN || stormToday != null,
    festival = tunables.economyEvents != EventFrequency.OFF && Calendar.festivalOn(date) != null,
    schoolDay = isSchoolDay(date),
)

/** The villagers who walk their day, in the order they take spots (the first at a spot gets the spawn itself). */
val SCHEDULED_VILLAGERS: List<String> = listOf(
    "pilar",
    "teddy",
    "rudy",
    "carmen",
    "mel",
    "ramon",
    "joel",
    // CTL-897: the romance candidates, in roster order
    "dante",
    "ivy",
    "paolo",
    "celine",
    "raf",
    "mika",
    // CTL-922: the last seven, in roster order
    "rosa",
    "ben",
    "lita",
    "tomas",
    "iris",
    "joy",
    "nora",
)

/** When a festival's gathering starts on the plaza (sprint 9's festival plaza is dressed from 12:00). */
val FESTIVAL_FROM: Clock = Clock.at(12, 0)

/** How late the plaza stays full on a festival day. */
val FESTIVAL_UNTIL: Clock = Clock.at(21, 0)

private fun stop(hour: Int, minute: Int, haunt: Haunt, arriveBy: Boolean = false) =
    ScheduleStop(Clock.at(hour, minute), haunt, arriveBy)

/**
 * [id]'s plain day (no weather, no festival), the first stop at 05:00. Work starts are [ScheduleStop.arriveBy]
 * the engine's opening time, so the counter is staffed whenever the engine trades (outside lunch). [schoolDay] matters
 * only to Joy (CTL-922). Null for a villager with no schedule.
 */
fun baseSchedule(id: String, restDay: Boolean, schoolDay: Boolean = !restDay): List<ScheduleStop>? = when (id) {
    // Chapel caretaker: the fountain 07:00-17:00 with lunch; Sunday afternoons at home.
    "pilar" -> if (restDay) {
        listOf(
            stop(5, 0, Haunt.HOME),
            stop(7, 0, Haunt.FOUNTAIN, arriveBy = true),
            stop(12, 0, Haunt.EATERY),
            stop(13, 0, Haunt.HOME),
        )
    } else {
        listOf(
            stop(5, 0, Haunt.HOME),
            stop(7, 0, Haunt.FOUNTAIN, arriveBy = true),
            stop(12, 0, Haunt.EATERY),
            stop(13, 0, Haunt.FOUNTAIN),
            stop(17, 0, Haunt.HOME),
        )
    }

    // Hardware Store 08:00-18:00, lunch 12:00-13:00; Sunday's early gathering at the plaza first.
    "teddy" -> sundayMorning(restDay) + listOf(
        stop(8, 0, Haunt.HARDWARE, arriveBy = true),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.HARDWARE),
        stop(18, 0, Haunt.PLAZA),
        stop(20, 0, Haunt.HOME),
    )

    // The market from 05:00 to 10:00 (up at four), the plaza, lunch, a nap; Sunday he rests at home until four.
    "rudy" -> if (restDay) {
        listOf(
            stop(5, 0, Haunt.MARKET),
            stop(10, 0, Haunt.HOME),
            stop(16, 0, Haunt.PLAZA),
            stop(19, 0, Haunt.HOME),
        )
    } else {
        listOf(
            stop(5, 0, Haunt.MARKET),
            stop(10, 0, Haunt.PLAZA),
            stop(12, 0, Haunt.EATERY),
            stop(13, 0, Haunt.HOME),
            stop(17, 0, Haunt.PLAZA),
            stop(19, 0, Haunt.HOME),
        )
    }

    // The cooperative 08:00-17:00, lunch 13:00-14:00 (after Teddy's, so one counter is shut at a time).
    "carmen" -> sundayMorning(restDay) + listOf(
        stop(8, 0, Haunt.COOPERATIVE, arriveBy = true),
        stop(13, 0, Haunt.EATERY),
        stop(14, 0, Haunt.COOPERATIVE),
        stop(17, 0, Haunt.PLAZA),
        stop(19, 0, Haunt.HOME),
    )

    // The eatery 06:00-21:00 every day: Mel eats at her own counter.
    "mel" -> listOf(
        stop(5, 0, Haunt.HOME),
        stop(6, 0, Haunt.EATERY_COUNTER, arriveBy = true),
        stop(21, 0, Haunt.HOME),
    )

    // The forge 08:00-17:00, lunch 12:00-13:00.
    "ramon" -> sundayMorning(restDay) + listOf(
        stop(8, 0, Haunt.FORGE, arriveBy = true),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.FORGE),
        stop(17, 0, Haunt.PLAZA),
        stop(19, 0, Haunt.HOME),
    )

    // The junkshop 08:00-17:00, lunch 13:00-14:00; he stays on the plaza late (he hears every rumour there).
    "joel" -> sundayMorning(restDay) + listOf(
        stop(8, 0, Haunt.JUNKSHOP, arriveBy = true),
        stop(13, 0, Haunt.EATERY),
        stop(14, 0, Haunt.JUNKSHOP),
        stop(17, 0, Haunt.PLAZA),
        stop(20, 0, Haunt.HOME),
    )

    // Dante builds for Teddy: outside the Hardware Store 08:00-16:00, lunch 12:00-13:00, then the plaza.
    "dante" -> sundayMorning(restDay) + listOf(
        stop(8, 0, Haunt.DANTE_POST, arriveBy = true),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.DANTE_POST),
        stop(16, 0, Haunt.PLAZA),
        stop(20, 0, Haunt.HOME),
    )

    // Ivy's health desk at the Village Hall 08:00-17:00, lunch 12:00-13:00.
    "ivy" -> sundayMorning(restDay) + listOf(
        stop(8, 0, Haunt.IVY_POST, arriveBy = true),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.IVY_POST),
        stop(17, 0, Haunt.PLAZA),
        stop(20, 0, Haunt.HOME),
    )

    // Paolo at the Library 09:00-15:00, lunch 12:00-13:00.
    "paolo" -> sundayMorning(restDay) + listOf(
        stop(9, 0, Haunt.LIBRARY, arriveBy = true),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.LIBRARY),
        stop(15, 0, Haunt.PLAZA),
        stop(20, 0, Haunt.HOME),
    )

    // Celine's morning bread at the plaza stand from 06:00 (08:00 after Sunday's gathering), lunch, then home.
    "celine" -> sundayMorning(restDay) + listOf(
        stop(if (restDay) 8 else 6, 0, Haunt.CELINE_POST, arriveBy = true),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.HOME),
    )

    // Raf at the bridge from 06:00 (08:00 on Sunday), lunch, back to the bridge, the plaza at six.
    "raf" -> sundayMorning(restDay) + listOf(
        stop(if (restDay) 8 else 6, 0, Haunt.BRIDGE, arriveBy = true),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.BRIDGE),
        stop(18, 0, Haunt.PLAZA),
        stop(20, 0, Haunt.HOME),
    )

    // Mika wanders: the plaza, the Village Hall, lunch, the hall again, a look at the market, the plaza.
    "mika" -> sundayMorning(restDay) + listOf(
        stop(9, 0, Haunt.PLAZA, arriveBy = true),
        stop(11, 0, Haunt.HALL),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.HALL),
        stop(14, 0, Haunt.MARKET_HALL),
        stop(16, 0, Haunt.PLAZA),
        stop(20, 0, Haunt.HOME),
    )

    // CTL-922: Rosa, the Chief, at her desk in the Village Hall 08:00-17:00, lunch 12:00-13:00, then the plaza.
    "rosa" -> sundayMorning(restDay) + listOf(
        stop(8, 0, Haunt.CHIEF, arriveBy = true),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.CHIEF),
        stop(17, 0, Haunt.PLAZA),
        stop(20, 0, Haunt.HOME),
    )

    // Ben, the councilor: the Village Hall in the morning, lunch, the market committee, the plaza until late.
    "ben" -> sundayMorning(restDay) + listOf(
        stop(9, 0, Haunt.HALL, arriveBy = true),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.MARKET_HALL),
        stop(16, 0, Haunt.PLAZA),
        stop(21, 0, Haunt.HOME),
    )

    // Lita beside Ivy's health desk 08:00-15:00, lunch 12:00-13:00, then the plaza.
    "lita" -> sundayMorning(restDay) + listOf(
        stop(8, 0, Haunt.LITA_POST, arriveBy = true),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.LITA_POST),
        stop(15, 0, Haunt.PLAZA),
        stop(19, 0, Haunt.HOME),
    )

    // Tomas, the night watchman, sleeps by day: supper at the eatery, then his post until the day's end, every day.
    "tomas" -> listOf(
        stop(5, 0, Haunt.HOME),
        stop(17, 0, Haunt.EATERY),
        stop(18, 0, Haunt.WATCH, arriveBy = true),
    )

    // Iris at the Library 08:00-17:00 (beside Paolo), lunch 12:00-13:00, the plaza, home at seven.
    "iris" -> sundayMorning(restDay) + listOf(
        stop(8, 0, Haunt.LIBRARY, arriveBy = true),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.LIBRARY),
        stop(17, 0, Haunt.PLAZA),
        stop(19, 0, Haunt.HOME),
    )

    // Joy, the teacher: the School's door 07:30-15:00 on school days (else the plaza from nine), lunch, the Playground.
    "joy" -> if (schoolDay) {
        listOf(
            stop(5, 0, Haunt.HOME),
            stop(7, 30, Haunt.JOY_POST, arriveBy = true),
            stop(12, 0, Haunt.EATERY),
            stop(13, 0, Haunt.JOY_POST),
            stop(15, 0, Haunt.PLAYGROUND),
            stop(17, 0, Haunt.PLAZA),
            stop(19, 0, Haunt.HOME),
        )
    } else {
        sundayMorning(restDay) + listOf(
            stop(9, 0, Haunt.PLAZA, arriveBy = true),
            stop(12, 0, Haunt.EATERY),
            stop(13, 0, Haunt.PLAZA),
            stop(15, 0, Haunt.PLAYGROUND),
            stop(17, 0, Haunt.PLAZA),
            stop(19, 0, Haunt.HOME),
        )
    }

    // Nora goes about: the Village Hall, the plaza, lunch, the plaza, the market room, supper at the eatery.
    "nora" -> sundayMorning(restDay) + listOf(
        stop(9, 0, Haunt.HALL, arriveBy = true),
        stop(11, 0, Haunt.PLAZA),
        stop(12, 0, Haunt.EATERY),
        stop(13, 0, Haunt.PLAZA),
        stop(14, 0, Haunt.MARKET_HALL),
        stop(17, 0, Haunt.EATERY),
        stop(20, 0, Haunt.HOME),
    )

    else -> null
}

/** Home, and on Sunday the early gathering on the plaza (07:00) before work: the chapel's stand-in (no chapel yet). */
private fun sundayMorning(restDay: Boolean): List<ScheduleStop> = if (restDay) {
    listOf(stop(5, 0, Haunt.HOME), stop(7, 0, Haunt.PLAZA, arriveBy = true))
} else {
    listOf(stop(5, 0, Haunt.HOME))
}

/**
 * [villagerId]'s day of [kind]: the [baseSchedule], then on a festival day every stop from [FESTIVAL_FROM] that isn't
 * work is the plaza and nobody goes home before [FESTIVAL_UNTIL] (rain or not); else on a wet day the outdoor stops move
 * indoors ([Haunt.indoors]). Stops in a row at the same place merge. Null for a villager with no schedule.
 */
fun scheduleOf(villagerId: String, kind: DayKind): List<ScheduleStop>? {
    val base = baseSchedule(villagerId, kind.restDay, kind.schoolDay) ?: return null
    val changed = if (kind.festival) {
        // Every stop but the day's last (home for the night) that isn't work is the plaza from noon on.
        val festive = base.dropLast(1).map { s ->
            if (s.at >= FESTIVAL_FROM && !s.haunt.work) s.copy(haunt = Haunt.PLAZA) else s
        }
        // The last stop home moves to the festival's end; a day that ends at work (Mel) keeps its hours.
        val last = base.last()
        if (last.haunt == Haunt.HOME && last.at < FESTIVAL_UNTIL) {
            val joined = if (festive.lastOrNull()?.haunt?.work == true) {
                festive + ScheduleStop(last.at, Haunt.PLAZA)
            } else {
                festive
            }
            joined + ScheduleStop(FESTIVAL_UNTIL, Haunt.HOME)
        } else {
            festive + last
        }
    } else if (kind.wet) {
        base.map { if (it.haunt.outdoors) it.copy(haunt = it.haunt.indoors) else it }
    } else {
        base
    }
    return changed.fold(emptyList()) { acc, s -> if (acc.lastOrNull()?.haunt == s.haunt) acc else acc + s }
}

/**
 * A villager at a clock: [haunt] is where they are (the place they head for while [walking]), [until] when they leave it
 * (null: for the rest of the day); [mapId] the map they are drawn on (the village outdoors or walking, a building's
 * map inside), null at home; [at] their feet on the map being shown (null when that isn't [mapId]); [facing] the way
 * they look. [atCounter] is true while they stand behind their counter (the counter works only then).
 */
data class VillagerUi(
    val villagerId: String,
    val name: String,
    val haunt: Haunt,
    val until: Clock?,
    val walking: Boolean,
    val mapId: String?,
    val at: PixelPoint?,
    val facing: CharacterFacing,
) {
    val atCounter: Boolean get() = !walking && haunt.counter != null
}

/** Where a villager's walk stands: the leg under way and how far along it is. */
private class VillagerResolved(
    val haunt: Haunt,
    val until: Int?,
    val tile: Tile?,
    val from: Tile?,
    val walk: Pair<List<Tile>, Double>?,
)

/**
 * [villagerId]'s home: their own `home-<id>` spawn, or, once they moved in with the player ([spouse], CTL-904), the
 * player's house door (they walk to it and go in: hidden, as at any home).
 */
private fun homeDest(villagerId: String, spouse: Boolean = false) =
    Dest("home", "home", if (spouse) SPOUSE_HOME_SPAWN else "home-$villagerId", hidden = true)

/** The village spawn where the player's house door is: a spouse who moved in goes home to it (CTL-904). */
internal const val SPOUSE_HOME_SPAWN = "house-door"

private fun destOf(villagerId: String, haunt: Haunt, spouse: Boolean = false) =
    if (haunt == Haunt.HOME) homeDest(villagerId, spouse) else haunt.dest

private fun resolveDay(
    places: NeighbourPlaces,
    villagerId: String,
    stops: List<ScheduleStop>,
    rank: (Dest) -> Int,
    minutes: Int,
    spouse: Boolean = false,
): VillagerResolved {
    fun tile(haunt: Haunt): Tile? {
        val dest = destOf(villagerId, haunt, spouse)
        return places.tileOf(dest, if (dest.hidden || dest.room != null) 0 else rank(dest))
    }
    var place = stops.first().haunt
    var free = 0.0
    for (s in stops.drop(1)) {
        val start = tile(place)
        val goal = tile(s.haunt)
        val path = if (start != null && goal != null) places.path(start, goal) else null
        val walk = (path?.size ?: 0).toDouble() / TILES_PER_WALK_MINUTE
        val depart = max(if (s.arriveBy) s.at.minutes - walk else s.at.minutes.toDouble(), free)
        if (minutes < depart) return VillagerResolved(place, depart.toInt(), start, null, null)
        val arrives = depart + walk
        if (path != null && path.isNotEmpty() && minutes < arrives) {
            return VillagerResolved(s.haunt, null, null, start, path to ((minutes - depart) / walk))
        }
        place = s.haunt
        free = arrives
    }
    return VillagerResolved(place, null, tile(place), null, null)
}

/** The centre of [tile] on [map], in map px. */
private fun centreOf(map: TiledMap, tile: Tile) =
    PixelPoint(tile.x * map.tileWidth + map.tileWidth / 2, tile.y * map.tileHeight + map.tileHeight / 2)

/**
 * Every scheduled villager of [state] at [clock] ([SCHEDULED_VILLAGERS], in that order): where they are, whether they
 * walk, and until when. [places] is the village; [current] and [currentGrid] the map being shown, the only one
 * [VillagerUi.at] is set for. Indoors (not behind a counter) they stand on the room's free tiles, from the far end of
 * the ones the neighbours take first. [spouse] (CTL-904): the villager who moved in with the player; their home is the
 * player's house door. A place the map lacks (a home spawn, the fountain) means no walk to or from it:
 * they are there at once. Deterministic.
 */
fun villagersAt(
    state: GameState,
    places: NeighbourPlaces,
    current: TiledMap,
    currentGrid: CollisionGrid,
    clock: Clock,
    spouse: String? = null,
): List<VillagerUi> {
    val kind = state.dayKind()
    val days = SCHEDULED_VILLAGERS.mapNotNull { id ->
        val villager = Roster.byId(id) ?: return@mapNotNull null
        val stops = scheduleOf(id, kind) ?: return@mapNotNull null
        villager to stops
    }

    // A villager's rank among those whose day ever uses the same spot (the first gets the spot itself).
    fun rankOf(index: Int, dest: Dest): Int = (0 until index).count { other ->
        days[other].second.any {
            destOf(days[other].first.id, it.haunt, days[other].first.id == spouse).spotKey == dest.spotKey
        }
    }
    val village = places.village
    return days.mapIndexed { index, (villager, stops) ->
        val r = resolveDay(places, villager.id, stops, { rankOf(index, it) }, clock.minutes, villager.id == spouse)
        val dest = destOf(villager.id, r.haunt, villager.id == spouse)
        var mapId: String? = null
        var point: PixelPoint? = null
        var facing = CharacterFacing.Down
        when {
            r.walk != null -> {
                mapId = village.id
                val (path, fraction) = r.walk
                val tiles = listOf(checkNotNull(r.from)) + path
                val scaled = fraction.coerceIn(0.0, 1.0) * path.size
                val i = min(scaled.toInt(), path.size - 1)
                val a = centreOf(village, tiles[i])
                val b = centreOf(village, tiles[i + 1])
                val local = scaled - i
                if (current.id == village.id) {
                    point = PixelPoint(
                        (a.x + (b.x - a.x) * local).toInt(),
                        (a.y + (b.y - a.y) * local).toInt(),
                    )
                }
                facing = when {
                    b.x > a.x -> CharacterFacing.Right
                    b.x < a.x -> CharacterFacing.Left
                    b.y < a.y -> CharacterFacing.Up
                    else -> CharacterFacing.Down
                }
            }

            dest.hidden -> Unit

            dest.room != null -> {
                mapId = dest.room
                // Behind a counter they are drawn by [clerksOn] at the clerk's spawn; at a room spawn there (Rosa at
                // the Chief's desk, CTL-922); elsewhere in the room on its free tiles.
                val roomSpawn = r.haunt.roomSpawn?.let { current.spawns[it] }
                if (current.id == dest.room && roomSpawn != null) {
                    point = roomSpawn
                } else if (current.id == dest.room && r.haunt.counter == null) {
                    val spots = places.spotsIn(current, currentGrid)
                    val ranked = (0 until index).count { other ->
                        val o = days[other]
                        val there = resolveDay(
                            places,
                            o.first.id,
                            o.second,
                            { rankOf(other, it) },
                            clock.minutes,
                            o.first.id == spouse,
                        )
                        there.walk == null && there.haunt == r.haunt
                    }
                    spots.getOrNull(spots.size - 1 - ranked % max(spots.size, 1))?.let { point = centreOf(current, it) }
                }
            }

            else -> if (r.tile != null) {
                mapId = village.id
                // On the place's own spawn tile they stand on the spawn itself (as before CTL-878), else a tile's centre.
                val spawn = dest.spawn?.let { village.spawns[it] }?.takeIf { village.tileAt(it) == r.tile }
                if (current.id == village.id) point = spawn ?: centreOf(village, r.tile)
            }
        }
        VillagerUi(
            villagerId = villager.id,
            name = villager.name,
            haunt = r.haunt,
            until = r.until?.let { Clock(it.coerceIn(0, Clock.DAY_LENGTH)) },
            walking = r.walk != null,
            mapId = mapId,
            at = point,
            facing = facing,
        )
    }
}

/** The person who runs [counter] among [villagers], if they walk a schedule. */
internal fun List<VillagerUi>.keeperOf(counter: Counter): VillagerUi? {
    val id = shopkeeper(counter).villagerId
    return firstOrNull { it.villagerId == id }
}

/**
 * Where [who] is, for a closed counter's toast (CTL-878): "Teddy is at the eatery until 13:00.", "Teddy is on the way
 * to the plaza.", "Teddy has gone home for the day." (no time when they stay for the rest of the day).
 */
fun whereabouts(who: VillagerUi): String = when {
    who.walking && who.haunt == Haunt.HOME -> "${who.name} is on the way home."

    who.walking -> "${who.name} is on the way to ${who.haunt.dest.label}."

    who.haunt == Haunt.HOME -> if (who.until != null) {
        "${who.name} is at home until ${who.until}."
    } else {
        "${who.name} has gone home for the day."
    }

    else -> "${who.name} is at ${who.haunt.dest.label}" + (who.until?.let { " until $it." } ?: ".")
}

/**
 * Whether [counter] can be used at [clock] by the player (CTL-878): the engine's hours ([closed]) and its keeper behind
 * it. Inside the hours with the keeper away (lunch, on the way): Closed and where they are. Outside them the closed
 * line, and where the keeper is when they are out in the village.
 */
fun GameState.closedWith(counter: Counter, clock: Clock, villagers: List<VillagerUi>): Blocked? {
    val keeper = villagers.keeperOf(counter)
    val shut = closed(counter, clock)
    if (shut != null) {
        val where = keeper?.takeIf { it.haunt != Haunt.HOME && !it.atCounter }?.let(::whereabouts)
        return if (where == null) shut else shut.copy(detail = "${shut.detail} $where")
    }
    // Carmen minds both cooperative counters: at either one she is behind both.
    if (keeper == null || keeper.atCounter) return null
    return Blocked("Closed", whereabouts(keeper))
}

/** Why a post (the forge's Ramon, the junkshop's Joel) is shut while its keeper is away, or null when they are there. */
internal fun List<VillagerUi>.postAway(villagerId: String, post: Haunt): Blocked? {
    val who = firstOrNull { it.villagerId == villagerId } ?: return null
    if (!who.walking && who.haunt == post) return null
    return Blocked("Closed", whereabouts(who))
}

/**
 * [this] post's button with its keeper's schedule (CTL-878): inside the engine's hours Closed while [villagerId] is away
 * from [post]; outside them the engine's closed line, and where they are when they are out in the village.
 */
internal fun InReach.awayFrom(villagers: List<VillagerUi>, villagerId: String, post: Haunt): InReach {
    val shut = blocked
    if (shut != null) {
        val who = villagers.firstOrNull { it.villagerId == villagerId }
            ?.takeIf { it.haunt != Haunt.HOME && (it.walking || it.haunt != post) }
            ?: return this
        return copy(blocked = shut.copy(detail = "${shut.detail} ${whereabouts(who)}"))
    }
    return copy(blocked = villagers.postAway(villagerId, post))
}
