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
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Forecast
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMiddle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the phone (CTL-819, D-202) to docs/screenshots/CTL-819, no atlas, on the engine's real state: day 9 with a
 * typhoon announced, rain tomorrow and yesterday's middles a peso or two off. The home with its NEW badge and the
 * Village Daily in portrait, the Village Daily again in landscape (the side panel).
 */
class PhoneScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-819").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun morning(): GameState {
        val state = GameState.newSolo(seed = 1, role = Role.FARMER)
        val today = GameDate(9)
        val base = state.copy(
            date = today,
            storms = listOf(Storm(StormStrength.TYPHOON, GameDate(11), GameDate(8), cropLossPercent = 40)),
            forecast = listOf(Forecast(today.next(), Weather.RAIN)),
        )
        val rows = base.marketRows()
        val offsets = listOf(2L, -1L, 0L, 1L, -2L)
        return base.copy(
            middleHistory = rows.mapIndexed { i, row ->
                val today = base.wholesaleMiddle(row.itemId)
                row.itemId to listOf(today - offsets[i % offsets.size], today)
            }.toMap(),
        )
    }

    @Test
    fun rendersThePhoneHome() {
        val state = morning()
        val player = state.players.first { it.human }
        shot("phone-home-portrait") { PhoneSheetView(PhoneSheet.Home(state.phoneHome(player, unread = true))) {} }
    }

    @Test
    fun rendersTheVillageDailyPortrait() {
        shot("village-daily-portrait") { PhoneSheetView(PhoneSheet.Paper(morning().villageDaily())) {} }
    }

    @Test
    fun rendersTheVillageDailyLandscape() {
        shot("village-daily-landscape", width = 1280, height = 800) {
            PhoneSheetView(PhoneSheet.Paper(morning().villageDaily())) {}
        }
    }
}
