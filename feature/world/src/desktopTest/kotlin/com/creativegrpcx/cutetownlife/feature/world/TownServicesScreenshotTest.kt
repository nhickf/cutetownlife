package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the Town's services on screen (CTL-1033) to docs/screenshots/CTL-1033, Light, portrait (412 x 915) and
 * landscape (915 x 412): the level-up card naming the barber shop, the police and the firefighters, its **See what
 * opened** with the barber's job, the jobs board with the barber shop (locked at Village, open at Town) and the
 * morning card's police line. Placeholder art only.
 */
class TownServicesScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-1033").apply { mkdirs() }

    private fun village(): GameState = GameState.newSolo(seed = 1, role = Role.WORKER).copy(
        date = GameDate(60),
        population = 214,
        townLevel = TownLevel.VILLAGE,
        projects = setOf(TownProject.QUARRY_ROAD),
    )

    private fun town(): GameState = village().copy(population = 320, townLevel = TownLevel.TOWN)

    private fun shot(name: String, tall: Boolean = false, content: @Composable (SheetLayout) -> Unit) {
        val sizes = listOf("portrait" to (412 to (if (tall) 2800 else 915)), "landscape" to (915 to 412))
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

    @Test
    fun levelUpCard() {
        val s = town()
        val card = s.townLevelUpCard(TownLevel.TOWN, s.players.first { it.human })
        assertTrue(card.lines.joinToString(" ").contains("barber shop"), "${card.lines}")
        assertEquals(Job.BARBER_SHOP.label().first, card.jobs.last().name)
        shot("level-up") { TownLevelUpPanel(card, {}) }
        shot("level-up-opened") { TownLevelUpPanel(card.copy(showing = true), {}) }
    }

    @Test
    fun jobsBoards() {
        for ((name, s) in listOf("jobs-village" to village(), "jobs-town" to town())) {
            val p = s.players.first { it.human }
            val board = s.jobsBoard(p)
            assertTrue(board.rows.any { it.job == Job.BARBER_SHOP })
            shot(name, tall = true) { JobsSheet(board, layout = it) {} }
        }
    }

    @Test
    fun morningCardWithThePolice() {
        val s = town()
        val card = MorningCard("Dry 5 · Fri", WeatherIcon.Clear, "Clear all day", listOf("Payday is tomorrow."))
            .withIncidents(null, null, s.tunables.drama, police = true)
        assertEquals("The police patrol the village now.", card.today.first())
        shot("morning-police") { MorningCardPanel(card, {}, Modifier.padding(8.dp)) }
    }
}
