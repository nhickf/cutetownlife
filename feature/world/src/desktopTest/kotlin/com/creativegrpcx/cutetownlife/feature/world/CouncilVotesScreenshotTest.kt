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
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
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
 * Renders council votes on screen (CTL-940) to docs/screenshots/CTL-940, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the vote card in Messages' Village Hall thread before and after voting (a project and a rate),
 * and the Offices sheet's open proposal. No pack art: placeholders only.
 */
class CouncilVotesScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-940").apply { mkdirs() }

    private fun atlas(): Atlas {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val json = File(dir, "our-art-v32.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v32.png").readBytes()).toComposeImageBitmap()
        return Atlas(image = image, sprites = Atlas.parse(json))
    }

    private fun GameState.human(): Player = players.first { it.human }

    /** Rainy 12, 10:00: the human sits on the council with Iris and Dante under Chief Rosa; two Hall notices. */
    private fun state(proposal: Proposal?): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.WORKER).copy(date = GameDate(40), villageFund = 46_000)
        val me = start.human().id
        return start.copy(
            players = start.players.map {
                if (it.human) {
                    it.copy(
                        clock = Clock.at(10, 0),
                        cash = 4_250,
                        office = Office(Seat.COUNCILOR, 112),
                        inbox = listOf(
                            Notice(38, NoticeFrom.VILLAGE_HALL, NoticeKind.LAND_TAX_DUE, listOf("1250")),
                            Notice(
                                40,
                                NoticeFrom.VILLAGE_HALL,
                                NoticeKind.STORM_WARNING,
                                listOf("TYPHOON", "42", "40"),
                            ),
                        ),
                        noticesReadUpTo = mapOf(NoticeFrom.VILLAGE_HALL to 40),
                    )
                } else {
                    it
                }
            },
            offices = start.offices.copy(
                chief = Holder.Villager("rosa"),
                council = listOf(Holder.Player(me), Holder.Villager("iris"), Holder.Villager("dante")),
            ),
            proposal = proposal,
        )
    }

    private val market = Proposal(1, Change.NextProject(TownProject.COVERED_MARKET), by = "rosa", day = 40)
    private val stallRent = Proposal(2, Change.Rate(Rate.STALL_RENT, 110), by = "rosa", day = 40)

    private fun map(id: String): TiledMap =
        TiledMap.parse(id, File(designRepoRoot(), "docs/design/maps/$id.tmj").readText())

    private fun world(state: GameState, mapId: String, configure: (WorldUiState) -> WorldUiState): WorldUiState {
        val human = state.human()
        val map = map(mapId)
        val base = WorldUiState(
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
        )
        return configure(base)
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

    private fun messagesShot(name: String, state: GameState) {
        val player = state.human()
        val messages = phoneMessages(player, NoticeFrom.VILLAGE_HALL, state.councilVoteCard(player))
        assertNotNull(messages.threads.first { it.from == NoticeFrom.VILLAGE_HALL }.vote)
        shot(name, world(state, "village-v1") { it.copy(phone = PhoneSheet.MessagesApp(messages)) })
    }

    @Test
    fun rendersTheProjectVoteBeforeVoting() = messagesShot("vote-card-project", state(market))

    @Test
    fun rendersTheProjectVoteAfterVoting() {
        val state = state(market)
        val voted = state.copy(proposal = market.copy(votes = mapOf(state.human().id to true)))
        assertEquals("You voted yes.", voted.councilVoteCard(voted.human())?.voted)
        messagesShot("vote-card-voted", voted)
    }

    @Test
    fun rendersTheRateVote() = messagesShot("vote-card-rate", state(stallRent))

    @Test
    fun rendersTheOfficesSheetsProposal() {
        val state = state(market).let { it.copy(proposal = market.copy(votes = mapOf(it.human().id to false))) }
        val sheet = state.officesSheet(state.human(), OfficesView())
        assertEquals(3, sheet.proposal.size)
        shot("offices-proposal", world(state, "village-hall") { it.copy(officesView = OfficesView(), offices = sheet) })
    }
}
