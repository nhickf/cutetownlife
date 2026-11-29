package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import kotlin.math.floor

/** The progress bar's colour level (D-102): from 75, 40 and 15 % down. */
enum class GaugeLevel {
    High,
    Mid,
    Low,
    Critical,
    ;

    companion object {
        /** The level of [fraction] (0..1): High from 75 %, Mid from 40 %, Low from 15 %, else Critical. */
        fun of(fraction: Float): GaugeLevel = when {
            fraction >= 0.75f -> High
            fraction >= 0.40f -> Mid
            fraction >= 0.15f -> Low
            else -> Critical
        }
    }
}

/** The filled width in art px of a bar [widthArtPx] wide at [fraction]: floor((w - 2) x fraction). */
internal fun progressValueWidth(widthArtPx: Int, fraction: Float): Int =
    floor((widthArtPx - 2) * fraction.coerceIn(0f, 1f)).toInt()

/**
 * A progress bar (D-102; stamina, growth): 80 x 6 art px by default, any width. Its colour follows [level] (from the
 * fraction unless given). [contentDescription] names what it measures ("Stamina"); the value is read as a range.
 */
@Composable
fun PixelProgressBar(
    fraction: Float,
    contentDescription: String,
    modifier: Modifier = Modifier,
    widthArtPx: Int = 80,
    heightArtPx: Int = 6,
    level: GaugeLevel = GaugeLevel.of(fraction),
) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    val value = when (level) {
        GaugeLevel.High -> colors.gaugeHigh
        GaugeLevel.Mid -> colors.gaugeMid
        GaugeLevel.Low -> colors.gaugeLow
        GaugeLevel.Critical -> colors.gaugeCritical
    }
    Canvas(
        modifier
            .size(scale.dp(widthArtPx), scale.dp(heightArtPx))
            .semantics {
                this.contentDescription = contentDescription
                progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
            },
    ) {
        pixels(scale.px(this)) {
            notchedBox(0, 0, widthArtPx, heightArtPx, fill = colors.gaugeTrack, border = colors.panelBorder)
            rect(value, 1, 1, progressValueWidth(widthArtPx, fraction), heightArtPx - 2)
        }
    }
}
