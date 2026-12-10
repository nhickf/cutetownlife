package com.creativegrpcx.cutetownlife.feature.play

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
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
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CharacterPortrait
import com.creativegrpcx.cutetownlife.core.render.prepare
import com.creativegrpcx.cutetownlife.core.ui.QrCodeView
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The hosting screen with its ViewModel; the atlas for the players' pictures is read as the creator reads it. */
@Composable
fun HostingRoute(key: HostingKey, onPlay: (slot: Int) -> Unit, onTitle: () -> Unit) {
    val viewModel: HostingViewModel = koinViewModel(key = "hosting-${key.slot}") { parametersOf(key.slot) }
    val resources = koinInject<PlayResources>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val atlas by produceState<Atlas?>(null) { value = Atlas.load(read = { resources.read(it) }) }
    LaunchedEffect(state.destination) {
        when (val destination = state.destination) {
            is PlayDestination.World -> onPlay(destination.slot)
            PlayDestination.Title -> onTitle()
            else -> return@LaunchedEffect
        }
        viewModel.onAction(HostingAction.Navigated)
    }
    HostingScreen(state, viewModel::onAction, atlas)
}

/**
 * The hosting screen (D-1001): the join card (QR, address, world), the players with their ping and "···" menu, the
 * free places, the banned list, Play and Stop hosting. Landscape puts the join card left and a players table with a
 * "today" column and the host's log right. Without an [atlas] a player's picture is a square with their initial.
 */
@Composable
fun HostingScreen(state: HostingUiState, onAction: (HostingAction) -> Unit, atlas: Atlas? = null) {
    val scale = CuteTown.scale
    val gap = Arrangement.spacedBy(scale.dp(Spacing.Space2))
    val toasts = remember { ToastState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            toasts.show(ToastMessage(it, ToastType.Danger))
            onAction(HostingAction.MessageShown)
        }
    }
    val hosted = state.hosted
    Box(Modifier.fillMaxSize()) {
        PlayPage(
            hosted?.let {
                "Hosting ${it.worldName}"
            } ?: "Hosting",
            onBack = null,
            wideWidth = WIDE_WIDTH,
        ) { wide ->
            val card = state.joinCard
            if (card == null) {
                Section("Join") { PixelText("Not hosting.", color = CuteTown.colors.textSecondary) }
                HostButtons(state, onAction)
            } else if (wide) {
                // The PC host window (D-1001): the join card, the buttons and the log left; the players table right.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                    Column(Modifier.weight(1f), verticalArrangement = gap) {
                        JoinCard(card)
                        HostButtons(state, onAction)
                        LogSection(state)
                    }
                    Column(Modifier.weight(WIDE_RIGHT_WEIGHT), verticalArrangement = gap) {
                        PlayersSection(state, onAction, atlas, wide = true)
                        BannedSection(state, onAction)
                    }
                }
            } else {
                JoinCard(card)
                PlayersSection(state, onAction, atlas, wide = false)
                BannedSection(state, onAction)
                HostButtons(state, onAction)
            }
        }
        ToastHost(toasts, Modifier.align(Alignment.TopCenter).safeDrawingPadding())
        state.confirm?.let { ask ->
            ConfirmDialog(
                title = ask.title,
                message = ask.message,
                confirmLabel = ask.confirmLabel,
                onConfirm = { onAction(HostingAction.Confirm) },
                onDismiss = { onAction(HostingAction.Dismiss) },
                dismissLabel = "Not now",
            )
        }
    }
}

/** Play (into the world; the session keeps running) and Stop hosting (asks first). */
@Composable
private fun HostButtons(state: HostingUiState, onAction: (HostingAction) -> Unit) {
    PixelButton(
        "Play",
        { onAction(HostingAction.Play) },
        Modifier.fillMaxWidth(),
        enabled = state.hosted != null && !state.busy,
    )
    PixelButton(
        "Stop hosting",
        { onAction(HostingAction.AskStopHosting) },
        Modifier.fillMaxWidth(),
        enabled = !state.busy,
    )
}

@Composable
private fun JoinCard(card: JoinCardUi) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Section("Join") {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            QrCodeView(card.joinLink, Modifier.semantics { contentDescription = "Join code for ${card.worldName}" })
        }
        PixelText(card.worldName)
        PixelText(card.addressLine)
        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            PixelText(card.reachLine, color = colors.textSecondary)
            PixelText(card.passwordLine, color = colors.textSecondary)
        }
    }
}

@Composable
private fun PlayersSection(state: HostingUiState, onAction: (HostingAction) -> Unit, atlas: Atlas?, wide: Boolean) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Section(state.playersLine.orEmpty()) {
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                Box(Modifier.size(scale.dp(PICTURE)))
                PixelText("Player", Modifier.weight(1f), color = colors.textSecondary)
                PixelText("Ping", Modifier.weight(PING_COLUMN), color = colors.textSecondary)
                PixelText("Today", Modifier.weight(TODAY_COLUMN), color = colors.textSecondary)
                Box(Modifier.size(scale.dp(MENU_BUTTON)))
            }
        }
        state.rows.forEach { row -> PlayerRow(row, onAction, atlas, wide) }
        state.places.forEach { place ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(scale.dp(PICTURE)).background(colors.insetBorder))
                Column(Modifier.weight(1f)) {
                    PixelText(place.name, color = colors.textSecondary)
                    place.line?.let { PixelText(it, color = colors.textSecondary) }
                }
            }
        }
    }
}

@Composable
private fun PlayerRow(row: PlayerRowUi, onAction: (HostingAction) -> Unit, atlas: Atlas?, wide: Boolean) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val dot = when (row.tone) {
        PingTone.Good -> colors.statusPositive
        PingTone.Fair -> colors.statusWarning
        PingTone.Poor -> colors.statusDanger
        PingTone.Offline -> colors.textDisabled
    }
    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Picture(row, atlas)
            Column(Modifier.weight(1f)) {
                PixelText(row.name)
                if (row.roleLine.isNotEmpty()) PixelText(row.roleLine, color = colors.textSecondary)
                if (!wide) PixelText(row.today, color = colors.textSecondary)
            }
            Row(
                if (wide) Modifier.weight(PING_COLUMN) else Modifier,
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(scale.dp(DOT)).background(dot))
                PixelText(row.pingLine, color = colors.textSecondary)
            }
            if (wide) PixelText(row.today, Modifier.weight(TODAY_COLUMN), color = colors.textSecondary)
            if (row.isHost) {
                if (wide) Box(Modifier.size(scale.dp(MENU_BUTTON)))
            } else {
                PixelButton(
                    "···",
                    { onAction(HostingAction.OpenMenu(row.deviceId)) },
                    contentDescription = "Menu for ${row.name}",
                )
            }
        }
        if (row.menuOpen) {
            PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset, padding = Spacing.Space1) {
                Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                    PixelButton("Kick", { onAction(HostingAction.AskKick(row.deviceId)) }, Modifier.weight(1f))
                    PixelButton("Ban", { onAction(HostingAction.AskBan(row.deviceId)) }, Modifier.weight(1f))
                    PixelButton("Cancel", { onAction(HostingAction.CloseMenu) }, Modifier.weight(1f))
                }
            }
        }
    }
}

/** A player's picture from their look, or a square with their initial while there is no atlas or look. */
@Composable
private fun Picture(row: PlayerRowUi, atlas: Atlas?) {
    val scale = CuteTown.scale
    val size = Modifier.size(scale.dp(PICTURE))
    if (atlas != null && row.look.isNotEmpty()) {
        val look = remember(atlas, row.look) { atlas.prepare(CharacterLook(row.look)) }
        CharacterPortrait(atlas, look, size)
    } else {
        Box(size.background(initialColour(row.name)), contentAlignment = Alignment.Center) {
            PixelText(row.name.take(1).uppercase(), color = CuteTown.colors.textOnButton)
        }
    }
}

@Composable
private fun initialColour(name: String): Color {
    val colors = CuteTown.colors
    val palette = listOf(colors.statusPositive, colors.statusWarning, colors.statusDanger, colors.selectedBorder)
    return palette[(name.sumOf { it.code }) % palette.size]
}

@Composable
private fun BannedSection(state: HostingUiState, onAction: (HostingAction) -> Unit) {
    val scale = CuteTown.scale
    val banned = state.banned
    if (banned.isEmpty()) return
    Section("Banned") {
        banned.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelText(row.name, Modifier.weight(1f))
                PixelButton(
                    "Unban",
                    { onAction(HostingAction.Unban(row.deviceId)) },
                    contentDescription = "Unban ${row.name}",
                )
            }
        }
    }
}

@Composable
private fun LogSection(state: HostingUiState) {
    val colors = CuteTown.colors
    Section("Log") {
        val lines = state.logLines
        if (lines.isEmpty()) PixelText("Nothing yet.", color = colors.textSecondary)
        lines.forEach { PixelText(it, color = colors.textSecondary) }
    }
}

private const val PICTURE = 24
private const val DOT = 5
private const val MENU_BUTTON = 24
private const val WIDE_WIDTH = 600
private const val WIDE_RIGHT_WEIGHT = 1.5f
private const val PING_COLUMN = 0.7f
private const val TODAY_COLUMN = 1.1f
