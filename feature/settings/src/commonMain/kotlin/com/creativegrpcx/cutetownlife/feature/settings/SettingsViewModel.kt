package com.creativegrpcx.cutetownlife.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.creativegrpcx.cutetownlife.core.data.SettingsRepository
import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.model.UiScale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The settings screen's tabs. Saves comes with CTL-816 and World with CTL-817; nothing hidden is listed. */
enum class SettingsTab(val title: String) {
    Display("Display"),
}

/**
 * The settings screen (D-207). [desktop] and [scaleOptions] come from the window ([SettingsAction.Window]);
 * [showHighContrast] stays false until CTL-818. [shownScale] is the stored UI scale when it fits this window, else
 * Auto (the stored value is not changed).
 */
data class SettingsUiState(
    val settings: DeviceSettings = DeviceSettings(),
    val desktop: Boolean = false,
    val scaleOptions: List<UiScale> = UiScale.entries,
    val tabs: List<SettingsTab> = listOf(SettingsTab.Display),
    val tab: SettingsTab = SettingsTab.Display,
    val showHighContrast: Boolean = false,
    val message: String? = null,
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
}

class SettingsViewModel(private val settings: SettingsRepository) : ViewModel() {
    private val local = MutableStateFlow(SettingsUiState())

    val state: StateFlow<SettingsUiState> = combine(settings.settings, local) { stored, ui ->
        ui.copy(settings = stored)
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
        }
    }

    private fun change(edit: (DeviceSettings) -> DeviceSettings) {
        viewModelScope.launch {
            if (!settings.update(edit)) local.update { it.copy(message = "Couldn't save the setting.") }
        }
    }
}
