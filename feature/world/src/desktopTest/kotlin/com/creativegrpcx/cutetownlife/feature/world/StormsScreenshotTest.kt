package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.MapView
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.cameraOrigin
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.reduce
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders storms on screen (CTL-813, D-206) to docs/screenshots/CTL-813 on the engine's real state: the landfall
 * card (typhoon), the typhoon-day HUD over the village with the weather FX, and the night summary with a warning.
 * No pack art: the map's tiles are placeholder boxes; the FX sprites come from our own art sheet (our-art v20, in
 * git), so the rain, wind, leaves and puddles show as they will in the game.
 */
class StormsScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-813").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { content() }
        }.use { it.render(TIME_NS).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    /** A farmer with tomatoes and corn in the field and a hen (the frame's case), [storm] landing tomorrow. */
    private fun farm(storm: (GameDate) -> Storm): GameState {
        val state = GameState.newFarmer(seed = 1)
        val growing = { crop: String -> Plot.Growing(crop, 6, false, 12, 24, 0) }
        val human = state.players.first { it.human }.let {
            it.copy(
                plots = listOf(growing(ItemIds.TOMATO), growing(ItemIds.TOMATO), growing(ItemIds.CORN), Plot.Empty),
                animals = listOf(Animal(id = 1, kind = AnimalKind.CHICKEN, fedDays = 7)),
            )
        }
        return state.copy(
            players = state.players.map { if (it.id == human.id) human else it },
            storms = listOf(storm(state.date)),
            tunables = state.tunables.copy(stormTenthsPerSeason = emptyMap()),
        )
    }

    private val GameState.human: Player get() = players.first { it.human }

    private fun sleep(state: GameState): GameState = reduce(state, PlayerAction(state.human.id, Action.Sleep)).state

    private fun running(state: GameState) = RunningGame(1, state, state.human.id, "Bagong Nayon")

    @Test
    fun rendersTheLandfallCard() {
        val morning = sleep(farm { Storm(StormStrength.TYPHOON, it.next(), it, cropLossPercent = 40) })
        val storm = assertNotNull(morning.lastNight?.landfall)
        val card = landfallCard(storm, running(morning))
        assertEquals("The typhoon is here", card.title)
        shot("landfall-typhoon") {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LandfallCardPanel(card, {}) }
        }
    }

    @Test
    fun rendersTheTyphoonDayHudWithFx() {
        val village = TiledMap.parse(
            "village-v1",
            File(docs, "design/maps/village-v1.tmj").readText(),
        ).withFestival(null)
        val atlas = ourArtAtlas()
        val morning = sleep(farm { Storm(StormStrength.TYPHOON, it.next(), it, cropLossPercent = 40) })
        val fx = assertNotNull(
            weatherFx(village.id, rain = false, storm = morning.stormToday?.strength, morning.date.day, inCave = false),
        )
        val spots = fxSpots(village, CollisionGrid.of(village), fx.seed)
        val hud = HudUi(
            time = "07:40",
            afterMidnight = false,
            date = "Dry 2 · Tue",
            weather = WeatherIcon.Storm,
            cash = "₱1,250",
            stamina = 84,
            maxStamina = 100,
            wet = true,
        )
        val width = 915
        val height = 412
        val unit = 2
        val focus = village.spawns.getValue("player-start")
        val camera = cameraOrigin(focus, width / unit, height / unit, village.pixelWidth, village.pixelHeight)
        shot("hud-typhoon-fx", width, height) {
            Box(Modifier.fillMaxSize()) {
                MapView(
                    village,
                    atlas,
                    focus,
                    Modifier.fillMaxSize(),
                    wet = true,
                    unitPx = unit,
                    decals = puddleDecals(village, spots, atlas),
                )
                WeatherFxLayer(fx, spots, village, atlas, camera, unit)
                Column(Modifier.align(Alignment.TopStart).padding(8.dp)) { HudClock(hud) }
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { HudStatus(hud, {}) }
            }
        }
    }

    @Test
    fun rendersTheNightSummaryWithAWarning() {
        val evening = farm { Storm(StormStrength.TYPHOON, GameDate(it.day + 3), it, cropLossPercent = 45) }
        val morning = sleep(evening)
        val sheet = nightSheet(assertNotNull(morning.lastNight), evening.human, running(morning))
        assertNotNull(sheet.stormAdvice)
        shot("night-summary-warning") {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { NightSummaryPanel(sheet, {}) }
        }
    }

    /** Our own art (in git) as the atlas: the FX sprites draw for real, everything else stays a placeholder. */
    private fun ourArtAtlas(): Atlas {
        val dir = File(docs, "design/atlas")
        val json = File(dir, "our-art-v20.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v20.png").readBytes()).toComposeImageBitmap()
        val fx = Atlas.parse(json).filterKeys { it.startsWith("FX/") }
        return Atlas(image = image, sprites = fx)
    }

    private companion object {
        /** Half a second in: the rain and the wind have moved off their first row. */
        const val TIME_NS = 500_000_000L
    }
}
