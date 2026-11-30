package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role

/**
 * A row of tabs (D-102). The selected tab joins the panel below (draw the row over the panel's top edge: it
 * overlaps by 1 px) and has a gold top line. Tabs in [disabled] can't be chosen. Each tab reads as a tab.
 */
@Composable
fun PixelTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    disabled: Set<Int> = emptySet(),
) {
    Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(CuteTown.scale.dp(1))) {
        labels.forEachIndexed { index, label ->
            val interaction = remember { MutableInteractionSource() }
            val enabled = index !in disabled
            val selected = index == selectedIndex
            TabVisual(
                label = label,
                look = lookOf(interaction, enabled, selected),
                modifier = Modifier
                    .hoverable(interaction, enabled)
                    .selectable(
                        selected = selected,
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        role = Role.Tab,
                        onClick = { if (!selected) onSelect(index) },
                    ),
            )
        }
    }
}

/** One tab as drawn in [look]. */
@Composable
internal fun TabVisual(label: String, look: Look, modifier: Modifier = Modifier) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    val state = look.state
    val selected = state == ControlState.Selected
    Box(
        modifier
            .defaultMinSize(minHeight = scale.dp(ScaleTokens.MIN_TOUCH_ART_PX))
            .drawBehind {
                pixels(scale.px(this)) {
                    val fill = when (state) {
                        ControlState.Selected -> colors.panelFill
                        ControlState.Pressed -> colors.buttonFillPressed
                        ControlState.Disabled -> colors.buttonFillDisabled
                        ControlState.Hover -> colors.buttonFillHover
                        else -> colors.panelFillShade
                    }
                    // Open at the bottom: the border runs down the sides only, so a selected tab joins the panel.
                    rect(colors.panelBorder, 1, 0, width - 2, 1)
                    rect(colors.panelBorder, 0, 1, 1, height - 1)
                    rect(colors.panelBorder, width - 1, 1, 1, height - 1)
                    rect(fill, 1, 1, width - 2, height - 1)
                    if (selected) {
                        rect(colors.selectedBorder, 1, 1, width - 2, 1)
                    } else {
                        rect(colors.panelBorder, 0, height - 1, width, 1)
                    }
                    if (look.ring) ringOutside(colors.focusRing, 0, 0, width, height)
                }
            }
            .padding(horizontal = scale.dp(Spacing.Space2), vertical = scale.dp(Spacing.Space1)),
        contentAlignment = Alignment.Center,
    ) {
        // A hovered tab sits on the button's hover fill, so its label is a button's: cream with the dark outline
        // (text/secondary on Dusk's hover fill doesn't read).
        val hover = state == ControlState.Hover
        PixelText(
            label,
            style = CuteTown.type.label,
            color = when (state) {
                ControlState.Disabled -> colors.textDisabled
                ControlState.Selected -> colors.textPrimary
                ControlState.Hover -> colors.textOnButton
                else -> colors.textSecondary
            },
            outline = if (hover) colors.textOnButtonOutline else null,
            maxLines = 1,
        )
    }
}
