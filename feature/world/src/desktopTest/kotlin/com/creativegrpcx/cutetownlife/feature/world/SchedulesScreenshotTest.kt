package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the villagers walking their day (CTL-878) to docs/screenshots/CTL-878: the plaza at 18:00 (Teddy walking in
 * from the store) and 18:30, a rainy evening in the eatery, and the Hardware Store at lunch with its closed toast. The
 * real maps, the schedules from a fake state; no atlas (placeholder boxes, no pack art).
 */
class SchedulesScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-878").apply { mkdirs() }
    private val village = RealMaps.map("village-v1")
    private val places = NeighbourPlaces(village, RealMaps.grid(village))
    private val monday: GameState = GameState.newSolo(seed = 3, role = Role.FARMER).copy(date = GameDate(1))

    private fun state(game: GameState, map: TiledMap, clock: Clock, camera: PixelPoint, dusk: Boolean = false) =
        WorldUiState(
            loading = false,
            hud = HudUi(
                clock.toString(),
                false,
                "Dry 1 · Mon",
                if (game.weather == Weather.RAIN) WeatherIcon.Rain else WeatherIcon.Clear,
                "₱1,000",
                100,
                100,
            ),
            map = map,
            arrival = Arrival(map.id, camera, 1),
            clerks = game.clerksOn(map, clock, villagersAt(game, places, map, RealMaps.grid(map), clock)),
        )

    private fun shot(name: String, width: Int, height: Int, state: WorldUiState) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { WorldScreen(state, {}) }
        }.use {
            it.render(0L)
            it.render(600_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        val file = File(out, name)
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private val fountain get() = village.spawns.getValue("pilar")

    @Test
    fun plazaAt1800() {
        val s = state(monday, village, Clock.at(18, 0), PixelPoint(fountain.x, fountain.y + 24))
        println("18:00 plaza: " + s.clerks.map { "${it.name} ${it.at} walking=${it.walking}" })
        // CTL-922: Rosa, Ben, Lita, Iris and Joy on the plaza too, Tomas at his watch on its south side.
        assertEquals(16, s.clerks.size, "thirteen on the plaza, Teddy and Raf walking in, Tomas on watch")
        shot("plaza-1800.png", 412, 915, s)
        shot("plaza-1800-landscape.png", 915, 412, s)
    }

    @Test
    fun plazaAt1830() {
        val s = state(monday, village, Clock.at(18, 30), PixelPoint(fountain.x, fountain.y + 24))
        assertEquals(16, s.clerks.count { !it.walking }, "fifteen on the plaza and Tomas on watch")
        shot("plaza-1830.png", 412, 915, s)
    }

    @Test
    fun rainyEveningInTheEatery() {
        val eatery = RealMaps.map("eatery")
        val wet = monday.copy(weather = Weather.RAIN)
        val door = assertNotNull(eatery.spawns["door"])
        val s = state(wet, eatery, Clock.at(18, 30), door)
        assertEquals(17, s.clerks.size, "Mel behind her counter and sixteen at the tables (CTL-922: six more)")
        shot("eatery-rainy-1830.png", 412, 915, s)
        shot("eatery-rainy-1830-landscape.png", 915, 412, s)
    }

    @Test
    fun theStoreAtLunch() {
        val store = RealMaps.map("hardware-store")
        val door = assertNotNull(store.spawns["door"])
        val folks = villagersAt(monday, places, store, RealMaps.grid(store), Clock.at(12, 30))
        val closed = assertNotNull(monday.closedWith(Counter.HARDWARE_STORE, Clock.at(12, 30), folks))
        val s = state(monday, store, Clock.at(12, 30), door).copy(
            toast = ToastMessage(closed.detail, ToastType.Warning),
        )
        assertTrue(s.clerks.isEmpty(), "the counter stands empty")
        shot("store-at-lunch.png", 412, 915, s)
    }
}
