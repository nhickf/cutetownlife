package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas

/** Test tag of a good's row on the Market board's Prices (its item id). */
internal fun marketRowTag(itemId: String) = "phone:market-app:row:$itemId"

/** Test tag of the locked forecast row. */
internal const val MARKET_FORECAST_TAG = "phone:market-app:forecast"

/** Test tag of the large chart of the selected good. */
internal const val MARKET_CHART_TAG = "phone:market-app:chart"

/** Test tag of an order card on the Orders tab (its order id). */
internal fun marketOrderTag(orderId: Int) = "phone:market-app:order:$orderId"

private const val SMALL_CHART_WIDTH = 30
private const val SMALL_CHART_HEIGHT = 12
private const val LARGE_CHART_HEIGHT = 70

/**
 * The Market board app (CTL-825, D-302) in its sheet: tabs **Prices · Orders**. Prices: a row per good (today's
 * price, a 7-bar chart, the change), the locked forecast; a tap opens the good's large chart, with Back to the list.
 * Orders: the board's orders, read only. [layout] forces one sheet layout, for the headless screenshots.
 */
@Composable
internal fun PhoneMarketSheetView(
    market: PhoneMarket,
    layout: SheetLayout? = null,
    atlas: Atlas? = null,
    onAction: (WorldAction) -> Unit,
) {
    AdaptiveSheet(
        title = "Market board",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(PHONE_SHEET_TAG),
        layout = layout,
        tabs = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelButton("Back", { onAction(WorldAction.PhoneBackToHome) }, contentDescription = "Back")
                PixelTabs(
                    PhoneMarketTab.entries.map { it.label },
                    market.tab.ordinal,
                    { onAction(WorldAction.SelectMarketTab(PhoneMarketTab.entries[it])) },
                )
            }
        },
    ) {
        PhoneMarketView(market, onAction, atlas)
    }
}

/** The app's content: what the [market] model says, from a pure model (the screenshots draw it directly). */
@Composable
internal fun PhoneMarketView(market: PhoneMarket, onAction: (WorldAction) -> Unit, atlas: Atlas? = null) {
    when (market.tab) {
        PhoneMarketTab.Prices -> {
            val selected = market.selected
            if (selected != null) {
                LargeChart(selected, onAction)
            } else {
                PricesList(market, onAction)
            }
        }

        PhoneMarketTab.Orders -> OrdersList(market)

        PhoneMarketTab.Requests -> market.requests?.let { requests ->
            RequestList(requests.open, requests.openEmpty, atlas, onAction)
            if (requests.mine.isNotEmpty()) {
                PixelText("Taken by you", style = CuteTown.type.label, color = CuteTown.colors.textSecondary)
                RequestList(requests.mine, null, atlas, onAction)
            }
            market.footer?.let {
                PixelText(it, style = CuteTown.type.label, color = CuteTown.colors.textSecondary)
            }
        }
    }
}

@Composable
private fun PricesList(market: PhoneMarket, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    market.rows.forEach { row ->
        Row(
            Modifier
                .fillMaxWidth()
                .testTag(marketRowTag(row.itemId))
                .clickable(onClickLabel = "${row.name} chart", role = Role.Button) {
                    onAction(WorldAction.SelectMarketGood(row.itemId))
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = "${row.name} ${row.price}" + row.change?.let { ", $it" }.orEmpty()
                }
                .padding(vertical = scale.dp(1)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            PixelText(row.name, Modifier.weight(1f), maxLines = 1)
            BarChart(row.bars, Modifier.width(scale.dp(SMALL_CHART_WIDTH)).height(scale.dp(SMALL_CHART_HEIGHT)))
            PixelText(row.price)
            PixelText(
                row.change.orEmpty(),
                Modifier.width(scale.dp(CHANGE_WIDTH)),
                style = CuteTown.type.label.copy(textAlign = TextAlign.End),
                color = row.move.color(),
            )
        }
    }
    market.forecast?.let { forecast ->
        Row(
            Modifier
                .fillMaxWidth()
                .testTag(MARKET_FORECAST_TAG)
                .background(colors.insetFillShade)
                .border(scale.dp(1), colors.insetBorder)
                .semantics(mergeDescendants = true) { contentDescription = "${forecast.title}, ${forecast.note}" }
                .padding(scale.dp(Spacing.Space1)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelText(forecast.title, Modifier.weight(1f), color = colors.textDisabled)
            LockGlyph(colors.textDisabled)
            PixelText(
                forecast.note,
                Modifier.padding(start = scale.dp(2)),
                style = CuteTown.type.label,
                color = colors.textDisabled,
            )
        }
    }
}

@Composable
private fun LargeChart(row: PriceRow, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier.fillMaxWidth().testTag(MARKET_CHART_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelButton("Back to prices", { onAction(WorldAction.SelectMarketGood(null)) })
            PixelText(row.name, Modifier.weight(1f).padding(start = scale.dp(Spacing.Space1)))
            PixelText(row.price)
            PixelText(
                row.change.orEmpty(),
                Modifier.padding(start = scale.dp(Spacing.Space1)),
                style = CuteTown.type.label,
                color = row.move.color(),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(scale.dp(2)),
            verticalAlignment = Alignment.Bottom,
        ) {
            row.bars.forEach { bar ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    PixelText(
                        bar.price,
                        style = CuteTown.type.label.copy(textAlign = TextAlign.Center),
                        color = if (bar.today) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                    )
                    Box(
                        Modifier.fillMaxWidth().height(scale.dp(LARGE_CHART_HEIGHT)),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Bar(bar, Modifier.fillMaxWidth().fillMaxHeight(bar.height / 100f))
                    }
                    PixelText(
                        bar.label,
                        style = CuteTown.type.label.copy(textAlign = TextAlign.Center),
                        color = if (bar.today) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                    )
                    PixelText(
                        bar.date,
                        style = CuteTown.type.label.copy(textAlign = TextAlign.Center),
                        color = colors.textDisabled,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun OrdersList(market: PhoneMarket) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    market.orders.forEach { card ->
        Column(
            Modifier
                .fillMaxWidth()
                .testTag(marketOrderTag(card.orderId))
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
        }
    }
    market.empty?.let { PixelText(it, color = colors.textSecondary) }
    market.footer?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
}

/** A row of bars, the tallest filling the height; today's bar in its tone. */
@Composable
private fun BarChart(bars: List<PriceBar>, modifier: Modifier) {
    val scale = CuteTown.scale
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(scale.dp(1)), verticalAlignment = Alignment.Bottom) {
        bars.forEach { bar ->
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                Bar(bar, Modifier.fillMaxWidth().fillMaxHeight(bar.height / 100f))
            }
        }
    }
}

@Composable
private fun Bar(bar: PriceBar, modifier: Modifier) {
    Box(modifier.background(bar.tone.color()))
}

@Composable
private fun BarTone.color(): Color = when (this) {
    BarTone.Up -> CuteTown.colors.statusPositive
    BarTone.Down -> CuteTown.colors.statusDanger
    BarTone.Plain -> CuteTown.colors.insetBorder
}

@Composable
private fun PriceMove.color(): Color = when (this) {
    PriceMove.Up -> CuteTown.colors.statusPositive
    PriceMove.Down -> CuteTown.colors.statusDanger
    PriceMove.Flat -> CuteTown.colors.textSecondary
}

private const val CHANGE_WIDTH = 24

/** A small padlock for the locked forecast. */
@Composable
private fun LockGlyph(color: Color) {
    Glyph(LOCK, color)
}

private val LOCK = listOf(
    "..###..",
    ".#...#.",
    ".#...#.",
    "#######",
    "###.###",
    "###.###",
    "#######",
)
