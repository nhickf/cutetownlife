package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp

/** Draws [name]'s first frame from [atlas], pixel-sharp, or its placeholder box when the atlas lacks it. */
@Composable
fun Sprite(atlas: Atlas, name: String, modifier: Modifier = Modifier) {
    val image = atlas.image
    val sprite = atlas.sprites[name]
    if (image != null && sprite != null) {
        Canvas(modifier) {
            drawImage(
                image = image,
                srcOffset = IntOffset(sprite.x, sprite.y),
                srcSize = IntSize(sprite.frameWidth, sprite.h),
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                filterQuality = FilterQuality.None,
            )
        }
    } else {
        Box(modifier.background(placeholderColor(name)), contentAlignment = Alignment.Center) {
            Text(name, color = Color.White, fontSize = 8.sp, lineHeight = 9.sp, textAlign = TextAlign.Center)
        }
    }
}

/** A steady colour per sprite name, so placeholders tell sprites apart. */
fun placeholderColor(name: String): Color =
    Color.hsv(hue = name.hashCode().mod(360).toFloat(), saturation = 0.45f, value = 0.7f)
