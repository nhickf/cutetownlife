package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CtlColors
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QualityStar
import com.creativegrpcx.cutetownlife.core.designsystem.QualityTier
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.model.ContestKind
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.sim.Quality
import kotlinx.coroutines.delay

/**
 * The timing bar's state while a run plays (D-902): in Compose state, never in a StateFlow. The marker is its
 * offset from the zone's centre in art px (±[CONTEST_BAR_PX] / 2), [speed] a multiple of the base, [beats] the grades
 * so far.
 */
internal class ContestRunState(val rested: Boolean) {
    var marker by mutableFloatStateOf(-CONTEST_BAR_PX / 2f)
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    val beats = mutableStateListOf<Beat>()
    private var direction = 1f

    val done: Boolean get() = beats.size >= CONTEST_BEATS

    /** The marker moves [seconds] along the bar, turning at either end. */
    fun advance(seconds: Float) {
        if (done) return
        val half = CONTEST_BAR_PX / 2f
        var next = marker + direction * (CONTEST_BAR_PX / BASE_SWEEP_SECONDS) * speed * seconds
        if (next > half) {
            next = 2 * half - next
            direction = -1f
        } else if (next < -half) {
            next = -2 * half - next
            direction = 1f
        }
        marker = next
    }

    /** A tap: the beat at the marker, or null once ten are in. */
    fun beat(): Beat? {
        if (done) return null
        val grade = beatAt(marker)
        beats += grade
        speed = nextSpeed(speed, beats.toList())
        return grade
    }

    fun score(): Int = contestRunScore(beats.toList(), rested)
}

/**
 * The contest table's sheet (D-901): the rule, prizes and hours, then the bag's entries with their score preview and
 * **Enter** (judged) or the cost with **Auto** and **Play** (played); "You're entered. Results tonight." afterwards.
 * While the mini-game runs the timing card ([ContestPlayCard]) takes its place; [run] is its state.
 */
@Composable
internal fun ContestSheetView(
    sheet: ContestSheet,
    run: ContestRunState?,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val play = sheet.play
    if (play != null && run != null) {
        ContestPlayCard(sheet, play, run, onAction)
        return
    }
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = sheet.title,
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = modifier.testTag(CONTEST_SHEET_TAG),
        // CTL-955: the Photo contest is a second tab on a day it runs.
        tabs = sheet.photo?.let { { ContestTabs(sheet, onAction) } },
    ) {
        if (sheet.photoTab && sheet.photo != null) {
            PhotoContestTabView(sheet.photo, onAction)
            return@AdaptiveSheet
        }
        PixelText(sheet.subtitle, color = colors.textSecondary)
        PixelParagraph(sheet.rule)
        PixelText(sheet.prizes)
        PixelText(sheet.closes, color = colors.textSecondary)
        if (sheet.entered != null) {
            PixelText(sheet.entered, Modifier.testTag(CONTEST_ENTERED_TAG), color = colors.statusPositive)
            sheet.enteredScore?.let { PixelText("Your score: $it") }
            return@AdaptiveSheet
        }
        if (sheet.kind == ContestKind.JUDGED) {
            sheet.emptyLine?.let { PixelText(it, color = colors.textSecondary) }
            sheet.rows.forEach { row ->
                ContestRowView(row, enabled = sheet.canAct) {
                    onAction(WorldAction.SelectContestRow(row.itemId, row.quality))
                }
            }
        } else {
            sheet.cost?.let { PixelText(it) }
        }
        sheet.status?.let { PixelText(it, Modifier.testTag(CONTEST_STATUS_TAG), color = colors.statusWarning) }
        if (sheet.kind == ContestKind.JUDGED) {
            PixelButton(
                "Enter",
                { onAction(WorldAction.EnterJudged) },
                Modifier.fillMaxWidth().testTag(CONTEST_ENTER_TAG),
                enabled = sheet.canAct && sheet.choice != null,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelButton(
                    sheet.autoLabel ?: "Auto",
                    { onAction(WorldAction.AutoContest) },
                    Modifier.weight(1f).testTag(CONTEST_AUTO_TAG),
                    enabled = sheet.canAct,
                )
                PixelButton(
                    "Play",
                    { onAction(WorldAction.PlayContest) },
                    Modifier.weight(1f).testTag(CONTEST_PLAY_TAG),
                    enabled = sheet.canAct,
                )
            }
        }
    }
}

@Composable
internal fun ContestRowView(row: ContestRow, enabled: Boolean, onSelect: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (row.selected) colors.selectedFill else colors.insetFill)
            .border(scale.dp(1), if (row.selected) colors.selectedBorder else colors.insetBorder)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .semantics(mergeDescendants = true) {
                contentDescription = "${row.name}, ${row.quality.name.lowercase()}, score ${row.score}"
                this.selected = row.selected
            }
            .padding(scale.dp(Spacing.Space1))
            .testTag(CONTEST_ROW_TAG),
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelText("${row.name} ×${row.quantity}", Modifier.weight(1f))
        QualityStar(row.quality.tier())
        PixelText("Score ${row.score}", color = colors.textSecondary)
    }
}

private fun Quality.tier(): QualityTier = when (this) {
    Quality.NORMAL -> QualityTier.Normal
    Quality.SILVER -> QualityTier.Silver
    Quality.GOLD -> QualityTier.Gold
}

/**
 * The mini-game's card (D-902): the contest's dress (seedlings, lantern steps or hammer blows, one cell a beat), the
 * bar with the marker sliding over the Good and Perfect zones, and a tap, click, Space or the context button as a
 * beat. After ten beats the "Your run" card: the score, what Auto would give, **Enter score** or **Cancel**.
 */
@Composable
internal fun ContestPlayCard(
    sheet: ContestSheet,
    play: ContestPlay,
    run: ContestRunState,
    onAction: (WorldAction) -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val focus = remember { FocusRequester() }
    LaunchedEffect(play.serial) { runCatching { focus.requestFocus() } }
    Box(
        Modifier.fillMaxSize().background(colors.overlayScrim).safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        PixelPanel(
            Modifier
                .widthIn(max = scale.dp(PLAY_WIDTH))
                .testTag(if (play.runScore == null) CONTEST_PLAY_TAG_CARD else CONTEST_RUN_TAG)
                .focusRequester(focus)
                .focusable()
                .onKeyEvent { event ->
                    val beat = event.key == Key.Spacebar || event.key == Key.Enter || event.key == Key.E
                    if (beat && play.runScore == null) {
                        if (event.type == KeyEventType.KeyDown) run.beat()
                        true
                    } else {
                        false
                    }
                },
            padding = Spacing.Space3,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelText(sheet.title, style = CuteTown.type.title)
                val runScore = play.runScore
                if (runScore == null) {
                    PlayingBar(play, run)
                } else {
                    PixelText("Your run", style = CuteTown.type.title, color = colors.statusPositive)
                    PixelText("Score $runScore", Modifier.testTag(CONTEST_RUN_SCORE_TAG))
                    PixelText("Auto would give ${play.autoScore}", color = colors.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                        PixelButton(
                            "Enter score",
                            { onAction(WorldAction.EnterRunScore) },
                            Modifier.weight(1f).testTag(CONTEST_ENTER_SCORE_TAG),
                        )
                        PixelButton("Cancel", { onAction(WorldAction.CancelContestRun) }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayingBar(play: ContestPlay, run: ContestRunState) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val last = run.beats.lastOrNull()
    Column(
        Modifier.clickable(remember { MutableInteractionSource() }, indication = null) { run.beat() },
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
    ) {
        PixelText(playLabel(play.contest))
        PixelText(
            "Beat ${minOf(run.beats.size + 1, CONTEST_BEATS)} of $CONTEST_BEATS" +
                if (play.rested) " · rested +$RESTED_BONUS" else "",
            color = colors.textSecondary,
        )
        Canvas(Modifier.width(scale.dp(CONTEST_BAR_PX)).height(scale.dp(DRESS_HEIGHT)).testTag(CONTEST_DRESS_TAG)) {
            drawDress(play.contest, run.beats, run.marker, colors.run())
        }
        Canvas(Modifier.width(scale.dp(CONTEST_BAR_PX)).height(scale.dp(BAR_HEIGHT)).testTag(CONTEST_BAR_TAG)) {
            val unit = size.width / CONTEST_BAR_PX
            val colorsNow = colors
            drawRect(colorsNow.panelBorder)
            drawRect(
                colorsNow.gaugeTrack,
                Offset(unit, unit),
                Size(size.width - 2 * unit, size.height - 2 * unit),
            )
            val centre = size.width / 2
            drawRect(
                colorsNow.gaugeMid,
                Offset(centre - GOOD_HALF_PX * unit, unit),
                Size(2 * GOOD_HALF_PX * unit, size.height - 2 * unit),
            )
            drawRect(
                colorsNow.qualityGold,
                Offset(centre - PERFECT_HALF_PX * unit, unit),
                Size(2 * PERFECT_HALF_PX * unit, size.height - 2 * unit),
            )
            drawRect(
                colorsNow.textPrimary,
                Offset(centre + run.marker * unit - unit, 0f),
                Size(2 * unit, size.height),
            )
        }
        PixelText(
            when (last) {
                Beat.Perfect -> "Perfect! +${Beat.Perfect.points}"
                Beat.Good -> "Good +${Beat.Good.points}"
                Beat.Miss -> "Miss"
                null -> "Tap, click or press Space"
            },
            color = when (last) {
                Beat.Perfect -> colors.qualityGold
                Beat.Good -> colors.statusPositive
                Beat.Miss -> colors.statusDanger
                null -> colors.textSecondary
            },
        )
    }
}

/** The dress's three colours, read from the theme once a frame. */
private class RunColors(val hit: Color, val good: Color, val miss: Color, val empty: Color, val wood: Color)

private fun CtlColors.run() = RunColors(qualityGold, statusPositive, statusDanger, gaugeTrack, textSecondary)

/** What each contest says above its bar. */
internal fun playLabel(contest: String): String = when (contest) {
    "Rice-planting race" -> "Plant the rice!"
    "Lantern walk" -> "Mind the lantern!"
    "Repair-and-help" -> "Hammer the nails!"
    else -> "Keep the beat!"
}

/**
 * The run's dress, one cell a beat with simple shapes until art comes: a seedling fills a cell for each hit (the
 * rice-planting race), a step lights the path while the lantern flickers on a miss (the lantern walk), a nail goes
 * into the board, bent on a miss (repair-and-help).
 */
private fun DrawScope.drawDress(contest: String, beats: List<Beat>, marker: Float, c: RunColors) {
    val unit = size.width / CONTEST_BAR_PX
    val cell = CONTEST_BAR_PX / CONTEST_BEATS.toFloat() * unit
    if (contest ==
        "Repair-and-help"
    ) {
        drawRect(c.wood, Offset(0f, size.height * 0.55f), Size(size.width, size.height * 0.45f))
    }
    repeat(CONTEST_BEATS) { i ->
        val beat = beats.getOrNull(i)
        val x = i * cell
        val tint = when (beat) {
            Beat.Perfect -> c.hit
            Beat.Good -> c.good
            Beat.Miss -> c.miss
            null -> c.empty
        }
        when (contest) {
            "Rice-planting race" -> {
                // A seedling: stem and two leaves; a miss leaves a bare mound.
                if (beat == null || beat == Beat.Miss) {
                    drawRect(tint, Offset(x + cell * 0.3f, size.height * 0.8f), Size(cell * 0.4f, size.height * 0.2f))
                } else {
                    drawRect(tint, Offset(x + cell * 0.45f, size.height * 0.4f), Size(cell * 0.1f, size.height * 0.6f))
                    drawRect(tint, Offset(x + cell * 0.2f, size.height * 0.3f), Size(cell * 0.3f, size.height * 0.2f))
                    drawRect(tint, Offset(x + cell * 0.5f, size.height * 0.2f), Size(cell * 0.3f, size.height * 0.2f))
                }
            }

            "Lantern walk" -> {
                // A footstep a beat, alternating sides; the lantern at the end flickers after a miss.
                val side = if (i % 2 == 0) 0.15f else 0.45f
                drawRect(tint, Offset(x + cell * side, size.height * 0.45f), Size(cell * 0.35f, size.height * 0.5f))
                if (i == CONTEST_BEATS - 1) {
                    val flicker = beats.lastOrNull() == Beat.Miss && (marker / 8f).toInt() % 2 == 0
                    drawRect(
                        if (flicker) c.empty else c.hit,
                        Offset(x + cell * 0.2f, 0f),
                        Size(cell * 0.6f, size.height * 0.35f),
                    )
                }
            }

            "Repair-and-help" -> {
                // A nail in the board: flush for a hit, bent over for a miss, a bare spot yet to come.
                val head = if (beat == Beat.Miss) 0.3f else 0.2f
                drawRect(tint, Offset(x + cell * 0.35f, size.height * 0.15f), Size(cell * 0.3f, size.height * head))
                if (beat != null && beat != Beat.Miss) {
                    drawRect(tint, Offset(x + cell * 0.45f, size.height * 0.35f), Size(cell * 0.1f, size.height * 0.4f))
                }
                if (beat == Beat.Miss) {
                    drawRect(tint, Offset(x + cell * 0.45f, size.height * 0.4f), Size(cell * 0.4f, size.height * 0.1f))
                }
            }

            else -> drawRect(tint, Offset(x + cell * 0.2f, size.height * 0.2f), Size(cell * 0.6f, size.height * 0.6f))
        }
    }
}

/**
 * The results card (D-901): the festival and contest, the top three on ribbons (`Icon/Ribbon first|second|third`; the
 * text "1st" without the sprite), your place and score, the prize and reputation. A tap or **OK** closes it.
 */
@Composable
internal fun ContestResultsPanel(
    card: ContestResultsCard,
    atlas: Atlas,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(RESULTS_WIDTH)).testTag(CONTEST_RESULTS_TAG).clickable(onClick = onDismiss),
        padding = Spacing.Space3,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            PixelText(card.contest, style = CuteTown.type.title)
            PixelText(card.festival, color = colors.textSecondary)
            card.top.forEach { row ->
                Row(
                    Modifier.fillMaxWidth().background(if (row.you) colors.selectedFill else Color.Transparent)
                        .padding(vertical = scale.dp(1)),
                    horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val ribbon = row.ribbon
                    if (ribbon != null && ribbon in atlas.sprites) {
                        Sprite(atlas, ribbon, Modifier.size(scale.dp(RIBBON_SIZE)))
                    } else {
                        PixelText(ordinal(row.place), Modifier.widthIn(min = scale.dp(RIBBON_SIZE)))
                    }
                    PixelText(row.name, Modifier.weight(1f))
                    PixelText("${row.score}")
                }
            }
            PixelText(card.you, Modifier.testTag(CONTEST_PLACE_TAG), style = CuteTown.type.title)
            card.prize?.let { PixelText(it, color = colors.statusPositive) }
            card.reputation?.let { PixelText(it, color = colors.statusPositive) }
            PixelButton("OK", onDismiss, Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)))
        }
    }
}

/** Nodes for UI tests. */
const val CONTEST_SHEET_TAG = "contest-sheet"
const val CONTEST_ROW_TAG = "contest-row"
const val CONTEST_ENTER_TAG = "contest-enter"
const val CONTEST_AUTO_TAG = "contest-auto"
const val CONTEST_PLAY_TAG = "contest-play"
const val CONTEST_PLAY_TAG_CARD = "contest-play-card"
const val CONTEST_STATUS_TAG = "contest-status"
const val CONTEST_ENTERED_TAG = "contest-entered"
const val CONTEST_BAR_TAG = "contest-bar"
const val CONTEST_DRESS_TAG = "contest-dress"
const val CONTEST_RUN_TAG = "contest-run"
const val CONTEST_RUN_SCORE_TAG = "contest-run-score"
const val CONTEST_ENTER_SCORE_TAG = "contest-enter-score"
const val CONTEST_RESULTS_TAG = "contest-results"
const val CONTEST_PLACE_TAG = "contest-place"

/** The timing card's width, the bar's and dress's heights, the results card's width and ribbon size, art px. */
private const val PLAY_WIDTH = 150
private const val BAR_HEIGHT = 10
private const val DRESS_HEIGHT = 14
private const val RESULTS_WIDTH = 200
private const val RIBBON_SIZE = 16

/**
 * Runs the marker while [run] isn't done (a frame loop in Compose state), then, a moment after the tenth beat, sends the
 * run's score once. Keyed on [serial]: a new run restarts it.
 */
@Composable
internal fun RunLoop(serial: Int?, run: ContestRunState?, onDone: (Int) -> Unit) {
    LaunchedEffect(serial) {
        if (run == null) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (!run.done) {
            val now = withFrameMillis { it }
            run.advance((now - last) / 1000f)
            last = now
        }
        delay(RUN_END_PAUSE_MS)
        onDone(run.score())
    }
}

/** The pause after the tenth beat before the run card shows. */
private const val RUN_END_PAUSE_MS = 600L
