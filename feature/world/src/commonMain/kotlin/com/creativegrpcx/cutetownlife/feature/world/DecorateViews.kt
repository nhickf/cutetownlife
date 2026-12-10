package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.MapView
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.cameraOrigin
import com.creativegrpcx.cutetownlife.core.ui.WALL_SPOT
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Decorate mode (CTL-856, D-805): "Decorate" and **Done** on top, the room zoomed out to fit (never below 1 dp an art
 * px; a room that still doesn't fit pans to the piece in hand) with a faint grid over the floor and the held piece's
 * footprint green or red, and the furniture box with Flip, Store and Place: a bottom panel in portrait, the
 * [AdaptiveSheet] side panel in landscape and on desktop ([layout] overrides the choice). Touch: a tap picks a piece
 * up, a drag moves it, a tap puts it down. Desktop: the piece follows the mouse, a click places, a right-click
 * stores, R flips. The drag position stays here; the view model hears only each tile crossed.
 */
@Composable
internal fun DecorateView(
    decorate: DecorateUi,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    layout: SheetLayout? = null,
    /** CTL-955: the PNGs of the framed photos (WorldUiState.photoFiles), drawn inside their frames. */
    files: AlbumFiles = AlbumFiles(),
) {
    val scale = CuteTown.scale
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Primitives.Wood900)
            .testTag(DECORATE_TAG)
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.R -> onAction(WorldAction.FlipPiece)
                    Key.Enter, Key.Spacebar -> onAction(WorldAction.PlacePiece)
                    Key.Delete, Key.Backspace -> onAction(WorldAction.StorePiece)
                    else -> return@onKeyEvent false
                }
                true
            },
    ) {
        val chosen = layout ?: SheetLayout.of(maxWidth, maxHeight)
        if (chosen == SheetLayout.Side) {
            Box(Modifier.fillMaxSize().padding(end = scale.dp(DECORATE_SIDE_WIDTH))) {
                DecorateRoom(decorate, atlas, files, onAction)
                DecorateTopBar(onAction, Modifier.align(Alignment.TopCenter))
            }
            AdaptiveSheet(
                title = "Furniture box",
                onDismiss = { onAction(WorldAction.CloseDecorate) },
                layout = SheetLayout.Side,
                sideWidth = DECORATE_SIDE_WIDTH,
                footer = { HeldControls(decorate.held, onAction) },
            ) { BoxList(decorate, atlas, files, onAction) }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    DecorateRoom(decorate, atlas, files, onAction)
                    DecorateTopBar(onAction, Modifier.align(Alignment.TopCenter))
                }
                PixelPanel(Modifier.fillMaxWidth().testTag("decorate:box")) {
                    Column(
                        Modifier.safeDrawingPadding(),
                        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                    ) {
                        PixelText("Furniture box", style = CuteTown.type.title)
                        Column(
                            Modifier.heightIn(max = scale.dp(BOX_LIST_MAX)).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                        ) { BoxList(decorate, atlas, files, onAction) }
                        HeldControls(decorate.held, onAction)
                    }
                }
            }
        }
    }
}

/** "Decorate" and **Done** over the top of the room. */
@Composable
private fun DecorateTopBar(onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    Row(
        modifier.fillMaxWidth().safeDrawingPadding().padding(scale.dp(Spacing.Space1)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelPanel(padding = Spacing.Space1) { PixelText("Decorate", style = CuteTown.type.title) }
        Box(Modifier.weight(1f))
        PixelButton("Done", { onAction(WorldAction.CloseDecorate) })
    }
}

/** Every piece in the box with its count; a tap takes one out into the hand. */
@Composable
private fun ColumnScope.BoxList(
    decorate: DecorateUi,
    atlas: Atlas,
    files: AlbumFiles,
    onAction: (WorldAction) -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    if (decorate.box.isEmpty() && decorate.frameBox.isEmpty()) {
        PixelText(
            "The box is empty. Buy furniture at the Hardware Store.",
            color = colors.textSecondary,
        )
    }
    decorate.box.forEach { piece ->
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.insetFill)
                .border(scale.dp(1), colors.insetBorder)
                .clickable { onAction(WorldAction.TakeFromBox(piece.kind)) }
                .padding(scale.dp(Spacing.Space1))
                .testTag("decorate:box:${piece.kind.name}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            FurnitureIcon(atlas, piece.sprite)
            PixelText(piece.name, Modifier.weight(1f))
            PixelText("× ${piece.count}", color = colors.textSecondary)
        }
    }
    // CTL-955: each arrived frame is its own entry, its photo small inside the frame (the sprite alone when the file
    // is missing).
    decorate.frameBox.forEach { frame ->
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.insetFill)
                .border(scale.dp(1), colors.insetBorder)
                .clickable { onAction(WorldAction.TakeFrame(frame.frameId)) }
                .padding(scale.dp(Spacing.Space1))
                .testTag("$DECORATE_FRAME_TAG:${frame.frameId}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            FramedPhotoPicture(frame.size, files[frame.photoId], atlas)
            PixelText(frame.name, Modifier.weight(1f))
            PixelText(frame.photoId, color = colors.textSecondary)
        }
    }
}

/** The piece in hand: its name and green or red line, then Flip, Store and Place; a hint while nothing is held. */
@Composable
private fun HeldControls(held: HeldPiece?, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        if (held == null) {
            PixelText(
                "Tap a piece in the box or in the room to pick it up.",
                color = colors.textSecondary,
            )
            return@Column
        }
        PixelText("${held.name} · ${held.kind.footprintLabel}")
        // CTL-955: a frame only hangs on the back wall.
        if (held.frameId != null && held.fits) PixelText(WALL_SPOT, color = colors.textSecondary)
        PixelText(
            held.refusal ?: "Fits here.",
            color = if (held.fits) colors.statusPositive else colors.statusDanger,
        )
        held.storeBlocked?.let { PixelText(it, color = colors.textSecondary) }
        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelButton("Flip", { onAction(WorldAction.FlipPiece) }, Modifier.weight(1f))
            PixelButton(
                "Store",
                { onAction(WorldAction.StorePiece) },
                Modifier.weight(1f),
                enabled = held.storeBlocked == null,
            )
            PixelButton("Place", { onAction(WorldAction.PlacePiece) }, Modifier.weight(1f), enabled = held.fits)
        }
    }
}

/** The room, the grid, the piece in hand and its footprint, and the pointer that moves it. */
@Composable
private fun DecorateRoom(decorate: DecorateUi, atlas: Atlas, files: AlbumFiles, onAction: (WorldAction) -> Unit) {
    val density = LocalDensity.current
    val indoor = CuteTown.scale.px(density).roundToInt().coerceAtLeast(1)
    // ×1 is one dp an art px: the furthest Decorate zooms out (D-805).
    val least = density.density.roundToInt().coerceIn(1, indoor)
    val colors = CuteTown.colors
    val map = decorate.map
    val held = decorate.held
    val actions by rememberUpdatedState(onAction)
    val holding by rememberUpdatedState(held != null)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val fit = floor(minOf(w / map.pixelWidth.toFloat(), h / map.pixelHeight.toFloat())).toInt()
        val unit = fit.coerceIn(least, indoor)
        // The room centred; one that doesn't fit pans to the piece in hand.
        val focus = held?.rect(map)?.let { PixelPoint(it.x + it.w / 2, it.y + it.h / 2) }
            ?: PixelPoint(map.pixelWidth / 2, map.pixelHeight / 2)
        val viewW = ceil(w / unit.toFloat()).toInt()
        val viewH = ceil(h / unit.toFloat()).toInt()
        val camera = cameraOrigin(focus, viewW, viewH, map.pixelWidth, map.pixelHeight)
        val origin by rememberUpdatedState(camera)
        val unitNow by rememberUpdatedState(unit)
        val actor = held?.let {
            listOf(MapSprite(HELD_ID, it.name, it.kind.sprite, it.rect(map), flipped = it.flipped))
        }.orEmpty()
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(map) {
                    awaitPointerEventScope {
                        var down: Offset? = null
                        var dragged = false
                        var last: Tile? = null
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: continue
                            val tile = Tile(
                                origin.x + (change.position.x / unitNow).toInt(),
                                origin.y + (change.position.y / unitNow).toInt(),
                            )
                            when (event.type) {
                                PointerEventType.Press -> if (event.buttons.isSecondaryPressed) {
                                    down = null
                                    actions(WorldAction.StorePiece)
                                } else {
                                    down = change.position
                                    dragged = false
                                }

                                PointerEventType.Move -> {
                                    val from = down
                                    val slop = viewConfiguration.touchSlop
                                    if (from != null && (change.position - from).getDistance() > slop) dragged = true
                                    // A mouse moves the piece by hovering; a finger by dragging.
                                    val follows = dragged || (from == null && change.type == PointerType.Mouse)
                                    if (holding && follows && tile != last) {
                                        last = tile
                                        actions(WorldAction.HoverPiece(tile))
                                    }
                                }

                                PointerEventType.Release -> {
                                    if (down != null && !dragged) actions(WorldAction.DecorateTap(tile))
                                    down = null
                                    dragged = false
                                }
                            }
                            change.consume()
                        }
                    }
                },
        ) {
            MapView(map, atlas, focus, Modifier.fillMaxSize(), actors = actor, unitPx = unit)
            // CTL-955: the photos inside the frames already hung.
            FramePhotosLayer(decorate.frames, files, atlas, map, camera, unit)
            Canvas(Modifier.fillMaxSize()) {
                val u = unit.toFloat()
                fun at(t: Tile) = Offset((t.x * map.tileWidth - camera.x) * u, (t.y * map.tileHeight - camera.y) * u)
                val tile = Size(map.tileWidth * u, map.tileHeight * u)
                // A frame in hand: the back wall's row is where it can go (faint green).
                if (held?.frameId != null) {
                    decorate.wall.forEach { t ->
                        drawRect(colors.statusPositive.copy(alpha = GRID_ALPHA), at(t), tile)
                    }
                }
                // The faint grid over the floor's 16 px tiles (cream, 18%).
                decorate.floor.forEach { t ->
                    drawRect(Primitives.Cream100.copy(alpha = GRID_ALPHA), at(t), tile, style = Stroke(1f))
                }
                held?.let { piece ->
                    val tone = if (piece.fits) colors.statusPositive else colors.statusDanger
                    piece.footprint.forEach { t ->
                        drawRect(tone.copy(alpha = FOOTPRINT_ALPHA), at(t), tile)
                        drawRect(tone, at(t), tile, style = Stroke(u))
                    }
                }
            }
        }
    }
}

/** The Decorate button under the wallet (D-805; desktop F). */
@Composable
internal fun DecorateButton(keyHint: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    PixelButton(if (keyHint) "Decorate · F" else "Decorate", onClick, modifier.testTag("decorate:open"))
}

/** Decorate mode's root node (UI tests send keys to it). */
const val DECORATE_TAG = "decorate"

/** A framed photo's entry in the furniture box (CTL-955): `decorate:frame:<frameId>`. */
const val DECORATE_FRAME_TAG = "decorate:frame"

/** The side panel in landscape and on desktop, art px. */
private const val DECORATE_SIDE_WIDTH = 180

/** The box list's height in the bottom panel before it scrolls, art px. */
private const val BOX_LIST_MAX = 84

/** D-805's grid: cream at 18%. */
private const val GRID_ALPHA = 0.18f

/** The footprint's fill under the piece in hand. */
private const val FOOTPRINT_ALPHA = 0.4f

/** The piece in hand's sprite id, clear of the maps' and the placements'. */
private const val HELD_ID = -50
