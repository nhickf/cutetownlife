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
import com.creativegrpcx.cutetownlife.core.sim.Franchise
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.License
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.VehicleOrder
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.driverNightLine
import com.creativegrpcx.cutetownlife.core.ui.jeepneyTripsLine
import com.creativegrpcx.cutetownlife.core.ui.tricycleRidesLine
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the Town vehicles' and the jeepney's screens (CTL-1015, D-1502, D-1503) to docs/screenshots/CTL-1015,
 * portrait (412 x 915, sheets 412 x 1400) and landscape (915 x 412), Light, placeholder art only: the Vehicles tab at
 * Town, the professional test's intro and a question, the route franchise card, the trip card, the bag's jeepney card
 * with Hire a driver, and the night summary's transport lines.
 */
class TownVehiclesScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-1015").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    /** A licensed farmer in Town at 10:20 with cash; [vehicles] owned. */
    private fun state(professional: Boolean = false, vararg vehicles: Vehicle): GameState {
        val s = GameState.newSolo(seed = 1, role = Role.FARMER)
        val human = s.players.first { it.human }.copy(
            clock = Clock.at(10, 20),
            cash = 184_480,
            license = License(sinceDay = 32, professional = professional),
            vehicles = vehicles.associateBy { it.kind },
        )
        return s.copy(townLevel = TownLevel.TOWN, players = s.players.map { if (it.id == human.id) human else it })
    }

    private fun GameState.me() = players.first { it.human }

    private fun shot(name: String, tall: Boolean = false, content: @Composable () -> Unit) =
        listOf(false, true).forEach { landscape ->
            val (w, h) = if (landscape) 915 to 412 else 412 to (if (tall) 1400 else 915)
            val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
                CompositionLocalProvider(LocalDesktopSheets provides landscape) {
                    CuteTownTheme {
                        val align = if (tall) Alignment.BottomCenter else Alignment.Center
                        Box(Modifier.fillMaxSize(), contentAlignment = align) { content() }
                    }
                }
            }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "$name-${if (landscape) "landscape" else "portrait"}.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }

    @Test
    fun rendersTheVehiclesTabAtTown() {
        val base = state()
        val s = base.copy(
            players = base.players.map {
                if (it.human) it.copy(vehicleOrder = VehicleOrder(VehicleKind.JEEPNEY, base.date.day)) else it
            },
        )
        // The Village rows are CTL-1006's shots; here the Town rows alone (the sheet scrolls to them in the game).
        val sheet = s.storeSheet(s.me(), StoreTab.Vehicles).let { sheet ->
            sheet.copy(rows = sheet.rows.filter { it.item in TOWN_ROWS })
        }
        shot("store-vehicles-town", tall = true) { StoreSheetView(sheet) {} }
    }

    @Test
    fun rendersTheVehiclesTabBelowTown() {
        val s = state().copy(townLevel = TownLevel.VILLAGE)
        val sheet = s.storeSheet(s.me(), StoreTab.Vehicles).let { sheet ->
            sheet.copy(rows = sheet.rows.filter { it.item in TOWN_ROWS })
        }
        shot("store-vehicles-village", tall = true) { StoreSheetView(sheet) {} }
    }

    @Test
    fun rendersTheProfessionalTestIntro() = shot("pro-test-intro") {
        val s = state()
        LicenseTestPanel(s.licenseTestUi(s.me(), LicenseView(professional = true)), onAction = {})
    }

    @Test
    fun rendersAProfessionalTestQuestion() = shot("pro-test-question") {
        val s = state()
        LicenseTestPanel(
            s.licenseTestUi(s.me(), LicenseView(LicenseStage.Questions, professional = true)),
            onAction = {},
        )
    }

    @Test
    fun rendersTheRouteFranchiseCard() = shot("route-franchise-card") {
        val s = state(professional = true, Vehicle(VehicleKind.JEEPNEY))
        FranchiseCardPanel(s.routeFranchiseCard(s.me()), onAction = {})
    }

    @Test
    fun rendersTheTripCard() = shot("trip-card") {
        val s = state(professional = true, Vehicle(VehicleKind.JEEPNEY))
        JeepneyTripCardPanel(s.jeepneyTripCard(9), onAction = {})
    }

    @Test
    fun rendersTheJeepneyCardWithHireADriver() {
        val base = state(professional = true, Vehicle(VehicleKind.JEEPNEY, condition = 92))
        val s = base.copy(
            players = base.players.map { if (it.human) it.copy(routeFranchise = Franchise(sinceDay = 33)) else it },
        )
        val player = s.me()
        shot("bag-jeepney-driver", tall = true) {
            BagSheetView(
                s.bagSheet(player, null).copy(tab = BagTab.Vehicle),
                null,
                vehicle = s.vehiclePanel(player, indoors = false),
            ) {}
        }
    }

    @Test
    fun rendersTheNightsTransportLines() = shot("night-transport") {
        val transport = listOf(
            SummaryLine(tricycleRidesLine(2), 30, LineKind.Income),
            SummaryLine(jeepneyTripsLine(3), 1_920, LineKind.Income),
            SummaryLine(driverNightLine(VehicleKind.TRICYCLE, 8, 0, 120, 250), -130, LineKind.Cost),
            SummaryLine("Fuel", -110, LineKind.Cost),
        )
        NightSummaryPanel(
            NightSheet(
                title = "Rainy 12 is done",
                stall = emptyList(),
                today = listOf(SummaryLine("Meals", -120, LineKind.Cost)),
                total = SummaryLine("Today", 1_590, LineKind.Total),
                goods = emptyList(),
                growth = listOf(SummaryLine("Labor +72 XP")),
                storms = emptyList(),
                cashNow = SummaryLine("Cash now", 26_070, LineKind.Total),
                owed = null,
                tomorrow = "Rainy 13 · Mon · Rain",
                wake = "Wake at 05:00 with full stamina",
                transport = transport,
                transportNet = transportNet(transport),
            ),
            onSleep = {},
        )
    }

    private companion object {
        val TOWN_ROWS = setOf(StoreItem.Vehicle(VehicleKind.MULTICAB), StoreItem.Vehicle(VehicleKind.JEEPNEY))
    }
}
