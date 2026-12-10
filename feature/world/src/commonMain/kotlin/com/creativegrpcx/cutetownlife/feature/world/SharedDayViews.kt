package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterFacing
import com.creativegrpcx.cutetownlife.core.render.CharacterPose
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.characterSprites
import com.creativegrpcx.cutetownlife.core.render.prepare
import kotlinx.coroutines.delay

/** The shared day's nodes (UI tests). */
const val SLEEPING_TAG = "sleeping"
const val SLEEPING_ROW_TAG = "sleeping-row"
const val SLEEPING_PHONE_TAG = "sleeping-phone"
const val TIMER_CHIP_TAG = "timer-chip"
const val CONNECTION_LOST_TAG = "connection-lost"
const val CANT_REACH_TAG = "cant-reach"
const val CANT_REACH_TITLE_TAG = "cant-reach-title"
const val CANT_REACH_AGAIN_TAG = "cant-reach-again"
const val PLAYER_TAG_NODE = "player-tag"

/** Other players' sprite ids start here and go down, clear of the neighbours' (-1000 and down). */
private const val OTHER_PLAYER_SPRITE_BASE = 2000

/** The panel's width in art px, and how far over a character's feet a name tag floats. */
private const val SHARED_PANEL_WIDTH = 200
private const val TAG_WIDTH = 120
private const val TAG_ABOVE_FEET = 46
private const val TIMER_TICK_MS = 250L

/**
 * The other players on the map as actors (they join the depth sort; idle, facing down). Each look is prepared once
 * (recoloured creator layers, CTL-610), not per frame. They are never in the collision grid.
 */
@Composable
internal fun otherPlayerActors(players: List<OtherPlayerUi>, atlas: Atlas): List<MapSprite> {
    val looks = remember(atlas, players.map { it.playerId to it.look }) {
        players.associate { it.playerId to atlas.prepare(playerCharacterLook(atlas, it.look)) }
    }
    return players.flatMap { other ->
        val look = looks[other.playerId] ?: return@flatMap emptyList()
        characterSprites(
            -OTHER_PLAYER_SPRITE_BASE - other.index,
            other.name,
            look,
            CharacterPose.Idle,
            CharacterFacing.Down,
            other.at,
        )
    }
}

/** The name tags "Mara · Vendor" over the other players, placed from the [camera] (map px) at [unit] screen px an art px. */
@Composable
internal fun PlayerTags(players: List<OtherPlayerUi>, camera: PixelPoint, unit: Int) {
    val density = LocalDensity.current
    val width = with(density) { (TAG_WIDTH * unit).toDp() }
    players.forEach { other ->
        Box(
            Modifier
                .offset {
                    IntOffset(
                        (other.at.x - camera.x - TAG_WIDTH / 2) * unit,
                        (other.at.y - TAG_ABOVE_FEET - camera.y) * unit,
                    )
                }
                .width(width)
                .testTag("$PLAYER_TAG_NODE:${other.playerId}"),
        ) {
            NameTag(other.tag, Modifier.align(Alignment.Center))
        }
    }
}

/** D-704's name tag: a small panel with the name and role. */
@Composable
fun NameTag(text: String, modifier: Modifier = Modifier) {
    PixelPanel(modifier, padding = 1) { PixelText(text, maxLines = 1) }
}

/** The countdown's text, ticking in Compose state: "Day ends 1:58". */
@Composable
internal fun rememberTimerText(timer: TimerUi): String {
    var text by remember(timer) { mutableLongStateOf(timer.leftNow()) }
    LaunchedEffect(timer) {
        while (true) {
            text = timer.leftNow()
            delay(TIMER_TICK_MS)
        }
    }
    return timerLine(text)
}

/** The timer chip under the clock for players still up (D-1003). */
@Composable
internal fun TimerChipView(timer: TimerUi, modifier: Modifier = Modifier) {
    TimerChip(rememberTimerText(timer), modifier)
}

/** The chip itself: [text] is "Day ends 1:58". */
@Composable
fun TimerChip(text: String, modifier: Modifier = Modifier) {
    PixelPanel(modifier.testTag(TIMER_CHIP_TAG), padding = Spacing.Space1) {
        PixelText(text, color = CuteTown.colors.statusWarning)
    }
}

/**
 * Sleeping… (D-1003): over the world after you go to bed on a server, until the night comes. Everyone's status, the
 * host's timer once it runs and **Phone**. Nothing cancels it.
 */
@Composable
fun SleepingView(ui: SleepingUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Box(
        modifier
            .fillMaxSize()
            .background(colors.overlayScrim)
            .pointerInput(Unit) { detectTapGestures { } }
            .safeDrawingPadding()
            .padding(scale.dp(Spacing.Space2))
            .testTag(SLEEPING_TAG),
        contentAlignment = Alignment.Center,
    ) {
        PixelPanel(Modifier.widthIn(max = scale.dp(SHARED_PANEL_WIDTH)), padding = Spacing.Space3) {
            Column(
                Modifier.heightIn(max = scale.dp(SHARED_PANEL_WIDTH)),
                verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            ) {
                PixelText(ui.title, style = CuteTown.type.title)
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                ) {
                    ui.rows.forEach { row -> SleepRow(row) }
                }
                ui.timer?.let { PixelText(rememberTimerText(it), color = colors.statusWarning) }
                PixelButton(
                    "Phone",
                    { onAction(WorldAction.OpenPhone) },
                    Modifier.fillMaxWidth().testTag(SLEEPING_PHONE_TAG),
                )
            }
        }
    }
}

@Composable
private fun SleepRow(row: SleepRowUi) {
    val colors = CuteTown.colors
    Row(Modifier.fillMaxWidth().testTag(SLEEPING_ROW_TAG), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            PixelText(if (row.you) "${row.name} (you)" else row.name)
            PixelText(row.role, color = colors.textSecondary)
        }
        PixelText(
            row.status,
            color = if (row.status.startsWith("Up")) colors.statusWarning else colors.textSecondary,
        )
    }
}

/** "Connection lost · Trying again (2)…" over the dimmed world; input waits. */
@Composable
fun ConnectionLostBanner(text: String, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    Box(
        modifier
            .fillMaxSize()
            .background(CuteTown.colors.overlayScrim)
            .pointerInput(Unit) { detectTapGestures { } }
            .safeDrawingPadding()
            .padding(top = scale.dp(Spacing.Space4))
            .testTag(CONNECTION_LOST_TAG),
        contentAlignment = Alignment.TopCenter,
    ) {
        PixelPanel(padding = Spacing.Space2) {
            PixelText(text, color = CuteTown.colors.statusWarning)
        }
    }
}

/** "Can't reach Nhick's game": **Title** leaves, **Try again** reconnects. */
@Composable
fun CantReachSheet(ui: CantReachUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    Box(
        modifier
            .fillMaxSize()
            .background(CuteTown.colors.overlayScrim)
            .pointerInput(Unit) { detectTapGestures { } }
            .safeDrawingPadding()
            .padding(scale.dp(Spacing.Space2))
            .testTag(CANT_REACH_TAG),
        contentAlignment = Alignment.Center,
    ) {
        PixelPanel(Modifier.widthIn(max = scale.dp(SHARED_PANEL_WIDTH)), padding = Spacing.Space3) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelText(ui.title, style = CuteTown.type.title)
                PixelText(ui.message, color = CuteTown.colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                    PixelButton(
                        "Title",
                        { onAction(WorldAction.LeaveToTitle) },
                        Modifier.weight(1f).testTag(CANT_REACH_TITLE_TAG),
                    )
                    PixelButton(
                        "Try again",
                        { onAction(WorldAction.TryAgain) },
                        Modifier.weight(1f).testTag(CANT_REACH_AGAIN_TAG),
                    )
                }
            }
        }
    }
}
