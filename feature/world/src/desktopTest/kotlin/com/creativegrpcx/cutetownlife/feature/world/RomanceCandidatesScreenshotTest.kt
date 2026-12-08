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
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.villagerLines
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the six romance candidates arriving (CTL-897) to docs/screenshots/CTL-897: the plaza at 10:00 on a dry Monday
 * with Celine (her bread stand) and Mika standing on it, and the talk box with Ivy at her post; each in Light and Dusk,
 * phone portrait and landscape. The real village map and schedules from a fake state; no atlas (placeholder boxes).
 */
class RomanceCandidatesScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-897").apply { mkdirs() }
    private val village = RealMaps.map("village-v1")
    private val grid = RealMaps.grid(village)
    private val places = NeighbourPlaces(village, grid)
    private val monday: GameState = GameState.newSolo(seed = 3, role = Role.FARMER).copy(date = GameDate(1))
    private val ten = Clock.at(10, 0)

    private fun name(mode: ThemeMode) = if (mode == ThemeMode.Light) "light" else "dusk"

    private fun render(file: String, width: Int, height: Int, mode: ThemeMode, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) { content() }
        }.use {
            it.render(0L)
            it.render(600_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        val f = File(out, file)
        f.writeBytes(png)
        assertTrue(f.length() > 0)
    }

    @Test
    fun plazaWithCelineAndMika() {
        assertEquals(Weather.CLEAR, monday.weather)
        val folks = villagersAt(monday, places, village, grid, ten)
        val standing = standingOn(village, folks)
        val celine = assertNotNull(standing.firstOrNull { it.villagerId == "celine" }, "Celine on the plaza")
        val mika = assertNotNull(standing.firstOrNull { it.villagerId == "mika" }, "Mika on the plaza")
        println("10:00 plaza: celine ${celine.at} mika ${mika.at}")
        val centre = PixelPoint((celine.at.x + mika.at.x) / 2, (celine.at.y + mika.at.y) / 2)
        val state = WorldUiState(
            loading = false,
            hud = HudUi(ten.toString(), false, "Dry 1 · Mon", WeatherIcon.Clear, "₱1,000", 100, 100),
            map = village,
            arrival = Arrival(village.id, centre, 1),
            clerks = monday.clerksOn(village, ten, folks),
        )
        assertTrue(state.clerks.any { it.villagerId == "celine" } && state.clerks.any { it.villagerId == "mika" })
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            render("plaza-celine-mika-${name(mode)}-portrait.png", 412, 915, mode) { WorldScreen(state, {}) }
            render("plaza-celine-mika-${name(mode)}-landscape.png", 915, 412, mode) { WorldScreen(state, {}) }
        }
    }

    @Test
    fun talkWithIvy() {
        val folks = villagersAt(monday, places, village, grid, ten)
        assertNotNull(standingOn(village, folks).firstOrNull { it.villagerId == "ivy" }, "Ivy at her post")
        val ivy = TalkUi(
            villagerId = "ivy",
            name = "Ivy",
            role = "Nurse",
            look = "ivy",
            counter = null,
            hearts = "0 of 10",
            heartProgress = 0.2f,
            line = villagerLines("ivy")!!.clear,
            gift = true,
            shop = null,
        )
        val atlas = Atlas(image = null, sprites = emptyMap())
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for ((size, w, h) in listOf(Triple("portrait", 412, 915), Triple("landscape", 915, 412))) {
                render("talk-ivy-${name(mode)}-$size.png", w, h, mode) {
                    Box(
                        Modifier.fillMaxSize().background(Primitives.Leaf500),
                        contentAlignment = Alignment.BottomCenter,
                    ) { TalkBox(ivy, atlas, {}, Modifier.padding(8.dp)) }
                }
            }
        }
    }
}
