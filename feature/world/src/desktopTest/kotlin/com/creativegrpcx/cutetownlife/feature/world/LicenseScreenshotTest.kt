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
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.BROKE_DOWN_CHOICE
import com.creativegrpcx.cutetownlife.core.ui.WALK_IT_HOME
import com.creativegrpcx.cutetownlife.core.ui.brokeDownMorningLine
import com.creativegrpcx.cutetownlife.core.ui.licenseResultLine
import com.creativegrpcx.cutetownlife.core.ui.mechanicButton
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the license test and breakdown screens (CTL-1007, D-1502) to docs/screenshots/CTL-1007, portrait (412 x 915)
 * and landscape (915 x 412), Light, placeholder art only.
 */
class LicenseScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-1007").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun state(): GameState {
        val s = GameState.newSolo(seed = 1, role = Role.WORKER)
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

    private fun ui(view: LicenseView): LicenseTestUi {
        val s = state()
        return s.licenseTestUi(s.players.first { it.human }, view)
    }

    @Test
    fun rendersTheQuestion() = shot("license-question") {
        LicenseTestPanel(ui(LicenseView(LicenseStage.Questions)), onAction = {})
    }

    @Test
    fun rendersThePassedResult() = shot("license-passed") {
        LicenseTestPanel(ui(LicenseView(LicenseStage.Result, licenseResultLine(4, 5, true))), onAction = {})
    }

    @Test
    fun rendersTheIntro() = shot("license-intro") {
        LicenseTestPanel(ui(LicenseView(LicenseStage.Intro)).copy(blocked = null), onAction = {})
    }

    @Test
    fun rendersTheBreakdownCard() = shot("breakdown-card") {
        BreakdownCardPanel(
            BreakdownCardUi(
                kind = VehicleKind.MOTORCYCLE,
                title = com.creativegrpcx.cutetownlife.core.ui.BROKE_DOWN_TITLE,
                lines = listOf(brokeDownMorningLine(VehicleKind.MOTORCYCLE, 38), BROKE_DOWN_CHOICE),
                walkButton = WALK_IT_HOME,
                mechanic = mechanicButton(370),
                blocked = null,
            ),
            onAction = {},
        )
    }

    @Test
    fun rendersTheLandfallCardWithVehicles() = shot("landfall-vehicles") {
        LandfallCardPanel(
            LandfallCard(
                title = "Typhoon landfall",
                field = listOf("Tomato: 4 plots lost 40%"),
                animals = listOf("Hens are scared: happiness -10"),
                village = "The village lost power for a night.",
                vehicles = listOf("Tricycle −20% condition"),
            ),
            {},
        )
    }
}
