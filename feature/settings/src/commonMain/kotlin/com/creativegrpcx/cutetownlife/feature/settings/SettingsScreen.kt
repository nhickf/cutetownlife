package com.creativegrpcx.cutetownlife.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.creativegrpcx.cutetownlife.core.designsystem.ConfirmDialog
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.designsystem.ToastHost
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastState
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.UiScale
import com.creativegrpcx.cutetownlife.core.sim.GrowthPace
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.ui.ControlRow
import com.creativegrpcx.cutetownlife.core.ui.GROWING_PAINS_LABEL
import com.creativegrpcx.cutetownlife.core.ui.GROWING_PAINS_LINE
import com.creativegrpcx.cutetownlife.core.ui.GROWTH_PACE_LABEL
import com.creativegrpcx.cutetownlife.core.ui.INCIDENTS_LABEL
import com.creativegrpcx.cutetownlife.core.ui.KEYBOARD_CONTROLS
import com.creativegrpcx.cutetownlife.core.ui.MOUSE_CONTROLS
import com.creativegrpcx.cutetownlife.core.ui.POLITICS_LABEL
import com.creativegrpcx.cutetownlife.core.ui.REBINDING_LATER
import com.creativegrpcx.cutetownlife.core.ui.growingPainsTitle
import com.creativegrpcx.cutetownlife.core.ui.line
import com.creativegrpcx.cutetownlife.core.ui.title
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The settings screen with its ViewModel. [desktop] picks the side panel over a phone's full screen; the route tells
 * the ViewModel the window's height so it offers only the UI scales that fit. Esc and [onBack] leave.
 */
@Composable
fun SettingsRoute(
    key: SettingsKey,
    version: String,
    desktop: Boolean,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel(key = "settings-${key.fromGame}") { parametersOf(key.fromGame) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val heightPx = LocalWindowInfo.current.containerSize.height
    val heightDp = (heightPx / LocalDensity.current.density).toInt()
    LaunchedEffect(desktop, heightDp) { viewModel.onAction(SettingsAction.Window(desktop, heightDp)) }
    // Settings · Saves: the platform dialog the ViewModel asked for, its result handed back.
    val files = rememberSaveFileExporter()
    val request = state.saves.request
    LaunchedEffect(request) {
        if (request != null) viewModel.onAction(SettingsAction.FileDone(files.run(request)))
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent {
                val back = it.type == KeyEventType.KeyDown && it.key == Key.Escape
                if (back) onBack()
                back
            }
            .focusRequester(focus)
            .focusTarget(),
    ) {
        SettingsScreen(state, version, viewModel::onAction, onBack)
    }
}

/**
 * Settings (D-207): on a phone one full-screen panel, on desktop a 220 px side panel over a scrim (a click on the
 * scrim leaves). Every setting is a [SegmentedChoice]; the rows put the chips under the label so they fit 180 px wide,
 * and 120 px with large text.
 */
@Composable
fun SettingsScreen(state: SettingsUiState, version: String, onAction: (SettingsAction) -> Unit, onBack: () -> Unit) {
    val scale = CuteTown.scale
    val toasts = remember { ToastState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            toasts.show(ToastMessage(it, ToastType.Danger))
            onAction(SettingsAction.DismissMessage)
        }
    }
    LaunchedEffect(state.saves.notice) {
        state.saves.notice?.let {
            toasts.show(ToastMessage(it, ToastType.Positive))
            onAction(SettingsAction.DismissNotice)
        }
    }
    if (state.desktop) {
        Row(Modifier.fillMaxSize().background(CuteTown.colors.overlayScrim)) {
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        onBack()
                    },
            )
            PixelPanel(Modifier.width(scale.dp(DESKTOP_PANEL_WIDTH)).fillMaxHeight(), padding = Spacing.Space2) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                ) {
                    Header(onBack)
                    Section("Window") {
                        SettingRow("UI scale") {
                            SegmentedChoice(
                                options = state.scaleOptions,
                                selected = state.shownScale,
                                onSelect = { onAction(SettingsAction.SetUiScale(it)) },
                                label = ::scaleLabel,
                                modifier = Modifier.fillMaxWidth(),
                                contentDescription = "UI scale",
                            )
                        }
                        SettingRow("Fullscreen") {
                            OnOff(state.settings.fullscreen, "Fullscreen") {
                                onAction(SettingsAction.SetFullscreen(it))
                            }
                        }
                    }
                    Section("Display") { DisplayRows(state, onAction, textSize = false) }
                    Section("Saves") { SavesRows(state.saves, onAction) }
                    state.world?.let { world -> Section("World") { WorldRows(world, onAction) } }
                    Section("Controls") {
                        ControlsList("Keyboard", KEYBOARD_CONTROLS)
                        ControlsList("Mouse", MOUSE_CONTROLS)
                        PixelText(REBINDING_LATER, color = CuteTown.colors.textSecondary)
                    }
                    VersionLine(version)
                }
            }
        }
    } else {
        Box(Modifier.fillMaxSize().background(Primitives.Water200)) {
            PixelPanel(Modifier.fillMaxSize().safeDrawingPadding(), padding = Spacing.Space2) {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                ) {
                    Header(onBack)
                    if (state.tabs.isNotEmpty()) {
                        PixelTabs(
                            labels = state.tabs.map { it.title },
                            selectedIndex = state.tabs.indexOf(state.tab).coerceAtLeast(0),
                            onSelect = { onAction(SettingsAction.SelectTab(state.tabs[it])) },
                        )
                    }
                    Column(
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                    ) {
                        when (state.tab) {
                            SettingsTab.Display -> {
                                DisplayRows(state, onAction, textSize = true)
                                VersionLine(version)
                            }

                            SettingsTab.Saves -> SavesRows(state.saves, onAction)

                            SettingsTab.World -> state.world?.let { WorldRows(it, onAction) }
                        }
                    }
                }
            }
        }
    }
    if (state.saves.picker != null) SlotPickerOverlay(state.saves, state.desktop, onAction)
    state.saves.confirmReplace?.let { slot ->
        ConfirmDialog(
            title = "Replace ${slot.title ?: "slot ${slot.slot}"}?",
            message = "Slot ${slot.slot} gets the imported save:\n${state.saves.importing.joinToString("\n")}\n" +
                "The game saved there now will be lost.",
            confirmLabel = "Replace",
            onConfirm = { onAction(SettingsAction.ConfirmReplace) },
            onDismiss = { onAction(SettingsAction.CancelReplace) },
        )
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        ToastHost(toasts)
    }
}

@Composable
private fun Header(onBack: () -> Unit) {
    val scale = CuteTown.scale
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelText("Settings", Modifier.weight(1f).semantics { heading() }, style = CuteTown.type.title)
        PixelButton("Back", onBack)
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val scale = CuteTown.scale
    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
        PixelText(
            title,
            Modifier.semantics { heading() },
            color = CuteTown.colors.textSecondary,
        )
        content()
    }
}

/** The Display rows; [textSize] is the phone's "Text and buttons" (desktop has the UI scale instead). */
@Composable
private fun DisplayRows(state: SettingsUiState, onAction: (SettingsAction) -> Unit, textSize: Boolean) {
    val settings = state.settings
    if (textSize) {
        SettingRow("Text and buttons") {
            SegmentedChoice(
                options = listOf(false, true),
                selected = settings.largeText,
                onSelect = { onAction(SettingsAction.SetLargeText(it)) },
                label = { if (it) "Large" else "Normal" },
                modifier = Modifier.fillMaxWidth(),
                contentDescription = "Text and buttons",
            )
        }
    }
    SettingRow("Left-handed", "Swaps the joystick and the action button") {
        OnOff(settings.leftHanded, "Left-handed") { onAction(SettingsAction.SetLeftHanded(it)) }
    }
    SettingRow("High-contrast HUD") {
        OnOff(settings.highContrast, "High-contrast HUD") { onAction(SettingsAction.SetHighContrast(it)) }
    }
    SettingRow("Language") { PixelText("English · only one", color = CuteTown.colors.textSecondary) }
}

/**
 * Settings · World (CTL-817): the cave danger as Real / Mild / Off chips, each option's line under them (the chosen
 * one first in strong text), then "This world only". Locked while a player is in the cave.
 */
@Composable
private fun WorldRows(world: WorldSettingsUi, onAction: (SettingsAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    SettingRow("Cave danger") {
        SegmentedChoice(
            options = world.choices.map { it.danger },
            selected = world.danger,
            onSelect = { onAction(SettingsAction.SetCaveDanger(it)) },
            label = { d -> world.choices.first { it.danger == d }.label },
            modifier = Modifier.fillMaxWidth(),
            enabled = !world.locked,
            contentDescription = "Cave danger",
        )
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            world.choices.forEach { choice ->
                val chosen = choice.danger == world.danger
                PixelText(
                    "${choice.label}: ${choice.line}",
                    color = if (chosen) colors.textPrimary else colors.textSecondary,
                )
            }
        }
        if (world.locked) PixelText(DANGER_LOCKED_LINE, color = colors.textSecondary)
        PixelText(WORLD_ONLY_LINE, color = colors.textSecondary)
    }
    // CTL-960: Politics and Incidents, never locked.
    SettingRow(POLITICS_LABEL) {
        SegmentedChoice(
            options = Politics.entries,
            selected = world.politics,
            onSelect = { onAction(SettingsAction.SetPolitics(it)) },
            label = { it.title },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = POLITICS_LABEL,
        )
        PixelText(world.politics.line, color = colors.textSecondary)
    }
    SettingRow(INCIDENTS_LABEL) {
        SegmentedChoice(
            options = IncidentLevel.entries,
            selected = world.incidents,
            onSelect = { onAction(SettingsAction.SetIncidents(it)) },
            label = { it.title },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = INCIDENTS_LABEL,
        )
        PixelText(world.incidents.line, color = colors.textSecondary)
    }
    // CTL-996: the growth pace, never locked.
    SettingRow(GROWTH_PACE_LABEL) {
        SegmentedChoice(
            options = GrowthPace.entries,
            selected = world.growthPace,
            onSelect = { onAction(SettingsAction.SetGrowthPace(it)) },
            label = { it.title() },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = GROWTH_PACE_LABEL,
        )
        PixelText(world.growthPace.line, color = colors.textSecondary)
    }
    // CTL-1027: growing pains, never locked.
    SettingRow(GROWING_PAINS_LABEL) {
        SegmentedChoice(
            options = listOf(true, false),
            selected = world.growingPains,
            onSelect = { onAction(SettingsAction.SetGrowingPains(it)) },
            label = { growingPainsTitle(it) },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = GROWING_PAINS_LABEL,
        )
        PixelText(GROWING_PAINS_LINE, color = colors.textSecondary)
    }
}

/** A setting's row: the label, an optional [hint] line, then its chips under them. */
@Composable
private fun SettingRow(label: String, hint: String? = null, content: @Composable () -> Unit) {
    val scale = CuteTown.scale
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        PixelText(label)
        if (hint != null) PixelText(hint, color = CuteTown.colors.textSecondary)
        content()
    }
}

@Composable
private fun OnOff(on: Boolean, description: String, onChange: (Boolean) -> Unit) {
    SegmentedChoice(
        options = listOf(false, true),
        selected = on,
        onSelect = onChange,
        label = { if (it) "On" else "Off" },
        modifier = Modifier.fillMaxWidth(),
        contentDescription = description,
    )
}

@Composable
private fun ControlsList(title: String, rows: List<ControlRow>) {
    val scale = CuteTown.scale
    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        PixelText(title, color = CuteTown.colors.textSecondary)
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelPanel(style = PanelStyle.Inset, padding = 1) { PixelText(row.key, style = CuteTown.type.label) }
                PixelText(row.does)
            }
        }
    }
}

@Composable
private fun VersionLine(version: String) {
    PixelText("v$version", color = CuteTown.colors.textSecondary)
}

private fun scaleLabel(scale: UiScale): String = if (scale == UiScale.AUTO) "Auto" else "x${scale.dpPerArtPx}"

/** The desktop side panel's width, art px (D-207). */
private const val DESKTOP_PANEL_WIDTH = 220
