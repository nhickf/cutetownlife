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
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.BoardOrder
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the Calendar app (CTL-822, D-301) to docs/screenshots/CTL-822, no atlas (the markers draw as glyphs): Rainy 9
 * with a typhoon announced for Rainy 11, Rainy 11 selected, in portrait (bottom sheet) and landscape (the wide side
 * panel: grid left, detail right); and the phone home with the Calendar tile and its badge on Rainy 15 (a payday and a
 * board order of yours ending).
 */
class PhoneCalendarScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-822").apply { mkdirs() }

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

    private fun rainy9(): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val state = solo.copy(
            date = GameDate(37),
            storms = listOf(Storm(StormStrength.TYPHOON, GameDate(39), GameDate(36), 40)),
            players = solo.players.map { if (it.human) it.copy(clock = Clock.at(6, 10)) else it },
        )
        return state to state.players.first { it.human }
    }

    private fun calendar(): PhoneCalendar {
        val (state, player) = rainy9()
        val calendar = state.phoneCalendar(player, page = 0, selected = 39)
        assertEquals("Rainy 11 · Thu · in 2 days", calendar.detail?.header)
        return calendar
    }

    @Test
    fun rendersTheCalendarPortrait() {
        val calendar = calendar()
        shot("calendar-portrait") {
            PhoneSheetView(PhoneSheet.CalendarApp(calendar), layout = SheetLayout.Bottom) {}
        }
    }

    @Test
    fun rendersTheCalendarLandscape() {
        val calendar = calendar()
        shot("calendar-landscape", width = 1280, height = 800) {
            PhoneSheetView(PhoneSheet.CalendarApp(calendar), layout = SheetLayout.Side) {}
        }
    }

    @Test
    fun rendersThePhoneHomeWithTheCalendarTile() {
        val (rainy, _) = rainy9()
        val human = rainy.players.first { it.human }
        val state = rainy.copy(
            date = GameDate(43),
            storms = emptyList(),
            board = listOf(BoardOrder(1, human.id, OrderSide.SELL, "tomato", 20, 60, lastDay = 43)),
        )
        val home = state.phoneHome(state.players.first { it.human }, unread = true)
        assertEquals("2", home.tiles.first { it.app == PhoneApp.Calendar }.badge)
        shot("phone-home-calendar") { PhoneSheetView(PhoneSheet.Home(home), layout = SheetLayout.Bottom) {} }
    }
}
