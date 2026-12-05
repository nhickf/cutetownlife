package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/**
 * The coop's or pen's sheet (CTL-808, D-203): a row per animal (name, age, fed today, five hearts), what the place
 * needs a day, the feed held, the coop's "Eggs come in overnight", and **Feed all** pinned at the bottom (Disabled
 * with its reason when the engine would refuse).
 */
@Composable
internal fun AnimalsSheetView(sheet: AnimalsSheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = sheet.title,
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(ANIMALS_SHEET_TAG),
        // D-1704's edit 2: Feed all is the one pinned action, in view however many animals scroll above it.
        footer = {
            sheet.feedAllBlocked?.let {
                PixelText(it.detail, style = CuteTown.type.label, color = colors.statusWarning)
            }
            PixelText(sheet.feedAllCost, style = CuteTown.type.label, color = colors.textSecondary)
            PixelButton(
                if (sheet.feedAllBlocked == null) "Feed all" else "Feed all · ${sheet.feedAllBlocked.label}",
                { onAction(WorldAction.FeedAll) },
                Modifier.fillMaxWidth().testTag(FEED_ALL_TAG),
                enabled = sheet.feedAllBlocked == null,
            )
        },
    ) {
        sheet.disease?.let { DiseaseCardView(it) }
        sheet.empty?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
        sheet.rows.forEach { row ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.insetFill)
                    .border(scale.dp(1), colors.insetBorder)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${row.name}, ${row.age}, ${row.fedLine}, ${row.hearts} of 5 hearts"
                    }
                    .padding(scale.dp(Spacing.Space1)),
                verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText(row.name, Modifier.weight(1f))
                    Hearts(row.hearts)
                }
                PixelText(row.age, style = CuteTown.type.label, color = colors.textSecondary)
                row.readyIn?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
                PixelText(
                    row.fedLine,
                    style = CuteTown.type.label,
                    color = if (row.fed) colors.statusPositive else colors.statusWarning,
                )
                row.butcher?.let { deal ->
                    DealButton(deal, Modifier.testTag("$BUTCHER_TAG-${row.id}")) {
                        onAction(WorldAction.ButcherAnimal(row.id))
                    }
                }
                row.sellLive?.let { deal ->
                    DealButton(deal, Modifier.testTag("$SELL_LIVE_TAG-${row.id}")) {
                        onAction(WorldAction.SellAnimalLive(row.id))
                    }
                }
            }
        }
        sheet.needs?.let { PixelText(it) }
        PixelText(sheet.feedHeld, style = CuteTown.type.label, color = colors.textSecondary)
        sheet.note?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
    }
}

/** Five hearts, [filled] of them lit: small squares from the theme's colours (no heart glyph in the pixel fonts). */
@Composable
private fun Hearts(filled: Int) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(1))) {
        repeat(5) { index ->
            val colour = if (index < filled) colors.statusDanger else colors.insetBorder
            Box(Modifier.size(scale.dp(HEART_SIZE)).background(colour))
        }
    }
}

/**
 * A grown animal's deal (CTL-809): the yield or price and its cost above the button, the button Disabled with the
 * engine's reason ("Sell live · Not until Dry 20") when it would be refused, the reason's detail under it.
 */
@Composable
private fun DealButton(deal: AnimalDeal, modifier: Modifier, onClick: () -> Unit) {
    val colors = CuteTown.colors
    PixelButton(
        if (deal.blocked == null) deal.label else "${deal.label.substringBefore(" · ")} · ${deal.blocked.label}",
        onClick,
        modifier.fillMaxWidth(),
        enabled = deal.blocked == null,
    )
    PixelText(
        deal.blocked?.detail ?: deal.cost,
        style = CuteTown.type.label,
        color = if (deal.blocked != null) colors.statusWarning else colors.textSecondary,
    )
}

/** The swine fever (or bird flu) card (D-203, D-1704's edit 3): the title in danger, then its lines. */
@Composable
private fun DiseaseCardView(card: DiseaseCard) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .border(scale.dp(1), colors.statusDanger)
            .semantics(mergeDescendants = true) {
                contentDescription = "${card.title}. ${card.lines.joinToString(". ")}"
            }
            .testTag(DISEASE_CARD_TAG)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        PixelText(card.title, color = colors.statusDanger)
        card.lines.forEach { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
    }
}

/** A heart's size in art px. */
private const val HEART_SIZE = 6

/** The coop's and pen's sheet node (UI tests). */
const val ANIMALS_SHEET_TAG = "animals-sheet"

/** The animals sheet's Feed all button (UI tests). */
const val FEED_ALL_TAG = "feed-all"

/** A row's Butcher button, `butcher-<animal id>` (UI tests). */
const val BUTCHER_TAG = "butcher"

/** A row's Sell live button, `sell-live-<animal id>` (UI tests). */
const val SELL_LIVE_TAG = "sell-live"

/** The swine fever (bird flu) card on the animals sheet (UI tests). */
const val DISEASE_CARD_TAG = "disease-card"
