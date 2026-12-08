package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.model.Weekday
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.ROMANCE_POST_UNTIL
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CTL-878: the present villagers walk their day on the real village-v1.tmj and rooms. Per villager over a weekday, a
 * rest day (Sunday) and a rainy day: where they are at each hour; the counters staffed whenever the engine trades but
 * for lunch; walks that never jump; the plaza at 18:00; the festival day; and what a closed counter says.
 */
class SchedulesTest {
    private val village = RealMaps.map("village-v1")
    private val villageGrid = RealMaps.grid(village)
    private val places = NeighbourPlaces(village, villageGrid)
    private val rooms = mutableMapOf<String, TiledMap>()

    private fun room(id: String) = rooms.getOrPut(id) { RealMaps.map(id) }

    private val monday: GameState = GameState.newSolo(seed = 3, role = Role.FARMER).copy(date = GameDate(1))
    private val sunday = monday.copy(date = GameDate(7))
    private val rainy = monday.copy(weather = Weather.RAIN)

    private fun all(state: GameState, clock: Clock, current: TiledMap = village) =
        villagersAt(state, places, current, RealMaps.grid(current), clock)

    private fun one(state: GameState, id: String, clock: Clock, current: TiledMap = village) =
        all(state, clock, current).first { it.villagerId == id }

    /** Where [id] is at each of [hours] (whole hours, or "hh:mm"), as [Haunt]s; walking counts as the place ahead. */
    private fun dayOf(state: GameState, id: String, vararg hours: String): List<Haunt> = hours.map { h ->
        val (hh, mm) = h.split(":").map { it.toInt() }
        one(state, id, Clock.at(hh, mm)).also { assertTrue(!it.walking, "$id at $h is still walking") }.haunt
    }

    private val times = arrayOf("6:00", "9:00", "12:30", "15:00", "18:30", "22:00")

    @Test
    fun theDaysAreAWeekdayARestDayAndARainyDay() {
        assertEquals(Weekday.MONDAY, monday.date.weekday)
        assertEquals(DayKind(restDay = false, wet = false, festival = false), monday.dayKind())
        assertEquals(Weekday.SUNDAY, sunday.date.weekday)
        assertEquals(DayKind(restDay = true, wet = false, festival = false), sunday.dayKind())
        assertEquals(DayKind(restDay = false, wet = true, festival = false), rainy.dayKind())
    }

    @Test
    fun pilarsDay() {
        assertEquals(
            listOf(Haunt.HOME, Haunt.FOUNTAIN, Haunt.EATERY, Haunt.FOUNTAIN, Haunt.HOME, Haunt.HOME),
            dayOf(monday, "pilar", *times),
        )
        // Sunday afternoon at home; rain moves her post into the Village Hall.
        assertEquals(
            listOf(Haunt.HOME, Haunt.FOUNTAIN, Haunt.EATERY, Haunt.HOME, Haunt.HOME, Haunt.HOME),
            dayOf(sunday, "pilar", *times),
        )
        assertEquals(
            listOf(Haunt.HOME, Haunt.HALL, Haunt.EATERY, Haunt.HALL, Haunt.HOME, Haunt.HOME),
            dayOf(rainy, "pilar", *times),
        )
    }

    @Test
    fun teddysDay() {
        assertEquals(
            listOf(Haunt.HOME, Haunt.HARDWARE, Haunt.EATERY, Haunt.HARDWARE, Haunt.PLAZA, Haunt.HOME),
            dayOf(monday, "teddy", *times),
        )
        assertEquals(Haunt.PLAZA, one(sunday, "teddy", Clock.at(7, 15)).haunt, "Sunday's early gathering")
        assertEquals(Haunt.HOME, one(monday, "teddy", Clock.at(7, 15)).haunt)
        assertEquals(
            listOf(Haunt.HOME, Haunt.HARDWARE, Haunt.EATERY, Haunt.HARDWARE, Haunt.EATERY, Haunt.HOME),
            dayOf(rainy, "teddy", *times),
        )
    }

    @Test
    fun rudysDay() {
        assertEquals(
            listOf(Haunt.MARKET, Haunt.MARKET, Haunt.EATERY, Haunt.HOME, Haunt.PLAZA, Haunt.HOME),
            dayOf(monday, "rudy", *times),
        )
        assertEquals(
            listOf(Haunt.MARKET, Haunt.MARKET, Haunt.HOME, Haunt.HOME, Haunt.PLAZA, Haunt.HOME),
            dayOf(sunday, "rudy", *times),
        )
        assertEquals(Haunt.EATERY, one(rainy, "rudy", Clock.at(11, 0)).haunt, "the plaza moves indoors")
        assertEquals(Haunt.EATERY, one(rainy, "rudy", Clock.at(18, 0)).haunt)
    }

    @Test
    fun carmensDay() {
        assertEquals(
            listOf(Haunt.HOME, Haunt.COOPERATIVE, Haunt.COOPERATIVE, Haunt.COOPERATIVE, Haunt.PLAZA, Haunt.HOME),
            dayOf(monday, "carmen", *times),
        )
        assertEquals(Haunt.EATERY, one(monday, "carmen", Clock.at(13, 30)).haunt, "lunch after Teddy's")
        assertEquals(Haunt.PLAZA, one(sunday, "carmen", Clock.at(7, 15)).haunt)
        assertEquals(Haunt.EATERY, one(rainy, "carmen", Clock.at(18, 0)).haunt)
    }

    @Test
    fun melsDay() {
        val day =
            listOf(
                Haunt.EATERY_COUNTER,
                Haunt.EATERY_COUNTER,
                Haunt.EATERY_COUNTER,
                Haunt.EATERY_COUNTER,
                Haunt.EATERY_COUNTER,
                Haunt.HOME,
            )
        assertEquals(day, dayOf(monday, "mel", *times))
        assertEquals(day, dayOf(sunday, "mel", *times), "the eatery never rests")
        assertEquals(day, dayOf(rainy, "mel", *times))
        assertEquals(Haunt.HOME, one(monday, "mel", Clock.at(5, 10)).haunt)
    }

    @Test
    fun ramonsAndJoelsDays() {
        assertEquals(
            listOf(Haunt.HOME, Haunt.FORGE, Haunt.EATERY, Haunt.FORGE, Haunt.PLAZA, Haunt.HOME),
            dayOf(monday, "ramon", *times),
        )
        assertEquals(
            listOf(Haunt.HOME, Haunt.JUNKSHOP, Haunt.JUNKSHOP, Haunt.JUNKSHOP, Haunt.PLAZA, Haunt.HOME),
            dayOf(monday, "joel", *times),
        )
        assertEquals(Haunt.EATERY, one(monday, "joel", Clock.at(13, 30)).haunt)
        assertEquals(Haunt.PLAZA, one(monday, "joel", Clock.at(19, 30)).haunt, "Joel stays late on the plaza")
        assertEquals(Haunt.PLAZA, one(sunday, "ramon", Clock.at(7, 15)).haunt)
        // Their work is under a roof: rain moves only the plaza indoors.
        assertEquals(Haunt.FORGE, one(rainy, "ramon", Clock.at(9, 0)).haunt)
        assertEquals(Haunt.EATERY, one(rainy, "joel", Clock.at(18, 0)).haunt)
    }

    private val romance = listOf("dante", "ivy", "paolo", "celine", "raf", "mika")

    /** CTL-897: the six walk after the seven, in the roster's order. */
    @Test
    fun theSixRomanceCandidatesWalkAfterTheSeven() {
        assertEquals(romance, SCHEDULED_VILLAGERS.subList(7, 13))
        assertEquals(SCHEDULED_VILLAGERS.size, all(monday, Clock.at(10, 0)).size)
    }

    /** Every stop of the six's days (all day kinds) has its spawn on the real map and a path from the one before. */
    @Test
    fun theSixSchedulesAreReachableOnTheRealMap() {
        val kinds = listOf(
            DayKind(restDay = false, wet = false, festival = false),
            DayKind(restDay = true, wet = false, festival = false),
            DayKind(restDay = false, wet = true, festival = false),
            DayKind(restDay = false, wet = false, festival = true),
        )
        for (id in romance) {
            assertNotNull(village.spawns["home-$id"], "home-$id")
            for (kind in kinds) {
                val stops = assertNotNull(scheduleOf(id, kind), id)
                var from: Tile? = null
                for (s in stops) {
                    val dest = if (s.haunt ==
                        Haunt.HOME
                    ) {
                        Dest("home", "home", "home-$id", hidden = true)
                    } else {
                        s.haunt.dest
                    }
                    val spawn = checkNotNull(dest.spawn) { "$id ${s.haunt} has no spawn" }
                    assertNotNull(village.spawns[spawn], "$id ${s.haunt}: spawn $spawn is on the village map")
                    val tile = assertNotNull(places.tileOf(dest, 0), "$id ${s.haunt}")
                    if (from != null && from != tile) {
                        assertNotNull(places.path(from, tile), "$id: no path to ${s.haunt} on $kind")
                    }
                    from = tile
                }
            }
        }
    }

    @Test
    fun celinesAndMikasDays() {
        // Celine: the bread stand at six, lunch, then home.
        assertEquals(Haunt.CELINE_POST, one(monday, "celine", Clock.at(8, 0)).haunt)
        assertEquals(Haunt.EATERY, one(monday, "celine", Clock.at(12, 30)).haunt)
        assertEquals(Haunt.HOME, one(monday, "celine", Clock.at(15, 0)).haunt)
        assertEquals(Haunt.HOME, one(monday, "celine", Clock.at(5, 30)).haunt)
        // Mika: the plaza, the hall, lunch, the hall, a look at the market, the plaza, home.
        assertEquals(Haunt.PLAZA, one(monday, "mika", Clock.at(10, 0)).haunt)
        assertEquals(Haunt.HALL, one(monday, "mika", Clock.at(11, 30)).haunt)
        assertEquals(Haunt.EATERY, one(monday, "mika", Clock.at(12, 30)).haunt)
        assertEquals(Haunt.MARKET_HALL, one(monday, "mika", Clock.at(15, 0)).haunt)
        assertEquals(Haunt.PLAZA, one(monday, "mika", Clock.at(17, 0)).haunt)
        assertEquals(Haunt.HOME, one(monday, "mika", Clock.at(22, 0)).haunt)
        // Sunday's early gathering, as the others.
        for (id in romance) assertEquals(Haunt.PLAZA, one(sunday, id, Clock.at(7, 15)).haunt, id)
        // Rain moves only the plaza indoors.
        assertEquals(Haunt.DANTE_POST, one(rainy, "dante", Clock.at(9, 0)).haunt)
        assertEquals(Haunt.EATERY, one(rainy, "mika", Clock.at(17, 0)).haunt)
    }

    @Test
    fun noneOfTheSixIsEverBehindACounter() {
        for (state in listOf(monday, sunday, rainy)) {
            for (m in 0 until Clock.DAY_LENGTH step 5) {
                all(state, Clock(m)).filter { it.villagerId in romance }.forEach {
                    assertTrue(!it.atCounter, "${it.villagerId} at $m")
                }
            }
        }
        assertTrue(romance.none { id -> Counter.entries.any { shopkeeper(it).villagerId == id } })
    }

    /** Every counter is staffed whenever the engine trades, every day kind, but in its keeper's lunch hour. */
    @Test
    fun theCountersAreStaffedWheneverTheEngineTradesButAtLunch() {
        val lunch = mapOf(
            Counter.HARDWARE_STORE to (Clock.at(12, 0)..Clock.at(13, 30)),
            Counter.COOP_BANK to (Clock.at(13, 0)..Clock.at(14, 30)),
            Counter.COOP_ANIMALS to (Clock.at(13, 0)..Clock.at(14, 30)),
        )
        for (state in listOf(monday, sunday, rainy)) {
            for (counter in Counter.entries) {
                for (m in 0 until Clock.DAY_LENGTH) {
                    val clock = Clock(m)
                    if (!state.isOpen(counter, clock) || lunch[counter]?.contains(clock) == true) continue
                    val keeper = assertNotNull(all(state, clock).keeperOf(counter))
                    assertTrue(keeper.atCounter, "$counter at $clock on ${state.dayKind()}: ${whereabouts(keeper)}")
                }
            }
        }
        // And the posts: Ramon and Joel stand at them in the engine's hours but lunch.
        val m = monday.tunables.mining
        for (minute in m.blacksmithOpens.minutes until m.blacksmithCloses.minutes) {
            val clock = Clock(minute)
            if (clock >= Clock.at(12, 0) && clock < Clock.at(13, 30)) continue
            assertNull(all(monday, clock).postAway("ramon", Haunt.FORGE), "the forge at $clock")
        }
        for (minute in m.junkshopOpens.minutes until m.junkshopCloses.minutes) {
            val clock = Clock(minute)
            if (clock >= Clock.at(13, 0) && clock < Clock.at(14, 30)) continue
            assertNull(all(monday, clock).postAway("joel", Haunt.JUNKSHOP), "the junkshop at $clock")
        }
    }

    @Test
    fun walksFollowThePathsAndNeverJump() {
        for (state in listOf(monday, sunday, rainy)) {
            for (id in SCHEDULED_VILLAGERS) {
                var last: PixelPoint? = null
                var walked = 0
                for (m in 0 until Clock.DAY_LENGTH) {
                    val v = one(state, id, Clock(m))
                    val at = v.at.takeIf { v.mapId == village.id }
                    if (at != null && last != null) {
                        val tiles = abs(at.x - last.x) / 16 + abs(at.y - last.y) / 16
                        assertTrue(tiles <= TILES_PER_WALK_MINUTE + 1, "$id jumps $tiles tiles at ${Clock(m)}")
                    }
                    if (v.walking) {
                        walked++
                        val tile = village.tileAt(checkNotNull(v.at))
                        assertTrue(villageGrid.isWalkable(tile) || villageGrid.doorAt(tile) != null, "$id on $tile")
                    }
                    last = at
                }
                assertTrue(walked > 0, "$id walks somewhere on ${state.dayKind()}")
            }
        }
    }

    @Test
    fun thePlazaFillsAt1800() {
        // At 18:00 Teddy shuts the store and walks over; the others are already there.
        val six = all(monday, Clock.at(18, 0))
        assertEquals(
            setOf("rudy", "carmen", "ramon", "joel", "dante", "ivy", "paolo", "mika") +
                setOf("rosa", "ben", "lita", "iris", "joy"),
            six.filter { it.haunt == Haunt.PLAZA && !it.walking }.map { it.villagerId }.toSet(),
        )
        assertTrue(
            six.first {
                it.villagerId == "teddy"
            }.let { it.walking && it.haunt == Haunt.PLAZA && it.at != null },
        )
        // CTL-922: Rosa, Ben, Lita, Iris and Joy too; Tomas is at his watch, Nora at supper in the eatery.
        val evening = setOf("teddy", "rudy", "carmen", "ramon", "joel", "dante", "ivy", "paolo", "raf", "mika") +
            setOf("rosa", "ben", "lita", "iris", "joy")
        val folks = all(monday, Clock.at(18, 30))
        val fountain = village.tileAt(village.spawns.getValue("pilar"))
        val there = folks.filter { it.haunt == Haunt.PLAZA && !it.walking }
        assertEquals(
            evening,
            there.map { it.villagerId }.toSet(),
        )
        val tiles = there.map { village.tileAt(checkNotNull(it.at)) }
        assertEquals(tiles.size, tiles.toSet().size, "each on a tile of their own: $tiles")
        tiles.forEach { assertTrue(abs(it.x - fountain.x) + abs(it.y - fountain.y) <= 4, "$it near the fountain") }
        // The screen draws them all as standing villagers, and Tomas at his post.
        assertEquals(evening.size + 1, standingOn(village, folks).size)

        // On a rainy evening they are inside the eatery instead, each on a free tile there.
        val eatery = room("eatery")
        val inside = all(rainy, Clock.at(18, 30), eatery).filter { it.haunt == Haunt.EATERY && it.at != null }
        assertEquals(
            evening + "nora",
            inside.map { it.villagerId }.toSet(),
        )
        assertEquals(inside.size, inside.map { it.at }.toSet().size)
        assertTrue(all(rainy, Clock.at(18, 30)).none { it.haunt == Haunt.PLAZA })
    }

    @Test
    fun aFestivalDayFillsThePlazaUntilNine() {
        val festival = Calendar.festivals.first()
        val day = monday.copy(date = GameDate(festival.day)).copy(weather = Weather.RAIN)
        assertNotNull(Calendar.festivalOn(day.date))
        assertTrue(day.dayKind().festival)
        // Rain or not, the plaza: lunch there, Pilar at her fountain, everyone off work in the evening, home at 21:00.
        assertEquals(Haunt.PLAZA, one(day, "pilar", Clock.at(12, 30)).haunt)
        assertEquals(Haunt.FOUNTAIN, one(day, "pilar", Clock.at(14, 0)).haunt)
        assertEquals(Haunt.PLAZA, one(day, "rudy", Clock.at(14, 0)).haunt)
        assertEquals(Haunt.HARDWARE, one(day, "teddy", Clock.at(14, 0)).haunt, "work keeps its hours")
        for (id in listOf("pilar", "teddy", "rudy", "carmen", "ramon", "joel")) {
            assertEquals(Haunt.PLAZA, one(day, id, Clock.at(20, 0)).haunt, id)
            assertEquals(Haunt.HOME, one(day, id, Clock.at(23, 0)).haunt, id)
        }
        assertEquals(Haunt.EATERY_COUNTER, one(day, "mel", Clock.at(20, 0)).haunt)
    }

    @Test
    fun aClosedCounterSaysWhereItsKeeperIs() {
        val noon = all(monday, Clock.at(12, 30))
        assertEquals(
            Blocked("Closed", "Teddy is at the eatery until 13:00."),
            monday.closedWith(Counter.HARDWARE_STORE, Clock.at(12, 30), noon),
        )
        assertNull(monday.closedWith(Counter.COOP_BANK, Clock.at(12, 30), noon))
        // After hours: the closed line and where the keeper is out in the village; nothing more once home.
        val evening = all(monday, Clock.at(18, 30))
        assertEquals(
            "Teddy: Closed for today. Back at eight! Open 08:00–18:00. Teddy is at the plaza until 20:00.",
            monday.closedWith(Counter.HARDWARE_STORE, Clock.at(18, 30), evening)?.detail,
        )
        val night = all(monday, Clock.at(22, 0))
        assertEquals(
            "Teddy: Closed for today. Back at eight! Open 08:00–18:00.",
            monday.closedWith(Counter.HARDWARE_STORE, Clock.at(22, 0), night)?.detail,
        )
        // On the way back from lunch.
        val walking = (0 until 30).map { all(monday, Clock.at(13, 0) + it) }
            .first { it.keeperOf(Counter.HARDWARE_STORE)?.walking == true }
        assertEquals(
            "Teddy is on the way to the Hardware Store.",
            monday.closedWith(Counter.HARDWARE_STORE, Clock.at(13, 0), walking)?.detail,
        )
    }

    @Test
    fun counterKeepersAreDrawnOnlyBehindTheirCounters() {
        val store = room("hardware-store")
        val atLunch = all(monday, Clock.at(12, 30), store)
        assertTrue(monday.clerksOn(store, Clock.at(12, 30), atLunch).none { it.villagerId == "teddy" })
        val eatery = room("eatery")
        val lunch = monday.clerksOn(eatery, Clock.at(12, 30), all(monday, Clock.at(12, 30), eatery))
        assertEquals(
            setOf("mel", "pilar", "teddy", "rudy", "ramon", "dante", "ivy", "paolo", "celine", "raf", "mika") +
                setOf("rosa", "ben", "lita", "iris", "joy", "nora"),
            lunch.map { it.villagerId }.toSet(),
        )
        assertEquals(1, lunch.count { !it.standing }, "Mel behind her counter, the rest at tables")
        val working = all(monday, Clock.at(9, 0), store)
        assertEquals(listOf("teddy"), monday.clerksOn(store, Clock.at(9, 0), working).map { it.villagerId })
    }

    @Test
    fun theEngineKnowsWhenEachCandidateLeavesTheirPost() {
        // CTL-899: a date needs the partner free of their post; core:sim's ROMANCE_POST_UNTIL must match these days.
        Villagers.ROMANCE.forEach { villager ->
            listOf(false, true).forEach { restDay ->
                val day = assertNotNull(baseSchedule(villager.id, restDay))
                val lastWork = day.indexOfLast { it.haunt.work }
                val leaves = if (lastWork < 0) null else day[lastWork + 1].at
                assertEquals(ROMANCE_POST_UNTIL[villager.id], leaves, "${villager.id} restDay=$restDay")
            }
        }
    }
}
