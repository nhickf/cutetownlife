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
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.FRANCHISE_WHAT
import com.creativegrpcx.cutetownlife.core.ui.PASSENGER_TITLE
import com.creativegrpcx.cutetownlife.core.ui.PASS_RIDE
import com.creativegrpcx.cutetownlife.core.ui.driveTitle
import com.creativegrpcx.cutetownlife.core.ui.passengerFareLine
import com.creativegrpcx.cutetownlife.core.ui.passengerLine
import com.creativegrpcx.cutetownlife.core.ui.takeRideButton
import com.creativegrpcx.cutetownlife.core.ui.tricycleRidesLine
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the tricycle's screens (CTL-1009, D-1503) to docs/screenshots/CTL-1009, portrait (412 x 915) and landscape
 * (915 x 412), Light, placeholder art only: the franchise card, a passenger card, the drive card and the night
 * summary's transport lines.
 */
class TransportScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-1009").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun state(): GameState {
        val s = GameState.newSolo(seed = 1, role = Role.FARMER)
        val human = s.players.first { it.human }.copy(clock = Clock.at(10, 20), cash = 24_480)
        return s.copy(players = s.players.map { if (it.id == human.id) human else it })
    }

    private fun shot(name: String, content: @Composable () -> Unit) = listOf(false, true).forEach { landscape ->
        val (w, h) = if (landscape) 915 to 412 else 412 to 915
        val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
            CompositionLocalProvider(LocalDesktopSheets provides landscape) {
                CuteTownTheme {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
                }
            }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name-${if (landscape) "landscape" else "portrait"}.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private val passenger = PassengerCardUi(
        passengerId = "ride-40-10-0",
        title = PASSENGER_TITLE,
        lines = listOf(passengerLine("Celine", "Market"), passengerFareLine(15, "she")),
        passButton = PASS_RIDE,
        takeButton = takeRideButton("her"),
    )

    @Test
    fun rendersTheFranchiseCard() = shot("franchise-card") {
        val s = state()
        val card = s.franchiseCard(s.players.first { it.human })
        check(card.lines.last() == FRANCHISE_WHAT)
        FranchiseCardPanel(card, onAction = {})
    }

    @Test
    fun rendersThePassengerCard() = shot("passenger-card") {
        PassengerCardPanel(passenger, onAction = {})
    }

    @Test
    fun rendersTheDriveCard() = shot("drive-card") {
        PassengerCardPanel(passenger.copy(drive = DriveCardUi(driveTitle("Market", 3))), onAction = {})
    }

    @Test
    fun rendersTheNightsTransportLines() = shot("night-transport") {
        val transport = listOf(
            SummaryLine(tricycleRidesLine(9), 135, LineKind.Income),
            SummaryLine("Fuel", -30, LineKind.Cost),
            SummaryLine("Tricycle lease", -300, LineKind.Cost),
        )
        NightSummaryPanel(
            NightSheet(
                title = "Rainy 12 is done",
                stall = emptyList(),
                today = listOf(SummaryLine("Meals", -120, LineKind.Cost)),
                total = SummaryLine("Today", -315, LineKind.Total),
                goods = emptyList(),
                growth = listOf(SummaryLine("Labor +54 XP")),
                storms = emptyList(),
                cashNow = SummaryLine("Cash now", 24_165, LineKind.Total),
                owed = null,
                tomorrow = "Rainy 13 · Mon · Rain",
                wake = "Wake at 05:00 with full stamina",
                transport = transport,
                transportNet = transportNet(transport),
            ),
            onSleep = {},
        )
    }
}
