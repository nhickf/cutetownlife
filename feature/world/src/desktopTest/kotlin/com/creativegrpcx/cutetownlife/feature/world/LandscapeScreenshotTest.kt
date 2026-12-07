package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.reduce
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the world screen on a phone in landscape (CTL-872) at 915 x 412 dp, and the same screens in portrait
 * (412 x 915) beside them, to docs/screenshots/CTL-872: the HUD alone, the Hardware Store, the jobs board, the phone
 * and the night summary, each over the village. No pack art: the map's tiles are placeholder boxes.
 */
class LandscapeScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-872").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private val game: GameState = GameState.newSolo(seed = 1, role = Role.WORKER).let { state ->
        val human = state.players.first { it.human }.copy(clock = Clock.at(12, 40), stamina = 100)
        state.copy(players = state.players.map { if (it.id == human.id) human else it })
    }
    private val player get() = game.players.first { it.human }

    private fun world(): WorldUiState {
        val map = TiledMap.parse(
            "village-v1",
            File(repoRoot(), "docs/design/maps/village-v1.tmj").readText(),
        ).withFestival(null)
        val spawn = map.spawns.getValue("player-start")
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = "12:40",
                afterMidnight = false,
                date = "Dry 1 · Mon",
                weather = WeatherIcon.Clear,
                cash = "₱2,480",
                stamina = 76,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, spawn, serial = 1),
            inReach = InReach(Verb.Enter),
        )
    }

    private fun shot(name: String, state: WorldUiState) {
        for ((suffix, size) in listOf("landscape" to (915 to 412), "portrait" to (412 to 915))) {
            // Density 1: 2 screen px per art px, as the theme's default scale (x2), so px read as dp.
            val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                // Sheets as on a phone: the bottom sheet in portrait, the side panel in landscape.
                CompositionLocalProvider(LocalDesktopSheets provides false) {
                    CuteTownTheme { WorldScreen(state, onAction = {}) }
                }
            }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "$name-$suffix.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }

    @Test
    fun rendersTheHud() = shot("hud", world())

    @Test
    fun rendersTheHardwareStore() = shot("shop", world().copy(store = game.storeSheet(player, StoreTab.Tools)))

    @Test
    fun rendersTheJobsBoard() = shot("jobs", world().copy(jobs = game.jobsBoard(player)))

    @Test
    fun rendersThePhone() = shot("phone", world().copy(phone = PhoneSheet.Home(game.phoneHome(player, unread = true))))

    @Test
    fun rendersTheNightSummary() {
        // One player alone: the night runs as soon as it sleeps.
        val evening = GameState.newFarmer(seed = 1)
        val farmer = evening.players.single()
        val morning = reduce(evening, PlayerAction(farmer.id, Action.Sleep)).state
        val running = RunningGame(1, morning, farmer.id, "Bagong Nayon")
        val sheet = nightSheet(assertNotNull(morning.lastNight), farmer, running)
        shot("night-summary", world().copy(night = sheet))
    }
}
