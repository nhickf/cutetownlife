package com.creativegrpcx.cutetownlife.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.SaveSlot
import com.creativegrpcx.cutetownlife.core.data.SaveSlots
import com.creativegrpcx.cutetownlife.core.data.SavesRepository
import com.creativegrpcx.cutetownlife.core.data.SettingsRepository
import com.creativegrpcx.cutetownlife.core.data.SlotCard
import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.model.UiScale
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GrowthPace
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.MiningDanger
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.playTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The settings screen's tabs; World only in a running game (CTL-817). Nothing hidden is listed. */
enum class SettingsTab(val title: String) {
    Display("Display"),
    Saves("Saves"),
    World("World"),
}

/**
 * Settings · World (CTL-817): this world's cave danger ([danger], the engine's `tunables.mining.danger`, the value the
 * cave sheet reads). [locked] while a player is down in the cave: the engine refuses a change then.
 */
data class WorldSettingsUi(
    val danger: MiningDanger,
    val locked: Boolean,
    /** CTL-960: the world's Politics and Incidents (tunables.drama); never locked. */
    val politics: Politics = Politics.DRAMA,
    val incidents: IncidentLevel = IncidentLevel.NORMAL,
    /** CTL-996: how fast the village grows (GameState.growthPace); never locked. */
    val growthPace: GrowthPace = GrowthPace.NORMAL,
    /** CTL-1027: growing pains at City level (tunables.government.town.pains.enabled); never locked. */
    val growingPains: Boolean = true,
) {
    val choices: List<DangerChoice> get() = DANGER_CHOICES

    companion object {
        /** Real, Mild, Off, each with its line (D-1704's Settings edits, 2). */
        val DANGER_CHOICES: List<DangerChoice> = listOf(
            DangerChoice(
                MiningDanger.REAL,
                "Real",
                "A cave-in can hurt you: you're carried out and lose part of the trip's finds",
            ),
            DangerChoice(MiningDanger.MILD, "Mild", "Cave-ins only scare you"),
            DangerChoice(MiningDanger.OFF, "Off", "No cave-ins"),
        )
    }
}

/** One cave danger option: its chip [label] and the [line] under it. */
data class DangerChoice(val danger: MiningDanger, val label: String, val line: String)

/** What the World tab says under the cave danger. */
const val WORLD_ONLY_LINE = "This world only. Saved with the world."

/** What the World tab says while the danger is locked. */
const val DANGER_LOCKED_LINE = "Leave the cave to change it."

/**
 * The settings screen (D-207). [world] is the World tab's (and the desktop's World section's) content, only when the
 * pause menu opened Settings over a running game (CTL-817). [desktop] and [scaleOptions] come from the window ([SettingsAction.Window]);
 * [shownScale] is the stored UI scale when it fits this window, else
 * Auto (the stored value is not changed).
 */
data class SettingsUiState(
    val settings: DeviceSettings = DeviceSettings(),
    val desktop: Boolean = false,
    val scaleOptions: List<UiScale> = UiScale.entries,
    val tabs: List<SettingsTab> = listOf(SettingsTab.Display, SettingsTab.Saves),
    val tab: SettingsTab = SettingsTab.Display,
    val message: String? = null,
    val saves: SavesUi = SavesUi(),
    val world: WorldSettingsUi? = null,
) {
    val shownScale: UiScale get() = settings.uiScale.takeIf { it in scaleOptions } ?: UiScale.AUTO
}

sealed interface SettingsAction {
    data class SetLargeText(val on: Boolean) : SettingsAction

    data class SetLeftHanded(val on: Boolean) : SettingsAction

    data class SetHighContrast(val on: Boolean) : SettingsAction

    data class SetUiScale(val scale: UiScale) : SettingsAction

    data class SetFullscreen(val on: Boolean) : SettingsAction

    /** The route's window: desktop or phone, and its height in dp (which UI scales fit). */
    data class Window(val desktop: Boolean, val heightDp: Int) : SettingsAction

    data class SelectTab(val tab: SettingsTab) : SettingsAction

    data object DismissMessage : SettingsAction

    /** Saves: Export opens the slot picker (filled slots). */
    data object StartExport : SettingsAction

    /** Saves: Import opens the platform's open dialog; a save in it opens the slot picker. */
    data object StartImport : SettingsAction

    /** A slot in the picker: export it, or import into it (a filled one asks first). */
    data class PickSlot(val slot: Int) : SettingsAction

    data object ClosePicker : SettingsAction

    data object ConfirmReplace : SettingsAction

    data object CancelReplace : SettingsAction

    /** The platform dialog the state's [SavesUi.request] asked for ended with [result]. */
    data class FileDone(val result: FileResult) : SettingsAction

    data object DismissNotice : SettingsAction

    /** World: this world's cave danger (CTL-817), through the engine's `SetCaveDanger`. */
    data class SetCaveDanger(val danger: MiningDanger) : SettingsAction

    /** World: this world's Politics (CTL-960), through the engine's `SetWorldDrama`. */
    data class SetPolitics(val politics: Politics) : SettingsAction

    /** World: this world's growth pace (CTL-996), through the engine's `SetGrowthPace`. */
    data class SetGrowthPace(val pace: GrowthPace) : SettingsAction

    /** World: growing pains On / Off (CTL-1027), through the engine's `SetGrowingPains`. */
    data class SetGrowingPains(val on: Boolean) : SettingsAction

    /** World: this world's Incidents level (CTL-960), through the engine's `SetWorldDrama`. */
    data class SetIncidents(val incidents: IncidentLevel) : SettingsAction
}

/**
 * Settings · Saves (CTL-816): the slots as cards; [picker] is open while a slot is being chosen, for an export or for
 * [importing] (the picked file's card lines); [confirmReplace] asks before an import replaces a filled slot. [request]
 * is the platform dialog the route opens; [notice] a toast that went well.
 */
data class SavesUi(
    val slots: List<SaveSlotUi> = emptyList(),
    val picker: SlotPicker? = null,
    val importing: List<String> = emptyList(),
    val confirmReplace: SaveSlotUi? = null,
    val request: FileRequest? = null,
    val busy: Boolean = false,
    val notice: String? = null,
) {
    val canExport: Boolean get() = slots.any { it.filled }
}

enum class SlotPicker { Export, Import }

/**
 * A slot card in the picker (D-201 style): [lines] as the saves screen writes them. [enabled] is whether the open
 * picker may choose it (export: filled; import: any but the game being played), [note] why not or what happens.
 */
data class SaveSlotUi(
    val slot: Int,
    val filled: Boolean,
    val lines: List<String>,
    val title: String? = null,
    val enabled: Boolean = true,
    val note: String? = null,
) {
    val description: String
        get() = listOfNotNull(
            if (filled) "Slot $slot: ${lines.joinToString(", ")}" else "Slot $slot: empty",
            note,
        ).joinToString(". ")
}

/** Holds the screen's own state: the settings' rows ([SettingsUiState]) and the Saves tab's steps. */
private data class SavesSteps(
    val picker: SlotPicker? = null,
    val file: ByteArray? = null,
    val fileCard: SlotCard? = null,
    val confirmReplace: Int? = null,
    val request: FileRequest? = null,
    val busy: Boolean = false,
    val notice: String? = null,
)

/** [fromGame]: the pause menu opened Settings ([SettingsKey.fromGame]), so a running game gets the World tab. */
class SettingsViewModel(
    private val settings: SettingsRepository,
    private val saves: SavesRepository,
    private val game: GameRepository,
    private val fromGame: Boolean = false,
) : ViewModel() {
    private val local = MutableStateFlow(SettingsUiState())
    private val steps = MutableStateFlow(SavesSteps())

    val state: StateFlow<SettingsUiState> = combine(
        settings.settings,
        local,
        saves.saves,
        game.game,
        steps,
    ) { stored, ui, slots, running, step ->
        val world = running?.takeIf { fromGame }?.state?.let { s ->
            WorldSettingsUi(
                s.tunables.mining.danger,
                locked = s.players.any { it.mining.floor != null },
                politics = s.tunables.drama.politics,
                incidents = s.tunables.drama.incidents,
                growthPace = s.growthPace,
                growingPains = s.tunables.government.town.pains.enabled,
            )
        }
        val tabs = if (world != null) SettingsTab.entries else ui.tabs.filter { it != SettingsTab.World }
        ui.copy(
            settings = stored,
            saves = savesUi(slots, running?.slot, step),
            world = world,
            tabs = tabs,
            tab = ui.tab.takeIf { it in tabs } ?: SettingsTab.Display,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SettingsUiState(settings = settings.settings.value),
    )

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetLargeText -> change { it.copy(largeText = action.on) }

            is SettingsAction.SetLeftHanded -> change { it.copy(leftHanded = action.on) }

            is SettingsAction.SetHighContrast -> change { it.copy(highContrast = action.on) }

            is SettingsAction.SetUiScale -> change { it.copy(uiScale = action.scale) }

            is SettingsAction.SetFullscreen -> change { it.copy(fullscreen = action.on) }

            is SettingsAction.Window -> local.update {
                it.copy(desktop = action.desktop, scaleOptions = UiScale.fitting(action.heightDp))
            }

            is SettingsAction.SelectTab -> local.update { it.copy(tab = action.tab) }

            SettingsAction.DismissMessage -> local.update { it.copy(message = null) }

            SettingsAction.StartExport -> steps.update { SavesSteps(picker = SlotPicker.Export) }

            SettingsAction.StartImport -> steps.update { SavesSteps(request = FileRequest.Open) }

            is SettingsAction.PickSlot -> pickSlot(action.slot)

            SettingsAction.ClosePicker -> steps.update { SavesSteps() }

            SettingsAction.ConfirmReplace -> steps.value.confirmReplace?.let(::importInto)

            SettingsAction.CancelReplace -> steps.update { it.copy(confirmReplace = null) }

            is SettingsAction.FileDone -> fileDone(action.result)

            SettingsAction.DismissNotice -> steps.update { it.copy(notice = null) }

            is SettingsAction.SetCaveDanger -> setCaveDanger(action.danger)

            is SettingsAction.SetPolitics -> setDrama(Action.SetWorldDrama(politics = action.politics))

            is SettingsAction.SetIncidents -> setDrama(Action.SetWorldDrama(incidents = action.incidents))

            is SettingsAction.SetGrowthPace -> setDrama(Action.SetGrowthPace(action.pace))

            is SettingsAction.SetGrowingPains -> setDrama(Action.SetGrowingPains(action.on))
        }
    }

    private fun setDrama(action: Action) {
        if (!fromGame) return
        viewModelScope.launch {
            val outcome = game.act(action)
            when {
                outcome == null -> fail("No world is running.")
                outcome.rejection != null -> fail("Couldn't change the world settings.")
            }
        }
    }

    private fun pickSlot(slot: Int) {
        val step = steps.value
        if (step.busy || step.picker == null) return
        viewModelScope.launch {
            val filled = saves.saves.first().slot(slot) is SaveSlot.Filled
            when (step.picker) {
                // Only a filled slot has a save to export (the picker draws the rest disabled).
                SlotPicker.Export -> if (filled) export(slot)

                // Never over the game being played; a filled slot asks first.
                SlotPicker.Import -> when {
                    slot == game.game.value?.slot -> Unit
                    filled -> steps.update { it.copy(confirmReplace = slot) }
                    else -> importInto(slot)
                }
            }
        }
    }

    private fun export(slot: Int) {
        steps.update { it.copy(busy = true) }
        viewModelScope.launch {
            val village = (saves.saves.first().slot(slot) as? SaveSlot.Filled)?.card?.villageName
            val bytes = saves.exportFile(slot)
            if (bytes == null) {
                steps.update { SavesSteps() }
                fail("Couldn't read that save.")
            } else {
                steps.update { SavesSteps(request = FileRequest.Save(saveFileName(village, slot), bytes), busy = true) }
            }
        }
    }

    private fun importInto(slot: Int) {
        val file = steps.value.file ?: return
        steps.update { it.copy(busy = true, confirmReplace = null) }
        viewModelScope.launch {
            if (saves.importFile(file, slot)) {
                steps.update { SavesSteps(notice = "Imported into slot $slot.") }
            } else {
                steps.update { it.copy(busy = false) }
                fail("Couldn't import the save. Nothing changed.")
            }
        }
    }

    private fun fileDone(result: FileResult) {
        val request = steps.value.request ?: return
        when (result) {
            FileResult.Exported -> steps.update { SavesSteps(notice = "Save exported.") }

            FileResult.Cancelled -> steps.update { SavesSteps() }

            is FileResult.Failed -> {
                steps.update { SavesSteps() }
                fail(if (request is FileRequest.Save) "Couldn't write the file." else "Couldn't read that file.")
            }

            is FileResult.Picked -> {
                steps.update { it.copy(request = null, busy = true) }
                viewModelScope.launch {
                    val card = saves.readSaveFile(result.bytes)
                    if (card == null) {
                        steps.update { SavesSteps() }
                        fail(NOT_A_SAVE)
                    } else {
                        steps.update { SavesSteps(picker = SlotPicker.Import, file = result.bytes, fileCard = card) }
                    }
                }
            }
        }
    }

    private fun setCaveDanger(danger: MiningDanger) {
        if (!fromGame) return
        viewModelScope.launch {
            val outcome = game.act(Action.SetCaveDanger(danger))
            when {
                outcome == null -> fail("No world is running.")

                outcome.rejection == Rejection.DangerLocked -> fail(
                    "The cave danger can't change while you're in the cave.",
                )

                outcome.rejection != null -> fail("Couldn't change the cave danger.")
            }
        }
    }

    private fun fail(message: String) = local.update { it.copy(message = message) }

    private fun change(edit: (DeviceSettings) -> DeviceSettings) {
        viewModelScope.launch {
            if (!settings.update(edit)) local.update { it.copy(message = "Couldn't save the setting.") }
        }
    }
}

/** What a picked file that isn't a save says (CTL-816). */
const val NOT_A_SAVE = "That file isn't a Cute Town Life save"

private fun savesUi(slots: SaveSlots, playing: Int?, step: SavesSteps): SavesUi = SavesUi(
    slots = slots.slots.map { slotUi(it, playing, step.picker) },
    picker = step.picker,
    importing = step.fileCard?.let(::cardLines).orEmpty(),
    confirmReplace = step.confirmReplace?.let { n -> slots.slot(n)?.let { slotUi(it, playing, step.picker) } },
    request = step.request,
    busy = step.busy,
    notice = step.notice,
)

private fun slotUi(slot: SaveSlot, playing: Int?, picker: SlotPicker?): SaveSlotUi = when (slot) {
    is SaveSlot.Empty -> SaveSlotUi(
        slot.slot,
        filled = false,
        lines = listOf("Empty slot"),
        enabled = picker != SlotPicker.Export,
        note = if (picker == SlotPicker.Export) "Nothing to export" else null,
    )

    is SaveSlot.Filled -> {
        val inPlay = slot.slot == playing
        val card = slot.card
        SaveSlotUi(
            slot.slot,
            filled = true,
            lines = card?.let(::cardLines) ?: listOf("Saved game", "Its card can't be read; it still loads."),
            title = card?.let { "${it.villageName}, ${it.date.label}" },
            enabled = !(picker == SlotPicker.Import && inPlay),
            note = when {
                picker == SlotPicker.Import && inPlay -> "Playing now: save and quit to replace it"
                picker == SlotPicker.Import -> "Asks before replacing"
                picker == SlotPicker.Export && inPlay -> "Playing now: saved first"
                else -> null
            },
        )
    }
}

/** A card's lines as the saves screen writes them (D-201). */
private fun cardLines(card: SlotCard): List<String> = listOf(
    listOfNotNull(card.characterName, card.role?.let { r -> r.name.lowercase().replaceFirstChar { it.uppercase() } })
        .joinToString(" · "),
    "${card.villageName} · ${card.date.label}",
    "${pesos(card.cash)} · ${playTime(card.playTimeSeconds)}",
)
