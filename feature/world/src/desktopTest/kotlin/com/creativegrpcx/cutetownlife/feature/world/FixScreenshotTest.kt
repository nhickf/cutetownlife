package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders fix requests (CTL-892) to docs/screenshots/CTL-892, Light and Dusk, portrait (412 x 915) and landscape
 * (915 x 412): the jobs board's Requests tab with a storm fix card, and the plaza fence with its broken-fence decal and
 * the context button reading Fix. Our art only (our-art v26); the map's tiles and the people are placeholders.
 */
class FixScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-892").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v26.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v26.json").readText()))
    }

    private val world: Pair<GameState, Player> = run {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER)
        val me = start.players.first { it.human }
        val day = start.date.day
        val requests = listOf(
            Request(
                1,
                kind = RequestKind.FIX,
                requester = "pilar",
                itemId = "",
                count = 0,
                pay = 450,
                postedOn = day,
                dueDay = day + 2,
                takenBy = me.id,
                place = "plaza-fence",
                storm = true,
            ),
            Request(
                2,
                kind = RequestKind.FIX,
                requester = "rudy",
                itemId = "",
                count = 0,
                pay = 380,
                postedOn = day,
                dueDay = day + 3,
                place = "market-roof",
                storm = true,
            ),
            Request(3, requester = "mel", itemId = "cabbage", count = 8, pay = 410, postedOn = day, dueDay = day + 2),
        )
        val human = me.copy(clock = Clock.at(9, 0), stamina = 90)
        val state = start.copy(
            players = start.players.map { if (it.id == human.id) human else it },
            requests = requests,
            nextRequestId = 4,
        )
        state to human
    }

    private fun render(mode: ThemeMode, portrait: Boolean, name: String, content: @Composable (Boolean) -> Unit) {
        val (w, h) = if (portrait) 412 to 915 else 915 to 412
        val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
            CompositionLocalProvider(LocalDesktopSheets provides false) {
                CuteTownTheme(mode = mode) { content(portrait) }
            }
        }.use {
            it.render(0L)
            it.render(600_000_000L)
            it.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        val modeName = if (mode == ThemeMode.Light) "light" else "dusk"
        val file = File(out, "$name-$modeName-${if (portrait) "portrait" else "landscape"}.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, content: @Composable (Boolean) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) render(mode, portrait, name, content)
        }
    }

    @Test
    fun theBoardWithAStormFixCard() {
        val (state, player) = world
        val board = state.jobsBoard(player).copy(tab = JobsTab.Requests, requests = state.requestsView(player))
        val view = assertNotNull(board.requests)
        assertTrue(view.open.any { it.fix && it.storm })
        eachMode("board-storm-fix") { portrait ->
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                JobsSheet(board, atlas, if (portrait) SheetLayout.Bottom else SheetLayout.Side) {}
            }
        }
    }

    @Test
    fun thePlazaFenceWithTheFixButton() {
        val (state, player) = world
        val map = TiledMap.parse("village-v1", File(designRepoRoot(), "docs/design/maps/village-v1.tmj").readText())
        val reach = state.fixVerb(player, "plaza-fence")
        assertEquals(Verb.Fix, reach.verb)
        assertEquals(null, reach.blocked)
        val ui = WorldUiState(
            loading = false,
            hud = HudUi(
                time = player.clock.toString(),
                afterMidnight = false,
                date = "Dry 1 · Mon",
                weather = WeatherIcon.Clear,
                cash = "₱${player.cash}",
                stamina = player.stamina,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, PixelPoint(328, 328), serial = 1),
            inReach = reach,
            fixSpots = setOf("plaza-fence", "market-roof"),
        )
        eachMode("plaza-fence-fix") {
            WorldScreen(ui, onAction = {}, loadAtlas = { atlas })
        }
    }
}
