package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.MAX_RECENT_WORLDS
import com.creativegrpcx.cutetownlife.core.netplay.Announcement
import com.creativegrpcx.cutetownlife.core.netplay.Heard
import com.creativegrpcx.cutetownlife.core.saves.LoadResult
import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import com.creativegrpcx.cutetownlife.core.saves.SettingsStore
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/**
 * CTL-985: hosting and joining over the loopback, with two and three devices in one test, each with its own files,
 * settings and repositories; real time is the test scheduler's (the reconnect's 30 s pass at once).
 */
class ServerGamesTest {
    private val network = LoopbackNetwork()

    private inner class Device(scope: TestScope, val id: String, version: String = VERSION) {
        /** What this device hears on the Wi-Fi (a test's announcements). */
        val heard = MutableSharedFlow<Heard>()
        private val fs = FakeFileSystem()
        private val root = "/data/saves".toPath()
        private val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val store = SaveStore(fs, root)
        val games = DefaultGameRepository(store, dispatcher, seeds = { 7 })
        val settings = DefaultSettingsRepository(SettingsStore(fs, root), dispatcher) { id }
        private val clock = object : WallClock {
            override fun nowMillis(): Long = scope.testScheduler.currentTime

            override suspend fun sleep(millis: Long) = delay(millis)
        }
        val servers = DefaultServerGames(
            games = games,
            store = store,
            settings = settings,
            network = network,
            gameVersion = version,
            clock = clock,
            dispatcher = dispatcher,
            scope = CoroutineScope(scope.backgroundScope.coroutineContext + dispatcher),
            epochMillis = { 1_000_000L + scope.testScheduler.currentTime },
            listen = { heard },
        )

        val game: RunningGame get() = assertNotNull(games.game.value)
        val server: ServerInfo get() = assertNotNull(game.server)
    }

    /** A host device with a new game in slot 1, hosting it. */
    private suspend fun TestScope.host(setup: HostSetup = HostSetup(maxPlayers = 4)): Pair<Device, HostedGame> {
        val host = Device(this, "d-host")
        assertEquals(OpenResult.Opened(), host.games.newGame(1))
        assertNull(host.game.server, "offline: no server")
        val hosted = assertIs<HostResult.Hosting>(host.servers.host(1, setup)).game
        return host to hosted
    }

    /** [device] joins [link] and, on a first visit, makes a character; every state it went through. */
    private fun TestScope.join(
        device: Device,
        link: String,
        password: String? = null,
        name: String = "Mara",
        role: Role = Role.VENDOR,
        remember: Boolean = true,
    ): List<JoinState> {
        val states = mutableListOf<JoinState>()
        backgroundScope.launch { device.servers.join(JoinTarget.Link(link), password, remember).toList(states) }
        runCurrent()
        if (states.lastOrNull() is JoinState.FirstVisit) {
            backgroundScope.launch { assertNull(device.servers.makeCharacter(name, role, emptyList())) }
            runCurrent()
        }
        return states
    }

    @Test
    fun aFirstVisitMakesACharacterAndPlaysInTheHostsWorld() = runTest {
        val (host, hosted) = host()
        assertEquals("Bagong Nayon", hosted.worldName)
        assertTrue(hosted.joinLink.startsWith("ctl://join?"))
        val hostServer = host.server
        assertTrue(hostServer.youAreHost)
        assertEquals("Juan", hostServer.hostName)
        assertEquals(Connection.Connected, hostServer.connection)

        val guest = Device(this, "d-mara")
        val states = join(guest, hosted.joinLink)
        assertEquals(JoinState.Reaching, states[0])
        assertEquals(JoinState.CheckingVersion, states[1])
        assertEquals(JoinState.Loading, states[2])
        val visit = assertIs<JoinState.FirstVisit>(states[3])
        assertEquals("Bagong Nayon", visit.worldName)
        assertEquals(GameDate.FIRST, visit.date)
        assertEquals(1, visit.players)
        assertEquals(4, visit.maxPlayers)
        assertTrue(visit.residents > 0)
        assertEquals(JoinState.InWorld(), states.last())

        assertEquals("Mara", guest.game.player.name)
        assertEquals(Role.VENDOR, guest.game.player.role)
        assertEquals(RunningGame.SERVER_SLOT, guest.game.slot)
        assertEquals("Juan", guest.server.hostName)
        assertEquals(false, guest.server.youAreHost)
        assertEquals(listOf("Juan", "Mara"), guest.server.players.map { it.name })
        // The hosting screen's players: both connected, on the loopback.
        val players = assertNotNull(host.servers.hosted.value).players
        assertEquals(listOf("d-host", "d-mara"), players.map { it.deviceId })
        assertTrue(players.all { it.connected && it.pingMillis == 0 })
        assertTrue(players.first().isHost)

        // Coming back later finds the player again: no first visit.
        guest.games.close()
        runCurrent()
        val again = join(guest, hosted.joinLink)
        assertTrue(again.none { it is JoinState.FirstVisit })
        assertEquals(JoinState.InWorld(), again.last())
        assertEquals("Mara", guest.game.player.name)
    }

    @Test
    fun twoPlayersActAndSeeEachOthersStateAndBothSleepingRunsOneNight() = runTest {
        val (host, hosted) = host()
        val guest = Device(this, "d-mara")
        join(guest, hosted.joinLink)
        val maraId = guest.game.playerId

        val walked = assertNotNull(guest.games.act(Action.Walk(30)))
        assertTrue(walked.accepted)
        runCurrent()
        val maraOnHost = host.game.state.players.first { it.id == maraId }
        assertEquals(guest.game.player.clock, maraOnHost.clock)
        assertTrue(assertNotNull(host.games.act(Action.Walk(60))).accepted)
        runCurrent()
        assertEquals(host.game.player.clock, guest.game.state.players.first { it.id == host.game.playerId }.clock)

        // A refusal comes back as the engine's.
        val refused = assertNotNull(guest.games.act(Action.Ban("d-host")))
        assertEquals(Rejection.NotHost, refused.rejection)

        assertTrue(assertNotNull(host.games.act(Action.Sleep)).accepted)
        runCurrent()
        assertEquals(GameDate.FIRST, host.game.state.date)
        assertEquals(listOf(maraId), host.server.dayWaitsFor)
        assertEquals(listOf(maraId), guest.server.dayWaitsFor)
        assertIs<PlayerToday.Asleep>(guest.server.players.first { it.isHost }.today)

        val hostNights = mutableListOf<GameDate>()
        val guestNights = mutableListOf<GameDate>()
        backgroundScope.launch { host.games.nights.collect { hostNights += it.night } }
        backgroundScope.launch { guest.games.nights.collect { guestNights += it.night } }
        assertTrue(assertNotNull(guest.games.act(Action.Sleep)).accepted)
        runCurrent()
        assertEquals(listOf(GameDate.FIRST), hostNights)
        assertEquals(listOf(GameDate.FIRST), guestNights)
        assertEquals(GameDate(2), host.game.state.date)
        assertEquals(GameDate(2), guest.game.state.date)
        // The host saved the night into its slot.
        assertEquals(GameDate(2), assertIs<LoadResult.Loaded>(host.store.load(1)).state.date)
    }

    @Test
    fun eachFailure() = runTest {
        val (host, hosted) = host(HostSetup(maxPlayers = 2, password = "sampaguita"))
        assertEquals("sampaguita", hosted.password)
        val mara = Device(this, "d-mara")
        assertEquals(JoinState.Failed(JoinFailure.NeedsPassword), join(mara, hosted.joinLink).last())
        assertEquals(JoinState.Failed(JoinFailure.WrongPassword), join(mara, hosted.joinLink, "rose").last())
        assertEquals(JoinState.InWorld(), join(mara, hosted.joinLink, "sampaguita").last())

        // Two of two: a third device is refused.
        val ben = Device(this, "d-ben")
        assertEquals(JoinState.Failed(JoinFailure.Full), join(ben, hosted.joinLink, "sampaguita").last())

        // Another version.
        val old = Device(this, "d-old", version = "0.0.9")
        assertEquals(
            JoinState.Failed(JoinFailure.OtherVersion(VERSION)),
            join(old, hosted.joinLink, "sampaguita").last(),
        )

        // Nobody at that address, or no network.
        val states = mutableListOf<JoinState>()
        backgroundScope.launch { ben.servers.join(JoinTarget.Address("10.0.0.9"), null).toList(states) }
        runCurrent()
        assertEquals(listOf(JoinState.Reaching, JoinState.Failed(JoinFailure.CantReach)), states)
        network.down = true
        assertEquals(JoinState.Failed(JoinFailure.CantReach), join(ben, hosted.joinLink).last())
        network.down = false

        // Banned: sent away, and refused after.
        backgroundScope.launch { assertNull(host.servers.ban("d-mara")) }
        runCurrent()
        assertEquals(Connection.HostStopped("Juan"), mara.server.connection)
        assertEquals(listOf("d-mara"), host.servers.hosted.value!!.banned)
        mara.games.close()
        runCurrent()
        assertEquals(JoinState.Failed(JoinFailure.Banned), join(mara, hosted.joinLink).last())

        // The password is remembered for the run: unbanned, Mara comes back without typing it.
        backgroundScope.launch { assertNull(host.servers.unban("d-mara")) }
        runCurrent()
        assertEquals(JoinState.InWorld(), join(mara, hosted.joinLink).last())
    }

    @Test
    fun aDropReconnectsWithin30SecondsAndGivesUpAfter() = runTest {
        val (host, hosted) = host()
        val guest = Device(this, "d-mara")
        join(guest, hosted.joinLink)

        network.drop("d-mara")
        runCurrent()
        assertEquals(Connection.Lost(1), guest.server.connection)
        var acted: Outcome? = null
        backgroundScope.launch { acted = guest.games.act(Action.Walk(30)) }
        runCurrent()
        assertNull(acted, "input waits while the connection is lost")
        assertTrue(host.servers.hosted.value!!.players.first { it.deviceId == "d-mara" }.pingMillis == null)

        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(Connection.Connected, guest.server.connection)
        assertTrue(assertNotNull(guest.games.act(Action.Walk(30))).accepted)
        assertTrue(host.servers.hosted.value!!.players.all { it.connected })

        // No network this time: five tries over 30 s, then it gives up.
        network.down = true
        network.drop("d-mara")
        runCurrent()
        assertEquals(Connection.Lost(1), guest.server.connection)
        advanceTimeBy(1_001 + 2_000)
        runCurrent()
        assertEquals(Connection.Lost(3), guest.server.connection)
        advanceTimeBy(4_000 + 8_000 + 15_000)
        runCurrent()
        assertEquals(Connection.GaveUp, guest.server.connection)
        assertNull(guest.games.act(Action.Walk(30)))
        // The host sets the player away after the grace (at its next tick).
        advanceTimeBy(TICK)
        runCurrent()
        assertIs<PlayerToday.Away>(host.server.players.first { !it.isHost }.today)

        // CTL-989: Try again after giving up reconnects once the host answers.
        network.down = false
        guest.games.reconnect()
        runCurrent()
        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(Connection.Connected, guest.server.connection)
    }

    @Test
    fun leavingWithHelpersBringsTheAwayNightsBackOnceOnRejoin() = runTest {
        val (host, hosted) = host()
        val guest = Device(this, "d-mara")
        join(guest, hosted.joinLink)
        val maraId = guest.game.playerId

        // CTL-990: Leave game hires the helpers, then goes away through the session, then closes.
        assertTrue(assertNotNull(guest.games.act(Action.HireHelpers(true, false, true))).accepted)
        assertTrue(assertNotNull(guest.games.act(Action.SetAway("d-mara", true))).accepted)
        guest.games.close()
        runCurrent()
        assertIs<PlayerToday.Away>(host.server.players.first { it.id == maraId }.today)
        assertTrue(assertNotNull(host.games.act(Action.Sleep)).accepted)
        runCurrent()
        assertEquals(GameDate(2), host.game.state.date)
        assertTrue(host.server.awayNights.isEmpty(), "the host wasn't away")

        join(guest, hosted.joinLink)
        val nights = guest.server.awayNights
        assertEquals(1, nights.size)
        assertEquals(1, assertNotNull(nights.single().helpers).awayDay)
        assertEquals(null, guest.game.player.away)

        guest.games.awayNightsSeen()
        runCurrent()
        assertTrue(guest.server.awayNights.isEmpty())
    }

    @Test
    fun eachPlayerSeesWhereTheOthersWereLastSeen() = runTest {
        val (host, hosted) = host()
        val guest = Device(this, "d-mara")
        join(guest, hosted.joinLink)
        val maraId = guest.game.playerId

        guest.games.moved("village-v1", 12, 7)
        runCurrent()
        assertEquals(PlayerAt("village-v1", 12, 7), host.server.spots[maraId])
        host.games.moved("market", 3, 4)
        runCurrent()
        assertEquals(PlayerAt("market", 3, 4), guest.server.spots[host.game.playerId])

        // A third device joining later is welcomed with both spots.
        val ben = Device(this, "d-ben")
        join(ben, hosted.joinLink, name = "Ben", role = Role.FARMER)
        assertEquals(PlayerAt("village-v1", 12, 7), ben.server.spots[maraId])
        assertEquals(PlayerAt("market", 3, 4), ben.server.spots[host.game.playerId])
    }

    @Test
    fun chatLinesReachEveryoneWithTheLimitAndThePresenceLines() = runTest {
        val (host, hosted) = host()
        val guest = Device(this, "d-mara")
        join(guest, hosted.joinLink)
        val maraId = guest.game.playerId
        // The host saw Mara join (a grey line); Mara's own log starts with her.
        assertEquals(listOf(ChatEvent.JOINED), host.server.chat.map { it.event })
        assertEquals("Mara", host.server.chat.single().name)

        assertEquals(ChatSent.Sent, guest.games.say(ChatSaid(ChatSay.WAVE)))
        runCurrent()
        val wave = guest.server.chat.last()
        assertEquals(ChatEvent.SAID, wave.event)
        assertEquals(ChatSaid(ChatSay.WAVE), wave.said)
        assertEquals(maraId, wave.playerId)
        assertEquals(ChatSaid(ChatSay.WAVE), host.server.chat.last().said)

        // One line every 2 seconds, checked on the device first.
        assertIs<ChatSent.TooSoon>(guest.games.say(ChatSaid(ChatSay.THANKS)))
        advanceTimeBy(2_001)
        runCurrent()
        val selling = ChatSaid(ChatSay.SELLING, "tomato", Quality.NORMAL, 45)
        assertEquals(ChatSent.Sent, guest.games.say(selling))
        runCurrent()
        assertEquals(selling, host.server.chat.last().said)
        assertEquals("Mara", host.server.chat.last().name)

        // A SELLING line needs its item and price; a phrase can't carry one.
        advanceTimeBy(2_001)
        assertEquals(ChatSent.Invalid, host.games.say(ChatSaid(ChatSay.SELLING)))
        assertEquals(ChatSent.Invalid, host.games.say(ChatSaid(ChatSay.THANKS, price = 5)))

        // Mara goes away: the host's log gets a grey leave line.
        assertTrue(assertNotNull(guest.games.act(Action.SetAway("d-mara", true))).accepted)
        runCurrent()
        assertEquals(ChatEvent.LEFT, host.server.chat.last().event)
    }

    @Test
    fun stoppingTheHostTellsTheGuests() = runTest {
        val (host, hosted) = host()
        val mara = Device(this, "d-mara")
        val ben = Device(this, "d-ben")
        join(mara, hosted.joinLink)
        join(ben, hosted.joinLink, name = "Ben", role = Role.FISHER)
        assertEquals(3, host.server.players.size)

        host.servers.stopHosting()
        runCurrent()
        assertEquals(Connection.HostStopped("Juan"), mara.server.connection)
        assertEquals(Connection.HostStopped("Juan"), ben.server.connection)
        assertNull(host.servers.hosted.value)
        assertNull(host.games.game.value)
        // The world is in the host's slot, the guests in it; nobody answers at the link now.
        val saved = assertIs<LoadResult.Loaded>(host.store.load(1)).state
        assertEquals(3, saved.players.count { it.human })
        assertEquals(JoinState.Failed(JoinFailure.CantReach), join(Device(this, "d-cy"), hosted.joinLink).last())
    }

    @Test
    fun theHostingScreenSeesLooksNeighboursAndTheLog() = runTest {
        val (host, hosted) = host(HostSetup(maxPlayers = 4, timer = HostTimer.TEN))
        assertEquals("127.0.0.1", hosted.address)
        assertTrue(hosted.neighbours.isNotEmpty(), "the solo game's AI neighbours hold their roles")
        assertTrue(hosted.neighbours.none { n -> hosted.players.any { it.playerId == n.playerId } })
        assertEquals(listOf<HostEvent>(HostEvent.Started), hosted.log.map { it.event })

        val mara = Device(this, "d-mara")
        backgroundScope.launch { mara.servers.join(JoinTarget.Link(hosted.joinLink)).toList(mutableListOf()) }
        runCurrent()
        backgroundScope.launch { assertNull(mara.servers.makeCharacter("Mara", Role.VENDOR, listOf("body/5"))) }
        runCurrent()
        val shown = assertNotNull(host.servers.hosted.value)
        assertEquals(listOf("body/5"), shown.players.first { it.deviceId == "d-mara" }.look)
        assertEquals(HostEvent.Joined("Mara"), shown.log.last().event)
        assertEquals(GameDate.FIRST, shown.log.last().date)

        // Kicked: the host's line, then the leave (a kicked player is away at once).
        backgroundScope.launch { assertTrue(host.servers.kick("d-mara")) }
        runCurrent()
        val afterKick = host.servers.hosted.value!!.log.map { it.event }.takeLast(3)
        assertEquals(listOf(HostEvent.Kicked("Mara"), HostEvent.Left("Mara"), HostEvent.WentAway("Mara")), afterKick)
        mara.games.close()
        runCurrent()
        join(mara, hosted.joinLink)
        assertEquals(HostEvent.CameBack("Mara"), host.servers.hosted.value!!.log.last().event)

        // The first to sleep starts the timer; the night saves.
        assertTrue(assertNotNull(host.games.act(Action.Sleep)).accepted)
        runCurrent()
        val slept = host.servers.hosted.value!!.log.map { it.event }.takeLast(2)
        assertEquals(listOf(HostEvent.Slept("Juan"), HostEvent.TimerStarted(10)), slept)
        assertTrue(assertNotNull(mara.games.act(Action.Sleep)).accepted)
        runCurrent()
        val night = host.servers.hosted.value!!.log.last()
        assertEquals(HostEvent.Saved(GameDate(2)), night.event)
        assertEquals(GameDate(2), night.date)

        assertTrue(host.servers.hosted.value!!.log.size <= HostedGame.LOG_LINES)
    }

    @Test
    fun aGameNearbyAppearsWithItsStatusAndExpiresAfterFiveSeconds() = runTest {
        val mara = Device(this, "d-mara")
        val seen = mutableListOf<List<NearbyWorld>>()
        backgroundScope.launch { mara.servers.gamesNearby().toList(seen) }
        runCurrent()
        assertEquals(emptyList(), seen.last())
        fun said(id: String, players: Int = 1, password: Boolean = false, version: String = VERSION) = Heard(
            "192.168.1.$id",
            Announcement(
                worldId = "w$id",
                worldName = "Town $id",
                hostName = "Host $id",
                players = players,
                maxPlayers = 4,
                gameVersion = version,
                password = password,
                port = 4040,
            ),
        )
        mara.heard.emit(said("1"))
        mara.heard.emit(said("2", password = true))
        mara.heard.emit(said("3", players = 4))
        mara.heard.emit(said("4", version = "0.0.9"))
        runCurrent()
        val list = seen.last()
        assertEquals(
            listOf(
                NearbyStatus.Open,
                NearbyStatus.Password,
                NearbyStatus.Full,
                NearbyStatus.NeedsVersion("0.0.9"),
            ),
            list.map { it.status },
        )
        assertEquals("192.168.1.1", list.first().address)
        assertEquals(4040, list.first().port)
        assertTrue(list[0].joinable && list[1].joinable && !list[2].joinable && !list[3].joinable)

        advanceTimeBy(3_000)
        mara.heard.emit(said("1"))
        runCurrent()
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(listOf("w1"), seen.last().map { it.worldId })
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(emptyList(), seen.last())
    }

    @Test
    fun aDiscoveryFailureEndsInAnEmptyList() = runTest {
        val (_, hosted) = host()
        val device = Device(this, "d-mara")
        val failing = DefaultServerGames(
            games = device.games,
            store = device.store,
            settings = device.settings,
            network = network,
            gameVersion = VERSION,
            clock = object : WallClock {
                override fun nowMillis(): Long = testScheduler.currentTime

                override suspend fun sleep(millis: Long) = delay(millis)
            },
            dispatcher = StandardTestDispatcher(testScheduler),
            scope = backgroundScope,
            listen = { error("no socket") },
        )
        assertEquals(listOf(emptyList()), failing.gamesNearby().toList())
        assertTrue(hosted.joinLink.isNotEmpty())
    }

    @Test
    fun aPasswordIsRememberedOnlyWhenAskedTo() = runTest {
        val (hostDevice, hosted) = host(HostSetup(maxPlayers = 4, password = "sampaguita"))
        val forgetful = Device(this, "d-ben")
        assertEquals(
            JoinState.InWorld(),
            join(forgetful, hosted.joinLink, "sampaguita", name = "Ben", remember = false).last(),
        )
        forgetful.games.close()
        runCurrent()
        assertEquals(JoinState.Failed(JoinFailure.NeedsPassword), join(forgetful, hosted.joinLink).last())

        val keeper = Device(this, "d-mara")
        assertEquals(JoinState.InWorld(), join(keeper, hosted.joinLink, "sampaguita").last())
        keeper.games.close()
        runCurrent()
        // An address with the world's id finds the remembered password too.
        val states = mutableListOf<JoinState>()
        backgroundScope.launch {
            keeper.servers.join(JoinTarget.Address("127.0.0.1", 4040, worldId = "wrong")).toList(states)
        }
        runCurrent()
        assertEquals(JoinState.Failed(JoinFailure.NeedsPassword), states.last())
        states.clear()
        val worldId = DefaultServerGames.worldIdOf(hostDevice.game.state)
        backgroundScope.launch {
            keeper.servers.join(JoinTarget.Address("127.0.0.1", 4040, worldId)).toList(states)
        }
        runCurrent()
        assertEquals(JoinState.InWorld(), states.last())
    }

    @Test
    fun aFirstVisitListsTheHostThenThePlayersThenTheNeighbours() = runTest {
        val (_, hosted) = host()
        val ben = Device(this, "d-ben")
        join(ben, hosted.joinLink, name = "Ben", role = Role.FISHER)
        val mara = Device(this, "d-mara")
        val visit = assertIs<JoinState.FirstVisit>(join(mara, hosted.joinLink).first { it is JoinState.FirstVisit })
        assertEquals("Juan", visit.hostName)
        assertEquals(listOf("Juan", "Ben"), visit.people.take(2).map { it.name })
        assertEquals(listOf(true, false), visit.people.take(2).map { it.isHost })
        assertTrue(visit.people.take(2).none { it.ai })
        assertTrue(visit.people.drop(2).isNotEmpty() && visit.people.drop(2).all { it.ai && !it.isHost })
    }

    @Test
    fun aCharacterMadeAfterDayOneGetsAWelcomeKitAndOnDayOneNone() = runTest {
        val (host, hosted) = host()
        val early = Device(this, "d-early")
        assertEquals(JoinState.InWorld(null), join(early, hosted.joinLink, name = "Eli").last())

        assertTrue(assertNotNull(host.games.act(Action.Sleep)).accepted)
        runCurrent()
        assertTrue(assertNotNull(early.games.act(Action.Sleep)).accepted)
        runCurrent()
        assertEquals(GameDate(2), host.game.state.date)

        val late = Device(this, "d-late")
        val last = assertIs<JoinState.InWorld>(join(late, hosted.joinLink, name = "Lia", role = Role.FISHER).last())
        val kit = assertNotNull(last.kit)
        assertEquals(2, kit.day)
        assertEquals(Role.FISHER, kit.role)
        assertTrue(kit.grant > 0, "others are worth something")
        assertEquals(late.game.player.cash, kit.cash)
        assertEquals(late.game.player.plots.size, kit.plots)
        assertTrue(kit.tools.isNotEmpty())
        assertEquals(kit.tools.sortedBy { it.ordinal }, kit.tools)

        // Coming back is not a first visit: no kit.
        late.games.close()
        runCurrent()
        assertEquals(JoinState.InWorld(null), join(late, hosted.joinLink).last())
    }

    @Test
    fun recentWorldsAreWrittenNewestFirstCappedAndTheSameWorldReplaced() = runTest {
        val (_, hosted) = host()
        val mara = Device(this, "d-mara")
        join(mara, hosted.joinLink)
        val first = mara.servers.recentWorlds.first().single()
        assertEquals("Bagong Nayon", first.worldName)
        assertEquals("Juan", first.hostName)
        assertEquals("Mara", first.characterName)
        assertEquals(Role.VENDOR.name, first.role)
        assertEquals("127.0.0.1", first.address)
        assertEquals(4040, first.port)
        assertEquals(GameDate.FIRST, first.date)

        // Joining the same world again replaces its entry and refreshes the time.
        mara.games.close()
        advanceTimeBy(5_000)
        runCurrent()
        join(mara, hosted.joinLink)
        val again = mara.servers.recentWorlds.first()
        assertEquals(1, again.size)
        assertTrue(again.single().lastPlayedMillis > first.lastPlayedMillis)

        // Six other worlds: newest first, at most five.
        mara.settings.update { s ->
            s.copy(
                recentWorlds =
                    (1..MAX_RECENT_WORLDS).map { n -> first.copy(worldId = "w-old-$n", worldName = "Old $n") } +
                        s.recentWorlds,
            )
        }
        mara.games.close()
        runCurrent()
        join(mara, hosted.joinLink)
        val capped = mara.servers.recentWorlds.first()
        assertEquals(MAX_RECENT_WORLDS, capped.size)
        assertEquals("Bagong Nayon", capped.first().worldName)
        assertEquals(listOf("Old 1", "Old 2", "Old 3", "Old 4"), capped.drop(1).map { it.worldName })
    }

    private companion object {
        const val VERSION = "0.1.0"
        const val TICK = DefaultServerGames.TICK_MILLIS + 1
    }
}
