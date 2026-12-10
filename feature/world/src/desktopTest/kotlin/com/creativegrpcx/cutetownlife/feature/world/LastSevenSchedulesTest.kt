package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.model.Weekday
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.heartScene
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * CTL-922: the last seven villagers (Rosa, Ben, Lita, Tomas, Iris, Joy, Nora) walk their day on the real village-v1.tmj
 * and rooms: every stop reachable, each day as the ticket gives it, Tomas on watch late on a rainy night, Joy at the
 * School door on school days only, and Rosa behind the Chief's desk without taking its button.
 */
class LastSevenSchedulesTest {
    private val village = RealMaps.map("village-v1")
    private val villageGrid = RealMaps.grid(village)
    private val places = NeighbourPlaces(village, villageGrid)
    private val rooms = mutableMapOf<String, TiledMap>()

    private fun room(id: String) = rooms.getOrPut(id) { RealMaps.map(id) }

    private val monday: GameState = GameState.newSolo(seed = 3, role = Role.FARMER).copy(date = GameDate(1))
    private val saturday = monday.copy(date = GameDate(6))
    private val sunday = monday.copy(date = GameDate(7))
    private val rainy = monday.copy(weather = Weather.RAIN)

    private fun all(state: GameState, clock: Clock, current: TiledMap = village) =
        villagersAt(state, places, current, RealMaps.grid(current), clock)

    private fun one(state: GameState, id: String, clock: Clock, current: TiledMap = village) =
        all(state, clock, current).first { it.villagerId == id }

    /** Where [id] is at [hour]:[minute], having arrived (not walking). */
    private fun at(state: GameState, id: String, hour: Int, minute: Int = 0): Haunt =
        one(state, id, Clock.at(hour, minute)).also { assertFalse(it.walking, "$id at $hour:$minute walks") }.haunt

    private val seven = listOf("rosa", "ben", "lita", "tomas", "iris", "joy", "nora")

    @Test
    fun theSevenWalkAfterTheCandidatesInRosterOrder() {
        assertEquals(seven, SCHEDULED_VILLAGERS.drop(13))
        val rosterOrder = Villagers.ALL.map { it.id }.filter { it in seven }
        assertEquals(rosterOrder, seven)
        seven.forEach { assertTrue(assertNotNull(Villagers.byId(it)).present, it) }
        assertEquals(20, all(monday, Clock.at(10, 0)).size)
    }

    @Test
    fun theDayKindKnowsASchoolDay() {
        assertEquals(Weekday.SATURDAY, saturday.date.weekday)
        assertTrue(monday.dayKind().schoolDay)
        assertFalse(saturday.dayKind().schoolDay)
        assertFalse(sunday.dayKind().schoolDay)
        val festival = monday.copy(date = GameDate(Calendar.festivals.first().day))
        assertFalse(festival.dayKind().schoolDay)
    }

    /** Every stop of the seven's days, every day kind: on the map and walkable to from the stop before. */
    @Test
    fun theSevenSchedulesAreReachableOnTheRealMap() {
        val kinds = listOf(
            DayKind(restDay = false, wet = false, festival = false),
            DayKind(restDay = false, wet = false, festival = false, schoolDay = false),
            DayKind(restDay = true, wet = false, festival = false),
            DayKind(restDay = false, wet = true, festival = false),
            DayKind(restDay = false, wet = false, festival = true),
        )
        for (id in seven) {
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
                    dest.spawn?.let {
                        assertNotNull(village.spawns[it], "$id ${s.haunt}: spawn $it on the village map")
                    }
                    dest.place?.let {
                        assertNotNull(village.places[it], "$id ${s.haunt}: place $it on the village map")
                    }
                    dest.room?.let { room(it) }
                    val tile = assertNotNull(places.tileOf(dest, 0), "$id ${s.haunt}")
                    assertTrue(villageGrid.isWalkable(tile) || villageGrid.doorAt(tile) != null, "$id ${s.haunt} $tile")
                    if (from != null && from != tile) {
                        assertNotNull(places.path(from, tile), "$id: no path to ${s.haunt} on $kind")
                    }
                    from = tile
                }
            }
        }
    }

    @Test
    fun rosasDayAtTheChiefsDesk() {
        assertEquals(Haunt.HOME, at(monday, "rosa", 6))
        assertEquals(Haunt.CHIEF, at(monday, "rosa", 8))
        assertEquals(Haunt.EATERY, at(monday, "rosa", 12, 30))
        assertEquals(Haunt.CHIEF, at(monday, "rosa", 15))
        assertEquals(Haunt.PLAZA, at(monday, "rosa", 18))
        assertEquals(Haunt.HOME, at(monday, "rosa", 21))
        assertEquals(Haunt.PLAZA, at(sunday, "rosa", 7, 15), "Sunday's early gathering")

        // In the Village Hall she stands at the room's `chief` spawn, behind the desk.
        val hall = room("village-hall")
        val nine = Clock.at(9, 0)
        val rosa = one(monday, "rosa", nine, hall)
        assertEquals("village-hall", rosa.mapId)
        assertEquals(hall.spawns.getValue("chief"), rosa.at)
        assertFalse(rosa.atCounter)

        // The Chief's desk keeps its button (Permits) from the tile in front of it, Rosa there or not.
        val people = hall.villagerThings(monday.clerksOn(hall, nine, all(monday, nine, hall)))
        assertTrue(people.any { it.villagerId == "rosa" })
        val front = Tile(7, 4)
        assertTrue(RealMaps.grid(hall).isWalkable(front))
        assertEquals(Verb.Pass, inReach(hall, front, nine, people = people)?.verb)
        assertEquals(Verb.Pass, inReach(hall, front, nine)?.verb)
    }

    @Test
    fun bensDay() {
        assertEquals(Haunt.HALL, at(monday, "ben", 10))
        assertEquals(Haunt.EATERY, at(monday, "ben", 12, 30))
        assertEquals(Haunt.MARKET_HALL, at(monday, "ben", 14))
        assertEquals(Haunt.PLAZA, at(monday, "ben", 20))
        assertEquals(Haunt.HOME, at(monday, "ben", 22))
        assertEquals(Haunt.EATERY, at(rainy, "ben", 18), "the plaza moves indoors")
        // Ben's home is in front of Ben's house once Nhick places it (CTL-914: the studio moved Ben's house; home-ben
        // is still a placeholder for him, and until then it is a walkable spot of the village).
        val house = village.places.getValue("Ben's house")
        val home = village.spawns.getValue("home-ben")
        if ("home-ben" in RealMaps.placeholderSpawns("village-v1")) {
            assertTrue(RealMaps.grid(village).isWalkable(village.tileAt(home)), "home-ben walkable")
        } else {
            assertTrue(home.x in house.x until house.right && home.y >= house.bottom && home.y - house.bottom < 16)
        }
    }

    @Test
    fun litasDayBesideIvy() {
        assertEquals(Haunt.LITA_POST, at(monday, "lita", 9))
        assertEquals(Haunt.EATERY, at(monday, "lita", 12, 30))
        assertEquals(Haunt.LITA_POST, at(monday, "lita", 14))
        assertEquals(Haunt.PLAZA, at(monday, "lita", 16))
        assertEquals(Haunt.HOME, at(monday, "lita", 20))
        assertEquals(Haunt.LITA_POST, at(rainy, "lita", 9), "her post isn't moved by rain")
        val lita = village.tileAt(checkNotNull(one(monday, "lita", Clock.at(9, 0)).at))
        val ivy = village.tileAt(checkNotNull(one(monday, "ivy", Clock.at(9, 0)).at))
        assertNotEquals(ivy, lita)
        assertTrue(abs(lita.x - ivy.x) + abs(lita.y - ivy.y) <= 2, "Lita $lita beside Ivy $ivy")
    }

    @Test
    fun tomasSleepsByDayAndWatchesAtNight() {
        assertEquals(Haunt.HOME, at(monday, "tomas", 12))
        assertEquals(Haunt.HOME, at(sunday, "tomas", 7, 15), "no early gathering: he sleeps by day")
        assertEquals(Haunt.EATERY, one(monday, "tomas", Clock.at(17, 30)).haunt)
        assertEquals(Haunt.WATCH, at(monday, "tomas", 18))
        // On a rainy day he is at his post at 22:00 (and past midnight): rain doesn't move it.
        for (clock in listOf(Clock.at(22, 0), Clock.at(23, 59), Clock(Clock.DAY_LENGTH - 1))) {
            val t = one(rainy, "tomas", clock)
            assertEquals(Haunt.WATCH, t.haunt, "$clock")
            assertFalse(t.walking)
            assertEquals(village.spawns.getValue("tomas"), t.at)
        }
        // A festival keeps his watch too.
        val festival = monday.copy(date = GameDate(Calendar.festivals.first().day), weather = Weather.RAIN)
        assertEquals(Haunt.WATCH, at(festival, "tomas", 22))
        // His post is on the plaza's south side.
        val plaza = village.places.getValue(PLAZA)
        val post = village.spawns.getValue("tomas")
        assertTrue(post.x in plaza.x until plaza.right && post.y in (plaza.y + plaza.h / 2) until plaza.bottom)
    }

    @Test
    fun irisAtTheLibraryBesidePaolo() {
        assertEquals(Haunt.LIBRARY, at(monday, "iris", 10))
        assertEquals(Haunt.EATERY, at(monday, "iris", 12, 30))
        assertEquals(Haunt.LIBRARY, at(monday, "iris", 16))
        assertEquals(Haunt.PLAZA, at(monday, "iris", 18))
        assertEquals(Haunt.HOME, at(monday, "iris", 20))
        val iris = village.tileAt(checkNotNull(one(monday, "iris", Clock.at(10, 0)).at))
        val paolo = village.tileAt(checkNotNull(one(monday, "paolo", Clock.at(10, 0)).at))
        assertNotEquals(paolo, iris)
        assertTrue(abs(iris.x - paolo.x) + abs(iris.y - paolo.y) <= 2, "Iris $iris beside Paolo $paolo")
    }

    @Test
    fun joyAtTheSchoolDoorOnSchoolDaysOnly() {
        // A weekday: the School door from 07:30, lunch, the door, the Playground, the plaza, home.
        assertEquals(Haunt.JOY_POST, at(monday, "joy", 7, 30))
        val door = one(monday, "joy", Clock.at(9, 0))
        assertEquals(Haunt.JOY_POST, door.haunt)
        assertEquals(village.spawns.getValue("joy"), door.at)
        assertEquals(Haunt.EATERY, at(monday, "joy", 12, 30))
        assertEquals(Haunt.JOY_POST, at(monday, "joy", 14))
        assertEquals(Haunt.PLAYGROUND, at(monday, "joy", 16))
        assertEquals(Haunt.PLAZA, at(monday, "joy", 18))
        assertEquals(Haunt.HOME, at(monday, "joy", 20))
        assertEquals(Haunt.JOY_POST, at(rainy, "joy", 9), "school goes on in the rain")
        // The Playground: its walkable tile nearest the centre, inside the place.
        val playground = village.places.getValue("Playground")
        val there = checkNotNull(one(monday, "joy", Clock.at(16, 0)).at)
        assertTrue(abs(there.x - (playground.x + playground.w / 2)) <= playground.w, "$there near $playground")
        assertTrue(abs(there.y - (playground.y + playground.h / 2)) <= playground.h, "$there near $playground")

        // Not on Sunday, nor Saturday, nor a festival: the plaza from nine.
        for (day in listOf(sunday, saturday)) {
            val whole = (5 * 60 until Clock.DAY_LENGTH step 10).map { one(day, "joy", Clock(it)).haunt }
            assertTrue(Haunt.JOY_POST !in whole, "${day.date.weekday}")
            assertEquals(Haunt.PLAZA, at(day, "joy", 10))
            assertEquals(Haunt.PLAYGROUND, at(day, "joy", 16))
        }
        val festival = monday.copy(date = GameDate(Calendar.festivals.first().day))
        assertEquals(Haunt.PLAZA, at(festival, "joy", 10))
    }

    @Test
    fun norasDay() {
        assertEquals(Haunt.HALL, at(monday, "nora", 10))
        assertEquals(Haunt.PLAZA, at(monday, "nora", 11, 30))
        assertEquals(Haunt.EATERY, at(monday, "nora", 12, 30))
        assertEquals(Haunt.PLAZA, at(monday, "nora", 13, 30))
        assertEquals(Haunt.MARKET_HALL, at(monday, "nora", 15))
        assertEquals(Haunt.EATERY, at(monday, "nora", 18))
        assertEquals(Haunt.HOME, at(monday, "nora", 21))
    }

    @Test
    fun noneOfTheSevenIsEverBehindACounterAndEachHasHeartScenes() {
        for (state in listOf(monday, saturday, sunday, rainy)) {
            for (m in 0 until Clock.DAY_LENGTH step 5) {
                all(state, Clock(m)).filter { it.villagerId in seven }.forEach {
                    assertFalse(it.atCounter, "${it.villagerId} at $m")
                }
            }
        }
        assertTrue(seven.none { id -> Counter.entries.any { shopkeeper(it).villagerId == id } })
        // CTL-923 wrote their scenes, so the heart offer shows for them too.
        seven.forEach { assertNotNull(heartScene(it, 2), it) }
    }
}
