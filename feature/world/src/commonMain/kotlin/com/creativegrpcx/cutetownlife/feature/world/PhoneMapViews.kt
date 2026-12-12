package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Sprite

internal const val PHONE_MAP_TAG = "phone:map"

/** Test tag of a place's label chip under the Map. */
internal fun mapPlaceTag(name: String) = "phone:map:place:$name"

/** Test tag of a fix spot's request mark on the Map app (CTL-892). */
const val FIX_MARK_TAG = "phone:map:fix"

private const val FIX_MARK_SIZE = 8

/**
 * The Map app (CTL-820, D-202): the village drawn small from its Tiled map (flat colours by place, buildings and
 * walls over them, the selected place outlined in `selected/border`, a red pin for you), the places' labels as chips
 * under it, and the selected place's card. A tap on the map or a chip selects a place. No zoom yet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhoneMapView(map: PhoneMap, onAction: (WorldAction) -> Unit, atlas: Atlas = Atlas.Placeholder) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val border = colors.selectedBorder
    val pin = colors.statusDanger
    val fixDot = colors.statusWarning
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(map.width.toFloat() / map.height)
            .border(scale.dp(1), colors.insetBorder)
            .testTag(PHONE_MAP_TAG)
            .semantics { contentDescription = "Village map" }
            .pointerInput(map) {
                detectTapGestures { tap ->
                    val k = size.width.toFloat() / map.width
                    val at = PixelPoint((tap.x / k).toInt(), (tap.y / k).toInt())
                    // The smallest place under the tap (the bridge over the river, a house on the farm).
                    val hit = map.places.filter { at in it.rect }.minByOrNull { it.rect.w * it.rect.h }
                    onAction(WorldAction.SelectMapPlace(hit?.name))
                }
            },
    ) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(map.width.toFloat() / map.height)) {
            val k = size.width / map.width
            drawRect(GRASS)
            // Big places first, so the small ones inside them stay on top.
            map.places.sortedByDescending { it.rect.w * it.rect.h }.forEach { place ->
                val r = place.rect
                drawRect(place.kind.colour(), Offset(r.x * k, r.y * k), Size(r.w * k, r.h * k))
            }
            map.blocks.forEach { r ->
                drawRect(BLOCK, Offset(r.x * k, r.y * k), Size(r.w * k, r.h * k))
            }
            map.places.firstOrNull { it.name == map.selected }?.let { place ->
                val r = place.rect
                val line = scale.dpPerArtPx.toFloat() * density
                drawRect(
                    border,
                    Offset(r.x * k + line / 2, r.y * k + line / 2),
                    Size(r.w * k - line, r.h * k - line),
                    style = Stroke(width = line),
                )
            }
            // Fix spots you took (CTL-892): a warning dot unless the request mark is drawn over it below.
            if (REQUEST_MARK !in atlas.sprites) {
                map.fixMarks.forEach { spot ->
                    val unit = scale.dpPerArtPx.toFloat() * density
                    drawRect(fixDot, Offset(spot.x * k - 2 * unit, spot.y * k - 2 * unit), Size(4 * unit, 4 * unit))
                }
            }
            map.you?.let { you ->
                val unit = scale.dpPerArtPx.toFloat() * density
                val c = Offset(you.x * k, you.y * k)
                // A pin: a square head over a one-pixel stem, its tip on your tile.
                drawRect(pin, c + Offset(-2 * unit, -6 * unit), Size(4 * unit, 4 * unit))
                drawRect(pin, c + Offset(-0.5f * unit, -2 * unit), Size(unit, 2 * unit))
            }
        }
        if (REQUEST_MARK in atlas.sprites && map.fixMarks.isNotEmpty()) {
            BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(map.width.toFloat() / map.height)) {
                val size = scale.dp(FIX_MARK_SIZE)
                map.fixMarks.forEach { spot ->
                    Sprite(
                        atlas,
                        REQUEST_MARK,
                        Modifier.offset(maxWidth * spot.x / map.width - size / 2, maxWidth * spot.y / map.width - size)
                            .size(size)
                            .testTag(FIX_MARK_TAG),
                    )
                }
            }
        }
    }
    map.hint?.let { PixelText(it, color = colors.textSecondary) }
    map.card?.let { PlaceCardView(it) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        map.places.forEach { place ->
            val selected = place.name == map.selected
            Box(
                Modifier
                    .testTag(mapPlaceTag(place.name))
                    .background(if (selected) colors.selectedFill else colors.panelFill)
                    .border(scale.dp(1), if (selected) colors.selectedBorder else colors.insetBorder)
                    .clickable(onClickLabel = place.name, role = Role.Button) {
                        onAction(WorldAction.SelectMapPlace(place.name))
                    }
                    .padding(horizontal = scale.dp(2), vertical = scale.dp(1)),
            ) {
                PixelText(place.name)
            }
        }
    }
}

@Composable
private fun PlaceCardView(card: PlaceCard) {
    val scale = CuteTown.scale
    PixelPanel(Modifier.fillMaxWidth().testTag("phone:map:card"), style = PanelStyle.Inset) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(card.title)
            card.walk?.let { PixelText(it, color = CuteTown.colors.textSecondary) }
            card.stalls?.let { PixelText(it, color = CuteTown.colors.textSecondary) }
            card.rent?.let { PixelText(it, Modifier.testTag("phone:map:rent"), color = CuteTown.colors.textSecondary) }
        }
    }
}

// Placeholder colours from the palette until the map gets its own small art.
private val GRASS = Primitives.Leaf500
private val BLOCK = Primitives.Wood600

private fun PlaceKind.colour(): Color = when (this) {
    PlaceKind.Water -> Primitives.Water300
    PlaceKind.Field -> Primitives.Wood400
    PlaceKind.Open -> Primitives.Parchment300
    PlaceKind.Woods -> Primitives.Leaf700
    PlaceKind.Wood -> Primitives.Wood300
    PlaceKind.Building -> Primitives.Stone400
}
