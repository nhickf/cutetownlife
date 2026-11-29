package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * A button (D-102): at least 24 art px high (the touch minimum). Default has a 2 px lip; Pressed drops it and moves
 * the label 1 px down. Cream label with a 1 px dark outline. Enter and Space press it on desktop; the label is what
 * TalkBack and VoiceOver read unless [contentDescription] says more. [labelColor] replaces the cream label (Delete's
 * `status/danger` in the D-201 confirm dialog).
 */
@Composable
fun PixelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
    labelColor: Color? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    ButtonVisual(
        text = text,
        look = lookOf(interactionSource, enabled),
        labelColor = labelColor,
        modifier = modifier
            .hoverable(interactionSource, enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
    )
}

/** The button as drawn in [look]; the catalog shows each state through this. */
@Composable
internal fun ButtonVisual(text: String, look: Look, modifier: Modifier = Modifier, labelColor: Color? = null) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    val state = look.state
    val pressed = state == ControlState.Pressed
    val fill = when (state) {
        ControlState.Pressed -> colors.buttonFillPressed
        ControlState.Disabled -> colors.buttonFillDisabled
        ControlState.Hover -> colors.buttonFillHover
        else -> colors.buttonFill
    }
    val lip = if (pressed || state == ControlState.Disabled) 0 else 2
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
                        fill = fill,
                        border = colors.buttonBorder,
                        shade = colors.buttonFillPressed,
                        shadeBottom = lip,
                    )
                    if (look.ring) ringOutside(colors.focusRing, 0, 0, width, height)
                }
            }
            .padding(horizontal = scale.dp(Spacing.Space2), vertical = scale.dp(Spacing.Space1)),
        contentAlignment = Alignment.Center,
    ) {
        PixelText(
            text,
            Modifier.offset(y = scale.dp(if (pressed) 0 else -1)),
            style = CuteTown.type.body,
            color = if (state == ControlState.Disabled) colors.textDisabled else labelColor ?: colors.textOnButton,
            outline = if (state == ControlState.Disabled) null else colors.textOnButtonOutline,
            maxLines = 1,
        )
    }
}
