package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.BED
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.CHAIR
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.CHEST
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.KITCHEN_COUNTER
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.TABLE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * CTL-854 (D-805): furniture in the engine. House 1's room is 8 × 7: floor columns 1..6, rows 2..5, the door at
 * (3, 6), its front tile (3, 5); the starter bed covers (5..6, 2..3) and the chest (2..3, 2).
 */
class FurnitureTest {
    private val t = Balance.DEFAULT
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refusal(action: Action): Rejection? = reduce(this, action).rejection

    private val home = GameState.newFarmer(seed = 1)

    /** [home] with [kinds] in the box. */
    private fun boxed(vararg kinds: FurnitureKind) = home.withPlayer { p ->
        p.copy(furniture = p.furniture.copy(box = kinds.toList().groupingBy { it }.eachCount()))
    }

    private val shopping = home.withPlayer { it.copy(cash = 10_000, clock = Clock.at(8, 0)) }

    @Test
    fun aNewPlayerHasTheStarterBedAndChestAndAnEmptyBox() {
        val furniture = home.player.furniture
        assertEquals(listOf(Placement(BED, 5, 2), Placement(CHEST, 2, 2)), furniture.placed)
        assertEquals(emptyMap(), furniture.box)
        assertEquals(0, furniture.houseLevel)
        GameState.newSolo(seed = 1, role = Role.FARMER).players.forEach { assertEquals(Furnishings(), it.furniture) }
    }

    @Test
    fun everyStarterLayoutPassesTheRules() {
        HouseRooms.rooms.forEach { room ->
            room.starter.forEachIndexed { i, piece ->
                assertNull(placementRefusal(room, room.starter, piece, moving = i), "${room.map}: $piece")
            }
        }
    }

    @Test
    fun pricesAreD805sStartingValuesAndTheBedIsNotForSale() {
        val prices = mapOf(
            CHAIR to 300L,
            FurnitureKind.SMALL_PLANT to 300L,
            FurnitureKind.PLANT to 500L,
            TABLE to 800L,
            CHEST to 1_000L,
            FurnitureKind.WARDROBE to 1_500L,
            KITCHEN_COUNTER to 2_000L,
            // CTL-1017: the Trades workbench.
            FurnitureKind.WORKBENCH to 2_500L,
        )
        assertEquals(prices, t.furniture.prices)
        assertNull(home.furniturePrice(BED))
        assertEquals(Rejection.NotForSale(BED), shopping.refusal(Action.BuyFurniture(BED)))
    }

    @Test
    fun buyingPutsThePieceInTheBoxAtTheErrandsCost() {
        val bought = shopping.act(Action.BuyFurniture(TABLE))
        assertEquals(mapOf(TABLE to 1), bought.player.furniture.box)
        assertEquals(10_000L - 800, bought.player.cash)
        assertEquals(-800L, bought.player.flowsToday[MoneyFlow.FURNITURE])
        assertEquals(FlowClass.SINK, MoneyFlow.FURNITURE.flowClass)
        assertEquals(Clock.at(8, 10), bought.player.clock)
        assertEquals(2, bought.act(Action.BuyFurniture(TABLE)).player.furniture.owned(TABLE))
        // Inflated like the Hardware Store's other prices.
        val inflated = shopping.copy(priceIndexPermille = 1_100).act(Action.BuyFurniture(TABLE))
        assertEquals(10_000L - 880, inflated.player.cash)
    }

    @Test
    fun buyingIsRefusedOutOfHoursAndWithoutCash() {
        assertEquals(Rejection.HardwareStoreClosed, home.refusal(Action.BuyFurniture(CHAIR))) // 05:00
        val late = shopping.withPlayer { it.copy(clock = Clock.at(17, 55)) }
        assertEquals(Rejection.HardwareStoreClosed, late.refusal(Action.BuyFurniture(CHAIR)))
        val poor = shopping.withPlayer { it.copy(cash = 200) }
        assertEquals(Rejection.NotEnoughCash(needed = 300, available = 200), poor.refusal(Action.BuyFurniture(CHAIR)))
    }

    @Test
    fun placingTakesThePieceFromTheBoxAndNoClock() {
        val placed = boxed(TABLE).act(Action.PlaceFurniture(TABLE, 1, 4, flipped = true))
        assertEquals(Placement(TABLE, 1, 4, flipped = true), placed.player.furniture.placed.last())
        assertEquals(emptyMap(), placed.player.furniture.box)
        assertEquals(home.player.clock, placed.player.clock)
        assertEquals(home.player.stamina, placed.player.stamina)
        assertEquals(Rejection.NotInBox(TABLE), placed.refusal(Action.PlaceFurniture(TABLE, 1, 5)))
    }

    @Test
    fun notOnFloor() {
        val state = boxed(CHAIR)
        listOf(0 to 3, 7 to 3, 3 to 1, 3 to 0, 3 to 6, 20 to 20, -1 to 2).forEach { (x, y) ->
            assertEquals(Rejection.NotOnFloor, state.refusal(Action.PlaceFurniture(CHAIR, x, y)), "($x, $y)")
        }
        // A table half on the east wall.
        assertEquals(Rejection.NotOnFloor, boxed(TABLE).refusal(Action.PlaceFurniture(TABLE, 6, 4)))
    }

    @Test
    fun spotTaken() {
        assertEquals(Rejection.SpotTaken, boxed(CHAIR).refusal(Action.PlaceFurniture(CHAIR, 6, 3))) // the bed
        assertEquals(Rejection.SpotTaken, boxed(TABLE).refusal(Action.PlaceFurniture(TABLE, 3, 2))) // the chest
    }

    @Test
    fun keepDoorPath() {
        assertEquals(Rejection.KeepDoorPath, boxed(CHAIR).refusal(Action.PlaceFurniture(CHAIR, 3, 5)))
        assertEquals(Rejection.KeepDoorPath, boxed(TABLE).refusal(Action.PlaceFurniture(TABLE, 2, 5)))
    }

    @Test
    fun aTableAcrossTheDoorPathKeepsTheBedFromTheDoor() {
        // The counter covers row 4 from column 3 to 6, under the bed; the way round it is columns 1..2.
        val counter = boxed(KITCHEN_COUNTER, TABLE, CHAIR).act(Action.PlaceFurniture(KITCHEN_COUNTER, 3, 4))
        // A table on columns 1..2 closes the row: nothing joins the door to the bed.
        assertEquals(Rejection.KeepBedPath, counter.refusal(Action.PlaceFurniture(TABLE, 1, 4)))
        // A chair there leaves one tile open, and that is enough.
        assertNull(counter.refusal(Action.PlaceFurniture(CHAIR, 1, 4)))
    }

    @Test
    fun keepUsePathToEveryChest() {
        // The chest in the corner, a table under it: only (3, 2) still reaches it.
        val corner = boxed(TABLE, CHAIR).act(Action.MoveFurniture(1, 1, 2)).act(Action.PlaceFurniture(TABLE, 1, 3))
        assertEquals(Rejection.KeepUsePath(CHEST), corner.refusal(Action.PlaceFurniture(CHAIR, 3, 2)))
        // Moving a piece is held to the same rule.
        val chair = corner.act(Action.PlaceFurniture(CHAIR, 4, 4))
        assertEquals(Rejection.KeepUsePath(CHEST), chair.refusal(Action.MoveFurniture(3, 3, 2)))
    }

    @Test
    fun ctl871_keepUsePathToTheKitchenCounter() {
        // The chest moved to (5..6, 5), the counter along the back wall (1..4, 2): row 3 under it is its only way in.
        val kitchen = boxed(KITCHEN_COUNTER, CHAIR, CHAIR, CHAIR, CHAIR)
            .act(Action.MoveFurniture(1, 5, 5))
            .act(Action.PlaceFurniture(KITCHEN_COUNTER, 1, 2))
            .act(Action.PlaceFurniture(CHAIR, 1, 3))
            .act(Action.PlaceFurniture(CHAIR, 2, 3))
            .act(Action.PlaceFurniture(CHAIR, 3, 3))
        // The last chair under it would shut the stove off from the door (the bed is still reached from row 4).
        assertEquals(Rejection.KeepUsePath(KITCHEN_COUNTER), kitchen.refusal(Action.PlaceFurniture(CHAIR, 4, 3)))
        assertNull(kitchen.refusal(Action.PlaceFurniture(CHAIR, 1, 5)))
        // Moving a chair there is held to the same rule.
        val moved = kitchen.act(Action.PlaceFurniture(CHAIR, 1, 5))
        val last = moved.player.furniture.placed.lastIndex
        assertEquals(Rejection.KeepUsePath(KITCHEN_COUNTER), moved.refusal(Action.MoveFurniture(last, 4, 3)))
    }

    @Test
    fun movingAndFlipping() {
        val moved = home.act(Action.MoveFurniture(0, 4, 2, flipped = true))
        assertEquals(Placement(BED, 4, 2, flipped = true), moved.player.furniture.placed[0])
        // A piece may move onto its own old tiles.
        assertNull(home.refusal(Action.MoveFurniture(0, 5, 3)))
        assertEquals(Rejection.SpotTaken, home.refusal(Action.MoveFurniture(0, 3, 2)))
        assertEquals(Rejection.NoSuchPiece(5), home.refusal(Action.MoveFurniture(5, 1, 1)))
        assertEquals(home.player.clock, moved.player.clock)
    }

    @Test
    fun theBedAndTheLastChestStayButASecondChestCanBeStored() {
        assertEquals(Rejection.NeedYourBed, home.refusal(Action.StoreFurniture(0)))
        assertEquals(Rejection.NeedYourChest, home.refusal(Action.StoreFurniture(1)))
        val two = boxed(CHEST).act(Action.PlaceFurniture(CHEST, 1, 5))
        val stored = two.act(Action.StoreFurniture(1))
        assertEquals(listOf(Placement(BED, 5, 2), Placement(CHEST, 1, 5)), stored.player.furniture.placed)
        assertEquals(mapOf(CHEST to 1), stored.player.furniture.box)
        assertEquals(Rejection.NeedYourChest, stored.refusal(Action.StoreFurniture(1)))
        assertEquals(Rejection.NoSuchPiece(2), stored.refusal(Action.StoreFurniture(2)))
    }

    @Test
    fun theHouseGrowsOvernightAndValidPiecesKeepTheirTiles() {
        val layout = boxed(TABLE, CHAIR).act(Action.PlaceFurniture(TABLE, 1, 4)).act(Action.PlaceFurniture(CHAIR, 4, 3))
        val bought = layout.withPlayer { it.copy(houseUpgrade1 = true) }
        assertEquals(0, bought.player.furniture.houseLevel) // until the builders finish overnight
        val morning = bought.act(Action.Sleep)
        assertEquals(1, morning.player.furniture.houseLevel)
        assertEquals(layout.player.furniture.placed, morning.player.furniture.placed)
        assertFalse(morning.lastNight!!.players.single().furnitureBoxed)
        // Upgrades 1 and 2 on the same day: house 1 to house 3 in one night.
        val both = layout.withPlayer { it.copy(houseUpgrade1 = true, houseUpgrade2 = true) }.act(Action.Sleep)
        assertEquals(2, both.player.furniture.houseLevel)
        assertEquals(layout.player.furniture.placed, both.player.furniture.placed)
    }

    @Test
    fun aPieceThatBreaksARuleInTheNewRoomGoesToTheBox() {
        // House 1's wall row 6 is house 2's floor, and (5, 6) its door's front tile; the bed reaching into house 1's
        // east wall (column 7) is fine in house 2. A layout no rule allows in house 1, made by hand.
        val odd = Furnishings(
            placed = listOf(
                Placement(BED, 9, 2),
                Placement(CHEST, 2, 2),
                Placement(CHAIR, 5, 6),
                Placement(CHAIR, 1, 5),
            ),
        )
        val (grown, boxed) = odd.grownTo(1)
        assertTrue(boxed)
        // The bed at (9, 2) would be on house 2's east wall: it goes to house 2's starter tile instead of the box.
        assertEquals(
            listOf(Placement(BED, 8, 2), Placement(CHEST, 2, 2), Placement(CHAIR, 1, 5)),
            grown.placed,
        )
        assertEquals(mapOf(CHAIR to 1), grown.box)
        assertEquals(1, grown.houseLevel)

        val night = home.withPlayer { it.copy(houseUpgrade1 = true, furniture = odd) }.act(Action.Sleep)
        assertTrue(night.lastNight!!.players.single().furnitureBoxed)
        assertEquals(grown, night.player.furniture)
    }

    @Test
    fun boughtFurnitureCountsInNetWorthLikeAnUpgrade() {
        val before = home.netWorth(SOLO_PLAYER_ID)
        val owned = boxed(TABLE, CHEST)
        assertEquals(before + (800 + 1_000) * t.assetResalePercent / 100, owned.netWorth(SOLO_PLAYER_ID))
    }

    @Test
    fun furnitureAndItsPricesSurviveASave() {
        val custom = boxed(TABLE, CHAIR).act(Action.PlaceFurniture(TABLE, 1, 4, flipped = true))
            .let { it.copy(tunables = it.tunables.copy(furniture = FurnitureTunables(mapOf(CHAIR to 350L)))) }
        assertEquals(DecodeResult.Ok(custom, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(custom)))
    }

    /** [played] as version 18 wrote it: no furniture tunables, no furniture on the players. */
    private fun asVersion18(played: GameState): String {
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject - "furniture"
        val players = (state.getValue("players") as JsonArray).map { JsonObject(it.jsonObject - "furniture") }
        val older = JsonObject(state + ("tunables" to JsonObject(tunables)) + ("players" to JsonArray(players)))
        return JsonObject(mapOf("version" to JsonPrimitive(18), "state" to older)).toString()
    }

    @Test
    fun aVersion18SaveGetsTheStarterLayoutOfItsHouseAndAnEmptyBox() {
        val played = home.act(Action.Sleep)
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(asVersion18(played)))
        assertEquals(18, result.fromVersion)
        assertEquals(played, result.state)
        assertEquals(FurnitureTunables(), result.state.tunables.furniture)

        val upgraded = played.withPlayer { it.copy(houseUpgrade1 = true, houseUpgrade2 = true) }
        val migrated = assertIs<DecodeResult.Ok>(SaveCodec.decode(asVersion18(upgraded))).state.player.furniture
        assertEquals(Furnishings.starter(2), migrated)
        assertEquals(HouseRooms.starter(2), migrated.placed)
        assertEquals(emptyMap(), migrated.box)
        val one = played.withPlayer { it.copy(houseUpgrade1 = true) }
        assertEquals(
            Furnishings.starter(1),
            assertIs<DecodeResult.Ok>(SaveCodec.decode(asVersion18(one))).state.player.furniture,
        )
        assertEquals(89, SaveCodec.CURRENT_VERSION)
    }
}
