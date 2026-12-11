package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind

/** The HUD chips while at the quarry (D-1102): rocks left today, and the carry. */
@Composable
internal fun QuarryChipsView(chips: QuarryChips, modifier: Modifier = Modifier) {
    PixelPanel(
        modifier.testTag(QUARRY_CHIPS_TAG).semantics {
            contentDescription =
                "${chips.floor ?: chips.rocks}. ${chips.carry}"
        },
        padding = Spacing.Space1,
    ) {
        // In the cave the floor's own chip stands in for the open quarry's rocks (D-1103).
        PixelText(chips.floor ?: chips.rocks)
        PixelText(chips.carry)
    }
}

/** The trip sheet (D-1102): **Jeep or tricycle** and **Walk**, each way. */
@Composable
internal fun TravelSheetView(sheet: TravelSheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    AdaptiveSheet(
        title = sheet.title,
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(TRAVEL_SHEET_TAG),
    ) {
        PixelText(sheet.jeep)
        PixelText(sheet.walk)
        sheet.bicycle?.let { PixelText(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            PixelButton(
                "Jeep or tricycle",
                { onAction(WorldAction.Travel(walk = false)) },
                Modifier.weight(1f),
                enabled = sheet.canJeep,
            )
            PixelButton("Walk", { onAction(WorldAction.Travel(walk = true)) }, Modifier.weight(1f))
        }
        sheet.bicycle?.let {
            PixelButton(
                "Bicycle",
                { onAction(WorldAction.Travel(walk = false, by = VehicleKind.BICYCLE)) },
                Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The quarry pass sheet at the Village Hall (D-1102): the price, the side-income line and **Buy**. */
@Composable
internal fun PassSheetView(sheet: PassSheet, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Quarry pass",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(PASS_SHEET_TAG),
    ) {
        PixelText("Pass for the quarry and its cave · ${sheet.price}")
        PixelText(sheet.note, color = colors.textSecondary)
        sheet.status?.let { PixelText(it, color = colors.textSecondary) }
        PixelButton("Buy", { onAction(WorldAction.BuyPass) }, Modifier.fillMaxWidth(), enabled = sheet.canBuy)
    }
}

/** Quarry storage at the mine cart (D-1102): what it holds, **Take** and **Deliver**. */
@Composable
internal fun CartSheetView(sheet: CartSheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Quarry storage",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(CART_SHEET_TAG),
    ) {
        sheet.holds.forEach { PixelText(it) }
        PixelText(sheet.carry, color = colors.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            PixelButton("Take", { onAction(WorldAction.TakeStorage) }, Modifier.weight(1f), enabled = sheet.canTake)
            PixelButton(
                sheet.deliver,
                { onAction(WorldAction.DeliverStorage) },
                Modifier.weight(1f),
                enabled = sheet.canDeliver,
            )
        }
    }
}

/** The quarry's chips and sheets (UI tests). */
const val QUARRY_CHIPS_TAG = "quarry-chips"
const val TRAVEL_SHEET_TAG = "travel-sheet"
const val PASS_SHEET_TAG = "pass-sheet"
const val CART_SHEET_TAG = "cart-sheet"
