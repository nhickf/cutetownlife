package com.creativegrpcx.cutetownlife.feature.play

import app.cash.turbine.test
import com.creativegrpcx.cutetownlife.core.data.HostEvent
import com.creativegrpcx.cutetownlife.core.data.HostLogLine
import com.creativegrpcx.cutetownlife.core.data.HostReach
import com.creativegrpcx.cutetownlife.core.data.HostTimer
import com.creativegrpcx.cutetownlife.core.data.HostedGame
import com.creativegrpcx.cutetownlife.core.data.HostedNeighbour
import com.creativegrpcx.cutetownlife.core.data.HostedPlayer
import com.creativegrpcx.cutetownlife.core.data.PlayerToday
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Helpers
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.testing.FakeServerGames
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class HostingViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private fun player(
        device: String,
        name: String,
        role: Role,
        host: Boolean = false,
        ping: Int? = 40,
        today: PlayerToday = PlayerToday.Asleep,
    ) = HostedPlayer(device, "p-$device", name, role, host, ping != null, ping, today)

    private val juan = player("d-juan", "Juan", Role.FARMER, host = true, ping = 0)
    private val mara = player("d-mara", "Mara", Role.VENDOR, ping = 45)
    private val ben = player("d-ben", "Ben", Role.FISHER, ping = 160)

    private fun game(
        players: List<HostedPlayer> = listOf(mara, juan, ben),
        banned: List<String> = emptyList(),
        log: List<HostLogLine> = emptyList(),
    ) = HostedGame(
        worldId = "w1",
        worldName = "Bagong Nayon",
        joinLink = "ctl://join?h=127.0.0.1&p=4040&w=w1&v=0.1.0",
        port = 4040,
        who = HostReach.WIFI,
        password = "mango",
        timer = HostTimer.OFF,
        maxPlayers = 4,
        players = players,
        banned = banned,
        neighbours = listOf(HostedNeighbour("n1", "Rosa", Role.FARMER), HostedNeighbour("n2", "Tomas", Role.BUTCHER)),
        log = log,
    )

    private fun hosting(game: HostedGame = game()) = FakeServerGames().also { it.setHosted(game) }

    @Test
    fun theRowsListTheHostFirstThenGuestsAndTheFreePlaces() = runTest {
        val viewModel = HostingViewModel(2, hosting())
        viewModel.state.test {
            val state = expectMostRecentItem()
            assertEquals("Players (3 of 4)", state.playersLine)
            assertEquals(listOf("Juan", "Mara", "Ben"), state.rows.map { it.name })
            assertEquals("Host · Farmer", state.rows[0].roleLine)
            assertEquals("Vendor", state.rows[1].roleLine)
            assertEquals(listOf(PlaceRowUi("Rosa", "Farmer · AI")), state.places)
            val card = state.joinCard!!
            assertEquals("127.0.0.1 · port 4040", card.addressLine)
            assertEquals("Wi-Fi", card.reachLine)
            assertEquals("Password on", card.passwordLine)
        }
    }

    @Test
    fun placesBeyondTheNeighboursAreOpen() = runTest {
        val viewModel = HostingViewModel(2, hosting(game(players = listOf(juan)).copy(neighbours = emptyList())))
        viewModel.state.test {
            assertEquals(List(3) { PlaceRowUi("Open place", null) }, expectMostRecentItem().places)
        }
    }

    @Test
    fun pingTonesChangeAt80And200AndOfflineIsGrey() {
        assertEquals(PingTone.Good, HostingUiState.pingTone(79))
        assertEquals(PingTone.Fair, HostingUiState.pingTone(80))
        assertEquals(PingTone.Fair, HostingUiState.pingTone(200))
        assertEquals(PingTone.Poor, HostingUiState.pingTone(201))
        assertEquals(PingTone.Offline, HostingUiState.pingTone(null))
    }

    @Test
    fun todayReadsAsleepUpAndAway() {
        assertEquals("Asleep", HostingUiState.todayLine(PlayerToday.Asleep))
        assertEquals("Up · 18:40", HostingUiState.todayLine(PlayerToday.Up(Clock(13 * 60 + 40))))
        assertEquals("Away", HostingUiState.todayLine(PlayerToday.Away(null)))
        assertEquals("Away", HostingUiState.todayLine(PlayerToday.Away(Helpers())))
        assertEquals("Away · helpers on", HostingUiState.todayLine(PlayerToday.Away(Helpers(farmhand = true))))
    }

    @Test
    fun offlineGuestShowsOffline() = runTest {
        val xia = player("d-x", "Xia", Role.WORKER, ping = null)
        val viewModel = HostingViewModel(2, hosting(game(players = listOf(juan, xia))))
        viewModel.state.test {
            val row = expectMostRecentItem().rows[1]
            assertEquals(PingTone.Offline, row.tone)
            assertEquals("Offline", row.pingLine)
        }
    }

    @Test
    fun kickAsksThenKicks() = runTest {
        val servers = hosting()
        val viewModel = HostingViewModel(2, servers)
        viewModel.state.test {
            viewModel.onAction(HostingAction.OpenMenu("d-mara"))
            assertTrue(expectMostRecentItem().rows.first { it.name == "Mara" }.menuOpen)
            viewModel.onAction(HostingAction.AskKick("d-mara"))
            val asked = expectMostRecentItem()
            assertEquals(HostingConfirm.Kick("d-mara", "Mara"), asked.confirm)
            assertEquals("Kick Mara?", asked.confirm!!.title)
            assertNull(asked.menuFor)
            assertTrue(servers.kicked.isEmpty())
            viewModel.onAction(HostingAction.Confirm)
            assertNull(expectMostRecentItem().confirm)
        }
        assertEquals(listOf("d-mara"), servers.kicked)
    }

    @Test
    fun banAsksThenBans() = runTest {
        val servers = hosting()
        val viewModel = HostingViewModel(2, servers)
        viewModel.state.test {
            viewModel.onAction(HostingAction.AskBan("d-ben"))
            assertEquals(HostingConfirm.Ban("d-ben", "Ben"), expectMostRecentItem().confirm)
            assertTrue(servers.banned.isEmpty())
            viewModel.onAction(HostingAction.Confirm)
            expectMostRecentItem()
        }
        assertEquals(listOf("d-ben"), servers.banned)
    }

    @Test
    fun theHostCantBeKicked() = runTest {
        val viewModel = HostingViewModel(2, hosting())
        viewModel.state.test {
            viewModel.onAction(HostingAction.AskKick("d-juan"))
            assertNull(expectMostRecentItem().confirm)
        }
    }

    @Test
    fun dismissSendsNothing() = runTest {
        val servers = hosting()
        val viewModel = HostingViewModel(2, servers)
        viewModel.state.test {
            viewModel.onAction(HostingAction.AskBan("d-ben"))
            viewModel.onAction(HostingAction.Dismiss)
            assertNull(expectMostRecentItem().confirm)
            viewModel.onAction(HostingAction.AskStopHosting)
            viewModel.onAction(HostingAction.Dismiss)
            assertNull(expectMostRecentItem().confirm)
        }
        assertTrue(servers.kicked.isEmpty() && servers.banned.isEmpty())
        assertEquals(0, servers.stopped)
    }

    @Test
    fun bannedPlayersLeaveTheRowsAndUnbanSendsTheDevice() = runTest {
        val servers = hosting(game(banned = listOf("d-ben", "d-ghost")))
        val viewModel = HostingViewModel(2, servers)
        viewModel.state.test {
            val state = expectMostRecentItem()
            assertEquals(listOf("Juan", "Mara"), state.rows.map { it.name })
            assertEquals("Players (2 of 4)", state.playersLine)
            assertEquals(listOf(BannedRowUi("d-ben", "Ben"), BannedRowUi("d-ghost", "d-ghost")), state.banned)
            viewModel.onAction(HostingAction.Unban("d-ben"))
        }
        assertEquals(listOf("d-ben"), servers.unbanned)
    }

    @Test
    fun stopHostingAsksThenStopsAndGoesToTheTitle() = runTest {
        val servers = hosting()
        val viewModel = HostingViewModel(2, servers)
        viewModel.state.test {
            viewModel.onAction(HostingAction.AskStopHosting)
            assertEquals(HostingConfirm.Stop, expectMostRecentItem().confirm)
            assertEquals(0, servers.stopped)
            viewModel.onAction(HostingAction.Confirm)
            assertEquals(PlayDestination.Title, expectMostRecentItem().destination)
            viewModel.onAction(HostingAction.Navigated)
            assertNull(expectMostRecentItem().destination)
        }
        assertEquals(1, servers.stopped)
    }

    @Test
    fun playOpensTheWorld() = runTest {
        val viewModel = HostingViewModel(2, hosting())
        viewModel.state.test {
            viewModel.onAction(HostingAction.Play)
            assertEquals(PlayDestination.World(2), expectMostRecentItem().destination)
        }
    }

    @Test
    fun theLogReadsNewestFirstInPlainWords() = runTest {
        fun at(day: Int, event: HostEvent) = HostLogLine(0, GameDate(day), event)
        val log = listOf(
            at(14, HostEvent.Started),
            at(14, HostEvent.Joined("Mara")),
            at(14, HostEvent.TimerStarted(10)),
            at(14, HostEvent.Slept("Mara")),
            at(14, HostEvent.Saved(GameDate(15))),
            at(15, HostEvent.Kicked("Ben")),
            at(15, HostEvent.Banned("Ben")),
            at(15, HostEvent.Unbanned("d-ben")),
            at(15, HostEvent.Unbanned("d-ghost")),
        )
        val viewModel = HostingViewModel(2, hosting(game(log = log)))
        viewModel.state.test {
            val lines = expectMostRecentItem().logLines
            assertEquals(9, lines.size)
            assertEquals("Dry 15 · d-ghost was unbanned", lines[0])
            assertEquals("Dry 15 · Ben was unbanned", lines[1])
            assertEquals("Dry 15 · Ben was banned", lines[2])
            assertEquals("Dry 15 · Ben was kicked", lines[3])
            assertEquals("Dry 14 · Night passed · world saved", lines[4])
            assertEquals("Dry 14 · Mara went to bed", lines[5])
            assertEquals("Dry 14 · Day timer: 10 min", lines[6])
            assertEquals("Dry 14 · Mara joined", lines[7])
            assertEquals("Dry 14 · Hosting started", lines[8])
        }
    }
}
