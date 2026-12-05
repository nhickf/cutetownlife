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
                PixelText(
                    row.fedLine,
                    style = CuteTown.type.label,
                    color = if (row.fed) colors.statusPositive else colors.statusWarning,
                )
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

/** A heart's size in art px. */
private const val HEART_SIZE = 6

/** The coop's and pen's sheet node (UI tests). */
const val ANIMALS_SHEET_TAG = "animals-sheet"

/** The animals sheet's Feed all button (UI tests). */
const val FEED_ALL_TAG = "feed-all"
