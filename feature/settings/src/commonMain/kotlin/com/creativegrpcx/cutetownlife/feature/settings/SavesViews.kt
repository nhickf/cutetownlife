package com.creativegrpcx.cutetownlife.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/**
 * Settings · Saves (CTL-816, Figma "Settings · Saves" without its Cloud backup block): "Save files", what export and
 * import do, Export and Import, and the promise under them.
 */
@Composable
internal fun SavesRows(saves: SavesUi, onAction: (SettingsAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
        PixelText("Save files", Modifier.semantics { heading() })
        PixelText(
            "Export a save to move it to another device or the desktop app; import puts it in an empty slot.",
            color = colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            PixelButton(
                "Export",
                { onAction(SettingsAction.StartExport) },
                enabled = saves.canExport && !saves.busy,
            )
            PixelButton("Import", { onAction(SettingsAction.StartImport) }, enabled = !saves.busy)
        }
        if (!saves.canExport) PixelText("No saves to export yet.", color = colors.textSecondary)
        PixelText("Importing never replaces a save without asking.", color = colors.textSecondary)
    }
}

/**
 * The slot picker over the settings: which save to export, or which slot an imported save goes into (the file's card
 * on top). Cards as on the saves screen (D-201); a slot the picker can't take is drawn disabled with its note.
 */
@Composable
internal fun SlotPickerOverlay(saves: SavesUi, desktop: Boolean, onAction: (SettingsAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val export = saves.picker == SlotPicker.Export
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.overlayScrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                onAction(SettingsAction.ClosePicker)
            }
            .safeDrawingPadding()
            .padding(scale.dp(Spacing.Space2)),
        contentAlignment = if (desktop) Alignment.CenterEnd else Alignment.Center,
    ) {
        PixelPanel(
            Modifier.widthIn(max = scale.dp(PICKER_WIDTH))
                // Taps inside the panel don't close it.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            padding = Spacing.Space2,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            ) {
                // Cancel sits beside the title, so it stays in reach above a long list.
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PixelText(
                        if (export) "Export which save?" else "Import into which slot?",
                        Modifier.weight(1f).semantics { heading() },
                        style = CuteTown.type.title,
                    )
                    PixelButton("Cancel", { onAction(SettingsAction.ClosePicker) }, enabled = !saves.busy)
                }
                if (!export && saves.importing.isNotEmpty()) {
                    PixelText("The file", style = CuteTown.type.label, color = colors.textSecondary)
                    PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset, padding = Spacing.Space2) {
                        Column(Modifier.semantics(mergeDescendants = true) { }) {
                            saves.importing.forEachIndexed { i, line ->
                                PixelText(line, color = if (i == 0) colors.textPrimary else colors.textSecondary)
                            }
                        }
                    }
                }
                saves.slots.forEach { slot ->
                    SlotCard(slot, enabled = slot.enabled && !saves.busy) {
                        onAction(SettingsAction.PickSlot(slot.slot))
                    }
                }
            }
        }
    }
}

/** A slot card (D-201 `Save slot`): the portrait box, the lines, the picker's note; disabled ones are greyed. */
@Composable
private fun SlotCard(slot: SaveSlotUi, enabled: Boolean, onPick: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onPick)
            .semantics { contentDescription = slot.description },
        padding = Spacing.Space2,
    ) {
        Row(
            Modifier.clearAndSetSemantics { },
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelPanel(Modifier.size(scale.dp(PORTRAIT)), style = PanelStyle.Inset) {}
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                slot.lines.forEachIndexed { i, line ->
                    val color = when {
                        !enabled -> colors.textDisabled
                        i == 0 -> colors.textPrimary
                        else -> colors.textSecondary
                    }
                    PixelText(line, color = color)
                }
                slot.note?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
            }
        }
    }
}

/** The picker's width, art px: the saves screen's card list. */
private const val PICKER_WIDTH = 200
private const val PORTRAIT = 24
