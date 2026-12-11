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
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.ProjectRun
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the Map app's Region view (CTL-1000, D-1501) to docs/screenshots/CTL-1000, no atlas: the road repair built
 * and the fishing pier being funded (₱22,400 of ₱40,000), the quarry selected and the closed coast, in portrait and
 * landscape; one neighbour at the quarry (who is where, as on a server).
 */
class PhoneRegionScreenshotTest {
    private val root = repoRoot()
    private val out = File(root, "docs/screenshots/CTL-1000").apply { mkdirs() }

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

    private fun sheet(selected: RegionPlace): PhoneSheet.MapApp {
        val village = TiledMap.parse(
            "village-v1",
            File(root, "docs/design/maps/village-v1.tmj").readText(),
        ).withFestival(null)
        val state = GameState.newSolo(seed = 1, role = Role.FARMER).copy(
            projects = setOf(TownProject.QUARRY_ROAD),
            townProject = ProjectRun(TownProject.FISHING_PIER, funded = 22_400, startedOn = 1),
        )
        val player = state.players.first { it.human }
        val kai = state.players.first { !it.human }
        val region = state.regionMap(player, RegionPlace.VILLAGE, selected, mapOf(kai.id to QUARRY_MAP))
        val map = state.phoneMap(player, village, CollisionGrid.of(village), null, null)
            .copy(tab = MapTab.Region, region = region)
        return PhoneSheet.MapApp(map)
    }

    @Test
    fun rendersTheQuarrySelected() {
        val sheet = sheet(RegionPlace.QUARRY)
        assertEquals("Quarry · 40 min by jeep · ₱25", sheet.map.region?.card?.title)
        shot("region-quarry-portrait") { PhoneSheetView(sheet) {} }
    }

    @Test
    fun rendersAClosedPlace() {
        val sheet = sheet(RegionPlace.COAST)
        assertEquals("Coast · opens with the fishing pier", sheet.map.region?.card?.title)
        shot("region-closed-coast-portrait") { PhoneSheetView(sheet) {} }
    }

    @Test
    fun rendersTheRegionLandscape() {
        shot("region-quarry-landscape", width = 1280, height = 800) { PhoneSheetView(sheet(RegionPlace.QUARRY)) {} }
        shot("region-closed-coast-landscape", width = 915, height = 412) {
            PhoneSheetView(sheet(RegionPlace.COAST)) {}
        }
    }
}
