package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas

/**
 * A cave floor (D-1103), drawn from the engine's rocks as placeholder art until the atlas has the cave tiles: dark
 * earth, a rock a square (ore with a glint, a broken one dark, the ladder where a broken rock showed it), and the lamp's
 * warm circle when worn. **Back up** climbs out. CTL-964: from floor [DEEP_FLOOR] an unbroken rock is `Cave/Deep rock`
 * from the [atlas] (a darker square without it) and the floor takes `overlay/scrim` at 20%.
 */
@Composable
internal fun CaveFloorView(
    cave: CaveUi,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
    atlas: Atlas = Atlas.Placeholder,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val deepTint = colors.overlayScrim.copy(alpha = DEEP_TINT_ALPHA)
    val deepRock = atlas.sprites[DEEP_ROCK_SPRITE]
    val image = atlas.image
    PixelPanel(
        modifier.testTag(CAVE_FLOOR_TAG).semantics {
            contentDescription = "${cave.chip}. Finds here: ${cave.band}."
        },
        padding = Spacing.Space2,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(cave.chip)
            PixelText(
                "Finds: ${cave.band}" + if (cave.elevator) " · Elevator floor" else "",
                color = colors.textSecondary,
            )
            Canvas(Modifier.width(scale.dp(CAVE_WIDTH)).height(scale.dp(CAVE_HEIGHT))) {
                drawRect(Color(0xFF2B2420))
                val cols = CAVE_COLUMNS
                val cell = size.width / cols
                cave.rocks.forEachIndexed { i, rock ->
                    val at = Offset((i % cols) * cell + cell * 0.1f, (i / cols) * cell + cell * 0.1f)
                    val box = Size(cell * 0.8f, cell * 0.8f)
                    when {
                        rock.ladder -> {
                            drawRect(Color(0xFF3B322B), at, box)
                            drawRect(Color(0xFFC89B5A), at + Offset(cell * 0.3f, 0f), Size(cell * 0.2f, box.height))
                        }

                        rock.broken -> drawRect(Color(0xFF3B322B), at, box)

                        cave.deep && image != null && deepRock != null -> {
                            drawImage(
                                image = image,
                                srcOffset = IntOffset(deepRock.x, deepRock.y),
                                srcSize = IntSize(deepRock.frameWidth, deepRock.h),
                                dstOffset = IntOffset(at.x.toInt(), at.y.toInt()),
                                dstSize = IntSize(box.width.toInt(), box.height.toInt()),
                                filterQuality = FilterQuality.None,
                            )
                            if (rock.ore) drawRect(Color(0xFFF2D36B), at + Offset(cell * 0.45f, cell * 0.1f), box / 5f)
                        }

                        else -> {
                            drawRect(Color(if (cave.deep) 0xFF5E564E else 0xFF8A7F73), at, box)
                            if (rock.ore) drawRect(Color(0xFFF2D36B), at + Offset(cell * 0.45f, cell * 0.1f), box / 5f)
                        }
                    }
                }
                if (cave.deep) drawRect(deepTint)
                if (cave.lamp) {
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color.Transparent, Color(0xCC000000)),
                            center = center,
                            radius = size.minDimension * 0.75f,
                        ),
                    )
                }
            }
            PixelButton(cave.leave, { onAction(WorldAction.LeaveCave) }, Modifier.fillMaxWidth())
        }
    }
}

/** The cave mouth's sheet (D-1103): where to start, what you wear, the world's danger. **Go down** per start. */
@Composable
internal fun CaveMouthSheetView(sheet: CaveMouthSheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "The cave",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(CAVE_SHEET_TAG),
    ) {
        PixelText(sheet.note)
        PixelText(sheet.worn, color = colors.textSecondary)
        PixelText(sheet.danger, color = colors.textSecondary)
        // CTL-964: floor 1 and the elevators to 40 wrap into rows of five (two rows on a phone), numbers only.
        val wraps = sheet.floors.size > CAVE_CHIPS_PER_ROW
        if (wraps) PixelText(CAVE_START_LINE, color = colors.textSecondary)
        caveFloorRows(sheet.floors).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                row.forEach { floor ->
                    PixelButton(
                        if (wraps) "$floor" else "Floor $floor",
                        { onAction(WorldAction.EnterCave(floor)) },
                        Modifier.weight(1f).testTag("$CAVE_START_TAG$floor"),
                    )
                }
                // Keep the last row's chips the width of the full rows'.
                if (wraps) repeat(CAVE_CHIPS_PER_ROW - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * The cave-in prompt (D-1103): over the dimmed world, the clock waiting ("Clock waits"). Three full-width answers:
 * **Step back**, **Shore up** (Disabled with "No support beams") and **Keep swinging**.
 */
@Composable
internal fun CaveInPrompt(prompt: CaveInUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000)).safeDrawingPadding().testTag(CAVE_IN_TAG),
        contentAlignment = Alignment.Center,
    ) {
        PixelPanel(padding = Spacing.Space3) {
            Column(
                Modifier.width(scale.dp(PROMPT_WIDTH)),
                verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            ) {
                PixelText(prompt.caption, color = colors.textSecondary)
                PixelText("Clock waits", color = colors.textSecondary)
                PixelText(prompt.text)
                prompt.danger?.let { PixelText(it, color = colors.textSecondary) }
                PixelButton("Step back", { onAction(WorldAction.StepBack) }, Modifier.fillMaxWidth())
                PixelButton(
                    prompt.shore,
                    { onAction(WorldAction.ShoreUp) },
                    Modifier.fillMaxWidth().testTag(SHORE_UP_TAG),
                    enabled = prompt.canShore,
                )
                prompt.shoreNote?.let { PixelText(it, color = colors.textSecondary) }
                PixelButton("Keep swinging", { onAction(WorldAction.KeepSwinging) }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** "Hurt in a cave-in" (D-1103): carried out, what was dropped, and **Health Worker** or **Rest a day**. */
@Composable
internal fun InjuryCardView(card: InjuryCard, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000)).safeDrawingPadding().testTag(INJURY_TAG),
        contentAlignment = Alignment.Center,
    ) {
        PixelPanel(padding = Spacing.Space3) {
            Column(
                Modifier.width(scale.dp(PROMPT_WIDTH)),
                verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            ) {
                PixelText("Hurt in a cave-in")
                PixelText(
                    "You were carried out with ${card.stamina} stamina. You dropped some ore.",
                )
                (card.dropped.ifEmpty { listOf("Nothing was lost.") }).forEach {
                    PixelText(it, color = colors.textSecondary)
                }
                PixelButton(
                    "Health Worker ${card.fee}",
                    { onAction(WorldAction.TreatInjury) },
                    Modifier.fillMaxWidth(),
                    enabled = card.canPay,
                )
                PixelButton("Rest a day", { onAction(WorldAction.RestADay) }, Modifier.fillMaxWidth())
            }
        }
    }
}

private const val CAVE_COLUMNS = 4

/** The deep floors' tint: `overlay/scrim` at 20% (CTL-964). */
private const val DEEP_TINT_ALPHA = 0.2f
private const val CAVE_WIDTH = 128
private const val CAVE_HEIGHT = 96
private const val PROMPT_WIDTH = 200

/** The cave's views (UI tests). */
const val CAVE_FLOOR_TAG = "cave-floor"
const val CAVE_SHEET_TAG = "cave-sheet"
const val CAVE_START_TAG = "cave-start-"
const val CAVE_IN_TAG = "cave-in"
const val SHORE_UP_TAG = "shore-up"
const val INJURY_TAG = "injury-card"
