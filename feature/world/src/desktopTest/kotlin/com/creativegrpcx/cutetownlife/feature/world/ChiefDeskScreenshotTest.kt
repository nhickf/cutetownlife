package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.Composable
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
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Proposal
import com.creativegrpcx.cutetownlife.core.sim.Rate
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the Chief's desk (CTL-939, D-1402) to docs/screenshots/CTL-939, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the desk with a pending rate, a rate's page, the next project's page and the open state.
 * No pack art: placeholders only.
 */
class ChiefDeskScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-939").apply { mkdirs() }

    private fun atlas(): Atlas {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val json = File(dir, "our-art-v32.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v32.png").readBytes()).toComposeImageBitmap()
        return Atlas(image = image, sprites = Atlas.parse(json))
    }

    private fun GameState.human(): Player = players.first { it.human }

    /** Day 40 (Rainy 12), 10:00, a worker elected Chief; the Fund holds ₱32,400. */
    private fun state(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.WORKER).copy(date = GameDate(40), villageFund = 32_400)
        val id = start.players.first { it.human }.id
        return start.copy(
            offices = start.offices.copy(chief = Holder.Player(id)),
            players = start.players.map {
                if (it.human) {
                    it.copy(clock = Clock.at(10, 0), cash = 4_250, reputation = 12, office = Office(Seat.CHIEF, 112))
                } else {
                    it
                }
            },
        )
    }

    private fun hall(): TiledMap =
        TiledMap.parse("village-hall", File(designRepoRoot(), "docs/design/maps/village-hall.tmj").readText())

    private fun world(state: GameState, view: ChiefDeskView): WorldUiState {
        val human = state.human()
        val map = hall()
        val desk = map.interactables.first { it.kind == CHIEF_DESK }
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = human.clock.toString(),
                afterMidnight = false,
                date = state.date.dayLabel,
                weather = WeatherIcon.Clear,
                cash = "₱4,250",
                stamina = human.stamina,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, PixelPoint(112, 80), serial = 1),
            inReach = InReach(Verb.Pass, interactable = desk),
            chiefDeskView = view,
            chiefDesk = state.chiefDesk(human, view),
        )
    }

    private fun render(name: String, content: @Composable (Atlas) -> Unit) {
        val atlas = atlas()
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CompositionLocalProvider(LocalDesktopSheets provides false) {
                        CuteTownTheme(mode = mode) { content(atlas) }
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

    private fun shot(name: String, ui: WorldUiState) =
        render(name) { atlas -> WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }

    @Test
    fun rendersTheDesk() {
        val state = state().copy(pendingRates = mapOf(Rate.STALL_RENT to 110))
        val ui = world(state, ChiefDeskView())
        val desk = assertNotNull(ui.chiefDesk)
        assertEquals("100% → 110% from Typhoon 1", desk.rows[1].value)
        shot("desk", ui)
    }

    @Test
    fun rendersARate() {
        val ui = world(state(), ChiefDeskView(DeskPage.Rate, Rate.STALL_RENT, percent = 120))
        val rate = assertNotNull(ui.chiefDesk?.rate)
        assertEquals("At most ±20%", rate.limit)
        assertTrue(rate.send.enabled)
        shot("rate", ui)
    }

    @Test
    fun rendersTheNextProject() {
        val ui = world(state(), ChiefDeskView(DeskPage.Project, project = TownProject.WAITING_SHED))
        val page = assertNotNull(ui.chiefDesk?.project)
        assertTrue(page.send.enabled)
        shot("next-project", ui)
    }

    @Test
    fun rendersTheOpenState() {
        val state = state().let {
            it.copy(proposal = Proposal(1, Change.Rate(Rate.STALL_RENT, 110), by = it.human().id, day = 40))
        }
        val ui = world(state, ChiefDeskView(DeskPage.Rate, Rate.SALES_TAX, percent = 90))
        assertEquals("Sent: Stall rent 110%. Votes close tonight.", ui.chiefDesk?.open)
        assertEquals("One vote at a time", ui.chiefDesk?.rate?.send?.why)
        shot("open", ui)
    }
}
