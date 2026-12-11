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
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the bicycle's screens (CTL-1001, D-1502) to docs/screenshots/CTL-1001 on a phone (412 x 915), placeholder
 * art only: the bag's Vehicle tab (new, worn, none), the HUD riding chip over the village, the trip sheet's bicycle
 * line and the Hardware Store's Tools tab.
 */
class BicycleScreenshotTest {
    private val root = repoRoot()
    private val out = File(root, "docs/screenshots/CTL-1001").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun base(vehicle: Vehicle?, pass: Boolean = false): GameState {
        val state = GameState.newSolo(seed = 1, role = Role.WORKER)
        val human = state.players.first { it.human }.let {
            it.copy(
                clock = Clock.at(12, 40),
                stamina = 76,
                cash = 12_480,
                vehicles = listOfNotNull(vehicle).associateBy { v -> v.kind },
                mining = it.mining.copy(pass = pass),
            )
        }
        return state.copy(
            players = state.players.map { if (it.id == human.id) human else it },
            projects = if (pass) setOf(TownProject.QUARRY_ROAD) else state.projects,
        )
    }

    private fun GameState.me() = players.first { it.human }

    private fun write(name: String, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = 412, height = 915, density = Density(1f)) {
            CompositionLocalProvider(LocalDesktopSheets provides false) { CuteTownTheme { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun sheet(name: String, content: @Composable () -> Unit) = write(name) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() }
    }

    private fun vehicleTab(name: String, vehicle: Vehicle?) {
        val state = base(vehicle)
        val player = state.me()
        sheet(name) {
            BagSheetView(
                state.bagSheet(player, null).copy(tab = BagTab.Vehicle),
                null,
                vehicle = state.vehiclePanel(player, indoors = false),
            ) {}
        }
    }

    @Test
    fun rendersTheVehicleTab() = vehicleTab("vehicle-tab", Vehicle(VehicleKind.BICYCLE, condition = 86))

    @Test
    fun rendersTheWornVehicleTab() = vehicleTab("vehicle-tab-worn", Vehicle(VehicleKind.BICYCLE, condition = 40))

    @Test
    fun rendersTheEmptyVehicleTab() = vehicleTab("vehicle-tab-none", null)

    private fun world(state: GameState, riding: Boolean): WorldUiState {
        val map = TiledMap.parse("village-v1", File(root, "docs/design/maps/village-v1.tmj").readText())
            .withFestival(null)
        val spawn = map.spawns.getValue("player-start")
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = "12:40",
                afterMidnight = false,
                date = "Dry 1 · Mon",
                weather = WeatherIcon.Clear,
                cash = "₱12,480",
                stamina = 76,
                maxStamina = 100,
                riding = riding,
                ridingChip = if (riding) "On the bicycle" else null,
                speedFactor = if (riding) 20f / 12 else 1f,
            ),
            map = map,
            arrival = Arrival(map.id, spawn, serial = 1),
            inReach = InReach(Verb.Enter),
        )
    }

    @Test
    fun rendersTheRidingHud() {
        val state = base(Vehicle(VehicleKind.BICYCLE, condition = 86))
        write("hud-riding") { WorldScreen(world(state, riding = true), onAction = {}) }
    }

    @Test
    fun rendersTheTripSheet() {
        val state = base(Vehicle(VehicleKind.BICYCLE, condition = 86), pass = true)
        sheet("trip-sheet-bicycle") { TravelSheetView(state.travelSheet(state.me()), onAction = {}) }
    }

    @Test
    fun rendersTheHardwareStoreTools() {
        val state = base(null)
        // A tall scene so the whole Tools list, down to the bicycle row, is in view.
        val png = ImageComposeScene(width = 412, height = 2400, density = Density(1f)) {
            CompositionLocalProvider(LocalDesktopSheets provides false) {
                CuteTownTheme {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        StoreSheetView(state.storeSheet(state.me(), StoreTab.Tools)) {}
                    }
                }
            }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        File(out, "store-tools-bicycle.png").writeBytes(png)
    }
}
