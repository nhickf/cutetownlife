package com.creativegrpcx.cutetownlife.feature.play

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.creativegrpcx.cutetownlife.core.data.HostEvent
import com.creativegrpcx.cutetownlife.core.data.HostReach
import com.creativegrpcx.cutetownlife.core.data.HostedGame
import com.creativegrpcx.cutetownlife.core.data.HostedPlayer
import com.creativegrpcx.cutetownlife.core.data.PlayerToday
import com.creativegrpcx.cutetownlife.core.data.ServerGames
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How good a guest's connection is (D-1001): the ping dot's colour. */
enum class PingTone { Good, Fair, Poor, Offline }

/** The join card (D-1001): what a guest needs to find this world. */
data class JoinCardUi(
    val worldName: String,
    val joinLink: String,
    val addressLine: String,
    val reachLine: String,
    val passwordLine: String,
)

/** A player's row: [roleLine] "Vendor" (the host's "Host · Farmer"), the ping dot and [today]. */
data class PlayerRowUi(
    val deviceId: String,
    val name: String,
    val roleLine: String,
    val isHost: Boolean,
    val tone: PingTone,
    val pingLine: String,
    val today: String,
    val look: List<String>,
    val menuOpen: Boolean,
)

/** A free place: the AI neighbour holding it ([name], [line] "Farmer · AI") or "Open place". */
data class PlaceRowUi(val name: String, val line: String?)

/** A banned device: the player's name when the world knows it, else the device id. */
data class BannedRowUi(val deviceId: String, val name: String)

/** What the host is asked to confirm (D-201's dialog). */
sealed interface HostingConfirm {
    val title: String
    val message: String
    val confirmLabel: String

    data class Kick(val deviceId: String, val name: String) : HostingConfirm {
        override val title: String = "Kick $name?"
        override val message: String = "$name leaves now and can join again. Their house, stall and goods stay."
        override val confirmLabel: String = "Kick"
    }

    data class Ban(val deviceId: String, val name: String) : HostingConfirm {
        override val title: String = "Ban $name?"
        override val message: String = "$name can't join this world again. Unban them from this screen."
        override val confirmLabel: String = "Ban"
    }

    data object Stop : HostingConfirm {
        override val title: String = "Stop hosting?"
        override val message: String = "Everyone goes back to their title. The world saves first."
        override val confirmLabel: String = "Stop hosting"
    }
}

/**
 * The hosting screen (CTL-987, D-1001): the join card, the players with their ping and menu, the free places, the
 * banned list and the host's log. Everything shown is derived from [hosted]; the per-frame nothing.
 */
data class HostingUiState(
    val slot: Int,
    val hosted: HostedGame? = null,
    val busy: Boolean = false,
    val destination: PlayDestination? = null,
    val menuFor: String? = null,
    val confirm: HostingConfirm? = null,
    val message: String? = null,
) {
    private val humans: List<HostedPlayer>
        get() = hosted?.let { game -> game.players.filter { it.deviceId !in game.banned } }.orEmpty()

    val joinCard: JoinCardUi?
        get() = hosted?.let { game ->
            JoinCardUi(
                worldName = game.worldName,
                joinLink = game.joinLink,
                addressLine = "${game.address} · port ${game.port}",
                reachLine = if (game.who == HostReach.WIFI) "Wi-Fi" else "Address",
                passwordLine = if (game.password == null) "No password" else "Password on",
            )
        }

    /** "Players (3 of 4)": the humans of the world that aren't banned. */
    val playersLine: String?
        get() = hosted?.let { "Players (${humans.size} of ${it.maxPlayers})" }

    /** The host first, then the guests in the order the world lists them. */
    val rows: List<PlayerRowUi>
        get() = humans.sortedByDescending { it.isHost }.map { player ->
            val role = player.role?.title()
            PlayerRowUi(
                deviceId = player.deviceId,
                name = player.name,
                roleLine = if (player.isHost) listOfNotNull("Host", role).joinToString(" · ") else role.orEmpty(),
                isHost = player.isHost,
                tone = pingTone(player.pingMillis),
                pingLine = player.pingMillis?.let { "$it ms" } ?: "Offline",
                today = todayLine(player.today),
                look = player.look,
                menuOpen = menuFor == player.deviceId,
            )
        }

    /** One row per free place: the AI neighbours in their order, then "Open place". */
    val places: List<PlaceRowUi>
        get() = hosted?.let { game ->
            val free = (game.maxPlayers - humans.size).coerceAtLeast(0)
            List(free) { i ->
                game.neighbours.getOrNull(i)
                    ?.let { PlaceRowUi(it.name, "${it.role?.title() ?: "Neighbour"} · AI") }
                    ?: PlaceRowUi(OPEN_PLACE, null)
            }
        }.orEmpty()

    val banned: List<BannedRowUi>
        get() = hosted?.let { game ->
            game.banned.map { id -> BannedRowUi(id, game.players.firstOrNull { it.deviceId == id }?.name ?: id) }
        }.orEmpty()

    /** The host's log, newest first: "Dry 14 · Mara joined". */
    val logLines: List<String>
        get() = hosted?.let { game ->
            game.log.asReversed().map { line ->
                "${line.date.dayLabel} · ${eventText(line.event, game)}"
            }
        }.orEmpty()

    companion object {
        const val OPEN_PLACE = "Open place"
        const val PING_GOOD_BELOW = 80
        const val PING_FAIR_UP_TO = 200

        fun pingTone(pingMillis: Int?): PingTone = when {
            pingMillis == null -> PingTone.Offline
            pingMillis < PING_GOOD_BELOW -> PingTone.Good
            pingMillis <= PING_FAIR_UP_TO -> PingTone.Fair
            else -> PingTone.Poor
        }

        fun todayLine(today: PlayerToday): String = when (today) {
            PlayerToday.Asleep -> "Asleep"
            is PlayerToday.Up -> "Up · ${today.clock}"
            is PlayerToday.Away -> if (today.helpers?.none == false) "Away · helpers on" else "Away"
        }

        fun eventText(event: HostEvent, game: HostedGame): String = when (event) {
            HostEvent.Started -> "Hosting started"

            is HostEvent.Joined -> "${event.name} joined"

            is HostEvent.CameBack -> "${event.name} came back"

            is HostEvent.Left -> "${event.name} left"

            is HostEvent.Slept -> "${event.name} went to bed"

            is HostEvent.WentAway -> "${event.name} is away"

            is HostEvent.Saved -> "Night passed · world saved"

            is HostEvent.TimerStarted -> "Day timer: ${event.minutes} min"

            is HostEvent.Kicked -> "${event.name} was kicked"

            is HostEvent.Banned -> "${event.name} was banned"

            is HostEvent.Unbanned ->
                "${game.players.firstOrNull { it.deviceId == event.deviceId }?.name ?: event.deviceId} was unbanned"
        }
    }
}

private fun Role.title(): String = name.lowercase().replaceFirstChar { it.uppercase() }

sealed interface HostingAction {
    data object Play : HostingAction

    /** Stop hosting asks first. */
    data object AskStopHosting : HostingAction

    /** Opens (or closes, when open) a guest's "···" menu. */
    data class OpenMenu(val deviceId: String) : HostingAction

    data object CloseMenu : HostingAction

    data class AskKick(val deviceId: String) : HostingAction

    data class AskBan(val deviceId: String) : HostingAction

    /** Yes to the question asked. */
    data object Confirm : HostingAction

    /** Not now. */
    data object Dismiss : HostingAction

    data class Unban(val deviceId: String) : HostingAction

    data object Navigated : HostingAction

    data object MessageShown : HostingAction
}

class HostingViewModel(slot: Int, private val servers: ServerGames) : ViewModel() {
    private val local = MutableStateFlow(HostingUiState(slot))

    val state: StateFlow<HostingUiState> = combine(servers.hosted, local) { hosted, ui -> ui.copy(hosted = hosted) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    fun onAction(action: HostingAction) {
        when (action) {
            HostingAction.Play -> local.update { it.copy(destination = PlayDestination.World(it.slot)) }

            HostingAction.AskStopHosting -> local.update { it.copy(confirm = HostingConfirm.Stop, menuFor = null) }

            is HostingAction.OpenMenu ->
                local.update { it.copy(menuFor = if (it.menuFor == action.deviceId) null else action.deviceId) }

            HostingAction.CloseMenu -> local.update { it.copy(menuFor = null) }

            is HostingAction.AskKick -> ask(action.deviceId) { id, name -> HostingConfirm.Kick(id, name) }

            is HostingAction.AskBan -> ask(action.deviceId) { id, name -> HostingConfirm.Ban(id, name) }

            HostingAction.Dismiss -> local.update { it.copy(confirm = null) }

            HostingAction.Confirm -> confirm()

            is HostingAction.Unban -> unban(action.deviceId)

            HostingAction.Navigated -> local.update { it.copy(destination = null) }

            HostingAction.MessageShown -> local.update { it.copy(message = null) }
        }
    }

    private fun ask(deviceId: String, make: (String, String) -> HostingConfirm) {
        val guest = servers.hosted.value?.players?.firstOrNull { it.deviceId == deviceId && !it.isHost } ?: return
        local.update { it.copy(confirm = make(guest.deviceId, guest.name), menuFor = null) }
    }

    private fun confirm() {
        val asked = local.value.confirm ?: return
        if (local.value.busy) return
        local.update { it.copy(confirm = null, busy = true) }
        viewModelScope.launch {
            when (asked) {
                is HostingConfirm.Kick -> {
                    val sent = servers.kick(asked.deviceId)
                    local.update { it.copy(busy = false, message = if (sent) null else "Couldn't kick ${asked.name}.") }
                }

                is HostingConfirm.Ban -> {
                    val refusal = servers.ban(asked.deviceId)
                    local.update {
                        it.copy(busy = false, message = if (refusal == null) null else "Couldn't ban ${asked.name}.")
                    }
                }

                HostingConfirm.Stop -> {
                    servers.stopHosting()
                    local.update { it.copy(busy = false, destination = PlayDestination.Title) }
                }
            }
        }
    }

    private fun unban(deviceId: String) {
        val name = local.value.copy(hosted = servers.hosted.value).banned.firstOrNull { it.deviceId == deviceId }?.name
            ?: deviceId
        viewModelScope.launch {
            val refusal = servers.unban(deviceId)
            if (refusal != null) local.update { it.copy(message = "Couldn't unban $name.") }
        }
    }
}
