package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.model.RecentWorld
import com.creativegrpcx.cutetownlife.core.sim.DEFAULT_MAX_PLAYERS
import com.creativegrpcx.cutetownlife.core.sim.Helpers
import com.creativegrpcx.cutetownlife.core.sim.PHONE_HOST_MAX_PLAYERS
import com.creativegrpcx.cutetownlife.core.sim.PlayerNight
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tool
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Playing together (CTL-985, D-1001 to D-1003): hosting a save for other devices and joining someone's world. While in
 * a server world the game runs in [GameRepository.game] like a solo one (state from the host, actions sent to it), with
 * [RunningGame.server] set. Features see only these types, never core:netplay's.
 */
interface ServerGames {
    /** The world this device hosts, or null. */
    val hosted: StateFlow<HostedGame?>

    /**
     * Hosts the save in [slot] as [setup] says: the host's own device joins it as the save's player, and the running
     * game becomes the hosted world (the host plays through the same connection as a guest, a loopback until CTL-993).
     */
    suspend fun host(slot: Int, setup: HostSetup): HostResult

    /** Sends [deviceId] away from the hosted world (its player stays, away); false when it isn't connected. */
    suspend fun kick(deviceId: String): Boolean

    /** Bans [deviceId] from the hosted world and kicks it; the engine's refusal, or null when it went through. */
    suspend fun ban(deviceId: String): Rejection?

    /** Lifts [deviceId]'s ban; the engine's refusal, or null when it went through. */
    suspend fun unban(deviceId: String): Rejection?

    /** Saves the hosted world, tells every guest the host stopped and ends the game here. */
    suspend fun stopHosting()

    /**
     * Joins the world at [target] (D-1002's steps). [password] null uses the one remembered for the world this run.
     * A password that lets the device in is remembered for the world (this run) only when [remember] (CTL-988: the
     * password sheet's "Remember for this game"). A first visit stops at [JoinState.FirstVisit] until [makeCharacter]
     * joins; the flow ends at [JoinState.InWorld] (with the welcome kit of a character made after day 1) or
     * [JoinState.Failed]. Once in the world, it goes to the top of [recentWorlds].
     */
    fun join(target: JoinTarget, password: String? = null, remember: Boolean = true): Flow<JoinState>

    /**
     * The games heard on this Wi-Fi (CTL-988, D-1002, CTL-984's discovery): discovery listens only while this is
     * collected (the Join screen is open). A game drops out 5 s after its last announcement. Each with its
     * [NearbyStatus] for this device's version. Empty (never failing) where discovery isn't available.
     */
    fun gamesNearby(): Flow<List<NearbyWorld>>

    /** The worlds this device joined (CTL-988, D-1002's Recent), newest first, at most 5; kept in settings.json. */
    val recentWorlds: Flow<List<RecentWorld>>

    /** On a first visit: joins the world as a new character; the engine's refusal (a bad name, full), or null. */
    suspend fun makeCharacter(name: String, role: Role, look: List<String>, pronoun: Pronoun? = null): Rejection?

    companion object {
        /** The most players a phone hosts (D-1001). */
        const val PHONE_MAX_PLAYERS: Int = PHONE_HOST_MAX_PLAYERS

        /** The most players a PC hosts (D-1001). */
        const val PC_MAX_PLAYERS: Int = DEFAULT_MAX_PLAYERS

        /** The port a host listens on unless it picks another. */
        const val DEFAULT_PORT: Int = 4040
    }
}

/** The day timer a host picks (D-1001): off, or the minutes the others get once the first player sleeps. */
enum class HostTimer(val minutes: Int) {
    OFF(0),
    TEN(10),
    TWENTY(20),
    THIRTY(30),
}

/** Who can find a hosted world (D-1001): the same Wi-Fi, or anyone given the address. */
enum class HostReach { WIFI, ADDRESS }

/** How to host (D-1001): the most players, the day timer, who can find it, the password (null: none) and the port. */
data class HostSetup(
    val maxPlayers: Int,
    val timer: HostTimer = HostTimer.OFF,
    val who: HostReach = HostReach.WIFI,
    val password: String? = null,
    val port: Int = ServerGames.DEFAULT_PORT,
)

/** What [ServerGames.host] did. */
sealed interface HostResult {
    /** The world is hosted and the game running. */
    data class Hosting(val game: HostedGame) : HostResult

    /** Nothing is saved in the slot. */
    data object Empty : HostResult

    /** The save doesn't load (or another world is already hosted). */
    data class Failed(val reason: String) : HostResult
}

/**
 * A world this device hosts (D-1001): its id and name, the join link to share, the [address] and port it listens on,
 * how it is reached, its password (null: none) and timer, its [players] (every human of the world), the AI
 * [neighbours] holding roles (D-1001: free places show them), the banned devices, the most players and the host's
 * [log] (CTL-987: the last [LOG_LINES] joins, leaves, saves, who slept and the timer, oldest first).
 */
data class HostedGame(
    val worldId: String,
    val worldName: String,
    val joinLink: String,
    val port: Int,
    val who: HostReach,
    val password: String?,
    val timer: HostTimer,
    val maxPlayers: Int,
    val players: List<HostedPlayer>,
    val banned: List<String>,
    val address: String = "127.0.0.1",
    val neighbours: List<HostedNeighbour> = emptyList(),
    val log: List<HostLogLine> = emptyList(),
) {
    companion object {
        /** The most log lines kept (CTL-987). */
        const val LOG_LINES: Int = 50
    }
}

/**
 * A player of a hosted world: the device it plays from, whether it is connected now and its ping (null while not; 0 on
 * the loopback), its [today] and its [look] (the creator's layer ids, for its picture; CTL-987).
 */
data class HostedPlayer(
    val deviceId: String,
    val playerId: String,
    val name: String,
    val role: Role?,
    val isHost: Boolean,
    val connected: Boolean,
    val pingMillis: Int?,
    val today: PlayerToday,
    val look: List<String> = emptyList(),
)

/** An AI neighbour of a hosted world (CTL-987): it holds its [role] while no player does. */
data class HostedNeighbour(val playerId: String, val name: String, val role: Role?)

/** A line of the host's log (CTL-987): when it happened (WallClock millis), the world's date then, and what. */
data class HostLogLine(val atMillis: Long, val date: GameDate, val event: HostEvent)

/** What the host's log records (CTL-987, D-1001's PC host window). */
sealed interface HostEvent {
    /** The world went up. */
    data object Started : HostEvent

    /** [name] joined the world for the first time. */
    data class Joined(val name: String) : HostEvent

    /** [name] connected again. */
    data class CameBack(val name: String) : HostEvent

    /** [name]'s connection closed. */
    data class Left(val name: String) : HostEvent

    /** [name] went to bed. */
    data class Slept(val name: String) : HostEvent

    /** [name] is away (their helpers, if any, keep working). */
    data class WentAway(val name: String) : HostEvent

    /** The night passed and the world was saved; it is now [date]. */
    data class Saved(val date: GameDate) : HostEvent

    /** The day timer started: [minutes] for the others. */
    data class TimerStarted(val minutes: Int) : HostEvent

    /** The host sent [name] away. */
    data class Kicked(val name: String) : HostEvent

    /** The host banned [name]. */
    data class Banned(val name: String) : HostEvent

    /** The host lifted the ban on [deviceId]. */
    data class Unbanned(val deviceId: String) : HostEvent
}

/** Where a player is in the shared day (D-1003). */
sealed interface PlayerToday {
    /** In bed for the night. */
    data object Asleep : PlayerToday

    /** Up, at their own [clock]. */
    data class Up(val clock: Clock) : PlayerToday

    /** Away from the game, with the [helpers] they hired (null: none). */
    data class Away(val helpers: Helpers?) : PlayerToday
}

/** Where to join (D-1002): a shared join link, or an address and port typed in. */
sealed interface JoinTarget {
    /** A `ctl://join?...` link. */
    data class Link(val link: String) : JoinTarget

    /**
     * An address (a name or an IP) and port; [worldId] when known (a game nearby, a recent world: CTL-988), so a
     * remembered password is used.
     */
    data class Address(val address: String, val port: Int = ServerGames.DEFAULT_PORT, val worldId: String? = null) :
        JoinTarget
}

/** The steps of joining (D-1002), in order. */
sealed interface JoinState {
    /** Opening the connection. */
    data object Reaching : JoinState

    /** Saying hello: the versions and the password are checked. */
    data object CheckingVersion : JoinState

    /** Welcomed: the world is loading. */
    data object Loading : JoinState

    /**
     * Welcomed, and this device has no player there yet: make one ([ServerGames.makeCharacter]). The world's name, date,
     * its human [players] of [maxPlayers] and its [residents]; CTL-988: the [hostName] and [people], who lives here
     * (the host, the other players, then the AI neighbours).
     */
    data class FirstVisit(
        val worldName: String,
        val date: GameDate,
        val players: Int,
        val maxPlayers: Int,
        val residents: Int,
        val hostName: String = "",
        val people: List<WorldPerson> = emptyList(),
    ) : JoinState

    /**
     * Playing: the game runs in [GameRepository.game]. [kit]: the welcome kit of a character made on this join after
     * the world's day 1 (CTL-988); null otherwise.
     */
    data class InWorld(val kit: WelcomeKit? = null) : JoinState

    /** The join didn't go through. */
    data class Failed(val why: JoinFailure) : JoinState
}

/** Someone who lives in a world (CTL-988, D-1002's first visit): a player (the host marked) or an AI neighbour. */
data class WorldPerson(val name: String, val role: Role?, val isHost: Boolean, val ai: Boolean)

/**
 * What a character made after the world's day 1 starts with (CTL-988, D-1002's welcome kit), from the join's outcome:
 * the world's [day] it joined, its [role], its [cash] now (the [grant] included: the join grant, MoneyFlow.JOIN_GRANT),
 * the starter [goods] (catalog item id to units in the bag), its [tools], plots leased and animals.
 */
data class WelcomeKit(
    val day: Int,
    val role: Role,
    val cash: Long,
    val grant: Long,
    val goods: Map<String, Int>,
    val tools: List<Tool>,
    val plots: Int,
    val animals: Int,
)

/** A game heard on this Wi-Fi (CTL-988): what its host announces, where to reach it, and whether this device can join. */
data class NearbyWorld(
    val worldId: String,
    val worldName: String,
    val hostName: String,
    val address: String,
    val port: Int,
    val players: Int,
    val maxPlayers: Int,
    val status: NearbyStatus,
) {
    /** Full and another version can't be joined (D-1002: greyed out with the reason). */
    val joinable: Boolean get() = status == NearbyStatus.Open || status == NearbyStatus.Password
}

/** A nearby game's tag (CTL-984's NearbyTag, as features see it). */
sealed interface NearbyStatus {
    data object Open : NearbyStatus

    data object Password : NearbyStatus

    data object Full : NearbyStatus

    /** The host runs [hostVersion]. */
    data class NeedsVersion(val hostVersion: String) : NearbyStatus
}

/** Why a join failed (D-1002's errors). */
sealed interface JoinFailure {
    /** No host answered at that address. */
    data object CantReach : JoinFailure

    /** The world holds its most players. */
    data object Full : JoinFailure

    /** The host runs another version, [hostVersion]. */
    data class OtherVersion(val hostVersion: String) : JoinFailure

    /** The password isn't the world's. */
    data object WrongPassword : JoinFailure

    /** The world has a password and none was given: ask for it. */
    data object NeedsPassword : JoinFailure

    /** The host banned this device. */
    data object Banned : JoinFailure
}

/**
 * The server side of a running game (CTL-985): the world's id and name, the host's player name, whether this device
 * hosts, the human [players], the players the day waits for ([dayWaitsFor], D-1003), when the day timer ends in
 * [WallClock] millis (known from its warning; null otherwise), the [connection] and where the host last saw each player
 * ([spots], by player id; CTL-989). [awayNights] (CTL-990): the nights this player was away, handed back by the host on
 * the hello that brought them back (D-1003's "While you were away"), kept until [GameRepository.awayNightsSeen].
 * [chat] (CTL-991): today's chat lines, oldest first (at most [MAX_CHAT_LINES]; cleared when the day turns), with the
 * other players' joins and leaves.
 */
data class ServerInfo(
    val worldId: String,
    val worldName: String,
    val hostName: String,
    val youAreHost: Boolean,
    val players: List<ServerPlayer>,
    val dayWaitsFor: List<String>,
    val timerEndsAt: Long?,
    val connection: Connection,
    val spots: Map<String, PlayerAt> = emptyMap(),
    val awayNights: List<PlayerNight> = emptyList(),
    val chat: List<ChatLine> = emptyList(),
)

/** A tile ([x], [y]) on the map [map] (a map id such as `village-v1`): where a player was last seen (CTL-989). */
data class PlayerAt(val map: String, val x: Int, val y: Int)

/** A human player of a server world as everyone sees them. */
data class ServerPlayer(
    val id: String,
    val name: String,
    val role: Role?,
    val look: List<String>,
    val pronoun: Pronoun?,
    val isHost: Boolean,
    val today: PlayerToday,
)

/** The connection to the host (D-1002). */
sealed interface Connection {
    /** Playing. */
    data object Connected : Connection

    /** Dropped; trying again ([attempt] of 5, 30 s in all). Actions wait ([GameRepository.act] returns null). */
    data class Lost(val attempt: Int) : Connection

    /** Every try failed: back to the title. */
    data object GaveUp : Connection

    /** The host stopped the game (or sent this device away). */
    data class HostStopped(val hostName: String) : Connection
}

/** Real time for the client and the host (CTL-985): never the engine's. Tests pass a fake that runs instantly. */
interface WallClock {
    /** Millis since some fixed start. */
    fun nowMillis(): Long

    /** Waits [millis]. */
    suspend fun sleep(millis: Long)
}
