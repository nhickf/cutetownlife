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

/**
 * The talk box (D-701) with a shopkeeper at their counter: the name, the role, the line, then **Shop** and **Bye**.
 * Full width less 4 px a side in portrait, 260 px centred in landscape (the caller places it at the bottom).
 */
@Composable
internal fun TalkBox(talk: TalkUi, onShop: () -> Unit, onBye: () -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    PixelPanel(modifier.widthIn(max = scale.dp(TALK_WIDTH)).testTag(TALK_TAG), padding = Spacing.Space2) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(talk.name, style = CuteTown.type.title)
            PixelText(talk.role, style = CuteTown.type.label, color = CuteTown.colors.textSecondary)
            PixelText(talk.line)
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelButton(talk.shop, onShop, Modifier.weight(1f))
                PixelButton("Bye", onBye, Modifier.weight(1f))
            }
        }
    }
}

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
        PixelText(sheet.hours, style = CuteTown.type.label, color = sheet.tone.color())
        sheet.event?.let { PixelText(it, style = CuteTown.type.label, color = colors.statusWarning) }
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
                        style = CuteTown.type.label,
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
            PixelText(sheet.cost, style = CuteTown.type.label, color = colors.textSecondary)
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
 * The Hardware Store sheet (D-401): tabs Tools / Stall / House / Furniture / Sell, the hours line, then one row per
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
        PixelText(sheet.hours, style = CuteTown.type.label, color = sheet.tone.color())
        // The Sell tab (D-1104): what Teddy buys of the bag, each sold whole.
        sheet.sellEmpty?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
        sheet.sell.forEach { SellRowView(it, OreBuyer.Hardware, onAction) }
        sheet.rows.forEach { row ->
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
                    PixelText(row.price)
                }
                PixelText(
                    row.line,
                    style = CuteTown.type.label,
                    color = if (row.worn) colors.statusWarning else colors.textSecondary,
                )
                row.condition?.let { condition ->
                    PixelProgressBar(
                        fraction = condition / 100f,
                        contentDescription = "Condition $condition",
                        heightArtPx = 3,
                    )
                }
                row.note?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
                row.income?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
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

/** The talk box's node and the two sheets' (UI tests). */
const val TALK_TAG = "talk-box"
const val MARKET_SHEET_TAG = "market-sheet"
const val STORE_SHEET_TAG = "store-sheet"

/** The talk box's width in landscape, art px (D-701). */
private const val TALK_WIDTH = 260
