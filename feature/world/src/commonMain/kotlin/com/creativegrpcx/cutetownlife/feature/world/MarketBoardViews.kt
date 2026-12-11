package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.OrderSide

/** The order cards, and the one the chat log's Find opened the board at (CTL-991). */
const val BOARD_ORDER_TAG = "board-order"
const val BOARD_FOCUSED_ORDER_TAG = "board-order-focused"

/**
 * The marketplace board at the Village Hall (CTL-823, D-302): tabs **Orders · Post · Contracts · Mine**. Orders: the filter chips
 * All / Selling / Buying and a card per other player's open order with its stepper and **Buy** or **Sell**; Post: a new
 * order of your own (CTL-824); Contracts: open supply-contract offers and Offer a contract (CTL-826); Mine: the
 * player's own open orders with **Take down** and their contracts with **Cancel**.
 */
@Composable
internal fun BoardSheetView(sheet: BoardSheet, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Market board",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(BOARD_SHEET_TAG),
        tabs = {
            // Four tabs can be wider than a phone's sheet: they scroll rather than clip Mine (CTL-826).
            PixelTabs(
                BoardTab.entries.map { it.label },
                sheet.tab.ordinal,
                { onAction(WorldAction.ChooseBoardTab(BoardTab.entries[it])) },
                Modifier.horizontalScroll(rememberScrollState()),
            )
        },
    ) {
        PixelText(sheet.cash)
        PixelText(sheet.cost, color = colors.textSecondary)
        when (sheet.tab) {
            BoardTab.Orders -> {
                SegmentedChoice(
                    options = BoardFilter.entries,
                    selected = sheet.filter,
                    onSelect = { onAction(WorldAction.ChooseBoardFilter(it)) },
                    label = { it.label },
                    contentDescription = "Show orders",
                )
                sheet.orders.forEach { card ->
                    OrderCardView(
                        card,
                        onAmount = { onAction(WorldAction.SetOrderAmount(card.orderId, it)) },
                        onFill = { onAction(WorldAction.FillBoardOrder(card.orderId)) },
                    )
                }
            }

            BoardTab.Post -> sheet.post?.let { PostView(it, onAction) }

            BoardTab.Contracts -> sheet.contracts?.let { ContractsTabView(it, onAction) }

            BoardTab.Mine -> {
                sheet.mine.forEach { MyOrderView(it, onAction) }
                if (sheet.myContracts.isNotEmpty()) {
                    PixelText("Contracts", color = colors.textSecondary)
                    sheet.myContracts.forEach { MyContractView(it, onAction) }
                }
            }
        }
        sheet.empty?.let { PixelText(it, color = colors.textSecondary) }
    }
}

/**
 * One other player's order: what, who, how long, the price beside the market's, the stepper and the button (the board's
 * and, CTL-992, a player's card's).
 */
@Composable
internal fun OrderCardView(card: OrderCard, onAmount: (Long) -> Unit, onFill: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (card.focused) colors.selectedFill else colors.insetFill)
            .border(scale.dp(1), if (card.focused) colors.selectedBorder else colors.insetBorder)
            .padding(scale.dp(Spacing.Space1))
            .testTag(if (card.focused) BOARD_FOCUSED_ORDER_TAG else BOARD_ORDER_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        if (card.focused) PixelText("Their order", color = colors.statusPositive)
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText(card.title, Modifier.weight(1f))
            PixelText(card.price)
        }
        PixelText("${card.who} · ${card.left}", color = colors.textSecondary)
        PixelText(card.market, color = colors.textSecondary)
        card.why?.let { PixelText(it, color = colors.statusWarning) }
        QuantityStepper(
            value = card.amount.toInt(),
            onValueChange = { onAmount(it.toLong()) },
            min = 1,
            max = card.max.coerceIn(1, Int.MAX_VALUE.toLong()).toInt(),
            label = "Amount",
            enabled = card.enabled,
        )
        PixelButton(
            card.button,
            onFill,
            Modifier.fillMaxWidth(),
            enabled = card.enabled,
        )
    }
}

/**
 * The Post tab (CTL-824, D-302): I sell / I want, the goods to pick from, the amount and the price a unit with − / +
 * (the band's line under it), 1 / 3 / 7 days, what it earns or holds, the fee, **Post · fee ₱N** and what comes back.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostView(post: PostSheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    SegmentedChoice(
        options = listOf(OrderSide.SELL, OrderSide.BUY),
        selected = post.side,
        onSelect = { onAction(WorldAction.ChoosePostSide(it)) },
        label = { if (it == OrderSide.SELL) "I sell" else "I want" },
        contentDescription = "Post an order to",
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        post.goods.forEach { row ->
            Box(
                Modifier
                    .background(if (row.selected) colors.selectedFill else colors.insetFill)
                    .border(scale.dp(1), if (row.selected) colors.selectedBorder else colors.insetBorder)
                    .clickable(enabled = row.enabled, role = Role.RadioButton) {
                        onAction(WorldAction.SelectPostGood(row.itemId))
                    }
                    .semantics(mergeDescendants = true) {
                        contentDescription = listOfNotNull(row.name, row.line, row.why).joinToString(", ")
                        selected = row.selected
                    }
                    .padding(horizontal = scale.dp(Spacing.Space1), vertical = scale.dp(1)),
            ) {
                PixelText(row.name, color = if (row.enabled) colors.textPrimary else colors.textDisabled)
            }
        }
    }
    post.goods.firstOrNull { it.selected }?.let {
        PixelText("${it.name}: ${it.line}", color = colors.textSecondary)
    }
    post.goods.mapNotNull { it.why }.distinct().forEach {
        PixelText(it, color = colors.statusWarning)
    }
    post.empty?.let {
        PixelText(it, color = colors.textSecondary)
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText("Amount (${post.unit})", Modifier.weight(1f))
            QuantityStepper(
                value = post.quantity.toInt(),
                onValueChange = { onAction(WorldAction.SetPostAmount(it.toLong())) },
                min = 1,
                max = post.maxQuantity.coerceIn(1, Int.MAX_VALUE.toLong()).toInt(),
                label = "Amount",
                enabled = post.maxQuantity > 1,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText("Price ₱ a ${post.unit}", Modifier.weight(1f))
            QuantityStepper(
                value = post.price.toInt(),
                onValueChange = { onAction(WorldAction.SetPostPrice(it.toLong())) },
                min = post.minPrice.toInt(),
                max = post.maxPrice.toInt(),
                label = "Price",
            )
        }
        PixelText(post.band, color = colors.textSecondary)
        SegmentedChoice(
            options = post.dayOptions,
            selected = post.days,
            onSelect = { onAction(WorldAction.ChoosePostDays(it)) },
            label = { if (it == 1) "1 day" else "$it days" },
            contentDescription = "Stays up for",
        )
        PixelText(post.result)
        PixelText(post.fee, color = colors.textSecondary)
        post.why?.let { PixelText(it, color = colors.statusWarning) }
        PixelButton(post.button, {
            onAction(WorldAction.PostBoardOrder)
        }, Modifier.fillMaxWidth(), enabled = post.enabled)
        PixelText(post.note, color = colors.textSecondary)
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
        PixelText(card.holds, color = colors.textSecondary)
        PixelText(card.left, color = colors.textSecondary)
        PixelButton("Take down", { onAction(WorldAction.TakeDownOrder(card.orderId)) }, Modifier.fillMaxWidth())
    }
}

/** The board's sheet node (UI tests). */
const val BOARD_SHEET_TAG = "board-sheet"
