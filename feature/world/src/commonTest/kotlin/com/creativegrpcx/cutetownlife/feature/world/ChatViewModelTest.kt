package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.ChatEvent
import com.creativegrpcx.cutetownlife.core.data.ChatLine
import com.creativegrpcx.cutetownlife.core.data.ChatSaid
import com.creativegrpcx.cutetownlife.core.data.ChatSay
import com.creativegrpcx.cutetownlife.core.data.ChatSent
import com.creativegrpcx.cutetownlife.core.data.Connection
import com.creativegrpcx.cutetownlife.core.data.PlayerAt
import com.creativegrpcx.cutetownlife.core.data.PlayerToday
import com.creativegrpcx.cutetownlife.core.data.ServerInfo
import com.creativegrpcx.cutetownlife.core.data.ServerPlayer
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.AwaySince
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Chat: the tray, Selling…, bubbles, the small log, the chat log and Find (CTL-991, D-1004). */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val running get() = game.game.value!!
    private val me get() = running.player

    private fun addHuman(id: String, name: String, change: (Player) -> Player = { it }) = game.update { s ->
        val you = s.players.first { it.human }
        s.copy(players = s.players + change(you.copy(id = id, name = name, role = Role.VENDOR, deviceId = "d-$id")))
    }

    private fun server(spots: Map<String, PlayerAt> = emptyMap()): (ServerInfo?) -> ServerInfo = {
        ServerInfo(
            worldId = "w",
            worldName = "Sampaguita",
            hostName = "Nhick",
            youAreHost = false,
            players = listOf(
                ServerPlayer("p1", me.name, me.role, emptyList(), null, false, PlayerToday.Up(me.clock)),
            ),
            dayWaitsFor = emptyList(),
            timerEndsAt = null,
            connection = Connection.Connected,
            spots = spots,
        )
    }

    /** Gives you [count] of [itemId] at [quality] in the bag. */
    private fun bag(itemId: String, count: Long, quality: Quality = Quality.NORMAL) = game.update { s ->
        s.copy(
            players = s.players.map {
                if (it.human && it.id == me.id) {
                    it.copy(inventory = it.inventory.add(itemId, count, s.date, quality))
                } else {
                    it
                }
            },
        )
    }

    private fun serverWorld(scope: TestScope): WorldViewModel {
        val world = scope.world()
        game.updateServer(server())
        return world
    }

    // ---- The button and the tray ----

    @Test
    fun offlineThereIsNoChatButtonNoTrayAndNoLog() = runTest {
        val world = world()
        assertFalse(world.ui.chat.active)
        assertFalse(world.ui.chat.button)
        world.onAction(WorldAction.OpenChat)
        assertNull(world.ui.chat.tray)
        world.onAction(WorldAction.OpenChatLog)
        assertNull(world.ui.chat.log)
        assertTrue(world.ui.chat.recent.isEmpty())
    }

    @Test
    fun theButtonShowsOnAServerAndOpensAndClosesTheTray() = runTest {
        val world = serverWorld(this)
        assertTrue(world.ui.chat.button)
        world.onAction(WorldAction.OpenChat)
        val tray = assertNotNull(world.ui.chat.tray)
        assertEquals(
            listOf("Emote/Wave", "Emote/Love", "Emote/Laugh", "Emote/Thumbs up", "Emote/Come here"),
            tray.emotes.map { it.sprite },
        )
        assertEquals(listOf("1", "2", "3", "4", "5"), tray.emotes.map { it.key })
        assertEquals(
            listOf("Selling…", "Need help?", "Thanks!", "See you at the market", "Good morning!", "Good night!"),
            tray.phrases.map { it.label },
        )
        assertTrue(world.ui.holdsWalking, "the tray holds the keys for 1-5")
        // T again closes it; so does Back, before the pause menu.
        world.onAction(WorldAction.OpenChat)
        assertNull(world.ui.chat.tray)
        world.onAction(WorldAction.OpenChat)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.chat.tray)
        assertNull(world.ui.pause)
        world.onAction(WorldAction.OpenChat)
        world.onAction(WorldAction.CloseChat)
        assertNull(world.ui.chat.tray)
    }

    @Test
    fun theTraySendsEveryEmoteAndPhraseAndCloses() = runTest {
        val world = serverWorld(this)
        val ids = ChatSay.EMOTES + ChatSay.PHRASES.filter { it != ChatSay.SELLING }
        assertEquals(10, ids.size)
        for (say in ids) {
            world.onAction(WorldAction.OpenChat)
            world.onAction(WorldAction.Say(say))
            assertEquals(ChatSaid(say), game.said.last(), "$say")
            assertNull(world.ui.chat.tray, "one tap sends and closes")
        }
        assertEquals(ids.map { ChatSaid(it) }, game.said)
    }

    @Test
    fun sayingNeedsTheTrayOpen() = runTest {
        val world = serverWorld(this)
        world.onAction(WorldAction.Say(ChatSay.WAVE))
        assertTrue(game.said.isEmpty())
    }

    @Test
    fun theLimiterToastsAndKeepsTheTray() = runTest {
        val world = serverWorld(this)
        game.sayWith = ChatSent.TooSoon(1_500)
        world.onAction(WorldAction.OpenChat)
        world.onAction(WorldAction.Say(ChatSay.THANKS))
        assertEquals("One message every 2 seconds.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertNotNull(world.ui.chat.tray, "refused: the tray stays for another try")
        assertTrue(game.said.isEmpty())

        game.sayWith = ChatSent.NotConnected
        world.onAction(WorldAction.Say(ChatSay.THANKS))
        assertEquals("Not connected.", world.ui.toast?.message)
    }

    // ---- Selling… ----

    private fun WorldViewModel.openSelling(): SellingSheet {
        onAction(WorldAction.OpenChat)
        onAction(WorldAction.Say(ChatSay.SELLING))
        assertNull(ui.chat.tray, "Selling… opens its sheet instead of sending")
        assertTrue(game.said.isEmpty())
        return assertNotNull(ui.chat.selling)
    }

    @Test
    fun sellingListsTheBagsTradedGoodsWithTheirQualities() = runTest {
        val world = serverWorld(this)
        assertEquals(CHAT_SELLING_NOTHING, assertNotNull(world.openSelling().empty))
        world.onAction(WorldAction.CloseSelling)

        bag(ItemIds.TOMATO, 6)
        bag(ItemIds.TOMATO, 2, Quality.SILVER)
        val sheet = world.openSelling()
        assertEquals(
            listOf(ItemIds.TOMATO to Quality.NORMAL, ItemIds.TOMATO to Quality.SILVER),
            sheet.goods.map { it.itemId to it.quality },
        )
        assertEquals(listOf(6L, 2L), sheet.goods.map { it.count })
        assertEquals(6, sheet.quantity)
        val mid = running.state.wholesaleMidPrice(me.id, ItemIds.TOMATO)
        assertEquals(mid, sheet.price, "starts at the wholesale midpoint")
        assertTrue(sheet.minPrice <= sheet.price && sheet.price <= sheet.maxPrice, "inside the board's band")
        assertTrue(sheet.market.startsWith("Market ₱"), sheet.market)
        assertTrue(sheet.alsoPost)
        assertEquals("Posts a 1-day sell order · fee ${pesos(sheet.feePesos)}", sheet.postLine)
        assertEquals("Selling tomato ${pesos(mid)}", sheet.preview?.text)
    }

    @Test
    fun sayItSendsTheChatAndPostsAOneDaySellOrder() = runTest {
        val world = serverWorld(this)
        bag(ItemIds.TOMATO, 6)
        bag(ItemIds.TOMATO, 4, Quality.SILVER)
        world.openSelling()
        world.onAction(WorldAction.ChooseSellGood(ItemIds.TOMATO, Quality.SILVER))
        world.onAction(WorldAction.SetSellAmount(3))
        val band = assertNotNull(world.ui.chat.selling)
        val price = band.price + 1
        world.onAction(WorldAction.SetSellPrice(price))
        assertEquals(3, world.ui.chat.selling?.quantity)
        assertEquals(price, world.ui.chat.selling?.price)

        val before = me.inventory.count(ItemIds.TOMATO)
        world.onAction(WorldAction.SaySelling)

        assertEquals(listOf(ChatSaid(ChatSay.SELLING, ItemIds.TOMATO, Quality.SILVER, price)), game.said)
        val post = game.acted.filterIsInstance<Action.PostOrder>().single()
        assertEquals(Action.PostOrder(ItemIds.TOMATO, 3, price, days = 1, side = OrderSide.SELL), post)
        val order = running.state.board.single()
        assertEquals(me.id, order.playerId)
        assertEquals(3, order.quantity)
        assertEquals(price, order.price)
        assertEquals(running.state.date.day, order.lastDay, "a 1-day order")
        assertEquals(before - 3, me.inventory.count(ItemIds.TOMATO))
        assertNull(world.ui.chat.selling, "Sent closes the sheet")
        val toast = world.ui.toast?.message.orEmpty()
        assertTrue(toast.startsWith("Posted: Selling 3 kg tomato"), toast)
    }

    @Test
    fun withTheToggleOffOnlyTheChatIsSent() = runTest {
        val world = serverWorld(this)
        bag(ItemIds.TOMATO, 6)
        world.openSelling()
        world.onAction(WorldAction.SetSellAlsoPost(false))
        assertFalse(assertNotNull(world.ui.chat.selling).alsoPost)
        world.onAction(WorldAction.SaySelling)
        assertEquals(1, game.said.size)
        assertEquals(ChatSay.SELLING, game.said.single().say)
        assertTrue(game.acted.none { it is Action.PostOrder })
        assertTrue(running.state.board.isEmpty())
        assertEquals(6, me.inventory.count(ItemIds.TOMATO))
        assertNull(world.ui.chat.selling)
    }

    @Test
    fun theLimiterStopsTheSellingLineAndItsOrderAndKeepsTheSheet() = runTest {
        val world = serverWorld(this)
        bag(ItemIds.TOMATO, 6)
        world.openSelling()
        game.sayWith = ChatSent.TooSoon(1_500)
        world.onAction(WorldAction.SaySelling)
        assertEquals("One message every 2 seconds.", world.ui.toast?.message)
        assertNotNull(world.ui.chat.selling)
        assertTrue(game.said.isEmpty())
        assertTrue(game.acted.none { it is Action.PostOrder }, "nothing posted")
        assertTrue(running.state.board.isEmpty())
        assertEquals(6, me.inventory.count(ItemIds.TOMATO))
    }

    @Test
    fun aRefusedPostToastsTheBoardsReasonAfterTheChatWentOut() = runTest {
        val world = serverWorld(this)
        bag(ItemIds.TOMATO, 6)
        world.openSelling()
        // The fee can't be paid: the sheet itself says so and Say it waits.
        game.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(cash = 0) else it }) }
        val sheet = assertNotNull(world.ui.chat.selling)
        assertFalse(sheet.enabled)
        assertNotNull(sheet.why)
        world.onAction(WorldAction.SaySelling)
        assertTrue(game.said.isEmpty())
        assertEquals(sheet.why, world.ui.toast?.message)
        // Just saying it needs no fee.
        world.onAction(WorldAction.SetSellAlsoPost(false))
        world.onAction(WorldAction.SaySelling)
        assertEquals(1, game.said.size)
    }

    // ---- The small log, bubbles and the chat log ----

    @Test
    fun theSmallLogKeepsTheLastThreeLinesWithJoinsAndLeavesGrey() = runTest {
        val world = serverWorld(this)
        addHuman("p9", "Mara")
        game.chatLine("p9", ChatEvent.JOINED)
        game.chatLine("p9", ChatEvent.SAID, ChatSaid(ChatSay.GOOD_MORNING))
        game.chatLine("p9", ChatEvent.SAID, ChatSaid(ChatSay.WAVE))
        game.chatLine("p9", ChatEvent.LEFT)
        val recent = world.ui.chat.recent
        assertEquals(3, recent.size, "the last three of four")
        assertEquals(listOf(2L, 3L, 4L), recent.map { it.id })
        assertEquals(listOf("Mara: Good morning!", "Mara: Wave", "Mara left the game."), recent.map { it.text })
        assertEquals(listOf(false, false, true), recent.map { it.grey })
        assertEquals("Emote/Wave", recent[1].say?.emote)

        world.onAction(WorldAction.OpenChatLog)
        val log = assertNotNull(world.ui.chat.log)
        assertEquals(4, log.lines.size, "the log holds all of today's")
        assertEquals(listOf(true, false, false, true), log.lines.map { it.grey })
        assertEquals("Mara joined the game.", log.lines.first().text)
        assertEquals("5:00", log.lines.first().time)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.chat.log)
    }

    @Test
    fun anEmptyLogSaysSo() = runTest {
        val world = serverWorld(this)
        world.onAction(WorldAction.OpenChatLog)
        assertEquals("Nothing said yet today.", world.ui.chat.log?.empty)
    }

    @Test
    fun bubbleCandidatesAreTheNewestLineOfEachSpeakerOnScreen() = runTest {
        val world = serverWorld(this)
        addHuman("p9", "Mara")
        addHuman("p10", "Jun")
        game.updateServer(server(mapOf("p9" to PlayerAt("village-v1", 5, 3), "p10" to PlayerAt("market", 2, 2))))
        game.chatLine("p9", ChatEvent.SAID, ChatSaid(ChatSay.THANKS))
        game.chatLine("p10", ChatEvent.SAID, ChatSaid(ChatSay.HEART))
        game.chatLine("p9", ChatEvent.SAID, ChatSaid(ChatSay.LAUGH))
        game.chatLine("p9", ChatEvent.LEFT)
        val bubbles = world.ui.chat.bubbles
        assertEquals(listOf("p9"), bubbles.map { it.playerId }, "Jun is on another map: no bubble")
        assertEquals(3L, bubbles.single().lineId, "Mara's newest line, never her leave")
        assertEquals("Emote/Laugh", bubbles.single().say.emote)

        // Your own lines too: the host echoes them.
        world.onAction(WorldAction.OpenChat)
        world.onAction(WorldAction.Say(ChatSay.NEED_HELP))
        val mine = world.ui.chat.bubbles.first { it.you }
        assertEquals("Need help?", mine.say.text)
    }

    @Test
    fun theMuteSeamLeavesAMutedPlayerOutOfBubblesAndLines() {
        val line = { id: Long, who: String ->
            ChatLine(id, who, who, ChatEvent.SAID, ChatSaid(ChatSay.WAVE), 0, Clock.at(6, 0))
        }
        val lines = listOf(line(1, "a"), line(2, "b"))
        assertEquals(listOf("a", "b"), chatBubbles(lines, "a", setOf("a", "b")).map { it.playerId })
        assertEquals(listOf("a"), chatBubbles(lines, "a", setOf("a", "b"), muted = setOf("b")).map { it.playerId })
        assertEquals(listOf(1L), recentChat(lines, "a", muted = setOf("b")).map { it.id })
    }

    // ---- Find ----

    /** [id]'s sell order of [itemId] on the board, posted through the engine. */
    private fun posts(id: String, itemId: String, quantity: Long): Int {
        var orderId = -1
        game.update { s ->
            val stocked = s.copy(
                players = s.players.map { p ->
                    if (p.id == id) p.copy(inventory = p.inventory.add(itemId, quantity, s.date)) else p
                },
            )
            orderId = stocked.nextOrderId
            val price = stocked.wholesaleMidPrice(id, itemId)
            val done = reduce(stocked, PlayerAction(id, Action.PostOrder(itemId, quantity, price, 3, OrderSide.SELL)))
            assertNull(done.rejection, "Mara's order")
            done.state
        }
        return orderId
    }

    @Test
    fun findOpensTheBoardAtThatPlayersOrder() = runTest {
        val world = serverWorld(this)
        addHuman("p9", "Mara")
        addHuman("p10", "Jun")
        val other = posts("p10", ItemIds.TOMATO, 4)
        val order = posts("p9", ItemIds.TOMATO, 6)
        game.chatLine("p9", ChatEvent.SAID, ChatSaid(ChatSay.SELLING, ItemIds.TOMATO, Quality.NORMAL, 31))
        world.onAction(WorldAction.OpenChatLog)
        val line = world.ui.chat.log!!.lines.single()
        assertTrue(line.findable)
        assertEquals("Mara: Selling tomato ₱31", line.text)

        world.onAction(WorldAction.FindChatOrder(line.id))
        assertNull(world.ui.chat.log, "the log closes")
        val view = assertNotNull(world.ui.boardView)
        assertEquals(BoardTab.Orders, view.tab)
        assertEquals(BoardFilter.Selling, view.filter)
        assertEquals(order, view.focus)
        val sheet = assertNotNull(world.ui.board)
        assertEquals(listOf(order, other), sheet.orders.map { it.orderId }, "Mara's first, Jun's id is lower")
        assertEquals(listOf(true, false), sheet.orders.map { it.focused })
        assertEquals("Mara", sheet.orders.first().who)
    }

    @Test
    fun findWithNoOpenOrderToastsAndKeepsTheLog() = runTest {
        val world = serverWorld(this)
        addHuman("p9", "Mara")
        game.chatLine("p9", ChatEvent.SAID, ChatSaid(ChatSay.SELLING, ItemIds.TOMATO, Quality.GOLD, 40))
        world.onAction(WorldAction.OpenChatLog)
        world.onAction(WorldAction.FindChatOrder(1))
        assertEquals("Mara has no board order for tomato now.", world.ui.toast?.message)
        assertNull(world.ui.boardView)
        assertNotNull(world.ui.chat.log)
    }

    @Test
    fun yourOwnSellingLineHasNoFind() = runTest {
        val world = serverWorld(this)
        bag(ItemIds.TOMATO, 2)
        world.openSelling()
        world.onAction(WorldAction.SaySelling)
        world.onAction(WorldAction.OpenChatLog)
        assertFalse(world.ui.chat.log!!.lines.single().findable)
    }

    @Test
    fun anAwayPlayerWhoSpokeStillShowsInTheLog() = runTest {
        val world = serverWorld(this)
        addHuman("p9", "Mara") { it.copy(away = AwaySince(1)) }
        game.chatLine("p9", ChatEvent.SAID, ChatSaid(ChatSay.GOOD_NIGHT))
        assertEquals("Mara: Good night!", world.ui.chat.recent.single().text)
        assertTrue(world.ui.chat.bubbles.none { it.playerId == "p9" }, "not drawn: no bubble")
    }
}
