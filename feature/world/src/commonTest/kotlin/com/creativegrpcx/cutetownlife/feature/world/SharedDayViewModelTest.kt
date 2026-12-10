package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.Connection
import com.creativegrpcx.cutetownlife.core.data.PlayerAt
import com.creativegrpcx.cutetownlife.core.data.PlayerToday
import com.creativegrpcx.cutetownlife.core.data.ServerInfo
import com.creativegrpcx.cutetownlife.core.data.ServerPlayer
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.AwaySince
import com.creativegrpcx.cutetownlife.core.sim.BoardTrade
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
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

/** The shared day on screen (CTL-989, D-1003): other players, Sleeping…, the timer, the connection. */
@OptIn(ExperimentalCoroutinesApi::class)
class SharedDayViewModelTest {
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
    private val me get() = game.game.value!!.player

    /** A second human next to you: a copy of you with its own id, name, role and device. */
    private fun addHuman(id: String, name: String, change: (Player) -> Player = { it }) = game.update { s ->
        val you = s.players.first { it.human }
        s.copy(players = s.players + change(you.copy(id = id, name = name, role = Role.VENDOR, deviceId = "d-$id")))
    }

    private fun changeHuman(id: String, change: (Player) -> Player) = game.update { s ->
        s.copy(players = s.players.map { if (it.id == id) change(it) else it })
    }

    private fun server(
        spots: Map<String, PlayerAt> = emptyMap(),
        timerEndsAt: Long? = null,
        connection: Connection = Connection.Connected,
    ): (ServerInfo?) -> ServerInfo = {
        ServerInfo(
            worldId = "w",
            worldName = "Sampaguita",
            hostName = "Nhick",
            youAreHost = false,
            players = listOf(
                ServerPlayer("p1", me.name, me.role, emptyList(), null, false, PlayerToday.Up(me.clock)),
            ),
            dayWaitsFor = emptyList(),
            timerEndsAt = timerEndsAt,
            connection = connection,
            spots = spots,
        )
    }

    private fun mara() = PlayerAt("village-v1", 5, 3)

    // ---- Other players ----

    @Test
    fun otherPlayersAreDrawnOnTheirOwnMapOnlyWithTheirTag() = runTest {
        val world = world()
        assertTrue(world.ui.otherPlayers.isEmpty(), "offline: nobody")
        addHuman("p9", "Mara")
        game.updateServer(server(mapOf("p9" to mara())))
        val other = world.ui.otherPlayers.single()
        assertEquals("Mara · Vendor", other.tag)
        assertEquals(PixelPoint(5 * 16 + 8, 3 * 16 + 8), other.at, "the middle of their tile")

        // Another map: not here.
        game.updateServer { it?.copy(spots = mapOf("p9" to PlayerAt("market", 2, 2))) }
        assertTrue(world.ui.otherPlayers.isEmpty())
        game.updateServer { it?.copy(spots = mapOf("p9" to mara())) }
        assertEquals(1, world.ui.otherPlayers.size)

        // Asleep or away: not drawn. Unknown to the host: not drawn.
        changeHuman("p9") { it.copy(away = AwaySince(1)) }
        assertTrue(world.ui.otherPlayers.isEmpty())
        changeHuman("p9") { it.copy(away = null) }
        assertEquals(1, world.ui.otherPlayers.size)
        game.updateServer { it?.copy(spots = emptyMap()) }
        assertTrue(world.ui.otherPlayers.isEmpty())
    }

    @Test
    fun aSleepingPlayerIsNotDrawn() = runTest {
        val world = world()
        addHuman("p9", "Mara")
        game.updateServer(server(mapOf("p9" to mara())))
        assertEquals(1, world.ui.otherPlayers.size)
        game.update { reduce(it, PlayerAction("p9", Action.Sleep)).state }
        assertTrue(world.ui.otherPlayers.isEmpty())
    }

    @Test
    fun walkingTellsTheHostTheTileAndTheMap() = runTest {
        val world = world()
        assertTrue(game.moves.any { it.first == "village-v1" }, "the arrival is reported: ${game.moves}")
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        assertEquals(Triple("village-v1", 2, 3), game.moves.last())
        world.onAction(WorldAction.Moved(Tile(3, 3)))
        assertEquals(Triple("village-v1", 3, 3), game.moves.last())
    }

    @Test
    fun joinsAndLeavesToastFromTheDiffAndNeverTheFirstState() = runTest {
        val world = world()
        addHuman("p9", "Mara")
        game.updateServer(server())
        assertNull(world.ui.toast, "the first server state says nothing about Mara")

        addHuman("p10", "Jun")
        assertEquals("Jun joined the game.", world.ui.toast?.message)
        assertEquals(ToastType.Info, world.ui.toast?.type)
        world.onAction(WorldAction.ToastShown)

        changeHuman("p10") { it.copy(away = AwaySince(1)) }
        assertEquals("Jun left the game.", world.ui.toast?.message)
        world.onAction(WorldAction.ToastShown)

        changeHuman("p10") { it.copy(away = null) }
        assertEquals("Jun joined the game.", world.ui.toast?.message, "back from away is a join")
        world.onAction(WorldAction.ToastShown)

        // Never about yourself.
        changeHuman("p1") { it.copy(away = AwaySince(1)) }
        assertNull(world.ui.toast)
    }

    // ---- Sleeping… ----

    @Test
    fun goingToBedOnAServerShowsEveryonesStatus() = runTest {
        val world = world()
        addHuman("p9", "Mara")
        addHuman("p10", "Ana") { it.copy(away = AwaySince(1)) }
        game.updateServer(server())
        assertNull(world.ui.sleeping)

        assertTrue(game.act(Action.Sleep)!!.accepted)
        val sleeping = assertNotNull(world.ui.sleeping)
        assertEquals("Sleeping…", sleeping.title)
        assertEquals(listOf(true, false, false), sleeping.rows.map { it.you }, "you first")
        assertEquals(listOf("Asleep", "Away", "Up · 5:00"), sleeping.rows.map { it.status })
        assertEquals(listOf(me.name, "Ana", "Mara"), sleeping.rows.map { it.name })
        assertEquals("Vendor", sleeping.rows.last().role)
        assertNull(sleeping.timer)
        assertTrue(world.ui.holdsWalking)

        // The world's input waits; the phone still opens.
        world.onAction(WorldAction.OpenGoals)
        assertFalse(world.ui.goalsOpen)
        world.onAction(WorldAction.OpenPhone)
        assertNotNull(world.ui.phone)
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.phone)

        // The host's timer line shows once it runs.
        game.updateServer { it?.copy(timerEndsAt = 120_000) }
        assertEquals("Day ends 2:00", assertNotNull(world.ui.sleeping?.timer).text(0))
    }

    @Test
    fun offlineGoingToBedShowsTheNightAtOnce() = runTest {
        val world = world()
        game.act(Action.Sleep)
        assertNull(world.ui.sleeping)
        val night = assertNotNull(world.ui.night)
        assertNull(night.heading)
        assertTrue(night.between.isEmpty())
    }

    @Test
    fun theNightComesWithEveryoneSleptAndTheTradesBetweenPlayers() = runTest {
        val world = world()
        addHuman("p9", "Mara")
        game.updateServer(server())
        val tomato = ItemIds.TOMATO
        val neighbour = game.game.value!!.state.players.first { !it.human }.id
        changeHuman("p1") {
            it.copy(
                boardTradesToday = listOf(
                    BoardTrade(1, OrderSide.SELL, tomato, 20, 400, "p9", posted = true),
                    BoardTrade(2, OrderSide.BUY, tomato, 5, 100, "p9", posted = true),
                    BoardTrade(3, OrderSide.SELL, tomato, 3, 60, "p9", posted = false),
                    BoardTrade(4, OrderSide.BUY, tomato, 2, 40, "p9", posted = false),
                    // An AI neighbour is not "between players".
                    BoardTrade(5, OrderSide.SELL, tomato, 9, 90, neighbour, posted = true),
                ),
            )
        }
        game.act(Action.Sleep)
        assertNotNull(world.ui.sleeping)
        assertNull(world.ui.night)

        // Mara goes to bed: the night comes.
        game.update { reduce(it, PlayerAction("p9", Action.Sleep)).state }
        game.sendNight(checkNotNull(game.game.value!!.state.lastNight))
        assertNull(world.ui.sleeping)
        val night = assertNotNull(world.ui.night)
        assertEquals("Everyone slept.", night.heading)
        assertEquals(
            listOf(
                "Mara bought 20 kg tomato from your board order.",
                "Mara sold you 5 kg tomato on your board order.",
                "You bought 3 kg tomato from Mara's board order.",
                "You sold 2 kg tomato to Mara's board order.",
            ),
            night.between.map { it.label },
        )
    }

    // ---- The timer ----

    @Test
    fun theTimerChipAndTheTwoMinuteToastForAPlayerStillUp() = runTest {
        val world = world()
        addHuman("p9", "Mara")
        game.updateServer(server())
        assertNull(world.ui.timerChip)

        game.updateServer { it?.copy(timerEndsAt = 500_000) }
        val chip = assertNotNull(world.ui.timerChip)
        assertEquals("Day ends 2:00", chip.text(0))
        assertEquals("Day ends 1:58", chip.text(2_000))
        assertEquals("Day ends 0:00", chip.text(999_999), "never below 0:00")
        assertEquals("The others are asleep: 2 min left.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)

        // Once: the same end again says nothing more.
        world.onAction(WorldAction.ToastShown)
        game.updateServer { it?.copy(timerEndsAt = 500_000) }
        assertNull(world.ui.toast)

        // A timer that goes away takes the chip with it.
        game.updateServer { it?.copy(timerEndsAt = null) }
        assertNull(world.ui.timerChip)
    }

    @Test
    fun aSleepingPlayerGetsNoChipAndNoWarning() = runTest {
        val world = world()
        addHuman("p9", "Mara")
        game.updateServer(server())
        game.act(Action.Sleep)
        game.updateServer { it?.copy(timerEndsAt = 500_000) }
        assertNull(world.ui.timerChip)
        assertNull(world.ui.toast)
        assertNotNull(world.ui.sleeping?.timer)
    }

    // ---- The connection ----

    @Test
    fun aLostConnectionDimsTheWorldAndPausesInputButBackWorks() = runTest {
        val world = world()
        addHuman("p9", "Mara")
        game.updateServer(server())
        assertNull(world.ui.connectionLost)

        game.updateServer { it?.copy(connection = Connection.Lost(2)) }
        assertEquals("Connection lost · Trying again (2)…", world.ui.connectionLost)
        assertTrue(world.ui.holdsWalking)
        val moves = game.moves.size
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        world.onAction(WorldAction.OpenGoals)
        assertEquals(moves, game.moves.size)
        assertFalse(world.ui.goalsOpen)
        world.onAction(WorldAction.Back)
        assertNotNull(world.ui.pause, "Back still opens the menu")
        world.onAction(WorldAction.Resume)

        game.updateServer { it?.copy(connection = Connection.Connected) }
        assertNull(world.ui.connectionLost)
        world.onAction(WorldAction.OpenGoals)
        assertTrue(world.ui.goalsOpen)
    }

    @Test
    fun givingUpAsksTitleOrTryAgain() = runTest {
        val world = world()
        addHuman("p9", "Mara")
        game.updateServer(server(connection = Connection.GaveUp))
        val sheet = assertNotNull(world.ui.cantReach)
        assertEquals("Can't reach Nhick's game", sheet.title)
        world.onAction(WorldAction.OpenGoals)
        assertFalse(world.ui.goalsOpen)

        val saves = game.saves
        world.onAction(WorldAction.TryAgain)
        assertEquals(1, game.reconnects)
        assertFalse(world.ui.left)

        world.onAction(WorldAction.LeaveToTitle)
        assertTrue(world.ui.left)
        assertNull(world.ui.hostStopped)
        assertEquals(1, game.closes)
        assertEquals(saves, game.saves, "nothing saved on the way out")
    }

    @Test
    fun theHostStoppingTheGameLeavesWithItsName() = runTest {
        val world = world()
        addHuman("p9", "Mara")
        game.updateServer(server())
        game.updateServer { it?.copy(connection = Connection.HostStopped("Nhick")) }
        assertTrue(world.ui.left)
        assertEquals("Nhick", world.ui.hostStopped)
        assertEquals(1, game.closes)
        assertEquals("Nhick stopped hosting.", hostStoppedToast("Nhick"))
    }
}
