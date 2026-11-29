package com.creativegrpcx.cutetownlife.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import com.creativegrpcx.cutetownlife.atlas.Atlas
import com.creativegrpcx.cutetownlife.atlas.Sprite
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.OpenResult
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.pesos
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

/** The world of save [slot]. Until feature:world (CTL-506) a placeholder screen stands in. */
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
    val night: String? = null,
    val error: String? = null,
    val left: Boolean = false,
)

sealed interface WorldAction {
    data object Sleep : WorldAction

    /** Save and go back to the title. */
    data object Quit : WorldAction

    data object DismissNight : WorldAction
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

@Composable
private fun WorldPlaceholder(state: WorldUiState, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val atlas by produceState(Atlas.Placeholder) { value = Atlas.load() }
    Box(Modifier.fillMaxSize().background(Primitives.Leaf500).safeDrawingPadding(), Alignment.Center) {
        PixelPanel(padding = Spacing.Space3) {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                            for (name in listOf("house/player", "building/barn", "Icon/Coin")) {
                                Sprite(atlas, name, Modifier.size(scale.dp(Spacing.Space8)))
                            }
                        }
                        PixelText(
                            "The village comes with the renderer (CTL-505, CTL-506).",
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
                        }
                    }
                }
                if (state.error != null) PixelButton("Back", { onAction(WorldAction.Quit) })
            }
        }
    }
}
