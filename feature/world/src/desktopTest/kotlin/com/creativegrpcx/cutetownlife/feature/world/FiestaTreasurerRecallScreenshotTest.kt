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
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Recall
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Seat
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
 * Renders the fiesta budget, the Treasurer and recall (CTL-948, D-1402) to docs/screenshots/CTL-948, Light and Dusk,
 * portrait (412 x 915) and landscape (915 x 412): the desk with both rows, the fiesta budget's page, the Treasurer list,
 * the recall card in Messages and the Offices sheet's recall button. No pack art: placeholders only.
 */
class FiestaTreasurerRecallScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-948").apply { mkdirs() }

    private fun atlas(): Atlas {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val json = File(dir, "our-art-v32.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v32.png").readBytes()).toComposeImageBitmap()
        return Atlas(image = image, sprites = Atlas.parse(json))
    }

    private fun GameState.human(): Player = players.first { it.human }

    /** Day 40 (Rainy 12), 10:00, a worker with reputation 12; the Fund holds ₱32,400; [chief] the human or a neighbour. */
    private fun state(humanChief: Boolean = true): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.WORKER).copy(date = GameDate(40), villageFund = 32_400)
        val me = start.human()
        val chief = if (humanChief) me else start.players.first { !it.human }
        return start.copy(
            offices = start.offices.copy(chief = Holder.Player(chief.id)),
            players = start.players.map {
                if (it.human) {
                    it.copy(
                        clock = Clock.at(10, 0),
                        cash = 4_250,
                        reputation = 12,
                        office = Office(Seat.CHIEF, 112).takeIf { humanChief },
                    )
                } else {
                    it
                }
            },
        )
    }

    private fun map(id: String): TiledMap =
        TiledMap.parse(id, File(designRepoRoot(), "docs/design/maps/$id.tmj").readText())

    private fun world(state: GameState, mapId: String, configure: (WorldUiState) -> WorldUiState): WorldUiState {
        val human = state.human()
        val map = map(mapId)
        return configure(
            WorldUiState(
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
            ),
        )
    }

    private fun desk(state: GameState, view: ChiefDeskView): WorldUiState = world(state, "village-hall") {
        it.copy(chiefDeskView = view, chiefDesk = state.chiefDesk(state.human(), view))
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
    fun rendersTheDeskWithBothRows() {
        val state = state().copy(fiestaBudget = 1_000)
        val ui = desk(state, ChiefDeskView())
        val rows = assertNotNull(ui.chiefDesk).rows
        assertEquals("₱1,000 a festival", rows[6].value)
        assertEquals("Carmen", rows[7].value)
        shot("desk", ui)
    }

    @Test
    fun rendersTheFiestaBudget() {
        val ui = desk(state(), ChiefDeskView(DeskPage.Fiesta, budget = 1_500))
        val page = assertNotNull(ui.chiefDesk?.fiesta)
        assertEquals("₱0 → ₱1,500 a festival", page.amounts)
        assertEquals("+3% buyers that day", page.buyers)
        assertTrue(page.send.enabled)
        shot("fiesta-budget", ui)
    }

    @Test
    fun rendersTheTreasurerList() {
        val state = state()
        val ui = desk(state, ChiefDeskView(DeskPage.Treasurer, treasurer = Holder.Player(state.human().id)))
        val page = assertNotNull(ui.chiefDesk?.treasurer)
        assertEquals("Now: Carmen", page.now)
        assertTrue(page.rows.first().selected)
        shot("treasurer", ui)
    }

    @Test
    fun rendersTheRecallCard() {
        val base = state(humanChief = false)
        val state = base.copy(
            recall = Recall(chief = base.offices.chief.id, opened = 40, closesOn = 47),
            players = base.players.map {
                if (it.human) {
                    it.copy(
                        inbox = listOf(
                            Notice(
                                41,
                                NoticeFrom.VILLAGE_HALL,
                                NoticeKind.RECALL_OPEN,
                                listOf(base.offices.chief.id, "47"),
                            ),
                        ),
                    )
                } else {
                    it
                }
            },
        )
        val player = state.human()
        val messages =
            phoneMessages(player, NoticeFrom.VILLAGE_HALL, state.councilVoteCard(player), state.recallCard(player))
        val card = assertNotNull(messages.threads.first { it.from == NoticeFrom.VILLAGE_HALL }.recall)
        assertTrue(card.canVote)
        shot("recall-card", world(state, "village-v1") { it.copy(phone = PhoneSheet.MessagesApp(messages)) })
    }

    @Test
    fun rendersTheRecallButton() {
        val base = state(humanChief = false)
        val state = base.copy(recallAskers = listOf("someone", "else"))
        val sheet = state.officesSheet(state.human(), OfficesView())
        val recall = assertNotNull(sheet.recall)
        assertEquals(listOf("2 of 3 have asked"), recall.lines)
        assertTrue(recall.ask!!.enabled)
        shot("recall-ask", world(state, "village-hall") { it.copy(officesView = OfficesView(), offices = sheet) })
    }
}
