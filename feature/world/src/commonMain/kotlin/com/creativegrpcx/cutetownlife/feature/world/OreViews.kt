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
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/** One good a buyer takes (D-1104): the name and the price a unit, what you have, why not, and **Sell all · ₱N**. */
@Composable
internal fun SellRowView(row: SellRow, buyer: OreBuyer, onAction: (WorldAction) -> Unit) {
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
            PixelText(row.name, Modifier.weight(1f))
            PixelText(row.price)
        }
        PixelText(row.have, style = CuteTown.type.label, color = colors.textSecondary)
        row.why?.let { PixelText(it, style = CuteTown.type.label, color = colors.statusWarning) }
        PixelButton(
            row.button,
            { onAction(WorldAction.SellOre(buyer, row.itemId)) },
            Modifier.fillMaxWidth(),
            enabled = row.enabled,
        )
    }
}

/** Ramon's forge (D-1104), the Smelt tab alone until Upgrade and Make have engine rules:the hours, the rule, coal held, a row per ore, and what is in the furnace. */
@Composable
internal fun SmeltSheetView(sheet: SmeltSheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Ramon the blacksmith",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(SMELT_SHEET_TAG),
    ) {
        PixelText(sheet.hours, style = CuteTown.type.label, color = sheet.tone.color())
        PixelText(sheet.intro)
        sheet.furnace?.let { PixelText(it, style = CuteTown.type.label, color = colors.statusPositive) }
        PixelText(sheet.coal, style = CuteTown.type.label, color = colors.textSecondary)
        if (sheet.rows.isEmpty()) PixelText(sheet.empty, style = CuteTown.type.label, color = colors.textSecondary)
        sheet.rows.forEach { row ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.insetFill)
                    .border(scale.dp(1), colors.insetBorder)
                    .padding(scale.dp(Spacing.Space1)),
                verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
            ) {
                PixelText(row.line, color = if (row.bars > 0) colors.textPrimary else colors.textDisabled)
                row.why?.let { PixelText(it, style = CuteTown.type.label, color = colors.statusWarning) }
                PixelButton(
                    row.button,
                    { onAction(WorldAction.SmeltOre(row.oreId)) },
                    Modifier.fillMaxWidth(),
                    enabled = row.enabled,
                )
            }
        }
    }
}

/** Joel's junkshop (D-1104): the hours, the goods he buys, and where the dearer ones go. */
@Composable
internal fun JunkshopSheetView(sheet: JunkshopSheet, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Junkshop",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(JUNKSHOP_SHEET_TAG),
    ) {
        PixelText(sheet.hours, style = CuteTown.type.label, color = sheet.tone.color())
        if (sheet.rows.isEmpty()) PixelText(sheet.empty, style = CuteTown.type.label, color = colors.textSecondary)
        sheet.rows.forEach { SellRowView(it, OreBuyer.Junkshop, onAction) }
        PixelText(sheet.note, style = CuteTown.type.label, color = colors.textSecondary)
    }
}

/** The Village Fund (D-1104): tabs Sell and Donate, with what the fund holds now. */
@Composable
internal fun FundSheetView(sheet: FundSheet, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Village Fund",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(FUND_SHEET_TAG),
        tabs = {
            PixelTabs(
                FundTab.entries.map { it.label },
                sheet.tab.ordinal,
                { onAction(WorldAction.ChooseFundTab(FundTab.entries[it])) },
            )
        },
    ) {
        PixelText(sheet.inFund)
        when (sheet.tab) {
            FundTab.Sell -> {
                PixelText(sheet.rates, style = CuteTown.type.label, color = colors.textSecondary)
                if (sheet.rows.isEmpty()) {
                    PixelText(sheet.empty, style = CuteTown.type.label, color = colors.textSecondary)
                }
                sheet.rows.forEach { SellRowView(it, OreBuyer.Fund, onAction) }
            }

            FundTab.Donate -> {
                sheet.donate.forEach { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
                PixelButton("Donate", {}, Modifier.fillMaxWidth(), enabled = false)
            }
        }
    }
}

/** The using-ore sheets (UI tests). */
const val SMELT_SHEET_TAG = "smelt-sheet"
const val JUNKSHOP_SHEET_TAG = "junkshop-sheet"
const val FUND_SHEET_TAG = "fund-sheet"
