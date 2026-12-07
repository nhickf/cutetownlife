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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * A row of two or more pixel chips with exactly one selected (CTL-815: Off / On, Normal / Large, UI scale). The chips
 * share the row's width; give it `fillMaxWidth()` to stretch it. Tab moves between chips on desktop, Enter or Space
 * picks one, and a hovered or focused chip gets the usual ring. Each chip reads as a radio button with its selected
 * state; [contentDescription] names the group. With [enabled] false none can be picked.
 */
@Composable
fun <T> SegmentedChoice(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val scale = CuteTown.scale
    val groupModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }
    Row(
        groupModifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        options.forEach { option ->
            val interaction = remember { MutableInteractionSource() }
            val isSelected = option == selected
            val text = label(option)
            SegmentVisual(
                text = text,
                look = lookOf(interaction, enabled, isSelected),
                modifier = Modifier
                    .weight(1f)
                    .hoverable(interaction, enabled)
                    .selectable(
                        selected = isSelected,
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { if (!isSelected) onSelect(option) },
                    )
                    .semantics { this.contentDescription = text },
            )
        }
    }
}

/** One chip as drawn in [look]. */
@Composable
internal fun SegmentVisual(text: String, look: Look, modifier: Modifier = Modifier) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    val state = look.state
    val ink = if (state == ControlState.Disabled) colors.textDisabled else colors.textPrimary
    Box(
        modifier
            .defaultMinSize(minHeight = scale.dp(ScaleTokens.MIN_TOUCH_ART_PX))
            .drawBehind {
                pixels(scale.px(this)) {
                    notchedBox(
                        0,
                        0,
                        width,
                        height,
                        fill = when (state) {
                            ControlState.Selected -> colors.selectedFill
                            ControlState.Disabled -> colors.buttonFillDisabled
                            else -> colors.insetFill
                        },
                        border = when (state) {
                            ControlState.Selected -> colors.selectedBorder
                            ControlState.Hover, ControlState.Pressed -> colors.panelBorder
                            else -> colors.insetBorder
                        },
                    )
                    if (look.ring) ringOutside(colors.focusRing, 0, 0, width, height)
                }
            }
            .padding(horizontal = scale.dp(Spacing.Space1), vertical = scale.dp(Spacing.Space1)),
        contentAlignment = Alignment.Center,
    ) {
        PixelText(text, style = CuteTown.type.body, color = ink, maxLines = 1)
    }
}
