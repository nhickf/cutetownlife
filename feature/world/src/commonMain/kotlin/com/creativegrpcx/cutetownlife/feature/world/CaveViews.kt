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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/**
 * A cave floor (D-1103), drawn from the engine's rocks as placeholder art until the atlas has the cave tiles: dark
 * earth, a rock a square (ore with a glint, a broken one dark, the ladder where a broken rock showed it), and the lamp's
 * warm circle when worn. **Back up** climbs out.
 */
@Composable
internal fun CaveFloorView(cave: CaveUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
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
                style = CuteTown.type.label,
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

                        else -> {
                            drawRect(Color(0xFF8A7F73), at, box)
                            if (rock.ore) drawRect(Color(0xFFF2D36B), at + Offset(cell * 0.45f, cell * 0.1f), box / 5f)
                        }
                    }
                }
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
        PixelText(sheet.worn, style = CuteTown.type.label, color = colors.textSecondary)
        PixelText(sheet.danger, style = CuteTown.type.label, color = colors.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            sheet.floors.forEach { floor ->
                PixelButton(
                    if (floor == 1) "Floor 1" else "Floor $floor",
                    { onAction(WorldAction.EnterCave(floor)) },
                    Modifier.weight(1f).testTag("$CAVE_START_TAG$floor"),
                )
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
                PixelText("Clock waits", style = CuteTown.type.label, color = colors.textSecondary)
                PixelText(prompt.text)
                prompt.danger?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
                PixelButton("Step back", { onAction(WorldAction.StepBack) }, Modifier.fillMaxWidth())
                PixelButton(
                    prompt.shore,
                    { onAction(WorldAction.ShoreUp) },
                    Modifier.fillMaxWidth().testTag(SHORE_UP_TAG),
                    enabled = prompt.canShore,
                )
                prompt.shoreNote?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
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
                    style = CuteTown.type.label,
                )
                (card.dropped.ifEmpty { listOf("Nothing was lost.") }).forEach {
                    PixelText(it, style = CuteTown.type.label, color = colors.textSecondary)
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
