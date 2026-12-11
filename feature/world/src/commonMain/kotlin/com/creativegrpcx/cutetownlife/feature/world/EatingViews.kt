package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.creativegrpcx.cutetownlife.core.designsystem.QualityStar
import com.creativegrpcx.cutetownlife.core.designsystem.QualityTier
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Quality

/**
 * Mel's menu (D-1301): the hours line, the meals count, one row per dish (its stamina and price; tap to select), then
 * **Eat here · ₱N** (or why not) and **Take away**.
 */
@Composable
internal fun EaterySheetView(sheet: EaterySheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Mel's eatery",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(EATERY_SHEET_TAG),
    ) {
        PixelText(sheet.hours, color = sheet.tone.color())
        PixelText(sheet.meals, color = colors.textSecondary)
        sheet.rows.forEach { row ->
            ChoiceRow(
                selected = row.itemId == sheet.selected,
                description = "${row.name}, ${row.stamina}, ${row.price}",
                onClick = { onAction(WorldAction.SelectMeal(row.itemId)) },
            ) {
                Column(Modifier.weight(1f)) {
                    PixelText(row.name)
                    PixelText(row.stamina, color = colors.textSecondary)
                }
                PixelText(row.price)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            sheet.eatHereWhy?.let { PixelText(it, color = colors.statusWarning) }
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelButton(
                    sheet.eatHere,
                    { onAction(WorldAction.OrderMeal(eatHere = true)) },
                    Modifier.weight(1f),
                    enabled = sheet.canEatHere,
                )
                PixelButton(
                    sheet.takeAway,
                    { onAction(WorldAction.OrderMeal(eatHere = false)) },
                    Modifier.weight(1f),
                    enabled = sheet.canTakeAway,
                )
            }
        }
    }
}

/**
 * The bag (D-1301): the Food tab (the meals count, the food held with its stamina, then **Eat**, disabled with "Stamina
 * is full") and the Skills tab (CTL-811, D-204: [skills], the skills panel). Other tabs come with their tickets.
 */
@Composable
internal fun BagSheetView(
    sheet: BagSheet,
    skills: SkillsPanel?,
    atlas: Atlas = Atlas.Placeholder,
    vehicle: VehiclePanel? = null,
    onAction: (WorldAction) -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Bag",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(BAG_SHEET_TAG),
        tabs = {
            PixelTabs(
                BagTab.entries.map { it.label },
                sheet.tab.ordinal,
                { onAction(WorldAction.ChooseBagTab(BagTab.entries[it])) },
            )
        },
    ) {
        if (sheet.tab == BagTab.Skills && skills != null) {
            SkillsContent(skills, onAction)
            return@AdaptiveSheet
        }
        if (sheet.tab == BagTab.Vehicle && vehicle != null) {
            VehicleContent(vehicle, onAction)
            return@AdaptiveSheet
        }
        PixelText(sheet.meals, color = colors.textSecondary)
        sheet.empty?.let { PixelText(it, color = colors.textSecondary) }
        sheet.rows.forEach { row ->
            val quality = if (row.quality == Quality.NORMAL) "" else "${row.quality.name.lowercase()} "
            ChoiceRow(
                selected = row.itemId == sheet.selected && row.quality == sheet.selectedQuality,
                description = "${row.name}, $quality${row.count}, ${row.stamina}",
                onClick = { onAction(WorldAction.SelectFood(row.itemId, row.quality)) },
            ) {
                (dishSprite(row.itemId) ?: snackSprite(row.itemId))?.let { FurnitureIcon(atlas, it) }
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                        PixelText(row.name)
                        QualityStar(row.quality.tier())
                    }
                    PixelText(row.stamina, color = colors.textSecondary)
                }
                PixelText(row.count)
            }
        }
        if (sheet.rows.isNotEmpty() && sheet.eatShown) {
            PixelButton(sheet.eat, { onAction(WorldAction.EatFood) }, Modifier.fillMaxWidth(), enabled = sheet.canEat)
        }
    }
}

private fun Quality.tier(): QualityTier = when (this) {
    Quality.NORMAL -> QualityTier.Normal
    Quality.SILVER -> QualityTier.Silver
    Quality.GOLD -> QualityTier.Gold
}

/** A selectable row as on the market sheet (D-104): inset, or highlighted while [selected]. */
@Composable
internal fun ChoiceRow(
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) colors.selectedFill else colors.insetFill)
            .border(scale.dp(1), if (selected) colors.selectedBorder else colors.insetBorder)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                this.selected = selected
            }
            .padding(scale.dp(Spacing.Space1)),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** The eatery's and the bag's sheet nodes (UI tests). */
const val EATERY_SHEET_TAG = "eatery-sheet"
const val BAG_SHEET_TAG = "bag-sheet"
