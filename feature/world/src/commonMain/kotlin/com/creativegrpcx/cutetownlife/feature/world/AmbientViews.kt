package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where a perch's bird is: sitting, flying away (since [since], along [dx], [dy]) or gone (since [since]). */
internal class BirdState(val tile: Tile) {
    var mode = BirdMode.Perched
    var since = 0L
    var dx = 0f
    var dy = 0f

    /** Moves the bird on at [now] with the player's feet at [player] (map px); [map] gives the perch's place. */
    fun update(now: Long, player: PixelPoint, map: TiledMap) {
        val r = map.rectOf(tile)
        val near = hypot((r.x + r.w / 2 - player.x).toFloat(), (r.bottom - player.y).toFloat()) < BIRD_SCARE_PX
        when (mode) {
            BirdMode.Perched -> if (near) {
                var ax = (r.x + r.w / 2 - player.x).toFloat()
                var ay = (r.bottom - player.y).toFloat() + BIRD_LIFT
                val len = hypot(ax, ay)
                if (len < 1f) {
                    ax = 1f
                    ay = -1f
                } else {
                    ax /= len
                    ay /= len
                }
                dx = ax
                dy = ay
                since = now
                mode = BirdMode.Flying
            }

            BirdMode.Flying -> if (now - since >= BIRD_FLIGHT_MS) {
                mode = BirdMode.Gone
                since = now
            }

            BirdMode.Gone -> if (now - since >= BIRD_BACK_MS && !near) mode = BirdMode.Perched
        }
    }
}

internal enum class BirdMode { Perched, Flying, Gone }

/**
 * The little life over the world (CTL-879): the pets' beds and the pets, chickens, birds, butterflies and the
 * tricycle, then the night tint, then the lit windows and fireflies over it. It only draws: nothing here reads or
 * changes the walk, the collision grid or the player's reach. The birds' comings and goings are Compose state
 * (keyed on [life]), the clock too; seen from [camera] (map px) at [unit] screen px per art px, whole pixels, never
 * smoothed. [player] is the player's feet. Sprites the atlas lacks draw nothing.
 */
@Composable
internal fun AmbientLayer(
    life: AmbientLife,
    map: TiledMap,
    atlas: Atlas,
    camera: PixelPoint,
    unit: Int,
    player: PixelPoint,
) {
    val time = remember { mutableLongStateOf(0L) }
    val feet by rememberUpdatedState(player)
    val birds = remember(life, map) { life.birds.map { BirdState(it) } }
    LaunchedEffect(birds) {
        // An infinite animation: UI tests treat it as idle instead of waiting for it to end.
        val start = withInfiniteAnimationFrameMillis { it }
        while (true) {
            withInfiniteAnimationFrameMillis {
                val now = it - start
                birds.forEach { b -> b.update(now, feet, map) }
                time.longValue = now
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        if (atlas.image == null) {
            if (life.tinted) drawRect(NIGHT_TINT)
            return@Canvas
        }
        val now = time.longValue
        val at = Placer(atlas, map, camera, unit, now)
        life.pets.forEach { at.pet(this, it) }
        life.chickens.forEach { at.still(this, CHICKEN, it) }
        birds.forEach { at.bird(this, it) }
        life.butterflies.forEach { at.flutter(this, BUTTERFLY, it, BUTTERFLY_RADIUS, BUTTERFLY_MS) }
        life.tricycle?.let { at.tricycle(this, it) }
        if (life.tinted) drawRect(NIGHT_TINT)
        life.windows.forEach { at.glow(this, it) }
        life.fireflies.forEach { at.flutter(this, FIREFLY, it, FIREFLY_RADIUS, FIREFLY_MS, blinkMs = FIREFLY_BLINK_MS) }
    }
}

/** Draws sprites by name for one frame: [now] is the layer's clock, the rest the view. */
private class Placer(val atlas: Atlas, val map: TiledMap, val camera: PixelPoint, val unit: Int, val now: Long) {
    /** The sprite [name] with its top left at map px ([x], [y]); [frameShift] staggers its animation. */
    fun draw(
        scope: DrawScope,
        name: String,
        x: Int,
        y: Int,
        frameShift: Long = 0,
        flip: Boolean = false,
        alpha: Float = 1f,
    ) {
        val image = atlas.image ?: return
        val sprite = atlas.sprites[name] ?: return
        val frame = sprite.frameAt(now + frameShift)
        val w = sprite.frameWidth
        val dx = (x - camera.x) * unit
        val dy = (y - camera.y) * unit
        scope.apply {
            val paint = {
                drawImage(
                    image = image,
                    srcOffset = IntOffset(sprite.x + frame * w, sprite.y),
                    srcSize = IntSize(w, sprite.h),
                    dstOffset = IntOffset(dx, dy),
                    dstSize = IntSize(w * unit, sprite.h * unit),
                    alpha = alpha,
                    filterQuality = FilterQuality.None,
                )
            }
            if (flip) scale(-1f, 1f, Offset(dx + w * unit / 2f, dy.toFloat())) { paint() } else paint()
        }
    }

    /** [name] standing on [tile]: feet on its bottom centre. */
    fun stand(scope: DrawScope, name: String, tile: Tile) {
        val sprite = atlas.sprites[name] ?: return
        val r = map.rectOf(tile)
        draw(scope, name, r.x + (r.w - sprite.frameWidth) / 2, r.bottom - sprite.h, stagger(tile))
    }

    fun still(scope: DrawScope, name: String, tile: Tile) = stand(scope, name, tile)

    /** The pet's bed under it, then the pet: asleep on the bed or awake where it roams. */
    fun pet(scope: DrawScope, pet: PetSpot) {
        stand(scope, PET_BED, pet.bed)
        stand(scope, if (pet.asleep) pet.kind.asleep else pet.kind.awake, if (pet.asleep) pet.bed else pet.at)
    }

    fun bird(scope: DrawScope, bird: BirdState) {
        when (bird.mode) {
            BirdMode.Perched -> stand(scope, BIRD, bird.tile)

            BirdMode.Flying -> {
                val sprite = atlas.sprites[BIRD_FLY] ?: return
                val r = map.rectOf(bird.tile)
                val travelled = (now - bird.since) * BIRD_FLY_PX_PER_S / 1000f
                val x = r.x + (r.w - sprite.frameWidth) / 2 + (bird.dx * travelled).roundToInt()
                val y = r.bottom - sprite.h + (bird.dy * travelled).roundToInt()
                draw(scope, BIRD_FLY, x, y, stagger(bird.tile), flip = bird.dx < 0)
            }

            BirdMode.Gone -> Unit
        }
    }

    /**
     * A butterfly or firefly looping around [tile]'s centre at [radius] px, one loop in [loopMs]. A [blinkMs] above 0
     * fades it in and out once in that time (the firefly: the pack's glow is one frame, CTL-977b).
     */
    fun flutter(scope: DrawScope, name: String, tile: Tile, radius: Int, loopMs: Long, blinkMs: Long = 0) {
        val sprite = atlas.sprites[name] ?: return
        val r = map.rectOf(tile)
        val angle = (now + stagger(tile) * FLUTTER_PHASE) * 2.0 * PI / loopMs
        val x = r.x + r.w / 2 - sprite.frameWidth / 2 + (cos(angle) * radius).roundToInt()
        val y = r.y + r.h / 2 - sprite.h / 2 + (sin(angle * 2) * radius / 2).roundToInt()
        draw(scope, name, x, y, stagger(tile), alpha = if (blinkMs > 0) blink(now + stagger(tile), blinkMs) else 1f)
    }

    /** A window's glow centred on map px [at]. */
    fun glow(scope: DrawScope, at: PixelPoint) {
        val sprite = atlas.sprites[WINDOW_GLOW] ?: return
        draw(scope, WINDOW_GLOW, at.x - sprite.frameWidth / 2, at.y - sprite.h / 2)
    }

    /** The tricycle on its road: one pass every [TRICYCLE_PERIOD_MS], east then west by turns. */
    fun tricycle(scope: DrawScope, road: TricycleRoad) {
        val clock = now + road.phaseMs
        val pass = clock / TRICYCLE_PERIOD_MS
        val travelled = (clock % TRICYCLE_PERIOD_MS) * TRICYCLE_SPEED / 1000
        val east = pass % 2 == 0L
        val back = atlas.sprites["$TRICYCLE_SPRITE-0-back"] ?: return
        val w = back.frameWidth
        val span = map.pixelWidth + w
        if (travelled >= span) return
        val x = if (east) -w + travelled.toInt() else map.pixelWidth - travelled.toInt()
        val y = (road.row + 1) * map.tileHeight - back.h
        val frame = (now / TRICYCLE_FRAME_MS % 2).toInt()
        draw(scope, "$TRICYCLE_SPRITE-$frame-back", x, y, flip = !east)
        draw(scope, "$TRICYCLE_SPRITE-$frame-front", x, y, flip = !east)
    }

    /** Neighbours don't animate in step. */
    private fun stagger(tile: Tile): Long = tile.x * STAGGER_MS + tile.y * STAGGER_MS * 3
}

private const val BIRD_LIFT = -20
private const val BUTTERFLY_RADIUS = 10
private const val BUTTERFLY_MS = 4_000L
private const val FIREFLY_RADIUS = 6
private const val FIREFLY_MS = 9_000L
private const val FLUTTER_PHASE = 173L
private const val FIREFLY_BLINK_MS = 800L
private const val BLINK_MIN_ALPHA = 0.25f

/** A triangle wave from [BLINK_MIN_ALPHA] up to 1 and back, once every [periodMs]. */
internal fun blink(time: Long, periodMs: Long): Float {
    val t = (time.mod(periodMs)).toFloat() / periodMs
    val up = if (t < 0.5f) t * 2 else (1 - t) * 2
    return BLINK_MIN_ALPHA + (1 - BLINK_MIN_ALPHA) * up
}
private const val TRICYCLE_FRAME_MS = 150L
private const val STAGGER_MS = 37L

/** The night's tint: the Dusk world tint (`overlay/world-tint`, `alpha/night-35`). */
private val NIGHT_TINT = Primitives.AlphaNight35
