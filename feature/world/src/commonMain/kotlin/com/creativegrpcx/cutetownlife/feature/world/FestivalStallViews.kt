package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.ConfirmDialog
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.PriceTier
import com.creativegrpcx.cutetownlife.core.designsystem.PriceTierChips
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterFacing
import com.creativegrpcx.cutetownlife.core.render.CharacterPose
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.characterSprites
import com.creativegrpcx.cutetownlife.core.render.prepare
import com.creativegrpcx.cutetownlife.core.sim.Tier

/**
 * Your festival stall's sheet (CTL-927, D-904; the stall sheet's layout, CTL-604): the hours, what is on display with
 * **Take back**, then the bag's goods (the festival's own tagged "Festival goods sell more"), the quantity, Cheap /
 * Fair / Premium with the day's price, and **Stock**.
 */
@Composable
internal fun FestivalStallSheetView(sheet: FestivalStallSheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = sheet.title,
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(FESTIVAL_STALL_SHEET_TAG),
    ) {
        PixelText(sheet.hours, color = colors.statusInfo)
        sheet.blocked?.let { PixelText(it, color = colors.statusDanger) }
        if (sheet.onDisplay.isEmpty()) {
            PixelText("Nothing on display yet.", color = colors.textSecondary)
        }
        sheet.onDisplay.forEach { row ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    PixelText("${row.name} · ${row.tier.label}")
                    PixelText(row.line, color = colors.textSecondary)
                }
                PixelButton("Take back", { onAction(WorldAction.TakeBackFestivalGood(row.itemId)) })
            }
        }
        PixelText("From your bag", style = CuteTown.type.title)
        if (sheet.goods.isEmpty()) {
            PixelText("Nothing in the bag the festival buys.", color = colors.textSecondary)
        }
        sheet.goods.forEach { row ->
            val selected = row.itemId == sheet.selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (selected) colors.selectedFill else colors.insetFill)
                    .border(scale.dp(1), if (selected) colors.selectedBorder else colors.insetBorder)
                    .clickable(enabled = row.enabled, role = Role.RadioButton) {
                        onAction(WorldAction.SelectFestivalGood(row.itemId))
                    }
                    .semantics(mergeDescendants = true) {
                        contentDescription =
                            listOfNotNull(row.name, row.have, OWN_GOODS_TAG.takeIf { row.own }, row.why)
                                .joinToString(", ")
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
                        color = if (row.why != null) colors.statusWarning else colors.textSecondary,
                    )
                    if (row.own) PixelText(OWN_GOODS_TAG, color = colors.statusPositive)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PriceTierChips(
                PriceTier.entries[sheet.tier.ordinal],
                { onAction(WorldAction.ChooseFestivalTier(Tier.entries[it.ordinal])) },
            )
            sheet.prices[sheet.tier]?.let { PixelText("${sheet.tier.label}: $it today") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                QuantityStepper(
                    value = sheet.quantity.toInt(),
                    onValueChange = { onAction(WorldAction.SetFestivalQuantity(it.toLong())) },
                    min = 1,
                    max = sheet.maxQuantity.coerceIn(1, Int.MAX_VALUE.toLong()).toInt(),
                    label = "Quantity",
                    enabled = sheet.canStock && sheet.maxQuantity > 0,
                )
                PixelButton(
                    "Stock",
                    { onAction(WorldAction.StockFestivalStall) },
                    Modifier.weight(1f).padding(start = scale.dp(Spacing.Space2)),
                    enabled = sheet.canStock,
                )
            }
            PixelText(sheet.cost, color = colors.textSecondary)
        }
    }
}

/** The rent confirm (CTL-927): "Rent this stall for ₱150? Unsold goods come home tonight." */
@Composable
internal fun RentStallDialog(ask: RentStallUi, onAction: (WorldAction) -> Unit) {
    ConfirmDialog(
        title = "Rent a festival stall",
        message = ask.message,
        confirmLabel = ask.confirm,
        onConfirm = { onAction(WorldAction.ConfirmRentStall(rent = true)) },
        onDismiss = { onAction(WorldAction.ConfirmRentStall(rent = false)) },
        dismissLabel = "Not now",
        danger = false,
    )
}

/**
 * The NPC vendors at the festival stalls nobody rented (CTL-927, D-904) as actors: a still idle frame facing down,
 * each in a neighbour's look ([neighbourLook] of its id, prepared once).
 */
@Composable
internal fun festivalVendorActors(vendors: List<FestivalVendorUi>, atlas: Atlas): List<MapSprite> {
    val looks = remember(atlas, vendors.map { it.id }) {
        vendors.associate { it.id to atlas.prepare(neighbourLook(atlas, it.id, it.slot)) }
    }
    return vendors.flatMap { vendor ->
        val look = looks[vendor.id] ?: return@flatMap emptyList()
        characterSprites(
            -FESTIVAL_VENDOR_SPRITE_BASE - vendor.slot,
            "Festival vendor",
            look,
            CharacterPose.Idle,
            CharacterFacing.Down,
            vendor.at,
        )
    }
}

/** The festival vendors' sprite ids start here and go down, clear of the neighbours' (-1000 down) and the marks'. */
private const val FESTIVAL_VENDOR_SPRITE_BASE = 1700

/** The festival stall sheet's node (UI tests). */
const val FESTIVAL_STALL_SHEET_TAG = "festival-stall-sheet"
