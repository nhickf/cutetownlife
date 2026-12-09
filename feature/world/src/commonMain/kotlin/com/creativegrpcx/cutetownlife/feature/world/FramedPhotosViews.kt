package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.decodePng
import com.creativegrpcx.cutetownlife.core.sim.FrameSize
import kotlin.math.roundToInt

/** [size]'s frame sprite as the atlas has it, else the default 16 × 16 / 32 × 24. */
private fun spriteSize(atlas: Atlas, size: FrameSize): Pair<Int, Int> =
    atlas.sprites[size.kind.sprite]?.let { it.frameWidth to it.h } ?: size.defaultSpriteSize()

/**
 * Draws [image] into [size]'s picture area of a frame sprite whose top-left is at ([x], [y]) screen px, [unit]
 * screen px an art px: centre-cropped to the area's shape, nearest neighbour (CTL-955, D-1204).
 */
private fun DrawScope.drawFramePhoto(image: ImageBitmap, size: FrameSize, x: Int, y: Int, unit: Int) {
    val area = size.pictureArea()
    val wide = image.width.toLong() * area.h > image.height.toLong() * area.w
    val srcW = if (wide) (image.height.toLong() * area.w / area.h).toInt().coerceAtLeast(1) else image.width
    val srcH = if (wide) image.height else (image.width.toLong() * area.h / area.w).toInt().coerceAtLeast(1)
    drawImage(
        image = image,
        srcOffset = IntOffset((image.width - srcW) / 2, (image.height - srcH) / 2),
        srcSize = IntSize(srcW, srcH),
        dstOffset = IntOffset(x + area.x * unit, y + area.y * unit),
        dstSize = IntSize(area.w * unit, area.h * unit),
        filterQuality = FilterQuality.None,
    )
}

/**
 * The photos inside the frames hung on [map]'s wall (CTL-955): drawn after [MapView] (the frame sprites are map
 * sprites, [TiledMap.withFurniture]) seen from [camera] (map px) at [unit] screen px an art px, never smoothed. A photo
 * whose file is missing draws nothing: the sprite's own scene shows. Draws only; nothing here touches walking or taps.
 */
@Composable
internal fun FramePhotosLayer(
    frames: List<HomeFrameUi>,
    files: AlbumFiles,
    atlas: Atlas,
    map: TiledMap,
    camera: PixelPoint,
    unit: Int,
) {
    if (frames.isEmpty()) return
    val ids = frames.map { it.photoId }
    val images = remember(files, ids) { ids.distinct().associateWith { id -> files[id]?.let { decodePng(it) } } }
    Canvas(Modifier.fillMaxSize().testTag(FRAME_PHOTOS_TAG)) {
        frames.forEach { frame ->
            val image = images[frame.photoId] ?: return@forEach
            val (spriteW, spriteH) = spriteSize(atlas, frame.size)
            val left = frame.tileX * map.tileWidth
            val width = frame.size.kind.width * map.tileWidth
            val bottom = (frame.tileY + frame.size.kind.depth) * map.tileHeight
            // MapView's rule: the sprite's feet on the footprint's bottom centre.
            val spriteX = left + (width - spriteW) / 2
            val spriteY = bottom - spriteH
            drawFramePhoto(image, frame.size, (spriteX - camera.x) * unit, (spriteY - camera.y) * unit, unit)
        }
    }
}

/**
 * One framed photo on its own (CTL-955): the frame sprite with [png] in its picture area, at [unit] screen px an art
 * px (null: the theme's scale), or the sprite alone while the file is missing. The Decorate box's thumbnail, and what
 * a screenshot renders for "a framed photo on the wall".
 */
@Composable
internal fun FramedPhotoPicture(
    size: FrameSize,
    png: ByteArray?,
    atlas: Atlas,
    modifier: Modifier = Modifier,
    unit: Int? = null,
) {
    val density = LocalDensity.current
    val px = unit ?: CuteTown.scale.px(density).roundToInt().coerceAtLeast(1)
    val (w, h) = spriteSize(atlas, size)
    val image = remember(png) { png?.let { decodePng(it) } }
    Box(modifier.size(with(density) { (w * px).toDp() }, with(density) { (h * px).toDp() })) {
        Sprite(atlas, size.kind.sprite, Modifier.fillMaxSize())
        if (image != null) Canvas(Modifier.fillMaxSize()) { drawFramePhoto(image, size, 0, 0, px) }
    }
}

/** A hung frame as a screenshot shows it (CTL-955): the picture, tagged `home-frame:<frameId>`. */
@Composable
internal fun HomeFrameView(frame: HomeFrameUi, png: ByteArray?, atlas: Atlas, modifier: Modifier = Modifier) {
    FramedPhotoPicture(frame.size, png, atlas, modifier.testTag("$HOME_FRAME_TAG:${frame.frameId}"))
}

/** A hung frame's root node: `home-frame:<frameId>`. */
const val HOME_FRAME_TAG = "home-frame"

/** The layer that draws the photos into the frames of your house. */
const val FRAME_PHOTOS_TAG = "frame-photos"
