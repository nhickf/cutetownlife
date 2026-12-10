package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.creativegrpcx.cutetownlife.core.render.decodePng
import com.creativegrpcx.cutetownlife.core.render.encodePng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The shutter's picture (CTL-953): cut from the layer's image, whole-pixel scaling, a PNG that reads back. */
class PhotoShotTest {
    private val red = Color(0xFFFF0000)
    private val blue = Color(0xFF0000FF)

    /** A 4 x 4 image: red on the left half, blue on the right. */
    private fun source(): ImageBitmap {
        val image = ImageBitmap(4, 4)
        val canvas = androidx.compose.ui.graphics.Canvas(image)
        val paint = androidx.compose.ui.graphics.Paint()
        paint.color = red
        canvas.drawRect(0f, 0f, 2f, 4f, paint)
        paint.color = blue
        canvas.drawRect(2f, 0f, 4f, 4f, paint)
        return image
    }

    private fun ImageBitmap.pixel(x: Int, y: Int): Int = asSkiaBitmap().getColor(x, y)

    @Test
    fun theShotIsCutOutAndDoubledWithWholePixels() {
        val shot = scaledShot(source(), IntRect(1, 1, 3, 3))

        assertEquals(IntSize(4, 4), IntSize(shot.width, shot.height))
        // The crop's left column is red, its right column blue: each doubled, no blending between them.
        assertEquals(red.toArgb(), shot.pixel(0, 0))
        assertEquals(red.toArgb(), shot.pixel(1, 3))
        assertEquals(blue.toArgb(), shot.pixel(2, 0))
        assertEquals(blue.toArgb(), shot.pixel(3, 3))
    }

    @Test
    fun aCropPastTheEdgeIsKeptInsideTheImage() {
        val shot = scaledShot(source(), IntRect(3, 3, 9, 9))
        assertEquals(IntSize(2, 2), IntSize(shot.width, shot.height))
    }

    @Test
    fun thePngReadsBackAsTheSamePicture() {
        val shot = scaledShot(source(), IntRect(0, 0, 4, 4))
        val png = assertNotNull(encodePng(shot))
        val back = assertNotNull(decodePng(png))
        assertEquals(IntSize(8, 8), IntSize(back.width, back.height))
        assertEquals(blue.toArgb(), back.pixel(7, 7))
        assertEquals(red.toArgb(), back.pixel(0, 0))
    }

    @Test
    fun theShotsRectAndTheStickerBoxesFollowTheViewAndTheUnit() {
        val shot = photoShotRect(IntSize(400, 300), 4)
        assertEquals(IntRect(32, 32, 368, 268), shot)
        val box = stickerRect(0.5f, 0.5f, 1f, shot, 4)
        assertEquals(64, box.width)
        assertEquals(shot.center, IntOffset((box.left + box.right) / 2, (box.top + box.bottom) / 2))
    }
}
