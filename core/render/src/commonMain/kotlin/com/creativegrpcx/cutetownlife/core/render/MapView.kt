package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Draws [map] with [atlas]: the flat tile layers (drawn once into a cached image, the terrain's wet sheet when
 * [wet]; just the [wetTiles] from the wet sheet otherwise: watered plots), then the [decals] on the ground (tilled
 * soil; outside the depth sort, so under every actor) and the map's `ground` sprites (a bridge), then the map's sprites, [actors] (the player, people) and tall
 * tiles back to front by foot y, animated by each sprite's `frameMs`. The camera centres on [focus] (map px) and stops at the map's edges.
 *
 * [unitPx] is the screen pixels per art pixel: by default the design system's scale, rounded to a whole number so
 * pixels stay square and sharp. The animation clock lives in Compose state here, never in a StateFlow.
 */
@Composable
fun MapView(
    map: TiledMap,
    atlas: Atlas,
    focus: PixelPoint,
    modifier: Modifier = Modifier,
    wet: Boolean = false,
    actors: List<MapSprite> = emptyList(),
    unitPx: Int? = null,
    wetTiles: Set<Tile> = emptySet(),
    decals: List<MapSprite> = emptyList(),
) {
    val scale = CuteTown.scale
    val scrim = CuteTown.colors.overlayScrim
    val ground = remember(map, atlas, wet) { groundImage(map, atlas, wet) }
    val still = remember(map) { stillItems(map) }
    val flats = remember(map) { map.sprites.filter { it.onGround } }
    val time = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        // An infinite animation: UI tests treat it as idle instead of waiting for it to end.
        val start = withInfiniteAnimationFrameMillis { it }
        while (true) withInfiniteAnimationFrameMillis { time.longValue = it - start }
    }
    Canvas(modifier) {
        val unit = unitPx ?: scale.px(this).roundToInt().coerceAtLeast(1)
        val viewW = ceil(size.width / unit).toInt()
        val viewH = ceil(size.height / unit).toInt()
        val origin = cameraOrigin(focus, viewW, viewH, map.pixelWidth, map.pixelHeight)
        val frame = time.longValue
        val painter = MapPainter(this, unit, origin, scrim)

        painter.image(ground, 0, 0, map.pixelWidth, map.pixelHeight, 0, 0)
        if (!wet) {
            for (t in wetTiles) {
                for (layer in map.layers) {
                    val gid = layer.gid(t.x, t.y)
                    if (layer.tall || gid == 0) continue
                    val x = t.x * map.tileWidth
                    val y = t.y * map.tileHeight
                    painter.tile(map, atlas, PlacedTile(gid, x, y, map.tileWidth, map.tileHeight), wet = true)
                }
            }
        }
        for (decal in decals) painter.sprite(atlas, decal, frame)
        for (flat in flats) painter.sprite(atlas, flat, frame)
        val items = depthOrder(still + actors.map(::Item))
        for (item in items) {
            when {
                item.sprite != null -> painter.sprite(atlas, item.sprite, frame)
                item.tile != null -> painter.tile(map, atlas, item.tile, wet)
            }
        }
    }
}

/** One thing in the depth sort: a sprite or a tall tile. */
private class Item(val sprite: MapSprite? = null, val tile: PlacedTile? = null) : Depth {
    override val footY: Int = sprite?.footY ?: tile!!.footY
    override val footX: Int = sprite?.footX ?: tile!!.footX
}

private class PlacedTile(val gid: Int, val x: Int, val y: Int, val w: Int, val h: Int) {
    val footY: Int get() = y + h
    val footX: Int get() = x
}

private fun stillItems(map: TiledMap): List<Item> {
    val tall = map.layers.filter { it.tall }.flatMap { layer ->
        (0 until layer.height).flatMap { y ->
            (0 until layer.width).mapNotNull { x ->
                val gid = layer.gid(x, y)
                if (gid == 0 || map.liesFlat(layer, x, y)) {
                    null
                } else {
                    Item(tile = PlacedTile(gid, x * map.tileWidth, y * map.tileHeight, map.tileWidth, map.tileHeight))
                }
            }
        }
    }
    return map.sprites.filterNot { it.onGround }.map { Item(sprite = it) } + tall
}

/**
 * A map sprite with the `ground` property (a bridge, a dock; CTL-870): drawn with the ground before the depth sort,
 * so whoever walks on it stands on top.
 */
val MapSprite.onGround: Boolean get() = properties["ground"] == "true"

/**
 * Whether the tile of [layer] at ([x], [y]) lies flat in the ground image: every tile of a flat layer, and a `tall`
 * tile whose centre a bridge or a pier holds (CTL-914: the map studio stamps a dock on `tall`), so whoever walks on
 * it stands on top.
 */
internal fun TiledMap.liesFlat(layer: TileLayer, x: Int, y: Int): Boolean {
    if (!layer.tall) return true
    val centre = PixelPoint(x * tileWidth + tileWidth / 2, y * tileHeight + tileHeight / 2)
    return walkways.any { centre in it.rect }
}

/** Draws in map pixels, [unit] screen pixels each, seen from [origin]. Never smoothed. */
private class MapPainter(
    private val scope: DrawScope,
    private val unit: Int,
    private val origin: PixelPoint,
    private val scrim: Color = Color.Black,
) {
    fun image(
        image: ImageBitmap,
        srcX: Int,
        srcY: Int,
        w: Int,
        h: Int,
        mapX: Int,
        mapY: Int,
        flipped: Boolean = false,
        dim: Float = 0f,
    ) {
        val dst = IntOffset((mapX - origin.x) * unit, (mapY - origin.y) * unit)
        val draw: DrawScope.() -> Unit = {
            drawImage(
                image = image,
                srcOffset = IntOffset(srcX, srcY),
                srcSize = IntSize(w, h),
                dstOffset = dst,
                dstSize = IntSize(w * unit, h * unit),
                filterQuality = FilterQuality.None,
            )
            // The scrim over the sprite's own pixels only (CTL-966): its shape in the scrim's colour, at [dim].
            if (dim > 0f) {
                drawImage(
                    image = image,
                    srcOffset = IntOffset(srcX, srcY),
                    srcSize = IntSize(w, h),
                    dstOffset = dst,
                    dstSize = IntSize(w * unit, h * unit),
                    alpha = dim,
                    colorFilter = ColorFilter.tint(scrim.copy(alpha = 1f), BlendMode.SrcIn),
                    filterQuality = FilterQuality.None,
                )
            }
        }
        if (flipped) {
            // Mirrored about the image's own centre, so it stays where it stands.
            val pivot = Offset(dst.x + w * unit / 2f, dst.y + h * unit / 2f)
            scope.scale(scaleX = -1f, scaleY = 1f, pivot = pivot) { draw() }
        } else {
            scope.draw()
        }
    }

    fun box(color: Color, mapX: Int, mapY: Int, w: Int, h: Int) {
        scope.drawRect(
            color,
            topLeft = Offset(((mapX - origin.x) * unit).toFloat(), ((mapY - origin.y) * unit).toFloat()),
            size = Size((w * unit).toFloat(), (h * unit).toFloat()),
        )
    }

    fun sprite(atlas: Atlas, placed: MapSprite, timeMs: Long) {
        val own = placed.image != null && placed.source != null
        val image = if (own) placed.image else atlas.image
        val sprite = if (own) placed.source else atlas.sprites[placed.sprite]
        val r = placed.rect
        if (image == null || sprite == null) {
            box(placeholderColor(placed.sprite), r.x, r.y, r.w, r.h)
            return
        }
        // Drawn at the sprite's own size with its feet on the placed rectangle's bottom centre.
        val frame = placed.frame?.coerceIn(0, sprite.frames - 1) ?: sprite.frameAt(timeMs)
        val frameX = sprite.x + frame * sprite.frameWidth
        val x = r.x + (r.w - sprite.frameWidth) / 2
        val y = r.bottom - sprite.h
        image(image, frameX, sprite.y, sprite.frameWidth, sprite.h, x, y, placed.flipped, placed.dim)
    }

    fun tile(map: TiledMap, atlas: Atlas, tile: PlacedTile, wet: Boolean) {
        val tileset = map.tilesetOf(tile.gid) ?: return
        val sheet = atlas.sheet(tileset, wet)
        val local = tile.gid - tileset.firstGid
        if (sheet == null) {
            box(placeholderTileColor(tileset, local, wet), tile.x, tile.y, tile.w, tile.h)
        } else {
            val sx = local % tileset.columns * tileset.tileWidth
            val sy = local / tileset.columns * tileset.tileHeight
            image(sheet, sx, sy, tileset.tileWidth, tileset.tileHeight, tile.x, tile.y)
        }
    }
}

/** The flat tile layers drawn once at one screen pixel per art pixel; the renderer scales it up each frame. */
internal fun groundImage(map: TiledMap, atlas: Atlas, wet: Boolean): ImageBitmap {
    val bitmap = ImageBitmap(map.pixelWidth, map.pixelHeight)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply { filterQuality = FilterQuality.None }
    val fill = Paint()
    for (layer in map.layers) {
        for (y in 0 until layer.height) {
            for (x in 0 until layer.width) {
                if (!map.liesFlat(layer, x, y)) continue
                val gid = layer.gid(x, y)
                val tileset = map.tilesetOf(gid) ?: continue
                val local = gid - tileset.firstGid
                val dst = IntOffset(x * map.tileWidth, y * map.tileHeight)
                val sheet = atlas.sheet(tileset, wet)
                if (sheet == null) {
                    fill.color = placeholderTileColor(tileset, local, wet)
                    canvas.drawRect(
                        dst.x.toFloat(),
                        dst.y.toFloat(),
                        (dst.x + map.tileWidth).toFloat(),
                        (dst.y + map.tileHeight).toFloat(),
                        fill,
                    )
                } else {
                    canvas.drawImageRect(
                        image = sheet,
                        srcOffset = IntOffset(
                            local % tileset.columns * tileset.tileWidth,
                            local / tileset.columns * tileset.tileHeight,
                        ),
                        srcSize = IntSize(tileset.tileWidth, tileset.tileHeight),
                        dstOffset = dst,
                        dstSize = IntSize(map.tileWidth, map.tileHeight),
                        paint = paint,
                    )
                }
            }
        }
    }
    return bitmap
}

private val WetTint = Color(0xFF2B4A6B)

/** A steady colour per tile without a sheet, darker and bluer when wet. */
internal fun placeholderTileColor(tileset: Tileset, local: Int, wet: Boolean): Color {
    val dry = Color.hsv(hue = ((tileset.firstGid + local) * 37).mod(360).toFloat(), saturation = 0.15f, value = 0.8f)
    return if (wet) lerp(dry, WetTint, 0.35f) else dry
}
