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
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.MapView
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HouseRooms
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.placementRefusal
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders furniture on screen (CTL-855, D-805) to docs/screenshots/CTL-855 in Light and Dusk, no atlas (placeholder
 * art): the Hardware Store's Furniture tab with a table in the box, and house-2 with a table and two chairs placed.
 */
class FurnitureScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-855").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private fun shot(
        name: String,
        mode: ThemeMode,
        width: Int = 412,
        height: Int = 915,
        content: @Composable () -> Unit,
    ) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) {
                Box(
                    Modifier.fillMaxSize().background(CuteTown.colors.overlayScrim),
                    contentAlignment = Alignment.Center,
                ) { content() }
            }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun map(id: String) = TiledMap.parse(id, File(docs, "design/maps/$id.tmj").readText()).withFestival(null)

    @Test
    fun rendersTheFurnitureTab() {
        val start = GameState.newFarmer(seed = 1)
        val state = start.copy(
            players = start.players.map {
                it.copy(
                    cash = 1_250,
                    clock = Clock.at(8, 0),
                    furniture = it.furniture.copy(box = mapOf(FurnitureKind.TABLE to 1)),
                )
            },
        )
        val sheet = state.storeSheet(state.players.single(), StoreTab.Furniture)
        assertEquals(10, sheet.rows.size) // CTL-907: the pet bed, CTL-915: the child bed, CTL-1017: the workbench
        assertEquals(FURNITURE_IN_BOX, sheet.rows.single { it.name == "Table" }.note)
        for ((mode, suffix) in listOf(ThemeMode.Light to "light", ThemeMode.Dusk to "dusk")) {
            shot("furniture-tab-$suffix", mode) { StoreSheetView(sheet) {} }
        }
    }

    @Test
    fun rendersHouseTwoWithATableAndTwoChairs() {
        val room = HouseRooms.of(1)
        val layout = room.starter + listOf(
            Placement(FurnitureKind.TABLE, 4, 4),
            Placement(FurnitureKind.CHAIR, 3, 4),
            Placement(FurnitureKind.CHAIR, 6, 4, flipped = true),
        )
        layout.forEachIndexed { i, piece -> assertNull(placementRefusal(room, layout, piece, moving = i)) }
        val house = map("house-2").withFurniture(layout)
        val focus = PixelPoint(house.pixelWidth / 2, house.pixelHeight / 2)
        for ((mode, suffix) in listOf(ThemeMode.Light to "light", ThemeMode.Dusk to "dusk")) {
            shot("house-2-table-and-chairs-$suffix", mode, width = 915, height = 412) {
                MapView(house, Atlas.Placeholder, focus, Modifier.fillMaxSize(), unitPx = 3)
            }
        }
    }
}
