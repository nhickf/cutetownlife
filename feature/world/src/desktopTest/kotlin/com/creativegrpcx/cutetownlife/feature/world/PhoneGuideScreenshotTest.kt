package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.data.TutorialProgress
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the phone's Village Guide (CTL-857, D-106) to docs/screenshots/CTL-857 in Light and Dusk, no atlas (Pilar's
 * portrait is a placeholder): the list on play day 3 with day 1 read, and day 2 opened.
 */
class PhoneGuideScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-857").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        for ((mode, suffix) in listOf(ThemeMode.Light to "light", ThemeMode.Dusk to "dusk")) {
            val png = ImageComposeScene(width = 412, height = 915, density = Density(1f)) {
                CuteTownTheme(mode = mode) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() }
                }
            }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "$name-$suffix.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }

    /** A farmer on play day 3, day 1 already read in the guide. */
    private fun dayThree(): RunningGame {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val state = solo.copy(
            date = GameDate(3),
            players = solo.players.map { if (it.human) it.copy(name = "Juan") else it },
        )
        return RunningGame(
            slot = 1,
            state = state,
            playerId = state.players.first { it.human }.id,
            villageName = "Bagong Nayon",
            tutorial = TutorialProgress(guideRead = setOf(1)),
        )
    }

    @Test
    fun rendersTheListOnDayThree() {
        val guide = phoneGuide(dayThree(), open = null)
        shot("guide-list-day3") { PhoneSheetView(PhoneSheet.GuideApp(guide), layout = SheetLayout.Bottom) {} }
    }

    @Test
    fun rendersADayOpened() {
        val guide = phoneGuide(dayThree(), open = 2)
        assertNotNull(guide.open)
        shot("guide-day2-open") { PhoneSheetView(PhoneSheet.GuideApp(guide), layout = SheetLayout.Bottom) {} }
    }
}
