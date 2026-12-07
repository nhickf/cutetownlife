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

/** The stall's price tiers; [marks] peso signs show the tier without colour. */
enum class PriceTier(val label: String, val marks: Int) {
    Cheap("Cheap", 1),
    Fair("Fair", 2),
    Premium("Premium", 3),
}

/**
 * The price-tier chips (D-102): Cheap, Fair, Premium, one choice at a time. Tiers in [disabled] can't be chosen.
 * Tab moves between chips on desktop and Enter or Space picks one; each chip reads as a radio button.
 */
@Composable
fun PriceTierChips(
    selected: PriceTier,
    onSelect: (PriceTier) -> Unit,
    modifier: Modifier = Modifier,
    disabled: Set<PriceTier> = emptySet(),
) {
    Row(
        modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(CuteTown.scale.dp(Spacing.Space1)),
    ) {
        PriceTier.entries.forEach { tier ->
            val interaction = remember { MutableInteractionSource() }
            val enabled = tier !in disabled
            val isSelected = tier == selected
            PriceChipVisual(
                tier = tier,
                look = lookOf(interaction, enabled, isSelected),
                modifier = Modifier
                    .hoverable(interaction, enabled)
                    .selectable(
                        selected = isSelected,
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { if (!isSelected) onSelect(tier) },
                    )
                    .semantics { contentDescription = "${tier.label} price" },
            )
        }
    }
}

/** One chip as drawn in [look]. */
@Composable
internal fun PriceChipVisual(tier: PriceTier, look: Look, modifier: Modifier = Modifier) {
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            repeat(tier.marks) { PesoGlyph(color = ink) }
            PixelText(
                tier.label,
                Modifier.padding(start = scale.dp(1)),
                style = CuteTown.type.body,
                color = ink,
                maxLines = 1,
            )
        }
    }
}
