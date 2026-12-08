package com.creativegrpcx.cutetownlife.feature.world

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
 * The food cart (CTL-890, D-904): a row a snack (picture, name, "+12 stamina", price; tap to select), the stepper and
 * **Buy · ₱N** pinned in the footer (or why not), and the note on the Refreshed boost.
 */
@Composable
internal fun FoodCartSheetView(sheet: FoodCartSheet, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    AdaptiveSheet(
        title = "Food cart",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(FOOD_CART_SHEET_TAG),
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                if (sheet.selected != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        QuantityStepper(
                            value = sheet.amount,
                            onValueChange = { onAction(WorldAction.SetSnackAmount(it)) },
                            min = 1,
                            max = sheet.max,
                            label = "Amount of snacks",
                            enabled = sheet.max > 1,
                        )
                        PixelText(
                            "${sheet.amount}",
                            Modifier.padding(start = scale.dp(Spacing.Space2)),
                            color = colors.textSecondary,
                        )
                    }
                }
                sheet.why?.let {
                    PixelText(it, color = colors.statusWarning, modifier = Modifier.testTag(FOOD_CART_WHY_TAG))
                }
                PixelButton(
                    sheet.button,
                    { onAction(WorldAction.BuySnack) },
                    Modifier.fillMaxWidth().testTag(FOOD_CART_BUY_TAG),
                    enabled = sheet.canBuy,
                )
            }
        },
    ) {
        PixelText(sheet.note, color = colors.textSecondary, modifier = Modifier.testTag(FOOD_CART_NOTE_TAG))
        sheet.rows.forEach { row ->
            ChoiceRow(
                selected = row.itemId == sheet.selected,
                description = "${row.name}, ${row.stamina}, ${row.price}",
                onClick = { onAction(WorldAction.SelectSnack(row.itemId)) },
            ) {
                row.sprite?.let { FurnitureIcon(atlas, it) }
                Column(Modifier.weight(1f).testTag(FOOD_CART_ROW_TAG)) {
                    PixelText(row.name)
                    PixelText(row.stamina, color = colors.textSecondary)
                }
                PixelText(row.price)
            }
        }
    }
}

/** The food cart sheet's nodes (UI tests, screenshots). */
const val FOOD_CART_SHEET_TAG = "food-cart-sheet"
const val FOOD_CART_ROW_TAG = "food-cart-row"
const val FOOD_CART_BUY_TAG = "food-cart-buy"
const val FOOD_CART_WHY_TAG = "food-cart-why"
const val FOOD_CART_NOTE_TAG = "food-cart-note"
