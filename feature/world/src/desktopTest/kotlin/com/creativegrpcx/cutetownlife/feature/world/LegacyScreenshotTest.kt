package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GovernmentTunables
import com.creativegrpcx.cutetownlife.core.sim.ProjectDonor
import com.creativegrpcx.cutetownlife.core.sim.ProjectRun
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the town board's Legacy tab and a built legacy project's plaque (CTL-997) to docs/screenshots/CTL-997, Light,
 * portrait (412 x 915) and landscape (915 x 412). Placeholder art only.
 */
class LegacyScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-997").apply { mkdirs() }

    /** A Town in year 2: the village list built, the central park built with donors, our own festival funding. */
    private fun town(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = GameDate(130))
        val village = GovernmentTunables.DEFAULT_PROJECTS.filterValues { !it.legacy }.keys
        val ids = start.players.map { it.id }
        return start.copy(
            population = 640,
            townLevel = TownLevel.TOWN,
            projects = village + TownProject.CENTRAL_PARK,
            townProject = ProjectRun(TownProject.OWN_FESTIVAL, funded = 92_000, startedOn = 120),
            legacyDonors = mapOf(
                TownProject.CENTRAL_PARK to listOf(
                    ProjectDonor(ids[1], 12_000),
                    ProjectDonor(ids[0], 5_000),
                    ProjectDonor(ids[2], 1_500),
                ),
            ),
        )
    }

    private fun shot(name: String, content: @Composable (SheetLayout) -> Unit) {
        val sizes = listOf("portrait" to (412 to 915), "landscape" to (915 to 412))
        for ((orient, size) in sizes) {
            val layout = if (orient == "portrait") SheetLayout.Bottom else SheetLayout.Side
            val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                CuteTownTheme(mode = ThemeMode.Light) {
                    Box(
                        Modifier.fillMaxSize().background(Primitives.Leaf500),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        content(layout)
                    }
                }
            }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "$name-$orient.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }

    private fun board(state: GameState, view: TownBoardView) =
        state.townBoard(state.players.first { it.human }, "Bagong Nayon", view)

    @Test
    fun legacyTab() = town().let { s ->
        shot("legacy-tab") { TownBoardSheetView(board(s, TownBoardView(TownBoardTab.Legacy)), it) {} }
    }

    @Test
    fun legacyPlaque() = town().let { s ->
        val view = TownBoardView(TownBoardTab.Legacy, plaque = TownProject.CENTRAL_PARK)
        shot("legacy-plaque") { TownBoardSheetView(board(s, view), it) {} }
    }
}
