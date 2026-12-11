package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap

/**
 * The landfall card (D-206): the storm's name, your field, your animals and the village, then **OK**. A tap on it
 * or the first step puts it away too.
 */
@Composable
internal fun LandfallCardPanel(card: LandfallCard, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(LANDFALL_WIDTH)).testTag(LANDFALL_TAG).clickable(onClick = onDismiss),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(card.title, style = CuteTown.type.title, color = colors.statusDanger)
            PixelText("Your field", color = colors.textSecondary)
            card.field.forEach { PixelText(it) }
            if (card.animals.isNotEmpty()) {
                PixelText("Animals", color = colors.textSecondary)
                card.animals.forEach { PixelText(it) }
            }
            if (card.vehicles.isNotEmpty()) {
                PixelText("Vehicles", color = colors.textSecondary)
                card.vehicles.forEach { PixelText(it) }
            }
            PixelText("Village", color = colors.textSecondary)
            PixelParagraph(card.village)
            PixelButton("OK", onDismiss, Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)))
        }
    }
}

/**
 * The storm's ground decals: a puddle and its ripple on each of [spots]'s puddle tiles (under every actor). Only the
 * sprites the atlas has: a missing one draws nothing (no placeholder boxes for weather).
 */
internal fun puddleDecals(map: TiledMap, spots: FxSpots?, atlas: Atlas): List<MapSprite> {
    if (spots == null) return emptyList()
    return spots.puddles.flatMapIndexed { i, tile ->
        listOf(PUDDLE, RIPPLE).filter { it in atlas.sprites }.map { sprite ->
            MapSprite(FX_DECAL_ID - i, "storm-$sprite", sprite, map.rectOf(tile))
        }
    }
}

/**
 * The weather over the world (D-206): [fx]'s tiled layers (rain falling, wind drifting) across the view, the
 * storm's leaves and splashes on [spots], then the dark tint on typhoon days. Seen from [camera] (map px) at [unit]
 * screen px per art px, whole pixels, never smoothed; the clock is Compose state. Sprites the atlas lacks draw
 * nothing.
 */
@Composable
internal fun WeatherFxLayer(
    fx: WeatherFx,
    spots: FxSpots?,
    map: TiledMap,
    atlas: Atlas,
    camera: PixelPoint,
    unit: Int,
) {
    val time = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        // An infinite animation: UI tests treat it as idle instead of waiting for it to end.
        val start = withInfiniteAnimationFrameMillis { it }
        while (true) withInfiniteAnimationFrameMillis { time.longValue = it - start }
    }
    Canvas(Modifier.fillMaxSize()) {
        val now = time.longValue
        val image = atlas.image
        if (image != null) {
            fx.layers.forEach { layer -> tiled(atlas, layer, now, unit) }
            spots?.let { s ->
                s.leaves.forEach { scatter(atlas, LEAF, map, it, camera, unit, now) }
                s.splashes.forEach { scatter(atlas, SPLASH, map, it, camera, unit, now) }
            }
        }
        if (fx.tinted) drawRect(STORM_TINT)
    }
}

/** One tileable layer over the whole view, offset by the clock: rain falls, the wind blows east. */
private fun DrawScope.tiled(atlas: Atlas, layer: FxLayer, now: Long, unit: Int) {
    val image = atlas.image ?: return
    val sprite = atlas.sprites[layer.sprite] ?: return
    val w = sprite.frameWidth
    val h = sprite.h
    val (dx, dy) = when (layer) {
        FxLayer.RainLight -> 0 to (now / RAIN_LIGHT_MS_PER_PX).toInt()
        FxLayer.RainHeavy -> (now / HEAVY_SIDE_MS_PER_PX).toInt() to (now / RAIN_HEAVY_MS_PER_PX).toInt()
        FxLayer.Wind -> (now / WIND_MS_PER_PX).toInt() to 0
    }
    val viewW = (size.width / unit).toInt() + 1
    val viewH = (size.height / unit).toInt() + 1
    var y = dy.mod(h) - h
    while (y < viewH) {
        var x = dx.mod(w) - w
        while (x < viewW) {
            drawImage(
                image = image,
                srcOffset = IntOffset(sprite.x, sprite.y),
                srcSize = IntSize(w, h),
                dstOffset = IntOffset(x * unit, y * unit),
                dstSize = IntSize(w * unit, h * unit),
                filterQuality = FilterQuality.None,
            )
            x += w
        }
        y += h
    }
}

/** An animated FX sprite with its feet on [tile]'s bottom centre, seen from [camera]. */
private fun DrawScope.scatter(
    atlas: Atlas,
    name: String,
    map: TiledMap,
    tile: Tile,
    camera: PixelPoint,
    unit: Int,
    now: Long,
) {
    val image = atlas.image ?: return
    val sprite = atlas.sprites[name] ?: return
    val r = map.rectOf(tile)
    val x = r.x + (r.w - sprite.frameWidth) / 2 - camera.x
    val y = r.bottom - sprite.h - camera.y
    val frame = sprite.frameAt(now + tile.x * FRAME_STAGGER_MS + tile.y * FRAME_STAGGER_MS * 3)
    drawImage(
        image = image,
        srcOffset = IntOffset(sprite.x + frame * sprite.frameWidth, sprite.y),
        srcSize = IntSize(sprite.frameWidth, sprite.h),
        dstOffset = IntOffset(x * unit, y * unit),
        dstSize = IntSize(sprite.frameWidth * unit, sprite.h * unit),
        filterQuality = FilterQuality.None,
    )
}

/** The landfall card's node (UI tests). */
const val LANDFALL_TAG = "landfall-card"

/** The landfall card's width, art px (as the night summary's panel). */
private const val LANDFALL_WIDTH = 220

/** The weather sprites (our art since v1). */
internal const val LEAF = "FX/Leaf"
internal const val SPLASH = "FX/Splash"
internal const val PUDDLE = "FX/Puddle"
internal const val RIPPLE = "FX/Ripple"

/** Map sprite ids for the puddles, clear of the actors' (the player −1, clerks −2…, soil −400…). */
private const val FX_DECAL_ID = -900

/** How fast each layer moves: ms per art px (light rain falls slower than heavy; the wind blows east). */
private const val RAIN_LIGHT_MS_PER_PX = 12L
private const val RAIN_HEAVY_MS_PER_PX = 6L
private const val HEAVY_SIDE_MS_PER_PX = 18L
private const val WIND_MS_PER_PX = 10L

/** Neighbouring leaves and splashes don't flap in step. */
private const val FRAME_STAGGER_MS = 37L

/** A typhoon day's dark world: the Dusk world tint (`overlay/world-tint`, `alpha/night-35`). */
private val STORM_TINT = Primitives.AlphaNight35
