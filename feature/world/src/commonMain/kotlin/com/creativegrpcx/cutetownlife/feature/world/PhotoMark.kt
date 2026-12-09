package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.render.decodePng
import com.creativegrpcx.cutetownlife.core.render.encodePng
import com.creativegrpcx.cutetownlife.core.ui.MARK_TEXT

// The Mark (CTL-954, D-1203): a small "Cute Town Life" in the bottom-right corner of a saved or shared copy. The album's
// own file is never changed.

/** The mark's width as a share of the photo's. */
private const val MARK_WIDTH_PERCENT = 24

/** The margin from the corner, as a share of the photo's width (per mille). */
private const val MARK_MARGIN_PERMILLE = 20

/** The shadow's offset is the photo's width over this, at least one pixel. */
private const val SHADOW_DIVISOR = 400f

/**
 * [png] with [MARK_TEXT] drawn small in the bottom-right corner, in [style] (the type scale's text) scaled to a
 * quarter of the photo's width, cream on a dark wood shadow so it reads on any picture; null when [png] can't be decoded
 * or encoded.
 */
internal fun markedPng(png: ByteArray, measurer: TextMeasurer, style: TextStyle): ByteArray? {
    val source = decodePng(png) ?: return null
    val out = ImageBitmap(source.width, source.height)
    val canvas = Canvas(out)
    val layout = measurer.measure(MARK_TEXT, style)
    val k = (source.width * MARK_WIDTH_PERCENT / 100f) / layout.size.width.coerceAtLeast(1)
    val margin = source.width * MARK_MARGIN_PERMILLE / 1_000f
    val width = layout.size.width * k
    val height = layout.size.height * k
    CanvasDrawScope().draw(
        Density(1f),
        LayoutDirection.Ltr,
        canvas,
        Size(source.width.toFloat(), source.height.toFloat()),
    ) {
        drawImage(
            source,
            IntOffset.Zero,
            IntSize(source.width, source.height),
            IntOffset.Zero,
            IntSize(source.width, source.height),
            filterQuality = FilterQuality.None,
        )
        val at = Offset(source.width - margin - width, source.height - margin - height)
        scale(k, k, pivot = Offset.Zero) {
            val step = (source.width / SHADOW_DIVISOR).coerceAtLeast(1f) / k
            val shadow = Offset(step, step)
            drawText(layout, Primitives.Wood900, topLeft = at / k + shadow)
            drawText(layout, Primitives.Cream100, topLeft = at / k)
        }
    }
    return encodePng(out)
}
