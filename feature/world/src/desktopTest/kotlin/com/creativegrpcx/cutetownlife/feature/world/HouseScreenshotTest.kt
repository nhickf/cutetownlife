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
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.MapView
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders house upgrade 2 (CTL-828, D-804) to docs/screenshots/CTL-828, no atlas (placeholder art): the Hardware
 * Store's House tab with upgrade 1 owned, house-3 inside, and the village's house grown to upgrade 2.
 */
class HouseScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-828").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun map(id: String) = TiledMap.parse(id, File(docs, "design/maps/$id.tmj").readText()).withFestival(null)

    @Test
    fun rendersTheHouseTabWithUpgradeOneOwned() {
        val start = GameState.newFarmer(seed = 1)
        val state = start.copy(
            players = start.players.map { it.copy(cash = 92_400, houseUpgrade1 = true, clock = Clock.at(8, 0)) },
        )
        val sheet = state.storeSheet(state.players.single(), StoreTab.House)
        assertEquals(listOf("Owned", "Buy · ₱80,000", "Later"), sheet.rows.map { it.action })
        shot("house-tab-upgrade-1-owned") { StoreSheetView(sheet) {} }
    }

    @Test
    fun rendersHouseThreeInside() {
        val house = map("house-3")
        val focus = PixelPoint(house.pixelWidth / 2, house.pixelHeight / 2)
        shot("house-3-inside", width = 915, height = 412) {
            MapView(house, Atlas.Placeholder, focus, Modifier.fillMaxSize(), unitPx = 3)
        }
    }

    @Test
    fun rendersTheVillageHouseAfterUpgradeTwo() {
        val village = map("village-v1").withHouse(2)
        val focus = PixelPoint(88, 200)
        shot("village-house-3", width = 915, height = 412) {
            MapView(village, Atlas.Placeholder, focus, Modifier.fillMaxSize(), unitPx = 3)
        }
    }
}
