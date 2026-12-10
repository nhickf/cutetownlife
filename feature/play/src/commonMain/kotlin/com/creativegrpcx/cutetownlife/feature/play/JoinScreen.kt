package com.creativegrpcx.cutetownlife.feature.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import org.koin.compose.viewmodel.koinViewModel

/**
 * Join a game with its ViewModel (CTL-988, D-1002). [onMakeCharacter] opens the creator for a first visit (it comes
 * back here); [onWorld] enters the joined world.
 */
@Composable
fun JoinRoute(
    onBack: () -> Unit,
    onMakeCharacter: () -> Unit,
    onWorld: (slot: Int) -> Unit,
    viewModel: JoinViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.destination) {
        when (val destination = state.destination) {
            PlayDestination.MakeCharacter -> onMakeCharacter()
            is PlayDestination.World -> onWorld(destination.slot)
            PlayDestination.Back -> onBack()
            else -> return@LaunchedEffect
        }
        viewModel.onAction(JoinAction.Navigated)
    }
    JoinScreen(state, viewModel::onAction)
}

/**
 * Join a game (D-1002), stateless: the list (Recent, On this Wi-Fi, Scan code, Address, Join) with the Address,
 * password and error sheets over it; the joining card, the first visit and the welcome kit take its place.
 */
@Composable
fun JoinScreen(state: JoinUiState, onAction: (JoinAction) -> Unit) {
    val joining = state.joining
    val firstVisit = state.firstVisit
    val kit = state.kit
    Box(Modifier.fillMaxSize()) {
        when {
            joining != null -> JoiningPage(joining, onAction)

            firstVisit != null -> FirstVisitPage(firstVisit, onAction)

            kit != null -> KitPage(kit, onAction)

            else -> {
                ListPage(state, onAction)
                state.address?.let { AddressSheet(it, onAction) }
                state.password?.let { PasswordSheet(it, onAction) }
                state.error?.let { ErrorSheet(it, onAction) }
            }
        }
    }
}

@Composable
private fun ListPage(state: JoinUiState, onAction: (JoinAction) -> Unit) {
    val colors = CuteTown.colors
    PlayPage("Join a game", { onAction(JoinAction.Back) }) {
        if (state.recent.isNotEmpty()) {
            Section("Recent") {
                state.recent.forEach { row ->
                    GameRow(
                        title = row.name,
                        lines = listOf(row.line, row.playedLine),
                        tag = null,
                        enabled = true,
                        selected = false,
                        why = null,
                    ) { onAction(JoinAction.JoinRecent(row.worldId)) }
                }
            }
        }
        Section("On this Wi-Fi") {
            PixelText(JoinUiState.SEARCHING, color = colors.textSecondary)
            if (state.nearby.isEmpty()) PixelText(JoinUiState.EMPTY_NEARBY, color = colors.textSecondary)
            state.nearby.forEach { row ->
                GameRow(
                    title = row.name,
                    lines = listOf(row.hostLine, row.playersLine),
                    tag = row.tag,
                    enabled = row.enabled,
                    selected = row.selected,
                    why = row.why,
                ) { onAction(JoinAction.SelectNearby(row.worldId)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(CuteTown.scale.dp(Spacing.Space2))) {
            PixelButton(JoinUiState.SCAN_CODE, {}, Modifier.weight(1f), enabled = false)
            PixelButton("Address", { onAction(JoinAction.OpenAddress) }, Modifier.weight(1f))
        }
        PixelText("${JoinUiState.SCAN_CODE}: ${JoinUiState.COMING_SOON}", color = colors.textSecondary)
        PixelButton("Join", { onAction(JoinAction.JoinSelected) }, Modifier.fillMaxWidth(), enabled = state.canJoin)
        PixelText(state.versionLine, color = colors.textSecondary)
    }
}

/** A world or a game as a card; a disabled one shows [why] in the warning colour. */
@Composable
private fun GameRow(
    title: String,
    lines: List<String>,
    tag: String?,
    enabled: Boolean,
    selected: Boolean,
    why: String?,
    onClick: () -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val frame = colors.selectedBorder
    PixelPanel(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$title, ${lines.joinToString(", ")}${tag?.let { ", $it" } ?: ""}" }
            .drawWithContent {
                drawContent()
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
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelText(
                    title,
                    Modifier.weight(1f),
                    color = if (enabled) colors.textPrimary else colors.textSecondary,
                )
                if (tag != null) PixelText(tag, color = if (enabled) colors.textSecondary else colors.statusWarning)
            }
            lines.forEach { PixelText(it, color = colors.textSecondary) }
            if (why != null) PixelText(why, color = colors.statusWarning)
        }
    }
}

@Composable
private fun AddressSheet(form: AddressUi, onAction: (JoinAction) -> Unit) {
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Address",
        onDismiss = { onAction(JoinAction.CloseAddress) },
        footer = {
            PixelButton("Join", { onAction(JoinAction.JoinAddress) }, Modifier.fillMaxWidth(), enabled = form.canJoin)
        },
    ) {
        TextInput("Host", form.host) { onAction(JoinAction.SetAddressHost(it)) }
        TextInput("Port", form.port, numeric = true) { onAction(JoinAction.SetAddressPort(it)) }
        form.portError?.let { PixelText(it, color = colors.statusDanger) }
        PixelText(JoinUiState.FORWARD_LINE, color = colors.textSecondary)
    }
}

@Composable
private fun PasswordSheet(sheet: PasswordUi, onAction: (JoinAction) -> Unit) {
    val scale = CuteTown.scale
    AdaptiveSheet(
        title = sheet.title,
        onDismiss = { onAction(JoinAction.CancelPassword) },
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelButton("Cancel", { onAction(JoinAction.CancelPassword) }, Modifier.weight(1f))
                PixelButton(
                    "Join",
                    { onAction(JoinAction.SubmitPassword) },
                    Modifier.weight(1f),
                    enabled = sheet.canJoin,
                )
            }
        },
    ) {
        TextInput("Password", sheet.text, password = true) { onAction(JoinAction.SetPassword(it)) }
        PixelText("Remember for this game", color = CuteTown.colors.textSecondary)
        SegmentedChoice(
            options = listOf(true, false),
            selected = sheet.remember,
            onSelect = { onAction(JoinAction.SetRemember(it)) },
            label = { if (it) "On" else "Off" },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = "Remember for this game",
        )
    }
}

@Composable
private fun ErrorSheet(error: JoinErrorUi, onAction: (JoinAction) -> Unit) {
    val scale = CuteTown.scale
    AdaptiveSheet(
        title = error.title,
        onDismiss = { onAction(JoinAction.DismissError) },
        footer = {
            if (error.retry) {
                Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                    PixelButton("Cancel", { onAction(JoinAction.DismissError) }, Modifier.weight(1f))
                    PixelButton("Try again", { onAction(JoinAction.TryAgain) }, Modifier.weight(1f))
                }
            } else {
                PixelButton("OK", { onAction(JoinAction.DismissError) }, Modifier.fillMaxWidth())
            }
        },
    ) {
        PixelText(error.message)
    }
}

/** The joining card: the four steps with the current one marked, a bar and Cancel. */
@Composable
private fun JoiningPage(joining: JoiningUi, onAction: (JoinAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PlayPage("Joining", null) {
        PixelPanel(Modifier.fillMaxWidth(), padding = Spacing.Space2) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                JoinUiState.STEPS.forEachIndexed { i, label ->
                    val mark = when {
                        i < joining.step -> "✓ "
                        i == joining.step -> "> "
                        else -> "  "
                    }
                    PixelText(mark + label, color = if (i <= joining.step) colors.textPrimary else colors.textSecondary)
                }
                PixelProgressBar(
                    joining.fraction,
                    "Joining: step ${joining.step + 1} of ${JoinUiState.STEPS.size}",
                    widthArtPx = BAR_WIDTH,
                )
            }
        }
        PixelButton("Cancel", { onAction(JoinAction.CancelJoin) }, Modifier.fillMaxWidth())
    }
}

/** The first visit: the world, its size and who lives there, then Make my character. */
@Composable
private fun FirstVisitPage(visit: FirstVisitUi, onAction: (JoinAction) -> Unit) {
    val colors = CuteTown.colors
    PlayPage(visit.title, { onAction(JoinAction.Back) }) {
        PixelPanel(Modifier.fillMaxWidth(), padding = Spacing.Space2) {
            Column(verticalArrangement = Arrangement.spacedBy(CuteTown.scale.dp(Spacing.Space1))) {
                PixelText(visit.dateLine)
                PixelText(visit.sizeLine, color = colors.textSecondary)
            }
        }
        Section(JoinUiState.WHO_LIVES_HERE) {
            visit.people.forEach { person ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        PixelText(person.name)
                        if (person.roleLine.isNotEmpty()) PixelText(person.roleLine, color = colors.textSecondary)
                    }
                    person.tag?.let { PixelText(it, color = colors.textSecondary) }
                }
            }
        }
        PixelButton("Make my character", { onAction(JoinAction.MakeCharacter) }, Modifier.fillMaxWidth())
    }
}

/** The welcome kit of a character made after day 1, then Start playing. */
@Composable
private fun KitPage(kit: WelcomeKitUi, onAction: (JoinAction) -> Unit) {
    val colors = CuteTown.colors
    PlayPage(kit.title, null) {
        PixelPanel(Modifier.fillMaxWidth(), padding = Spacing.Space2) {
            Column(verticalArrangement = Arrangement.spacedBy(CuteTown.scale.dp(Spacing.Space1))) {
                kit.lines.forEach { line ->
                    PixelText(line.label, color = colors.textSecondary)
                    PixelText(line.value)
                }
            }
        }
        PixelText(kit.note, color = colors.textSecondary)
        PixelButton("Start playing", { onAction(JoinAction.StartPlaying) }, Modifier.fillMaxWidth())
    }
}

/** A labelled one-line text field in an inset panel. */
@Composable
private fun TextInput(
    label: String,
    value: String,
    password: Boolean = false,
    numeric: Boolean = false,
    onChange: (String) -> Unit,
) {
    val colors = CuteTown.colors
    Column(verticalArrangement = Arrangement.spacedBy(CuteTown.scale.dp(Spacing.Space1))) {
        PixelText(label, color = colors.textSecondary)
        PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = CuteTown.type.text.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.textPrimary),
                visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = if (numeric) {
                    KeyboardOptions(keyboardType = KeyboardType.Number)
                } else {
                    KeyboardOptions.Default
                },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
    }
}

private const val BAR_WIDTH = 160
