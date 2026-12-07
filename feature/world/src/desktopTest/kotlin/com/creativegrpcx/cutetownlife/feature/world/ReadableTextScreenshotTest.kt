package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.reduce
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * CTL-874 (playtest round 1: tiny all-caps text on the Flip): the screens the recordings showed, with panel text in the
 * type scale's `text` and `paragraph` tokens, on a phone in portrait (412 x 915 dp) and landscape (915 x 412 dp), to
 * docs/screenshots/CTL-874: the Junkshop, the jobs board, a talk box and the shift-done card. The engine's own state,
 * no pack art (the map's tiles are placeholder boxes).
 */
class ReadableTextScreenshotTest {
    private val root: File = run {
        System.getProperty("repoRoot")?.let { return@run File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        dir ?: File("").absoluteFile
    }
    private val out = File(root, "docs/screenshots/CTL-874").apply { mkdirs() }

    private val game: GameState = GameState.newSolo(seed = 1, role = Role.WORKER).let { state ->
        val human = state.players.first { it.human }.let { p ->
            p.copy(
                clock = Clock.at(12, 40),
                stamina = 100,
                inventory = p.inventory
                    .add("copper_ore", 9, state.date)
                    .add("silver_ore", 2, state.date)
                    .add("quartz", 1, state.date),
            )
        }
        state.copy(players = state.players.map { if (it.id == human.id) human else it })
    }
    private val player get() = game.players.first { it.human }

    private fun world(): WorldUiState {
        val map = TiledMap.parse(
            "village-v1",
            File(root, "docs/design/maps/village-v1.tmj").readText(),
        ).withFestival(null)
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
            arrival = Arrival(map.id, map.spawns.getValue("player-start"), serial = 1),
        )
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        for ((suffix, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
            // Density 1: 2 screen px per art px, the phone's scale, so px read as dp.
            val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                // Sheets as on a phone: the bottom sheet in portrait, the side panel in landscape.
                CompositionLocalProvider(LocalDesktopSheets provides false) { CuteTownTheme { content() } }
            }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "$name-$suffix.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }

    @Test
    fun rendersTheJunkshop() = shot("junkshop") {
        WorldScreen(world().copy(junkshop = game.junkshopSheet(player)), onAction = {})
    }

    @Test
    fun rendersTheJobsBoard() = shot("jobs-board") {
        WorldScreen(world().copy(jobs = game.jobsBoard(player)), onAction = {})
    }

    @Test
    fun rendersATalkBox() {
        val talk = assertNotNull(game.talkUi(player, "pilar", counter = null, reaction = null))
        shot("talk-box") { WorldScreen(world().copy(talk = talk), onAction = {}) }
    }

    @Test
    fun rendersTheShiftDoneCard() {
        val start = game.tunables.shiftStarts.getValue(Job.CONSTRUCTION).first { it >= player.clock }
        val waited = reduce(game, Action.Wait(start.minutes - player.clock.minutes))
        assertNull(waited.rejection)
        val worked = reduce(waited.state, Action.WorkShift(Job.CONSTRUCTION))
        assertNull(worked.rejection)
        val before = waited.state.players.first { it.human }
        val after = worked.state.players.first { it.human }
        val card = shiftCard(1, Job.CONSTRUCTION, before, after, worked.state)
        shot("shift-done") {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                WorldScreen(world(), onAction = {})
                ShiftDoneCard(card, onOk = {})
            }
        }
    }
}
