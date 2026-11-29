package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.floor

/** Draws in art pixels: every call is in whole art px, scaled by [unit] screen pixels per art pixel. */
internal class PixelPainter(private val scope: DrawScope, val unit: Float) {
    /** The drawing area in whole art pixels. */
    val width: Int = floor(scope.size.width / unit).toInt()
    val height: Int = floor(scope.size.height / unit).toInt()

    fun rect(color: Color, x: Int, y: Int, w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        scope.drawRect(color, Offset(x * unit, y * unit), Size(w * unit, h * unit))
    }

    /**
     * A box with notched 1 px corners: [border] around, [fill] inside. [shadeTop] / [shadeBottom] rows inside the
     * border take [shade] (Panel: 2 bottom rows, Inset: 1 top row).
     */
    fun notchedBox(
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        fill: Color,
        border: Color,
        shade: Color = fill,
        shadeTop: Int = 0,
        shadeBottom: Int = 0,
    ) {
        if (w < 3 || h < 3) return
        rect(border, x + 1, y, w - 2, 1)
        rect(border, x + 1, y + h - 1, w - 2, 1)
        rect(border, x, y + 1, 1, h - 2)
        rect(border, x + w - 1, y + 1, 1, h - 2)
        rect(fill, x + 1, y + 1, w - 2, h - 2)
        rect(shade, x + 1, y + 1, w - 2, shadeTop)
        rect(shade, x + 1, y + h - 1 - shadeBottom, w - 2, shadeBottom)
    }

    /** A 1 px frame just outside the box (the desktop focus ring), notched like the box. */
    fun ringOutside(color: Color, x: Int, y: Int, w: Int, h: Int) {
        rect(color, x, y - 1, w, 1)
        rect(color, x, y + h, w, 1)
        rect(color, x - 1, y, 1, h)
        rect(color, x + w, y, 1, h)
    }

    /** A small bitmap: one string per row, '#' is [ink], 'o' is [outline], anything else is clear. */
    fun bitmap(rows: List<String>, x: Int, y: Int, ink: Color, outline: Color = ink) {
        rows.forEachIndexed { dy, row ->
            row.forEachIndexed { dx, c ->
                when (c) {
                    '#' -> rect(ink, x + dx, y + dy, 1, 1)
                    'o' -> rect(outline, x + dx, y + dy, 1, 1)
                }
            }
        }
    }
}

/** Runs [block] with a painter in art pixels at [unit] screen pixels per art pixel. */
internal fun DrawScope.pixels(unit: Float, block: PixelPainter.() -> Unit) = PixelPainter(this, unit).block()

/** The 8 x 8 peso sign (Glyph/Peso): neither pixel font has one. */
internal val PesoRows = listOf(
    "........",
    ".####...",
    ".#...#..",
    "######..",
    ".####...",
    ".#......",
    ".#......",
    "........",
)

/** The inline peso sign, 8 x 8 art px, in [color] (the text colour by default). */
@Composable
fun PesoGlyph(modifier: Modifier = Modifier, color: Color = CuteTown.colors.textPrimary) {
    val scale = CuteTown.scale
    Canvas(modifier.size(scale.dp(8))) {
        pixels(scale.px(this)) { bitmap(PesoRows, 0, 0, color) }
    }
}
