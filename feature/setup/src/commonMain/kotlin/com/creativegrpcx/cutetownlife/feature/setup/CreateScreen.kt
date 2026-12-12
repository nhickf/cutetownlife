package com.creativegrpcx.cutetownlife.feature.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.designsystem.ToastHost
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastState
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CharacterPortrait
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.render.prepare
import com.creativegrpcx.cutetownlife.core.sim.GrowthPace
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.PetChoice
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.ui.GROWING_PAINS_LABEL
import com.creativegrpcx.cutetownlife.core.ui.GROWING_PAINS_LINE
import com.creativegrpcx.cutetownlife.core.ui.GROWTH_PACE_LABEL
import com.creativegrpcx.cutetownlife.core.ui.INCIDENTS_LABEL
import com.creativegrpcx.cutetownlife.core.ui.POLITICS_LABEL
import com.creativegrpcx.cutetownlife.core.ui.growingPainsTitle
import com.creativegrpcx.cutetownlife.core.ui.line
import com.creativegrpcx.cutetownlife.core.ui.title
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Character creation for [key]'s slot with its ViewModel; [onPlay] enters the new game, [onBack] leaves. For a joined
 * world's first visit (CTL-988, [CreateKey.forJoining]) [onJoined] comes back to the Join screen.
 */
@Composable
fun CreateRoute(key: CreateKey, onPlay: (slot: Int) -> Unit, onBack: () -> Unit, onJoined: () -> Unit = {}) {
    val viewModel: CreateViewModel = koinViewModel(key = "create-${key.slot}-${key.forJoining}") {
        parametersOf(key.slot, key.forJoining)
    }
    val resources = koinInject<SetupResources>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.destination) {
        when (val destination = state.destination) {
            is SetupDestination.World -> onPlay(destination.slot)
            SetupDestination.Joined -> onJoined()
            else -> return@LaunchedEffect
        }
        viewModel.onAction(CreateAction.Navigated)
    }
    CreateScreen(state, viewModel::onAction, onBack, loadAtlas = { Atlas.load(read = { resources.read(it) }) })
}

/**
 * Character creation (D-106): the portrait and name, the look's option groups (style and colour, each stepped with
 * the arrows), the role (Student shown as coming soon), the village's name, then Create.
 */
@Composable
fun CreateScreen(
    state: CreateUiState,
    onAction: (CreateAction) -> Unit,
    onBack: () -> Unit,
    loadAtlas: suspend () -> Atlas = { Atlas.Placeholder },
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val atlas by produceState(Atlas.Placeholder) { value = loadAtlas() }
    val toasts = remember { ToastState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            toasts.show(ToastMessage(it, ToastType.Danger))
            onAction(CreateAction.DismissMessage)
        }
    }
    val gap = Arrangement.spacedBy(scale.dp(Spacing.Space2))
    Box(Modifier.fillMaxSize().background(colors.insetFill)) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                .padding(scale.dp(Spacing.Space4)),
            verticalArrangement = gap,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val width = Modifier.widthIn(max = scale.dp(FORM_WIDTH)).fillMaxWidth()
            Row(width, horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
                PixelButton("Back", onBack)
                PixelText(
                    if (state.joining) "Your character" else "New character",
                    Modifier.weight(1f).semantics { heading() },
                    style = CuteTown.type.title,
                )
            }
            PixelPanel(width, padding = Spacing.Space2) {
                Column(verticalArrangement = gap) {
                    Row(horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
                        val look = remember(atlas, state.look) { atlas.prepare(CharacterLook(state.look)) }
                        PixelPanel(style = PanelStyle.Inset) {
                            CharacterPortrait(atlas, look, Modifier.size(scale.dp(PORTRAIT)))
                        }
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                        ) {
                            NameField("Name", state.name, state.nameError) { onAction(CreateAction.SetName(it)) }
                        }
                    }
                    if (state.lookRows.isEmpty()) {
                        PixelText("More looks arrive with the next art update.", color = colors.textSecondary)
                    }
                    state.lookRows.forEach { row -> LookRowView(row, onAction) }
                }
            }
            PixelPanel(width, padding = Spacing.Space2) {
                Column(verticalArrangement = gap) {
                    PixelText("Role", color = colors.textSecondary)
                    val selected = state.roles.indexOfFirst { it.role == state.role }
                    // Two to a row: six tabs don't fit a phone's width.
                    state.roles.chunked(ROLES_PER_ROW).forEachIndexed { row, roles ->
                        val first = row * ROLES_PER_ROW
                        PixelTabs(
                            labels = roles.map { it.label },
                            selectedIndex = selected - first,
                            onSelect = { i -> roles[i].role?.let { onAction(CreateAction.ChooseRole(it)) } },
                            disabled = roles.indices.filter { roles[it].comingSoon }.toSet(),
                        )
                    }
                    state.roles.getOrNull(selected)?.let { PixelText(it.blurb) }
                    PixelText("Student: coming soon.", color = colors.textSecondary)
                }
            }
            if (!state.joining) {
                PixelPanel(width, padding = Spacing.Space2) {
                    Column(verticalArrangement = gap) {
                        PixelText("Pet", color = colors.textSecondary)
                        Row(horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
                            state.pets.forEach { option ->
                                option.sprite?.let { Sprite(atlas, it, Modifier.size(scale.dp(PET_SPRITE))) }
                            }
                        }
                        PixelTabs(
                            labels = state.pets.map { it.label },
                            selectedIndex = state.pets.indexOfFirst { it.choice == state.pet },
                            onSelect = { onAction(CreateAction.ChoosePet(state.pets[it].choice)) },
                        )
                        if (state.pet == PetChoice.NONE) {
                            PixelText(STRAY_NOTE, color = colors.textSecondary)
                        } else {
                            NameField("Pet name", state.petName, state.petNameError) {
                                onAction(CreateAction.SetPetName(it))
                            }
                        }
                    }
                }
            }
            if (!state.joining) {
                PixelPanel(width, padding = Spacing.Space2) {
                    WorldRow(state, onAction, gap)
                }
                PixelPanel(width, padding = Spacing.Space2) {
                    NameField("Village name", state.villageName, state.villageError) {
                        onAction(CreateAction.SetVillage(it))
                    }
                }
            }
            PixelButton(
                "Create",
                { onAction(CreateAction.Create) },
                Modifier.width(scale.dp(BUTTON_WIDTH)),
                enabled = !state.busy,
            )
        }
        ToastHost(toasts, Modifier.align(Alignment.TopCenter).safeDrawingPadding())
    }
}

/**
 * The World step (CTL-960): Politics and Incidents as chips, the chosen value's line under each. Saved with the world;
 * Settings can change both later.
 */
@Composable
internal fun WorldRow(state: CreateUiState, onAction: (CreateAction) -> Unit, gap: Arrangement.Vertical) {
    val colors = CuteTown.colors
    Column(verticalArrangement = gap) {
        PixelText("World", color = colors.textSecondary)
        PixelText(POLITICS_LABEL)
        SegmentedChoice(
            options = Politics.entries,
            selected = state.politics,
            onSelect = { onAction(CreateAction.SetPolitics(it)) },
            label = { it.title },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = POLITICS_LABEL,
        )
        PixelText(state.politics.line, color = colors.textSecondary)
        PixelText(INCIDENTS_LABEL)
        SegmentedChoice(
            options = IncidentLevel.entries,
            selected = state.incidents,
            onSelect = { onAction(CreateAction.SetIncidents(it)) },
            label = { it.title },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = INCIDENTS_LABEL,
        )
        PixelText(state.incidents.line, color = colors.textSecondary)
        PixelText(GROWTH_PACE_LABEL)
        SegmentedChoice(
            options = GrowthPace.entries,
            selected = state.growthPace,
            onSelect = { onAction(CreateAction.SetGrowthPace(it)) },
            label = { it.title() },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = GROWTH_PACE_LABEL,
        )
        PixelText(state.growthPace.line, color = colors.textSecondary)
        PixelText(GROWING_PAINS_LABEL)
        SegmentedChoice(
            options = listOf(true, false),
            selected = state.growingPains,
            onSelect = { onAction(CreateAction.SetGrowingPains(it)) },
            label = { growingPainsTitle(it) },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = GROWING_PAINS_LABEL,
        )
        PixelText(GROWING_PAINS_LINE, color = colors.textSecondary)
    }
}

/** A labelled one-line text field in an inset panel, with its [error] under it. */
@Composable
private fun NameField(label: String, value: String, error: String?, onChange: (String) -> Unit) {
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
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
        if (error != null) PixelText(error, color = colors.statusDanger)
    }
}

/** One option group: "Hair", then "< Wavy >" and "< Black >", a line each (a phone is too narrow for both). */
@Composable
private fun LookRowView(row: LookRow, onAction: (CreateAction) -> Unit) {
    val scale = CuteTown.scale
    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(2))) {
        PixelText(row.label, color = CuteTown.colors.textSecondary)
        // An option with one style (skin) or one colour shows only what can change.
        if (row.styles > 1) {
            Stepper("${row.label} style", row.style, Modifier.fillMaxWidth()) {
                onAction(CreateAction.StepStyle(row.family, it))
            }
        }
        if (row.colours > 1) {
            Stepper("${row.label} colour", row.colour, Modifier.fillMaxWidth()) {
                onAction(CreateAction.StepColour(row.family, it))
            }
        }
    }
}

@Composable
private fun Stepper(what: String, value: String, modifier: Modifier, onStep: (Int) -> Unit) {
    val scale = CuteTown.scale
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelButton("<", { onStep(-1) }, contentDescription = "Previous $what")
        PixelText(value, Modifier.weight(1f), maxLines = 1)
        PixelButton(">", { onStep(1) }, contentDescription = "Next $what")
    }
}

private const val FORM_WIDTH = 260
private const val PORTRAIT = 40
private const val BUTTON_WIDTH = 120
private const val PET_SPRITE = 24
private const val ROLES_PER_ROW = 2
