package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.MAX_RECENT_WORLDS
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.model.RecentWorld
import com.creativegrpcx.cutetownlife.core.netplay.ActResult
import com.creativegrpcx.cutetownlife.core.netplay.ChatId
import com.creativegrpcx.cutetownlife.core.netplay.ChatLimiter
import com.creativegrpcx.cutetownlife.core.netplay.ChatMessage
import com.creativegrpcx.cutetownlife.core.netplay.ClientMessage
import com.creativegrpcx.cutetownlife.core.netplay.DayTimer
import com.creativegrpcx.cutetownlife.core.netplay.Discovery
import com.creativegrpcx.cutetownlife.core.netplay.Heard
import com.creativegrpcx.cutetownlife.core.netplay.HostConfig
import com.creativegrpcx.cutetownlife.core.netplay.HostSession
import com.creativegrpcx.cutetownlife.core.netplay.JoinLink
import com.creativegrpcx.cutetownlife.core.netplay.LoopbackHost
import com.creativegrpcx.cutetownlife.core.netplay.NearbyTag
import com.creativegrpcx.cutetownlife.core.netplay.PROTOCOL_VERSION
import com.creativegrpcx.cutetownlife.core.netplay.PlayerSpot
import com.creativegrpcx.cutetownlife.core.netplay.RefusedReason
import com.creativegrpcx.cutetownlife.core.netplay.ServerMessage
import com.creativegrpcx.cutetownlife.core.netplay.Transport
import com.creativegrpcx.cutetownlife.core.netplay.Versions
import com.creativegrpcx.cutetownlife.core.netplay.chatRefusal
import com.creativegrpcx.cutetownlife.core.netplay.gamesNearby
import com.creativegrpcx.cutetownlife.core.saves.LoadResult
import com.creativegrpcx.cutetownlife.core.saves.SaveMeta
import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import com.creativegrpcx.cutetownlife.core.saves.SlotInfo
import com.creativegrpcx.cutetownlife.core.saves.WriteResult
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerNight
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.dayWaitsFor
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.sim.playerFor
import com.creativegrpcx.cutetownlife.core.sim.reduce
import kotlin.time.Clock.System as UtcClock
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The game's version, as the app ships it (the hello's; composeApp provides it from AppVersion). */
data class GameVersion(val name: String)

/** The real [WallClock]: monotonic millis and [delay]. */
internal object SystemWallClock : WallClock {
    private val start = TimeSource.Monotonic.markNow()

    override fun nowMillis(): Long = start.elapsedNow().inWholeMilliseconds

    override suspend fun sleep(millis: Long) = delay(millis)
}

/** A server world played through [DefaultGameRepository] (CTL-985): what it calls while the world is attached. */
internal interface RemoteGame {
    /** The tutorial tips and the look kept on this device for the world (not sent to the host). */
    var tutorial: TutorialProgress
    var look: List<String>?

    /** Sends [action]; the outcome on the host's next state, or null while the connection is down. */
    suspend fun act(action: Action): Outcome?

    /** Publishes the running game again. */
    suspend fun publish()

    /** Tells the host the player stands on tile ([x], [y]) of [map] (CTL-989); nothing while the connection is down. */
    suspend fun moved(map: String, x: Int, y: Int)

    /** Tries to reach the host again after [Connection.GaveUp] (CTL-989); nothing otherwise. */
    suspend fun reconnect()

    /** "While you were away" was read (CTL-990): the away nights are dropped. */
    suspend fun awayNightsSeen()

    /** Says [said] in the chat (CTL-991). */
    suspend fun say(said: ChatSaid): ChatSent

    /** The host saves the world it holds; a guest has nothing to save (true). */
    suspend fun save(): Boolean

    /** Leaves the world (the host stops hosting). */
    suspend fun leave()
}

/**
 * Where the loopback hosts of this process listen (CTL-985): an address and port per [LoopbackHost]. A guest on this
 * device (or a test's other devices) connects through it; the Ktor transport (CTL-993) adds the network. [down] makes
 * nothing answer (a test's lost Wi-Fi).
 */
internal class LoopbackNetwork {
    private val hosts = mutableMapOf<Pair<String, Int>, LoopbackHost>()
    var down: Boolean = false

    /** [host] listens at [address]:[port]; false when another already does. */
    fun open(address: String, port: Int, host: LoopbackHost): Boolean {
        val key = key(address, port)
        if (key in hosts) return false
        hosts[key] = host
        return true
    }

    fun close(address: String, port: Int) {
        hosts -= key(address, port)
    }

    /** A connection to the host at [address]:[port], or null when none answers. */
    suspend fun connect(address: String, port: Int): Transport? =
        if (down) null else hosts[key(address, port)]?.connect()

    /** Drops [deviceId]'s connections as a network drop would. */
    suspend fun drop(deviceId: String) = hosts.values.toList().forEach { it.drop(deviceId) }

    private fun key(address: String, port: Int) = (if (address == "localhost") LOOPBACK_ADDRESS else address) to port

    companion object {
        const val LOOPBACK_ADDRESS = "127.0.0.1"
    }
}

/**
 * [ServerGames] on this device (CTL-985): a hosted world runs in a [HostSession] behind a [LoopbackHost] (saved into
 * its slot after each night), and every world played, hosted or joined, is a [Client] attached to [games]. Client
 * bookkeeping runs on [dispatcher] (serial); [clock] gives the real time (the reconnect's waits, the host's tick).
 */
internal class DefaultServerGames(
    private val games: DefaultGameRepository,
    private val store: SaveStore,
    private val settings: SettingsRepository,
    private val network: LoopbackNetwork,
    gameVersion: String,
    private val clock: WallClock,
    private val dispatcher: CoroutineDispatcher,
    private val scope: CoroutineScope,
    private val epochMillis: () -> Long = { UtcClock.now().toEpochMilliseconds() },
    private val listen: () -> Flow<Heard> = { if (Discovery.available) Discovery.listen() else emptyFlow() },
) : ServerGames {
    private val versions = Versions(gameVersion, PROTOCOL_VERSION)
    private val hostedState = MutableStateFlow<HostedGame?>(null)
    override val hosted: StateFlow<HostedGame?> = hostedState.asStateFlow()

    /** The world hosted here. */
    private class Hosting(
        val slot: Int,
        val setup: HostSetup,
        val config: HostConfig,
        val meta: SaveMeta,
        val loopback: LoopbackHost,
        val hostDevice: String,
        var ticker: Job? = null,
        var client: Client? = null,
    ) {
        /** The host's log (CTL-987), oldest first, at most [HostedGame.LOG_LINES]. */
        val log = ArrayDeque<HostLogLine>()

        /** What [hosted] showed last, and whether the day timer ran then: the log's diff. */
        var last: HostedGame? = null
        var timerRan = false
        var date: GameDate? = null
    }

    private var hosting: Hosting? = null

    /** A first visit waiting for [makeCharacter]. */
    private var visiting: Client? = null

    /** Passwords that let this device in, by world id, for the app's run (D-1002). */
    private val passwords = mutableMapOf<String, String>()

    /** Where a target points. */
    private data class Address(val address: String, val port: Int, val worldId: String?)

    override suspend fun host(slot: Int, setup: HostSetup): HostResult {
        if (hosting != null) return HostResult.Failed("already hosting")
        val loaded = withContext(dispatcher) { store.load(slot) }
        val start = when (loaded) {
            LoadResult.Empty -> return HostResult.Empty
            is LoadResult.Failed -> return HostResult.Failed("the save in slot $slot doesn't load")
            is LoadResult.Loaded -> loaded
        }
        val device = settings.deviceId()
        val state = start.state
        val mine = state.players.firstOrNull { it.deviceId == device }
            ?: state.players.firstOrNull { it.human && (it.deviceId == null || it.deviceId == state.hostDeviceId) }
            ?: return HostResult.Failed("no player of this device in slot $slot")
        // The save's player plays from this device, which hosts.
        val bound = state.copy(players = state.players.map { if (it.id == mine.id) it.copy(deviceId = device) else it })
        val world = reduce(bound, Action.SetHost(device, setup.maxPlayers)).state
        val info = start.info
        val meta = info.toMeta()
        val config = HostConfig(
            worldId = worldIdOf(world),
            worldName = info?.villageName ?: GameRepository.DEFAULT_VILLAGE,
            versions = versions,
            password = setup.password,
            dayTimer = setup.timer.dayTimer,
        )
        // A solo game running is saved before the world is read from its slot again.
        games.close()
        val session = HostSession(world, config) { store.save(slot, it, meta) == WriteResult.Done }
        store.save(slot, session.state, meta)
        lateinit var current: Hosting
        val loopback = LoopbackHost(session, clock::nowMillis) { hostedState.value = logged(current, it) }
        current = Hosting(slot, setup, config, meta, loopback, device)
        if (!network.open(LoopbackNetwork.LOOPBACK_ADDRESS, setup.port, loopback)) {
            return HostResult.Failed("port ${setup.port} is taken")
        }
        hosting = current
        hostedState.value = loopback.read { logged(current, it) }
        current.ticker = scope.launch {
            while (true) {
                clock.sleep(TICK_MILLIS)
                loopback.tick()
            }
        }
        val client = Client(
            Address(LoopbackNetwork.LOOPBACK_ADDRESS, setup.port, config.worldId),
            device,
            setup.password,
            slot,
            tutorial = info.tutorial(),
            hosted = current,
        )
        current.client = client
        if (client.open() !is ServerMessage.Welcome || client.playerId == null) {
            stopHosting()
            return HostResult.Failed("the host's own device couldn't join")
        }
        attach(client)
        return HostResult.Hosting(hostedState.value!!)
    }

    override suspend fun kick(deviceId: String): Boolean {
        val current = hosting ?: return false
        if (deviceId == current.hostDevice) return false
        val name = current.last?.players?.firstOrNull { it.deviceId == deviceId && it.connected }?.name
            ?: return false
        note(current, HostEvent.Kicked(name))
        return current.loopback.kick(deviceId)
    }

    override suspend fun ban(deviceId: String): Rejection? {
        val client = hosting?.client ?: return Rejection.NotHost
        val outcome = client.act(Action.Ban(deviceId)) ?: return Rejection.NotHost
        if (outcome.accepted) {
            val current = hosting ?: return outcome.rejection
            val name = current.last?.players?.firstOrNull { it.deviceId == deviceId }?.name ?: deviceId
            note(current, HostEvent.Banned(name))
            if (deviceId != current.hostDevice) current.loopback.kick(deviceId)
        }
        return outcome.rejection
    }

    override suspend fun unban(deviceId: String): Rejection? {
        val client = hosting?.client ?: return Rejection.NotHost
        val outcome = client.act(Action.Unban(deviceId)) ?: return Rejection.NotHost
        if (outcome.accepted) hosting?.let { note(it, HostEvent.Unbanned(deviceId)) }
        return outcome.rejection
    }

    /** Adds [event] to [current]'s log and shows it. */
    private fun note(current: Hosting, event: HostEvent) {
        val date = current.date ?: return
        current.log.addLast(HostLogLine(clock.nowMillis(), date, event))
        while (current.log.size > HostedGame.LOG_LINES) current.log.removeFirst()
        if (hosting === current) hostedState.value = current.last?.copy(log = current.log.toList())
    }

    /**
     * [current]'s hosted world now, its log brought up to date from what changed since it was last shown (CTL-987):
     * joins, comebacks and leaves (never the host's own connection), who slept or went away, the timer and the night.
     */
    private fun logged(current: Hosting, session: HostSession): HostedGame {
        val next = hostedOf(current, session)
        val before = current.last
        val date = session.state.date
        val events = mutableListOf<HostEvent>()
        if (before == null) {
            events += HostEvent.Started
        } else {
            if (current.date != null && current.date != date) events += HostEvent.Saved(date)
            val was = before.players.associateBy { it.deviceId }
            for (player in next.players) {
                val old = was[player.deviceId]
                if (old == null) {
                    if (player.connected) events += HostEvent.Joined(player.name)
                    continue
                }
                if (!player.isHost && !old.connected && player.connected) events += HostEvent.CameBack(player.name)
                if (!player.isHost && old.connected && !player.connected) events += HostEvent.Left(player.name)
                if (current.date == date && old.today != player.today) {
                    when (player.today) {
                        PlayerToday.Asleep -> events += HostEvent.Slept(player.name)

                        is PlayerToday.Away -> if (old.today !is PlayerToday.Away) {
                            events +=
                                HostEvent.WentAway(player.name)
                        }

                        is PlayerToday.Up -> Unit
                    }
                }
            }
        }
        val timerRuns = session.timerEnds != null
        if (timerRuns && !current.timerRan) events += HostEvent.TimerStarted(current.setup.timer.minutes)
        current.timerRan = timerRuns
        current.date = date
        val now = clock.nowMillis()
        events.forEach { current.log.addLast(HostLogLine(now, date, it)) }
        while (current.log.size > HostedGame.LOG_LINES) current.log.removeFirst()
        return next.copy(log = current.log.toList()).also { current.last = it }
    }

    override suspend fun stopHosting() {
        val current = hosting ?: return
        hosting = null
        current.client?.let { it.leaving = true }
        current.ticker?.cancel()
        current.loopback.read { store.save(current.slot, it.state, current.meta) }
        current.loopback.stop()
        network.close(LoopbackNetwork.LOOPBACK_ADDRESS, current.setup.port)
        hostedState.value = null
        current.client?.let { games.detach(it) }
    }

    override fun gamesNearby(): Flow<List<NearbyWorld>> = flow { emitAll(gamesNearby(listen(), clock::nowMillis)) }
        .map { games ->
            games.map { game ->
                val a = game.announcement
                NearbyWorld(
                    worldId = a.worldId,
                    worldName = a.worldName,
                    hostName = a.hostName,
                    address = game.address,
                    port = game.port,
                    players = a.players,
                    maxPlayers = a.maxPlayers,
                    status = when (val tag = a.tagFor(versions)) {
                        null -> NearbyStatus.Open
                        NearbyTag.Password -> NearbyStatus.Password
                        NearbyTag.Full -> NearbyStatus.Full
                        is NearbyTag.NeedsVersion -> NearbyStatus.NeedsVersion(tag.gameVersion)
                    },
                )
            }
        }
        .catch { emit(emptyList()) }

    override val recentWorlds: Flow<List<RecentWorld>> = settings.settings.map { it.recentWorlds }

    override fun join(target: JoinTarget, password: String?, remember: Boolean): Flow<JoinState> = flow {
        emit(JoinState.Reaching)
        val address = resolve(target)
        if (address == null) {
            emit(JoinState.Failed(JoinFailure.CantReach))
            return@flow
        }
        val device = settings.deviceId()
        val pw = password ?: address.worldId?.let { passwords[it] }
        val client = Client(address, device, pw, RunningGame.SERVER_SLOT, TutorialProgress(), hosted = null)
        if (!client.connect()) {
            emit(JoinState.Failed(JoinFailure.CantReach))
            return@flow
        }
        emit(JoinState.CheckingVersion)
        val welcome = when (val reply = client.hello()) {
            null -> {
                emit(JoinState.Failed(JoinFailure.CantReach))
                return@flow
            }

            is ServerMessage.Refused -> {
                emit(JoinState.Failed(reply.reason.failure))
                return@flow
            }

            is ServerMessage.Welcome -> reply

            else -> error("not a hello's answer: $reply")
        }
        emit(JoinState.Loading)
        if (pw != null && remember) passwords[welcome.worldId] = pw
        var inWorld = false
        try {
            var kit: WelcomeKit? = null
            if (client.playerId == null) {
                visiting = client
                val state = welcome.state
                val host = state.players.firstOrNull { it.deviceId != null && it.deviceId == state.hostDeviceId }
                val humans = state.players.filter { it.human && it !== host }
                val people = listOfNotNull(host).map { it.asPerson(host = true) } +
                    humans.map { it.asPerson(host = false) } +
                    state.players.filter { it.isNeighbor }.map { it.asPerson(host = false) }
                emit(
                    JoinState.FirstVisit(
                        worldName = welcome.worldName,
                        date = state.date,
                        players = state.players.count { it.human },
                        maxPlayers = state.maxPlayers,
                        residents = state.population,
                        hostName = host?.name.orEmpty(),
                        people = people,
                    ),
                )
                client.inWorld.first { it }
                visiting = null
                kit = client.currentState?.let { now -> now.playerFor(device)?.let { welcomeKit(now, it) } }
            }
            attach(client)
            inWorld = true
            client.currentState?.let { now ->
                remember(client, welcome.worldId, welcome.worldName, now)
            }
            emit(JoinState.InWorld(kit))
        } finally {
            if (!inWorld) {
                withContext(NonCancellable) {
                    if (visiting === client) visiting = null
                    client.leave()
                }
            }
        }
    }

    /** The welcome kit of a character just made, or null on the world's first day. */
    private fun welcomeKit(state: GameState, player: Player): WelcomeKit? {
        val role = player.role ?: return null
        if (state.date.day <= 1) return null
        return WelcomeKit(
            day = state.date.day,
            role = role,
            cash = player.cash,
            grant = player.flowsToday[MoneyFlow.JOIN_GRANT] ?: 0L,
            goods = player.inventory.totals.filterValues { it > 0 }.mapValues { it.value.toInt() },
            tools = player.tools.keys.sortedBy { it.ordinal },
            plots = player.plots.size,
            animals = player.animals.size,
        )
    }

    /** Puts the world at the top of the recent worlds (the same world replaced, at most [MAX_RECENT_WORLDS]). */
    private suspend fun remember(client: Client, worldId: String, worldName: String, state: GameState) {
        val me = state.playerFor(client.deviceId) ?: return
        val host = state.players.firstOrNull { it.deviceId != null && it.deviceId == state.hostDeviceId }
        val entry = RecentWorld(
            worldId = worldId,
            worldName = worldName,
            hostName = host?.name.orEmpty(),
            address = client.address.address,
            port = client.address.port,
            characterName = me.name,
            role = me.role?.name,
            date = state.date,
            lastPlayedMillis = epochMillis(),
        )
        settings.update { s ->
            s.copy(
                recentWorlds = (
                    listOf(entry) + s.recentWorlds.filter {
                        it.worldId != worldId
                    }
                    ).take(MAX_RECENT_WORLDS),
            )
        }
    }

    /** Brings a recent world's date and time up to date as the client leaves it. */
    private suspend fun refreshRecent(worldId: String, date: GameDate) {
        if (settings.settings.value.recentWorlds.none { it.worldId == worldId }) return
        val now = epochMillis()
        settings.update { s ->
            s.copy(
                recentWorlds = s.recentWorlds.map {
                    if (it.worldId == worldId) it.copy(date = date, lastPlayedMillis = now) else it
                },
            )
        }
    }

    override suspend fun makeCharacter(name: String, role: Role, look: List<String>, pronoun: Pronoun?): Rejection? {
        val client = visiting ?: return Rejection.NoSuchDevice("")
        val outcome = client.act(Action.JoinWorld(client.deviceId, name, role, look, pronoun))
            ?: return Rejection.NoSuchDevice(client.deviceId)
        return outcome.rejection
    }

    private suspend fun attach(client: Client) {
        games.attach(client)
        client.attached = true
        client.publish()
    }

    private fun resolve(target: JoinTarget): Address? = when (target) {
        is JoinTarget.Link -> JoinLink.parse(target.link)?.let { Address(it.host, it.port, it.worldId) }
        is JoinTarget.Address -> Address(target.address.trim(), target.port, target.worldId)
    }

    private fun hostedOf(current: Hosting, session: HostSession): HostedGame {
        val state = session.state
        val connected = session.connected
        return HostedGame(
            worldId = current.config.worldId,
            worldName = current.config.worldName,
            address = LoopbackNetwork.LOOPBACK_ADDRESS,
            joinLink = JoinLink(
                LoopbackNetwork.LOOPBACK_ADDRESS,
                current.setup.port,
                current.config.worldId,
                versions.gameVersion,
            ).format(),
            port = current.setup.port,
            who = current.setup.who,
            password = current.setup.password,
            timer = current.setup.timer,
            maxPlayers = state.maxPlayers,
            players = state.players.filter { it.human && it.deviceId != null }.map { player ->
                val device = player.deviceId!!
                val on = device in connected
                HostedPlayer(
                    deviceId = device,
                    playerId = player.id,
                    name = player.name,
                    role = player.role,
                    isHost = device == state.hostDeviceId,
                    connected = on,
                    pingMillis = if (on) 0 else null,
                    today = player.today,
                    look = player.look,
                )
            },
            neighbours = state.players.filter { it.isNeighbor }.map { HostedNeighbour(it.id, it.name, it.role) },
            banned = state.banned.sorted(),
        )
    }

    /**
     * One connection to a world, kept across drops (D-1002): its state from the host, the actions in flight, and the
     * reconnect. [hosted] is set for the host's own device. Every field changes on [dispatcher].
     */
    private inner class Client(
        val address: Address,
        val deviceId: String,
        val password: String?,
        val slot: Int,
        override var tutorial: TutorialProgress,
        val hosted: Hosting?,
    ) : RemoteGame {
        override var look: List<String>? = null
        var attached = false
        var leaving = false
        var playerId: String? = null
        val inWorld = MutableStateFlow(false)

        private var transport: Transport? = null
        private var generation = 0
        private var welcomedIn = 0
        private var welcome: CompletableDeferred<ServerMessage?>? = null
        private var reconnecting = false
        private var state: GameState? = null

        /** The world's state as last heard. */
        val currentState: GameState? get() = state
        private var worldId = ""
        private var worldName = ""
        private var connection: Connection = Connection.Connected
        private var timerEndsAt: Long? = null
        private var spots: Map<String, PlayerAt> = emptyMap()

        /** The away nights the last Welcome handed back (CTL-990), until they are seen. */
        private var awayNights: List<PlayerNight> = emptyList()
        private var lastSent: PlayerSpot? = null

        /** Today's chat lines (CTL-991) and this player's own 2-second limit. */
        private var chat: List<ChatLine> = emptyList()
        private var chatIds = 0L
        private var limiter = ChatLimiter()
        private var seq = 0L
        private val pending = mutableMapOf<Long, CompletableDeferred<Outcome?>>()
        private val accepted = ArrayDeque<Pair<Long, ActResult>>()

        /** Connects and says hello: the Welcome, the refusal, or null when nobody answered. */
        suspend fun open(): ServerMessage? = if (connect()) hello() else null

        /** Opens a connection; false when nobody answers. */
        suspend fun connect(): Boolean = withContext(dispatcher) {
            val t = network.connect(address.address, address.port) ?: return@withContext false
            val gen = ++generation
            transport = t
            welcome = CompletableDeferred()
            scope.launch(dispatcher) { read(t, gen) }
            true
        }

        /** Says hello on the open connection: the Welcome, the refusal, or null when it closed first. */
        suspend fun hello(): ServerMessage? {
            val answer = withContext(dispatcher) {
                transport?.send(ClientMessage.Hello(versions.gameVersion, versions.protocolVersion, deviceId, password))
                welcome
            } ?: return null
            return answer.await()
        }

        private suspend fun read(t: Transport, gen: Int) {
            t.incoming.collect { if (gen == generation) handle(it) }
            if (gen != generation) return
            welcome?.complete(null)
            failPending()
            val wasIn = welcomedIn == gen
            if (!wasIn || leaving || reconnecting || connection != Connection.Connected) return
            scope.launch(dispatcher) { retryConnection() }
        }

        private suspend fun handle(message: ServerMessage) {
            when (message) {
                is ServerMessage.Welcome -> {
                    welcomedIn = generation
                    worldId = message.worldId
                    worldName = message.worldName
                    if (message.you != null) playerId = message.you
                    connection = Connection.Connected
                    spots = message.spots.mapValues { (_, at) -> PlayerAt(at.map, at.x, at.y) }
                    if (message.awayNights.isNotEmpty()) awayNights = message.awayNights
                    setState(message.state)
                    welcome?.complete(message)
                }

                is ServerMessage.Refused -> welcome?.complete(message)

                is ServerMessage.StateChanged -> {
                    setState(message.state)
                    accepted.removeFirstOrNull()?.let { (seq, result) ->
                        pending.remove(seq)?.complete(result.toOutcome(message.state, playerId))
                    }
                }

                is ServerMessage.Accepted -> if (message.seq in
                    pending
                ) {
                    accepted.addLast(message.seq to message.outcome)
                }

                is ServerMessage.Rejected -> pending.remove(message.seq)?.let { done ->
                    val now = state ?: return@let done.complete(null)
                    done.complete(Outcome(now, message.refusal, playerId))
                }

                is ServerMessage.TimerWarning -> {
                    timerEndsAt = clock.nowMillis() + message.millisLeft
                    publish()
                }

                is ServerMessage.Moved -> {
                    spots = spots + (message.playerId to PlayerAt(message.spot.map, message.spot.x, message.spot.y))
                    publish()
                }

                is ServerMessage.Chat -> {
                    val said = message.message.toSaid() ?: return
                    val now = state ?: return
                    val name = now.players.firstOrNull { it.id == message.from }?.name ?: return
                    addLine(message.from, name, ChatEvent.SAID, said)
                    publish()
                }

                ServerMessage.Bye -> if (!leaving) {
                    connection = Connection.HostStopped(hostName())
                    failPending()
                    publish()
                }
            }
        }

        private suspend fun setState(next: GameState) {
            val before = state
            state = next
            if (playerId == null) playerId = next.playerFor(deviceId)?.id
            if (playerId != null) inWorld.value = true
            if (before != null && next.date != before.date) chat = emptyList()
            if (before != null) presenceLines(before, next)
            if (before != null && next.date != before.date) {
                timerEndsAt = null
                if (attached) next.lastNight?.let { games.remoteNight(this, it) }
            }
            publish()
        }

        override suspend fun moved(map: String, x: Int, y: Int) {
            withContext(dispatcher) {
                val t = transport
                if (t == null || connection != Connection.Connected || leaving) return@withContext
                val spot = PlayerSpot(map, x, y)
                if (spot == lastSent) return@withContext
                lastSent = spot
                t.send(ClientMessage.Moved(spot))
            }
        }

        /** The other humans who joined (new, or back from away) or left (went away) between two states. */
        private fun presenceLines(before: GameState, next: GameState) {
            val me = playerId ?: return
            val was = before.players.filter { it.human && it.away == null }.map { it.id }.toSet()
            next.players.filter { it.human && it.id != me }.forEach { p ->
                when {
                    p.away == null && p.id !in was -> addLine(p.id, p.name, ChatEvent.JOINED, null)
                    p.away != null && p.id in was -> addLine(p.id, p.name, ChatEvent.LEFT, null)
                }
            }
        }

        private fun addLine(from: String, name: String, event: ChatEvent, said: ChatSaid?) {
            val clock = state?.players?.firstOrNull { it.id == playerId }?.clock ?: return
            val line = ChatLine(++chatIds, from, name, event, said, this@DefaultServerGames.clock.nowMillis(), clock)
            chat = (chat + line).takeLast(MAX_CHAT_LINES)
        }

        override suspend fun say(said: ChatSaid): ChatSent = withContext(dispatcher) {
            val t = transport
            val me = playerId
            if (t == null || me == null || connection != Connection.Connected || leaving) {
                return@withContext ChatSent.NotConnected
            }
            val message = said.toMessage()
            if (chatRefusal(message) != null) return@withContext ChatSent.Invalid
            val now = clock.nowMillis()
            val wait = limiter.waitMillis(me, now)
            if (wait > 0) return@withContext ChatSent.TooSoon(wait)
            limiter = limiter.sent(me, now)
            t.send(ClientMessage.Chat(message))
            ChatSent.Sent
        }

        override suspend fun reconnect() {
            val retry = withContext(dispatcher) {
                if (connection != Connection.GaveUp || reconnecting || leaving) return@withContext false
                reconnecting = true
                true
            }
            if (retry) scope.launch(dispatcher) { retryConnection() }
        }

        /** D-1002: tries again after 1, 2, 4, 8 and 15 s (30 s in all), then gives up. */
        private suspend fun retryConnection() {
            reconnecting = true
            for ((i, wait) in RETRY_MILLIS.withIndex()) {
                connection = Connection.Lost(i + 1)
                publish()
                clock.sleep(wait)
                if (leaving) return
                if (open() is ServerMessage.Welcome) {
                    reconnecting = false
                    lastSent = null
                    publish()
                    return
                }
            }
            reconnecting = false
            connection = Connection.GaveUp
            publish()
        }

        private fun failPending() {
            pending.values.forEach { it.complete(null) }
            pending.clear()
            accepted.clear()
        }

        override suspend fun act(action: Action): Outcome? = withContext(dispatcher) {
            val t = transport
            if (t == null || connection != Connection.Connected || leaving) return@withContext null
            val done = CompletableDeferred<Outcome?>()
            val id = ++seq
            pending[id] = done
            t.send(ClientMessage.Act(action, id))
            done
        }?.await()

        override suspend fun publish() {
            if (!attached) return
            val now = state ?: return
            val me = playerId ?: return
            val running = RunningGame(
                slot = slot,
                state = now,
                playerId = me,
                villageName = worldName,
                look = look ?: now.players.firstOrNull { it.id == me }?.look.orEmpty(),
                tutorial = tutorial,
                server = ServerInfo(
                    worldId = worldId,
                    worldName = worldName,
                    hostName = hostName(),
                    youAreHost = hosted != null,
                    players = now.players.filter { it.human }.map { it.asServerPlayer(now) },
                    dayWaitsFor = dayWaitsFor(now),
                    timerEndsAt = timerEndsAt,
                    connection = connection,
                    spots = spots,
                    awayNights = awayNights,
                    chat = chat,
                ),
            )
            games.publishRemote(this, running)
        }

        override suspend fun awayNightsSeen() {
            withContext(dispatcher) {
                if (awayNights.isEmpty()) return@withContext
                awayNights = emptyList()
                publish()
            }
        }

        override suspend fun save(): Boolean {
            val current = hosted ?: return true
            return current.loopback.read { store.save(current.slot, it.state, current.meta) == WriteResult.Done }
        }

        override suspend fun leave() {
            if (hosted != null && hosting === hosted) {
                stopHosting()
                return
            }
            withContext(dispatcher) {
                leaving = true
                failPending()
            }
            state?.let { refreshRecent(worldId, it.date) }
            transport?.send(ClientMessage.Bye)
            transport?.close()
        }

        private fun hostName(): String {
            val now = state ?: return ""
            return now.players.firstOrNull { it.deviceId != null && it.deviceId == now.hostDeviceId }?.name.orEmpty()
        }
    }

    companion object {
        /** The host's tick (the reconnect grace, the day timer): once a second. */
        const val TICK_MILLIS = 1_000L

        /** D-1002's waits between reconnect tries: 30 s in all. */
        val RETRY_MILLIS = listOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L)

        /** A world's id, from its seed: the same each time the save is hosted. */
        fun worldIdOf(state: GameState): String = "w" + state.worldSeed.toUInt().toString(16)
    }
}

private val HostTimer.dayTimer: DayTimer
    get() = when (this) {
        HostTimer.OFF -> DayTimer.OFF
        HostTimer.TEN -> DayTimer.TEN
        HostTimer.TWENTY -> DayTimer.TWENTY
        HostTimer.THIRTY -> DayTimer.THIRTY
    }

private fun ChatSaid.toMessage() = ChatMessage(ChatId.valueOf(say.name), item, quality, price)

private fun ChatMessage.toSaid(): ChatSaid? =
    ChatSay.entries.firstOrNull { it.name == id.name }?.let { ChatSaid(it, item, quality, price) }

private val RefusedReason.failure: JoinFailure
    get() = when (this) {
        RefusedReason.Full -> JoinFailure.Full
        is RefusedReason.OtherVersion -> JoinFailure.OtherVersion(host.gameVersion)
        RefusedReason.WrongPassword -> JoinFailure.WrongPassword
        RefusedReason.NoPassword -> JoinFailure.NeedsPassword
        RefusedReason.Banned -> JoinFailure.Banned
    }

/** Where [this] player is in the shared day. */
internal val Player.today: PlayerToday
    get() = when {
        away != null -> PlayerToday.Away(helpers)
        bedtime != null -> PlayerToday.Asleep
        else -> PlayerToday.Up(clock)
    }

private fun Player.asServerPlayer(state: GameState) = ServerPlayer(
    id = id,
    name = name,
    role = role,
    look = look,
    pronoun = pronoun,
    isHost = deviceId != null && deviceId == state.hostDeviceId,
    today = today,
)

private fun Player.asPerson(host: Boolean) = WorldPerson(name, role, isHost = host, ai = isNeighbor)

private fun SlotInfo?.toMeta() = SaveMeta(
    villageName = this?.villageName ?: GameRepository.DEFAULT_VILLAGE,
    playTimeSeconds = this?.playTimeSeconds ?: 0,
    portraitLayers = this?.portraitLayers.orEmpty(),
    tutorialSeen = this?.tutorialSeen.orEmpty(),
    tutorialSkipped = this?.tutorialSkipped ?: false,
    guideRead = this?.guideRead.orEmpty(),
    fundBoardSeen = this?.fundBoardSeen ?: false,
    bookSeenDay = this?.bookSeenDay,
)

private fun SlotInfo?.tutorial() = TutorialProgress(
    seen = this?.tutorialSeen.orEmpty().toSet(),
    skipped = this?.tutorialSkipped ?: false,
    guideRead = this?.guideRead.orEmpty().toSet(),
    fundBoardSeen = this?.fundBoardSeen ?: false,
    bookSeenDay = this?.bookSeenDay,
)
