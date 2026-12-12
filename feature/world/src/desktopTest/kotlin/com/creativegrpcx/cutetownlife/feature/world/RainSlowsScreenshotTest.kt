package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders CTL-1022's screens to docs/screenshots/CTL-1022 on a phone (412 x 915), placeholder art only: the riding HUD
 * on a rainy day ("On the bicycle · rain, slower"), the trip sheet's bicycle row with the rain minutes, and the Hardware
 * Store's Vehicles tab with "Slower in the rain".
 */
class RainSlowsScreenshotTest {
    private val root = repoRoot()
    private val out = File(root, "docs/screenshots/CTL-1022").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    /** A worker on a rainy day with the pass and the road, owning a bicycle (ridden when [riding]). */
    private fun rainy(riding: Boolean = false): GameState {
        val state = GameState.newSolo(seed = 1, role = Role.WORKER)
        val human = state.players.first { it.human }.let {
            it.copy(
                clock = Clock.at(7, 10),
                stamina = 76,
                cash = 12_480,
                vehicles = mapOf(VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE, condition = 86)),
                riding = if (riding) VehicleKind.BICYCLE else null,
                mining = it.mining.copy(pass = true),
            )
        }
        return state.copy(
            players = state.players.map { if (it.id == human.id) human else it },
            projects = state.projects + TownProject.QUARRY_ROAD,
            weather = Weather.RAIN,
        )
    }

    private fun GameState.me() = players.first { it.human }

    private fun write(name: String, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = 412, height = height, density = Density(1f)) {
            CompositionLocalProvider(LocalDesktopSheets provides false) { CuteTownTheme { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun sheet(name: String, height: Int = 915, content: @Composable () -> Unit) = write(name, height) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() }
    }

    @Test
    fun rendersTheRidingHudInTheRain() {
        val state = rainy(riding = true)
        val player = state.me()
        val map = TiledMap.parse("village-v1", File(root, "docs/design/maps/village-v1.tmj").readText())
            .withFestival(null)
        val spawn = map.spawns.getValue("player-start")
        val ui = WorldUiState(
            loading = false,
            hud = HudUi(
                time = "7:10",
                afterMidnight = false,
                date = "Dry 1 · Mon",
                weather = WeatherIcon.Rain,
                cash = "₱12,480",
                stamina = 76,
                maxStamina = 100,
                wet = true,
                riding = true,
                ridingChip = com.creativegrpcx.cutetownlife.core.ui.ridingChip(
                    VehicleKind.BICYCLE,
                    rainSlowsRide(player, state.tunables, wet = true),
                ),
                speedFactor = ridingSpeedFactor(player, state.tunables, wet = true),
            ),
            map = map,
            arrival = Arrival(map.id, spawn, serial = 1),
            inReach = InReach(Verb.Enter),
        )
        write("hud-riding-rain") { WorldScreen(ui, onAction = {}) }
    }

    @Test
    fun rendersTheTripSheetInTheRain() {
        val state = rainy()
        sheet("trip-sheet-rain") { TravelSheetView(state.travelSheet(state.me()), onAction = {}) }
    }

    @Test
    fun rendersTheVehiclesTab() {
        val state = rainy()
        sheet("store-vehicles-rain", height = 1600) {
            StoreSheetView(state.storeSheet(state.me(), StoreTab.Vehicles)) {}
        }
    }
}
