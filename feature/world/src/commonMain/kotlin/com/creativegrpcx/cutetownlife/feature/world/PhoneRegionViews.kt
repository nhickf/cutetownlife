package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.GaugeLevel
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.PixelPoint

internal const val REGION_MAP_TAG = "phone:region"

/** Test tag of a region place's chip under the map. */
internal fun regionPlaceTag(place: RegionPlace) = "phone:region:place:${place.name}"

internal const val REGION_CARD_TAG = "phone:region:card"

/** How faded a closed place is drawn. */
private const val CLOSED_ALPHA = 0.4f

/**
 * The Map app's Region view (CTL-1000, D-1501): flat shapes (the sea, roads, the places; closed ones faded, the
 * selected one outlined, a pin at you), the place chips (a tap on the map or a chip selects), the card and, on a
 * server, who is where.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RegionMapView(map: RegionMap, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val border = colors.selectedBorder
    val pin = colors.statusDanger
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(map.width.toFloat() / map.height)
            .border(scale.dp(1), colors.insetBorder)
            .testTag(REGION_MAP_TAG)
            .semantics { contentDescription = "Region map" }
            .pointerInput(map) {
                detectTapGestures { tap ->
                    val k = size.width.toFloat() / map.width
                    val at = PixelPoint((tap.x / k).toInt(), (tap.y / k).toInt())
                    onAction(WorldAction.SelectRegionPlace(map.places.firstOrNull { at in it.rect }?.place))
                }
            },
    ) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(map.width.toFloat() / map.height)) {
            val k = size.width / map.width
            val unit = scale.dpPerArtPx.toFloat() * density
            drawRect(LAND)
            map.sea.let { r -> drawRect(SEA, Offset(r.x * k, r.y * k), Size(r.w * k, r.h * k)) }
            map.roads.forEach { road ->
                drawLine(
                    if (road.boat) BOAT_WAY else ROAD,
                    Offset(road.from.x * k, road.from.y * k),
                    Offset(road.to.x * k, road.to.y * k),
                    strokeWidth = 2 * unit,
                    pathEffect = if (road.boat) PathEffect.dashPathEffect(floatArrayOf(3 * unit, 3 * unit)) else null,
                )
            }
            map.places.forEach { place ->
                val r = place.rect
                val alpha = if (place.open) 1f else CLOSED_ALPHA
                drawRect(place.kind.colour(), Offset(r.x * k, r.y * k), Size(r.w * k, r.h * k), alpha = alpha)
            }
            map.places.firstOrNull { it.place == map.selected }?.let { place ->
                val r = place.rect
                drawRect(
                    border,
                    Offset(r.x * k + unit / 2, r.y * k + unit / 2),
                    Size(r.w * k - unit, r.h * k - unit),
                    style = Stroke(width = unit),
                )
            }
            map.places.firstOrNull { it.place == map.you }?.let { place ->
                val r = place.rect
                val c = Offset((r.x + r.w / 2f) * k, (r.y + r.h / 2f) * k)
                drawRect(pin, c + Offset(-2 * unit, -6 * unit), Size(4 * unit, 4 * unit))
                drawRect(pin, c + Offset(-0.5f * unit, -2 * unit), Size(unit, 2 * unit))
            }
        }
    }
    map.hint?.let { PixelText(it, color = colors.textSecondary) }
    map.card?.let { RegionCardView(it) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        map.places.forEach { place ->
            val selected = place.place == map.selected
            Box(
                Modifier
                    .testTag(regionPlaceTag(place.place))
                    .background(if (selected) colors.selectedFill else colors.panelFill)
                    .border(scale.dp(1), if (selected) colors.selectedBorder else colors.insetBorder)
                    .clickable(onClickLabel = place.place.title, role = Role.Button) {
                        onAction(WorldAction.SelectRegionPlace(place.place))
                    }
                    .padding(horizontal = scale.dp(2), vertical = scale.dp(1)),
            ) {
                PixelText(place.label, color = if (place.open) colors.textPrimary else colors.textSecondary)
            }
        }
    }
    map.who.forEach { PixelText(it, color = colors.textSecondary) }
}

@Composable
private fun RegionCardView(card: RegionCard) {
    val scale = CuteTown.scale
    PixelPanel(Modifier.fillMaxWidth().testTag(REGION_CARD_TAG), style = PanelStyle.Inset) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(card.title)
            card.progress?.let {
                PixelProgressBar(it, card.title, Modifier.fillMaxWidth(), level = GaugeLevel.High)
            }
            card.lines.forEach { PixelText(it, color = CuteTown.colors.textSecondary) }
            card.who.forEach { PixelText(it) }
        }
    }
}

// Placeholder colours from the palette until the region gets its own art (D-1501: flat shapes).
private val LAND = Primitives.Leaf500
private val SEA = Primitives.Water300
private val ROAD = Primitives.Parchment300
private val BOAT_WAY = Primitives.Parchment300

private fun RegionKind.colour(): Color = when (this) {
    RegionKind.Village -> Primitives.Wood400
    RegionKind.Town -> Primitives.Stone400
    RegionKind.Hills -> Primitives.Leaf700
    RegionKind.Shore -> Primitives.Wood300
    RegionKind.Island -> Primitives.Leaf700
}
