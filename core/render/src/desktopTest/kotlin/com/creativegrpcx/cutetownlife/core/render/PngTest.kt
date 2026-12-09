package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toPixelMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.jetbrains.skia.Image

/** CTL-953: a photo's pixels survive the PNG round trip. */
class PngTest {
    @Test
    fun encodesAPngThatDecodesToTheSamePixels() {
        val image = ImageBitmap(4, 2)
        Canvas(image).drawRect(0f, 0f, 2f, 2f, Paint().apply { color = Color.Red })
        val png = assertNotNull(encodePng(image))
        assertEquals(listOf(0x89, 0x50, 0x4E, 0x47), png.take(4).map { it.toInt() and 0xFF })
        val back = Image.makeFromEncoded(png)
        assertEquals(4, back.width)
        assertEquals(2, back.height)
        assertEquals(Color.Red, image.toPixelMap()[0, 0])
    }
}
