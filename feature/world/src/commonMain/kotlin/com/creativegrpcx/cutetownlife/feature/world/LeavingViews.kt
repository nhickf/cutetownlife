package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/** The leave sheet's and the away card's nodes (UI tests). */
const val LEAVE_SHEET_TAG = "leave-sheet"
const val LEAVE_ROW_TAG = "leave-row"
const val LEAVE_CONFIRM_TAG = "leave-confirm"
const val AWAY_CARD_TAG = "away-card"
const val AWAY_CONTINUE_TAG = "away-continue"

/** The leave sheet's width, art px. */
private const val LEAVE_WIDTH = 220

/** The away card's width, art px (its middle scrolls on a short screen). */
private const val AWAY_WIDTH = 230

/** A helper's tick box, art px. */
private const val TICK_SIZE = 9

/**
 * The pause menu's **Leave game** sheet (CTL-990, D-1003): the intro, a tick a helper with its price and what it does,
 * the total a day and the wallet, Back and **Leave**.
 */
@Composable
internal fun LeaveSheet(ui: LeaveSheetUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(Modifier.widthIn(max = scale.dp(LEAVE_WIDTH)).testTag(LEAVE_SHEET_TAG), padding = Spacing.Space3) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            PixelText(ui.title, style = CuteTown.type.title)
            // The middle scrolls on a short screen; the title and the buttons stay.
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            ) {
                PixelText(ui.intro)
                ui.rows.forEach { row ->
                    HelperRow(row, enabled = !ui.leaving) { onAction(WorldAction.ToggleHelper(it)) }
                }
                PixelText(ui.total)
                PixelText(ui.wallet, color = colors.textSecondary)
                PixelText(ui.limit, color = colors.textSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelButton("Back", { onAction(WorldAction.Back) }, Modifier.weight(1f), enabled = !ui.leaving)
                PixelButton(
                    if (ui.leaving) "Leaving…" else "Leave",
                    { onAction(WorldAction.ConfirmLeave) },
                    Modifier.weight(1f).testTag(LEAVE_CONFIRM_TAG),
                    enabled = !ui.leaving,
                )
            }
        }
    }
}

@Composable
private fun HelperRow(row: HelperRowUi, enabled: Boolean, onToggle: (HelperKind) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onToggle(row.kind) }
            .testTag(LEAVE_ROW_TAG),
        style = PanelStyle.Inset,
        padding = Spacing.Space1,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                Modifier
                    .padding(top = scale.dp(1))
                    .size(scale.dp(TICK_SIZE))
                    .background(colors.insetFill)
                    .border(scale.dp(1), if (row.ticked) colors.selectedBorder else colors.insetBorder),
                contentAlignment = Alignment.Center,
            ) {
                if (row.ticked) Box(Modifier.size(scale.dp(TICK_SIZE - 4)).background(colors.selectedBorder))
            }
            Column(Modifier.weight(1f)) {
                PixelText("${row.title} · ${row.price}")
                PixelText(row.does, color = colors.textSecondary)
            }
        }
    }
}

/**
 * While you were away (CTL-990, D-1003), over the world before it starts: the days missed, each night's helpers and
 * wages, why they stopped, Between players, the village's news, On hold after 7 days, and **Continue**.
 */
@Composable
fun AwayCard(ui: AwayCardUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Box(
        modifier
            .fillMaxSize()
            .background(colors.overlayScrim)
            .pointerInput(Unit) { detectTapGestures { } }
            .safeDrawingPadding()
            .padding(scale.dp(Spacing.Space2))
            .testTag(AWAY_CARD_TAG),
        contentAlignment = Alignment.Center,
    ) {
        PixelPanel(Modifier.widthIn(max = scale.dp(AWAY_WIDTH)), padding = Spacing.Space3) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelText(ui.title, style = CuteTown.type.title)
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                ) {
                    PixelText(ui.missed)
                    ui.onHold?.let { line ->
                        AwaySection(ON_HOLD_TITLE) { PixelText(line, color = colors.statusWarning) }
                    }
                    if (ui.nights.isNotEmpty()) {
                        AwaySection("Your helpers") {
                            ui.nights.forEach { night ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    PixelText(night.title)
                                    night.wages?.let { PixelText(it, color = colors.textSecondary) }
                                }
                                night.lines.forEach { PixelText("· $it", color = colors.textSecondary) }
                            }
                            ui.wages?.let { PixelText(it) }
                            ui.stopped?.let { PixelText(it, color = colors.statusWarning) }
                        }
                    }
                    if (ui.between.isNotEmpty()) {
                        AwaySection("Between players") { ui.between.forEach { PixelText(it) } }
                    }
                    AwaySection("Village news") { ui.news.forEach { PixelText(it) } }
                }
                PixelButton(
                    "Continue",
                    { onAction(WorldAction.CloseAwayCard) },
                    Modifier.fillMaxWidth().testTag(AWAY_CONTINUE_TAG),
                )
            }
        }
    }
}

@Composable
private fun AwaySection(title: String, content: @Composable () -> Unit) {
    val scale = CuteTown.scale
    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(1))) {
        PixelText(title, color = CuteTown.colors.textSecondary)
        content()
    }
}
