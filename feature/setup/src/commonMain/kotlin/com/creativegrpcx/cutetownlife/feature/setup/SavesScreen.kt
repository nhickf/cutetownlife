package com.creativegrpcx.cutetownlife.feature.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.creativegrpcx.cutetownlife.core.designsystem.ConfirmDialog
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.designsystem.ToastHost
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastState
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import org.koin.compose.viewmodel.koinViewModel

/** The saves screen with its ViewModel; navigation goes out through the callbacks. */
@Composable
fun SavesRoute(
    onPlay: (slot: Int) -> Unit,
    onCreate: (slot: Int) -> Unit,
    onBack: () -> Unit,
    viewModel: SavesViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.destination) {
        when (val destination = state.destination) {
            is SetupDestination.World -> onPlay(destination.slot)
            is SetupDestination.Create -> onCreate(destination.slot)
            SetupDestination.Saves, SetupDestination.Settings, null -> return@LaunchedEffect
        }
        viewModel.onAction(SavesAction.Navigated)
    }
    SavesScreen(state, viewModel::onAction, onBack)
}

/**
 * The saves (D-201): up to 3 slot cards; select one, then Play or Delete (which asks first). An empty slot offers New
 * game. Landscape moves Delete and Play into the header and the list scrolls.
 */
@Composable
fun SavesScreen(state: SavesUiState, onAction: (SavesAction) -> Unit, onBack: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val toasts = remember { ToastState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            toasts.show(ToastMessage(it, ToastType.Danger))
            onAction(SavesAction.DismissMessage)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.insetFill)) {
        val landscape = maxWidth > maxHeight
        val gap = Arrangement.spacedBy(scale.dp(Spacing.Space2))
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(scale.dp(Spacing.Space4)),
            verticalArrangement = gap,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.widthIn(max = scale.dp(LIST_WIDTH)).fillMaxWidth(),
                horizontalArrangement = gap,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelButton("Back", onBack)
                PixelText(
                    "Saves",
                    Modifier.weight(1f).semantics { heading() },
                    style = CuteTown.type.title,
                )
                if (landscape) SlotButtons(state, onAction)
            }
            Column(
                Modifier.weight(
                    1f,
                    fill = false,
                ).widthIn(max = scale.dp(LIST_WIDTH)).verticalScroll(rememberScrollState()),
                verticalArrangement = gap,
            ) {
                state.slots.forEach { slot ->
                    SaveSlotCard(
                        slot,
                        selected = slot.slot == state.selected,
                        enabled = !state.busy,
                        onSelect = { onAction(SavesAction.Select(slot.slot)) },
                        onNewGame = { onAction(SavesAction.NewGame(slot.slot)) },
                    )
                }
                PixelText("Saves stay on this device; you can export one in Settings.", color = colors.textSecondary)
            }
            if (!landscape) {
                Row(horizontalArrangement = gap) { SlotButtons(state, onAction) }
            }
        }
        ToastHost(toasts, Modifier.align(Alignment.TopCenter).safeDrawingPadding())
    }
    state.confirmDelete?.let { slot ->
        val lines = state.slots.firstOrNull { it.slot == slot }?.lines.orEmpty()
        ConfirmDialog(
            title = "Delete this save?",
            message = "${lines.joinToString("\n")}\nThe farm, money and everything else in slot $slot will be lost.",
            confirmLabel = "Delete",
            onConfirm = { onAction(SavesAction.ConfirmDelete) },
            onDismiss = { onAction(SavesAction.CancelDelete) },
        )
    }
}

@Composable
private fun SlotButtons(state: SavesUiState, onAction: (SavesAction) -> Unit) {
    val enabled = state.canPlay && !state.busy
    PixelButton(
        "Delete",
        { onAction(SavesAction.Delete) },
        enabled = enabled,
        labelColor = CuteTown.colors.statusDanger,
    )
    PixelButton("Play", { onAction(SavesAction.Play) }, enabled = enabled)
}

/**
 * A save slot card (D-201 `Save slot`: Filled, Hover, Focused, Empty): the portrait, then the card's lines. The
 * selected card has the `selected` frame; hover and keyboard focus show on desktop. Empty has New game.
 */
@Composable
private fun SaveSlotCard(
    slot: SlotUi,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onNewGame: () -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val frame = when {
        selected -> colors.selectedBorder
        focused -> colors.focusRing
        hovered -> colors.buttonFillHover
        else -> null
    }
    Box(
        Modifier
            .fillMaxWidth()
            .hoverable(interaction, enabled)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                interactionSource = interaction,
                indication = null,
                onClick = onSelect,
            )
            .semantics { contentDescription = slot.description }
            .drawBehind { if (frame != null) frameAround(frame, scale.px(this)) },
    ) {
        PixelPanel(Modifier.fillMaxWidth(), padding = Spacing.Space2) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The portrait from the save's Cozy People layers comes with character creation (sprint 6).
                PixelPanel(Modifier.size(scale.dp(PORTRAIT)), style = PanelStyle.Inset) {}
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                    Column(Modifier.clearAndSetSemantics { }) {
                        slot.lines.forEachIndexed { i, line ->
                            PixelText(line, color = if (i == 0) colors.textPrimary else colors.textSecondary)
                        }
                    }
                    if (!slot.filled) PixelButton("New game", onNewGame, enabled = enabled)
                }
            }
        }
    }
}

/** A 2 art px frame just outside the card. */
private fun DrawScope.frameAround(color: Color, unit: Float) {
    val stroke = 2 * unit
    drawRect(
        color,
        topLeft = Offset(-stroke / 2, -stroke / 2),
        size = Size(size.width + stroke, size.height + stroke),
        style = Stroke(stroke),
    )
}

private const val LIST_WIDTH = 240
private const val PORTRAIT = 24
