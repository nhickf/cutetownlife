package com.creativegrpcx.cutetownlife.feature.play

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.HostReach
import com.creativegrpcx.cutetownlife.core.data.HostResult
import com.creativegrpcx.cutetownlife.core.data.HostSetup
import com.creativegrpcx.cutetownlife.core.data.HostTimer
import com.creativegrpcx.cutetownlife.core.data.OpenResult
import com.creativegrpcx.cutetownlife.core.data.SaveSlot
import com.creativegrpcx.cutetownlife.core.data.SaveSlots
import com.creativegrpcx.cutetownlife.core.data.SavesRepository
import com.creativegrpcx.cutetownlife.core.data.ServerGames
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.ui.label
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A save the host can pick (D-1001): its slot, the village and "Juan · Farmer · Year 1 · Dry 3". */
data class WorldChoice(val slot: Int, val village: String, val line: String)

/**
 * The host setup (D-1001): the world (a save or New world), Players 2.. the platform's most, the day timer, who joins,
 * the password (optional, 1–16 characters) and World rules · Edit. [selected] is the picked slot (null: none yet).
 */
data class HostSetupUiState(
    val worlds: List<WorldChoice> = emptyList(),
    val selected: Int? = null,
    val canMakeWorld: Boolean = true,
    val playerChoices: List<Int> = (2..ServerGames.PHONE_MAX_PLAYERS).toList(),
    val maxPlayers: Int = ServerGames.PHONE_MAX_PLAYERS,
    val timer: HostTimer = HostTimer.OFF,
    val who: HostReach = HostReach.WIFI,
    val password: String = "",
    val busy: Boolean = false,
    val destination: PlayDestination? = null,
    val message: String? = null,
) {
    /** The password's problem, or null (empty is no password). */
    val passwordError: String?
        get() = if (password.length > MAX_PASSWORD) "At most $MAX_PASSWORD characters" else null

    /** Start hosting needs a world and a good password. */
    val canStart: Boolean
        get() = selected != null && passwordError == null && !busy

    val timerLine: String
        get() = if (timer == HostTimer.OFF) TIMER_OFF_LINE else TIMER_ON_LINE

    val whoLine: String
        get() = when (who) {
            HostReach.WIFI -> WIFI_LINE
            HostReach.ADDRESS -> ADDRESS_LINE
        }

    val passwordLine: String
        get() = if (password.isEmpty()) NO_PASSWORD_LINE else PASSWORD_LINE

    companion object {
        const val MAX_PASSWORD = 16
        const val NO_WORLDS_LINE = "No saves yet: make a new world."
        const val SLOTS_FULL_LINE = "Every slot is full. Delete a save to make a new world."
        const val TIMER_OFF_LINE = "The day waits for everyone."
        const val TIMER_ON_LINE = "Starts when the first player sleeps."
        const val WIFI_LINE = "Players on the same Wi-Fi find it."
        const val ADDRESS_LINE = "Anyone with the address. Forward port 4040 on your router first."
        const val NO_PASSWORD_LINE = "Optional. Anyone who finds it can join."
        const val PASSWORD_LINE = "Players type it to join. It isn't in the join code."
        const val RULES_LINE = "Events, incidents, cave danger and politics."
        const val PICK_A_WORLD = "Pick a world to edit its rules."

        fun timerLabel(timer: HostTimer): String = if (timer == HostTimer.OFF) "Off" else "${timer.minutes} min"

        fun whoLabel(who: HostReach): String = when (who) {
            HostReach.WIFI -> "Wi-Fi"
            HostReach.ADDRESS -> "Address"
        }
    }
}

sealed interface HostSetupAction {
    data class SelectWorld(val slot: Int) : HostSetupAction

    /** Character creation in the first empty slot, then back here with it picked. */
    data object NewWorld : HostSetupAction

    data class SetPlayers(val players: Int) : HostSetupAction

    data class SetTimer(val timer: HostTimer) : HostSetupAction

    data class SetWho(val who: HostReach) : HostSetupAction

    data class SetPassword(val password: String) : HostSetupAction

    /** Settings' World tab for the picked world: opens it as the running game first. */
    data object EditRules : HostSetupAction

    data object StartHosting : HostSetupAction

    /** Leaves; a world opened for its rules is closed (saved) first. */
    data object Back : HostSetupAction

    data object Navigated : HostSetupAction

    data object DismissMessage : HostSetupAction
}

/**
 * The host setup (D-1001). [initialSlot] is picked when it opens (a new world's, back from character creation), else
 * the last save. Start hosting sends the setup to [ServerGames.host] and goes to the hosting screen; a slot that won't
 * open is a toast.
 */
class HostSetupViewModel(
    initialSlot: Int?,
    private val game: GameRepository,
    saves: SavesRepository,
    private val servers: ServerGames,
    platform: HostPlatform = platformHost,
) : ViewModel() {
    private val local = MutableStateFlow(
        HostSetupUiState(
            selected = initialSlot,
            playerChoices = (2..platform.maxPlayers).toList(),
            maxPlayers = minOf(ServerGames.PHONE_MAX_PLAYERS, platform.maxPlayers),
        ),
    )
    private val slotsFlow = saves.saves
    private var picked = initialSlot != null

    val state: StateFlow<HostSetupUiState> = combine(slotsFlow, local) { slots, ui ->
        val worlds = slots.worlds()
        val selected = ui.selected?.takeIf { s -> worlds.any { it.slot == s } }
            ?: slots.last?.takeIf { s -> !picked && worlds.any { it.slot == s } }
            ?: worlds.firstOrNull()?.slot?.takeIf { !picked }
        ui.copy(worlds = worlds, selected = selected, canMakeWorld = slots.firstEmpty != null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    fun onAction(action: HostSetupAction) {
        when (action) {
            is HostSetupAction.SelectWorld -> {
                picked = true
                local.update { it.copy(selected = action.slot) }
            }

            HostSetupAction.NewWorld -> launchBusy {
                val slot = slotsFlow.first().firstEmpty
                local.update {
                    if (slot == null) {
                        it.copy(message = HostSetupUiState.SLOTS_FULL_LINE)
                    } else {
                        it.copy(destination = PlayDestination.CreateWorld(slot))
                    }
                }
            }

            is HostSetupAction.SetPlayers -> local.update {
                if (action.players in it.playerChoices) it.copy(maxPlayers = action.players) else it
            }

            is HostSetupAction.SetTimer -> local.update { it.copy(timer = action.timer) }

            is HostSetupAction.SetWho -> local.update { it.copy(who = action.who) }

            is HostSetupAction.SetPassword -> local.update {
                it.copy(password = action.password.filterNot(Char::isWhitespace))
            }

            HostSetupAction.EditRules -> launchBusy {
                val slot = state.value.selected
                if (slot == null) {
                    local.update { it.copy(message = HostSetupUiState.PICK_A_WORLD) }
                    return@launchBusy
                }
                val result = if (game.game.value?.slot == slot) OpenResult.Opened() else game.open(slot)
                local.update {
                    when (result) {
                        is OpenResult.Opened -> it.copy(destination = PlayDestination.WorldRules)
                        OpenResult.Empty -> it.copy(message = "Slot $slot is empty.")
                        is OpenResult.Failed -> it.copy(message = "That save doesn't load: ${result.reason}")
                    }
                }
            }

            HostSetupAction.StartHosting -> launchBusy {
                val ui = state.value
                val slot = ui.selected ?: return@launchBusy
                if (ui.passwordError != null) return@launchBusy
                val setup = HostSetup(
                    maxPlayers = ui.maxPlayers,
                    timer = ui.timer,
                    who = ui.who,
                    password = ui.password.ifEmpty { null },
                )
                val result = servers.host(slot, setup)
                local.update {
                    when (result) {
                        is HostResult.Hosting -> it.copy(destination = PlayDestination.Hosting(slot))
                        HostResult.Empty -> it.copy(message = "Slot $slot is empty.")
                        is HostResult.Failed -> it.copy(message = "Can't host: ${result.reason}")
                    }
                }
            }

            HostSetupAction.Back -> launchBusy {
                // A world opened for its rules (or just made) isn't played here: save and close it.
                if (game.game.value != null) game.close()
                local.update { it.copy(destination = PlayDestination.Back) }
            }

            HostSetupAction.Navigated -> local.update { it.copy(destination = null) }

            HostSetupAction.DismissMessage -> local.update { it.copy(message = null) }
        }
    }

    private fun launchBusy(block: suspend () -> Unit) {
        if (local.value.busy) return
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                local.update { it.copy(busy = false) }
            }
        }
    }
}

private fun SaveSlots.worlds(): List<WorldChoice> = slots.filterIsInstance<SaveSlot.Filled>().map { filled ->
    val card = filled.card
    if (card == null) {
        WorldChoice(filled.slot, "Slot ${filled.slot}", "Slot ${filled.slot}")
    } else {
        val role = card.role?.let { " · ${it.title()}" } ?: ""
        WorldChoice(filled.slot, card.villageName, "${card.characterName}$role · ${card.date.label}")
    }
}

private fun Role.title(): String = name.lowercase().replaceFirstChar { it.uppercase() }
