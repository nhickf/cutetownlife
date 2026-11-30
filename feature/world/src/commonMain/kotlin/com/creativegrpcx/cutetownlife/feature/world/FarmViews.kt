package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.TiledMap

/** A float on screen since [born] (frame time, ms). */
internal data class LiveFloat(val float: FloatText, val born: Long)

/** An effect strip on screen since [born]: [frames] of [frameMs] each, then it goes. */
internal data class LiveFx(val fx: Fx, val born: Long, val frames: Int, val frameMs: Int)

/**
 * The floats and effects on screen (D-601, D-602), with their own frame clock [now]: Compose state, never a
 * StateFlow. Floats of the same kind and label within [MERGE_MS] add up; at most [MAX_FLOATS] of a group show.
 */
@Stable
internal class FeedbackState {
    val floats = mutableStateListOf<LiveFloat>()
    val effects = mutableStateListOf<LiveFx>()
    var now by mutableLongStateOf(0L)
        private set

    val busy: Boolean get() = floats.isNotEmpty() || effects.isNotEmpty()

    fun show(feedback: Feedback, atlas: Atlas, at: Long) {
        now = at
        feedback.floats.forEach { add(it, at) }
        feedback.fx?.let { fx ->
            val sprite = atlas.sprites[fx.sprite]
            effects += LiveFx(fx, at, sprite?.frames ?: FX_FRAMES, sprite?.frameMs?.takeIf { it > 0 } ?: FX_FRAME_MS)
        }
    }

    fun tick(at: Long) {
        now = at
        floats.removeAll { at - it.born >= FLOAT_MS }
        effects.removeAll { at - it.born >= it.frames.toLong() * it.frameMs }
    }

    private fun add(float: FloatText, at: Long) {
        val same = floats.indexOfLast { it.float.mergesWith(float) && at - it.born <= MERGE_MS }
        if (same >= 0) {
            val old = floats.removeAt(same)
            floats += LiveFloat(float.copy(amount = old.float.amount + float.amount), at)
        } else {
            floats += LiveFloat(float, at)
        }
        val group = floats.filter { it.float.overHead == float.overHead }
        if (group.size > MAX_FLOATS) floats.remove(group.first())
    }
}

/** Items, XP and stamina eaten rise over the player; money and stamina costs by the HUD (D-601, D-1301). */
internal val FloatText.overHead: Boolean
    get() = kind == FloatKind.Item || kind == FloatKind.Xp || kind == FloatKind.Stamina

/**
 * A stack of floats (D-601): each rises 12 art px over 0.8 s and fades over the last 0.3 s; older ones sit a line
 * (14 px) higher. Centred on its x, the newest at the bottom.
 */
@Composable
internal fun FloatStack(floats: List<LiveFloat>, now: Long, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    Box(modifier) {
        floats.forEachIndexed { i, live ->
            val age = (now - live.born).coerceAtLeast(0)
            val rise = FLOAT_RISE * age / FLOAT_MS.toFloat() + (floats.size - 1 - i) * FLOAT_LINE
            val alpha = if (age < FLOAT_MS - FLOAT_FADE_MS) 1f else (FLOAT_MS - age) / FLOAT_FADE_MS.toFloat()
            PixelText(
                live.float.text,
                Modifier
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minWidth = 0))
                        layout(0, 0) {
                            placeable.place(-placeable.width / 2, -placeable.height - scale.dp(rise).roundToPx())
                        }
                    }
                    .alpha(alpha.coerceIn(0f, 1f)),
                color = live.float.kind.color(),
                outline = FLOAT_OUTLINE,
                maxLines = 1,
            )
        }
    }
}

/**
 * D-601's colours: item cream, XP green, money gold, cost red; stamina eaten light blue (placeholders until a device
 * test).
 */
private fun FloatKind.color(): Color = when (this) {
    FloatKind.Item -> Primitives.Cream100
    FloatKind.Xp -> Primitives.Leaf300
    FloatKind.Money -> Primitives.Gold500
    FloatKind.Cost -> Primitives.Berry600
    FloatKind.Stamina -> Primitives.Water200
}

/**
 * The crops on [plots], in the depth sort: each its growth stage's sprite ([cropSprite]) filling the plot's tile.
 * Without it in the atlas, a placeholder box: small while growing, full when ripe.
 */
internal fun cropSprites(map: TiledMap, plots: List<PlotUi>, atlas: Atlas): List<MapSprite> = plots.mapNotNull { plot ->
    val sprite = cropSprite(plot) ?: return@mapNotNull null
    val r = map.rectOf(plot.tile)
    val rect = if (sprite in atlas.sprites) {
        r
    } else {
        val size = if (plot.stage == PlotStage.Ready) RIPE_PX else GROWING_PX
        PixelRect(r.x + (r.w - size) / 2, r.bottom - 2 - size, size, size)
    }
    MapSprite(-200 - plot.index, checkNotNull(plot.cropId), sprite, rect)
}

/**
 * A planted plot's sprite (CTL-612): `crop/<id>/<stage>`, stage floor(grown% x (CROP_STAGES - 1)) and the last
 * stage only when ripe, `-wet` on a watered day (the pack's crops on wet soil). Null for an empty plot.
 */
internal fun cropSprite(plot: PlotUi): String? {
    val crop = plot.cropId ?: return null
    val stage = if (plot.stage == PlotStage.Ready) {
        CROP_STAGES - 1
    } else {
        (plot.grownPercent * (CROP_STAGES - 1) / 100).coerceIn(0, CROP_STAGES - 2)
    }
    return "crop/$crop/$stage" + if (plot.stage == PlotStage.Watered) "-wet" else ""
}

/** A crop's stages in the atlas: the seeds, then the Cozy Farm crops sheet's 5 growth frames (the last ripe). */
internal const val CROP_STAGES = 6

/**
 * Tilled soil under every leased plot (CTL-706), empty or planted (a crop's cells carry their own mound on top): the
 * map's ground decals, under every actor. None until the atlas has [TILLED_SOIL]; the outlines stand in until then.
 * There is no tilling in the engine, so tilled means leased.
 */
internal fun soilDecals(map: TiledMap, plots: List<PlotUi>, atlas: Atlas): List<MapSprite> =
    if (TILLED_SOIL !in atlas.sprites) {
        emptyList()
    } else {
        plots.map { MapSprite(-400 - it.index, "soil", TILLED_SOIL, map.rectOf(it.tile)) }
    }

/** Whether plots show as outlines: the atlas has no tilled soil yet. */
internal fun showsPlotOutlines(atlas: Atlas): Boolean = TILLED_SOIL !in atlas.sprites

/** Tilled soil in the atlas (sprites.json, from Cozy Farm's tiles sheet; atlas v3 on). */
internal const val TILLED_SOIL = "soil/tilled"

/**
 * Where a plot lies, until the atlas has tilled soil (D-602's stand-in): a faint 1 art px outline round each of
 * [plots]. [origin] is the camera's top-left in map px, [unit] screen px per art px.
 */
internal fun DrawScope.plotOutlines(map: TiledMap, plots: List<PlotUi>, origin: PixelPoint, unit: Float) {
    for (plot in plots) {
        val r = map.rectOf(plot.tile)
        val x = (r.x - origin.x) * unit
        val y = (r.y - origin.y) * unit
        val w = r.w * unit
        val h = r.h * unit
        drawRect(PLOT_LINE, Offset(x, y), Size(w, unit))
        drawRect(PLOT_LINE, Offset(x, y + h - unit), Size(w, unit))
        drawRect(PLOT_LINE, Offset(x, y), Size(unit, h))
        drawRect(PLOT_LINE, Offset(x + w - unit, y), Size(unit, h))
    }
}

private val PLOT_LINE = Primitives.Wood900.copy(alpha = 0.35f)

/** The effects playing now, as sprites showing their current frame. */
internal fun fxSprites(map: TiledMap, effects: List<LiveFx>, now: Long): List<MapSprite> =
    effects.mapIndexed { i, live ->
        val frame = ((now - live.born) / live.frameMs).toInt().coerceIn(0, live.frames - 1)
        MapSprite(-300 - i, "fx", live.fx.sprite, map.rectOf(live.fx.tile), frame = frame)
    }

/**
 * The target cursor (D-603): an 18 x 18 corner bracket one art px outside [target], cream when the action can
 * happen, red when it can't. [origin] is the camera's top-left in map px, [unit] screen px per art px.
 */
internal fun DrawScope.cursor(target: PixelRect, ok: Boolean, origin: PixelPoint, unit: Float) {
    val color = if (ok) Primitives.Cream100 else Primitives.Berry600
    val x0 = (target.x - 1 - origin.x) * unit
    val y0 = (target.y - 1 - origin.y) * unit
    val x1 = (target.right + 1 - origin.x) * unit
    val y1 = (target.bottom + 1 - origin.y) * unit
    val arm = CURSOR_ARM * unit
    for ((cx, cy, sx, sy) in listOf(
        Corner(x0, y0, 1f, 1f),
        Corner(x1, y0, -1f, 1f),
        Corner(x0, y1, 1f, -1f),
        Corner(x1, y1, -1f, -1f),
    )) {
        val left = if (sx > 0) cx else cx - arm
        val top = if (sy > 0) cy else cy - unit
        drawRect(color, Offset(left, top), Size(arm, unit))
        val vLeft = if (sx > 0) cx else cx - unit
        val vTop = if (sy > 0) cy else cy - arm
        drawRect(color, Offset(vLeft, vTop), Size(unit, arm))
    }
}

private data class Corner(val x: Float, val y: Float, val sx: Float, val sy: Float)

/**
 * The plot sheet for an empty plot (D-104): "Choose a seed", one row per seed (locked ones Disabled with the
 * reason), the cost line, and Plant for the chosen seed.
 */
@Composable
internal fun SeedPickerSheet(picker: SeedPicker, onPlant: (String) -> Unit, onDismiss: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    var chosen by remember(picker.plot) {
        mutableStateOf(picker.rows.firstOrNull { it.locked == null }?.cropId)
    }
    AdaptiveSheet(title = picker.title, onDismiss = onDismiss, modifier = Modifier.testTag(SEED_SHEET_TAG)) {
        PixelText("Choose a seed", color = colors.textSecondary)
        picker.rows.forEach { row ->
            val enabled = row.locked == null
            val selected = row.cropId == chosen
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (selected) colors.selectedFill else colors.insetFill)
                    .border(scale.dp(1), if (selected) colors.selectedBorder else colors.insetBorder)
                    .clickable(enabled = enabled, role = Role.RadioButton) { chosen = row.cropId }
                    .semantics(mergeDescendants = true) {
                        contentDescription = listOfNotNull(row.name, row.meta, row.season, row.price, row.locked)
                            .joinToString(", ")
                        this.selected = selected
                    }
                    .padding(scale.dp(Spacing.Space1)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    PixelText(row.name, color = if (enabled) colors.textPrimary else colors.textDisabled)
                    PixelText(
                        row.locked ?: "${row.meta} · ${row.season}",
                        style = CuteTown.type.label,
                        color = when {
                            !enabled -> colors.textDisabled
                            row.bestNow -> colors.textSecondary
                            else -> colors.statusWarning
                        },
                    )
                }
                PixelText(row.price, color = if (enabled) colors.textPrimary else colors.textDisabled)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(picker.cost, style = CuteTown.type.label, color = colors.textSecondary)
            PixelButton(
                "Plant",
                { chosen?.let(onPlant) },
                Modifier.fillMaxWidth(),
                enabled = chosen != null,
            )
        }
    }
}

/** The seed picker's node (UI tests). */
const val SEED_SHEET_TAG = "seed-picker"

/** D-601's dark outline, so floats read on grass, dirt or crops. */
private val FLOAT_OUTLINE = Color(0xFF2B221C)
private const val FLOAT_MS = 800L
private const val FLOAT_FADE_MS = 300L
private const val MERGE_MS = 500L
private const val MAX_FLOATS = 3
private const val FLOAT_RISE = 12f
private const val FLOAT_LINE = 14

/** An effect missing from the atlas plays as a placeholder this long (4 x 100 ms). */
private const val FX_FRAMES = 4
private const val FX_FRAME_MS = 100
private const val CURSOR_ARM = 4f
private const val GROWING_PX = 8
private const val RIPE_PX = 14
