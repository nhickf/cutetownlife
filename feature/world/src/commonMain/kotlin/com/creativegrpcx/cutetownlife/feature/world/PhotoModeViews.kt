package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.ItemSlot
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.render.decodePng
import com.creativegrpcx.cutetownlife.core.render.encodePng
import com.creativegrpcx.cutetownlife.core.sim.PhotoFilter
import com.creativegrpcx.cutetownlife.core.sim.PhotoFrame
import com.creativegrpcx.cutetownlife.core.ui.ALBUM_TAB
import com.creativegrpcx.cutetownlife.core.ui.HIDE_CONTROLS
import com.creativegrpcx.cutetownlife.core.ui.PhotoPose
import com.creativegrpcx.cutetownlife.core.ui.PhotoSticker
import com.creativegrpcx.cutetownlife.core.ui.PhotoTab
import com.creativegrpcx.cutetownlife.core.ui.TAKE_ANOTHER
import com.creativegrpcx.cutetownlife.core.ui.USE_AS_EVIDENCE
import com.creativegrpcx.cutetownlife.core.ui.stickerLimitLine
import com.creativegrpcx.cutetownlife.core.ui.title
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// Photo mode on screen (CTL-953, D-1203): the camera's offset and zoom, a sticker drag and the flash are Compose state
// here (PhotoCameraState), never in the ViewModel's state. The world, its filter, the frame and the stickers are one
// graphics layer ([PhotoCameraState.layer]); the controls draw over it and never reach the shot.

/** A sticker being dragged or pinched: its position (fractions of the shot) and size, until the gesture ends. */
internal class StickerDrag(val index: Int, val x: Float, val y: Float, val scale: Float)

/** The camera and the shutter's helpers: pan (map px from the player's feet), zoom 1..3, drag and flash. */
internal class PhotoCameraState(val layer: GraphicsLayer) {
    var pan by mutableStateOf(Offset.Zero)
    var zoom by mutableIntStateOf(1)
    var zoomAccum = 1f
    var view by mutableStateOf(IntSize.Zero)
    var drag by mutableStateOf<StickerDrag?>(null)
    var flash by mutableFloatStateOf(0f)

    /** What the Walker last drew with (set each composition, read when the shutter goes): map origin and px an art px. */
    var originX = 0
    var originY = 0
    var drawUnit = 1

    /** The shutter, set by the controls for the keyboard (Space). */
    var shutter: (() -> Unit)? = null

    fun zoomTo(level: Int) {
        zoom = level.coerceIn(PHOTO_ZOOMS.first(), PHOTO_ZOOMS.last())
        zoomAccum = zoom.toFloat()
    }

    /** The shot (screen px) as map px. */
    fun shotInMap(shot: IntRect): PixelRect = PixelRect(
        originX + shot.left / drawUnit,
        originY + shot.top / drawUnit,
        shot.width / drawUnit,
        shot.height / drawUnit,
    )
}

/** The shot inside a [view] of screen px: the whole view inset [SHOT_INSET] art px (of [unit] px) on every side. */
internal fun photoShotRect(view: IntSize, unit: Int): IntRect {
    val inset = SHOT_INSET * unit
    return IntRect(
        inset,
        inset,
        (view.width - inset).coerceAtLeast(inset + 1),
        (view.height - inset).coerceAtLeast(inset + 1),
    )
}

/** A sticker's box (screen px) at ([x], [y]) of [shot] at [scale]. */
internal fun stickerRect(x: Float, y: Float, scale: Float, shot: IntRect, unit: Int): IntRect {
    val side = (STICKER_ART * scale * unit).roundToInt().coerceAtLeast(unit)
    val cx = shot.left + (x * shot.width).roundToInt()
    val cy = shot.top + (y * shot.height).roundToInt()
    return IntRect(cx - side / 2, cy - side / 2, cx - side / 2 + side, cy - side / 2 + side)
}

/** The bin's circle (screen px centre and radius) at the shot's right edge, middle. */
internal fun binCircle(shot: IntRect, unit: Int): Pair<Offset, Float> =
    Offset((shot.right - BIN_ART * unit).toFloat(), shot.center.y.toFloat()) to (BIN_ART * unit).toFloat()

/** [matrix] as a layer filter over this content, or this modifier unchanged for none. */
internal fun Modifier.photoColorMatrix(matrix: ColorMatrix?): Modifier = if (matrix == null) {
    this
} else {
    drawWithContent {
        val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(matrix) }
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
            drawContent()
            canvas.restore()
        }
    }
}

/** Records this content in [layer] and draws it: what the shutter reads back. */
internal fun Modifier.recordedIn(layer: GraphicsLayer): Modifier = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/**
 * The shot cut out of [source] at [crop] (screen px) and scaled up [factor] times with whole-pixel steps (nearest
 * neighbour), the picture the album keeps (D-1203).
 */
internal fun scaledShot(source: ImageBitmap, crop: IntRect, factor: Int = SHOT_FACTOR): ImageBitmap {
    val left = crop.left.coerceIn(0, source.width - 1)
    val top = crop.top.coerceIn(0, source.height - 1)
    val width = crop.width.coerceIn(1, source.width - left)
    val height = crop.height.coerceIn(1, source.height - top)
    val out = ImageBitmap(width * factor, height * factor)
    val paint = Paint().apply { filterQuality = FilterQuality.None }
    androidx.compose.ui.graphics.Canvas(out).drawImageRect(
        image = source,
        srcOffset = IntOffset(left, top),
        srcSize = IntSize(width, height),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(out.width, out.height),
        paint = paint,
    )
    return out
}

/** The PNG of the shot cut from the recorded [layer]: [crop] screen px at twice the size, or null when it can't be. */
internal suspend fun PhotoCameraState.takePng(crop: IntRect): ByteArray? =
    encodePng(scaledShot(layer.toImageBitmap(), crop))

// ---- In the shot: the frame and the stickers (drawn into the layer) ----

/** The frame and the stickers over the world, inside [shot] (screen px); part of what the shutter records. */
@Composable
internal fun PhotoShotOverlay(photo: PhotoModeUi, cam: PhotoCameraState, atlas: Atlas, shot: IntRect, unit: Int) {
    val density = LocalDensity.current
    fun dp(px: Int): Dp = with(density) { px.toDp() }
    Box(
        Modifier
            .offset { IntOffset(shot.left, shot.top) }
            .size(dp(shot.width), dp(shot.height))
            .clipToBounds(),
    ) {
        if (photo.frame == PhotoFrame.PLAIN) {
            Canvas(Modifier.fillMaxSize()) {
                val width = PLAIN_BORDER * unit.toFloat()
                drawRect(
                    Primitives.Cream100,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width),
                    style = Stroke(width),
                )
            }
        }
        photoBunting(photo.frame, photo.festival)?.let { name ->
            val sprite = atlas.sprites[name]
            val w = sprite?.w ?: BUNTING_W
            val h = sprite?.h ?: BUNTING_H
            repeat(ceil(shot.width / (w * unit).toFloat()).toInt()) { i ->
                Sprite(atlas, name, Modifier.offset { IntOffset(i * w * unit, 0) }.size(dp(w * unit), dp(h * unit)))
            }
        }
        if (photoParols(photo.frame, photo.festival)) {
            val side = dp(PAROL_ART * unit)
            Sprite(atlas, "Deco/Parol", Modifier.offset { IntOffset(unit, BUNTING_H * unit) }.size(side))
            Sprite(
                atlas,
                "Deco/Parol",
                Modifier.offset { IntOffset(shot.width - (PAROL_ART + 1) * unit, BUNTING_H * unit) }.size(side),
            )
        }
        photo.stickers.forEachIndexed { index, st ->
            val d = cam.drag?.takeIf { it.index == index }
            val r = stickerRect(d?.x ?: st.x, d?.y ?: st.y, d?.scale ?: st.scale, shot, unit)
            Box(
                Modifier.offset { IntOffset(r.left - shot.left, r.top - shot.top) }.size(dp(r.width), dp(r.height)),
            ) {
                StickerArt(st.kind, atlas)
            }
        }
    }
}

/** A sticker's picture filling its box. */
@Composable
private fun StickerArt(kind: PhotoSticker, atlas: Atlas) {
    val sprite = kind.sprite()
    if (sprite != null) {
        Sprite(atlas, sprite, Modifier.fillMaxSize())
    } else {
        // The star has no sprite: drawn from rows, as the design system's gold quality star.
        val colors = CuteTown.colors
        Canvas(Modifier.fillMaxSize()) {
            val cell = size.width / STAR_ROWS.maxOf { it.length }
            STAR_ROWS.forEachIndexed { y, row ->
                row.forEachIndexed { x, c ->
                    if (c != '.') {
                        drawRect(
                            if (c == '#') colors.qualityGold else colors.qualityOutline,
                            Offset(x * cell, y * cell),
                            Size(cell + 0.5f, cell + 0.5f),
                        )
                    }
                }
            }
        }
    }
}

private val STAR_ROWS = listOf(
    "....oo....",
    "....##....",
    "...o##o...",
    "oooo##oooo",
    "o########o",
    ".o######o.",
    "..o####o..",
    "..o####o..",
    ".o##oo##o.",
    ".oo....oo.",
)

/** The pose's emote over the player's head, still, drawn into the shot like any actor. */
@Composable
internal fun PoseEmote(pose: PhotoPose, atlas: Atlas, feet: PixelPoint, camera: PixelPoint, unit: Int) {
    val sprite = pose.emoteSprite() ?: return
    val density = LocalDensity.current
    val size = with(density) { (POSE_EMOTE * unit).toDp() }
    Sprite(
        atlas,
        sprite,
        Modifier
            .offset {
                IntOffset(
                    (feet.x - camera.x - POSE_EMOTE / 2) * unit,
                    (feet.y - camera.y - POSE_EMOTE_ABOVE) * unit,
                )
            }
            .size(size),
    )
}

// ---- The controls (never in the shot) ----

/**
 * Photo mode's controls over the world: the chip, the corner brackets, close and Hide, the zoom chips, the panel with
 * its tabs and the shutter, the sticker handles and the bin, the flash, and the card after the shutter. [atlas] draws
 * the sprites. Hidden controls leave only the flash and the card.
 */
@Composable
internal fun PhotoModeView(
    photo: PhotoModeUi,
    cam: PhotoCameraState?,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
    canShare: Boolean = true,
) {
    Box(modifier.fillMaxSize()) {
        if (cam != null && !photo.controlsHidden && photo.card == null) PhotoControls(photo, cam, atlas, onAction)
        photo.card?.let { PhotoCardView(it, onAction, Modifier.align(Alignment.Center)) }
        // The album (CTL-954) over the controls and the card.
        photo.album?.let { AlbumSheetView(it, onAction, canShare) }
        if (cam != null && cam.flash > 0f) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = cam.flash)))
        }
    }
}

@Composable
private fun PhotoControls(photo: PhotoModeUi, cam: PhotoCameraState, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val density = LocalDensity.current
    val unit = scale.px(density).roundToInt().coerceAtLeast(1)
    val shot = photoShotRect(cam.view, unit)
    val scope = rememberCoroutineScope()
    val shutter = {
        if (!photo.taking) {
            scope.launch { animate(1f, 0f, animationSpec = tween(FLASH_MS)) { v, _ -> cam.flash = v } }
            scope.launch {
                val png = cam.takePng(shot)
                onAction(WorldAction.Shutter(cam.shotInMap(shot), png))
            }
        }
    }
    SideEffect { cam.shutter = shutter }
    // The corner brackets, the stickers' selection and the bin: one canvas over the world.
    Canvas(Modifier.fillMaxSize()) {
        brackets(shot, unit)
        if (photo.tab == PhotoTab.STICKERS) {
            val (centre, radius) = binCircle(shot, unit)
            drawCircle(colors.panelFill, radius, centre)
            drawCircle(colors.panelBorder, radius, centre, style = Stroke(unit.toFloat()))
        }
        photo.selected?.let { i ->
            photo.stickers.getOrNull(i)?.let { st ->
                val d = cam.drag?.takeIf { it.index == i }
                val r = stickerRect(d?.x ?: st.x, d?.y ?: st.y, d?.scale ?: st.scale, shot, unit)
                drawRect(
                    colors.selectedBorder,
                    Offset(r.left.toFloat(), r.top.toFloat()),
                    Size(r.width.toFloat(), r.height.toFloat()),
                    style = Stroke(
                        unit.toFloat(),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(
                                4f * unit,
                                3f * unit,
                            ),
                        ),
                    ),
                )
            }
        }
    }
    if (photo.tab == PhotoTab.STICKERS) {
        photo.stickers.forEachIndexed { index, st ->
            val r = stickerRect(st.x, st.y, st.scale, shot, unit)
            Box(
                Modifier
                    .offset { IntOffset(r.left, r.top) }
                    .size(with(density) { r.width.toDp() }, with(density) { r.height.toDp() })
                    .testTag(photoStickerTag(index))
                    .stickerGestures(index, st, shot, unit, cam, onAction),
            )
        }
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(scale.dp(Spacing.Space1))) {
        PixelPanel(Modifier.align(Alignment.TopCenter), padding = Spacing.Space1) {
            PixelText(photo.chip, Modifier.testTag(PHOTO_CHIP_TAG))
        }
        PixelButton(
            "x",
            { onAction(WorldAction.ClosePhotoMode) },
            Modifier.align(Alignment.TopStart).testTag(PHOTO_CLOSE_TAG),
            contentDescription = "Close photo mode",
        )
        PixelButton(
            HIDE_CONTROLS,
            { onAction(WorldAction.HidePhotoControls) },
            Modifier.align(Alignment.TopEnd).testTag(PHOTO_HIDE_TAG),
        )
        SegmentedChoice(
            options = PHOTO_ZOOMS,
            selected = cam.zoom,
            onSelect = { cam.zoomTo(it) },
            label = { "${it}x" },
            // A fixed width: its chips weigh equally, so unconstrained they stretched across the whole shot.
            modifier = Modifier.align(Alignment.CenterStart).width(scale.dp(84)).testTag(PHOTO_ZOOM_TAG),
            contentDescription = "Zoom",
        )
        Column(
            Modifier.align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The newest photo at the left (opens the album); an empty cell on the right keeps the shutter centred.
                LastPhotoThumb(photo.last, onAction)
                ShutterButton(shutter, enabled = !photo.taking)
                Box(Modifier.size(scale.dp(SHUTTER_ART)))
            }
            PhotoPanel(photo, atlas, onAction)
        }
    }
}

/** A drag moves the sticker, a pinch sizes it; let go on the bin to remove it. The drag itself stays in [cam]. */
private fun Modifier.stickerGestures(
    index: Int,
    sticker: PhotoStickerUi,
    shot: IntRect,
    unit: Int,
    cam: PhotoCameraState,
    onAction: (WorldAction) -> Unit,
): Modifier = pointerInput(index, sticker, shot, unit) {
    awaitEachGesture {
        awaitFirstDown()
        onAction(WorldAction.SelectSticker(index))
        var x = sticker.x
        var y = sticker.y
        var size = sticker.scale
        var moved = false
        do {
            val event = awaitPointerEvent()
            if (event.changes.any { it.pressed }) {
                val pan = event.calculatePan()
                val zoom = event.calculateZoom()
                if (pan != Offset.Zero || zoom != 1f) {
                    x += pan.x / shot.width
                    y += pan.y / shot.height
                    size = (size * zoom).coerceIn(STICKER_MIN_SCALE, STICKER_MAX_SCALE)
                    cam.drag = StickerDrag(index, x, y, size)
                    moved = true
                    event.changes.forEach { it.consume() }
                }
            }
        } while (event.changes.any { it.pressed })
        if (moved) {
            val centre = Offset(shot.left + x * shot.width, shot.top + y * shot.height)
            val (bin, radius) = binCircle(shot, unit)
            if ((centre - bin).getDistance() <= radius) {
                onAction(WorldAction.RemoveSticker(index))
            } else {
                onAction(WorldAction.MoveSticker(index, x, y))
                onAction(WorldAction.ResizeSticker(index, size))
            }
        }
        cam.drag = null
    }
}

/** Cream corners around the shot, 8 art px long and 2 thick. */
private fun DrawScope.brackets(shot: IntRect, unit: Int) {
    val long = BRACKET_LONG * unit.toFloat()
    val thick = BRACKET_THICK * unit.toFloat()
    val l = shot.left.toFloat()
    val t = shot.top.toFloat()
    val r = shot.right.toFloat()
    val b = shot.bottom.toFloat()
    val cream = Primitives.Cream100
    for ((cx, dx) in listOf(l to 1f, r to -1f)) {
        for ((cy, dy) in listOf(t to 1f, b to -1f)) {
            drawRect(cream, Offset(minOf(cx, cx + dx * long), minOf(cy, cy + dy * thick)), Size(long, thick))
            drawRect(cream, Offset(minOf(cx, cx + dx * thick), minOf(cy, cy + dy * long)), Size(thick, long))
        }
    }
}

/** The newest photo, small, left of the shutter: a tap opens the album. Nothing while the album is empty. */
@Composable
private fun LastPhotoThumb(last: PhotoBytes?, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val side = scale.dp(SHUTTER_ART)
    if (last == null) {
        Box(Modifier.size(side))
        return
    }
    val picture = remember(last) { last.png?.let { decodePng(it) } }
    Box(
        Modifier
            .size(side)
            .testTag(ALBUM_THUMB_TAG)
            .border(scale.dp(1), colors.panelBorder)
            .background(colors.panelFillShade)
            .semantics { contentDescription = "Open the album" }
            .clickable { onAction(WorldAction.PhotoCardAlbum) },
    ) {
        if (picture != null) {
            Image(
                bitmap = picture,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.None,
            )
        }
    }
}

@Composable
private fun ShutterButton(onClick: () -> Unit, enabled: Boolean) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Box(
        Modifier
            .size(scale.dp(SHUTTER_ART))
            .testTag(PHOTO_SHUTTER_TAG)
            .semantics { contentDescription = "Take photo" }
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val u = size.width / SHUTTER_ART
            drawCircle(colors.panelBorder, size.width / 2)
            drawCircle(Primitives.Cream100, size.width / 2 - 2 * u)
            drawCircle(if (enabled) colors.buttonFill else colors.panelFillShade, size.width / 2 - 5 * u)
        }
    }
}

/** The panel at the bottom: the tabs and the strip of the open one. */
@Composable
private fun PhotoPanel(photo: PhotoModeUi, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    PixelPanel(
        Modifier.widthIn(max = scale.dp(PANEL_MAX_W)).fillMaxWidth().testTag(PHOTO_PANEL_TAG)
            .pointerInput(Unit) { detectTapGestures { } },
        padding = Spacing.Space1,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelTabs(
                labels = PhotoTab.entries.map { it.title() },
                selectedIndex = photo.tab.ordinal,
                onSelect = { onAction(WorldAction.SelectPhotoTab(PhotoTab.entries[it])) },
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            ) {
                when (photo.tab) {
                    PhotoTab.POSE -> PhotoPose.entries.forEach { pose ->
                        StripSlot(pose.title(), photo.pose == pose, {
                            onAction(WorldAction.PickPose(pose))
                        }, photoTag("pose", pose.name)) {
                            pose.emoteSprite()?.let { Sprite(atlas, it, Modifier.fillMaxSize()) }
                        }
                    }

                    PhotoTab.FILTER -> photo.filters.forEach { option ->
                        StripSlot(option.title, photo.filter == option.value, {
                            onAction(WorldAction.PickFilter(option.value))
                        }, photoTag("filter", option.value.name)) {
                            FilterSwatch(option.value, photo.season)
                        }
                    }

                    PhotoTab.FRAME -> photo.frames.forEach { option ->
                        StripSlot(option.title, photo.frame == option.value, {
                            onAction(WorldAction.PickFrame(option.value))
                        }, photoTag("frame", option.value.name)) {
                            photoBunting(option.value, photo.festival)?.let {
                                Sprite(atlas, it, Modifier.fillMaxSize())
                            }
                        }
                    }

                    PhotoTab.STICKERS -> PhotoSticker.entries.forEach { kind ->
                        StripSlot(kind.title(), false, {
                            onAction(WorldAction.AddSticker(kind))
                        }, photoTag("sticker", kind.name)) {
                            StickerArt(kind, atlas)
                        }
                    }

                    // The album is its own sheet (AlbumViews.kt); the strip stays empty under it.
                    PhotoTab.ALBUM -> Unit
                }
            }
            if (photo.tab == PhotoTab.STICKERS) {
                PixelText(
                    if (photo.stickers.size >= photo.stickerMax) {
                        stickerLimitLine(photo.stickerMax)
                    } else {
                        "${photo.stickers.size} of ${photo.stickerMax}"
                    },
                    color = CuteTown.colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun StripSlot(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    icon: @Composable () -> Unit,
) {
    val scale = CuteTown.scale
    Column(
        Modifier.testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        ItemSlot(label = title, icon = {
            Box(Modifier.size(scale.dp(SLOT_ICON))) { icon() }
        }, selected = selected, onClick = onClick)
        PixelText(title, maxLines = 1)
    }
}

/** A filter's swatch: the colour the matrix gives a mid cream, or a plain square for none. */
@Composable
private fun FilterSwatch(filter: PhotoFilter, season: Season) {
    val matrix = photoFilterMatrix(filter, season)
    val base = Primitives.Cream100
    val tinted = matrix?.let { m ->
        val v = m.values
        fun channel(row: Int) = (
            v[row * 5] * base.red + v[row * 5 + 1] * base.green + v[row * 5 + 2] * base.blue +
                v[row * 5 + 4] / 255f
            ).coerceIn(0f, 1f)
        Color(channel(0), channel(1), channel(2))
    } ?: base
    Canvas(Modifier.fillMaxSize()) { drawRect(tinted) }
}

/** The card after the shutter: the picture, its line, Take another and Album. */
@Composable
internal fun PhotoCardView(card: PhotoCardUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val picture = remember(card.photoId) { card.png?.let { decodePng(it) } }
    PixelPanel(modifier.testTag(PHOTO_CARD_TAG), padding = Spacing.Space2) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            picture?.let {
                Image(
                    bitmap = it,
                    contentDescription = "The photo you took",
                    modifier = Modifier.widthIn(max = scale.dp(CARD_PICTURE_W)).testTag(PHOTO_PICTURE_TAG),
                    filterQuality = FilterQuality.None,
                )
            }
            PixelText(card.line, Modifier.testTag(PHOTO_CARD_LINE_TAG))
            if (card.evidence != null) {
                PixelButton(
                    USE_AS_EVIDENCE,
                    { onAction(WorldAction.UsePhotoAsEvidence) },
                    Modifier.testTag(PHOTO_EVIDENCE_TAG),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                PixelButton(TAKE_ANOTHER, { onAction(WorldAction.TakeAnother) }, Modifier.testTag(PHOTO_ANOTHER_TAG))
                PixelButton(
                    ALBUM_TAB,
                    { onAction(WorldAction.PhotoCardAlbum) },
                    Modifier.testTag(PHOTO_ALBUM_TAG),
                    enabled = card.albumEnabled,
                )
            }
        }
    }
}

internal fun photoTag(kind: String, name: String) = "photo:$kind:$name"

internal fun photoStickerTag(index: Int) = "photo:sticker:$index"

internal const val PHOTO_CHIP_TAG = "photo:chip"
internal const val PHOTO_CLOSE_TAG = "photo:close"
internal const val PHOTO_HIDE_TAG = "photo:hide"
internal const val PHOTO_ZOOM_TAG = "photo:zoom"
internal const val PHOTO_SHUTTER_TAG = "photo:shutter"
internal const val PHOTO_PANEL_TAG = "photo:panel"
internal const val PHOTO_CARD_TAG = "photo:card"
internal const val PHOTO_CARD_LINE_TAG = "photo:card:line"
internal const val PHOTO_PICTURE_TAG = "photo:card:picture"
internal const val PHOTO_ANOTHER_TAG = "photo:card:another"
internal const val PHOTO_ALBUM_TAG = "photo:card:album"
internal const val PHOTO_EVIDENCE_TAG = "photo:card:evidence"

/** The shot's margin from the screen's edge, art px. */
private const val SHOT_INSET = 8

/** The shot is saved at this many times the screen's pixels. */
internal const val SHOT_FACTOR = 2
private const val FLASH_MS = 250
private const val BRACKET_LONG = 10
private const val BRACKET_THICK = 2
private const val PLAIN_BORDER = 3
private const val STICKER_ART = 16
private const val BIN_ART = 12
private const val BUNTING_W = 48
private const val BUNTING_H = 12
private const val PAROL_ART = 16
private const val POSE_EMOTE = 16
private const val POSE_EMOTE_ABOVE = 40
private const val SHUTTER_ART = 28
private const val SLOT_ICON = 16
private const val PANEL_MAX_W = 240
private const val CARD_PICTURE_W = 160
