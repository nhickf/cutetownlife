package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Frame times over the last [window] frames: the average and the worst, in ms. */
class FrameStats(private val window: Int = 120) {
    private val intervals = LongArray(window)
    private var count = 0
    private var last = -1L

    /** Records a frame at [nanos]; the first frame only starts the clock. */
    fun frame(nanos: Long) {
        if (last >= 0) intervals[count++ % window] = nanos - last
        last = nanos
    }

    val averageMs: Double get() = if (count == 0) 0.0 else intervals.take(minOf(count, window)).average() / 1e6
    val worstMs: Double get() = if (count == 0) 0.0 else intervals.take(minOf(count, window)).max() / 1e6
}

/** A small read-out of the frame time (average and worst of the last 2 s at 60 fps), for measuring the renderer. */
@Composable
fun FrameMeter(modifier: Modifier = Modifier) {
    val stats = remember { FrameStats() }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(stats) {
        var frames = 0
        while (true) {
            withInfiniteAnimationFrameNanos { stats.frame(it) }
            if (++frames % 30 == 0) text = "${stats.averageMs.oneDecimal()} ms · worst ${stats.worstMs.oneDecimal()} ms"
        }
    }
    Text(
        text,
        modifier.background(Color(0x99000000)).padding(horizontal = 4.dp, vertical = 2.dp),
        color = Color.White,
        fontSize = 10.sp,
    )
}

private fun Double.oneDecimal(): String {
    val tenths = kotlin.math.round(this * 10).toLong()
    return "${tenths / 10}.${tenths % 10}"
}
