package com.creativegrpcx.cutetownlife.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.OpenResult
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.FrameMeter
import com.creativegrpcx.cutetownlife.core.render.MapView
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.resources.Res
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

/** The world of save [slot]. Until feature:world (CTL-506) a placeholder screen stands in, over the village. */
@Serializable
data class WorldKey(val slot: Int) : NavKey

/** The placeholder world: who, where, when, and the last night's totals once. */
data class WorldUiState(
    val loading: Boolean = true,
    val who: String = "",
    val date: String = "",
    val clock: String = "",
    val cash: String = "",
    val stamina: String = "",
    /** It rains today: the terrain draws wet. */
    val wet: Boolean = false,
    val night: String? = null,
    val overview: Boolean = false,
    val error: String? = null,
    val left: Boolean = false,
)

sealed interface WorldAction {
    data object Sleep : WorldAction

    /** Save and go back to the title. */
    data object Quit : WorldAction

    data object DismissNight : WorldAction

    /** Show the whole village, or the camera on the player's start (the renderer's measure, CTL-505). */
    data object ToggleOverview : WorldAction
}

/** Opens [slot] (again after process death) and shows the running game until the real world screen lands. */
class WorldPlaceholderViewModel(private val slot: Int, private val game: GameRepository) : ViewModel() {
    private val local = MutableStateFlow(WorldUiState())

    val state: StateFlow<WorldUiState> = combine(game.game, local) { running, ui ->
        if (running == null || running.slot != slot) return@combine ui
        val player = running.player
        ui.copy(
            loading = false,
            who = "${player.name} · ${running.villageName}",
            date = running.state.date.label,
            clock = player.clock.toString(),
            cash = pesos(player.cash),
            stamina = "${player.stamina} stamina",
            wet = running.state.weather == Weather.RAIN,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorldUiState())

    init {
        viewModelScope.launch {
            when (val result = game.open(slot)) {
                is OpenResult.Opened -> if (result.recovered) {
                    local.update { it.copy(night = "Your last save was damaged; the one before it loaded.") }
                }

                OpenResult.Empty -> local.update { it.copy(loading = false, error = "Slot $slot is empty.") }

                is OpenResult.Failed -> local.update { it.copy(loading = false, error = result.reason) }
            }
        }
        viewModelScope.launch {
            game.nights.collect { night -> local.update { it.copy(night = night.describe(game)) } }
        }
    }

    fun onAction(action: WorldAction) {
        when (action) {
            WorldAction.Sleep -> viewModelScope.launch { game.act(Action.Sleep) }

            WorldAction.Quit -> viewModelScope.launch {
                game.close()
                local.update { it.copy(left = true) }
            }

            WorldAction.DismissNight -> local.update { it.copy(night = null) }

            WorldAction.ToggleOverview -> local.update { it.copy(overview = !it.overview) }
        }
    }

    private fun NightSummary.describe(game: GameRepository): String {
        val me = game.game.value?.playerId
        val total = players.firstOrNull { it.playerId == me }?.flows?.values?.sum() ?: 0
        val sign = if (total >= 0) "+" else ""
        return "Night of ${night.label}: $sign${pesos(total)} today. Tomorrow: ${weatherTomorrow.name.lowercase()}."
    }
}

val worldModule: Module = module {
    viewModel { (slot: Int) -> WorldPlaceholderViewModel(slot, get()) }
}

/** The placeholder world screen; [onLeave] goes back to the title. */
@Composable
fun WorldPlaceholderRoute(key: WorldKey, onLeave: () -> Unit) {
    val viewModel: WorldPlaceholderViewModel = koinViewModel(key = "world-${key.slot}") { parametersOf(key.slot) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.left) { if (state.left) onLeave() }
    WorldPlaceholder(state, viewModel::onAction)
}

/** The village map and the atlas, loaded from the app's resources (the maps are copied there at build time). */
private class World(val map: TiledMap, val atlas: Atlas)

private const val VILLAGE = "village-v1"

@Composable
internal fun WorldPlaceholder(
    state: WorldUiState,
    onAction: (WorldAction) -> Unit,
    loadAtlas: suspend () -> Atlas = { Atlas.load(read = { Res.readBytes(it) }) },
) {
    val scale = CuteTown.scale
    val world by produceState<World?>(null) {
        val map = TiledMap.parse(VILLAGE, Res.readBytes("files/maps/$VILLAGE.tmj").decodeToString())
        value = World(map, loadAtlas())
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Primitives.Leaf500)) {
        world?.let { world ->
            val map = world.map
            // The whole village at the largest whole scale that fits, or the design system's scale on the start.
            val fit = with(LocalDensity.current) {
                minOf(maxWidth.toPx() / map.pixelWidth, maxHeight.toPx() / map.pixelHeight).toInt().coerceAtLeast(1)
            }
            MapView(
                map = map,
                atlas = world.atlas,
                focus = if (state.overview) {
                    PixelPoint(map.pixelWidth / 2, map.pixelHeight / 2)
                } else {
                    map.spawns.getValue("player-start")
                },
                modifier = Modifier.fillMaxSize(),
                wet = state.wet,
                unitPx = if (state.overview) fit else null,
            )
        }
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(scale.dp(Spacing.Space2))) {
            FrameMeter(Modifier.align(Alignment.TopEnd))
            PixelPanel(Modifier.align(Alignment.BottomCenter), padding = Spacing.Space3) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when {
                        state.error != null -> PixelText("This save doesn't load: ${state.error}")

                        state.loading -> PixelText("Loading…")

                        else -> {
                            PixelText(state.who, style = CuteTown.type.title)
                            PixelText("${state.date} · ${state.clock}")
                            PixelText("${state.cash} · ${state.stamina}", color = CuteTown.colors.textSecondary)
                            PixelText(
                                "Walking comes with feature:world (CTL-506).",
                                style = CuteTown.type.label,
                                color = CuteTown.colors.textSecondary,
                            )
                            state.night?.let { night ->
                                PixelPanel(Modifier.padding(top = scale.dp(Spacing.Space1))) { PixelText(night) }
                                PixelButton("OK", { onAction(WorldAction.DismissNight) })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                                PixelButton("Save and quit", { onAction(WorldAction.Quit) })
                                PixelButton("Sleep", { onAction(WorldAction.Sleep) })
                                PixelButton(
                                    if (state.overview) "Follow" else "Whole village",
                                    { onAction(WorldAction.ToggleOverview) },
                                )
                            }
                        }
                    }
                    if (state.error != null) PixelButton("Back", { onAction(WorldAction.Quit) })
                }
            }
        }
    }
}
