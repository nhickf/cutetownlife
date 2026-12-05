package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the skills panel (CTL-811, D-204) to docs/screenshots/CTL-811, no atlas, on the engine's real numbers: a
 * worker at Labor 2 (112 XP) with a little Business and Farming, the panel in portrait and landscape, and Labor's
 * detail.
 */
class SkillsScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-811").apply { mkdirs() }

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun worker(): Pair<GameState, Player> {
        val state = GameState.newSolo(seed = 1, role = Role.WORKER)
        val xp = mapOf(Skill.LABOR to 112L, Skill.BUSINESS to 30L, Skill.FARMING to 15L).mapValues { it.value * 1_000 }
        val human = state.players.first { it.human }.copy(skillMilliXp = xp)
        return state.copy(players = state.players.map { if (it.id == human.id) human else it }) to human
    }

    private fun bag(state: GameState, player: Player) = state.bagSheet(player, null).copy(tab = BagTab.Skills)

    @Test
    fun rendersThePanel() {
        val (state, player) = worker()
        shot("skills") { BagSheetView(bag(state, player), state.skillsPanel(player, null)) {} }
    }

    @Test
    fun rendersThePanelLandscape() {
        val (state, player) = worker()
        shot("skills-landscape", width = 1280, height = 800) {
            BagSheetView(bag(state, player), state.skillsPanel(player, null)) {}
        }
    }

    @Test
    fun rendersADetail() {
        val (state, player) = worker()
        shot("skill-detail-labor") { BagSheetView(bag(state, player), state.skillsPanel(player, Skill.LABOR)) {} }
    }
}
