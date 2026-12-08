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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite

/**
 * The cooperative's animals and feed counter (CTL-707, CTL-808): the hours line under the tabs **Animals · Feed ·
 * Bait · Treats**. Animals: the permit row and a Buy row per animal (or "Butchers keep animals"); Feed: the price, the corn
 * line, the kg stepper, the total and **Buy**; Bait: the tin from the atlas when it has one, the name, the price,
 * the stepper, the total and **Buy**.
 */
@Composable
internal fun CoopSheetView(sheet: CoopSheet, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    AdaptiveSheet(
        title = "Animals and feed",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(COOP_SHEET_TAG),
        tabs = {
            PixelTabs(
                CoopTab.entries.map { it.label },
                sheet.tab.ordinal,
                { onAction(WorldAction.ChooseCoopTab(CoopTab.entries[it])) },
            )
        },
    ) {
        PixelText(sheet.hours, color = sheet.tone.color())
        when (sheet.tab) {
            CoopTab.Animals -> CoopAnimalsTab(sheet.animals, sheet.canBuy, onAction)

            CoopTab.Feed -> CoopFeedTab(sheet.feed, sheet.canBuy, onAction)

            CoopTab.Bait -> {
                CoopBaitTab(sheet.bait, sheet.canBuy, atlas, onAction)
                CoopTreatsRows(sheet.treats, sheet.bait.cost, sheet.canBuy, atlas, onAction)
            }
        }
    }
}

/** A bordered row on a counter's sheet. */
@Composable
private fun CoopRow(description: String, content: @Composable () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) { content() }
}

@Composable
private fun CoopAnimalsTab(animals: CoopAnimals, canBuy: Boolean, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    animals.note?.let { PixelText(it, color = colors.textSecondary) }
    animals.permit?.let { permit ->
        CoopRow("${permit.title} ${permit.price} ${permit.note.orEmpty()}") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelText(permit.title, Modifier.weight(1f))
                if (!permit.held) PixelText(permit.price)
            }
            permit.note?.let { PixelText(it, color = colors.textSecondary) }
            if (!permit.held) {
                PixelButton(
                    "Buy permit",
                    { onAction(WorldAction.BuyLivestockPermit) },
                    Modifier.fillMaxWidth(),
                    enabled = canBuy,
                )
            }
        }
    }
    animals.animals.forEach { row ->
        CoopRow("${row.name}, ${row.price}, ${row.room}") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelText(row.name, Modifier.weight(1f))
                PixelText(row.price)
            }
            PixelText(row.room, color = colors.textSecondary)
            row.needs?.let { PixelText(it, color = colors.statusWarning) }
            PixelButton("Buy", { onAction(WorldAction.BuyAnimal(row.kind)) }, Modifier.fillMaxWidth(), enabled = canBuy)
        }
    }
}

@Composable
private fun CoopFeedTab(feed: CoopFeed, canBuy: Boolean, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    CoopRow("${feed.price}, ${feed.has}") {
        PixelText(feed.price)
        feed.discount?.let { PixelText(it, color = colors.statusPositive) }
        PixelText(feed.has, color = colors.textSecondary)
        PixelText(feed.corn, color = colors.textSecondary)
    }
    BuyControls(feed.quantity, feed.maxQuantity, feed.total, feed.cost, canBuy, WorldAction.BuyFeed, onAction)
}

@Composable
private fun CoopBaitTab(bait: CoopBait, canBuy: Boolean, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.selectedFill)
            .border(scale.dp(1), colors.selectedBorder)
            .semantics(mergeDescendants = true) {
                contentDescription = "${bait.name}, ${bait.price}, ${bait.has}"
            }
            .padding(scale.dp(Spacing.Space1)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        if (bait.icon in atlas.sprites) Sprite(atlas, bait.icon, Modifier.size(scale.dp(BAIT_ICON_SIZE)))
        Column(Modifier.weight(1f)) {
            PixelText(bait.name)
            PixelText(bait.has, color = colors.textSecondary)
        }
        PixelText(bait.price)
    }
    BuyControls(bait.quantity, bait.maxQuantity, bait.total, bait.cost, canBuy, WorldAction.BuyBait, onAction)
}

/** The pet treat row and its own stepper under the bait (CTL-908): the treat's picture, price, what the bag has. */
@Composable
private fun CoopTreatsRows(
    treats: CoopTreats,
    cost: String,
    canBuy: Boolean,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier.testTag(COOP_TREATS_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.selectedFill)
                .border(scale.dp(1), colors.selectedBorder)
                .semantics(mergeDescendants = true) {
                    contentDescription = "${treats.name}, ${treats.price}, ${treats.has}"
                }
                .padding(scale.dp(Spacing.Space1)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            if (treats.icon in atlas.sprites) Sprite(atlas, treats.icon, Modifier.size(scale.dp(BAIT_ICON_SIZE)))
            Column(Modifier.weight(1f)) {
                PixelText(treats.name)
                PixelText(treats.has, color = colors.textSecondary)
            }
            PixelText(treats.price)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            QuantityStepper(
                value = treats.quantity.toInt(),
                onValueChange = { onAction(WorldAction.SetTreatAmount(it.toLong())) },
                min = 1,
                max = treats.maxQuantity.coerceIn(1, Int.MAX_VALUE.toLong()).toInt(),
                label = "Pet treats",
                enabled = canBuy,
            )
            PixelText("Total ${treats.total}", Modifier.weight(1f).padding(start = scale.dp(Spacing.Space2)))
        }
        PixelText(cost, color = colors.textSecondary)
        PixelButton(
            "Buy",
            { onAction(WorldAction.BuyPetTreat) },
            Modifier.fillMaxWidth().testTag(COOP_TREATS_BUY_TAG),
            enabled = canBuy,
        )
    }
}

/** The quantity stepper, the total, the cost line and **Buy** (the Feed and Bait tabs). */
@Composable
private fun BuyControls(
    quantity: Long,
    maxQuantity: Long,
    total: String,
    cost: String,
    canBuy: Boolean,
    buy: WorldAction,
    onAction: (WorldAction) -> Unit,
) {
    val scale = CuteTown.scale
    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            QuantityStepper(
                value = quantity.toInt(),
                onValueChange = { onAction(WorldAction.SetQuantity(it.toLong())) },
                min = 1,
                max = maxQuantity.coerceIn(1, Int.MAX_VALUE.toLong()).toInt(),
                label = "Quantity",
                enabled = canBuy,
            )
            PixelText("Total $total", Modifier.weight(1f).padding(start = scale.dp(Spacing.Space2)))
        }
        PixelText(cost, color = CuteTown.colors.textSecondary)
        PixelButton("Buy", { onAction(buy) }, Modifier.fillMaxWidth(), enabled = canBuy)
    }
}

/** The bait tin's size on the sheet, in art px (D-1101: 16 x 16). */
private const val BAIT_ICON_SIZE = 16

/** The cooperative counter's sheet node (UI tests). */
const val COOP_SHEET_TAG = "coop-sheet"
const val COOP_TREATS_TAG = "coop-treats"
const val COOP_TREATS_BUY_TAG = "coop-treats-buy"
