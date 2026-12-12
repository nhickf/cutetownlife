package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.ConfirmDialog
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.ui.pesos

/** A status line's colour (D-104): info, warning, danger. */
@Composable
internal fun Tone.color(): Color = when (this) {
    Tone.Info -> CuteTown.colors.statusInfo
    Tone.Warning -> CuteTown.colors.statusWarning
    Tone.Danger -> CuteTown.colors.statusDanger
}

/**
 * The wholesale market sheet (D-104, D-403, D-404): tabs Buy / Sell, the hours line, the event chip, one row per
 * good (tap to select), then the footer: the quantity stepper, the total, the cost line and Buy or Sell.
 */
@Composable
internal fun MarketSheetView(sheet: MarketSheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Wholesale market",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(MARKET_SHEET_TAG),
        tabs = {
            PixelTabs(
                MarketTab.entries.map { it.label },
                sheet.tab.ordinal,
                { onAction(WorldAction.ChooseMarketTab(MarketTab.entries[it])) },
            )
        },
    ) {
        PixelText(sheet.hours, color = sheet.tone.color())
        sheet.event?.let { PixelText(it, color = colors.statusWarning) }
        sheet.rows.forEach { row ->
            val selected = row.itemId == sheet.selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (selected) colors.selectedFill else colors.insetFill)
                    .border(scale.dp(1), if (selected) colors.selectedBorder else colors.insetBorder)
                    .clickable(enabled = row.enabled, role = Role.RadioButton) {
                        onAction(WorldAction.SelectGood(row.itemId))
                    }
                    .semantics(mergeDescendants = true) {
                        contentDescription = listOfNotNull(
                            row.name,
                            row.status,
                            row.price,
                            row.trend?.let { if (it == Trend.Up) "rising" else "falling" },
                            row.have,
                            row.why,
                        ).joinToString(", ")
                        this.selected = selected
                    }
                    .padding(scale.dp(Spacing.Space1)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val text = if (row.enabled) colors.textPrimary else colors.textDisabled
                Column(Modifier.weight(1f)) {
                    PixelText(row.name, color = text)
                    PixelText(
                        row.why ?: "${row.status} · ${row.have}",
                        color = when {
                            !row.enabled -> colors.textDisabled
                            row.low || row.why != null -> colors.statusWarning
                            else -> colors.textSecondary
                        },
                    )
                }
                row.trend?.let {
                    TrendGlyph(
                        it,
                        if (it == Trend.Up) colors.statusDanger else colors.statusPositive,
                        Modifier.padding(end = scale.dp(Spacing.Space1)),
                    )
                }
                PixelText(row.price, color = text)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QuantityStepper(
                    value = sheet.quantity.toInt(),
                    onValueChange = { onAction(WorldAction.SetQuantity(it.toLong())) },
                    min = 1,
                    max = sheet.maxQuantity.coerceIn(1, Int.MAX_VALUE.toLong()).toInt(),
                    label = "Quantity",
                    enabled = sheet.canTrade && sheet.maxQuantity > 0,
                )
                PixelText(
                    "${sheet.totalLabel} ${sheet.total ?: "-"}",
                    Modifier.weight(1f).padding(start = scale.dp(Spacing.Space2)),
                )
            }
            PixelText(sheet.cost, color = colors.textSecondary)
            PixelButton(
                sheet.tab.label,
                { onAction(WorldAction.Trade) },
                Modifier.fillMaxWidth(),
                enabled = sheet.canTrade,
            )
        }
    }
}

/**
 * The Hardware Store sheet (D-401): tabs Tools / Stall / House / Furniture / Vehicles / Sell, the hours line, then one row per
 * item: a furniture row's picture from [atlas] (CTL-855), its name, what it does, a tool's condition bar, the price,
 * the days of income it costs (D-402), and the action.
 */
@Composable
internal fun StoreSheetView(sheet: StoreSheet, atlas: Atlas = Atlas.Placeholder, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Hardware Store",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(STORE_SHEET_TAG),
        tabs = {
            // Five tabs are wider than a phone's sheet (CTL-855): the row scrolls, and shows the chosen one.
            val scroll = rememberScrollState()
            LaunchedEffect(sheet.tab) {
                scroll.scrollTo(if (sheet.tab.ordinal >= StoreTab.Furniture.ordinal) scroll.maxValue else 0)
            }
            PixelTabs(
                StoreTab.entries.map { it.label },
                sheet.tab.ordinal,
                { onAction(WorldAction.ChooseStoreTab(StoreTab.entries[it])) },
                Modifier.horizontalScroll(scroll),
            )
        },
    ) {
        PixelText(sheet.hours, color = sheet.tone.color())
        sheet.note?.let { PixelText(it, color = colors.statusWarning) }
        // CTL-1006: ending the lease asks first.
        sheet.endLease?.let {
            ConfirmDialog(
                title = it.title,
                message = it.message,
                confirmLabel = it.confirm,
                onConfirm = { onAction(WorldAction.ConfirmEndLease(end = true)) },
                onDismiss = { onAction(WorldAction.ConfirmEndLease(end = false)) },
                dismissLabel = it.dismiss,
            )
        }
        // The Sell tab (D-1104): what Teddy buys of the bag, each sold whole.
        sheet.sellEmpty?.let { PixelText(it, color = colors.textSecondary) }
        sheet.sell.forEach { SellRowView(it, OreBuyer.Hardware, onAction) }
        sheet.rows.forEach { row ->
            // CTL-1019: the Materials group's heading.
            row.heading?.let { PixelText(it, Modifier.testTag(STORE_HEADING_TAG), style = CuteTown.type.title) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.insetFill)
                    .border(scale.dp(1), colors.insetBorder)
                    .padding(scale.dp(Spacing.Space1)),
                verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                ) {
                    row.sprite?.let { FurnitureIcon(atlas, it) }
                    PixelText(row.name, Modifier.weight(1f))
                    if (row.price.isNotEmpty()) PixelText(row.price)
                }
                PixelText(
                    row.line,
                    color = if (row.worn) colors.statusWarning else colors.textSecondary,
                )
                row.condition?.let { condition ->
                    PixelProgressBar(
                        fraction = condition / 100f,
                        contentDescription = "Condition $condition",
                        heightArtPx = 3,
                    )
                }
                row.note?.let { PixelText(it, color = colors.textSecondary) }
                row.income?.let { PixelText(it, color = colors.textSecondary) }
                // CTL-1016: the lease-out row's boundary stepper.
                row.stepper?.let { BoundaryStepper(it, onAction) }
                // CTL-1019: a material's amount stepper.
                row.amount?.let { amount ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        QuantityStepper(
                            value = amount.value,
                            onValueChange = { onAction(WorldAction.SetMaterialAmount(amount.itemId, it)) },
                            min = 1,
                            max = amount.max,
                            label = "Amount of ${row.name}",
                            enabled = amount.max > 1,
                        )
                        PixelText(
                            "${amount.value}",
                            Modifier.weight(1f).padding(start = scale.dp(Spacing.Space2)).testTag(STORE_AMOUNT_TAG),
                            color = colors.textSecondary,
                        )
                    }
                }
                PixelButton(
                    row.action,
                    { onAction(WorldAction.BuyAtStore(row.item)) },
                    Modifier.fillMaxWidth(),
                    enabled = row.enabled,
                )
            }
        }
    }
}

/**
 * A piece of furniture's picture in a [FURNITURE_ICON] art px square: the atlas sprite at 1 art px a pixel (smaller
 * when it doesn't fit, keeping its shape), or its placeholder box while the atlas lacks it.
 */
@Composable
internal fun FurnitureIcon(atlas: Atlas, name: String) {
    val scale = CuteTown.scale
    val source = atlas.sprites[name]
    val (w, h) = if (source == null || atlas.image == null) {
        FURNITURE_ICON.toFloat() to FURNITURE_ICON.toFloat()
    } else {
        val fit = minOf(1f, FURNITURE_ICON.toFloat() / maxOf(source.frameWidth, source.h))
        source.frameWidth * fit to source.h * fit
    }
    Box(Modifier.size(scale.dp(FURNITURE_ICON)), contentAlignment = Alignment.BottomCenter) {
        Sprite(atlas, name, Modifier.size(scale.dp(w), scale.dp(h)))
    }
}

/** The furniture picture's square, art px. */
private const val FURNITURE_ICON = 24

/** D-104's Trend glyph: a 5 x 3 art px triangle, pointing up or down, in whole art px. */
@Composable
private fun TrendGlyph(trend: Trend, color: Color, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    Canvas(modifier.size(scale.dp(TREND_W), scale.dp(TREND_H))) {
        val unit = size.width / TREND_W
        for (row in 0 until TREND_H) {
            // Up: the tip on the top row; each row below is 2 px wider.
            val width = 1 + 2 * (if (trend == Trend.Up) row else TREND_H - 1 - row)
            val left = (TREND_W - width) / 2
            drawRect(color, Offset(left * unit, row * unit), Size(width * unit, unit))
        }
    }
}

private const val TREND_W = 5
private const val TREND_H = 3

/** The two sheets' nodes (UI tests); the talk box's is in TalkViews.kt. */
const val MARKET_SHEET_TAG = "market-sheet"
const val STORE_SHEET_TAG = "store-sheet"
const val STORE_HEADING_TAG = "store-heading"
const val STORE_AMOUNT_TAG = "store-amount"

/** Test tag of the lease-out row's boundary stepper (CTL-1016). */
const val BOUNDARY_STEPPER_TAG = "boundary-stepper"

/** The lease-out row's boundary (CTL-1016): **−₱50** · ₱300 a day · **+₱50**, and the allowed range under it. */
@Composable
private fun BoundaryStepper(stepper: BoundaryStepperUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    Column(Modifier.testTag(BOUNDARY_STEPPER_TAG), verticalArrangement = Arrangement.spacedBy(scale.dp(1))) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            PixelButton(stepper.down, {
                onAction(WorldAction.StepLeaseBoundary(up = false))
            }, enabled = stepper.canDown)
            PixelText(
                "${pesos(stepper.value)} a day",
                Modifier.weight(1f),
            )
            PixelButton(stepper.up, { onAction(WorldAction.StepLeaseBoundary(up = true)) }, enabled = stepper.canUp)
        }
        PixelText(stepper.range, color = CuteTown.colors.textSecondary)
    }
}
