package com.creativegrpcx.cutetownlife.feature.world

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.OpenResult
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Door
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.WakeChoice
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.maxStamina
import com.creativegrpcx.cutetownlife.core.sim.netWorth
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** The world of save [slot]: the village, your house and the HUD (CTL-506). */
@Serializable
data class WorldKey(val slot: Int) : NavKey

/** Reads a file from the app's resources ("files/maps/village-v1.tmj"); composeApp provides it. */
fun interface WorldResources {
    suspend fun read(path: String): ByteArray
}

/** Where the player appears: at [at] (map px, the feet) on [mapId]. [serial] makes each arrival new. */
data class Arrival(val mapId: String, val at: PixelPoint, val serial: Int)

/** The HUD clock's weather icon (D-103): the moon replaces the sun from 18:00. */
enum class WeatherIcon(val label: String) {
    Clear("Clear"),
    Rain("Rain"),
    ClearNight("Clear night"),
}

/** The HUD's numbers: [time] turns to the warning colour [afterMidnight]. */
data class HudUi(
    val time: String,
    val afterMidnight: Boolean,
    val date: String,
    val weather: WeatherIcon,
    val cash: String,
    val stamina: Int,
    val maxStamina: Int,
)

/** The placeholder night card (the D-105 sheet comes in sprint 6): the night's money totals and tomorrow. */
data class NightCard(val title: String, val lines: List<String>)

/** The wake choice after passing out: the healer's fee and what each choice wakes with. */
data class WakeUi(val healerFee: String, val healerStamina: Int, val restStamina: Int)

/** A hotbar slot (D-103 addendum): [label] is read aloud; tools have no art yet. */
data class HotbarSlot(val label: String, val short: String)

/**
 * The world screen. [map] is where the player is ([arrival] says where they appear, a new one after each door and
 * each night); [tile] is the tile the player's feet are on, as last reported. [inReach] is what the context button
 * offers there. Per-frame values (the exact position, the camera) stay in the screen's Compose state.
 */
data class WorldUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val hud: HudUi? = null,
    val map: TiledMap? = null,
    val arrival: Arrival? = null,
    val tile: Tile? = null,
    val inReach: InReach? = null,
    val hotbar: List<HotbarSlot> = HOTBAR,
    val held: Int = 0,
    val night: NightCard? = null,
    val wake: WakeUi? = null,
    val toast: ToastMessage? = null,
    val left: Boolean = false,
)

sealed interface WorldAction {
    /** The player's feet entered [tile] (one event per tile crossed, never per frame). */
    data class Moved(val tile: Tile) : WorldAction

    /** The player walked into the blocked [tile]: a door there opens. */
    data class Bumped(val tile: Tile) : WorldAction

    /** The context button (E on desktop). */
    data object Use : WorldAction

    data class Hold(val slot: Int) : WorldAction

    data object OpenBag : WorldAction

    data object OpenPhone : WorldAction

    /** A tap on the stamina bar: the exact number as a toast. */
    data object ShowStamina : WorldAction

    data class ChooseWake(val choice: WakeChoice) : WorldAction

    data object DismissNight : WorldAction

    data object ToastShown : WorldAction

    /** Save and go back to the title. */
    data object Quit : WorldAction
}

/**
 * Opens [slot] (again after process death), puts the player in the village and turns their walking into engine
 * time: one `Walk(1)` as they cross each [TILES_PER_WALK_MINUTE]th tile. Doors load the next map from [resources].
 * Sleep (the bed, or the house door from 18:00) ends the day: the repository runs the night and autosaves, the
 * night card shows its totals, and the player wakes at home.
 */
class WorldViewModel(private val slot: Int, private val game: GameRepository, private val resources: WorldResources) :
    ViewModel() {
    private val local = MutableStateFlow(WorldUiState())
    private val maps = mutableMapOf<String, Pair<TiledMap, CollisionGrid>>()
    private var tilesWalked = 0
    private var arrivals = 0

    val state: StateFlow<WorldUiState> = combine(game.game, local) { running, ui ->
        if (running == null || running.slot != slot) return@combine ui
        val player = running.player
        ui.copy(
            loading = ui.map == null && ui.error == null,
            hud = hudOf(running),
            inReach = if (ui.map != null && ui.tile != null) inReach(ui.map, ui.tile, player.clock) else null,
            wake = if (player.mustChooseWake) wakeOf(running) else null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorldUiState())

    init {
        viewModelScope.launch {
            when (val result = game.open(slot)) {
                is OpenResult.Opened -> {
                    if (result.recovered) {
                        toast(
                            "Your last save was damaged; the one before it loaded.",
                            ToastType.Warning,
                        )
                    }
                    arrive(VILLAGE, VILLAGE_START)
                }

                OpenResult.Empty -> local.update { it.copy(loading = false, error = "Slot $slot is empty.") }

                is OpenResult.Failed -> local.update { it.copy(loading = false, error = result.reason) }
            }
        }
        viewModelScope.launch {
            game.nights.collect { night ->
                local.update { it.copy(night = night.card()) }
                game.game.value?.player?.let { arrive(homeMap(it), WAKE_SPAWN) }
            }
        }
    }

    fun onAction(action: WorldAction) {
        when (action) {
            is WorldAction.Moved -> moved(action.tile)

            is WorldAction.Bumped -> doorAt(action.tile)?.let(::goThrough)

            WorldAction.Use -> use()

            is WorldAction.Hold -> {
                local.update { it.copy(held = action.slot) }
                toast("${local.value.hotbar[action.slot].label}: coming soon")
            }

            WorldAction.OpenBag -> toast("The bag is coming soon")

            WorldAction.OpenPhone -> toast("The phone is coming soon")

            WorldAction.ShowStamina -> state.value.hud?.let { toast("Stamina ${it.stamina} / ${it.maxStamina}") }

            is WorldAction.ChooseWake -> viewModelScope.launch { game.act(Action.ChooseWake(action.choice)) }

            WorldAction.DismissNight -> local.update { it.copy(night = null) }

            WorldAction.ToastShown -> local.update { it.copy(toast = null) }

            WorldAction.Quit -> viewModelScope.launch {
                game.close()
                local.update { it.copy(left = true) }
            }
        }
    }

    private fun moved(tile: Tile) {
        if (tile == local.value.tile) return
        local.update { it.copy(tile = tile) }
        tilesWalked++
        if (tilesWalked % TILES_PER_WALK_MINUTE == 0) viewModelScope.launch { game.act(Action.Walk(1)) }
        doorAt(tile)?.let(::goThrough)
    }

    private fun use() {
        val target = state.value.inReach ?: return
        when (target.verb) {
            Verb.Sleep -> viewModelScope.launch { game.act(Action.Sleep) }
            Verb.Enter -> target.door?.let(::goThrough)
            else -> toast("${target.verb.label}: coming soon")
        }
    }

    private fun doorAt(tile: Tile): Door? = local.value.map?.let { maps[it.id]?.second?.doorAt(tile) }

    private fun goThrough(door: Door) {
        val player = game.game.value?.player ?: return
        val target = if (door.targetMap.startsWith(HOUSE_MAP_PREFIX)) homeMap(player) else door.targetMap
        viewModelScope.launch { arrive(target, door.targetSpawn) }
    }

    /** Loads [mapId] (once) and puts the player at its [spawn], or the map's middle without one. */
    private suspend fun arrive(mapId: String, spawn: String) {
        val loaded = maps[mapId] ?: runCatching {
            val map = TiledMap.parse(mapId, resources.read("files/maps/$mapId.tmj").decodeToString())
            (map to CollisionGrid.of(map)).also { maps[mapId] = it }
        }.getOrNull()
        if (loaded == null) {
            if (local.value.map == null) {
                local.update { it.copy(loading = false, error = "The map $mapId doesn't load.") }
            } else {
                toast("That door doesn't open yet.", ToastType.Warning)
            }
            return
        }
        val map = loaded.first
        val at = map.spawns[spawn] ?: PixelPoint(map.pixelWidth / 2, map.pixelHeight / 2)
        local.update { it.copy(map = map, arrival = Arrival(mapId, at, ++arrivals), tile = map.tileAt(at)) }
    }

    private fun toast(message: String, type: ToastType = ToastType.Info) {
        local.update { it.copy(toast = ToastMessage(message, type)) }
    }

    private fun NightSummary.card(): NightCard {
        val me = game.game.value?.playerId
        val flows = players.firstOrNull { it.playerId == me }?.flows.orEmpty().values
        val earned = flows.filter { it > 0 }.sum()
        val spent = -flows.filter { it < 0 }.sum()
        val net = earned - spent
        return NightCard(
            title = "Night of ${night.dayLabel}",
            lines = listOf(
                "Earned ${pesos(earned)}",
                "Spent ${pesos(spent)}",
                "Today ${if (net >= 0) "+" else ""}${pesos(net)}",
                "Tomorrow: ${if (weatherTomorrow == Weather.RAIN) "rain" else "clear"}",
            ),
        )
    }

    companion object {
        const val VILLAGE = "village-v1"
        const val VILLAGE_START = "player-start"
        const val WAKE_SPAWN = "wake"

        /** Your house: the upgraded one once bought (D-804's ladder). */
        fun homeMap(player: Player): String = if (player.houseUpgrade1) "house-2" else "house-1"
    }
}

/** The starting hotbar: the two tools every farmer has, three empty slots (the bag comes in sprint 6). */
private val HOTBAR = listOf(
    HotbarSlot("Hoe", "Hoe"),
    HotbarSlot("Watering can", "Can"),
    HotbarSlot("Empty slot", ""),
    HotbarSlot("Empty slot", ""),
    HotbarSlot("Empty slot", ""),
)

private fun hudOf(running: RunningGame): HudUi {
    val player = running.player
    val clock = player.clock
    return HudUi(
        time = clock.toString(),
        afterMidnight = clock.isAfterMidnight,
        date = running.state.date.dayLabel,
        weather = when {
            running.state.weather == Weather.RAIN -> WeatherIcon.Rain
            clock >= SLEEP_AT_DOOR_FROM -> WeatherIcon.ClearNight
            else -> WeatherIcon.Clear
        },
        cash = pesos(player.cash),
        stamina = player.stamina,
        maxStamina = player.maxStamina(running.state.tunables),
    )
}

/** The healer's fee as the engine charges it (Design Review M4: 1% of net worth, between the floor and the cap). */
private fun wakeOf(running: RunningGame): WakeUi {
    val t = running.state.tunables
    val worth = running.state.netWorth(running.playerId).coerceAtLeast(0)
    val fee = ((worth * t.healerFeePermille + 500) / 1_000).coerceIn(t.healerMinFee, t.healerMaxFee)
    return WakeUi(pesos(fee), t.healerWakeStamina, t.restStamina)
}
