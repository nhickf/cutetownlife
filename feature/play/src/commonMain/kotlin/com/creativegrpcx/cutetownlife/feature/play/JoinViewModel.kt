package com.creativegrpcx.cutetownlife.feature.play

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.creativegrpcx.cutetownlife.core.data.JoinFailure
import com.creativegrpcx.cutetownlife.core.data.JoinState
import com.creativegrpcx.cutetownlife.core.data.JoinTarget
import com.creativegrpcx.cutetownlife.core.data.NearbyStatus
import com.creativegrpcx.cutetownlife.core.data.NearbyWorld
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.data.ServerGames
import com.creativegrpcx.cutetownlife.core.data.WelcomeKit
import com.creativegrpcx.cutetownlife.core.data.WorldPerson
import com.creativegrpcx.cutetownlife.core.model.RecentWorld
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.time.Clock
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A world under Recent (D-1002): "Mara (Vendor) · Dry 14" and when it was last played. */
data class RecentRowUi(val worldId: String, val name: String, val line: String, val playedLine: String)

/**
 * A game heard on the Wi-Fi: its [name], "Nhick's game", "2 of 4", the [tag] (Password, Full, Needs v0.2.0) and, for a
 * row that can't be joined ([enabled] false), [why].
 */
data class NearbyRowUi(
    val worldId: String,
    val name: String,
    val hostLine: String,
    val playersLine: String,
    val tag: String?,
    val enabled: Boolean,
    val why: String?,
    val selected: Boolean,
    val address: String = "",
    val port: Int = ServerGames.DEFAULT_PORT,
    val needsPassword: Boolean = false,
    val hostName: String = "",
)

/** The Address sheet: the host (a name or an IP) and the port as typed. */
data class AddressUi(val host: String = "", val port: String = ServerGames.DEFAULT_PORT.toString()) {
    /** The port as a number, or null when it isn't 1..65535. */
    val portNumber: Int? get() = port.toIntOrNull()?.takeIf { it in 1..MAX_PORT }

    val portError: String? get() = if (portNumber == null) JoinUiState.PORT_ERROR else null

    val canJoin: Boolean get() = host.isNotBlank() && portNumber != null
}

/** The password sheet: "Nhick set a password", the text and Remember for this game (on by default). */
data class PasswordUi(val title: String, val text: String = "", val remember: Boolean = true) {
    val canJoin: Boolean get() = text.isNotEmpty()
}

/** The joining card: [step] is the index into [JoinUiState.STEPS] now (0..3). */
data class JoiningUi(val step: Int) {
    val fraction: Float get() = (step + 1).toFloat() / JoinUiState.STEPS.size
}

/** An error sheet: its [title] and [message]; [retry] has Try again and Cancel, else a single OK. */
data class JoinErrorUi(val title: String, val message: String, val retry: Boolean)

/** A person under "Who lives here": the [name], the role line and the [tag] (Host, AI neighbour). */
data class PersonRowUi(val name: String, val roleLine: String, val tag: String?)

/** The first visit card (D-1002): "Welcome to Sampaguita", the date, the size and who lives there. */
data class FirstVisitUi(val title: String, val dateLine: String, val sizeLine: String, val people: List<PersonRowUi>)

/** One line of the welcome kit: [label] and [value]. */
data class KitLineUi(val label: String, val value: String)

/** The welcome kit card of a character made after the world's day 1. */
data class WelcomeKitUi(val title: String, val lines: List<KitLineUi>, val note: String)

/**
 * Join a game (D-1002): [recent] worlds, the games [nearby] (searching while the screen is open), and at most one of
 * the [address] / [password] / [error] sheets over the list. While joining, [joining] is the card; a first visit
 * ([firstVisit]) waits for the character; a late joiner sees the [kit] before the world.
 */
data class JoinUiState(
    val recent: List<RecentRowUi> = emptyList(),
    val nearby: List<NearbyRowUi> = emptyList(),
    val versionLine: String = "",
    val address: AddressUi? = null,
    val password: PasswordUi? = null,
    val error: JoinErrorUi? = null,
    val joining: JoiningUi? = null,
    val firstVisit: FirstVisitUi? = null,
    val kit: WelcomeKitUi? = null,
    val selectedId: String? = null,
    val destination: PlayDestination? = null,
) {
    /** Join needs a nearby game picked. */
    val canJoin: Boolean get() = nearby.any { it.selected && it.enabled }

    companion object {
        const val SEARCHING = "Searching"
        const val EMPTY_NEARBY = "Same Wi-Fi? Or use the code or the address."
        const val SCAN_CODE = "Scan code"
        const val COMING_SOON = "Coming soon"
        const val PORT_ERROR = "Port 1 to 65535"
        const val FORWARD_LINE = "Over the internet, the host forwards this port on their router first."
        const val NO_RECENT = "Worlds you join show up here."
        const val PILAR_LINE = "Grandma Pilar will show you around."
        const val WHO_LIVES_HERE = "Who lives here"
        const val UNKNOWN_HOST_PASSWORD = "The host set a password"

        /** The joining card's steps, in order. */
        val STEPS = listOf("Reaching the game", "Same version", "Loading the village", "Your character")

        fun hostLine(hostName: String): String = if (hostName.isBlank()) "A game" else "$hostName's game"

        fun versionTag(version: String): String = if (version.startsWith("v")) version else "v$version"

        fun passwordTitle(hostName: String?): String =
            if (hostName.isNullOrBlank()) UNKNOWN_HOST_PASSWORD else "$hostName set a password"

        /** "Today", "Yesterday", "3 days ago". */
        fun playedLine(lastPlayedMillis: Long, nowMillis: Long): String {
            val days = ((nowMillis - lastPlayedMillis).coerceAtLeast(0) / DAY_MILLIS).toInt()
            return when (days) {
                0 -> "Today"
                1 -> "Yesterday"
                else -> "$days days ago"
            }
        }

        /** The error sheet for [why]; [world] and [host] are the names when known. */
        fun errorFor(why: JoinFailure, world: String?, host: String?): JoinErrorUi {
            val worldName = world?.takeIf { it.isNotBlank() } ?: "the game"
            val hostGame = host?.takeIf { it.isNotBlank() }?.let { "$it's game" } ?: "The host's game"
            return when (why) {
                JoinFailure.CantReach -> JoinErrorUi(
                    "Can't reach the game",
                    "Check the address and that you're on the same network as the host.",
                    retry = true,
                )

                JoinFailure.Full -> JoinErrorUi(
                    if (world.isNullOrBlank()) "The game is full" else "$world is full",
                    "Try again when someone leaves.",
                    retry = false,
                )

                is JoinFailure.OtherVersion -> JoinErrorUi(
                    "Different version",
                    "$hostGame is ${versionTag(why.hostVersion)}. Update, or ask the host.",
                    retry = false,
                )

                JoinFailure.WrongPassword -> JoinErrorUi(
                    "That password isn't right",
                    "Check it with the host and try again.",
                    retry = true,
                )

                JoinFailure.NeedsPassword -> JoinErrorUi(UNKNOWN_HOST_PASSWORD, "Type the password to join.", true)

                JoinFailure.Banned -> JoinErrorUi(
                    "Can't join",
                    "The host has banned this device from $worldName.",
                    retry = false,
                )
            }
        }
    }
}

private const val MAX_PORT = 65_535
private const val DAY_MILLIS = 24L * 60 * 60 * 1000

sealed interface JoinAction {
    /** A row under On this Wi-Fi; one that can't be joined is ignored. */
    data class SelectNearby(val worldId: String) : JoinAction

    /** Join: the picked nearby game (its password sheet first when it has one). */
    data object JoinSelected : JoinAction

    /** A world under Recent. */
    data class JoinRecent(val worldId: String) : JoinAction

    data object OpenAddress : JoinAction

    data class SetAddressHost(val host: String) : JoinAction

    data class SetAddressPort(val port: String) : JoinAction

    data object JoinAddress : JoinAction

    data object CloseAddress : JoinAction

    data class SetPassword(val text: String) : JoinAction

    data class SetRemember(val remember: Boolean) : JoinAction

    data object SubmitPassword : JoinAction

    data object CancelPassword : JoinAction

    /** The joining card's Cancel, and Back from a first visit. */
    data object CancelJoin : JoinAction

    /** The error sheet's Try again: join again, or ask for the password again after a wrong one. */
    data object TryAgain : JoinAction

    data object DismissError : JoinAction

    /** The first visit's Make my character. */
    data object MakeCharacter : JoinAction

    /** The welcome kit's Start playing. */
    data object StartPlaying : JoinAction

    data object Back : JoinAction

    data object Navigated : JoinAction
}

/**
 * Join a game (CTL-988, D-1002). The list reads [ServerGames.recentWorlds] and, only while the screen is subscribed,
 * [ServerGames.gamesNearby] (discovery stops when it goes). A join runs in this ViewModel's scope, not the screen's, so
 * it keeps going while character creation is on top. [version] is this game's (the version line).
 */
class JoinViewModel(
    private val servers: ServerGames,
    version: String,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : ViewModel() {
    private val local = MutableStateFlow(JoinUiState(versionLine = PlayTogetherUiState.versionLine(version)))
    private var joinJob: Job? = null
    private var last: Attempt? = null
    private var pending: Attempt? = null
    private var failure: JoinFailure? = null

    val state: StateFlow<JoinUiState> = combine(
        servers.recentWorlds.onStart { emit(emptyList()) },
        servers.gamesNearby().onStart { emit(emptyList()) },
        local,
    ) { recent, nearby, ui ->
        recentCache = recent
        ui.copy(recent = recent.map { it.row(now()) }, nearby = nearby.map { it.row(ui.selectedId) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    fun onAction(action: JoinAction) {
        when (action) {
            is JoinAction.SelectNearby -> {
                val row = state.value.nearby.firstOrNull { it.worldId == action.worldId } ?: return
                if (!row.enabled) return
                local.update { it.copy(selectedId = row.worldId) }
            }

            JoinAction.JoinSelected -> {
                val row = state.value.nearby.firstOrNull { it.selected && it.enabled } ?: return
                val attempt = Attempt(
                    JoinTarget.Address(row.address, row.port, row.worldId),
                    worldName = row.name,
                    hostName = row.hostName,
                )
                if (row.needsPassword) openPassword(attempt) else startJoin(attempt)
            }

            is JoinAction.JoinRecent -> {
                val world = recentWorld(action.worldId) ?: return
                startJoin(
                    Attempt(
                        JoinTarget.Address(world.address, world.port, world.worldId),
                        worldName = world.worldName,
                        hostName = world.hostName,
                    ),
                )
            }

            JoinAction.OpenAddress -> local.update { it.copy(address = AddressUi()) }

            is JoinAction.SetAddressHost -> local.update {
                it.copy(address = it.address?.copy(host = action.host.filterNot(Char::isWhitespace)))
            }

            is JoinAction.SetAddressPort -> local.update {
                it.copy(address = it.address?.copy(port = action.port.filter(Char::isDigit).take(MAX_PORT_DIGITS)))
            }

            JoinAction.JoinAddress -> {
                val form = local.value.address ?: return
                val port = form.portNumber ?: return
                if (form.host.isBlank()) return
                startJoin(Attempt(JoinTarget.Address(form.host, port), worldName = null, hostName = null))
            }

            JoinAction.CloseAddress -> local.update { it.copy(address = null) }

            is JoinAction.SetPassword -> local.update {
                it.copy(password = it.password?.copy(text = action.text.filterNot(Char::isWhitespace)))
            }

            is JoinAction.SetRemember -> local.update {
                it.copy(password = it.password?.copy(remember = action.remember))
            }

            JoinAction.SubmitPassword -> {
                val sheet = local.value.password ?: return
                val attempt = pending ?: return
                if (!sheet.canJoin) return
                startJoin(attempt.copy(password = sheet.text, remember = sheet.remember))
            }

            JoinAction.CancelPassword -> local.update { it.copy(password = null) }

            JoinAction.CancelJoin -> cancelJoin()

            JoinAction.TryAgain -> {
                val attempt = last ?: return
                if (failure == JoinFailure.WrongPassword) {
                    local.update { it.copy(error = null) }
                    openPassword(attempt)
                } else {
                    startJoin(attempt)
                }
            }

            JoinAction.DismissError -> local.update { it.copy(error = null) }

            JoinAction.MakeCharacter -> local.update { it.copy(destination = PlayDestination.MakeCharacter) }

            JoinAction.StartPlaying -> local.update {
                it.copy(kit = null, destination = PlayDestination.World(RunningGame.SERVER_SLOT))
            }

            JoinAction.Back -> {
                if (local.value.joining != null || local.value.firstVisit != null) cancelJoin()
                local.update { it.copy(destination = PlayDestination.Back) }
            }

            JoinAction.Navigated -> local.update { it.copy(destination = null) }
        }
    }

    /** The recent worlds as the list last showed them (a row carries only the id). */
    private var recentCache: List<RecentWorld> = emptyList()

    private fun recentWorld(worldId: String): RecentWorld? = recentCache.firstOrNull { it.worldId == worldId }

    private fun openPassword(attempt: Attempt) {
        pending = attempt
        local.update { it.copy(password = PasswordUi(JoinUiState.passwordTitle(attempt.hostName))) }
    }

    private fun cancelJoin() {
        joinJob?.cancel()
        joinJob = null
        local.update { it.copy(joining = null, firstVisit = null, kit = null) }
    }

    private fun startJoin(attempt: Attempt) {
        joinJob?.cancel()
        last = attempt
        failure = null
        local.update {
            it.copy(
                joining = JoiningUi(0),
                error = null,
                password = null,
                address = null,
                firstVisit = null,
                kit = null,
            )
        }
        joinJob = viewModelScope.launch {
            servers.join(attempt.target, attempt.password, attempt.remember).collect { handle(it) }
        }
    }

    private fun handle(joinState: JoinState) {
        when (joinState) {
            JoinState.Reaching -> local.update { it.copy(joining = JoiningUi(0)) }

            JoinState.CheckingVersion -> local.update { it.copy(joining = JoiningUi(1)) }

            JoinState.Loading -> local.update { it.copy(joining = JoiningUi(2)) }

            is JoinState.FirstVisit -> {
                last = last?.copy(
                    worldName = joinState.worldName,
                    hostName = joinState.hostName.ifBlank { last?.hostName },
                )
                local.update { it.copy(joining = null, firstVisit = joinState.toUi()) }
            }

            is JoinState.InWorld -> {
                val world = last?.worldName ?: "the village"
                val kit = joinState.kit
                local.update {
                    if (kit == null) {
                        it.copy(
                            joining = null,
                            firstVisit = null,
                            destination = PlayDestination.World(RunningGame.SERVER_SLOT),
                        )
                    } else {
                        it.copy(joining = null, firstVisit = null, kit = kit.toUi(world))
                    }
                }
            }

            is JoinState.Failed -> failed(joinState.why)
        }
    }

    private fun failed(why: JoinFailure) {
        val attempt = last
        failure = why
        local.update { it.copy(joining = null) }
        if (why == JoinFailure.NeedsPassword && attempt != null) {
            openPassword(attempt)
        } else {
            val error = JoinUiState.errorFor(why, attempt?.worldName, attempt?.hostName)
            local.update { it.copy(error = error) }
        }
    }

    private fun NearbyWorld.row(selectedId: String?): NearbyRowUi {
        val tag = when (val s = status) {
            NearbyStatus.Open -> null
            NearbyStatus.Password -> "Password"
            NearbyStatus.Full -> "Full"
            is NearbyStatus.NeedsVersion -> "Needs ${JoinUiState.versionTag(s.hostVersion)}"
        }
        val why = when (val s = status) {
            NearbyStatus.Full -> "Full: $players of $maxPlayers playing"
            is NearbyStatus.NeedsVersion -> "Needs ${JoinUiState.versionTag(s.hostVersion)}: update the game"
            else -> null
        }
        return NearbyRowUi(
            worldId = worldId,
            name = worldName,
            hostLine = JoinUiState.hostLine(hostName),
            playersLine = "$players of $maxPlayers",
            tag = tag,
            enabled = joinable,
            why = why,
            selected = joinable && selectedId == worldId,
            address = address,
            port = port,
            needsPassword = status == NearbyStatus.Password,
            hostName = hostName,
        )
    }

    private fun RecentWorld.row(nowMillis: Long): RecentRowUi {
        val roleText = role?.let { name ->
            " (${name.lowercase().replaceFirstChar { it.uppercase() }})"
        } ?: ""
        return RecentRowUi(
            worldId = worldId,
            name = worldName,
            line = "$characterName$roleText · ${date.dayLabel}",
            playedLine = JoinUiState.playedLine(lastPlayedMillis, nowMillis),
        )
    }

    private fun JoinState.FirstVisit.toUi(): FirstVisitUi = FirstVisitUi(
        title = "Welcome to $worldName",
        dateLine = date.label,
        sizeLine = "$residents residents · $players of $maxPlayers players",
        people = people.map { it.row() },
    )

    private fun WorldPerson.row(): PersonRowUi = PersonRowUi(
        name = name,
        roleLine = role?.title() ?: "",
        tag = when {
            isHost -> "Host"
            ai -> "AI neighbour"
            else -> null
        },
    )

    private fun WelcomeKit.toUi(world: String): WelcomeKitUi {
        val lines = buildList {
            add(KitLineUi("Role", role.title()))
            add(KitLineUi("Join grant", pesos(grant)))
            add(KitLineUi("Cash", pesos(cash)))
            if (goods.isNotEmpty()) {
                add(KitLineUi("In your bag", goods.entries.joinToString(", ") { "${itemName(it.key)} × ${it.value}" }))
            }
            if (tools.isNotEmpty()) add(KitLineUi("Tools", tools.joinToString(", ") { it.title() }))
            if (plots > 0) add(KitLineUi("Plots", "$plots"))
            if (animals > 0) add(KitLineUi("Animals", "$animals"))
        }
        return WelcomeKitUi("Welcome to $world", lines, JoinUiState.PILAR_LINE)
    }

    /** What a join was asked for, kept to try again and to name the world in an error. */
    private data class Attempt(
        val target: JoinTarget,
        val worldName: String?,
        val hostName: String?,
        val password: String? = null,
        val remember: Boolean = true,
    )
}

private const val MAX_PORT_DIGITS = 5

private fun Role.title(): String = name.lowercase().replaceFirstChar { it.uppercase() }

private fun Tool.title(): String = name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
