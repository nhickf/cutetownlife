package com.creativegrpcx.cutetownlife.core.netplay

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.CollectionSet
import com.creativegrpcx.cutetownlife.core.sim.DateResult
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GiftResult
import com.creativegrpcx.cutetownlife.core.sim.HeartEventResult
import com.creativegrpcx.cutetownlife.core.sim.JeepneyTripResult
import com.creativegrpcx.cutetownlife.core.sim.LicenseTestResult
import com.creativegrpcx.cutetownlife.core.sim.NewFind
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.PlayerNight
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.WeddingResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The protocol's version (CTL-981): any difference between a client and its host refuses the join ([joinCheck]). */
const val PROTOCOL_VERSION = 1

/** The port a host listens on unless it picks another (D-1001; DECISIONS 2026-12-11). */
const val DEFAULT_PORT = 4040

/** A game and protocol version pair: what a host runs, and what a client's [ClientMessage.Hello] says it runs. */
@Serializable
data class Versions(val gameVersion: String, val protocolVersion: Int = PROTOCOL_VERSION)

/** What a client sends to the host. */
@Serializable
sealed interface ClientMessage {
    /**
     * The first message on a connection (D-1001, D-1002): the client's versions, the device it plays from and the
     * world's [password] when it has one. The host answers [ServerMessage.Welcome] or [ServerMessage.Refused].
     */
    @Serializable
    @SerialName("hello")
    data class Hello(
        val gameVersion: String,
        val protocolVersion: Int,
        val deviceId: String,
        val password: String? = null,
    ) : ClientMessage {
        val versions: Versions get() = Versions(gameVersion, protocolVersion)
    }

    /**
     * Do [action] as this device's player; [seq] is the client's own count, echoed in [ServerMessage.Accepted] or
     * [ServerMessage.Rejected]. A first visit sends [Action.JoinWorld] for its own device.
     */
    @Serializable
    @SerialName("act")
    data class Act(val action: Action, val seq: Long) : ClientMessage

    /** A chat line (D-1004): an id from the fixed list, never text. The host checks it and passes it on. */
    @Serializable
    @SerialName("chat")
    data class Chat(val message: ChatMessage) : ClientMessage

    /**
     * This device's player now stands on tile [spot] (CTL-989, D-1003): sent when the player crosses a tile or changes
     * map. The host keeps the last one per player and passes it on; never applied to the engine or saved.
     */
    @Serializable
    @SerialName("moved")
    data class Moved(val spot: PlayerSpot) : ClientMessage

    /** The client leaves the game. */
    @Serializable
    @SerialName("bye")
    data object Bye : ClientMessage
}

/** A tile ([x], [y]) on the map [map] (a map id such as `village-v1`): where a player was last seen (CTL-989). */
@Serializable
data class PlayerSpot(val map: String, val x: Int, val y: Int)

/** What the host sends to a client. */
@Serializable
sealed interface ServerMessage {
    /**
     * The join went through: the world [worldId] named [worldName], [you] the device's player id (null on a first
     * visit: the client makes its character and sends [Action.JoinWorld], D-1002) and the whole [state]. A player who
     * was away is back from this hello on ([Action.SetAway] false, sent by the host).
     */
    @Serializable
    @SerialName("welcome")
    data class Welcome(
        val worldId: String,
        val worldName: String,
        val you: String?,
        val state: GameState,
        /** The nights the player was away (CTL-982: the host brings them back on the hello), for "While you were away". */
        val awayNights: List<PlayerNight> = emptyList(),
        /** Where the host last saw each player (CTL-989), by player id. */
        val spots: Map<String, PlayerSpot> = emptyMap(),
    ) : ServerMessage

    /** The join was refused; the connection closes after it. */
    @Serializable
    @SerialName("refused")
    data class Refused(val reason: RefusedReason) : ServerMessage

    /** The action [seq] went through; [outcome] is what it did besides the state, which comes in [StateChanged]. */
    @Serializable
    @SerialName("accepted")
    data class Accepted(val seq: Long, val outcome: ActResult = ActResult()) : ServerMessage

    /** The engine refused the action [seq]; nothing changed. */
    @Serializable
    @SerialName("rejected")
    data class Rejected(val seq: Long, val refusal: Rejection) : ServerMessage

    /** The world changed (anyone's action, a night): the whole state. A delta may replace it in a later version. */
    @Serializable
    @SerialName("state")
    data class StateChanged(val state: GameState) : ServerMessage

    /**
     * The day timer (CTL-982, D-1001) ends in [millisLeft]: sent once a day, [DayTimer.WARNING_MILLIS] before the end,
     * to every device. [waitingFor] are the players still up ([com.creativegrpcx.cutetownlife.core.sim.dayWaitsFor]).
     */
    @Serializable
    @SerialName("timerWarning")
    data class TimerWarning(val millisLeft: Long, val waitingFor: List<String>) : ServerMessage

    /** Player [playerId] now stands at [spot] (CTL-989): passed on to every other device. */
    @Serializable
    @SerialName("moved")
    data class Moved(val playerId: String, val spot: PlayerSpot) : ServerMessage

    /** A chat line [from] a player, passed on to every device (D-1004). */
    @Serializable
    @SerialName("chat")
    data class Chat(val from: String, val message: ChatMessage) : ServerMessage

    /** The host stops (or kicks this device); the connection closes after it. */
    @Serializable
    @SerialName("bye")
    data object Bye : ServerMessage
}

/** Why a join was refused (D-1002's errors). */
@Serializable
sealed interface RefusedReason {
    /** The world holds its most humans already. */
    @Serializable
    @SerialName("full")
    data object Full : RefusedReason

    /** The client runs another game or protocol version than the [host]'s. */
    @Serializable
    @SerialName("otherVersion")
    data class OtherVersion(val host: Versions) : RefusedReason

    /** The password sent isn't the world's. */
    @Serializable
    @SerialName("wrongPassword")
    data object WrongPassword : RefusedReason

    /** The host banned this device. */
    @Serializable
    @SerialName("banned")
    data object Banned : RefusedReason

    /** The world has a password and none was sent: the client asks for it. */
    @Serializable
    @SerialName("noPassword")
    data object NoPassword : RefusedReason
}

/**
 * What an accepted action did besides the state ([Outcome] without [Outcome.state], which [ServerMessage.StateChanged]
 * carries once for every device instead of twice for the actor).
 */
@Serializable
data class ActResult(
    val gift: GiftResult? = null,
    val heartEvent: HeartEventResult? = null,
    val date: DateResult? = null,
    val wedding: WeddingResult? = null,
    val found: List<NewFind> = emptyList(),
    val setsCompleted: List<CollectionSet> = emptyList(),
    val photoId: String? = null,
    val awayNights: List<PlayerNight> = emptyList(),
    val licenseTest: LicenseTestResult? = null,
    val jeepneyTrip: JeepneyTripResult? = null,
) {
    /** The engine's [Outcome] again, on [state] (the client's latest [ServerMessage.StateChanged]). */
    fun toOutcome(state: GameState, playerId: String? = null): Outcome = Outcome(
        state = state,
        playerId = playerId,
        gift = gift,
        heartEvent = heartEvent,
        date = date,
        wedding = wedding,
        found = found,
        setsCompleted = setsCompleted,
        photoId = photoId,
        awayNights = awayNights,
        licenseTest = licenseTest,
        jeepneyTrip = jeepneyTrip,
    )
}

/** [Outcome] as the wire carries it, for an accepted action. */
fun Outcome.toActResult(): ActResult = ActResult(
    gift = gift,
    heartEvent = heartEvent,
    date = date,
    wedding = wedding,
    found = found,
    setsCompleted = setsCompleted,
    photoId = photoId,
    awayNights = awayNights,
    licenseTest = licenseTest,
    jeepneyTrip = jeepneyTrip,
)

/**
 * The host's answer to an action [seq]: [ServerMessage.Accepted] or [ServerMessage.Rejected] by [Outcome.rejection].
 */
fun Outcome.toReply(seq: Long): ServerMessage =
    rejection?.let { ServerMessage.Rejected(seq, it) } ?: ServerMessage.Accepted(seq, toActResult())
