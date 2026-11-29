package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics

/** An item's quality: Normal shows nothing, Silver a plain star (+25 %), Gold a star with a sparkle (+50 %). */
enum class QualityTier { Normal, Silver, Gold }

/** The 8 x 8 star; Gold adds the sparkle pixel at the top right, so the tier reads by shape as well as colour. */
private val StarRows = listOf(
    "...o....",
    "..o#o...",
    "oo###oo.",
    "o#####o.",
    ".o###o..",
    ".o#o#o..",
    ".oo.oo..",
    "........",
)

/** The quality star (D-102): an 8 x 8 corner badge. Normal draws nothing. */
@Composable
fun QualityStar(tier: QualityTier, modifier: Modifier = Modifier) {
    if (tier == QualityTier.Normal) return
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    Canvas(
        modifier
            .size(scale.dp(8))
            .semantics { contentDescription = if (tier == QualityTier.Gold) "Gold quality" else "Silver quality" },
    ) {
        pixels(scale.px(this)) {
            val ink = if (tier == QualityTier.Gold) colors.qualityGold else colors.qualitySilver
            bitmap(StarRows, 0, 0, ink, colors.qualityOutline)
            if (tier == QualityTier.Gold) rect(ink, 7, 0, 1, 1)
        }
    }
}

/**
 * An item slot (D-102): 24 x 24 art px, the 16 x 16 [icon] at 4,4, [quantity] bottom-right with a 1 px outline,
 * the quality star in the top-right corner. Empty when [icon] is null. Selected uses the gold frame. [label] is what
 * TalkBack and VoiceOver read ("Tomato, 12"); [onClick] null makes it a plain display.
 */
@Composable
fun ItemSlot(
    label: String,
    modifier: Modifier = Modifier,
    icon: (@Composable BoxScope.() -> Unit)? = null,
    quantity: Int? = null,
    quality: QualityTier = QualityTier.Normal,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val clickable = if (onClick != null) {
        Modifier
            .hoverable(interactionSource, enabled)
            .clickable(interactionSource, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    ItemSlotVisual(
        look = lookOf(interactionSource, enabled, selected),
        icon = icon,
        quantity = quantity,
        quality = quality,
        modifier = modifier
            .then(clickable)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                this.selected = selected
            },
    )
}

/** The slot as drawn in [look]. */
@Composable
internal fun ItemSlotVisual(
    look: Look,
    icon: (@Composable BoxScope.() -> Unit)?,
    quantity: Int?,
    quality: QualityTier,
    modifier: Modifier = Modifier,
) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    val state = look.state
    val selected = state == ControlState.Selected
    Box(
        modifier
            .size(scale.dp(24))
            .drawBehind {
                pixels(scale.px(this)) {
                    notchedBox(
                        0,
                        0,
                        24,
                        24,
                        fill = when {
                            selected -> colors.selectedFill
                            state == ControlState.Disabled -> colors.buttonFillDisabled
                            else -> colors.insetFill
                        },
                        border = when (state) {
                            ControlState.Selected -> colors.selectedBorder
                            ControlState.Hover, ControlState.Pressed -> colors.panelBorder
                            else -> colors.insetBorder
                        },
                        shade = colors.insetFillShade,
                        shadeTop = if (selected) 0 else 1,
                    )
                    // The gold frame is 2 px: a second ring inside the border.
                    if (selected) {
                        rect(colors.selectedBorder, 1, 1, 22, 1)
                        rect(colors.selectedBorder, 1, 22, 22, 1)
                        rect(colors.selectedBorder, 1, 1, 1, 22)
                        rect(colors.selectedBorder, 22, 1, 1, 22)
                    }
                    if (look.ring) ringOutside(colors.focusRing, 0, 0, 24, 24)
                }
            },
    ) {
        if (icon != null) {
            Box(Modifier.offset(scale.dp(4), scale.dp(4)).size(scale.dp(16)), content = icon)
        }
        QualityStar(quality, Modifier.align(Alignment.TopEnd).offset(x = scale.dp(-1), y = scale.dp(1)))
        if (quantity != null && icon != null) {
            PixelText(
                quantity.toString(),
                Modifier.align(Alignment.BottomEnd).offset(x = scale.dp(-2), y = scale.dp(1)),
                style = CuteTown.type.body,
                color = colors.textOnButton,
                outline = colors.qualityOutline,
                maxLines = 1,
            )
        }
    }
}
