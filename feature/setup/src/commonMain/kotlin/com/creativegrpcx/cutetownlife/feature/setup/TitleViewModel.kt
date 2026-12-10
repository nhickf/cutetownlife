package com.creativegrpcx.cutetownlife.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.OpenResult
import com.creativegrpcx.cutetownlife.core.data.SaveSlot
import com.creativegrpcx.cutetownlife.core.data.SaveSlots
import com.creativegrpcx.cutetownlife.core.data.SavesRepository
import com.creativegrpcx.cutetownlife.core.ui.label
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where a setup screen sends the player next; the route calls its callback, then sends `Navigated`. */
sealed interface SetupDestination {
    data class World(val slot: Int) : SetupDestination

    data object Saves : SetupDestination

    /** The settings screen (CTL-815). */
    data object Settings : SetupDestination

    /** Character creation for a new game in [slot] (CTL-607). */
    data class Create(val slot: Int) : SetupDestination

    /** Play together: host or join (CTL-986). */
    data object PlayTogether : SetupDestination

    /** The character was made in a joined world (CTL-988): back to the Join screen, which goes on. */
    data object Joined : SetupDestination
}

/** The last save, under Continue: "name · village · date". */
data class ContinueGame(val slot: Int, val line: String)

/**
 * The title (D-201). [continueGame] is null on first launch (no save), so only New game, Play together and Settings
 * show; Saves shows once a slot is filled. Play together (CTL-986, D-1001) opens hosting and joining; Settings opens
 * the settings screen (CTL-815).
 */
data class TitleUiState(
    val loading: Boolean = true,
    val continueGame: ContinueGame? = null,
    val showSaves: Boolean = false,
    val busy: Boolean = false,
    val destination: SetupDestination? = null,
    val message: String? = null,
)

sealed interface TitleAction {
    data object Continue : TitleAction

    /** Character creation for the first empty slot; with every slot filled, the saves screen to choose one. */
    data object NewGame : TitleAction

    data object OpenSaves : TitleAction

    /** Play together: host or join (CTL-986). */
    data object PlayTogether : TitleAction

    data object OpenSettings : TitleAction

    data object Navigated : TitleAction

    data object DismissMessage : TitleAction
}

class TitleViewModel(private val game: GameRepository, private val saves: SavesRepository) : ViewModel() {
    private val local = MutableStateFlow(TitleUiState(loading = false))

    val state: StateFlow<TitleUiState> = combine(saves.saves, local) { slots, ui ->
        ui.copy(continueGame = slots.continueGame(), showSaves = slots.anyFilled)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TitleUiState())

    fun onAction(action: TitleAction) {
        when (action) {
            TitleAction.Continue -> launchBusy {
                val slot = saves.saves.first().last ?: return@launchBusy
                enter(slot, game.open(slot))
            }

            TitleAction.NewGame -> launchBusy {
                val slot = saves.saves.first().firstEmpty
                local.update { it.copy(destination = slot?.let(SetupDestination::Create) ?: SetupDestination.Saves) }
            }

            TitleAction.OpenSaves -> local.update { it.copy(destination = SetupDestination.Saves) }

            TitleAction.PlayTogether -> local.update { it.copy(destination = SetupDestination.PlayTogether) }

            TitleAction.OpenSettings -> local.update { it.copy(destination = SetupDestination.Settings) }

            TitleAction.Navigated -> local.update { it.copy(destination = null) }

            TitleAction.DismissMessage -> local.update { it.copy(message = null) }
        }
    }

    private fun enter(slot: Int, result: OpenResult) {
        local.update {
            when (result) {
                is OpenResult.Opened -> it.copy(destination = SetupDestination.World(slot))
                OpenResult.Empty -> it.copy(message = "Slot $slot is empty.")
                is OpenResult.Failed -> it.copy(message = "That save doesn't load: ${result.reason}")
            }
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

private fun SaveSlots.continueGame(): ContinueGame? {
    val slot = last ?: return null
    val card = (slot(slot) as? SaveSlot.Filled)?.card
    val line = card?.let { "${it.characterName} · ${it.villageName} · ${it.date.label}" } ?: "Slot $slot"
    return ContinueGame(slot, line)
}
