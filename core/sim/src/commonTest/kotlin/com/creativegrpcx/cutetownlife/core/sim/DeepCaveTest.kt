package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.AMETHYST
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.COAL
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.FERN_FOSSIL
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.GOLD_BAR
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.GOLD_ORE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.IRON_ORE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.JADE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RUBY
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SHELL_FOSSIL
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SILVER_ORE
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** CTL-962: cave floors 21–40 (Design Review M13; D-1103, D-1104). */
class DeepCaveTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.withMining(change: (MiningGear) -> MiningGear) =
        withPlayer { it.copy(mining = change(it.mining)) }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    /** A worker with the pass and the road built, at the quarry at 06:00, with stamina and cash to spare. */
    private fun atQuarry(seed: Int = 1, tunables: Tunables = Balance.DEFAULT): GameState =
        GameState.newWorker(seed, tunables).build(TownProject.QUARRY_ROAD)
            .withPlayer { it.copy(clock = Clock.at(6, 0), stamina = 500, cash = 10_000) }
            .withMining { it.copy(pass = true, atQuarry = true) }

    private val band21 = setOf(IRON_ORE, SILVER_ORE, GOLD_ORE, AMETHYST, JADE)
    private val band31 = setOf(SILVER_ORE, GOLD_ORE, JADE, RUBY, SHELL_FOSSIL, FERN_FOSSIL)

    /** Every rock of [floor] over many seeds and days. */
    private fun rocks(floor: Int): List<CaveRock> = (1..60).flatMap { seed ->
        val s = atQuarry(seed)
        (1..5).flatMap { day -> s.copy(date = s.date.copy(day = day)).caveFloor(SOLO_PLAYER_ID, floor) }
    }

    @Test
    fun theCaveHas40FloorsAndTwoNewBands() {
        val m = Balance.DEFAULT.mining
        assertEquals(40, m.floors)
        assertEquals(listOf(1, 11, 15, 21, 31), m.floorBands.map { it.fromFloor })
        assertEquals(
            mapOf(IRON_ORE to 25, SILVER_ORE to 40, GOLD_ORE to 15, AMETHYST to 12, JADE to 8),
            m.floorBands.single { it.fromFloor == 21 }.finds.associate { it.itemId to it.weight },
        )
        assertEquals(
            mapOf(SILVER_ORE to 30, GOLD_ORE to 30, JADE to 20, RUBY to 10, SHELL_FOSSIL to 6, FERN_FOSSIL to 4),
            m.floorBands.single { it.fromFloor == 31 }.finds.associate { it.itemId to it.weight },
        )
        assertEquals(listOf(SHELL_FOSSIL, FERN_FOSSIL), m.wholeFinds)
        assertEquals(20, m.brainMaxFloor)
        // The catalog's new goods: MINED, by the piece, never in the village demand.
        mapOf(
            GOLD_ORE to (500 to 2.0),
            JADE to (600 to 0.2),
            SHELL_FOSSIL to (1_000 to 0.5),
            FERN_FOSSIL to (1_500 to 0.5),
        )
            .forEach { (id, priceAndKg) ->
                val item = Catalog.item(id)
                assertEquals(ItemCategory.MINED, item.category, id)
                assertEquals(ItemUnit.PIECE, item.unit, id)
                assertEquals(priceAndKg.first, item.basePrice.toInt(), id)
                assertEquals(priceAndKg.second, item.weightKg, 1e-9, id)
                assertFalse(id in Balance.DEFAULT.villageDemand, id)
            }
    }

    @Test
    fun floor21FindsFromItsBand() {
        val found = rocks(21)
        assertTrue(found.isNotEmpty())
        assertEquals(band21, found.map { it.itemId }.toSet())
        // The cave rules hold: deepFindPercent applies, two stamina more a swing than floor 1, the cave-in chance.
        val s = atQuarry()
        assertEquals(Balance.DEFAULT.swingCost(1).stamina + 2, Balance.DEFAULT.swingCost(21).stamina)
        val season = Balance.DEFAULT.mining.caveInSeasonPercent[s.date.season] ?: 100
        assertEquals(70 * season / 100, s.caveInBasisPoints(s.player, 21))
    }

    @Test
    fun floor31FindsFromItsBandAndAFossilIsAlwaysOne() {
        val found = rocks(31) + rocks(40)
        assertEquals(band31, found.map { it.itemId }.toSet())
        val fossils = found.filter { it.itemId == SHELL_FOSSIL || it.itemId == FERN_FOSSIL }
        assertTrue(fossils.isNotEmpty())
        assertTrue(fossils.all { it.units == 1L }, "$fossils")
        // Other finds are scaled up by the drop multiplier as before.
        assertTrue(found.filter { it.itemId == GOLD_ORE }.any { it.units > 1 })
    }

    @Test
    fun theSameSeedDayAndPlayerGiveTheSameFloor() {
        val s = atQuarry(7)
        assertEquals(s.caveFloor(SOLO_PLAYER_ID, 33), atQuarry(7).caveFloor(SOLO_PLAYER_ID, 33))
        assertNotEquals(s.caveFloor(SOLO_PLAYER_ID, 33), s.caveFloor(SOLO_PLAYER_ID, 34))
        assertNotEquals(
            s.caveFloor(SOLO_PLAYER_ID, 33),
            s.copy(date = s.date.copy(day = 2)).caveFloor(SOLO_PLAYER_ID, 33),
        )
        // The bands before 21 are unchanged: floor 20's rocks are as before CTL-962.
        val m = Balance.DEFAULT.mining
        val before = Balance.DEFAULT.copy(mining = m.copy(floors = 20, floorBands = m.floorBands.take(3)))
        assertEquals(s.caveFloor(SOLO_PLAYER_ID, 20), s.copy(tunables = before).caveFloor(SOLO_PLAYER_ID, 20))
    }

    @Test
    fun floor40IsTheBottomAndItsElevatorIsKept() {
        // A floor 39 whose ladder showed under its first rock.
        val seed = (1..500).first { atQuarry(it).caveFloor(SOLO_PLAYER_ID, 39).first().ladder }
        val on39 = atQuarry(seed).withMining { it.copy(floor = 39, elevator = 35) }
        val broke = on39.act(Action.MineRock)
        val down = broke.act(Action.DescendLadder)
        assertEquals(40, down.player.mining.floor)
        assertEquals(40, down.player.mining.elevator)
        assertEquals(Rejection.DeepestFloor(40), down.refused(Action.DescendLadder))
        // The cave-in chance on 40: 0.5% + 0.1% a 10 floors = 0.9% before the season.
        val m = Balance.DEFAULT.mining
        assertEquals(90, m.caveInBasisPoints + m.caveInPerTenFloorsBasisPoints * (40 / 10))

        val back = down.act(Action.LeaveCave)
        assertEquals(40, back.act(Action.EnterCave(40)).player.mining.floor)
        assertEquals(Rejection.NoElevator(45), back.refused(Action.EnterCave(45)))
    }

    @Test
    fun goldOreSmeltsIntoAGoldBar() {
        val bag = Inventory.of(GOLD_ORE to 8, COAL to 2)
        val s = atQuarry().withMining { it.copy(atQuarry = false) }
            .withPlayer { it.copy(clock = Clock.at(9, 0), inventory = bag) }
        val smelted = s.act(Action.Smelt(GOLD_ORE, 2))
        assertEquals(0, smelted.player.inventory.count(GOLD_ORE))
        assertEquals(-60, smelted.player.flowsToday[MoneyFlow.SMELTING])
        assertEquals(2, smelted.act(Action.Sleep).player.inventory.count(GOLD_BAR))
    }

    @Test
    fun theJunkshopBuysTheDeepFindsAtItsReducedPrice() {
        val ids = listOf(GOLD_ORE, JADE, SHELL_FOSSIL, FERN_FOSSIL)
        val bag = Inventory.of(*ids.map { it to 3L }.toTypedArray())
        val s = atQuarry().withMining { it.copy(atQuarry = false) }
            .withPlayer { it.copy(clock = Clock.at(9, 0), inventory = bag) }
        val t = s.tunables
        for (id in ids) {
            val wholesale = Pricing.wholesaleSell(Catalog.item(id).basePrice, 1.0, 1.0, t.wholesaleSellDiscountPercent)
            assertEquals(wholesale * 0.6, t.shopPrice(id), 1e-9, id)
            val sold = s.act(Action.SellToJunkshop(id, 3))
            assertEquals(floor(wholesale * 0.6 * 3 + 0.5).toLong(), sold.player.flowsToday[MoneyFlow.SHOP_SALES], id)
            assertEquals(Rejection.NotTraded(id), s.refused(Action.SellToHardware(id, 1)), id)
        }
    }

    @Test
    fun theMinedSetTakesTheDeepFindsAndACompleteSetStaysComplete() {
        val mined = collectionEntries(CollectionSet.MINED)
        assertEquals(14, mined.size)
        assertTrue(mined.containsAll(listOf(GOLD_ORE, JADE, RUBY, SHELL_FOSSIL, FERN_FOSSIL)))
        // A set completed before CTL-962 keeps its day and its bonus.
        val s = atQuarry().withPlayer { it.copy(setsComplete = mapOf(CollectionSet.MINED to 3)) }
        assertTrue(s.player.setComplete(CollectionSet.MINED))
        val played = s.withMining { it.copy(atQuarry = true) }.act(Action.MineNode)
        assertEquals(3, played.player.setsComplete[CollectionSet.MINED])
    }

    // ---- save 55

    /** [played] as a version 54 save wrote it: floors 20, the three old bands, no new goods, no gold smelt. */
    private fun asVersion54(played: GameState): String {
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val mining = tunables.getValue("mining").jsonObject
        val new = setOf(GOLD_ORE, JADE, SHELL_FOSSIL, FERN_FOSSIL)
        fun without(key: String) =
            key to JsonArray(mining.getValue(key).jsonArray.filter { it.jsonPrimitive.content !in new })
        val older = JsonObject(
            mining - "wholeFinds" - "brainMaxFloor" + mapOf(
                "floors" to JsonPrimitive(20),
                "floorBands" to JsonArray(mining.getValue("floorBands").jsonArray.take(3)),
                without("junkshopBuys"),
                without("junkshopReducedGoods"),
                "bars" to JsonObject(mining.getValue("bars").jsonObject - GOLD_ORE),
            ),
        )
        val oldState = JsonObject(state + ("tunables" to JsonObject(tunables + ("mining" to older))))
        return JsonObject(mapOf("version" to JsonPrimitive(54), "state" to oldState)).toString()
    }

    @Test
    fun aVersion54SaveGetsTheDeepCave() {
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state
        val result = SaveCodec.decode(asVersion54(played))
        assertIs<DecodeResult.Ok>(result)
        assertEquals(54, result.fromVersion)
        assertEquals(played, result.state)
        assertEquals(59, SaveCodec.CURRENT_VERSION)
    }

    @Test
    fun aVersion54SaveKeepsItsOwnMiningNumbers() {
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state
        val m = played.tunables.mining
        val custom = played.copy(
            tunables = played.tunables.copy(
                mining = m.copy(
                    floorBands = m.floorBands.take(3) + FloorBand(21, listOf(MiningFind(RUBY, 1))),
                    bars = m.bars + (GOLD_ORE to RUBY),
                    floors = 50,
                ),
            ),
        )
        val state = Json.parseToJsonElement(SaveCodec.encode(custom)).jsonObject.getValue("state").jsonObject
        val migrated = SaveCodec.deepCave(state)
        val mining = migrated.getValue("tunables").jsonObject.getValue("mining").jsonObject
        assertEquals(50, mining.getValue("floors").jsonPrimitive.content.toInt())
        // Its own band from 21 stays; only the one from 31 is appended.
        assertEquals(
            listOf(1, 11, 15, 21, 31),
            mining.getValue("floorBands").jsonArray.map {
                it.jsonObject.getValue("fromFloor").jsonPrimitive.content.toInt()
            },
        )
        assertEquals(RUBY, mining.getValue("bars").jsonObject.getValue(GOLD_ORE).jsonPrimitive.content)
        // A current save passes through unchanged.
        val current = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject.getValue("state").jsonObject
        assertEquals(current, SaveCodec.deepCave(current))
    }
}
