package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NeighborStep
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Batch
import com.creativegrpcx.cutetownlife.core.sim.BoardOrder
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.StallListing
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * CTL-877: the neighbours are drawn where their brain's action happens. The acceptance test plays the real brains
 * (FakeGameRepository(playNeighbors = true)) and checks every step of three days; the rest are hand-made days on the
 * real village-v1.tmj and the real rooms: walks that never jump, the stall after bedtime, the fallback with no steps,
 * the talk lines and the buttons.
 */
class NeighboursTest {
    private val village = RealMaps.map("village-v1")
    private val villageGrid = RealMaps.grid(village)
    private val places = NeighbourPlaces(village, villageGrid)
    private val rooms = mutableMapOf<String, TiledMap>()

    private fun room(id: String) = rooms.getOrPut(id) { RealMaps.map(id) }

    private fun all(state: GameState, steps: List<NeighborStep>, clock: Clock, current: TiledMap = village) =
        neighboursAt(state, steps, places, current, RealMaps.grid(current), clock)

    private fun one(
        state: GameState,
        steps: List<NeighborStep>,
        id: String,
        clock: Clock,
        current: TiledMap = village,
    ) = all(state, steps, clock, current).first { it.playerId == id }

    private fun centre(tile: Tile) = PixelPoint(tile.x * 16 + 8, tile.y * 16 + 8)

    private fun spawnTile(name: String) = village.tileAt(village.spawns.getValue(name))

    private fun step(id: String, from: Clock, until: Clock, action: Action) = NeighborStep(id, from, until, action)

    private fun tilesApart(a: PixelPoint, b: PixelPoint) = abs(a.x - b.x) / 16 + abs(a.y - b.y) / 16

    private val solo = GameState.newSolo(seed = 3, role = Role.FARMER)

    private fun withStall(state: GameState, id: String) = state.copy(
        players = state.players.map {
            if (it.id != id) {
                it
            } else {
                it.copy(
                    stall = Stall(
                        listOf(StallListing("tomato", listOf(Batch(5, GameDate.FIRST)), Tier.FAIR, Clock.at(6, 0))),
                    ),
                )
            }
        },
    )

    // --- the acceptance test: the real brains, three days ---

    @Test
    fun eachNeighbourIsDrawnWhereItsBrainActsThroughAWholeDay() = runTest {
        val fake = FakeGameRepository(playNeighbors = true)
        fake.open(1)
        repeat(3) {
            val running = fake.game.value!!
            assertTrue(running.neighborSteps.isNotEmpty(), "the brains played a day")
            checkDay(running.state, running.neighborSteps)
            fake.act(Action.Sleep)
        }
    }

    private fun checkDay(state: GameState, steps: List<NeighborStep>) {
        val neighbours = state.players.filter { it.isNeighbor }
        val seen = mutableSetOf<String>()
        for ((index, player) in neighbours.withIndex()) {
            val mine = steps.filter { it.playerId == player.id }
            assertTrue(mine.isNotEmpty(), "${player.id} played steps")
            for (step in mine) {
                val dest = destOf(step.action, index) ?: continue
                seen += dest.key
                for (minutes in listOf((step.from.minutes + step.until.minutes) / 2, step.until.minutes)) {
                    val clock = Clock(minutes)
                    val n = one(state, steps, player.id, clock)
                    val label = "${player.id} ${step.action} ${step.from}-${step.until} at $clock"
                    assertEquals(dest.key, n.place, "$label: the place")
                    if (minutes == step.until.minutes && step.until > step.from) {
                        assertFalse(n.walking, "$label: arrived when the step ends")
                        assertPlace(state, steps, n, dest, clock, label)
                    }
                    assertTrue(neighbourLine(state, n).length <= NEIGHBOUR_LINE_MAX, "$label: the line fits")
                }
            }
            // No jumps: a minute moves a neighbour at most twice a walk's pace, always over walkable ground.
            val last = mine.maxOf { it.until.minutes }
            var before: PixelPoint? = null
            for (minutes in 0..last + 60) {
                val at = one(state, steps, player.id, Clock(minutes)).at
                if (at != null) {
                    assertTrue(villageGrid.isWalkable(village.tileAt(at)), "${player.id} at $at, minute $minutes")
                    before?.let { assertTrue(tilesApart(it, at) <= 2 * TILES_PER_WALK_MINUTE, "${player.id} jumps") }
                }
                before = at
            }
        }
        assertTrue(seen.isNotEmpty())
    }

    private fun assertPlace(
        state: GameState,
        steps: List<NeighborStep>,
        n: NeighbourUi,
        dest: Dest,
        clock: Clock,
        label: String,
    ) {
        when {
            dest.hidden -> assertNull(n.mapId, "$label: not on a map")

            dest.room != null -> {
                assertEquals(dest.room, n.mapId, "$label: inside")
                assertNull(n.at, "$label: not drawn on the village")
                val inside = room(dest.room)
                val here = all(state, steps, clock, inside).filter { it.mapId == dest.room }
                val tiles = here.map { inside.tileAt(assertNotNull(it.at, "$label: drawn in ${dest.room}")) }
                assertEquals(tiles.size, tiles.toSet().size, "$label: each on its own tile")
                val grid = RealMaps.grid(inside)
                assertTrue(tiles.all { grid.isWalkable(it) }, "$label: walkable")
                assertTrue(
                    tiles.none {
                        it == inside.tileAt(inside.spawns.getValue("door"))
                    },
                    "$label: not on the door",
                )
                assertTrue(tiles.none { t -> inside.interactables.any { it.rect.intersects(inside.rectOf(t)) } })
            }

            else -> {
                assertEquals(village.id, n.mapId)
                val at = assertNotNull(n.at, "$label: drawn on the village")
                assertTrue(villageGrid.isWalkable(village.tileAt(at)), "$label: walkable")
                dest.spawn?.let {
                    assertTrue(tilesApart(at, village.spawns.getValue(it)) <= 6, "$label: at ${dest.spawn}")
                }
            }
        }
    }

    // --- walking ---

    @Test
    fun aWalkLongerThanItsStepArrivesWhenTheStepEnds() {
        // CTL-914: on the studio's village the river is the long walk from nb-home-1 (the market is 17 tiles).
        val steps = listOf(
            step("p2", Clock.at(6, 0), Clock.at(6, 5), Action.Cast(FishingSpot.RIVER)),
            step("p2", Clock.at(6, 5), Clock.at(6, 5), Action.Sleep),
        )
        val home = spawnTile("nb-home-1")
        val river = spawnTile("nb-river")
        val length = assertNotNull(places.path(home, river)).size
        assertTrue(length > 6 * TILES_PER_WALK_MINUTE, "the walk is longer than the step is easy on")
        assertNull(one(solo, steps, "p2", Clock.at(6, 0)).mapId, "at home until it leaves")
        val mid = one(solo, steps, "p2", Clock.at(6, 3))
        assertTrue(mid.walking)
        assertNotNull(mid.at)
        val there = one(solo, steps, "p2", Clock.at(6, 5))
        assertEquals("river", there.place)
        assertFalse(there.walking)
        assertEquals(centre(river), there.at, "at the river when the step ends")
    }

    @Test
    fun aWalkIsInterpolatedAlongItsPath() {
        val steps = listOf(
            step("p2", Clock.at(6, 0), Clock.at(6, 2), Action.BuyWholesale("tomato", 5)),
            step("p2", Clock.at(6, 2), Clock.at(6, 2), Action.Sleep),
        )
        val home = spawnTile("nb-home-1")
        val length = assertNotNull(places.path(home, spawnTile("market-door"))).size
        val half = assertNotNull(one(solo, steps, "p2", Clock.at(6, 1)).at)
        val walked = abs(village.tileAt(half).x - home.x) + abs(village.tileAt(half).y - home.y)
        assertTrue(abs(walked - length / 2) <= 2, "halfway along $length tiles is $walked tiles from home")
        assertEquals(centre(home), assertNotNull(one(solo, steps, "p2", Clock.at(6, 0)).at ?: centre(home)))
    }

    @Test
    fun aZeroMinuteStepWalksOverTheMinuteAfterIt() {
        val steps = listOf(
            step("p2", Clock.at(6, 0), Clock.at(6, 0), Action.BuyWholesale("tomato", 5)),
            step("p2", Clock.at(6, 0), Clock.at(6, 0), Action.Sleep),
        )
        assertEquals("home", one(solo, steps, "p2", Clock.at(6, 0)).place)
        val after = one(solo, steps, "p2", Clock.at(6, 1))
        assertEquals("market", after.place)
        assertEquals("market", after.mapId)
    }

    @Test
    fun beforeItsFirstStepANeighbourIsAtHomeAndNotDrawn() {
        val steps = listOf(
            step("p5", Clock.at(8, 0), Clock.at(8, 10), Action.Cast(FishingSpot.POND)),
            step("p5", Clock.at(8, 10), Clock.at(8, 10), Action.Sleep),
        )
        val n = one(solo, steps, "p5", Clock.at(6, 0))
        assertNull(n.mapId)
        assertNull(n.at)
        assertEquals(ActivityKind.HOME, n.activity.kind)
    }

    // --- where each action happens ---

    @Test
    fun theFisherStandsAtTheBankOfItsSpot() {
        val steps = listOf(
            step("p5", Clock.at(5, 0), Clock.at(6, 0), Action.Cast(FishingSpot.POND)),
            step("p5", Clock.at(6, 0), Clock.at(7, 0), Action.Cast(FishingSpot.RIVER)),
            step("p5", Clock.at(7, 0), Clock.at(8, 0), Action.Cast(FishingSpot.COAST)),
            step("p5", Clock.at(8, 0), Clock.at(8, 0), Action.Sleep),
        )
        assertEquals(centre(spawnTile("nb-pond")), one(solo, steps, "p5", Clock.at(6, 0)).at)
        assertEquals(centre(spawnTile("nb-river")), one(solo, steps, "p5", Clock.at(7, 0)).at)
        assertEquals(centre(spawnTile("nb-pier")), one(solo, steps, "p5", Clock.at(8, 0)).at)
    }

    @Test
    fun theVendorStandsAtItsOwnStallAndFieldWorkIsAtTheFarm() {
        val steps = listOf(
            step("p2", Clock.at(5, 0), Clock.at(5, 30), Action.StockStall("tomato", 5, Tier.FAIR)),
            step("p2", Clock.at(5, 30), Clock.at(5, 30), Action.Sleep),
            step("p3", Clock.at(5, 0), Clock.at(5, 30), Action.Plant(0, "tomato")),
            step("p4", Clock.at(5, 0), Clock.at(5, 30), Action.Plant(0, "tomato")),
            step("p3", Clock.at(5, 30), Clock.at(5, 30), Action.Sleep),
        )
        val vendor = one(withStall(solo, "p2"), steps, "p2", Clock.at(5, 30))
        assertEquals(centre(spawnTile("nb-stall-1")), vendor.at)
        val first = one(solo, steps, "p3", Clock.at(5, 30)).at
        val second = one(solo, steps, "p4", Clock.at(5, 30)).at
        assertEquals(centre(spawnTile("nb-farm")), first)
        assertNotNull(second)
        assertTrue(first != second, "two farmers don't share a tile")
    }

    @Test
    fun aPorterShiftIsAtTheMarketDoorOtherShiftsAtTheJobsBoard() {
        val steps = listOf(
            step("p4", Clock.at(5, 0), Clock.at(9, 0), Action.WorkShift(Job.PORTER)),
            step("p4", Clock.at(10, 0), Clock.at(14, 0), Action.WorkShift(Job.DELIVERY)),
            step("p4", Clock.at(14, 0), Clock.at(14, 0), Action.Sleep),
        )
        val porter = assertNotNull(one(solo, steps, "p4", Clock.at(7, 0)).at)
        assertTrue(tilesApart(porter, village.spawns.getValue("market-door")) <= 4)
        assertEquals(centre(spawnTile("nb-jobs")), one(solo, steps, "p4", Clock.at(13, 0)).at)
    }

    @Test
    fun insideABuildingANeighbourStandsOnAFreeTileAwayFromTheCounterFront() {
        val steps = listOf(
            step("p2", Clock.at(5, 0), Clock.at(6, 0), Action.BuyWholesale("tomato", 5)),
            step("p3", Clock.at(5, 0), Clock.at(6, 0), Action.SellWholesale("egg", 5)),
            step("p2", Clock.at(6, 0), Clock.at(6, 0), Action.Sleep),
            step("p3", Clock.at(6, 0), Clock.at(6, 0), Action.Sleep),
        )
        val market = room("market")
        val here = all(solo, steps, Clock.at(6, 0), market).filter { it.mapId == "market" }
        assertEquals(listOf("p2", "p3"), here.map { it.playerId })
        val tiles = here.map { market.tileAt(assertNotNull(it.at)) }
        assertEquals(2, tiles.toSet().size)
        val front = Tile(5, 6)
        assertTrue(tiles.none { it == front }, "never the player's spot in front of the counter")
        assertTrue(all(solo, steps, Clock.at(6, 0), village).all { it.at == null }, "nobody outside")
    }

    // --- after bedtime, and a save loaded mid-day ---

    @Test
    fun afterSleepWithGoodsOnTheStallANeighbourMindsItUntilTheLastWaveThenGoesHome() {
        val state = withStall(solo, "p2")
        val steps = listOf(
            step("p2", Clock.at(6, 0), Clock.at(6, 10), Action.StockStall("tomato", 5, Tier.FAIR)),
            step("p2", Clock.at(6, 10), Clock.at(6, 10), Action.Sleep),
        )
        val stall = centre(spawnTile("nb-stall-1"))
        assertEquals(stall, one(state, steps, "p2", Clock.at(12, 0)).at)
        assertEquals(stall, one(state, steps, "p2", Clock.at(19, 0)).at, "still there when the last wave ends")
        // One minute after the wave: the studio's village is a short walk from the stall home (CTL-914).
        val leaving = one(state, steps, "p2", Clock.at(19, 1))
        assertTrue(leaving.walking)
        assertEquals("home", leaving.place)
        val gone = one(state, steps, "p2", Clock.at(20, 30))
        assertNull(gone.mapId)
        assertNull(gone.at)
    }

    @Test
    fun afterSleepWithNothingOnTheStallANeighbourGoesStraightHome() {
        val steps = listOf(
            step("p3", Clock.at(5, 0), Clock.at(5, 30), Action.Plant(0, "tomato")),
            step("p3", Clock.at(5, 30), Clock.at(5, 30), Action.Sleep),
        )
        assertTrue(one(solo, steps, "p3", Clock.at(5, 31)).walking)
        assertNull(one(solo, steps, "p3", Clock.at(12, 0)).mapId)
    }

    @Test
    fun aWaitDuringAStallDayIsSpentAtTheStall() {
        val state = withStall(solo, "p2")
        val steps = listOf(
            step("p2", Clock.at(6, 0), Clock.at(6, 10), Action.StockStall("tomato", 5, Tier.FAIR)),
            step("p2", Clock.at(6, 10), Clock.at(12, 0), Action.Wait(350)),
            step("p2", Clock.at(12, 0), Clock.at(12, 0), Action.Sleep),
        )
        assertEquals(centre(spawnTile("nb-stall-1")), one(state, steps, "p2", Clock.at(9, 0)).at)
    }

    @Test
    fun withNoStepsAStallKeeperStandsAtItsStallInTheBuyerWavesElseIsHome() {
        val state = withStall(solo, "p2")
        assertNull(one(state, emptyList(), "p2", Clock.at(5, 30)).mapId)
        assertEquals(centre(spawnTile("nb-stall-1")), one(state, emptyList(), "p2", Clock.at(12, 0)).at)
        assertEquals(centre(spawnTile("nb-stall-1")), one(state, emptyList(), "p2", Clock.at(18, 59)).at)
        assertNull(one(state, emptyList(), "p2", Clock.at(19, 30)).mapId)
        assertTrue(all(solo, emptyList(), Clock.at(12, 0)).all { it.mapId == null }, "no stall, nobody out")
    }

    @Test
    fun theSameInputsGiveTheSameNeighbours() {
        val state = withStall(solo, "p2")
        val steps = listOf(
            step("p2", Clock.at(6, 0), Clock.at(6, 10), Action.StockStall("tomato", 5, Tier.FAIR)),
            step("p5", Clock.at(5, 0), Clock.at(7, 0), Action.Cast(FishingSpot.POND)),
        )
        for (minutes in 0..800 step 17) {
            assertEquals(all(state, steps, Clock(minutes)), all(state, steps, Clock(minutes)))
        }
        assertEquals(stableHash("p3"), stableHash("p3"))
    }

    // --- the talk lines and the buttons ---

    private fun line(state: GameState, steps: List<NeighborStep>, id: String, clock: Clock) =
        neighbourLine(state, one(state, steps, id, clock))

    @Test
    fun theLinesSayWhatTheyAreDoing() {
        val stocked = withStall(solo, "p2")
        val steps = listOf(
            step("p2", Clock.at(6, 0), Clock.at(6, 10), Action.StockStall("tomato", 5, Tier.FAIR)),
            step("p2", Clock.at(6, 10), Clock.at(6, 10), Action.Sleep),
            step("p4", Clock.at(5, 0), Clock.at(9, 0), Action.WorkShift(Job.PORTER)),
            step("p5", Clock.at(5, 0), Clock.at(8, 0), Action.Cast(FishingSpot.POND)),
            step("p3", Clock.at(5, 0), Clock.at(7, 0), Action.FeedAnimals),
            step("p3", Clock.at(7, 0), Clock.at(8, 0), Action.GoToQuarry()),
        )
        val selling = line(stocked, steps, "p2", Clock.at(12, 0))
        assertTrue(selling.startsWith("Selling tomato today, ₱") && selling.endsWith(" a kg"), selling)
        assertEquals("Fishing at the pond", line(solo, steps, "p5", Clock.at(7, 0)))
        assertEquals("On a porter shift until 09:00", line(solo, steps, "p4", Clock.at(7, 0)))
        assertEquals("Feeding my animals", line(solo, steps, "p3", Clock.at(6, 30)))
        assertEquals("Off to the quarry", line(solo, steps, "p3", Clock.at(7, 30)))
        assertEquals("Heading home", line(solo, steps, "p4", Clock.at(12, 0)))
        assertEquals("On my way to the animal pens", line(solo, steps, "p3", Clock.at(5, 3)))
        assertTrue(listOf(selling).all { it.length <= NEIGHBOUR_LINE_MAX })
    }

    @Test
    fun anOpenOrderGivesTheOrdersButtonAndAnOfferAloneTheOfferButton() {
        val steps = emptyList<NeighborStep>()
        val n = one(solo, steps, "p2", Clock.at(12, 0))
        assertNull(solo.neighbourTalkUi(n).button)
        val order = BoardOrder(1, "p2", OrderSide.SELL, "tomato", 10, 30, lastDay = 3)
        assertEquals(NeighbourButton.Orders, solo.copy(board = listOf(order)).neighbourTalkUi(n).button)
        val offer = Contract(
            id = 1,
            offeredBy = "p2",
            side = OrderSide.BUY,
            itemId = "tomato",
            kgPerDay = 6,
            price = 30,
            days = 14,
            startsIn = 1,
            offeredOn = 1,
        )
        val talk = solo.copy(contracts = listOf(offer)).neighbourTalkUi(n)
        assertEquals(NeighbourButton.Offer, talk.button)
        assertTrue(talk.line.contains("6 kg tomato a day"), talk.line)
        assertTrue(talk.line.length <= NEIGHBOUR_LINE_MAX)
        // An order wins over an offer: the button goes to the orders.
        assertEquals(
            NeighbourButton.Orders,
            solo.copy(board = listOf(order), contracts = listOf(offer)).neighbourTalkUi(n).button,
        )
        assertEquals("p2", talk.playerId)
        assertEquals("Vendor 2", talk.name)
        assertEquals("Vendor", talk.role)
    }

    @Test
    fun everyNeighbourGetsALookOfItsOwnThatNeverChanges() {
        val atlas = com.creativegrpcx.cutetownlife.core.render.Atlas.Placeholder
        val first = neighbourLook(atlas, "p2", 0)
        assertEquals(first, neighbourLook(atlas, "p2", 0))
        assertTrue(first.layers.isNotEmpty())
        assertTrue(neighbourLook(atlas, "p2", 0) != neighbourLook(atlas, "p3", 1))
    }
}
