package com.creativegrpcx.cutetownlife.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.OpenResult
import com.creativegrpcx.cutetownlife.core.data.SaveSlot
import com.creativegrpcx.cutetownlife.core.data.SavesRepository
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.playTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One slot card (D-201 `Save slot`). A filled card reads "name · role", "village · date", "cash · play time"; an
 * empty one offers New game.
 */
data class SlotUi(val slot: Int, val filled: Boolean, val lines: List<String>) {
    /** What TalkBack and VoiceOver read for the card. */
    val description: String get() = if (filled) "Slot $slot: ${lines.joinToString(", ")}" else "Slot $slot: empty"
}

/** The saves screen: the 3 slots, the selected one, and the delete confirm while it is open. */
data class SavesUiState(
    val slots: List<SlotUi> = emptyList(),
    val selected: Int? = null,
    val confirmDelete: Int? = null,
    val busy: Boolean = false,
    val destination: SetupDestination? = null,
    val message: String? = null,
) {
    /** Play and Delete act on a selected filled slot. */
    val canPlay: Boolean get() = slots.any { it.slot == selected && it.filled }
}

sealed interface SavesAction {
    data class Select(val slot: Int) : SavesAction

    data object Play : SavesAction

    /** Asks first: the confirm dialog opens. */
    data object Delete : SavesAction

    data object ConfirmDelete : SavesAction

    data object CancelDelete : SavesAction

    data class NewGame(val slot: Int) : SavesAction

    data object Navigated : SavesAction

    data object DismissMessage : SavesAction
}

class SavesViewModel(private val game: GameRepository, private val saves: SavesRepository) : ViewModel() {
    private val local = MutableStateFlow(SavesUiState())

    val state: StateFlow<SavesUiState> = combine(saves.saves, local) { slots, ui ->
        ui.copy(slots = slots.slots.map { it.toUi() })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SavesUiState())

    fun onAction(action: SavesAction) {
        when (action) {
            is SavesAction.Select -> local.update { it.copy(selected = action.slot) }

            SavesAction.Play -> {
                val slot = state.value.selected?.takeIf { state.value.canPlay } ?: return
                launchBusy { enter(slot, game.open(slot)) }
            }

            SavesAction.Delete -> {
                val slot = state.value.selected?.takeIf { state.value.canPlay } ?: return
                local.update { it.copy(confirmDelete = slot) }
            }

            SavesAction.ConfirmDelete -> {
                val slot = local.value.confirmDelete ?: return
                local.update { it.copy(confirmDelete = null, selected = null) }
                launchBusy {
                    if (!saves.delete(slot)) local.update { it.copy(message = "Slot $slot couldn't be deleted.") }
                }
            }

            SavesAction.CancelDelete -> local.update { it.copy(confirmDelete = null) }

            is SavesAction.NewGame -> local.update { it.copy(destination = SetupDestination.Create(action.slot)) }

            SavesAction.Navigated -> local.update { it.copy(destination = null) }

            SavesAction.DismissMessage -> local.update { it.copy(message = null) }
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

private fun SaveSlot.toUi(): SlotUi = when (this) {
    is SaveSlot.Empty -> SlotUi(slot, filled = false, lines = listOf("Empty slot"))

    is SaveSlot.Filled -> {
        val card = card
        if (card == null) {
            SlotUi(slot, filled = true, lines = listOf("Saved game", "Its card can't be read; it still loads."))
        } else {
            SlotUi(
                slot,
                filled = true,
                lines = listOf(
                    listOfNotNull(card.characterName, card.role?.label).joinToString(" · "),
                    "${card.villageName} · ${card.date.label}",
                    "${pesos(card.cash)} · ${playTime(card.playTimeSeconds)}",
                ),
            )
        }
    }
}

/** A role as the cards name it: "Farmer". */
internal val Role.label: String get() = name.lowercase().replaceFirstChar { it.uppercase() }
