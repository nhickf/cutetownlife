package com.creativegrpcx.cutetownlife.core.netplay

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newServer
import com.creativegrpcx.cutetownlife.core.sim.reduce
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JoinCheckTest {
    private val host = Versions("0.1.0", PROTOCOL_VERSION)
    private fun hello(
        game: String = "0.1.0",
        protocol: Int = PROTOCOL_VERSION,
        device: String = "d-new",
        pw: String? = null,
    ) = ClientMessage.Hello(game, protocol, device, pw)

    @Test
    fun theSameVersionsJoin() = assertNull(joinCheck(hello(), host))

    @Test
    fun anotherGameVersionIsRefused() =
        assertEquals(RefusedReason.OtherVersion(host), joinCheck(hello(game = "0.2.0"), host))

    @Test
    fun anotherProtocolVersionIsRefused() =
        assertEquals(RefusedReason.OtherVersion(host), joinCheck(hello(protocol = PROTOCOL_VERSION + 1), host))

    private fun world(): GameState {
        val start = GameState.newServer(seed = 3, humans = emptyList())
        val hosted = reduce(start, Action.SetHost("d-host", maxPlayers = 2)).state
        val joined = reduce(hosted, Action.JoinWorld("d-host", "Nhick", Role.FARMER)).state
        return reduce(joined, Action.JoinWorld("d-two", "Mara", Role.VENDOR)).state
    }

    @Test
    fun theWorldsRules() {
        val state = world()
        val open = HostInfo(host)
        val locked = HostInfo(host, password = "sampaguita")
        // The version comes first, whatever else is wrong.
        assertEquals(RefusedReason.OtherVersion(host), joinCheck(hello(game = "0.0.9"), locked, state))
        // Full for a new device (2 humans of 2), never for one that plays here.
        assertEquals(RefusedReason.Full, joinCheck(hello(), open, state))
        assertNull(joinCheck(hello(device = "d-two"), open, state))
        // The password: none sent, a wrong one, the right one.
        assertEquals(RefusedReason.NoPassword, joinCheck(hello(device = "d-two"), locked, state))
        assertEquals(RefusedReason.WrongPassword, joinCheck(hello(device = "d-two", pw = "rose"), locked, state))
        assertNull(joinCheck(hello(device = "d-two", pw = "sampaguita"), locked, state))
        // A banned device, before the password.
        val banned = reduce(state, PlayerAction(hostId(state), Action.Ban("d-two")))
        assertEquals(RefusedReason.Banned, joinCheck(hello(device = "d-two"), locked, banned.state))
    }

    private fun hostId(state: GameState) = state.players.first { it.deviceId == "d-host" }.id
}

class ChatTest {
    @Test
    fun emotesAndPhrasesCarryNothing() {
        ChatId.entries.filter { it != ChatId.SELLING }.forEach { id ->
            assertNull(chatRefusal(ChatMessage(id)), "$id")
            assertEquals(ChatRefusal.NoItemAllowed, chatRefusal(ChatMessage(id, item = "tomato")))
            assertEquals(ChatRefusal.NoItemAllowed, chatRefusal(ChatMessage(id, quality = Quality.GOLD)))
            assertEquals(ChatRefusal.NoItemAllowed, chatRefusal(ChatMessage(id, price = 10)))
        }
    }

    @Test
    fun theListIsFiveEmotesAndSixPhrases() {
        assertEquals(5, ChatId.entries.count { it.emote })
        assertEquals(6, ChatId.entries.count { !it.emote })
    }

    @Test
    fun sellingNeedsAnItemAQualityAndAPrice() {
        assertNull(chatRefusal(ChatMessage(ChatId.SELLING, "tomato", Quality.SILVER, 40)))
        assertEquals(ChatRefusal.NeedsItem, chatRefusal(ChatMessage(ChatId.SELLING)))
        assertEquals(ChatRefusal.NeedsItem, chatRefusal(ChatMessage(ChatId.SELLING, "tomato", null, 40)))
        assertEquals(ChatRefusal.NeedsItem, chatRefusal(ChatMessage(ChatId.SELLING, "tomato", Quality.NORMAL)))
        assertEquals(ChatRefusal.NeedsItem, chatRefusal(ChatMessage(ChatId.SELLING, null, Quality.NORMAL, 40)))
        assertEquals(
            ChatRefusal.UnknownItem("unicorn"),
            chatRefusal(ChatMessage(ChatId.SELLING, "unicorn", Quality.NORMAL, 40)),
        )
        assertEquals(ChatRefusal.InvalidPrice(0), chatRefusal(ChatMessage(ChatId.SELLING, "tomato", Quality.NORMAL, 0)))
    }

    @Test
    fun oneLineEveryTwoSecondsAPlayer() {
        var limiter = ChatLimiter()
        assertNull(limiter.refusal("p1", now = 10_000))
        limiter = limiter.sent("p1", now = 10_000)
        assertEquals(ChatRefusal.TooSoon(2_000), limiter.refusal("p1", now = 10_000))
        assertEquals(ChatRefusal.TooSoon(1), limiter.refusal("p1", now = 11_999))
        assertNull(limiter.refusal("p1", now = 12_000))
        // Another player isn't held up.
        assertNull(limiter.refusal("p2", now = 10_500))
        assertEquals(0, limiter.forget("p1").waitMillis("p1", now = 10_001))
    }
}

class JoinLinkTest {
    @Test
    fun formatsAndParses() {
        val link = JoinLink(host = "192.168.1.23", port = DEFAULT_PORT, worldId = "w-42", version = "0.1.0")
        assertEquals("ctl://join?h=192.168.1.23&p=4040&w=w-42&v=0.1.0", link.format())
        assertEquals(link, JoinLink.parse(link.format()))
    }

    @Test
    fun valuesArePercentEncoded() {
        val link = JoinLink(host = "nayon.local", port = 5000, worldId = "Bagong Nayon & co/ñ", version = "0.1.0+b")
        assertEquals(link, JoinLink.parse(link.format()))
    }

    @Test
    fun thePortDefaultsTo4040() {
        assertEquals(4040, JoinLink.parse("ctl://join?h=10.0.0.2&w=w&v=0.1.0")?.port)
    }

    @Test
    fun badLinksAreRefused() {
        listOf(
            "",
            "https://join?h=a&w=w&v=1",
            "ctl://host?h=a&w=w&v=1",
            "ctl://join",
            "ctl://join?",
            "ctl://join?w=w&v=1",
            "ctl://join?h=a&v=1",
            "ctl://join?h=a&w=w",
            "ctl://join?h=a&w=w&v=1&pw=secret",
            "ctl://join?h=a&w=w&v=1&password=secret",
            "ctl://join?h=a&h=b&w=w&v=1",
            "ctl://join?h=a&p=0&w=w&v=1",
            "ctl://join?h=a&p=70000&w=w&v=1",
            "ctl://join?h=a&p=-1&w=w&v=1",
            "ctl://join?h=a&p=40a&w=w&v=1",
            "ctl://join?h=a b&w=w&v=1",
            "ctl://join?h=a%2&w=w&v=1",
            "ctl://join?h=a%zz&w=w&v=1",
            "ctl://join?h=a:4040&w=w&v=1",
            "ctl://join?h=&w=w&v=1",
            "ctl://join?h=a&w=&v=1",
            "ctl://join?h=a&w=w&v=1&",
            "ctl://join?h",
        ).forEach { assertNull(JoinLink.parse(it), it) }
    }
}
