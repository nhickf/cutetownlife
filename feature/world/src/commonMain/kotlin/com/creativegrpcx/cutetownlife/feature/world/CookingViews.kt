package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas

/**
 * The kitchen (CTL-887): the Cooking level line, then a row per recipe, cheapest dish first: its picture, name and
 * stamina, the ingredient lines (red when short), the batches stepper and **Cook · 30 min**, or why not. A recipe
 * above your Cooking level is dimmed with the level it needs.
 */
@Composable
internal fun CookSheetView(sheet: CookSheet, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Kitchen",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(COOK_SHEET_TAG),
    ) {
        PixelText(sheet.level, color = colors.textSecondary)
        // CTL-966: the scorched kitchen's line, over the rows it disables.
        sheet.scorched?.let { PixelText(it, Modifier.testTag(COOK_SCORCHED_TAG), color = colors.statusDanger) }
        sheet.rows.forEach { CookRowView(it, atlas, onAction) }
    }
}

@Composable
private fun CookRowView(row: CookRow, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val text = if (row.locked) colors.textDisabled else colors.textPrimary
    val second = if (row.locked) colors.textDisabled else colors.textSecondary
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1))
            .testTag(COOK_ROW_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            row.sprite?.let { FurnitureIcon(atlas, it) }
            Column(Modifier.weight(1f)) {
                PixelText(row.name, color = text)
                PixelText(row.summary, color = second)
            }
        }
        row.lines.forEach { line ->
            PixelText(
                line.text,
                color = if (row.locked) {
                    second
                } else if (line.enough) {
                    text
                } else {
                    colors.statusDanger
                },
            )
        }
        row.lockLine?.let { PixelText(it, color = colors.textDisabled) }
        if (!row.locked) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QuantityStepper(
                    value = row.batches,
                    onValueChange = { onAction(WorldAction.SetCookBatches(row.recipeId, it)) },
                    min = 1,
                    max = maxOf(1, row.maxBatches),
                    label = "Batches of ${row.name}",
                    enabled = row.maxBatches > 1,
                )
                PixelText(
                    "${row.batches} ${if (row.batches == 1) "batch" else "batches"}",
                    Modifier.weight(1f).padding(start = scale.dp(Spacing.Space2)),
                    color = second,
                )
            }
            row.why?.let { PixelText(it, color = colors.statusWarning) }
            PixelButton(
                row.button,
                { onAction(WorldAction.CookRecipe(row.recipeId)) },
                Modifier.fillMaxWidth(),
                enabled = row.canCook,
            )
        }
    }
}

/** The kitchen sheet's node and each of its recipe rows (UI tests, screenshots). */
const val COOK_SHEET_TAG = "cook-sheet"
const val COOK_SCORCHED_TAG = "cook-scorched"
const val COOK_ROW_TAG = "cook-row"
