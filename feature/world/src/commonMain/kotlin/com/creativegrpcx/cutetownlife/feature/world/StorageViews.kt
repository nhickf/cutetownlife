package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.ItemSlot
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QualityTier
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.Quality

/**
 * The chest (CTL-888): "Chest" with "12 of 24 slots" over its cells, then "Bag" over its cells (stacked, so it fits
 * the phone and the side panel alike); a tap selects a cell (tools are dimmed), the stepper and All pick the amount,
 * and **Store** (a bag cell) or **Take** (a chest cell) moves it. A batch that spoils tonight shows in red.
 */
@Composable
internal fun StorageSheetView(sheet: StorageSheet, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    AdaptiveSheet(
        title = "Chest",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(STORAGE_SHEET_TAG),
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                sheet.selected?.let { cell ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        QuantityStepper(
                            value = sheet.amount,
                            onValueChange = { onAction(WorldAction.SetStorageAmount(it)) },
                            min = 1,
                            max = maxOf(1, sheet.max),
                            label = "Amount of ${cell.name}",
                            enabled = sheet.max > 1,
                        )
                        PixelText(
                            "${sheet.amount} of ${cell.count}",
                            Modifier.weight(1f).padding(start = scale.dp(Spacing.Space2)),
                            color = colors.textSecondary,
                        )
                        PixelButton(
                            "All",
                            { onAction(WorldAction.SetStorageAmount(sheet.max)) },
                            Modifier.testTag(STORAGE_ALL_TAG),
                            enabled = sheet.max > 1 && sheet.amount != sheet.max,
                        )
                    }
                    if (cell.spoilsTonight) PixelText("Spoils tonight", color = colors.statusDanger)
                }
                sheet.why?.let { PixelText(it, color = colors.statusWarning) }
                PixelButton(
                    sheet.button,
                    { onAction(WorldAction.MoveStorage) },
                    Modifier.fillMaxWidth().testTag(STORAGE_MOVE_TAG),
                    enabled = sheet.canMove,
                )
            }
        },
    ) {
        PixelText(
            "Chest · ${sheet.chestLine}",
            color = colors.textSecondary,
            modifier = Modifier.testTag(STORAGE_LINE_TAG),
        )
        StorageGrid(sheet.chest, sheet, fromChest = true, "Nothing in the chest yet.", onAction)
        PixelText("Bag", color = colors.textSecondary)
        StorageGrid(sheet.bag, sheet, fromChest = false, "Your bag is empty.", onAction)
    }
}

@Composable
private fun StorageGrid(
    cells: List<StorageCell>,
    sheet: StorageSheet,
    fromChest: Boolean,
    empty: String,
    onAction: (WorldAction) -> Unit,
) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    if (cells.isEmpty()) PixelText(empty, color = colors.textDisabled)
    cells.chunked(STORAGE_COLUMNS).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            row.forEach { cell ->
                val selected = sheet.selected == cell && sheet.fromChest == fromChest
                Column(
                    Modifier.weight(1f).testTag(if (fromChest) STORAGE_CHEST_CELL_TAG else STORAGE_BAG_CELL_TAG),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ItemSlot(
                        label = "${cell.name}, ${cell.count}" +
                            (if (cell.spoilsTonight) ", spoils tonight" else "") +
                            (if (cell.enabled) "" else ", stays in your bag"),
                        icon = {
                            Box(Modifier.align(Alignment.Center)) { PixelText(cell.name.take(STORAGE_ICON_LETTERS)) }
                        },
                        quantity = cell.count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                        quality = cell.quality.tier(),
                        selected = selected,
                        enabled = cell.enabled,
                        onClick = { onAction(WorldAction.SelectStorage(cell.itemId, cell.quality, fromChest)) },
                    )
                    PixelText(
                        cell.name,
                        color = if (cell.spoilsTonight) colors.statusDanger else colors.textSecondary,
                        maxLines = 2,
                    )
                }
            }
            repeat(STORAGE_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private fun Quality.tier(): QualityTier = when (this) {
    Quality.NORMAL -> QualityTier.Normal
    Quality.SILVER -> QualityTier.Silver
    Quality.GOLD -> QualityTier.Gold
}

private const val STORAGE_COLUMNS = 4
private const val STORAGE_ICON_LETTERS = 3

/** The chest sheet's nodes (UI tests, screenshots). */
const val STORAGE_SHEET_TAG = "storage-sheet"
const val STORAGE_LINE_TAG = "storage-line"
const val STORAGE_CHEST_CELL_TAG = "storage-chest-cell"
const val STORAGE_BAG_CELL_TAG = "storage-bag-cell"
const val STORAGE_MOVE_TAG = "storage-move"
const val STORAGE_ALL_TAG = "storage-all"
