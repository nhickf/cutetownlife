package com.creativegrpcx.cutetownlife.feature.world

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
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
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
                PixelText("${tip.index} of ${tip.count}", color = colors.textSecondary)
            }
            tip.lines.forEach { PixelParagraph(it) }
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

/** The tip's node (UI tests). */
const val TIP_TAG = "tutorial-tip"

internal const val PILAR_LOOK = "pilar"
private const val TIP_WIDTH = 220
internal const val TIP_PORTRAIT = 24
