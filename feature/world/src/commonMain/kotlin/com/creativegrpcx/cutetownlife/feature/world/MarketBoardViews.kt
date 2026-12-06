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
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/**
 * The marketplace board at the Village Hall (CTL-823, D-302): tabs **Orders · Mine**. Orders: the filter chips All /
 * Selling / Buying and a card per other player's open order with its stepper and **Buy** or **Sell**; Mine: the
 * player's own open orders with **Take down**.
 */
@Composable
internal fun BoardSheetView(sheet: BoardSheet, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Market board",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(BOARD_SHEET_TAG),
        tabs = {
            PixelTabs(
                BoardTab.entries.map { it.label },
                sheet.tab.ordinal,
                { onAction(WorldAction.ChooseBoardTab(BoardTab.entries[it])) },
            )
        },
    ) {
        PixelText(sheet.cash)
        PixelText(sheet.cost, style = CuteTown.type.label, color = colors.textSecondary)
        when (sheet.tab) {
            BoardTab.Orders -> {
                SegmentedChoice(
                    options = BoardFilter.entries,
                    selected = sheet.filter,
                    onSelect = { onAction(WorldAction.ChooseBoardFilter(it)) },
                    label = { it.label },
                    contentDescription = "Show orders",
                )
                sheet.orders.forEach { OrderCardView(it, onAction) }
            }

            BoardTab.Mine -> sheet.mine.forEach { MyOrderView(it, onAction) }
        }
        sheet.empty?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
    }
}

/** One other player's order: what, who, how long, the price beside the market's, the stepper and the button. */
@Composable
private fun OrderCardView(card: OrderCard, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText(card.title, Modifier.weight(1f))
            PixelText(card.price)
        }
        PixelText("${card.who} · ${card.left}", style = CuteTown.type.label, color = colors.textSecondary)
        PixelText(card.market, style = CuteTown.type.label, color = colors.textSecondary)
        card.why?.let { PixelText(it, style = CuteTown.type.label, color = colors.statusWarning) }
        QuantityStepper(
            value = card.amount.toInt(),
            onValueChange = { onAction(WorldAction.SetOrderAmount(card.orderId, it.toLong())) },
            min = 1,
            max = card.max.coerceIn(1, Int.MAX_VALUE.toLong()).toInt(),
            label = "Amount",
            enabled = card.enabled,
        )
        PixelButton(
            card.button,
            { onAction(WorldAction.FillBoardOrder(card.orderId)) },
            Modifier.fillMaxWidth(),
            enabled = card.enabled,
        )
    }
}

/** One of the player's own orders: what, what the board holds, the last day, and **Take down**. */
@Composable
private fun MyOrderView(card: MyOrderCard, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        PixelText(card.title)
        PixelText(card.holds, style = CuteTown.type.label, color = colors.textSecondary)
        PixelText(card.left, style = CuteTown.type.label, color = colors.textSecondary)
        PixelButton("Take down", { onAction(WorldAction.TakeDownOrder(card.orderId)) }, Modifier.fillMaxWidth())
    }
}

/** The board's sheet node (UI tests). */
const val BOARD_SHEET_TAG = "board-sheet"
