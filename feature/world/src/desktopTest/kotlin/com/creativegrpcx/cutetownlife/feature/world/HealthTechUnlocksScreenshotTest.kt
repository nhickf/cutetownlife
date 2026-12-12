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
 * Renders the skills panel's Health and Tech details (CTL-1034) to docs/screenshots/CTL-1034, no atlas, on the
 * engine's real numbers: a worker at Health 3 (400 XP) and Tech 2 (120 XP), portrait and landscape (1280 x 800, as CTL-811's skills shots: the sheet shows every unlock).
 */
class HealthTechUnlocksScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-1034").apply { mkdirs() }

    private fun shot(name: String, width: Int, height: Int, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun worker(): Pair<GameState, Player> {
        val state = GameState.newSolo(seed = 1, role = Role.WORKER)
        val xp = mapOf(Skill.LABOR to 112L, Skill.HEALTH to 400L, Skill.TECH to 120L).mapValues { it.value * 1_000 }
        val human = state.players.first { it.human }.copy(skillMilliXp = xp)
        return state.copy(players = state.players.map { if (it.id == human.id) human else it }) to human
    }

    private fun detail(name: String, skill: Skill, width: Int, height: Int) {
        val (state, player) = worker()
        val bag = state.bagSheet(player, null).copy(tab = BagTab.Skills)
        shot(name, width, height) { BagSheetView(bag, state.skillsPanel(player, skill)) {} }
    }

    @Test
    fun rendersTheHealthDetailPortrait() = detail("health-detail-portrait", Skill.HEALTH, 412, 915)

    @Test
    fun rendersTheHealthDetailLandscape() = detail("health-detail-landscape", Skill.HEALTH, 1280, 800)

    @Test
    fun rendersTheTechDetailPortrait() = detail("tech-detail-portrait", Skill.TECH, 412, 915)

    @Test
    fun rendersTheTechDetailLandscape() = detail("tech-detail-landscape", Skill.TECH, 1280, 800)
}
