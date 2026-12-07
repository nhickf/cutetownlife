package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CharacterPortrait
import com.creativegrpcx.cutetownlife.core.render.prepare

/**
 * Grandma Pilar's tip (D-106's overlay): her portrait, the lines, "1 of 4", Skip tutorial and Next (Got it on the
 * day's last). It doesn't stop the world: you can walk while reading.
 */
@Composable
internal fun TipPanel(tip: TipUi, atlas: Atlas, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val pilar = remember(atlas) { atlas.prepare(CharacterLook.named(atlas, PILAR_LOOK) ?: CharacterLook(emptyList())) }
    PixelPanel(modifier.widthIn(max = scale.dp(TIP_WIDTH)).testTag(TIP_TAG), padding = Spacing.Space2) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelPanel(style = PanelStyle.Inset) {
                    CharacterPortrait(atlas, pilar, Modifier.size(scale.dp(TIP_PORTRAIT)))
                }
                PixelText("Grandma Pilar", Modifier.weight(1f))
                PixelText("${tip.index} of ${tip.count}", style = CuteTown.type.label, color = colors.textSecondary)
            }
            tip.lines.forEach { PixelText(it) }
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelButton("Skip tutorial", { onAction(WorldAction.SkipTutorial) })
                Spacer(Modifier.weight(1f))
                PixelButton(if (tip.last) "Got it" else "Next", { onAction(WorldAction.NextTip) })
            }
        }
    }
}

/** The HUD's goal chip under the clock: "Goals 1/3"; a tap opens the goals panel. */
@Composable
internal fun GoalChip(goals: GoalsUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    PixelPanel(
        modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${goals.chip}: Grandma Pilar's goals" },
        padding = Spacing.Space1,
    ) {
        PixelText(goals.chip, style = CuteTown.type.label)
    }
}

/** The first-season goals (D-106): each goal with its progress bar, and the gift at the end. */
@Composable
internal fun GoalsSheet(goals: GoalsUi, onDismiss: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(title = "Grandma Pilar's goals", onDismiss = onDismiss) {
        PixelText("For your first season", color = colors.textSecondary)
        goals.rows.forEach { row ->
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(2))) {
                Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                    PixelText(row.label, Modifier.weight(1f))
                    PixelText(
                        if (row.complete) "Done" else row.progress,
                        color = if (row.complete) colors.statusPositive else colors.textSecondary,
                    )
                }
                PixelProgressBar(row.fraction, contentDescription = "${row.label}: ${row.progress}")
            }
        }
        PixelText(goals.gift, color = colors.textSecondary)
        PixelButton("Close", onDismiss)
    }
}

/** The tip's node (UI tests). */
const val TIP_TAG = "tutorial-tip"

internal const val PILAR_LOOK = "pilar"
private const val TIP_WIDTH = 220
internal const val TIP_PORTRAIT = 24
