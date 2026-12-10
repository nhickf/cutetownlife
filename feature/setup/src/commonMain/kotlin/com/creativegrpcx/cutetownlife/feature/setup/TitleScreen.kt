package com.creativegrpcx.cutetownlife.feature.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.designsystem.ToastHost
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastState
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import org.koin.compose.viewmodel.koinViewModel

/** The title screen with its ViewModel; navigation goes out through the callbacks. */
@Composable
fun TitleRoute(
    version: String,
    onPlay: (slot: Int) -> Unit,
    onSaves: () -> Unit,
    onCreate: (slot: Int) -> Unit,
    onSettings: () -> Unit = {},
    onPlayTogether: () -> Unit = {},
    notice: String? = null,
    onNoticeShown: () -> Unit = {},
    viewModel: TitleViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.destination) {
        when (val destination = state.destination) {
            is SetupDestination.World -> onPlay(destination.slot)
            SetupDestination.Saves -> onSaves()
            SetupDestination.Settings -> onSettings()
            is SetupDestination.Create -> onCreate(destination.slot)
            SetupDestination.PlayTogether -> onPlayTogether()
            SetupDestination.Joined, null -> return@LaunchedEffect
        }
        viewModel.onAction(TitleAction.Navigated)
    }
    TitleScreen(state, version, notice, onNoticeShown, viewModel::onAction)
}

/**
 * The title (D-201): the town scene, the logo and the menu. Landscape puts the logo and scene on the left and the
 * menu on the right. The pack's scene and logo come with the renderer's atlas (CTL-505); until then sky, grass and the
 * name stand in.
 */
@Composable
fun TitleScreen(
    state: TitleUiState,
    version: String,
    notice: String? = null,
    onNoticeShown: () -> Unit = {},
    onAction: (TitleAction) -> Unit,
) {
    val scale = CuteTown.scale
    val toasts = remember { ToastState() }
    // A notice from the game just left (CTL-989: "Nhick stopped hosting."), shown once as a warning.
    LaunchedEffect(notice) {
        notice?.let {
            toasts.show(ToastMessage(it, ToastType.Warning))
            onNoticeShown()
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            toasts.show(ToastMessage(it, ToastType.Danger))
            onAction(TitleAction.DismissMessage)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Primitives.Water200)) {
        val landscape = maxWidth > maxHeight
        // The grass the scene stands on.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(if (landscape) 0.3f else 0.4f)
                .background(Primitives.Leaf500),
        )
        val gap = Arrangement.spacedBy(scale.dp(Spacing.Space6), Alignment.CenterVertically)
        if (landscape) {
            Row(
                Modifier.fillMaxSize().safeDrawingPadding().padding(scale.dp(Spacing.Space4)),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space4)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Logo() }
                Box(Modifier.verticalScroll(rememberScrollState())) { Menu(state, version, onAction) }
            }
        } else {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                    .padding(scale.dp(Spacing.Space4)),
                verticalArrangement = gap,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Logo()
                Menu(state, version, onAction)
            }
        }
        ToastHost(toasts, Modifier.align(Alignment.TopCenter).safeDrawingPadding())
    }
}

@Composable
private fun Logo() {
    PixelPanel(padding = Spacing.Space3) {
        PixelText(
            "Cute Town Life",
            Modifier.semantics { heading() },
            style = CuteTown.type.display.copy(textAlign = TextAlign.Center),
        )
    }
}

@Composable
private fun Menu(state: TitleUiState, version: String, onAction: (TitleAction) -> Unit) {
    val scale = CuteTown.scale
    val width = Modifier.width(scale.dp(MENU_WIDTH))
    val enabled = !state.busy && !state.loading
    PixelPanel(padding = Spacing.Space2) {
        Column(
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val last = state.continueGame
            if (last != null) {
                PixelButton(
                    "Continue",
                    { onAction(TitleAction.Continue) },
                    width,
                    enabled = enabled,
                    contentDescription = "Continue: ${last.line}",
                )
                PixelText(last.line, color = CuteTown.colors.textSecondary)
            }
            PixelButton("New game", { onAction(TitleAction.NewGame) }, width, enabled = enabled)
            PixelButton("Play together", { onAction(TitleAction.PlayTogether) }, width, enabled = enabled)
            if (state.showSaves) PixelButton("Saves", { onAction(TitleAction.OpenSaves) }, width, enabled = enabled)
            PixelButton("Settings", { onAction(TitleAction.OpenSettings) }, width, enabled = enabled)
            PixelText("v$version · offline", color = CuteTown.colors.textSecondary)
        }
    }
}

private const val MENU_WIDTH = 120
