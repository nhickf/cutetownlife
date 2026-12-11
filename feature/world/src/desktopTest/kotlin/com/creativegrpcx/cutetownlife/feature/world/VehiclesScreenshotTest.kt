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
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.License
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the vehicles' screens (CTL-1006, D-1502) to docs/screenshots/CTL-1006, portrait (412 x 915) and landscape
 * (915 x 412, the side panel), placeholder art only: the Hardware Store's Vehicles tab without and with a license, and
 * the bag's Vehicle tab with a bicycle and a broken motorcycle.
 */
class VehiclesScreenshotTest {
    private val root = repoRoot()
    private val out = File(root, "docs/screenshots/CTL-1006").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun base(licensed: Boolean, vararg vehicles: Vehicle): GameState {
        val state = GameState.newSolo(seed = 1, role = Role.WORKER)
        val human = state.players.first { it.human }.copy(
            clock = Clock.at(10, 20),
            stamina = 76,
            cash = 24_480,
            vehicles = vehicles.associateBy { it.kind },
            license = if (licensed) License(sinceDay = 32) else null,
        )
        return state.copy(players = state.players.map { if (it.id == human.id) human else it })
    }

    private fun GameState.me() = players.first { it.human }

    private fun shot(name: String, landscape: Boolean, tall: Boolean = false, content: @Composable () -> Unit) {
        val (w, h) = if (landscape) 915 to 412 else 412 to (if (tall) 1400 else 915)
        val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
            CompositionLocalProvider(LocalDesktopSheets provides landscape) {
                CuteTownTheme {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() }
                }
            }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name-${if (landscape) "landscape" else "portrait"}.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun store(name: String, state: GameState) = listOf(false, true).forEach { landscape ->
        shot(name, landscape, tall = true) { StoreSheetView(state.storeSheet(state.me(), StoreTab.Vehicles)) {} }
    }

    @Test
    fun rendersTheVehiclesTabWithoutALicense() = store("store-vehicles-no-license", base(licensed = false))

    @Test
    fun rendersTheVehiclesTabWithALicense() =
        store("store-vehicles-licensed", base(licensed = true, Vehicle(VehicleKind.BICYCLE, condition = 72)))

    @Test
    fun rendersTheVehicleTabWithTwoVehiclesOneBroken() {
        val state = base(
            licensed = true,
            Vehicle(VehicleKind.BICYCLE, condition = 86),
            Vehicle(VehicleKind.MOTORCYCLE, condition = 38, broken = true),
        )
        val player = state.me()
        listOf(false, true).forEach { landscape ->
            shot("bag-vehicle-tab", landscape, tall = true) {
                BagSheetView(
                    state.bagSheet(player, null).copy(tab = BagTab.Vehicle),
                    null,
                    vehicle = state.vehiclePanel(player, indoors = false),
                ) {}
            }
        }
    }
}
