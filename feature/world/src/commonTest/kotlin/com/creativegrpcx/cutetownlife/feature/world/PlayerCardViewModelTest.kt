package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.ChatEvent
import com.creativegrpcx.cutetownlife.core.data.ChatSaid
import com.creativegrpcx.cutetownlife.core.data.ChatSay
import com.creativegrpcx.cutetownlife.core.data.Connection
import com.creativegrpcx.cutetownlife.core.data.PlayerAt
import com.creativegrpcx.cutetownlife.core.data.PlayerToday
import com.creativegrpcx.cutetownlife.core.data.ServerInfo
import com.creativegrpcx.cutetownlife.core.data.ServerPlayer
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.AwaySince
import com.creativegrpcx.cutetownlife.core.sim.Bedtime
import com.creativegrpcx.cutetownlife.core.sim.Helpers
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Plaque
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakeServerGames
import com.creativegrpcx.cutetownlife.core.testing.FakeSettingsRepository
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

/** A player's card and Players in the pause menu (CTL-992, D-1004, D-1001). */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerCardViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()
    private val settings = FakeSettingsRepository()
    private val hosting = FakeServerGames()

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(
            slot = 1,
            game = game,
            resources = TestMaps,
            settings = settings,
            serverGames = hosting,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val running get() = game.game.value!!
    private val me get() = running.player

    private fun addHuman(id: String, name: String, change: (Player) -> Player = { it }) = game.update { s ->
        val you = s.players.first { it.human }
        s.copy(
            players = s.players + change(
                you.copy(id = id, name = name, role = Role.VENDOR, deviceId = "d-$id", plaques = emptyMap()),
            ),
        )
    }

    private fun server(host: Boolean = false, spots: Map<String, PlayerAt> = emptyMap()): (ServerInfo?) -> ServerInfo =
        {
            ServerInfo(
                worldId = "w1",
                worldName = "Sampaguita",
                hostName = "Nhick",
                youAreHost = host,
                players = listOf(
                    ServerPlayer("p1", me.name, me.role, emptyList(), null, host, PlayerToday.Up(me.clock)),
                ),
                dayWaitsFor = emptyList(),
                timerEndsAt = null,
                connection = Connection.Connected,
                spots = spots,
            )
        }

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
            assertNull(done.rejection, "$id's order")
            done.state
        }
        return orderId
    }

    private fun TestScope.serverWorld(host: Boolean = false, more: () -> Unit = {}): WorldViewModel {
        val world = world()
        addHuman("p9", "Mara") { it.copy(joinedDay = 2, plaques = mapOf(Plaque.GOLD_CROPS to 9)) }
        more()
        game.updateServer(server(host, mapOf("p9" to PlayerAt("market", 2, 2))))
        return world
    }

    // ---- The card ----

    @Test
    fun offlineThereIsNoCard() = runTest {
        val world = world()
        addHuman("p9", "Mara")
        world.onAction(WorldAction.OpenPlayerCard("p9"))
        assertNull(world.ui.playerCard)
    }

    @Test
    fun theCardShowsWhoTheyAreTheirPlaquesAndTheirOrders() = runTest {
        val world = serverWorld()
        val orderId = posts("p9", ItemIds.TOMATO, 5)
        world.onAction(WorldAction.OpenPlayerCard("p9"))
        val card = assertNotNull(world.ui.playerCard)
        assertEquals("Mara", card.name)
        assertEquals("Vendor", card.role)
        assertEquals("Business 1", card.skill)
        assertEquals("In Sampaguita since Dry 2", card.since)
        assertEquals(listOf("Gold harvest"), card.plaques)
        assertNull(card.noPlaques)
        assertEquals(listOf(orderId), card.orders.map { it.orderId })
        assertEquals("Sells 5 kg tomato", card.orders.single().title)
        assertNull(card.noOrders)
        assertTrue(card.canWave)
        assertTrue(card.canMute)
        assertFalse(card.muted)
        assertFalse(card.hostTools, "a guest can't kick or ban")
        assertTrue(world.ui.holdsWalking, "the card holds walking")
        // Back closes it.
        world.onAction(WorldAction.Back)
        assertNull(world.ui.playerCard)
    }

    @Test
    fun aCardWithoutPlaquesOrOrdersSaysSo() = runTest {
        val world = serverWorld { addHuman("p10", "Jun") }
        world.onAction(WorldAction.OpenPlayerCard("p10"))
        val card = assertNotNull(world.ui.playerCard)
        assertEquals(emptyList(), card.plaques)
        assertEquals("No plaques yet.", card.noPlaques)
        assertEquals("No board orders now.", card.noOrders)
    }

    @Test
    fun anOrderIsFilledFromTheCard() = runTest {
        val world = serverWorld()
        val orderId = posts("p9", ItemIds.TOMATO, 5)
        world.onAction(WorldAction.OpenPlayerCard("p9"))
        world.onAction(WorldAction.SetCardOrderAmount(orderId, 2))
        assertEquals(2, world.ui.playerCard?.orders?.single()?.amount)
        val before = me.inventory.count(ItemIds.TOMATO)
        world.onAction(WorldAction.FillCardOrder(orderId))
        assertEquals(Action.FillOrder(orderId, 2), game.acted.last())
        assertEquals(before + 2, me.inventory.count(ItemIds.TOMATO))
        assertTrue(world.ui.toast?.message.orEmpty().startsWith("Bought 2 kg tomato from Mara"))
        assertEquals("Sells 3 kg tomato", world.ui.playerCard?.orders?.single()?.title)
    }

    @Test
    fun waveSaysTheWaveEmote() = runTest {
        val world = serverWorld()
        world.onAction(WorldAction.OpenPlayerCard("p9"))
        world.onAction(WorldAction.WaveAtPlayer)
        assertEquals(listOf(ChatSaid(ChatSay.WAVE)), game.said)
        assertEquals("You waved to Mara.", world.ui.toast?.message)
    }

    @Test
    fun muteHidesTheirBubblesAndLinesAndSurvivesAReopen() = runTest {
        val world = serverWorld()
        game.updateServer { it!!.copy(spots = mapOf("p9" to PlayerAt("village-v1", 3, 3))) }
        game.chatLine("p9", ChatEvent.SAID, ChatSaid(ChatSay.THANKS))
        assertEquals(listOf("p9"), world.ui.chat.recent.map { it.playerId })
        world.onAction(WorldAction.OpenPlayerCard("p9"))
        world.onAction(WorldAction.ToggleMutePlayer)
        assertEquals(mapOf("w1" to listOf("p9")), settings.settings.value.mutedPlayers)
        assertTrue(world.ui.playerCard!!.muted)
        assertTrue(world.ui.chat.recent.isEmpty(), "their lines are hidden")
        assertTrue(world.ui.chat.bubbles.none { it.playerId == "p9" }, "their bubbles too")
        // Closed and opened again, and in a new world screen: still muted.
        world.onAction(WorldAction.ClosePlayerCard)
        world.onAction(WorldAction.OpenPlayerCard("p9"))
        assertTrue(world.ui.playerCard!!.muted)
        val again = world()
        again.onAction(WorldAction.OpenPlayerCard("p9"))
        assertTrue(again.ui.playerCard!!.muted)
        assertTrue(again.ui.chat.recent.isEmpty())
        // Unmute brings them back.
        again.onAction(WorldAction.ToggleMutePlayer)
        assertEquals(emptyMap(), settings.settings.value.mutedPlayers)
        assertEquals(listOf("p9"), again.ui.chat.recent.map { it.playerId })
    }

    @Test
    fun theHostKicksAndBansFromTheCardAfterAsking() = runTest {
        val world = serverWorld(host = true)
        world.onAction(WorldAction.OpenPlayerCard("p9"))
        assertTrue(world.ui.playerCard!!.hostTools)
        world.onAction(WorldAction.AskHostMove(HostMove.KICK))
        assertEquals("Kick Mara?", world.ui.playerCard?.confirm?.title)
        // Keep (or Back) asks nothing more.
        world.onAction(WorldAction.AnswerHostMove(false))
        assertNull(world.ui.playerCard?.confirm)
        assertTrue(hosting.kicked.isEmpty())
        world.onAction(WorldAction.AskHostMove(HostMove.KICK))
        world.onAction(WorldAction.AnswerHostMove(true))
        assertEquals(listOf("d-p9"), hosting.kicked)
        assertNull(world.ui.playerCard)
        world.onAction(WorldAction.OpenPlayerCard("p9"))
        world.onAction(WorldAction.AskHostMove(HostMove.BAN))
        assertEquals("Ban Mara?", world.ui.playerCard?.confirm?.title)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.playerCard?.confirm, "Back answers no")
        world.onAction(WorldAction.AskHostMove(HostMove.BAN))
        world.onAction(WorldAction.AnswerHostMove(true))
        assertEquals(listOf("d-p9"), hosting.banned)
        assertEquals("Mara is banned from this world.", world.ui.toast?.message)
    }

    @Test
    fun aGuestNeverGetsKickOrBan() = runTest {
        val world = serverWorld(host = false)
        world.onAction(WorldAction.OpenPlayerCard("p9"))
        assertFalse(world.ui.playerCard!!.hostTools)
        world.onAction(WorldAction.AskHostMove(HostMove.KICK))
        assertNull(world.ui.playerCard?.confirm)
        assertTrue(hosting.kicked.isEmpty())
    }

    @Test
    fun yourOwnCardAndAnAiNeighboursHaveNoWaveOrMute() = runTest {
        val world = serverWorld(host = true)
        world.onAction(WorldAction.OpenPause)
        world.onAction(WorldAction.OpenPlayers)
        world.onAction(WorldAction.OpenPlayerCard(me.id))
        val mine = assertNotNull(world.ui.playerCard)
        assertTrue(mine.you)
        assertFalse(mine.canWave || mine.canMute || mine.hostTools)
        world.onAction(WorldAction.Back)
        val neighbour = running.state.players.first { !it.human }
        world.onAction(WorldAction.OpenPlayerCard(neighbour.id))
        val ai = assertNotNull(world.ui.playerCard)
        assertTrue(ai.ai)
        assertTrue(ai.role.endsWith(" · AI"), ai.role)
        assertFalse(ai.canWave || ai.canMute || ai.hostTools)
    }

    // ---- Players in the pause menu ----

    @Test
    fun playersListsEveryoneWithWhatTheyAreDoingThenTheAiNeighbours() = runTest {
        val world = serverWorld {
            addHuman("p10", "Jun") { it.copy(bedtime = Bedtime(Clock(17 * 60), passedOut = false)) }
            addHuman("p11", "Ana") { it.copy(away = AwaySince(3), helpers = Helpers(farmhand = true)) }
            addHuman("p12", "Lea") { it.copy(away = AwaySince(3)) }
        }
        world.onAction(WorldAction.OpenPause)
        assertTrue(world.ui.pause!!.playersButton)
        assertNull(world.ui.pause!!.players)
        world.onAction(WorldAction.OpenPlayers)
        val players = assertNotNull(world.ui.pause?.players)
        assertEquals(listOf(me.name, "Ana", "Jun", "Lea", "Mara"), players.rows.map { it.name })
        assertTrue(players.rows.first().you)
        val activity = players.rows.associate { it.name to it.activity }
        assertEquals("Asleep", activity["Jun"])
        assertEquals("Away · helpers on", activity["Ana"])
        assertEquals("Away", activity["Lea"])
        assertEquals("At the market", activity["Mara"])
        assertEquals(running.state.players.count { !it.human }, players.neighbours.size)
        assertTrue(players.neighbours.all { it.role.endsWith(" · AI") })
        assertFalse(players.hostScreen, "a guest has no host screen")
        // A row opens the card over the list; Back goes back to the list, then the menu.
        world.onAction(WorldAction.OpenPlayerCard("p9"))
        assertEquals("Mara", world.ui.playerCard?.name)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.playerCard)
        assertNotNull(world.ui.pause?.players)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.pause?.players)
        assertNotNull(world.ui.pause)
    }

    @Test
    fun offlineThePauseMenuHasNoPlayers() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPause)
        assertFalse(world.ui.pause!!.playersButton)
        world.onAction(WorldAction.OpenPlayers)
        assertNull(world.ui.pause?.players)
    }

    @Test
    fun theHostGetsTheHostScreen() = runTest {
        val world = serverWorld(host = true)
        world.onAction(WorldAction.OpenPause)
        world.onAction(WorldAction.OpenPlayers)
        assertTrue(world.ui.pause!!.players!!.hostScreen)
        world.onAction(WorldAction.OpenHostScreen)
        assertTrue(world.ui.openHostScreen)
        world.onAction(WorldAction.HostScreenOpened)
        assertFalse(world.ui.openHostScreen)
        assertNull(world.ui.pause)
    }

    // ---- Pure parts ----

    @Test
    fun aPlaceSaysWhatTheyAreDoing() {
        assertEquals("At the market", placeActivity("market", null, null))
        assertEquals("At the quarry", placeActivity("quarry", null, null))
        assertEquals("At home", placeActivity("house-2", null, null))
        assertEquals("At the Village Hall", placeActivity("village-hall", null, null))
        assertEquals("In the village", placeActivity("village-v1", Tile(1, 1), null))
    }

    @Test
    fun aTapOnAPlayersFeetBodyOrTagIsThem() = runTest {
        val map = TiledMap.parse("village-v1", TestMaps.read("files/maps/village-v1.tmj").decodeToString())
        val at = com.creativegrpcx.cutetownlife.core.render.PixelPoint(5 * map.tileWidth + 8, 6 * map.tileHeight + 8)
        val mara = OtherPlayerUi("p9", "Mara", Role.VENDOR, "Mara · Vendor", emptyList(), at, 0)
        assertEquals("p9", playerTapped(listOf(mara), map, Tile(5, 6)))
        assertEquals("p9", playerTapped(listOf(mara), map, Tile(5, 4)))
        assertNull(playerTapped(listOf(mara), map, Tile(5, 3)))
        assertNull(playerTapped(listOf(mara), map, Tile(6, 6)))
        assertNull(playerTapped(listOf(mara), map, Tile(5, 7)))
    }
}
