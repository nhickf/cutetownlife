package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class MultiplayerTest {
    /** Two vendors in one village: p1 and p2, both at 05:00. */
    private val twoPlayers: GameState = GameState.newVendor(seed = 1).let { state ->
        val p1 = state.players.single()
        state.copy(players = listOf(p1, p1.copy(id = "p2", name = "Second")))
    }

    private fun GameState.p(id: String): Player = players.first { it.id == id }

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id $action")
        return outcome.state
    }

    private fun GameState.withPlayer(id: String, change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    @Test
    fun twoPlayersActOnTheirOwnClocksAndTheNightWaitsForBoth() {
        var state = twoPlayers.act("p1", Action.Walk(60)).act("p2", Action.Walk(180))
        assertEquals(Clock.at(6, 0), state.p("p1").clock)
        assertEquals(Clock.at(8, 0), state.p("p2").clock)

        state = state.act("p1", Action.Sleep)
        assertEquals(GameDate(1), state.date, "p2 is still awake")
        assertEquals(Clock.at(6, 0), state.p("p1").bedtime!!.at)
        assertEquals(
            Outcome(state, Rejection.Asleep, playerId = "p1"),
            reduce(state, PlayerAction("p1", Action.Walk(5))),
        )

        state = state.act("p2", Action.Walk(30)).act("p2", Action.Sleep)
        assertEquals(GameDate(2), state.date)
        state.players.forEach { player ->
            assertEquals(Clock.DAY_START, player.clock)
            assertNull(player.bedtime)
            assertEquals(Balance.MAX_STAMINA, player.stamina)
        }
        assertEquals(listOf("p1", "p2"), state.lastNight!!.players.map { it.playerId })
    }

    @Test
    fun aStallStockedByPlayerTwoAtElevenGetsItsOwnShare() {
        // p1 is busy elsewhere at another time; p2 stocks so the listing is on display at 11:00.
        val state = twoPlayers
            .withPlayer("p2") { it.copy(regulars = 0, inventory = Inventory.of(TOMATO to 1_000L)) }
            .act("p1", Action.Walk(30))
            .act("p2", Action.Walk(345)) // 05:00 + 5:45 = 10:45
            .act("p2", Action.StockStall(TOMATO, 1_000, Tier.FAIR))
        assertEquals(Clock.at(11, 0), state.p("p2").stall!!.listings.single().stockedAt)
        assertEquals(0.46, StallSales.reachableShare(Balance.DEFAULT, Clock.at(11, 0)), 1e-9)
        // From 11:00 it meets the buyers still to come (46% of the day's), beside the NPC vendors.
        val sold = StallSales.resolve(state).sales.single { it.playerId == "p2" }.sold
        assertTrue(sold in 1..46, "$sold")
    }

    @Test
    fun eachPlayerWakesWithTheStaminaOfTheirOwnNight() {
        val late = twoPlayers.withPlayer("p1") { it.copy(clock = Clock.at(23, 30)) }
            .withPlayer("p2") { it.copy(clock = Clock.at(0, 30)) }
            .act("p1", Action.Sleep)
            .act("p2", Action.Sleep)
        assertEquals(100, late.p("p1").stamina)
        assertEquals(90, late.p("p2").stamina)

        val passedOut = twoPlayers.withPlayer("p2") { it.copy(clock = Clock.at(1, 30)) }
            .act("p1", Action.Sleep)
            .act("p2", Action.Walk(30))
        assertEquals(GameDate(2), passedOut.date)
        assertTrue(passedOut.p("p2").mustChooseWake)
        assertEquals(false, passedOut.p("p1").mustChooseWake)
    }

    @Test
    fun passingOutWaitsForTheOthersToo() {
        val state = twoPlayers.withPlayer("p2") { it.copy(clock = Clock.at(1, 30)) }.act("p2", Action.Walk(30))
        assertEquals(GameDate(1), state.date)
        assertEquals(Bedtime(Clock.DAY_END, passedOut = true), state.p("p2").bedtime)
        assertEquals(Rejection.Asleep, reduce(state, PlayerAction("p2", Action.Walk(1))).rejection)
    }

    @Test
    fun rejectionsNameThePlayer() {
        val outcome = reduce(twoPlayers, PlayerAction("p2", Action.Harvest(9)))
        assertEquals(Outcome(twoPlayers, Rejection.NoSuchPlot(9), playerId = "p2"), outcome)

        val unknown = reduce(twoPlayers, PlayerAction("p9", Action.Sleep))
        assertEquals(Outcome(twoPlayers, Rejection.UnknownPlayer("p9"), playerId = "p9"), unknown)
    }

    @Test
    fun theOnePlayerShortcutIsPlayerOne() {
        val solo = GameState.newFarmer(seed = 4)
        val actions = listOf(Action.Plant(0, TOMATO), Action.Water(0), Action.Walk(90), Action.Sleep)
        var viaShortcut = solo
        var viaPlayerAction = solo
        actions.forEach {
            viaShortcut = reduce(viaShortcut, it).state
            viaPlayerAction = reduce(viaPlayerAction, PlayerAction(SOLO_PLAYER_ID, it)).state
        }
        assertEquals(viaShortcut, viaPlayerAction)
        assertEquals(Outcome(solo, Rejection.NothingToWater(1)), reduce(solo, Action.Water(1)))
        assertEquals("p1", reduce(solo, PlayerAction(SOLO_PLAYER_ID, Action.Water(1))).playerId)
    }

    // The save migration to version 2.

    private fun asVersionOne(state: GameState, change: (JsonObject) -> JsonObject = { it }): String {
        val envelope = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val oldState = change(envelope.getValue("state").jsonObject)
        return JsonObject(envelope + ("version" to JsonPrimitive(1)) + ("state" to oldState)).toString()
    }

    private val owing = GameState.newVendor(seed = 2).withPlayer(SOLO_PLAYER_ID) {
        it.copy(debt = 300, unpaidRentDays = 3, clock = Clock.at(9, 0), stamina = 40)
    }

    @Test
    fun aVersionOneSaveLoadsAndKeepsItsDebt() {
        val result = SaveCodec.decode(asVersionOne(owing))
        assertIs<DecodeResult.Ok>(result)
        assertEquals(1, result.fromVersion)
        assertEquals(owing, result.state)
        assertTrue(result.state.p(SOLO_PLAYER_ID).stallSuspended(Balance.DEFAULT))
    }

    @Test
    fun aWorldClockInAVersionOneSaveMovesOntoPlayerOne() {
        val text = asVersionOne(owing) { state ->
            val players = state.getValue("players").jsonArray
            val p1 = JsonObject(players.first().jsonObject - "clock" - "stamina")
            JsonObject(
                state + ("players" to JsonArray(listOf(p1))) +
                    ("clock" to JsonPrimitive(Clock.at(9, 0).minutes)) + ("stamina" to JsonPrimitive(40)),
            )
        }
        val result = SaveCodec.decode(text)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(owing, result.state)
    }
}
