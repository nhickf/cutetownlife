package com.creativegrpcx.cutetownlife.core.netplay

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newServer
import com.creativegrpcx.cutetownlife.core.sim.reduce
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MessagesTest {
    private val world = GameState.newServer(seed = 7, humans = listOf(Role.FARMER, Role.VENDOR))

    private fun roundTrip(message: ClientMessage) = assertEquals(message, Wire.decodeClient(Wire.encode(message)))

    private fun roundTrip(message: ServerMessage) = assertEquals(message, Wire.decodeServer(Wire.encode(message)))

    @Test
    fun everyClientMessageRoundTrips() {
        roundTrip(ClientMessage.Hello("0.1.0", PROTOCOL_VERSION, "device-a"))
        roundTrip(ClientMessage.Hello("0.1.0", PROTOCOL_VERSION, "device-a", password = "sampaguita"))
        roundTrip(ClientMessage.Act(Action.Sleep, seq = 1))
        roundTrip(ClientMessage.Act(Action.PostOrder("tomato", 10, 30, 3, OrderSide.BUY), seq = 2))
        roundTrip(ClientMessage.Act(Action.JoinWorld("device-b", "Mara", Role.FISHER, listOf("body/5")), seq = 3))
        roundTrip(ClientMessage.Chat(ChatMessage(ChatId.WAVE)))
        roundTrip(ClientMessage.Chat(ChatMessage(ChatId.SELLING, "tomato", Quality.GOLD, 45)))
        roundTrip(ClientMessage.Moved(PlayerSpot("village-v1", 12, 7)))
        roundTrip(ClientMessage.Bye)
    }

    @Test
    fun everyServerMessageRoundTrips() {
        roundTrip(ServerMessage.Welcome("world-1", "Bagong Nayon", you = null, state = world))
        roundTrip(ServerMessage.Welcome("world-1", "Bagong Nayon", you = "p1", state = world))
        roundTrip(ServerMessage.Refused(RefusedReason.Full))
        roundTrip(ServerMessage.Refused(RefusedReason.OtherVersion(Versions("0.2.0", 2))))
        roundTrip(ServerMessage.Refused(RefusedReason.WrongPassword))
        roundTrip(ServerMessage.Refused(RefusedReason.Banned))
        roundTrip(ServerMessage.Refused(RefusedReason.NoPassword))
        roundTrip(ServerMessage.Accepted(4))
        roundTrip(ServerMessage.Rejected(5, Rejection.NotEnoughCash(needed = 200, available = 50)))
        roundTrip(ServerMessage.StateChanged(world))
        roundTrip(ServerMessage.Chat("p2", ChatMessage(ChatId.GOOD_MORNING)))
        roundTrip(ServerMessage.Moved("p2", PlayerSpot("market", 3, 4)))
        roundTrip(
            ServerMessage.Welcome(
                "world-1",
                "Bagong Nayon",
                "p1",
                world,
                spots = mapOf("p2" to PlayerSpot("eatery", 1, 2)),
            ),
        )
        roundTrip(ServerMessage.Bye)
    }

    @Test
    fun aPlayedStateRoundTrips() {
        val slept = world.players.filter { it.human }.fold(world) { state, player ->
            reduce(state, PlayerAction(player.id, Action.Sleep)).state
        }
        roundTrip(ServerMessage.StateChanged(slept))
    }

    @Test
    fun anOutcomeBecomesItsReply() {
        val accepted = reduce(world, Action.Walk(10))
        val reply = accepted.toReply(seq = 9)
        assertEquals(ServerMessage.Accepted(9, ActResult()), reply)
        assertEquals(
            accepted.copy(playerId = null),
            (reply as ServerMessage.Accepted).outcome.toOutcome(accepted.state),
        )

        val refused = reduce(world, Action.Walk(0))
        assertEquals(ServerMessage.Rejected(10, Rejection.InvalidMinutes), refused.toReply(seq = 10))
    }

    @Test
    fun textThatIsNoMessageIsDropped() {
        assertNull(Wire.decodeClient("not json"))
        assertNull(Wire.decodeClient("""{"type":"nope"}"""))
        assertNull(Wire.decodeServer("""{"type":"hello","gameVersion":"0.1.0"}"""))
        assertNull(Wire.decodeServer(""))
    }

    @Test
    fun messagesNameTheirKind() {
        val text = Wire.encode(ClientMessage.Hello("0.1.0", PROTOCOL_VERSION, "device-a"))
        assertTrue(text.startsWith("""{"type":"hello""""), text)
    }

    @Test
    fun aFullStateIsMeasured() {
        // The PR notes the size of a full state (v1 sends the whole state on every change).
        val size = Wire.encode(ServerMessage.StateChanged(world)).length
        assertTrue(size in 1..2_000_000, "a full state is $size characters")
        println("CTL-981: a new server world's StateChanged is $size characters")
    }
}
