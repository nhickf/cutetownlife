package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QualityStar
import com.creativegrpcx.cutetownlife.core.designsystem.QualityTier
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.Quality

/**
 * The timing bar of the cast under way, in Compose state (a per-frame value): the [bite] once the wait is over, the
 * marker's [position] (0..1, one pass), and [done] once Reel in, Auto or the end of the pass sent the cast.
 */
internal class TimingBarState {
    var bite by mutableStateOf(false)
    var position by mutableFloatStateOf(0f)
    var done by mutableStateOf(false)

    /** Reel in now: the score at the marker, once, and only after the bite (a tap before it does nothing). */
    fun reelIn(): Int? {
        if (!bite || done) return null
        done = true
        return timingScore(position)
    }
}

/**
 * The timing panel under the clock (D-1101): "Waiting for a bite…" at the spot, then "Bite!", the bar (the marker
 * sliding, the gold zone in the middle) and **Reel in**; **Auto** lands it at normal quality. A miss still lands it.
 */
@Composable
internal fun CastPanel(
    casting: CastingUi,
    bar: TimingBarState,
    onReel: () -> Unit,
    onAuto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(modifier.width(scale.dp(CAST_PANEL_WIDTH)).testTag(CAST_PANEL_TAG), padding = Spacing.Space2) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            if (bar.bite) {
                PixelText("Bite!", style = CuteTown.type.title, color = colors.statusWarning)
            } else {
                PixelText("${casting.place}: waiting for a bite…")
            }
            if (casting.bait) PixelText(casting.baitLine, style = CuteTown.type.label, color = colors.textSecondary)
            TimingBar(bar.position.takeIf { bar.bite }, casting.perfectScore)
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                PixelButton("Reel in", onReel, Modifier.weight(1f), enabled = bar.bite && !bar.done)
                PixelButton("Auto", onAuto, Modifier.weight(1f), enabled = !bar.done)
            }
        }
    }
}

/**
 * The D-902 timing bar: the track, the good zone, the gold zone ([perfectScore] and up) in the middle, and the marker
 * at [position] (none before the bite).
 */
@Composable
private fun TimingBar(position: Float?, perfectScore: Int) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Canvas(Modifier.fillMaxWidth().height(scale.dp(BAR_HEIGHT))) {
        val unit = size.height / BAR_HEIGHT
        drawRect(colors.panelBorder)
        drawRect(colors.gaugeTrack, Offset(unit, unit), Size(size.width - 2 * unit, size.height - 2 * unit))
        fun zone(score: Int, color: Color) {
            // The positions scoring [score] or more: |position - 0.5| <= (100 - score) / 200.
            val half = (100 - score) / 200f * size.width
            drawRect(color, Offset(size.width / 2 - half, unit), Size(2 * half, size.height - 2 * unit))
        }
        zone(GOOD_SCORE, colors.gaugeMid)
        zone(perfectScore, colors.qualityGold)
        if (position != null) {
            val x = position.coerceIn(0f, 1f) * (size.width - 2 * unit)
            drawRect(colors.textPrimary, Offset(x, 0f), Size(2 * unit, size.height))
        }
    }
}

/**
 * The catch card (D-1101) over the dimmed world, never a full screen: the title, the fish with its quality star, kg
 * and quality in words, the Fishing XP, the bag count and the freshness line, then **Cast again**. A tap elsewhere
 * closes it.
 */
@Composable
internal fun CatchCardView(card: CatchCard, onCastAgain: () -> Unit, onClose: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.overlayScrim)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        PixelPanel(Modifier.widthIn(max = scale.dp(CARD_WIDTH)).testTag(CATCH_CARD_TAG), padding = Spacing.Space3) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                PixelText(card.title, style = CuteTown.type.title)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText(card.name, Modifier.weight(1f))
                    QualityStar(card.quality.tier())
                }
                PixelText("${card.kg} · ${card.qualityLine}", style = CuteTown.type.label)
                PixelText(card.xp, style = CuteTown.type.label, color = colors.statusPositive)
                PixelText(card.bag, style = CuteTown.type.label, color = colors.textSecondary)
                PixelText(card.keeps, style = CuteTown.type.label, color = colors.textSecondary)
                PixelButton("Cast again", onCastAgain, Modifier.fillMaxWidth())
            }
        }
    }
}

private fun Quality.tier(): QualityTier = when (this) {
    Quality.NORMAL -> QualityTier.Normal
    Quality.SILVER -> QualityTier.Silver
    Quality.GOLD -> QualityTier.Gold
}

/** The crab traps' sheet (D-1101): what is owned, set and waiting, then **Set trap** and **Collect**. */
@Composable
internal fun TrapsSheetView(sheet: TrapsSheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Crab traps",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(TRAPS_SHEET_TAG),
    ) {
        sheet.lines.forEach { PixelText(it, style = CuteTown.type.label) }
        PixelText(sheet.cost, style = CuteTown.type.label, color = colors.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            PixelButton(
                sheet.setLabel,
                { onAction(WorldAction.SetTrap) },
                Modifier.weight(1f),
                enabled = sheet.canSet,
            )
            PixelButton(
                "Collect",
                { onAction(WorldAction.CollectTraps) },
                Modifier.weight(1f),
                enabled = sheet.canCollect,
            )
        }
    }
}

/** The timing panel's, the catch card's and the traps sheet's nodes (UI tests). */
const val CAST_PANEL_TAG = "cast-panel"
const val CATCH_CARD_TAG = "catch-card"
const val TRAPS_SHEET_TAG = "traps-sheet"

/** How long the bobber floats before the bite, and one pass of the marker, ms (feel numbers, not rules). */
internal const val BITE_WAIT_MS = 1_200L
internal const val BAR_PASS_MS = 1_400L

/** The bar's good zone, drawn only: the engine tells a perfect cast from any other, nothing in between. */
private const val GOOD_SCORE = 60
private const val BAR_HEIGHT = 8
private const val CAST_PANEL_WIDTH = 140
private const val CARD_WIDTH = 200
