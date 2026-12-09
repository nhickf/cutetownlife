package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the traveling jeweler (CTL-929, D-904) to docs/screenshots/CTL-929, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the plaza at 13:00 on the Summer Fruit Fair and on the Christmas Festival with the cart, the
 * cart's sheet over the world, and the HUD with the Refreshed chip. Our art only (our-art v31); the map's tiles are
 * placeholders.
 */
class JewelerScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-929").apply { mkdirs() }

    private fun atlas(): Atlas {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val json = File(dir, "our-art-v31.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v31.png").readBytes()).toComposeImageBitmap()
        return Atlas(image = image, sprites = Atlas.parse(json))
    }

    private fun GameState.human(): Player = players.first { it.human }

    private fun state(date: GameDate): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = date)
        return start.copy(
            players = start.players.map {
                if (!it.human) it else it.copy(clock = Clock.at(13, 0), stamina = 80, cash = 20_000)
            },
        )
    }

    private fun village(date: GameDate): TiledMap {
        val dress = assertNotNull(festivalDress(date, Clock.at(13, 0), carts = true))
        val map = TiledMap.parse("village-v1", File(designRepoRoot(), "docs/design/maps/village-v1.tmj").readText())
            .withFestival(dress)
        assertTrue(map.interactables.any { it.kind == JEWELER })
        return map
    }

    private fun world(jeweler: JewelerTab? = null): WorldUiState {
        val date = GameDate(109)
        val state = state(date)
        val human = state.human()
        val map = village(date)
        val view = jeweler?.let {
            JewelerView(
                tab = it,
                itemId = if (it ==
                    JewelerTab.Rings
                ) {
                    ItemIds.SIMPLE_RING
                } else {
                    null
                },
            )
        }
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = human.clock.toString(),
                afterMidnight = false,
                date = "Cool 25 · Sat",
                weather = WeatherIcon.Clear,
                cash = "₱${human.cash}",
                stamina = human.stamina,
                maxStamina = 100,
            ),
            map = map,
            // Just below the stand, facing it: the context button reads Jeweler.
            arrival = Arrival(map.id, PixelPoint(608, 266), serial = 1),
            inReach = InReach(Verb.Jeweler, interactable = map.interactables.first { it.kind == JEWELER }),
            jewelerView = view,
            jeweler = view?.let { state.jewelerSheet(human, it) },
            jewelerAt = jewelerFeet(map),
        )
    }

    private fun shot(name: String, ui: WorldUiState) {
        val atlas = atlas()
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CompositionLocalProvider(LocalDesktopSheets provides false) {
                        CuteTownTheme(mode = mode) { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
                    }
                }.use {
                    it.render(0L)
                    it.render(600_000_000L)
                    it.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
                }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Test
    fun rendersThePlazaWithTheJeweler() {
        val ui = world()
        assertEquals(Verb.Jeweler, ui.inReach?.verb)
        assertNotNull(ui.jewelerAt)
        shot("plaza-jeweler-christmas", ui)
    }

    @Test
    fun rendersTheRingsSheet() {
        val ui = world(JewelerTab.Rings)
        assertEquals("Buy · ₱4,500", assertNotNull(ui.jeweler).button)
        shot("sheet-rings", ui)
    }

    @Test
    fun rendersTheGemsSheet() {
        shot("sheet-gems", world(JewelerTab.Gems))
    }
}
