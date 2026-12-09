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
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Candidacy
import com.creativegrpcx.cutetownlife.core.sim.CandidateVotes
import com.creativegrpcx.cutetownlife.core.sim.ElectionResult
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.RaceResult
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
 * Renders offices and elections on screen (CTL-937) to docs/screenshots/CTL-937, Light and Dusk, portrait (412 x 915)
 * and landscape (915 x 412): the Offices sheet, the filing page (and refused), the ballot, the results card (win with
 * and without Details, loss), the oath and the phone Calendar's Election marks. No pack art: placeholders only.
 */
class OfficesScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-937").apply { mkdirs() }

    private fun atlas(): Atlas {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val json = File(dir, "our-art-v32.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v32.png").readBytes()).toComposeImageBitmap()
        return Atlas(image = image, sprites = Atlas.parse(json))
    }

    private fun GameState.human(): Player = players.first { it.human }

    private fun rosa() = Holder.Villager("rosa")
    private fun ben() = Holder.Villager("ben")
    private fun iris() = Holder.Villager("iris")
    private fun dante() = Holder.Villager("dante")

    /** Day [day], 10:00, a worker who joined [joined] days ago (day 1 = the whole run) with some reputation. */
    private fun state(day: Int, joinedDay: Int = 1): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.WORKER).copy(date = GameDate(day))
        return start.copy(
            players = start.players.map {
                if (it.human) {
                    it.copy(
                        clock = Clock.at(10, 0),
                        cash = 4_250,
                        reputation = 12,
                        joinedDay = joinedDay,
                    )
                } else {
                    it
                }
            },
        )
    }

    private fun GameState.filed(seat: Seat = Seat.COUNCILOR, promise: TownProject? = TownProject.WAITING_SHED) = copy(
        offices = offices.copy(candidates = listOf(Candidacy(human().id, seat, promise, filedOn = date.day))),
    )

    private fun hall(): TiledMap =
        TiledMap.parse("village-hall", File(designRepoRoot(), "docs/design/maps/village-hall.tmj").readText())

    private fun world(state: GameState, configure: (WorldUiState) -> WorldUiState): WorldUiState {
        val human = state.human()
        val map = hall()
        val desk = map.interactables.first { it.kind == CHIEF_DESK }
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
            inReach = InReach(Verb.Pass, interactable = desk),
        )
        return configure(base)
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
    fun rendersTheOfficesSheet() {
        val state = state(day = 34)
        val sheet = state.officesSheet(state.human(), OfficesView())
        assertEquals("Days in the village: 34 ✓", sheet.record.first().text)
        shot("offices-sheet", world(state) { it.copy(officesView = OfficesView(), offices = sheet) })
    }

    @Test
    fun rendersTheFilingPage() {
        val state = state(day = 34)
        val view = OfficesView(OfficesPage.Filing, Seat.COUNCILOR, TownProject.WAITING_SHED)
        val sheet = state.officesSheet(state.human(), view)
        val filing = assertNotNull(sheet.filing)
        assertTrue(filing.file.enabled)
        shot("filing", world(state) { it.copy(officesView = view, offices = sheet) })
    }

    @Test
    fun rendersTheFilingPageRefusedForANewPlayer() {
        val state = state(day = 10, joinedDay = 1)
        val view = OfficesView(OfficesPage.Filing, Seat.COUNCILOR, null)
        val sheet = state.officesSheet(state.human(), view)
        val file = assertNotNull(sheet.filing).file
        assertTrue(!file.enabled)
        assertNotNull(file.why)
        shot("filing-disabled", world(state) { it.copy(officesView = view, offices = sheet) })
    }

    @Test
    fun rendersTheBallotOnVotingDay() {
        val state = state(day = 112).filed()
        val me = Holder.Player(state.human().id)
        val view = OfficesView(OfficesPage.Ballot, chief = rosa(), council = listOf(me, ben()))
        val sheet = state.officesSheet(state.human(), view)
        val ballot = assertNotNull(sheet.ballot)
        assertEquals(2, ballot.council.count { it.selected })
        shot("ballot", world(state) { it.copy(officesView = view, offices = sheet) })
    }

    private fun result(winners: List<Holder>, tally: List<CandidateVotes>) = ElectionResult(
        year = 1,
        chief = RaceResult(
            Seat.CHIEF,
            voters = 21,
            tally = listOf(CandidateVotes(rosa(), 15, 71), CandidateVotes(Holder.Villager("pilar"), 6, 29)),
            winners = listOf(rosa()),
        ),
        council = RaceResult(Seat.COUNCILOR, voters = 21, tally = tally, winners = winners),
    )

    private fun resultsShot(name: String, card: (GameState, Player) -> ElectionResultsCard, detailsOpen: Boolean) {
        val state = state(day = 113).filed()
        val ui = world(state) { it.copy(inReach = null) }
        val shown = card(state, state.human())
        render(name) { atlas ->
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500)) {
                WorldScreen(ui, onAction = {}, loadAtlas = { atlas })
                ElectionResultsPanel(shown, {}, Modifier.align(Alignment.Center), detailsOpen = detailsOpen)
            }
        }
    }

    private fun winCard(state: GameState, me: Player): ElectionResultsCard {
        val mine = Holder.Player(me.id)
        val result = result(
            winners = listOf(mine, ben(), iris()),
            tally = listOf(
                CandidateVotes(mine, 17, 81),
                CandidateVotes(ben(), 14, 67),
                CandidateVotes(iris(), 12, 57),
                CandidateVotes(dante(), 9, 43),
            ),
        )
        return electionResultsCard(state, result, me).also {
            assertEquals(Seat.COUNCILOR, it.won)
        }
    }

    private fun lossCard(state: GameState, me: Player): ElectionResultsCard {
        val mine = Holder.Player(me.id)
        val result = result(
            winners = listOf(ben(), iris(), dante()),
            tally = listOf(
                CandidateVotes(ben(), 16, 76),
                CandidateVotes(iris(), 14, 67),
                CandidateVotes(dante(), 11, 52),
                CandidateVotes(mine, 7, 33),
            ),
        )
        return electionResultsCard(state, result, me).also {
            assertTrue(it.lost)
            assertTrue(it.headline.startsWith("Not this year"))
        }
    }

    @Test
    fun rendersAWinWithTakeOffice() = resultsShot("results-win", ::winCard, detailsOpen = false)

    @Test
    fun rendersAWinWithDetails() = resultsShot("results-details", ::winCard, detailsOpen = true)

    @Test
    fun rendersALoss() = resultsShot("results-loss", ::lossCard, detailsOpen = false)

    @Test
    fun rendersTheOath() {
        val state = state(day = 113)
        val player = state.human()
        val scene = assertNotNull(oathSceneUi(player, OathUi(Seat.COUNCILOR, termEnds = 224), serial = 1))
        render("oath") { atlas ->
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                val run = HeartSceneRun(scene.scene)
                repeat(scene.scene.opening.size) { run.advance() }
                HeartSceneView(scene, atlas, emptyList(), {}, run = run)
            }
        }
    }

    @Test
    fun rendersTheCalendarWithElectionMarks() {
        val state = state(day = 91)
        val player = state.human()
        val calendar = state.phoneCalendar(player, page = 0, selected = 98)
        assertEquals(listOf(98, 112), state.electionDays(player))
        assertTrue(calendar.detail!!.entries.any { it.kind == CalendarEntryKind.Election })
        shot("calendar", world(state) { it.copy(inReach = null, phone = PhoneSheet.CalendarApp(calendar)) })
    }
}
