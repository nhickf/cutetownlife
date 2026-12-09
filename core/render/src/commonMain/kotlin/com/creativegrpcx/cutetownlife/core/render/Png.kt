package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.ui.graphics.ImageBitmap
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * [image] as PNG bytes (CTL-953: a photo for the album), or null when the platform couldn't encode it. Android encodes
 * through its Bitmap, desktop and iOS through Skia.
 */
expect fun encodePng(image: ImageBitmap): ByteArray?

/** [png] as an image (CTL-953: the shutter card and the album show it), or null when it isn't a picture. */
fun decodePng(png: ByteArray): ImageBitmap? = try {
    png.decodeToImageBitmap()
} catch (_: Exception) {
    null
}
