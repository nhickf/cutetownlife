package com.creativegrpcx.cutetownlife.feature.world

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
import com.creativegrpcx.cutetownlife.core.designsystem.PixelToast
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Furnishings
import com.creativegrpcx.cutetownlife.core.sim.Placement
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders Decorate mode (CTL-856, D-805) to docs/screenshots/CTL-856 in Light and Dusk, phone (portrait, the bottom
 * panel) and desktop width (the side panel), no atlas (placeholder art), in house 2: a table in hand on a free spot
 * (green), the same table on the door's front tile (red, with the toast a tap there shows), and the box with nothing
 * in hand.
 */
class DecorateScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-856").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val house = TiledMap.parse("house-2", File(docs, "design/maps/house-2.tmj").readText()).withFestival(null)
    private val furniture = Furnishings.starter(1).copy(
        box = mapOf(FurnitureKind.TABLE to 1, FurnitureKind.CHAIR to 2, FurnitureKind.PLANT to 1),
        placed = Furnishings.starter(1).placed + Placement(FurnitureKind.SMALL_PLANT, 1, 2),
    )

    private fun shot(name: String, mode: ThemeMode, desktop: Boolean, content: @Composable (SheetLayout) -> Unit) {
        val (width, height) = if (desktop) 1280 to 720 else 412 to 915
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) { content(if (desktop) SheetLayout.Side else SheetLayout.Bottom) }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun each(name: String, content: @Composable (SheetLayout) -> Unit) {
        for ((mode, suffix) in listOf(ThemeMode.Light to "light", ThemeMode.Dusk to "dusk")) {
            shot("$name-phone-$suffix", mode, desktop = false, content)
            shot("$name-desktop-$suffix", mode, desktop = true, content)
        }
    }

    private fun tableAt(tile: Tile) = decorateUi(
        house,
        furniture,
        Held(FurnitureKind.TABLE, from = null, tile = tile, flipped = false),
    )

    @Test
    fun rendersMovingAPieceGreen() {
        val decorate = tableAt(Tile(3, 4))
        val held = assertNotNull(decorate.held)
        assertTrue(held.fits)
        assertEquals(listOf(Tile(3, 4), Tile(4, 4)), held.footprint)
        each("decorate-moving-green") { layout -> DecorateView(decorate, Atlas.Placeholder, {}, layout) }
    }

    @Test
    fun rendersABlockedPlacementRedWithTheToast() {
        val room = furniture.room
        val decorate = tableAt(Tile(room.doorFront.x, room.doorFront.y))
        val held = assertNotNull(decorate.held)
        assertEquals("Keep a path to the door.", held.refusal)
        each("decorate-blocked-red") { layout ->
            Box(Modifier.fillMaxSize()) {
                DecorateView(decorate, Atlas.Placeholder, {}, layout)
                PixelToast(
                    ToastMessage(held.refusal!!, ToastType.Warning),
                    Modifier.align(Alignment.TopCenter).padding(top = 80.dp),
                )
            }
        }
    }

    @Test
    fun rendersTheBoxPanel() {
        val decorate = decorateUi(house, furniture, held = null)
        assertNull(decorate.held)
        assertEquals(
            listOf(FurnitureKind.CHAIR, FurnitureKind.PLANT, FurnitureKind.TABLE),
            decorate.box.map { it.kind },
        )
        each("decorate-box") { layout -> DecorateView(decorate, Atlas.Placeholder, {}, layout) }
    }
}
