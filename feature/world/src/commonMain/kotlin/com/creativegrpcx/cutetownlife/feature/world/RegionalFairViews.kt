package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.FairCategory

/** The town board's Regional fair row (CTL-999): when and where, the entries' status, a category each with Enter. */
@Composable
internal fun ColumnScope.FairRowView(fair: FairRowUi, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(FAIR_ROW_TAG)
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        PixelText(fair.title)
        PixelText(fair.whenLine, color = colors.textSecondary)
        PixelText(fair.status, Modifier.testTag(FAIR_STATUS_TAG), color = colors.textSecondary)
        fair.categories.forEach { row ->
            Row(
                Modifier.fillMaxWidth().testTag(fairCategoryTag(row.category.name)),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    PixelText(row.title)
                    PixelText(row.entry, color = colors.textSecondary)
                    row.yours?.let { PixelText(it, color = colors.textSecondary) }
                    row.preview?.let { PixelText(it, Modifier.testTag(fairPreviewTag(row.category.name))) }
                    row.parts?.let { PixelText(it, color = colors.textSecondary) }
                    row.blocked?.let {
                        PixelText(it, Modifier.testTag(fairBlockedTag(row.category.name)), color = colors.statusWarning)
                    }
                }
                PixelButton(
                    row.enter,
                    {
                        // CTL-1029: the best stall enters at once; the other categories open their sheet.
                        val action = if (row.category == FairCategory.STALL) {
                            WorldAction.EnterFairStall
                        } else {
                            WorldAction.OpenFairEntry(row.category)
                        }
                        onAction(action)
                    },
                    Modifier.testTag(fairEnterTag(row.category.name)),
                    enabled = row.canEnter,
                )
            }
        }
    }
}

/** The entry sheet (CTL-999) inside the town board: the rule, the bag's rows, the status and **Enter**. */
@Composable
internal fun ColumnScope.FairEntryView(sheet: FairEntrySheetUi, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    Column(
        Modifier.fillMaxWidth().testTag(FAIR_ENTRY_TAG),
        verticalArrangement = Arrangement.spacedBy(CuteTown.scale.dp(Spacing.Space1)),
    ) {
        PixelText(sheet.title, style = CuteTown.type.title)
        PixelParagraph(sheet.rule)
        PixelText(sheet.note, color = colors.textSecondary)
        sheet.entered?.let { PixelText(it, Modifier.testTag(FAIR_ENTERED_TAG), color = colors.statusPositive) }
        sheet.emptyLine?.let { PixelText(it, color = colors.textSecondary) }
        if (sheet.entered == null) {
            sheet.rows.forEach { row ->
                ContestRowView(row, enabled = sheet.status == null) {
                    onAction(WorldAction.SelectFairEntry(row.itemId, row.quality))
                }
            }
            sheet.animals.forEach { row ->
                FairAnimalRowView(row, enabled = sheet.status == null) {
                    onAction(WorldAction.SelectFairAnimal(row.id))
                }
            }
        }
        sheet.status?.let { PixelText(it, Modifier.testTag(FAIR_ENTRY_STATUS_TAG), color = colors.statusWarning) }
        PixelButton(
            sheet.enter,
            { onAction(WorldAction.EnterFair) },
            Modifier.fillMaxWidth().testTag(FAIR_ENTRY_ENTER_TAG),
            enabled = sheet.canEnter,
        )
        PixelButton(
            FAIR_ENTRY_BACK,
            { onAction(WorldAction.CloseTownBoard) },
            Modifier.fillMaxWidth().testTag(FAIR_ENTRY_BACK_TAG),
        )
    }
}

/** A grown animal on the prize animal's picker (CTL-1029): name, hearts, the score's parts and the score. */
@Composable
private fun FairAnimalRowView(row: FairAnimalRowUi, enabled: Boolean, onSelect: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (row.selected) colors.selectedFill else colors.insetFill)
            .border(scale.dp(1), if (row.selected) colors.selectedBorder else colors.insetBorder)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .semantics(mergeDescendants = true) {
                contentDescription = "${row.name}, ${row.parts}, score ${row.score}"
                this.selected = row.selected
            }
            .padding(scale.dp(Spacing.Space1))
            .testTag(fairAnimalTag(row.id)),
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            PixelText(row.name)
            PixelText(row.parts, color = colors.textSecondary)
        }
        Hearts(row.hearts)
        PixelText("Score ${row.score}", color = colors.textSecondary)
    }
}

/**
 * The results card (CTL-999) after the fair's night: each category's ranking (the village's row marked), the won or
 * lost line, the winner's reputation and plaque lines. A tap or **OK** closes it.
 */
@Composable
internal fun FairResultsPanel(card: FairResultsCardUi, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(FAIR_RESULTS_WIDTH)).testTag(FAIR_RESULTS_TAG).clickable(onClick = onDismiss),
        padding = Spacing.Space3,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            PixelText(card.title, style = CuteTown.type.title)
            card.categories.forEach { category ->
                Column(
                    Modifier.fillMaxWidth().testTag(fairResultTag(category.category.name)),
                    verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
                ) {
                    PixelText(category.title)
                    category.rows.forEach { row ->
                        Row(
                            Modifier.fillMaxWidth()
                                .background(if (row.home) colors.selectedFill else Color.Transparent)
                                .padding(vertical = scale.dp(1)),
                            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                        ) {
                            PixelText(ordinal(row.place), Modifier.widthIn(min = scale.dp(PLACE_WIDTH)))
                            Column(Modifier.weight(1f)) {
                                PixelText(row.name)
                                row.detail?.let { PixelText(it, color = colors.textSecondary) }
                            }
                            PixelText("${row.score}")
                        }
                    }
                    PixelParagraph(
                        category.line,
                        color = if (category.won) colors.statusPositive else colors.textSecondary,
                    )
                }
            }
            card.reputation?.let { PixelText(it, color = colors.statusPositive) }
            card.plaque?.let { PixelParagraph(it, Modifier.testTag(FAIR_PLAQUE_TAG), color = colors.statusPositive) }
            PixelButton(
                "OK",
                onDismiss,
                Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)).testTag(FAIR_RESULTS_OK_TAG),
            )
        }
    }
}

internal const val FAIR_ENTRY_BACK = "Back"
private const val FAIR_RESULTS_WIDTH = 210
private const val PLACE_WIDTH = 16

/** Nodes for UI tests. */
const val FAIR_ROW_TAG = "fair-row"
const val FAIR_STATUS_TAG = "fair-status"
const val FAIR_ENTRY_TAG = "fair-entry"
const val FAIR_ENTERED_TAG = "fair-entered"
const val FAIR_ENTRY_STATUS_TAG = "fair-entry-status"
const val FAIR_ENTRY_ENTER_TAG = "fair-entry-enter"
const val FAIR_ENTRY_BACK_TAG = "fair-entry-back"
const val FAIR_RESULTS_TAG = "fair-results"
const val FAIR_RESULTS_OK_TAG = "fair-results-ok"
const val FAIR_PLAQUE_TAG = "fair-plaque"

fun fairCategoryTag(category: String) = "fair-category-$category"

fun fairEnterTag(category: String) = "fair-enter-$category"

fun fairResultTag(category: String) = "fair-result-$category"

fun fairPreviewTag(category: String) = "fair-preview-$category"

fun fairBlockedTag(category: String) = "fair-blocked-$category"

fun fairAnimalTag(id: Int) = "fair-animal-$id"
