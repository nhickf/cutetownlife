package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.WeddingPlace
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CTL-904 on the real maps: the wedding's guests (12 or 24, each on an open tile around the place) and the spouse who
 * moved in going home to the player's house door.
 */
class WeddingRealMapsTest {
    private val village = RealMaps.map("village-v1")
    private val villageGrid = RealMaps.grid(village)
    private val hall = RealMaps.map("village-hall")
    private val hallGrid = RealMaps.grid(hall)
    private val places = NeighbourPlaces(village, villageGrid)

    private val monday: GameState = GameState.newSolo(seed = 3, role = Role.FARMER).copy(date = GameDate(1))

    private fun guests(place: WeddingPlace, count: Int) = if (place == WeddingPlace.PLAZA) {
        weddingGuestTiles(village, villageGrid, place, count) to openTiles(village, villageGrid).toSet()
    } else {
        weddingGuestTiles(hall, hallGrid, place, count) to openTiles(hall, hallGrid).toSet()
    }

    @Test
    fun theGuestsStandOnDistinctOpenTilesAroundEachPlace() {
        for (place in WeddingPlace.entries) {
            for (count in listOf(12, 24)) {
                val (tiles, open) = guests(place, count)
                assertEquals(count, tiles.size, "$place: $count guests")
                assertEquals(count, tiles.toSet().size, "$place: one guest a tile")
                assertTrue(tiles.all { it in open }, "$place: every guest on open ground")
            }
        }
    }

    @Test
    fun thePlazaGuestsAreTheOpenTilesNearestPilarsSpot() {
        val centre = checkNotNull(village.spawns["pilar"]).let(village::tileAt)
        fun d(t: com.creativegrpcx.cutetownlife.core.render.Tile) =
            (t.x - centre.x) * (t.x - centre.x) + (t.y - centre.y) * (t.y - centre.y)
        val (tiles, open) = guests(WeddingPlace.PLAZA, 12)
        val farthest = tiles.maxOf(::d)
        assertTrue(open.filter { it !in tiles }.all { d(it) >= farthest }, "nothing nearer was left out")
    }

    @Test
    fun theGuestsNeverStandOnThePlayersTile() {
        val (first, _) = guests(WeddingPlace.PLAZA, 12)
        val skipped = weddingGuestTiles(village, villageGrid, WeddingPlace.PLAZA, 12, avoid = first.first())
        assertTrue(first.first() !in skipped)
        assertEquals(12, skipped.size)
    }

    @Test
    fun theGuestsAreTheOtherPresentVillagersNeverTheSpouseOrPilar() {
        val looks = weddingGuestLooks("ivy", 24)
        assertEquals(24, looks.size)
        assertTrue("ivy" !in looks && "pilar" !in looks)
        assertTrue(looks.all { id -> Villagers.byId(id)?.present == true })
        assertEquals(looks.distinct().size, minOf(24, looks.distinct().size))
        assertTrue(looks.distinct().size > 1, "more than one villager comes")
    }

    // Moving in: the spouse's day ends at the player's house door.

    /** Where Ivy stands in the village at each minute of the evening, while she walks. */
    private fun lastWalkingPoint(spouse: String?): PixelPoint? {
        var last: PixelPoint? = null
        for (m in Clock.at(17, 0).minutes..Clock.at(23, 59).minutes) {
            val ivy = villagersAt(monday, places, village, villageGrid, Clock(m), spouse).first {
                it.villagerId == "ivy"
            }
            if (ivy.walking && ivy.at != null) last = ivy.at
        }
        return last
    }

    private fun PixelPoint.near(other: PixelPoint, px: Int) = abs(x - other.x) <= px && abs(y - other.y) <= px

    private fun PixelPoint.distanceTo(other: PixelPoint) = abs(x - other.x) + abs(y - other.y)

    @Test
    fun aSpouseWhoMovedInWalksHomeToTheHouseDoorAndGoesIn() {
        val door = checkNotNull(village.spawns["house-door"])
        val own = checkNotNull(village.spawns["home-ivy"])
        assertTrue(!door.near(own, 3 * village.tileWidth), "the house door and Ivy's own home are apart")

        // A minute's walk is several tiles, so the last point seen walking is the nearer end of the two.
        val moved = checkNotNull(lastWalkingPoint("ivy"))
        assertTrue(moved.distanceTo(door) < moved.distanceTo(own), "ends her walk at the house door: $moved")
        val before = checkNotNull(lastWalkingPoint(null))
        assertTrue(before.distanceTo(own) < before.distanceTo(door), "unmarried she walks to home-ivy: $before")

        val night = villagersAt(monday, places, village, villageGrid, Clock.at(23, 30), "ivy").first {
            it.villagerId ==
                "ivy"
        }
        assertEquals(Haunt.HOME, night.haunt)
        assertNull(night.at, "inside the house: not drawn")
        assertEquals(false, night.walking)
    }

    @Test
    fun theOthersKeepTheirOwnHomes() {
        val withSpouse = villagersAt(monday, places, village, villageGrid, Clock.at(22, 0), "ivy")
        val without = villagersAt(monday, places, village, villageGrid, Clock.at(22, 0))
        assertEquals(without.filter { it.villagerId != "ivy" }, withSpouse.filter { it.villagerId != "ivy" })
    }
}
