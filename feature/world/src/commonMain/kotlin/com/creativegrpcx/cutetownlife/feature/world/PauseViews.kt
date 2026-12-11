package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.ui.ControlRow
import com.creativegrpcx.cutetownlife.core.ui.KEYBOARD_CONTROLS
import com.creativegrpcx.cutetownlife.core.ui.MOUSE_CONTROLS
import com.creativegrpcx.cutetownlife.core.ui.REBINDING_LATER

/**
 * The pause menu over the dimmed world (D-802): the scrim takes every touch, so nothing under it moves. **Paused**,
 * Resume (focused first), Settings, Controls, Save and quit, Quit to desktop ([quitToDesktop], desktop only) and the
 * last autosave line; or the Controls list in its place.
 */
@Composable
internal fun PauseOverlay(menu: PauseMenu, quitToDesktop: Boolean, onAction: (WorldAction) -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(CuteTown.colors.overlayScrim)
            .testTag(PAUSE_TAG)
            // Taps on the dimmed world do nothing: the world waits (D-802).
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.Center) {
            val leave = menu.leave
            val players = menu.players
            if (menu.controls) {
                ControlsPanel(onBack = { onAction(WorldAction.Back) })
            } else if (players != null) {
                PlayersPanel(players, onAction)
            } else if (leave != null) {
                LeaveSheet(leave, onAction)
            } else {
                PausePanel(menu, quitToDesktop, onAction)
            }
        }
    }
}

@Composable
private fun PausePanel(menu: PauseMenu, quitToDesktop: Boolean, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val resume = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { resume.requestFocus() } }
    PixelPanel(Modifier.width(scale.dp(PAUSE_WIDTH)).testTag(PAUSE_PANEL_TAG), padding = Spacing.Space3) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PixelText("Paused", style = CuteTown.type.title)
            val enabled = !menu.saving
            val wide = Modifier.fillMaxWidth()
            PixelButton(
                "Resume",
                { onAction(WorldAction.Resume) },
                wide.focusRequester(resume),
                enabled = enabled,
            )
            PixelButton("Settings", { onAction(WorldAction.OpenSettings) }, wide, enabled = enabled)
            PixelButton("Controls", { onAction(WorldAction.OpenControls) }, wide, enabled = enabled)
            // CTL-992: everyone in the world, on a server.
            if (menu.playersButton) {
                PixelButton(
                    PLAYERS_TITLE,
                    { onAction(WorldAction.OpenPlayers) },
                    wide.testTag(PAUSE_PLAYERS_TAG),
                    enabled = enabled,
                )
            }
            PixelButton(
                if (menu.saving) "Saving…" else "Save and quit",
                { onAction(WorldAction.SaveAndQuit) },
                wide,
                enabled = enabled,
            )
            if (quitToDesktop) {
                PixelButton("Quit to desktop", { onAction(WorldAction.QuitToDesktop) }, wide, enabled = enabled)
            }
            if (menu.leaveGame) {
                PixelButton(
                    LEAVE_TITLE,
                    { onAction(WorldAction.OpenLeaveGame) },
                    wide.testTag(PAUSE_LEAVE_TAG),
                    enabled = enabled,
                )
            }
            menu.saved?.let { PixelText(it, color = colors.textSecondary) }
        }
    }
}

/**
 * The Controls list (D-802): two columns, Keyboard and Mouse, each row a keycap and what it does; only what the game
 * does today. Back (or Esc) returns to the menu, or to the game when F1 opened it.
 */
@Composable
internal fun ControlsPanel(onBack: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val back = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { back.requestFocus() } }
    PixelPanel(Modifier.widthIn(max = scale.dp(CONTROLS_WIDTH)).testTag(CONTROLS_TAG), padding = Spacing.Space3) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            PixelText("Controls", style = CuteTown.type.title)
            // Side by side where they fit (desktop), one under the other on a portrait phone.
            BoxWithConstraints {
                if (maxWidth >= scale.dp(CONTROLS_SIDE_BY_SIDE)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space3))) {
                        ControlsColumn("Keyboard", KEYBOARD_CONTROLS, Modifier.weight(1f))
                        ControlsColumn("Mouse", MOUSE_CONTROLS, Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                        ControlsColumn("Keyboard", KEYBOARD_CONTROLS)
                        ControlsColumn("Mouse", MOUSE_CONTROLS)
                    }
                }
            }
            PixelText(REBINDING_LATER, color = colors.textSecondary)
            PixelButton("Back", onBack, Modifier.fillMaxWidth().focusRequester(back))
        }
    }
}

@Composable
private fun ControlsColumn(title: String, rows: List<ControlRow>, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    Column(modifier, verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        PixelText(title, color = CuteTown.colors.textSecondary)
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelPanel(style = PanelStyle.Inset, padding = 1) {
                    PixelText(row.key, style = CuteTown.type.label)
                }
                PixelText(row.does)
            }
        }
    }
}

/** The pause menu's scrim and panel, for UI tests. */
const val PAUSE_LEAVE_TAG = "pause:leave"
const val PAUSE_TAG = "pause"
const val PAUSE_PANEL_TAG = "pause:panel"
const val CONTROLS_TAG = "pause:controls"

/** The menu's width, art px (D-802's centred panel). */
private const val PAUSE_WIDTH = 140

/** The Controls list's widest, art px: two columns side by side. */
private const val CONTROLS_WIDTH = 300

/** The narrowest content, art px, that takes the two columns side by side. */
private const val CONTROLS_SIDE_BY_SIDE = 220
