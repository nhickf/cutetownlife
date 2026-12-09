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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.GaugeLevel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.ui.pesos

/** The running project's card (CTL-933): name, what it opens, the progress line and the bar. */
@Composable
internal fun ProjectCardView(card: ProjectCardUi) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(PROJECT_CARD_TAG)
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText(card.name, Modifier.weight(1f))
            PixelText(card.opens, color = colors.textSecondary)
        }
        PixelText(card.progress, color = if (card.building) colors.statusPositive else colors.textPrimary)
        PixelProgressBar(
            card.percent / 100f,
            "${card.name}: ${card.progress}",
            Modifier.fillMaxWidth(),
            level = GaugeLevel.High,
        )
    }
}

/**
 * The Fund sheet's Donate tab (CTL-933): the project card, the amount (−/+100, ₱500, ₱1,000, All missing), **Donate ·
 * ₱N** (Disabled with the engine's reason), a row per stone and gravel in the bag, and what a gift earns.
 */
@Composable
internal fun DonatePart(donate: DonateUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier.fillMaxWidth().testTag(DONATE_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        donate.card?.let { ProjectCardView(it) }
        donate.empty?.let { PixelParagraph(it, color = colors.textSecondary) }
        if (donate.card != null && !donate.card.building) {
            val canPick = donate.max > 0
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(scale.dp(2)),
            ) {
                PixelButton(
                    "-$DONATE_STEP",
                    { onAction(WorldAction.SetDonateAmount((donate.amount - DONATE_STEP).coerceAtLeast(DONATE_STEP))) },
                    enabled = canPick && donate.amount > DONATE_STEP,
                    contentDescription = "Less",
                )
                PixelText(
                    pesos(donate.amount),
                    Modifier.weight(1f).padding(horizontal = scale.dp(Spacing.Space1)).testTag(DONATE_AMOUNT_TAG),
                )
                PixelButton(
                    "+$DONATE_STEP",
                    { onAction(WorldAction.SetDonateAmount(donate.amount + DONATE_STEP)) },
                    enabled = canPick && donate.amount < donate.max,
                    contentDescription = "More",
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                DONATE_QUICK.forEach { DonateChip(pesos(it), it, donate.amount == it, canPick, onAction) }
                DonateChip(DONATE_ALL, donate.max, donate.amount == donate.max, canPick, onAction)
            }
        }
        donate.why?.let { PixelText(it, Modifier.testTag(DONATE_WHY_TAG), color = colors.statusWarning) }
        PixelButton(
            donate.button,
            { onAction(WorldAction.DonateMoney) },
            Modifier.fillMaxWidth().testTag(DONATE_BUTTON_TAG),
            enabled = donate.enabled,
        )
        donate.goods.forEach { row ->
            row.why?.let { PixelText(it, color = colors.statusWarning) }
            PixelButton(
                row.label,
                { onAction(WorldAction.DonateGoods(row.itemId)) },
                Modifier.fillMaxWidth().testTag("$DONATE_GOODS_TAG-${row.itemId}"),
                enabled = row.enabled,
            )
        }
        PixelParagraph(donate.note, color = colors.textSecondary)
    }
}

/** "All missing": the chip that gives what the project still needs (capped by cash). */
internal const val DONATE_ALL = "All missing"

@Composable
private fun DonateChip(
    label: String,
    amount: Long,
    selected: Boolean,
    enabled: Boolean,
    onAction: (WorldAction) -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Row(
        Modifier
            .background(if (selected && enabled) colors.selectedFill else colors.insetFill)
            .border(scale.dp(1), if (selected && enabled) colors.selectedBorder else colors.insetBorder)
            .semantics { contentDescription = label }
            .clickable(enabled = enabled, role = Role.Button) { onAction(WorldAction.SetDonateAmount(amount)) }
            .padding(horizontal = scale.dp(Spacing.Space2), vertical = scale.dp(Spacing.Space1)),
    ) {
        PixelText(label, color = if (enabled) colors.textPrimary else colors.textDisabled)
    }
}

/**
 * The chief desk's project sheet (CTL-933): the running project's card and its top donors (yours marked), then **Next
 * up** (cost after inflation, residents, what it opens) and **Built**.
 */
@Composable
internal fun ProjectSheetView(sheet: ProjectSheetUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Town projects",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(PROJECT_SHEET_TAG),
    ) {
        sheet.card?.let { ProjectCardView(it) }
        sheet.empty?.let { PixelParagraph(it, color = colors.textSecondary) }
        if (sheet.donors.isNotEmpty()) {
            PixelText("Top donors", color = colors.textSecondary)
            sheet.donors.forEach { d ->
                Row(Modifier.fillMaxWidth()) {
                    PixelText(
                        d.name,
                        Modifier.weight(1f),
                        color = if (d.you) colors.statusPositive else colors.textPrimary,
                    )
                    PixelText(d.pesos)
                }
            }
        }
        if (sheet.nextUp.isNotEmpty()) {
            PixelText("Next up", color = colors.textSecondary)
            sheet.nextUp.forEach { row ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .testTag("$PROJECT_NEXT_TAG-${row.project.name}")
                        .background(colors.insetFill)
                        .border(scale.dp(1), colors.insetBorder)
                        .padding(scale.dp(Spacing.Space1)),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelText(row.name, Modifier.weight(1f))
                        PixelText(row.cost)
                    }
                    PixelText(
                        listOfNotNull(row.opens, row.residents).joinToString(" · "),
                        color = colors.textSecondary,
                    )
                }
            }
        }
        if (sheet.built.isNotEmpty()) {
            PixelText("Built", color = colors.textSecondary)
            sheet.built.forEach { PixelText(it) }
        }
    }
}

/** The chief desk's **Projects** button, above the context button beside Permits (CTL-933). */
@Composable
internal fun ProjectsButton(onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    PixelButton(PROJECTS_BUTTON, { onAction(WorldAction.OpenProjects) }, modifier.testTag(PROJECTS_BUTTON_TAG))
}

/** The town projects' nodes (UI tests). */
const val PROJECT_CARD_TAG = "project-card"
const val PROJECT_SHEET_TAG = "project-sheet"
const val PROJECT_NEXT_TAG = "project-next"
const val PROJECTS_BUTTON_TAG = "projects-button"
const val DONATE_TAG = "fund-donate"
const val DONATE_AMOUNT_TAG = "fund-donate-amount"
const val DONATE_WHY_TAG = "fund-donate-why"
const val DONATE_BUTTON_TAG = "fund-donate-button"
const val DONATE_GOODS_TAG = "fund-donate-goods"
