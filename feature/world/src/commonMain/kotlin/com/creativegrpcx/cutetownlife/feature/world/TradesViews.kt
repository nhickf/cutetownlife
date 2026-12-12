package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.ui.TRADES_COURSE_BUTTON

/** Test tags of the Trades course card and the workbench sheet's parts. */
const val TRADES_BUTTON_TAG = "trades-button"
const val TRADES_CARD_TAG = "trades-card"
const val TRADES_ENROL_TAG = "trades-enrol"
const val TRADES_BLOCKED_TAG = "trades-blocked"
const val TRADES_CLOSE_TAG = "trades-close"
const val WORKBENCH_SHEET_TAG = "workbench-sheet"
const val WORKBENCH_ROW_TAG = "workbench-row"
const val WORKBENCH_REPAIR_TAG = "workbench-repair"

/** The label of the card's **Close** button. */
internal const val TRADES_CLOSE = "Close"

private const val TRADES_WIDTH = 200

/** The tag of a workbench row's Build button: `workbench-build-CHAIR`. */
fun workbenchBuildTag(kind: com.creativegrpcx.cutetownlife.core.model.FurnitureKind) = "workbench-build-${kind.name}"

/** The tag of a repair row's button: `workbench-repair-HOE`. */
fun workbenchRepairTag(tool: com.creativegrpcx.cutetownlife.core.sim.Tool) = "$WORKBENCH_REPAIR_TAG-${tool.name}"

/** The **Trades course** button at the chief desk, above the desk's other buttons while not certified. */
@Composable
internal fun TradesButton(onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    PixelButton(TRADES_COURSE_BUTTON, { onAction(WorldAction.OpenTradesCourse) }, modifier.testTag(TRADES_BUTTON_TAG))
}

/**
 * The Trades course card (CTL-1019): the intro (or, once enrolled, the classes done and the last day), why enrolling
 * is refused, **Close** and **Enrol · ₱1,500**.
 */
@Composable
internal fun TradesCoursePanel(ui: TradesCourseUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(TRADES_WIDTH)).fillMaxWidth().testTag(TRADES_CARD_TAG),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(ui.title, style = CuteTown.type.title)
            ui.lines.forEach { PixelParagraph(it, color = colors.textSecondary) }
            ui.blocked?.let { PixelText(it, Modifier.testTag(TRADES_BLOCKED_TAG), color = colors.statusDanger) }
            Row(
                Modifier.padding(top = scale.dp(Spacing.Space1)),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            ) {
                PixelButton(
                    TRADES_CLOSE,
                    { onAction(WorldAction.CloseTradesCourse) },
                    Modifier.weight(1f).testTag(TRADES_CLOSE_TAG),
                )
                ui.enrolButton?.let {
                    PixelButton(
                        it,
                        { onAction(WorldAction.EnrolTradesCourse) },
                        Modifier.weight(2f).testTag(TRADES_ENROL_TAG),
                        enabled = ui.blocked == null,
                    )
                }
            }
        }
    }
}

/**
 * The workbench (CTL-1019): the Trades level line, a row a piece it builds (picture, name, what it takes, what you
 * hold, **Build · 1 h** or why not; a piece above your level is dimmed with the level), then Repair tools.
 */
@Composable
internal fun WorkbenchSheetView(ui: WorkbenchUi, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = ui.title,
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(WORKBENCH_SHEET_TAG),
    ) {
        PixelText(ui.header, color = colors.textSecondary)
        ui.rows.forEach { row ->
            val text = if (row.locked) colors.textDisabled else colors.textPrimary
            val second = if (row.locked) colors.textDisabled else colors.textSecondary
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.insetFill)
                    .border(scale.dp(1), colors.insetBorder)
                    .padding(scale.dp(Spacing.Space1))
                    .testTag(WORKBENCH_ROW_TAG),
                verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                ) {
                    FurnitureIcon(atlas, row.sprite)
                    Column(Modifier.weight(1f)) {
                        PixelText(row.name, color = text)
                        PixelText(row.costLine, color = second)
                    }
                }
                row.lines.forEach { line ->
                    PixelText(line.text, color = if (row.locked || line.enough) second else colors.statusDanger)
                }
                row.lockLine?.let { PixelText(it, color = colors.textDisabled) }
                if (!row.locked) {
                    row.why?.let { PixelText(it, color = colors.statusWarning) }
                    PixelButton(
                        row.button,
                        { onAction(WorldAction.BuildPiece(row.kind)) },
                        Modifier.fillMaxWidth().testTag(workbenchBuildTag(row.kind)),
                        enabled = row.canBuild,
                    )
                }
            }
        }
        PixelText(ui.repairHeading, style = CuteTown.type.title)
        ui.noRepairs?.let { PixelText(it, color = colors.textSecondary) }
        ui.repairs.forEach { row ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.insetFill)
                    .border(scale.dp(1), colors.insetBorder)
                    .padding(scale.dp(Spacing.Space1)),
                verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
            ) {
                PixelText(row.name)
                PixelText(row.line, color = colors.textSecondary)
                row.why?.let { PixelText(it, color = colors.statusWarning) }
                PixelButton(
                    REPAIR_BUTTON,
                    { onAction(WorldAction.RepairAtBench(row.tool)) },
                    Modifier.fillMaxWidth().testTag(workbenchRepairTag(row.tool)),
                    enabled = row.canRepair,
                )
            }
        }
    }
}

private const val REPAIR_BUTTON = "Repair"
