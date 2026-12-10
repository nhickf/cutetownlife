package com.creativegrpcx.cutetownlife.core.netplay

import com.creativegrpcx.cutetownlife.core.ai.Neighbors
import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.dayWaitsFor
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.sim.playerFor

/**
 * The host's day timer (D-1001): Off, or the minutes the others get once the first player sleeps. When it ends, every
 * player still up goes to bed at their own clock ([Action.TimeUp]).
 */
enum class DayTimer(val minutes: Int) {
    OFF(0),
    TEN(10),
    TWENTY(20),
    THIRTY(30),
    ;

    /** The timer's length in millis (0 for [OFF]). */
    val millis: Long get() = minutes * 60_000L

    companion object {
        /** The warning comes this long before the end ([ServerMessage.TimerWarning]): 2 minutes. */
        const val WARNING_MILLIS: Long = 2 * 60_000L
    }
}

/**
 * Where a host keeps its world (CTL-982): saved after each night. The apps back it with core:saves' SaveStore; tests
 * keep the states in a list.
 */
fun interface WorldStore {
    /** Saves [state]; false when the write failed (the host plays on and saves again after the next night). */
    fun save(state: GameState): Boolean
}

/**
 * How a host runs its world (CTL-982, D-1001): its [worldId] and [worldName] (the Welcome's), the game and protocol
 * [versions] and the [password] (null: none) a hello is checked against, the [dayTimer], and how long a dropped device
 * has to come back before its player is away ([reconnectMillis], 30 s).
 */
data class HostConfig(
    val worldId: String,
    val worldName: String,
    val versions: Versions,
    val password: String? = null,
    val dayTimer: DayTimer = DayTimer.OFF,
    val reconnectMillis: Long = RECONNECT_MILLIS,
) {
    /** What [joinCheck] needs. */
    val hostInfo: HostInfo get() = HostInfo(versions, password)

    companion object {
        /** A dropped device's grace before its player is away (D-1003): 30 seconds. */
        const val RECONNECT_MILLIS: Long = 30_000
    }
}

/** A message the host sends [to] one device. */
data class Outgoing(val to: String, val message: ServerMessage)

/**
 * The server's game logic without the network (CTL-982): one world's [GameState], the devices connected to it, the day
 * timer and chat. A transport (the Ktor server, a loopback for the host's own phone) turns frames into these calls and
 * sends back the [Outgoing] messages each returns, in order. Not thread-safe: the transport calls it from one place
 * at a time, so actions apply serially. Time is passed in ([now], millis); the session never reads a clock.
 *
 * Actions go through [com.creativegrpcx.cutetownlife.core.sim.reduce] for the sending device's player only. The AI
 * neighbours play their day each morning (core:ai's [Neighbors]) before humans act, as offline, and only while the
 * world has a human, so an empty server never runs its days on its own. After each night the world is saved to
 * [store].
 */
class HostSession(start: GameState, val config: HostConfig, private val store: WorldStore) {
    private val table = Table(start)
    private val neighbors = Neighbors(table, start.rngState)

    /** The devices with an open connection (a hello welcomed, no drop or bye since). */
    private val open = mutableSetOf<String>()

    /** Dropped devices with a player, by the time they dropped, until they come back or the grace ends. */
    private val dropped = mutableMapOf<String, Long>()
    private var chat = ChatLimiter()

    /** Where each player was last seen (CTL-989), by player id; never saved. */
    private val spots = mutableMapOf<String, PlayerSpot>()

    /** When the day timer ends (null: not running today) and whether today's warning went out. */
    private var timerEndsAt: Long? = null
    private var warned = false

    /** The world as it is now. */
    val state: GameState get() = table.state

    /** Where each player was last seen ([ClientMessage.Moved]), by player id. */
    val lastSpots: Map<String, PlayerSpot> get() = spots.toMap()

    /** The devices connected now. */
    val connected: Set<String> get() = open.toSet()

    /** When today's day timer ends, in the transport's millis; null while it isn't running. */
    val timerEnds: Long? get() = timerEndsAt

    /** The nights the session has saved (or tried to). */
    var nightsSaved: Int = 0
        private set

    init {
        morning()
    }

    /**
     * A device's first message: [ServerMessage.Welcome], or [ServerMessage.Refused] by [joinCheck] (the transport
     * closes the connection after a refusal). A device that dropped comes back as it was; one whose player went away
     * is back ([Action.SetAway] false) and gets its away nights in the Welcome.
     */
    fun onHello(hello: ClientMessage.Hello, now: Long): List<Outgoing> {
        val device = hello.deviceId
        joinCheck(hello, config.hostInfo, state)?.let { return listOf(Outgoing(device, ServerMessage.Refused(it))) }
        open += device
        dropped -= device
        val player = state.playerFor(device)
        val back = if (player?.away != null) apply(PlayerAction(player.id, Action.SetAway(device, false))) else null
        val welcome = ServerMessage.Welcome(
            worldId = config.worldId,
            worldName = config.worldName,
            you = player?.id,
            state = state,
            awayNights = back?.awayNights.orEmpty(),
            spots = spots.toMap(),
        )
        val others = if (back != null) changedFor(except = device) else emptyList()
        return listOf(Outgoing(device, welcome)) + others + timerAfter(now)
    }

    /**
     * Any message after the hello: [ClientMessage.Act], [ClientMessage.Chat], [ClientMessage.Moved] or
     * [ClientMessage.Bye].
     */
    fun onMessage(deviceId: String, message: ClientMessage, now: Long): List<Outgoing> = when (message) {
        is ClientMessage.Act -> onAct(deviceId, message, now)

        is ClientMessage.Chat -> onChat(deviceId, message, now)

        is ClientMessage.Moved -> onMoved(deviceId, message)

        ClientMessage.Bye -> onBye(deviceId, now)

        // A second hello on an open connection: welcome it again (a client that lost its state).
        is ClientMessage.Hello -> if (message.deviceId == deviceId) onHello(message, now) else emptyList()
    }

    /**
     * [act]'s action for [deviceId]'s player, answered [ServerMessage.Accepted] or [ServerMessage.Rejected] to the
     * device; an accepted one sends [ServerMessage.StateChanged] to every device. A device acts only for itself:
     * [Action.JoinWorld] and [Action.SetAway] name its own device, [Action.SetHost] and [Action.TimeUp] are the host's
     * ([Rejection.NotYours]); a device with no player yet may only join ([Rejection.NoSuchDevice]). Nothing from a
     * device without a hello.
     */
    fun onAct(deviceId: String, act: ClientMessage.Act, now: Long): List<Outgoing> {
        if (deviceId !in open) return emptyList()
        val action = act.action
        val player = state.playerFor(deviceId)
        val refusal = when (action) {
            is Action.SetHost, is Action.TimeUp -> Rejection.NotYours
            is Action.JoinWorld -> if (action.deviceId != deviceId) Rejection.NotYours else null
            is Action.SetAway -> if (action.deviceId != deviceId) Rejection.NotYours else null
            else -> null
        } ?: if (player == null && action !is Action.JoinWorld) Rejection.NoSuchDevice(deviceId) else null
        if (refusal != null) return listOf(Outgoing(deviceId, ServerMessage.Rejected(act.seq, refusal)))
        // World actions ignore the acting player, so a first visit's join needs none.
        val outcome = apply(PlayerAction(player?.id ?: "", action))
        val reply = Outgoing(deviceId, outcome.toReply(act.seq))
        if (!outcome.accepted) return listOf(reply)
        return listOf(reply) + changedFor() + timerAfter(now)
    }

    /**
     * A chat line from [deviceId]'s player, passed on to every device ([ServerMessage.Chat]) when [chatRefusal] and the
     * [ChatLimiter] let it; dropped otherwise, as from a device with no player. Never applied to the engine or saved.
     */
    fun onChat(deviceId: String, chat: ClientMessage.Chat, now: Long): List<Outgoing> {
        if (deviceId !in open) return emptyList()
        val player = state.playerFor(deviceId) ?: return emptyList()
        if (chatRefusal(chat.message) != null) return emptyList()
        if (this.chat.refusal(player.id, now) != null) return emptyList()
        this.chat = this.chat.sent(player.id, now)
        return open.map { Outgoing(it, ServerMessage.Chat(player.id, chat.message)) }
    }

    /**
     * [deviceId]'s player stands at a new spot (CTL-989): kept as their last spot and passed on to every other open
     * device ([ServerMessage.Moved]); the same spot again, or a device without a player, sends nothing.
     */
    fun onMoved(deviceId: String, moved: ClientMessage.Moved): List<Outgoing> {
        if (deviceId !in open) return emptyList()
        val player = state.playerFor(deviceId) ?: return emptyList()
        if (spots[player.id] == moved.spot) return emptyList()
        spots[player.id] = moved.spot
        val message = ServerMessage.Moved(player.id, moved.spot)
        return open.filter { it != deviceId }.map { Outgoing(it, message) }
    }

    /**
     * The connection of [deviceId] dropped without a bye: its player stays as they are for
     * [HostConfig.reconnectMillis]; a hello in that time finds them here, else [onTick] sets them away.
     */
    fun onDisconnect(deviceId: String, now: Long): List<Outgoing> {
        if (!open.remove(deviceId)) return emptyList()
        if (state.playerFor(deviceId) != null) dropped[deviceId] = now
        return emptyList()
    }

    /** [deviceId] left on purpose ([ClientMessage.Bye]): its player is away at once (no reconnect wait). */
    fun onBye(deviceId: String, now: Long): List<Outgoing> {
        if (!open.remove(deviceId)) return emptyList()
        val player = state.playerFor(deviceId) ?: return emptyList()
        chat = chat.forget(player.id)
        return goAway(deviceId, now)
    }

    /**
     * The transport's clock tick (call it every second or so): dropped devices past their grace go away
     * ([Action.SetAway]); the day timer warns [DayTimer.WARNING_MILLIS] before its end and, at the end, puts every
     * player still up to bed ([Action.TimeUp]), which runs the night.
     */
    fun onTick(now: Long): List<Outgoing> {
        val out = mutableListOf<Outgoing>()
        dropped.filterValues { now - it >= config.reconnectMillis }.keys.forEach { device ->
            dropped -= device
            state.playerFor(device)?.let { chat = chat.forget(it.id) }
            out += goAway(device, now)
        }
        val ends = timerEndsAt ?: return out
        if (now >= ends) {
            val before = state
            dayWaitsFor(state).forEach { id ->
                val device = state.players.first { it.id == id }.deviceId ?: return@forEach
                // The players still up at this moment; one bedtime may already have run the night.
                if (state.date == before.date) apply(PlayerAction(id, Action.TimeUp(device)))
            }
            if (state != before) out += changedFor()
            out += timerAfter(now)
        } else if (!warned && now >= ends - DayTimer.WARNING_MILLIS) {
            warned = true
            val warning = ServerMessage.TimerWarning(ends - now, dayWaitsFor(state))
            out += open.map { Outgoing(it, warning) }
        }
        return out
    }

    private fun goAway(deviceId: String, now: Long): List<Outgoing> {
        val player = state.playerFor(deviceId) ?: return emptyList()
        val outcome = apply(PlayerAction(player.id, Action.SetAway(deviceId, true)))
        return if (outcome.accepted) changedFor() + timerAfter(now) else emptyList()
    }

    /**
     * [action] through the table; a night it ran is saved and followed by the next morning (the neighbours' day, and
     * the day timer reset).
     */
    private fun apply(action: PlayerAction): Outcome {
        val day = state.date
        val outcome = table.apply(action)
        if (outcome.accepted && state.date != day) afterNight()
        // A join may bring the world its first human: the neighbours play the day they waited with.
        if (outcome.accepted && action.action is Action.JoinWorld) morning()
        return outcome.copy(state = state)
    }

    private fun afterNight() {
        timerEndsAt = null
        warned = false
        nightsSaved++
        store.save(state)
        morning()
    }

    /** The neighbours play their day if any is still up and the world has a human to play with. */
    private fun morning() {
        val players = state.players
        if (players.none { it.human } || players.none { it.isNeighbor && it.bedtime == null }) return
        val day = state.date
        neighbors.playDay()
        // Only humans hold the night (nightDue), so the neighbours' bedtimes never run one; guard it anyway.
        if (state.date != day) afterNight()
    }

    /** Starts the day timer when the first human is asleep today (D-1001); nothing to send. */
    private fun timerAfter(now: Long): List<Outgoing> {
        if (config.dayTimer == DayTimer.OFF || timerEndsAt != null) return emptyList()
        if (state.players.any { it.human && it.bedtime != null }) timerEndsAt = now + config.dayTimer.millis
        return emptyList()
    }

    private fun changedFor(except: String? = null): List<Outgoing> {
        val changed = ServerMessage.StateChanged(state)
        return open.filter { it != except }.map { Outgoing(it, changed) }
    }
}
