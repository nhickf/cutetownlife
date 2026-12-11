package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** CTL-979: the shared day, away players and the day timer's end. */
class AwayTest {
    /**
     * A server world with two humans, `p1` (device "a", the host) and `p2` (device "b"), and the AI neighbours of the
     * other core roles, already in bed as core:ai's Neighbors leaves them at the day's start.
     */
    private fun twoHumans(): GameState {
        val world = GameState.newServer(seed = 11, humans = listOf(Role.FARMER, Role.VENDOR))
        val devices = mapOf("p1" to "a", "p2" to "b")
        var state = world.copy(players = world.players.map { it.copy(deviceId = devices[it.id]) })
        state = reduce(state, Action.SetHost("a")).state
        return state.neighboursAsleep()
    }

    /** The AI neighbours in bed, as core:ai's Neighbors leaves them once their day is played each morning. */
    private fun GameState.neighboursAsleep(): GameState {
        var state = this
        players.filter { !it.human && it.bedtime == null }.forEach { state = state.acted(it.id, Action.Sleep) }
        return state
    }

    private fun GameState.acted(playerId: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(playerId, action))
        assertNull(outcome.rejection, "$action by $playerId")
        return outcome.state
    }

    private fun GameState.world(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.at(playerId: String, clock: Clock): GameState = updatePlayer(playerId) {
        it.copy(clock = clock)
    }

    @Test
    fun oneAsleepAndOneAwayResolvesTheNight() {
        val start = twoHumans()
        val asleep = start.acted("p1", Action.Sleep)
        assertEquals(start.date, asleep.date) // p2 is up: the day waits
        val night = asleep.world(Action.SetAway("b", away = true))
        assertEquals(start.date.next(), night.date)
        val p2 = night.player("p2")
        assertEquals(AwaySince(1), p2.away) // still away the next morning
        assertNull(p2.bedtime)
        assertFalse(p2.mustChooseWake) // never counted as passing out
        assertEquals(p2.maxStamina(night.tunables), p2.stamina)
    }

    @Test
    fun goingAwayFirstThenTheOtherSleepingResolvesTheNight() {
        val start = twoHumans()
        val away = start.world(Action.SetAway("b", away = true))
        assertEquals(start.date, away.date) // p1 is still up
        assertEquals(listOf("p1"), dayWaitsFor(away))
        assertEquals(start.date.next(), away.acted("p1", Action.Sleep).date)
    }

    @Test
    fun oneUpKeepsTheDayWaiting() {
        val state = twoHumans().acted("p1", Action.Sleep)
        assertEquals(GameDate(1), state.date)
        assertEquals(listOf("p2"), dayWaitsFor(state))
    }

    @Test
    fun everyoneAwayDoesNotAdvance() {
        val start = twoHumans()
        val gone = start.world(Action.SetAway("a", away = true)).world(Action.SetAway("b", away = true))
        assertEquals(start.date, gone.date)
        assertTrue(dayWaitsFor(gone).isEmpty())
        // The first one back plays, and the night waits for them alone.
        val back = gone.world(Action.SetAway("a", away = false))
        assertNull(back.player("p1").away)
        assertEquals(listOf("p1"), dayWaitsFor(back))
        assertEquals(start.date.next(), back.acted("p1", Action.Sleep).date)
    }

    @Test
    fun awayKeepsTheFirstDayAndComingBackClearsIt() {
        val start = twoHumans()
        val day1 = start.world(Action.SetAway("b", away = true))
        val day2 = day1.acted("p1", Action.Sleep)
        assertEquals(GameDate(2), day2.date)
        val again = day2.neighboursAsleep().world(Action.SetAway("b", away = true))
        assertEquals(AwaySince(1), again.player("p2").away)
        // Away nights go on: the day waits only for p1.
        assertEquals(listOf("p1"), dayWaitsFor(again))
        val day3 = again.acted("p1", Action.Sleep)
        assertEquals(GameDate(3), day3.date)
        val back = day3.world(Action.SetAway("b", away = false))
        assertNull(back.player("p2").away)
        assertEquals(listOf("p1", "p2"), dayWaitsFor(back))
    }

    @Test
    fun timeUpBeforeMidnightWakesWithFullStamina() {
        val start = twoHumans().acted("p1", Action.Sleep).at("p2", Clock.at(22, 10))
        val night = start.world(Action.TimeUp("b"))
        assertEquals(GameDate(2), night.date)
        val p2 = night.player("p2")
        assertFalse(p2.mustChooseWake)
        assertEquals(p2.maxStamina(night.tunables), p2.stamina)
        assertEquals(Clock.DAY_START, p2.clock)
    }

    @Test
    fun timeUpAfterMidnightWakesWithTheLateSleepStamina() {
        val start = twoHumans().acted("p1", Action.Sleep).at("p2", Clock.at(1, 30))
        val night = start.world(Action.TimeUp("b"))
        assertEquals(GameDate(2), night.date)
        val p2 = night.player("p2")
        assertFalse(p2.mustChooseWake)
        assertEquals(90, night.tunables.lateSleepStamina)
        assertEquals(minOf(90, p2.maxStamina(night.tunables)), p2.stamina)
    }

    @Test
    fun timeUpNeverPassesOutAndPutsThePlayerToBedAtTheirClock() {
        // Down to 1 stamina and at 01:59: still a bedtime, not passing out.
        val start = twoHumans().at("p2", Clock.at(1, 59)).updatePlayer("p2") { it.copy(stamina = 1) }
        val timedOut = start.world(Action.TimeUp("b"))
        assertEquals(GameDate(1), timedOut.date) // p1 is still up
        assertEquals(Bedtime(Clock.at(1, 59), passedOut = false), timedOut.player("p2").bedtime)
        assertEquals(listOf("p1"), dayWaitsFor(timedOut))
        // A second TimeUp for a player in bed is refused; so is an unknown device.
        assertEquals(Rejection.Asleep, reduce(timedOut, Action.TimeUp("b")).rejection)
        assertEquals(Rejection.NoSuchDevice("z"), reduce(timedOut, Action.TimeUp("z")).rejection)
        assertEquals(Rejection.NoSuchDevice("z"), reduce(timedOut, Action.SetAway("z", away = true)).rejection)
        // The day's end then follows the other's bedtime.
        val night = timedOut.acted("p1", Action.Sleep)
        assertEquals(GameDate(2), night.date)
        assertFalse(night.player("p2").mustChooseWake)
        assertEquals(90, night.player("p2").stamina)
    }

    @Test
    fun timeUpGoesThroughAPendingWakeChoice() {
        val start = twoHumans().updatePlayer("p2") { it.copy(mustChooseWake = true, stamina = 0) }
        assertEquals(Rejection.WakeChoicePending, reduce(start, PlayerAction("p2", Action.Sleep)).rejection)
        val timedOut = start.world(Action.TimeUp("b"))
        assertEquals(Bedtime(Clock.DAY_START, passedOut = false), timedOut.player("p2").bedtime)
    }

    @Test
    fun dayWaitsForHumansNeitherAsleepNorAway() {
        val world = GameState.newServer(seed = 11, humans = listOf(Role.FARMER, Role.VENDOR))
        // AI neighbours not yet played are not waited for; both humans are.
        assertEquals(listOf("p1", "p2"), dayWaitsFor(world))
        val start = twoHumans()
        assertEquals(listOf("p1", "p2"), dayWaitsFor(start))
        assertEquals(listOf("p2"), dayWaitsFor(start.acted("p1", Action.Sleep)))
        assertEquals(listOf("p1"), dayWaitsFor(start.world(Action.SetAway("b", away = true))))
    }

    @Test
    fun offlinePlayIsUnchanged() {
        val solo = GameState.newFarmer(seed = 3)
        assertEquals(listOf(SOLO_PLAYER_ID), dayWaitsFor(solo))
        val night = reduce(solo, Action.Sleep).state
        assertEquals(GameDate(2), night.date)
        assertTrue(night.players.all { it.away == null })
    }

    @Test
    fun anAwayPlayerIsSavedAndAnOlderSaveHasNobodyAway() {
        val played = twoHumans().world(Action.SetAway("b", away = true))
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
        assertEquals(74, SaveCodec.CURRENT_VERSION)
        // A version 61 save: no player has `away`.
        val root = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = root.getValue("state").jsonObject
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "away") })
        val v61 = JsonObject(
            root + ("version" to JsonPrimitive(61)) + ("state" to JsonObject(state + ("players" to players))),
        )
        val decoded = SaveCodec.decode(v61.toString()) as DecodeResult.Ok
        assertEquals(61, decoded.fromVersion)
        assertTrue(decoded.state.players.all { it.away == null })
    }
}
