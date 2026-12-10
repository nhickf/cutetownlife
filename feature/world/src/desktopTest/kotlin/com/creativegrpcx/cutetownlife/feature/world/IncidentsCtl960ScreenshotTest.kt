package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Sickness
import com.creativegrpcx.cutetownlife.core.sim.Theft
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders incidents on screen (CTL-960, D-1404) to docs/screenshots/CTL-960 from the engine's real state: the morning
 * card with a theft, the sick card, the HUD's Sick chip, the Hardware Store's Door lock row, a FIND request card on the
 * jobs board and the context button's Search; each in Light and Dusk, phone portrait and landscape. No pack art:
 * the icons come from our own art sheet (v32, in git); portraits and people are placeholders.
 */
class IncidentsCtl960ScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-960").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v32.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v32.json").readText())
            .filterKeys { it.startsWith("Emote/") || it.startsWith("Mark/") || it.startsWith("Icon/") }
        Atlas(image = image, sprites = sprites)
    }

    /** A farmer at 09:00 with ₱3,000, a cold until day 5, and Mika's lost camera taken, on the Plaza. */
    private val world: Pair<GameState, Player> = run {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER)
        val me = start.players.first { it.human }
        val day = start.date.day
        val human = me.copy(clock = Clock.at(9, 0), cash = 3_000, sick = Sickness(since = day, until = day + 2))
        val find = Request(
            id = 1,
            kind = RequestKind.FIND,
            requester = "mika",
            itemId = "camera",
            count = 0,
            pay = 300,
            postedOn = day,
            dueDay = day + 2,
            place = "Plaza",
        )
        val state = start.copy(
            players = start.players.map { if (it.id == human.id) human else it },
            requests = listOf(find),
            nextRequestId = 2,
        )
        state to human
    }

    private fun shot(
        name: String,
        mode: ThemeMode,
        portrait: Boolean,
        tall: Boolean,
        content: @Composable (SheetLayout) -> Unit,
    ) {
        val (width, height) = if (portrait) 412 to (if (tall) 1400 else 915) else 915 to (if (tall) 1100 else 412)
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) {
                Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                    content(if (portrait) SheetLayout.Bottom else SheetLayout.Side)
                }
            }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(
            out,
            "$name-${if (mode == ThemeMode.Light) "light" else "dusk"}-${if (portrait) "portrait" else "landscape"}.png",
        )
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, tall: Boolean = false, content: @Composable (SheetLayout) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) shot(name, mode, portrait, tall, content)
        }
    }

    @Test
    fun morningCardWithATheft() {
        val (state, _) = world
        val card = MorningCard("Dry 13 · Sat", WeatherIcon.Clear, "Clear all day", listOf("Payday is tomorrow."))
            .withIncidents(Theft("tomato", 4, fromChest = true), sick = null, state.tunables.drama)
        assertTrue(card.today.size > 1)
        eachMode("morning-theft") { MorningCardPanel(card, {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun sickCard() {
        val (state, player) = world
        val card = assertNotNull(state.sickCard(player))
        eachMode("sick-card") { SickCardPanel(card, {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun hudWithTheSickChip() {
        val (_, player) = world
        val hud = HudUi(
            time = "9:00",
            afterMidnight = false,
            date = "Dry 13 · Sat",
            weather = WeatherIcon.Clear,
            cash = "₱3,000",
            stamina = 60,
            maxStamina = 100,
            sickUntil = sickUntilLabel(assertNotNull(player.sick)),
        )
        eachMode("hud-sick-chip") {
            Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.TopEnd) {
                HudStatus(hud, onStamina = {}, atlas = atlas)
            }
        }
    }

    @Test
    fun doorLockRow() {
        val (state, player) = world
        val sheet = state.storeSheet(player, StoreTab.Tools)
        assertEquals(1, sheet.rows.count { it.name == "Door lock" })
        eachMode("door-lock-row", tall = true) { StoreSheetView(sheet, atlas) {} }
    }

    @Test
    fun findCard() {
        val (state, player) = world
        val board = state.jobsBoard(player).copy(tab = JobsTab.Requests, requests = state.requestsView(player))
        val card = board.requests?.open?.single()
        assertTrue(assertNotNull(card).find)
        eachMode("find-card") { layout -> JobsSheet(board, atlas, layout) {} }
    }

    @Test
    fun searchButton() {
        val (state, player) = world
        val taken = state.copy(requests = state.requests.map { it.copy(takenBy = player.id) })
        val ready = taken.findVerb(player, "Plaza")
        assertEquals(Verb.Search, ready.verb)
        val tired = taken.findVerb(player.copy(stamina = 0), "Plaza")
        eachMode("search-button") {
            Row(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ContextButton(ready, "", atlas, keyHint = false, onClick = {})
                ContextButton(tired, "", atlas, keyHint = false, onClick = {})
            }
        }
    }
}
