package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.ItemSlot
import com.creativegrpcx.cutetownlife.core.designsystem.PesoGlyph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite

/** HUD/Clock (D-103): the time (warning colour after midnight), the weather icon and "Dry 14". */
@Composable
internal fun HudClock(hud: HudUi, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    PixelPanel(modifier, padding = Spacing.Space1) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(1))) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelText(
                    hud.time,
                    style = CuteTown.type.title,
                    color = if (hud.afterMidnight) CuteTown.colors.statusWarning else CuteTown.colors.textPrimary,
                )
                WeatherGlyph(hud.weather)
            }
            PixelText(hud.date, style = CuteTown.type.body, color = CuteTown.colors.textSecondary)
        }
    }
}

/** HUD/Status (D-103): the wallet, then the heart and a 48 px stamina bar (a tap shows the number). */
@Composable
internal fun HudStatus(hud: HudUi, onStamina: () -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    PixelPanel(modifier, padding = Spacing.Space1) {
        Column(
            verticalArrangement = Arrangement.spacedBy(scale.dp(2)),
            horizontalAlignment = Alignment.End,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PesoGlyph()
                // The glyph already says peso; the amount without its sign.
                PixelText(hud.cash.removePrefix("₱"), style = CuteTown.type.title)
            }
            Row(
                Modifier.clickable(onClickLabel = "Show stamina", onClick = onStamina),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(HEART, Primitives.Berry600)
                PixelProgressBar(
                    fraction = hud.stamina.toFloat() / hud.maxStamina.coerceAtLeast(1),
                    contentDescription = "Stamina",
                    widthArtPx = 48,
                )
            }
        }
    }
}

/**
 * The phone button (D-103): 24 x 24, Tab on desktop when the keyboard was used last. [glow] (CTL-819) outlines it in
 * the selected border colour with a dot in the corner while today's Village Daily is unread.
 */
@Composable
internal fun PhoneButton(keyHint: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, glow: Boolean = false) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Box(modifier) {
        PressablePanel(
            onClick,
            if (glow) "Phone, new Village Daily" else "Phone",
            Modifier.size(scale.dp(24)).then(
                if (glow) Modifier.border(scale.dp(1), colors.selectedBorder) else Modifier,
            ),
        ) {
            Glyph(PHONE, colors.textPrimary, Modifier.align(Alignment.Center))
            if (glow) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(scale.dp(4)).background(colors.selectedBorder),
                )
            }
        }
        if (keyHint) Keycap("Tab", Modifier.align(Alignment.BottomStart).offset(x = -scale.dp(Spacing.Space2)))
    }
}

/**
 * The context button (D-103): round, 34 px across, the verb inside; Disabled with the held tool's name ([held]) when
 * nothing is in reach, and Disabled with the reason ("Too tired") when the thing in reach can't be done (D-603): a
 * tap then shows the reason's numbers. The E keycap shows when the keyboard was used last.
 */
@Composable
internal fun ContextButton(
    inReach: InReach?,
    held: String,
    atlas: Atlas,
    keyHint: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val enabled = inReach != null && inReach.blocked == null
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val label = inReach?.blocked?.label ?: inReach?.verb?.label ?: held
    Box(
        modifier
            .size(scale.dp(CONTEXT_BUTTON))
            .hoverable(interaction, enabled)
            .clickable(
                interaction,
                indication = null,
                enabled = inReach != null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = when {
                    inReach == null -> "Nothing in reach"
                    inReach.blocked != null -> "${inReach.verb.label}: ${inReach.blocked.label}"
                    else -> inReach.verb.label
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val fill = when {
            !enabled -> colors.buttonFillDisabled
            pressed -> colors.buttonFillPressed
            hovered -> colors.buttonFillHover
            else -> colors.buttonFill
        }
        Canvas(Modifier.size(scale.dp(CONTEXT_BUTTON))) {
            val unit = size.width / CONTEXT_BUTTON
            drawCircle(colors.buttonBorder)
            drawCircle(fill, radius = size.width / 2 - unit)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val icon = when (inReach?.verb) {
                Verb.Sleep -> "Icon/Moon"
                Verb.Enter -> "Icon/Door"
                else -> null
            }
            if (icon != null && icon in atlas.sprites) Sprite(atlas, icon, Modifier.size(scale.dp(16)))
            // Inside the circle: no letter spacing and a word a line, so "Harvest" and "Too tired" fit.
            val style = CuteTown.type.label.copy(letterSpacing = 0.sp)
            label.uppercase().split(' ').forEach { word ->
                PixelText(
                    word,
                    style = style,
                    color = if (enabled) colors.textOnButton else colors.textDisabled,
                    outline = if (enabled) colors.textOnButtonOutline else null,
                    maxLines = 1,
                )
            }
        }
        if (keyHint && enabled) Keycap("E", Modifier.align(Alignment.TopStart))
    }
}

/**
 * The hotbar (D-103 addendum): 5 tool slots, a 4 px gap and the bag; 1-5 and B on desktop. A tool's condition is a
 * 1 px bar under its icon, amber when worn (D-401).
 */
@Composable
internal fun Hotbar(
    slots: List<HotbarSlot>,
    held: Int,
    keyHints: Boolean,
    onHold: (Int) -> Unit,
    onBag: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        slots.forEachIndexed { i, slot ->
            Box {
                ItemSlot(
                    label = slot.label,
                    selected = i == held,
                    icon = if (slot.short.isEmpty()) {
                        null
                    } else {
                        { PixelText(slot.short, Modifier.align(Alignment.Center), style = CuteTown.type.label) }
                    },
                    onClick = { onHold(i) },
                )
                slot.condition?.let { ConditionBar(it, slot.worn, Modifier.align(Alignment.BottomCenter)) }
                if (keyHints) Keycap("${i + 1}", Modifier.align(Alignment.TopStart))
            }
            if (i < slots.lastIndex) Spacer(Modifier.width(scale.dp(2)))
        }
        Spacer(Modifier.width(scale.dp(Spacing.Space1)))
        Box {
            ItemSlot(
                label = "Bag",
                icon = { Glyph(BAG, Primitives.Wood600, Modifier.align(Alignment.Center)) },
                onClick = onBag,
            )
            if (keyHints) Keycap("B", Modifier.align(Alignment.TopStart))
        }
    }
}

/** A tool's condition (D-401): 16 x 1 art px, 3 px above the slot's bottom; green, amber when [worn]. */
@Composable
private fun ConditionBar(condition: Int, worn: Boolean, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Canvas(modifier.padding(bottom = scale.dp(3)).size(scale.dp(16), scale.dp(1))) {
        drawRect(colors.gaugeTrack)
        val fill = if (worn) Primitives.GaugeAmber else colors.gaugeHigh
        drawRect(fill, size = Size(size.width * condition.coerceIn(0, 100) / 100f, size.height))
    }
}

/** A keycap hint (D-103): the key's name on a small inset. */
@Composable
internal fun Keycap(key: String, modifier: Modifier = Modifier) {
    PixelPanel(modifier, padding = 1) { PixelText(key, style = CuteTown.type.label) }
}

/** The floating joystick (D-103): 48 px across, the knob up to 16 px from its centre. Drawn in screen pixels. */
internal fun DrawScope.joystick(centre: Offset, knob: Offset, unit: Float, base: Color, knobColor: Color) {
    drawCircle(base.copy(alpha = 0.45f), radius = JOYSTICK_RADIUS * unit, center = centre)
    drawCircle(knobColor, radius = KNOB_RADIUS * unit, center = knob)
}

@Composable
private fun PressablePanel(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    PixelPanel(
        modifier
            .clickable(onClickLabel = description, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        padding = 0,
        content = content,
    )
}

/** The weather icon, drawn from the palette (the 16 x 16 art comes with the atlas later). */
@Composable
internal fun WeatherGlyph(weather: WeatherIcon) {
    val glyph = when (weather) {
        WeatherIcon.Clear -> SUN
        WeatherIcon.Rain -> RAIN
        WeatherIcon.ClearNight -> MOON
        WeatherIcon.Storm -> STORM
    }
    val color = when (weather) {
        WeatherIcon.Clear -> Primitives.Gold500
        WeatherIcon.Rain -> Primitives.Water500
        WeatherIcon.ClearNight -> Primitives.Stone400
        WeatherIcon.Storm -> STORM_COLOR
    }
    Glyph(glyph, color, Modifier.semantics { contentDescription = weather.label })
}

/** A tiny pixel glyph: '#' rows drawn in [color], one art px each. */
@Composable
internal fun Glyph(rows: List<String>, color: Color, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val w = rows.maxOf { it.length }
    Canvas(modifier.size(scale.dp(w), scale.dp(rows.size))) {
        val unit = size.height / rows.size
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, c ->
                if (c == '#') drawRect(color, Offset(x * unit, y * unit), Size(unit, unit))
            }
        }
    }
}

internal const val CONTEXT_BUTTON = 34
internal const val JOYSTICK_RADIUS = 24f
internal const val KNOB_RADIUS = 9f

/** How far the knob travels from the joystick's centre, art px (D-103). */
internal const val KNOB_TRAVEL = 16f

private val HEART = listOf(
    ".##.##.",
    "#######",
    "#######",
    ".#####.",
    "..###..",
    "...#...",
)

private val PHONE = listOf(
    "######",
    "#....#",
    "#....#",
    "#....#",
    "#....#",
    "#....#",
    "######",
    "##..##",
    "######",
)

private val BAG = listOf(
    "...##...",
    "..#..#..",
    ".######.",
    "########",
    "########",
    "########",
    ".######.",
)

private val SUN = listOf(
    "...#...",
    ".#...#.",
    "..###..",
    "#.###.#",
    "..###..",
    ".#...#.",
    "...#...",
)

private val MOON = listOf(
    "..###..",
    ".##....",
    "##.....",
    "##.....",
    "##.....",
    ".##....",
    "..###..",
)

private val RAIN = listOf(
    "..###..",
    ".#####.",
    "#######",
    ".......",
    "#..#..#",
    ".#..#..",
    "#..#..#",
)

/** A dark cloud with a bolt and slanted rain (D-206's storm icon), drawn like Rain. */
private val STORM = listOf(
    "..###..",
    ".#####.",
    "#######",
    "...#...",
    "#.##..#",
    "..#.#..",
    ".#...#.",
)

/** The storm colour: the Dusk world's deep water (no storm token in tokens.json yet). */
private val STORM_COLOR = Primitives.Water900
