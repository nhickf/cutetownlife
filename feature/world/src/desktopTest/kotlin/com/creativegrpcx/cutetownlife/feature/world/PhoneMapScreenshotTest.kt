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
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the phone's Map (CTL-820, D-202) to docs/screenshots/CTL-820, no atlas: the real village-v1.tmj, the
 * player at the start spawn at 6:10 on day 1, the Market selected (hours and the walk from the engine and A*), in
 * portrait (bottom sheet) and landscape (side panel).
 */
class PhoneMapScreenshotTest {
    private val root = repoRoot()
    private val out = File(root, "docs/screenshots/CTL-820").apply { mkdirs() }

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

    private fun marketSelected(): PhoneMap {
        val village = TiledMap.parse(
            "village-v1",
            File(root, "docs/design/maps/village-v1.tmj").readText(),
        ).withFestival(null)
        val grid = CollisionGrid.of(village)
        val state = GameState.newSolo(seed = 1, role = Role.FARMER)
        val player = state.players.first { it.human }.copy(clock = Clock.at(6, 10))
        val you = village.tileAt(village.spawns.getValue("player-start"))
        val map = state.phoneMap(player, village, grid, you, selected = "Market")
        assertEquals("Market · open 5:00 to 10:00", map.card?.title)
        return map
    }

    @Test
    fun rendersTheMapPortrait() {
        val map = marketSelected()
        shot("phone-map-portrait") { PhoneSheetView(PhoneSheet.MapApp(map)) {} }
    }

    @Test
    fun rendersTheMapLandscape() {
        val map = marketSelected()
        shot("phone-map-landscape", width = 1280, height = 800) { PhoneSheetView(PhoneSheet.MapApp(map)) {} }
    }
}
