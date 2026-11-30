package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.PriceTier
import com.creativegrpcx.cutetownlife.core.designsystem.PriceTierChips
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.HaggleAnswer
import com.creativegrpcx.cutetownlife.core.sim.Tier

private fun Tier.chip(): PriceTier = PriceTier.entries[ordinal]

private fun PriceTier.tier(): Tier = Tier.entries[ordinal]

/**
 * The stall sheet (D-105's stall part): the buyer wave, what is on display and how it sells so far, your board
 * orders (D-404), then the bag's goods (tap to select), the quantity up to the day's room, Cheap / Fair / Premium
 * with the day's price, Stock, and Tend to wait for a haggler.
 */
@Composable
internal fun StallSheetView(sheet: StallSheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Your stall",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(STALL_SHEET_TAG),
    ) {
        PixelText(sheet.wave, style = CuteTown.type.label, color = colors.statusInfo)
        sheet.blocked?.let { PixelText(it, style = CuteTown.type.label, color = colors.statusDanger) }
        if (sheet.onDisplay.isEmpty()) {
            PixelText("Nothing on display yet.", style = CuteTown.type.label, color = colors.textSecondary)
        }
        sheet.onDisplay.forEach { row ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelText("${row.name} · ${row.tier.label}", Modifier.weight(1f))
                PixelText(row.line, style = CuteTown.type.label, color = colors.textSecondary)
            }
        }
        sheet.boardOrders.forEach { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
        PixelText("From your bag", style = CuteTown.type.title)
        if (sheet.goods.isEmpty()) {
            PixelText("Nothing in the bag the village buys.", style = CuteTown.type.label, color = colors.textSecondary)
        }
        sheet.goods.forEach { row ->
            val selected = row.itemId == sheet.selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (selected) colors.selectedFill else colors.insetFill)
                    .border(scale.dp(1), if (selected) colors.selectedBorder else colors.insetBorder)
                    .clickable(enabled = row.enabled, role = Role.RadioButton) {
                        onAction(WorldAction.SelectStallGood(row.itemId))
                    }
                    .semantics(mergeDescendants = true) {
                        contentDescription = listOfNotNull(row.name, row.have, row.why).joinToString(", ")
                        this.selected = selected
                    }
                    .padding(scale.dp(Spacing.Space1)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val text = if (row.enabled) colors.textPrimary else colors.textDisabled
                Column(Modifier.weight(1f)) {
                    PixelText(row.name, color = text)
                    PixelText(
                        row.why ?: row.have,
                        style = CuteTown.type.label,
                        color = if (row.why != null) colors.statusWarning else colors.textSecondary,
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PriceTierChips(sheet.tier.chip(), { onAction(WorldAction.ChooseTier(it.tier())) })
            sheet.prices[sheet.tier]?.let { PixelText("${sheet.tier.label}: $it today", style = CuteTown.type.label) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                QuantityStepper(
                    value = sheet.quantity.toInt(),
                    onValueChange = { onAction(WorldAction.SetStallQuantity(it.toLong())) },
                    min = 1,
                    max = sheet.maxQuantity.coerceIn(1, Int.MAX_VALUE.toLong()).toInt(),
                    label = "Quantity",
                    enabled = sheet.canStock && sheet.maxQuantity > 0,
                )
                PixelButton(
                    "Stock",
                    { onAction(WorldAction.StockStall) },
                    Modifier.weight(1f).padding(start = scale.dp(Spacing.Space2)),
                    enabled = sheet.canStock,
                )
            }
            PixelText(sheet.cost, style = CuteTown.type.label, color = colors.textSecondary)
            PixelText(sheet.tendLine, style = CuteTown.type.label, color = colors.textSecondary)
            PixelButton("Tend", { onAction(WorldAction.TendStall) }, Modifier.fillMaxWidth(), enabled = sheet.canTend)
        }
    }
}

/**
 * A haggler at the stall (Design Review N2): their offer against the tier price, then **Accept**, **Counter** at the
 * midpoint (with its chance) and **Decline**. The caller centres it; walking waits until it is answered.
 */
@Composable
internal fun HagglePrompt(haggle: HaggleUi, onAnswer: (HaggleAnswer) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    PixelPanel(modifier.widthIn(max = scale.dp(HAGGLE_WIDTH)).testTag(HAGGLE_TAG), padding = Spacing.Space3) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            PixelText("A shopper haggles", style = CuteTown.type.title)
            PixelText("\"Would you take ${haggle.offer} for the ${haggle.item}?\"")
            PixelText(
                "${haggle.tier.label} price ${haggle.tierPrice}. Counter at ${haggle.counter}: " +
                    "${haggle.counterChance}% they agree, else they leave.",
                style = CuteTown.type.label,
                color = CuteTown.colors.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                PixelButton("Accept", { onAnswer(HaggleAnswer.ACCEPT) }, Modifier.weight(1f))
                PixelButton("Counter", { onAnswer(HaggleAnswer.COUNTER) }, Modifier.weight(1f))
                PixelButton("Decline", { onAnswer(HaggleAnswer.DECLINE) }, Modifier.weight(1f))
            }
        }
    }
}

/** The stall sheet's node and the haggle prompt's (UI tests). */
const val STALL_SHEET_TAG = "stall-sheet"
const val HAGGLE_TAG = "haggle-prompt"

/** The haggle prompt's width at most, art px. */
private const val HAGGLE_WIDTH = 220
