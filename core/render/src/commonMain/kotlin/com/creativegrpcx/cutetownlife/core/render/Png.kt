package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.ui.graphics.ImageBitmap

/**
 * [image] as PNG bytes (CTL-953: a photo for the album), or null when the platform couldn't encode it. Android encodes
 * through its Bitmap, desktop and iOS through Skia.
 */
expect fun encodePng(image: ImageBitmap): ByteArray?
