package com.creativegrpcx.cutetownlife.feature.play

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.creativegrpcx.cutetownlife.core.data.HostReach
import com.creativegrpcx.cutetownlife.core.data.HostTimer
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.designsystem.ToastHost
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastState
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Play together with its ViewModel; navigation goes out through the callbacks. */
@Composable
fun PlayTogetherRoute(
    version: String,
    onHost: () -> Unit,
    onJoin: () -> Unit,
    onBack: () -> Unit,
    viewModel: PlayTogetherViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.destination) {
        when (state.destination) {
            PlayDestination.HostSetup -> onHost()
            PlayDestination.Join -> onJoin()
            else -> return@LaunchedEffect
        }
        viewModel.onAction(PlayTogetherAction.Navigated)
    }
    PlayTogetherScreen(state, version, viewModel::onAction, onBack)
}

/**
 * Play together (D-1001): Host a game and Join a game as two cards (side by side in landscape), the version line under
 * them. Where this device can't host (iOS) the host card is dimmed with the reason.
 */
@Composable
fun PlayTogetherScreen(
    state: PlayTogetherUiState,
    version: String,
    onAction: (PlayTogetherAction) -> Unit,
    onBack: () -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val gap = Arrangement.spacedBy(scale.dp(Spacing.Space2))
    PlayPage("Play together", onBack) { landscape ->
        val host: @Composable (Modifier) -> Unit = { modifier ->
            ChoiceCard(
                modifier = modifier,
                title = PlayTogetherUiState.HOST_TITLE,
                lines = listOf(PlayTogetherUiState.HOST_BLURB, state.hostLine),
                button = "Host",
                enabled = state.canHost,
                onClick = { onAction(PlayTogetherAction.Host) },
            )
        }
        val join: @Composable (Modifier) -> Unit = { modifier ->
            ChoiceCard(
                modifier = modifier,
                title = PlayTogetherUiState.JOIN_TITLE,
                lines = listOf(PlayTogetherUiState.JOIN_BLURB),
                button = "Join",
                enabled = true,
                onClick = { onAction(PlayTogetherAction.Join) },
            )
        }
        if (landscape) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                host(Modifier.weight(1f))
                join(Modifier.weight(1f))
            }
        } else {
            host(Modifier.fillMaxWidth())
            join(Modifier.fillMaxWidth())
        }
        PixelText(PlayTogetherUiState.versionLine(version), color = colors.textSecondary)
    }
}

@Composable
private fun ChoiceCard(
    modifier: Modifier,
    title: String,
    lines: List<String>,
    button: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(modifier, padding = Spacing.Space2) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(
                title,
                Modifier.semantics { heading() },
                style = CuteTown.type.title,
                color = if (enabled) colors.textPrimary else colors.textSecondary,
            )
            lines.forEachIndexed { i, line ->
                val last = i == lines.lastIndex
                PixelText(
                    line,
                    color = when {
                        !enabled && last -> colors.statusWarning
                        i == 0 && enabled -> colors.textPrimary
                        else -> colors.textSecondary
                    },
                )
            }
            PixelButton(button, onClick, Modifier.fillMaxWidth(), enabled = enabled)
        }
    }
}

/** The host setup with its ViewModel. */
@Composable
fun HostSetupRoute(
    key: HostSetupKey,
    onCreateWorld: (slot: Int) -> Unit,
    onWorldRules: () -> Unit,
    onHosting: (slot: Int) -> Unit,
    onBack: () -> Unit,
) {
    val viewModel: HostSetupViewModel = koinViewModel(key = "host-setup-${key.slot}") { parametersOf(key.slot) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.destination) {
        when (val destination = state.destination) {
            is PlayDestination.CreateWorld -> onCreateWorld(destination.slot)
            PlayDestination.WorldRules -> onWorldRules()
            is PlayDestination.Hosting -> onHosting(destination.slot)
            PlayDestination.Back -> onBack()
            else -> return@LaunchedEffect
        }
        viewModel.onAction(HostSetupAction.Navigated)
    }
    HostSetupScreen(state, viewModel::onAction)
}

/**
 * The host setup (D-1001): World (the saves, New world), Game (players, timer, who joins, password), World rules · Edit
 * and Start hosting. Landscape sets the world and the game side by side.
 */
@Composable
fun HostSetupScreen(state: HostSetupUiState, onAction: (HostSetupAction) -> Unit) {
    val scale = CuteTown.scale
    val gap = Arrangement.spacedBy(scale.dp(Spacing.Space2))
    val toasts = remember { ToastState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            toasts.show(ToastMessage(it, ToastType.Danger))
            onAction(HostSetupAction.DismissMessage)
        }
    }
    Box(Modifier.fillMaxSize()) {
        PlayPage("Host a game", { onAction(HostSetupAction.Back) }) { landscape ->
            if (landscape) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                    Column(Modifier.weight(1f), verticalArrangement = gap) {
                        WorldSection(state, onAction)
                        RulesSection(state, onAction)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = gap) { GameSection(state, onAction) }
                }
            } else {
                WorldSection(state, onAction)
                GameSection(state, onAction)
                RulesSection(state, onAction)
            }
            PixelButton(
                "Start hosting",
                { onAction(HostSetupAction.StartHosting) },
                Modifier.fillMaxWidth(),
                enabled = state.canStart,
            )
        }
        ToastHost(toasts, Modifier.align(Alignment.TopCenter).safeDrawingPadding())
    }
}

@Composable
private fun WorldSection(state: HostSetupUiState, onAction: (HostSetupAction) -> Unit) {
    val colors = CuteTown.colors
    Section("World") {
        if (state.worlds.isEmpty()) PixelText(HostSetupUiState.NO_WORLDS_LINE, color = colors.textSecondary)
        state.worlds.forEach { world ->
            WorldCard(world, world.slot == state.selected, enabled = !state.busy) {
                onAction(HostSetupAction.SelectWorld(world.slot))
            }
        }
        PixelButton(
            "New world",
            { onAction(HostSetupAction.NewWorld) },
            Modifier.fillMaxWidth(),
            enabled = !state.busy && state.canMakeWorld,
        )
        if (!state.canMakeWorld) PixelText(HostSetupUiState.SLOTS_FULL_LINE, color = colors.textSecondary)
    }
}

@Composable
private fun WorldCard(world: WorldChoice, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val frame = colors.selectedBorder
    PixelPanel(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .semantics { contentDescription = "${world.village}, ${world.line}" }
            .drawWithContent {
                drawContent()
                // The picked world gets the selection frame (2 art px), over the panel's own border.
                if (selected) {
                    val unit = scale.px(this)
                    drawRect(
                        frame,
                        topLeft = Offset(unit, unit),
                        size = Size(size.width - 2 * unit, size.height - 2 * unit),
                        style = Stroke(2 * unit),
                    )
                }
            },
        style = if (selected) PanelStyle.Panel else PanelStyle.Inset,
        padding = Spacing.Space2,
    ) {
        Column {
            PixelText(world.village)
            PixelText(world.line, color = colors.textSecondary)
        }
    }
}

@Composable
private fun GameSection(state: HostSetupUiState, onAction: (HostSetupAction) -> Unit) {
    val colors = CuteTown.colors
    Section("Game") {
        PixelText("Players")
        // A PC's 2 to 8 chips go on two rows; a phone's 2 to 4 on one.
        state.playerChoices.chunked(PLAYERS_PER_ROW).forEach { row ->
            SegmentedChoice(
                options = row,
                selected = state.maxPlayers,
                onSelect = { onAction(HostSetupAction.SetPlayers(it)) },
                label = { "$it" },
                modifier = Modifier.fillMaxWidth(),
                contentDescription = "Players",
            )
        }
        PixelText("Day timer")
        SegmentedChoice(
            options = HostTimer.entries,
            selected = state.timer,
            onSelect = { onAction(HostSetupAction.SetTimer(it)) },
            label = HostSetupUiState::timerLabel,
            modifier = Modifier.fillMaxWidth(),
            contentDescription = "Day timer",
        )
        PixelText(state.timerLine, color = colors.textSecondary)
        PixelText("Who joins")
        SegmentedChoice(
            options = HostReach.entries,
            selected = state.who,
            onSelect = { onAction(HostSetupAction.SetWho(it)) },
            label = HostSetupUiState::whoLabel,
            modifier = Modifier.fillMaxWidth(),
            contentDescription = "Who joins",
        )
        PixelText(state.whoLine, color = colors.textSecondary)
        PixelText("Password")
        PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset) {
            BasicTextField(
                value = state.password,
                onValueChange = { onAction(HostSetupAction.SetPassword(it)) },
                singleLine = true,
                textStyle = CuteTown.type.text.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.textPrimary),
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Password" },
            )
        }
        val error = state.passwordError
        PixelText(error ?: state.passwordLine, color = if (error != null) colors.statusDanger else colors.textSecondary)
    }
}

@Composable
private fun RulesSection(state: HostSetupUiState, onAction: (HostSetupAction) -> Unit) {
    val scale = CuteTown.scale
    Section("World rules") {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelText(HostSetupUiState.RULES_LINE, Modifier.weight(1f), color = CuteTown.colors.textSecondary)
            PixelButton(
                "Edit",
                { onAction(HostSetupAction.EditRules) },
                enabled = !state.busy && state.selected != null,
                contentDescription = "World rules: edit",
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val scale = CuteTown.scale
    PixelPanel(Modifier.fillMaxWidth(), padding = Spacing.Space2) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(title, Modifier.semantics { heading() }, color = CuteTown.colors.textSecondary)
            content()
        }
    }
}

/** The hosting screen with its ViewModel (CTL-986's first cut; CTL-987 builds it out). */
@Composable
fun HostingRoute(key: HostingKey, onPlay: (slot: Int) -> Unit, onTitle: () -> Unit) {
    val viewModel: HostingViewModel = koinViewModel(key = "hosting-${key.slot}") { parametersOf(key.slot) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.destination) {
        when (val destination = state.destination) {
            is PlayDestination.World -> onPlay(destination.slot)
            PlayDestination.Title -> onTitle()
            else -> return@LaunchedEffect
        }
        viewModel.onAction(HostingAction.Navigated)
    }
    HostingScreen(state, viewModel::onAction)
}

/** The hosting screen's first cut: the world, how to reach it, the join link, the players; Play and Stop hosting. */
@Composable
fun HostingScreen(state: HostingUiState, onAction: (HostingAction) -> Unit) {
    val colors = CuteTown.colors
    val hosted = state.hosted
    PlayPage(hosted?.let { "Hosting ${it.worldName}" } ?: "Hosting", onBack = null) {
        Section("Join") {
            if (hosted == null) {
                PixelText("Not hosting.", color = colors.textSecondary)
            } else {
                state.reachLine?.let { PixelText(it) }
                PixelText(hosted.joinLink, color = colors.textSecondary)
            }
        }
        if (hosted != null) {
            Section(state.playersLine.orEmpty()) {
                hosted.players.forEach { player ->
                    val role = player.role?.let { " · ${it.name.lowercase().replaceFirstChar(Char::uppercase)}" }
                    PixelText("${player.name}${role.orEmpty()}${if (player.isHost) " · Host" else ""}")
                }
            }
        }
        PixelButton(
            "Play",
            { onAction(HostingAction.Play) },
            Modifier.fillMaxWidth(),
            enabled = hosted != null && !state.busy,
        )
        PixelButton(
            "Stop hosting",
            { onAction(HostingAction.StopHosting) },
            Modifier.fillMaxWidth(),
            enabled = !state.busy,
        )
    }
}

/** Joining a game: CTL-988 builds it (games nearby, the code, an address). */
@Composable
fun JoinRoute(onBack: () -> Unit) {
    PlayPage("Join a game", onBack) {
        Section("Coming next") {
            PixelText("Games nearby, scanning the code and typing an address come next.")
        }
    }
}

/**
 * A play screen's page: Back and the [title] on top, then [content] in a centred column (wider in landscape) that
 * scrolls; the content is told whether the screen is landscape.
 */
@Composable
private fun PlayPage(
    title: String,
    onBack: (() -> Unit)?,
    content: @Composable ColumnScope.(landscape: Boolean) -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val gap = Arrangement.spacedBy(scale.dp(Spacing.Space2))
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.insetFill)) {
        val landscape = maxWidth > maxHeight
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                .padding(scale.dp(Spacing.Space4)),
            verticalArrangement = gap,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = scale.dp(if (landscape) LANDSCAPE_WIDTH else FORM_WIDTH)).fillMaxWidth(),
                verticalArrangement = gap,
            ) {
                Row(horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) PixelButton("Back", onBack)
                    PixelText(title, Modifier.weight(1f).semantics { heading() }, style = CuteTown.type.title)
                }
                content(landscape)
            }
        }
    }
}

private const val FORM_WIDTH = 220
private const val LANDSCAPE_WIDTH = 400
private const val PLAYERS_PER_ROW = 4
