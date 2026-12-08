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
 * Renders the last seven villagers' days (CTL-922) to docs/screenshots/CTL-922: the Village Hall at 10:00 on a dry
 * Monday with Rosa at the Chief's desk and Ben in the room, the plaza at 22:00 with Tomas on his night watch, and the
 * talk box with Joy at the School door; each in Light and Dusk, phone portrait and landscape. The real maps and
 * schedules from a fake state; no atlas (placeholder figures).
 */
class LastSevenScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-922").apply { mkdirs() }
    private val village = RealMaps.map("village-v1")
    private val grid = RealMaps.grid(village)
    private val places = NeighbourPlaces(village, grid)
    private val monday: GameState = GameState.newSolo(seed = 3, role = Role.FARMER).copy(date = GameDate(1))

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

    private fun both(file: String, state: WorldUiState) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            render("$file-${name(mode)}-portrait.png", 412, 915, mode) { WorldScreen(state, {}) }
            render("$file-${name(mode)}-landscape.png", 915, 412, mode) { WorldScreen(state, {}) }
        }
    }

    @Test
    fun villageHallWithRosaAndBen() {
        val hall = RealMaps.map("village-hall")
        val ten = Clock.at(10, 0)
        val folks = villagersAt(monday, places, hall, RealMaps.grid(hall), ten)
        val clerks = monday.clerksOn(hall, ten, folks)
        val rosa = assertNotNull(clerks.firstOrNull { it.villagerId == "rosa" }, "Rosa in the hall")
        assertEquals(hall.spawns.getValue("chief"), rosa.at)
        assertNotNull(clerks.firstOrNull { it.villagerId == "ben" }, "Ben in the hall")
        val state = WorldUiState(
            loading = false,
            hud = HudUi(ten.toString(), false, "Dry 1 · Mon", WeatherIcon.Clear, "₱1,000", 100, 100),
            map = hall,
            arrival = Arrival(hall.id, hall.spawns.getValue("door"), 1),
            clerks = clerks,
        )
        both("hall-rosa-ben", state)
    }

    @Test
    fun plazaAtNightWithTomas() {
        val night = Clock.at(22, 0)
        val folks = villagersAt(monday, places, village, grid, night)
        val tomas = assertNotNull(standingOn(village, folks).firstOrNull { it.villagerId == "tomas" }, "Tomas on watch")
        assertEquals(village.spawns.getValue("tomas"), tomas.at)
        val life = assertNotNull(ambientLife(village, grid, monday.worldSeed, 1, night, Weather.CLEAR, null, false))
        assertTrue(life.night)
        val state = WorldUiState(
            loading = false,
            hud = HudUi(night.toString(), false, "Dry 1 · Mon", WeatherIcon.Clear, "₱1,000", 100, 100),
            map = village,
            arrival = Arrival(village.id, PixelPoint(tomas.at.x, tomas.at.y - 48), 1),
            clerks = monday.clerksOn(village, night, folks),
            ambient = life,
        )
        both("plaza-night-tomas", state)
    }

    @Test
    fun talkWithJoy() {
        val nine = Clock.at(9, 0)
        val folks = villagersAt(monday, places, village, grid, nine)
        assertNotNull(standingOn(village, folks).firstOrNull { it.villagerId == "joy" }, "Joy at the School door")
        val joy = TalkUi(
            villagerId = "joy",
            name = "Joy",
            role = "Day care teacher",
            look = "joy",
            counter = null,
            hearts = "0 of 10",
            heartProgress = 0.2f,
            line = villagerLines("joy")!!.clear,
            gift = true,
            shop = null,
        )
        val atlas = Atlas(image = null, sprites = emptyMap())
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for ((size, w, h) in listOf(Triple("portrait", 412, 915), Triple("landscape", 915, 412))) {
                render("talk-joy-${name(mode)}-$size.png", w, h, mode) {
                    Box(
                        Modifier.fillMaxSize().background(Primitives.Leaf500),
                        contentAlignment = Alignment.BottomCenter,
                    ) { TalkBox(joy, atlas, {}, Modifier.padding(8.dp)) }
                }
            }
        }
    }
}
