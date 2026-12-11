package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.common.NameProblem
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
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

/** CTL-978: joining a server world, the host and bans. */
class JoinWorldTest {
    private val look = listOf("body/5", "clothes/pants-1", "hair/wavy-0")

    /** A server world: the host's farmer `p1` (device "host") and the AI neighbours of the other core roles. */
    private fun hosted(maxPlayers: Int = DEFAULT_MAX_PLAYERS): GameState {
        val world = GameState.newServer(seed = 7, humans = listOf(Role.FARMER))
        val withDevice = world.copy(
            players = world.players.map { if (it.id == "p1") it.copy(deviceId = "host") else it },
        )
        return reduce(withDevice, Action.SetHost("host", maxPlayers)).state
    }

    private fun GameState.joined(action: Action.JoinWorld): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun join(deviceId: String, name: String = "Mara", role: Role = Role.VENDOR) =
        Action.JoinWorld(deviceId, name, role, look, Pronoun.SHE)

    @Test
    fun aDeviceJoiningOnDayOneGetsTheStarterKitAndNoGrant() {
        val world = hosted()
        val state = world.joined(join("phone-a", name = "  Mara  Cruz "))
        val mara = state.playerFor("phone-a")!!
        val kit = GameState.newVendor(seed = 7).players.single()
        assertEquals("p${world.players.size + 1}", mara.id)
        assertEquals("Mara Cruz", mara.name)
        assertEquals(Role.VENDOR, mara.role)
        assertTrue(mara.human)
        assertNull(mara.difficulty)
        assertEquals(kit.cash, mara.cash) // no grant on day 1
        assertEquals(kit.stall, mara.stall)
        assertEquals(kit.regulars, mara.regulars)
        assertEquals(kit.skillMilliXp, mara.skillMilliXp) // the tutorial bonus too
        assertEquals(1, mara.joinedDay)
        assertEquals(look, mara.look)
        assertEquals(Pronoun.SHE, mara.pronoun)
        assertTrue(mara.flowsToday.isEmpty())
        // Nobody leaves: the AI vendor stays.
        assertEquals(world.players, state.players.dropLast(1))
        assertTrue(state.players.any { it.isNeighbor && it.role == Role.VENDOR })
    }

    @Test
    fun aDeviceJoiningOnDayThirtyGetsTheKitAndTheGrantUpToFiftyThousand() {
        val day30 = hosted().copy(date = GameDate(30))
        val mara = day30.joined(join("phone-a", role = Role.FISHER)).playerFor("phone-a")!!
        val kit = GameState.newFisher(seed = 7).players.single()
        val worths = day30.players.map { day30.netWorth(it.id) }.sorted()
        val median = (worths[1] + worths[2]) / 2 // four players
        val grant = (median * 25 / 100).coerceAtMost(50_000)
        assertTrue(grant > 0)
        assertEquals(kit.cash + grant, mara.cash)
        assertEquals(mapOf(MoneyFlow.JOIN_GRANT to grant), mara.flowsToday)
        assertEquals(kit.tools, mara.tools)
        assertEquals(kit.fishing, mara.fishing)
        assertEquals(30, mara.joinedDay)
        // A rich village: the grant stops at ₱50,000.
        val rich = day30.copy(players = day30.players.map { it.copy(cash = 1_000_000) })
        val late = rich.joined(join("phone-b")).playerFor("phone-b")!!
        assertEquals(GameState.newVendor(seed = 7).players.single().cash + 50_000, late.cash)
    }

    @Test
    fun aJoinIsRefusedForABannedDeviceAFullWorldARejoinAndABadName() {
        val world = hosted(maxPlayers = 2).joined(join("phone-a"))
        assertEquals(Rejection.AlreadyJoined, reduce(world, join("phone-a", name = "Other")).rejection)
        assertEquals(Rejection.AlreadyJoined, world.joinRefusal("host", "Host"))
        assertEquals(Rejection.WorldFull(2), reduce(world, join("phone-b")).rejection)
        // AI neighbours never fill a seat: four of them and one human leave room for one more of two.
        val roomy = hosted(maxPlayers = 2)
        assertEquals(1, roomy.players.count { it.human })
        assertNull(roomy.joinRefusal("phone-b", "Mara"))
        assertEquals(Rejection.InvalidName(NameProblem.EMPTY), reduce(roomy, join("phone-b", name = " ")).rejection)
        assertEquals(
            Rejection.InvalidName(NameProblem.NOT_LETTERS),
            reduce(roomy, join("phone-b", name = "M4ra")).rejection,
        )
        val banned = reduce(roomy, PlayerAction("p1", Action.Ban("phone-b"))).state
        assertEquals(Rejection.Banned, reduce(banned, join("phone-b")).rejection)
        // A refused join changes nothing.
        assertEquals(banned, reduce(banned, join("phone-b")).state)
    }

    @Test
    fun onlyTheHostBansAndUnbansAndABannedPlayersThingsStay() {
        var state = hosted().joined(join("phone-a")).joined(join("phone-b", name = "Ben", role = Role.WORKER))
        val mara = state.playerFor("phone-a")!!
        val ben = state.playerFor("phone-b")!!
        // Not the host: refused. The host's own device can't be banned.
        assertEquals(Rejection.NotHost, reduce(state, PlayerAction(mara.id, Action.Ban("phone-b"))).rejection)
        assertEquals(Rejection.NotHost, reduce(state, PlayerAction(mara.id, Action.Unban("phone-b"))).rejection)
        assertEquals(Rejection.CantBanHost, reduce(state, PlayerAction("p1", Action.Ban("host"))).rejection)
        assertEquals(Rejection.NotBanned, reduce(state, PlayerAction("p1", Action.Unban("phone-b"))).rejection)
        // The host bans Ben: no clock, his stall and goods stay.
        state = reduce(state, PlayerAction("p1", Action.Ban("phone-b"))).state
        assertEquals(setOf("phone-b"), state.banned)
        assertEquals(ben, state.playerFor("phone-b"))
        assertEquals(hosted().players.first { it.id == "p1" }.clock, state.players.first { it.id == "p1" }.clock)
        assertEquals(Rejection.AlreadyBanned, reduce(state, PlayerAction("p1", Action.Ban("phone-b"))).rejection)
        // Unbanned, a new device of his may join.
        state = reduce(state, PlayerAction("p1", Action.Unban("phone-b"))).state
        assertTrue(state.banned.isEmpty())
        assertNull(state.joinRefusal("phone-c", "Ben"))
    }

    @Test
    fun aWorldNeverHostedHasNoHostAndBansNobody() {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        assertNull(solo.hostDeviceId)
        assertFalse(solo.isHost(SOLO_PLAYER_ID))
        assertEquals(Rejection.NotHost, reduce(solo, Action.Ban("phone-a")).rejection)
        assertNull(solo.playerFor("phone-a"))
        assertEquals(DEFAULT_MAX_PLAYERS, solo.maxPlayers)
        assertEquals(4, reduce(solo, Action.SetHost("host", PHONE_HOST_MAX_PLAYERS)).state.maxPlayers)
    }

    @Test
    fun aJoinedWorldIsSavedAndAnOlderSaveHasNoHostNoBansAndEightSeats() {
        val played = reduce(hosted().joined(join("phone-a")), PlayerAction("p1", Action.Ban("phone-z"))).state
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
        assertEquals(80, SaveCodec.CURRENT_VERSION)
        // A version 60 save: no device ids, looks or pronouns, no host, bans or seats.
        val root = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = root.getValue("state").jsonObject
        val players = JsonArray(
            state.getValue("players").jsonArray.map {
                JsonObject(it.jsonObject - setOf("deviceId", "look", "pronoun"))
            },
        )
        val v60 = JsonObject(
            root + ("version" to JsonPrimitive(60)) +
                ("state" to JsonObject(state - setOf("hostDeviceId", "banned", "maxPlayers") + ("players" to players))),
        )
        val decoded = SaveCodec.decode(v60.toString()) as DecodeResult.Ok
        assertEquals(60, decoded.fromVersion)
        assertNull(decoded.state.hostDeviceId)
        assertTrue(decoded.state.banned.isEmpty())
        assertEquals(8, decoded.state.maxPlayers)
        assertTrue(decoded.state.players.all { it.deviceId == null && it.look.isEmpty() && it.pronoun == null })
    }
}
