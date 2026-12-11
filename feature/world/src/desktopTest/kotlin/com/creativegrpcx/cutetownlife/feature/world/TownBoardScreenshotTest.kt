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
 * Renders the town board, the level-up card and the jobs board with the town jobs (CTL-996) to
 * docs/screenshots/CTL-996, Light, portrait (412 x 915) and landscape (915 x 412). Placeholder art only.
 */
class TownBoardScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-996").apply { mkdirs() }

    private fun village(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = GameDate(60))
        return start.copy(
            population = 214,
            townLevel = TownLevel.VILLAGE,
            projects = setOf(TownProject.QUARRY_ROAD),
            townProject = ProjectRun(TownProject.PUBLIC_SCHOOL, funded = 40_000, startedOn = 50),
        )
    }

    private fun town(): GameState = village().copy(
        population = 420,
        townLevel = TownLevel.TOWN,
        projects = setOf(TownProject.QUARRY_ROAD),
        townProject = null,
    )

    private fun shot(name: String, tall: Boolean = false, content: @Composable (SheetLayout) -> Unit) {
        val sizes = listOf("portrait" to (412 to (if (tall) 2600 else 915)), "landscape" to (915 to 412))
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

    private fun board(state: GameState) = state.townBoard(state.players.first { it.human }, "Bagong Nayon")

    @Test
    fun boardAtVillage() = village().let { s -> shot("board-village") { TownBoardSheetView(board(s), it) {} } }

    @Test
    fun boardAtTown() = town().let { s -> shot("board-town") { TownBoardSheetView(board(s), it) {} } }

    @Test
    fun levelUpCard() {
        val s = town()
        val card = s.townLevelUpCard(TownLevel.TOWN, s.players.first { it.human })
        shot("level-up") { TownLevelUpPanel(card, {}) }
        shot("level-up-opened") { TownLevelUpPanel(card.copy(showing = true), {}) }
    }

    @Test
    fun jobsBoards() {
        for ((name, s) in listOf("jobs-village" to village(), "jobs-town" to town())) {
            val p = s.players.first { it.human }
            shot(name, tall = true) { JobsSheet(s.jobsBoard(p), layout = it) {} }
        }
    }
}
