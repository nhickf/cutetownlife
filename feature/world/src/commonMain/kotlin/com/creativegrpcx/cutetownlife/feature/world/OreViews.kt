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
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.ui.CRAFT_INTRO
import com.creativegrpcx.cutetownlife.core.ui.CRAFT_SECTION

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
        PixelText(row.have, color = colors.textSecondary)
        row.why?.let { PixelText(it, color = colors.statusWarning) }
        PixelButton(
            row.button,
            { onAction(WorldAction.SellOre(buyer, row.itemId)) },
            Modifier.fillMaxWidth(),
            enabled = row.enabled,
        )
    }
}

/**
 * Ramon's forge (D-1104, CTL-900): tabs Smelt · Jewelry. Smelt: the hours, the rule, coal held, a row per ore, and what
 * is in the furnace. Jewelry: the friendship bracelet with **Buy** and **Make** and why either is Disabled.
 */
@Composable
internal fun SmeltSheetView(sheet: SmeltSheet, atlas: Atlas = Atlas.Placeholder, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Ramon the blacksmith",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(SMELT_SHEET_TAG),
        tabs = {
            PixelTabs(
                ForgeTab.entries.map { it.label },
                sheet.tab.ordinal,
                { onAction(WorldAction.ChooseForgeTab(ForgeTab.entries[it])) },
            )
        },
    ) {
        PixelText(sheet.hours, color = sheet.tone.color())
        if (sheet.tab == ForgeTab.Jewelry) {
            sheet.jewelry?.let { JewelryView(it, atlas, onAction) }
            return@AdaptiveSheet
        }
        PixelParagraph(sheet.intro)
        sheet.furnace?.let { PixelText(it, color = colors.statusPositive) }
        PixelText(sheet.coal, color = colors.textSecondary)
        if (sheet.rows.isEmpty()) PixelText(sheet.empty, color = colors.textSecondary)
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
                row.why?.let { PixelText(it, color = colors.statusWarning) }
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

/** The Jewelry tab's bracelet row (CTL-900): picture, name, "In bag N", and the Buy and Make buttons. */
@Composable
private fun JewelryView(jewelry: JewelrySheet, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(JEWELRY_TAG)
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Sprite(atlas, jewelry.sprite, Modifier.size(scale.dp(JEWELRY_PICTURE)))
            PixelText(jewelry.name, Modifier.weight(1f))
            PixelText(jewelry.inBag, Modifier.testTag(JEWELRY_IN_BAG_TAG), color = colors.textSecondary)
        }
        PixelParagraph(jewelry.intro, color = colors.textSecondary)
        jewelry.buy.why?.let { PixelText(it, Modifier.testTag(JEWELRY_BUY_WHY_TAG), color = colors.statusWarning) }
        PixelButton(
            jewelry.buy.label,
            { onAction(WorldAction.BuyBracelet) },
            Modifier.fillMaxWidth().testTag(JEWELRY_BUY_TAG),
            enabled = jewelry.buy.enabled,
        )
        jewelry.make.why?.let { PixelText(it, Modifier.testTag(JEWELRY_MAKE_WHY_TAG), color = colors.statusWarning) }
        PixelButton(
            jewelry.make.label,
            { onAction(WorldAction.MakeBracelet) },
            Modifier.fillMaxWidth().testTag(JEWELRY_MAKE_TAG),
            enabled = jewelry.make.enabled,
        )
        jewelry.rows.forEach { JewelryRowView(it, atlas, onAction) }
        if (jewelry.craft.isNotEmpty()) {
            PixelText(CRAFT_SECTION, Modifier.testTag(CRAFT_HEADING_TAG))
            PixelParagraph(CRAFT_INTRO, color = colors.textSecondary)
            jewelry.craft.forEach { CraftRowView(it, atlas, onAction) }
        }
    }
}

/** A ring or bands row (CTL-904): picture, title, detail, the reason it is Disabled, and its button. */
@Composable
private fun JewelryRowView(row: JewelryRow, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val action = when (row.item) {
        JewelryItem.SimpleRing -> WorldAction.BuyRing(RingTier.SIMPLE)
        JewelryItem.FineRing -> WorldAction.BuyRing(RingTier.FINE)
        JewelryItem.MakeRing -> WorldAction.MakeRing
        JewelryItem.MakeBands -> WorldAction.MakeBands
        JewelryItem.OrderBands -> WorldAction.OrderBands
    }
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("$JEWELRY_ROW_TAG-${row.item.name}")
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Sprite(atlas, row.sprite, Modifier.size(scale.dp(JEWELRY_PICTURE)))
            Column(Modifier.weight(1f)) {
                PixelText(row.title)
                row.detail?.let { PixelText(it, color = colors.textSecondary) }
            }
        }
        row.button.why?.let { PixelText(it, color = colors.statusWarning) }
        PixelButton(
            row.button.label,
            { onAction(action) },
            Modifier.fillMaxWidth().testTag("$JEWELRY_ROW_BUTTON_TAG-${row.item.name}"),
            enabled = row.button.enabled,
        )
    }
}

/** A crafted piece's row (CTL-970): picture, name, line, recipe, detail, what is held, why not, and **Craft**. */
@Composable
private fun CraftRowView(row: CraftRow, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("$CRAFT_ROW_TAG-${row.itemId}")
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Sprite(atlas, row.sprite, Modifier.size(scale.dp(JEWELRY_PICTURE)))
            Column(Modifier.weight(1f)) {
                PixelText(row.name)
                PixelText(row.line, color = colors.textSecondary)
            }
        }
        PixelText(row.recipe)
        PixelText(row.detail, color = colors.textSecondary)
        row.have.forEach { PixelText(it, color = colors.textSecondary) }
        row.button.why?.let { PixelText(it, color = colors.statusWarning) }
        PixelButton(
            row.button.label,
            { onAction(WorldAction.CraftJewelry(row.itemId)) },
            Modifier.fillMaxWidth().testTag("$CRAFT_BUTTON_TAG-${row.itemId}"),
            enabled = row.button.enabled,
        )
    }
}

private const val JEWELRY_PICTURE = 24

/** The Craft section's nodes (UI tests): a row and its button a piece, by item id. */
const val CRAFT_HEADING_TAG = "forge-craft-heading"
const val CRAFT_ROW_TAG = "forge-craft-row"
const val CRAFT_BUTTON_TAG = "forge-craft-button"

/** The Jewelry tab's nodes (UI tests). */
const val JEWELRY_TAG = "forge-jewelry"
const val JEWELRY_ROW_TAG = "forge-jewelry-row"
const val JEWELRY_ROW_BUTTON_TAG = "forge-jewelry-row-button"
const val JEWELRY_IN_BAG_TAG = "forge-jewelry-in-bag"
const val JEWELRY_BUY_TAG = "forge-jewelry-buy"
const val JEWELRY_MAKE_TAG = "forge-jewelry-make"
const val JEWELRY_BUY_WHY_TAG = "forge-jewelry-buy-why"
const val JEWELRY_MAKE_WHY_TAG = "forge-jewelry-make-why"

/** Joel's junkshop (D-1104): the hours, the goods he buys, and where the dearer ones go. */
@Composable
internal fun JunkshopSheetView(sheet: JunkshopSheet, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Junkshop",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(JUNKSHOP_SHEET_TAG),
    ) {
        PixelText(sheet.hours, color = sheet.tone.color())
        if (sheet.rows.isEmpty()) PixelText(sheet.empty, color = colors.textSecondary)
        sheet.rows.forEach { SellRowView(it, OreBuyer.Junkshop, onAction) }
        PixelParagraph(sheet.note, color = colors.textSecondary)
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
                PixelText(sheet.rates, color = colors.textSecondary)
                if (sheet.rows.isEmpty()) {
                    PixelText(sheet.empty, color = colors.textSecondary)
                }
                sheet.rows.forEach { SellRowView(it, OreBuyer.Fund, onAction) }
            }

            FundTab.Donate -> DonatePart(sheet.donate, onAction)
        }
    }
}

/** The using-ore sheets (UI tests). */
const val SMELT_SHEET_TAG = "smelt-sheet"
const val JUNKSHOP_SHEET_TAG = "junkshop-sheet"
const val FUND_SHEET_TAG = "fund-sheet"
