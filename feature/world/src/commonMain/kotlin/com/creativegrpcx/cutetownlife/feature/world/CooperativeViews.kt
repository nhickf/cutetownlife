package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite

/**
 * The cooperative's animals and feed counter (CTL-707): the hours line, the Bait row (the bait tin from the atlas
 * when it has one, the name, the price, what the bag holds), then the quantity stepper, the total, the cost line and
 * **Buy**.
 */
@Composable
internal fun CoopSheetView(sheet: CoopSheet, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Animals and feed",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(COOP_SHEET_TAG),
    ) {
        PixelText(sheet.hours, style = CuteTown.type.label, color = sheet.tone.color())
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.selectedFill)
                .border(scale.dp(1), colors.selectedBorder)
                .semantics(mergeDescendants = true) {
                    contentDescription = "${sheet.name}, ${sheet.price}, ${sheet.has}"
                }
                .padding(scale.dp(Spacing.Space1)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            if (sheet.icon in atlas.sprites) Sprite(atlas, sheet.icon, Modifier.size(scale.dp(BAIT_ICON_SIZE)))
            Column(Modifier.weight(1f)) {
                PixelText(sheet.name)
                PixelText(sheet.has, style = CuteTown.type.label, color = colors.textSecondary)
            }
            PixelText(sheet.price)
        }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QuantityStepper(
                    value = sheet.quantity.toInt(),
                    onValueChange = { onAction(WorldAction.SetQuantity(it.toLong())) },
                    min = 1,
                    max = sheet.maxQuantity.coerceIn(1, Int.MAX_VALUE.toLong()).toInt(),
                    label = "Quantity",
                    enabled = sheet.canBuy,
                )
                PixelText("Total ${sheet.total}", Modifier.weight(1f).padding(start = scale.dp(Spacing.Space2)))
            }
            PixelText(sheet.cost, style = CuteTown.type.label, color = colors.textSecondary)
            PixelButton("Buy", { onAction(WorldAction.BuyBait) }, Modifier.fillMaxWidth(), enabled = sheet.canBuy)
        }
    }
}

/** The bait tin's size on the sheet, in art px (D-1101: 16 x 16). */
private const val BAIT_ICON_SIZE = 16

/** The cooperative counter's sheet node (UI tests). */
const val COOP_SHEET_TAG = "coop-sheet"
