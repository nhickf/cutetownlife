package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle

/**
 * Text in the pixel style: [style] (the theme's panel text by default, CTL-874) in [color]. With [outline], a 1 art
 * px outline in that colour is drawn under the text (button labels, quantities on slots). Styles marked uppercase in
 * the type scale (label) are upper-cased here.
 */
@Composable
fun PixelText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = CuteTown.type.text,
    color: Color = CuteTown.colors.textPrimary,
    outline: Color? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    val shown = if (style == CuteTown.type.label) text.uppercase() else text
    val unit = CuteTown.scale.px(LocalDensity.current)
    Box(modifier) {
        if (outline != null) {
            // Twice the art pixel: a stroke is centred on the glyph edge, so 1 art px shows outside it.
            BasicText(
                shown,
                Modifier.clearAndSetSemantics { },
                style = style.copy(color = outline, drawStyle = Stroke(width = 2f * unit)),
                maxLines = maxLines,
            )
        }
        BasicText(shown, style = style.copy(color = color), maxLines = maxLines)
    }
}

/**
 * Long rules text (CTL-874): a shop's rules, a villager's line, a card's notes. The panel text size with the
 * paragraph's line spacing, at most ScaleTokens.MAX_LINE_ART_PX wide so a line stays easy to follow.
 */
@Composable
fun PixelParagraph(text: String, modifier: Modifier = Modifier, color: Color = CuteTown.colors.textPrimary) {
    PixelText(
        text,
        modifier.widthIn(max = CuteTown.scale.dp(ScaleTokens.MAX_LINE_ART_PX)),
        style = CuteTown.type.paragraph,
        color = color,
    )
}

/**
 * This style at [factor] (0 < factor ≤ 1) of its size and line height: a HUD label shrunk to fit a fixed shape, such
 * as the round context button (CTL-875). Never for panel text, which stays at the type scale's tokens (CTL-874).
 */
fun TextStyle.shrunkTo(factor: Float): TextStyle {
    require(factor > 0f && factor <= 1f) { "a label only shrinks: factor $factor" }
    return copy(fontSize = fontSize * factor, lineHeight = lineHeight * factor)
}
