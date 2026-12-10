package com.creativegrpcx.cutetownlife.core.netplay

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.sim.newServer
import com.creativegrpcx.cutetownlife.core.sim.playerFor
import com.creativegrpcx.cutetownlife.core.sim.reduce
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HostSessionTest {
    private val versions = Versions("0.1.0", PROTOCOL_VERSION)
    private val saved = mutableListOf<GameState>()

    private fun session(password: String? = null, timer: DayTimer = DayTimer.OFF, maxPlayers: Int = 8): HostSession {
        val start = reduce(GameState.newServer(seed = 5, humans = emptyList()), Action.SetHost("d-a", maxPlayers)).state
        val config = HostConfig("w-1", "Bagong Nayon", versions, password, timer)
        return HostSession(start, config) {
            saved += it
            true
        }
    }

    private fun hello(device: String, pw: String? = null, game: String = "0.1.0") =
        ClientMessage.Hello(game, PROTOCOL_VERSION, device, pw)

    private var seq = 0L

    private fun HostSession.act(device: String, action: Action, now: Long = 0): List<Outgoing> =
        onAct(device, ClientMessage.Act(action, ++seq), now)

    /** [devices] say hello and join, each with its own role. */
    private fun HostSession.joinAll(vararg devices: String, pw: String? = null): HostSession = apply {
        val roles = listOf(Role.FARMER, Role.VENDOR, Role.FISHER)
        devices.forEachIndexed { i, device ->
            onHello(hello(device, pw), 0)
            val reply = act(device, Action.JoinWorld(device, "Player ${"ABC"[i]}", roles[i])).first()
            assertTrue(reply.message is ServerMessage.Accepted, "$device joins: $reply")
        }
    }

    private fun HostSession.idOf(device: String) = state.playerFor(device)!!.id

    private fun List<Outgoing>.to(device: String) = filter { it.to == device }.map { it.message }

    @Test
    fun helloWelcomesOrRefuses() {
        val host = session(password = "sampaguita", maxPlayers = 2)
        // A version difference first, then the password.
        assertEquals(
            ServerMessage.Refused(RefusedReason.OtherVersion(versions)),
            host.onHello(hello("d-a", game = "0.0.9"), 0).single().message,
        )
        assertEquals(ServerMessage.Refused(RefusedReason.NoPassword), host.onHello(hello("d-a"), 0).single().message)
        assertEquals(
            ServerMessage.Refused(RefusedReason.WrongPassword),
            host.onHello(hello("d-a", "rose"), 0).single().message,
        )
        assertTrue(host.connected.isEmpty())
        // The right password: welcome, no player yet.
        val welcome = host.onHello(hello("d-a", "sampaguita"), 0).single().message as ServerMessage.Welcome
        assertEquals("w-1", welcome.worldId)
        assertEquals("Bagong Nayon", welcome.worldName)
        assertNull(welcome.you)
        host.joinAll("d-a", "d-b", pw = "sampaguita")
        // Two humans of two: a new device is refused, a player's device comes back.
        assertEquals(
            ServerMessage.Refused(RefusedReason.Full),
            host.onHello(hello("d-c", "sampaguita"), 0).single().message,
        )
        val back = host.onHello(hello("d-b", "sampaguita"), 0).single().message as ServerMessage.Welcome
        assertEquals(host.idOf("d-b"), back.you)
        // Banned by the host's player.
        assertTrue(host.act("d-a", Action.Ban("d-b")).first().message is ServerMessage.Accepted)
        assertEquals(
            ServerMessage.Refused(RefusedReason.Banned),
            host.onHello(hello("d-b", "sampaguita"), 0).single().message,
        )
    }

    @Test
    fun aDeviceActsOnlyForItself() {
        val host = session().joinAll("d-a", "d-b")
        val b = host.idOf("d-b")
        fun refusal(out: List<Outgoing>) = (out.single().message as ServerMessage.Rejected).refusal
        assertEquals(Rejection.NotYours, refusal(host.act("d-a", Action.SetAway("d-b", true))))
        assertEquals(Rejection.NotYours, refusal(host.act("d-a", Action.TimeUp("d-b"))))
        assertEquals(Rejection.NotYours, refusal(host.act("d-a", Action.SetHost("d-a"))))
        assertEquals(Rejection.NotYours, refusal(host.act("d-a", Action.JoinWorld("d-z", "Zed", Role.WORKER))))
        assertNull(host.state.players.first { it.id == b }.away)
        // A welcomed device with no player may only join; one without a hello is ignored.
        host.onHello(hello("d-c"), 0)
        assertEquals(Rejection.NoSuchDevice("d-c"), refusal(host.act("d-c", Action.Sleep)))
        assertTrue(host.act("d-x", Action.Sleep).isEmpty())
        // A's sleep is A's alone: B is still up, both devices hear of it.
        val out = host.act("d-a", Action.Sleep)
        assertTrue(out.to("d-a").first() is ServerMessage.Accepted)
        assertTrue(out.to("d-b").single() is ServerMessage.StateChanged)
        assertNotNull(host.state.playerFor("d-a")!!.bedtime)
        assertNull(host.state.playerFor("d-b")!!.bedtime)
    }

    @Test
    fun bothSleepOneNightAndASave() {
        val host = session().joinAll("d-a", "d-b")
        // The neighbours played the first day as soon as a human joined.
        assertTrue(host.state.players.filter { it.isNeighbor }.all { it.bedtime != null })
        val day = host.state.date.day
        host.act("d-a", Action.Sleep)
        assertEquals(day, host.state.date.day)
        assertTrue(saved.isEmpty())
        host.act("d-b", Action.Sleep)
        assertEquals(day + 1, host.state.date.day)
        assertEquals(1, host.nightsSaved)
        assertEquals(day + 1, saved.single().date.day)
        // The next morning the neighbours played again before the humans.
        assertTrue(host.state.players.filter { it.isNeighbor }.all { it.bedtime != null })
        host.act("d-a", Action.Sleep)
        host.act("d-b", Action.Sleep)
        assertEquals(listOf(day + 1, day + 2), saved.map { it.date.day })
    }

    @Test
    fun theTimerStartsWithTheFirstSleeperAndEndsTheDay() {
        val host = session(timer = DayTimer.TEN).joinAll("d-a", "d-b", "d-c")
        val day = host.state.date.day
        assertNull(host.timerEnds)
        host.act("d-a", Action.Sleep, now = 1_000)
        val ends = 1_000 + 10 * 60_000L
        assertEquals(ends, host.timerEnds)
        // A second sleeper doesn't restart it.
        host.act("d-b", Action.Sleep, now = 5_000)
        assertEquals(ends, host.timerEnds)
        assertTrue(host.onTick(ends - DayTimer.WARNING_MILLIS - 1).isEmpty())
        val warning = host.onTick(ends - DayTimer.WARNING_MILLIS)
        val c = host.idOf("d-c")
        assertEquals(3, warning.size)
        warning.forEach {
            assertEquals(ServerMessage.TimerWarning(DayTimer.WARNING_MILLIS, listOf(c)), it.message)
        }
        assertTrue(host.onTick(ends - 1_000).isEmpty(), "one warning a day")
        assertEquals(day, host.state.date.day)
        val end = host.onTick(ends)
        assertEquals(day + 1, host.state.date.day)
        assertEquals(3, end.count { it.message is ServerMessage.StateChanged })
        assertNull(host.timerEnds)
        assertEquals(1, saved.size)
    }

    @Test
    fun theTimerOffWaitsForEveryone() {
        val host = session().joinAll("d-a", "d-b")
        host.act("d-a", Action.Sleep, now = 0)
        assertNull(host.timerEnds)
        host.onTick(60 * 60_000L)
        assertNull(host.state.playerFor("d-b")!!.bedtime)
    }

    @Test
    fun aDropInsideTheGraceIsNotAway() {
        val host = session().joinAll("d-a", "d-b", "d-c")
        host.onDisconnect("d-c", now = 10_000)
        assertEquals(setOf("d-a", "d-b"), host.connected)
        assertTrue(host.onTick(10_000 + 29_999).isEmpty())
        assertNull(host.state.playerFor("d-c")!!.away)
        val welcome = host.onHello(hello("d-c"), 10_000 + 29_999).first().message as ServerMessage.Welcome
        assertEquals(host.idOf("d-c"), welcome.you)
        // Back in time: the grace ends with nothing to do.
        assertTrue(host.onTick(10_000 + 60_000).isEmpty())
        assertNull(host.state.playerFor("d-c")!!.away)
    }

    @Test
    fun aDropPastTheGraceIsAwayAndTheDayGoesOn() {
        val host = session().joinAll("d-a", "d-b", "d-c")
        val day = host.state.date.day
        host.onDisconnect("d-c", now = 10_000)
        val out = host.onTick(10_000 + 30_000)
        assertNotNull(host.state.playerFor("d-c")!!.away)
        assertEquals(setOf("d-a", "d-b"), out.map { it.to }.toSet())
        assertTrue(out.all { it.message is ServerMessage.StateChanged })
        // The others sleep: the night runs without C.
        host.act("d-a", Action.Sleep)
        host.act("d-b", Action.Sleep)
        assertEquals(day + 1, host.state.date.day)
        // C comes back: here again, with the night it missed.
        val back = host.onHello(hello("d-c"), 100_000)
        val welcome = back.to("d-c").single() as ServerMessage.Welcome
        assertNull(host.state.playerFor("d-c")!!.away)
        assertNull(welcome.state.playerFor("d-c")!!.away)
        assertEquals(1, welcome.awayNights.size)
        assertTrue(back.to("d-a").single() is ServerMessage.StateChanged)
    }

    @Test
    fun byeIsAwayAtOnce() {
        val host = session().joinAll("d-a", "d-b")
        host.onMessage("d-b", ClientMessage.Bye, now = 0)
        assertNotNull(host.state.playerFor("d-b")!!.away)
        assertEquals(setOf("d-a"), host.connected)
    }

    @Test
    fun chatIsRelayedAndRateLimited() {
        val host = session().joinAll("d-a", "d-b")
        val before = host.state
        val wave = ClientMessage.Chat(ChatMessage(ChatId.WAVE))
        val a = host.idOf("d-a")
        val out = host.onChat("d-a", wave, now = 10_000)
        assertEquals(setOf("d-a", "d-b"), out.map { it.to }.toSet())
        out.forEach { assertEquals(ServerMessage.Chat(a, wave.message), it.message) }
        assertTrue(host.onChat("d-a", wave, now = 11_999).isEmpty(), "one line every 2 s")
        assertEquals(2, host.onChat("d-b", wave, now = 11_999).size, "a limit a player")
        assertEquals(2, host.onChat("d-a", wave, now = 12_000).size)
        // A line the rules refuse is dropped; chat never touches the world.
        assertTrue(host.onChat("d-b", ClientMessage.Chat(ChatMessage(ChatId.SELLING)), now = 20_000).isEmpty())
        assertEquals(before, host.state)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun anEmptyServerDoesNotPlayItsDays() {
        val host = session()
        val day = host.state.date.day
        assertFalse(host.state.players.any { it.bedtime != null })
        host.onTick(3_600_000)
        assertEquals(day, host.state.date.day)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun timerWarningCrossesTheWire() {
        val message = ServerMessage.TimerWarning(120_000, listOf("p6"))
        assertEquals(message, Wire.decodeServer(Wire.encode(message)))
    }

    @Test
    fun spotsArePassedOnAndWelcomed() {
        val host = session().joinAll("d-a", "d-b")
        val spot = PlayerSpot("village-v1", 12, 7)
        val out = host.onMoved("d-a", ClientMessage.Moved(spot))
        // Every other device hears it; the mover doesn't.
        assertEquals(listOf(ServerMessage.Moved(host.idOf("d-a"), spot)), out.to("d-b"))
        assertTrue(out.to("d-a").isEmpty())
        assertEquals(spot, host.lastSpots[host.idOf("d-a")])
        // The same spot again sends nothing; a device with no hello nothing either.
        assertTrue(host.onMoved("d-a", ClientMessage.Moved(spot)).isEmpty())
        assertTrue(host.onMessage("d-x", ClientMessage.Moved(spot), 0).isEmpty())
        // A device coming back is welcomed with the spots.
        val welcome = host.onHello(hello("d-b"), 0).first().message as ServerMessage.Welcome
        assertEquals(mapOf(host.idOf("d-a") to spot), welcome.spots)
    }
}
