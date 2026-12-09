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
import com.creativegrpcx.cutetownlife.core.sim.FundBook
import com.creativegrpcx.cutetownlife.core.sim.FundEntry
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.FundSeason
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the Fund board (CTL-935) to docs/screenshots/CTL-935, Light and Dusk, portrait (412 x 915) and landscape
 * (915 x 412): the chief desk with its Fund board button, the board's This season and Last season tabs and a line's
 * entries at the Hall, and on the phone the Bank app's Village Fund row and the board it opens. The Village Hall from
 * the real map.
 */
class FundBoardScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-935").apply { mkdirs() }

    private fun atlas(): Atlas {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val json = File(dir, "our-art-v32.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v32.png").readBytes()).toComposeImageBitmap()
        return Atlas(image = image, sprites = Atlas.parse(json))
    }

    private fun GameState.human(): Player = players.first { it.human }

    /** Rainy 14, 10:00, a worker; last season's book and this one's, the road repair funded by the Chief and a gift. */
    private fun state(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.WORKER).copy(date = GameDate(42))
        val me = start.human().id
        val neighbour = start.players.first { !it.human }.id
        val last = FundSeason(
            firstDay = 1,
            opening = 3_000,
            lines = mapOf(
                FundLine.RENT to 4_480,
                FundLine.PERMITS to 2_000,
                FundLine.SALES_TAX to 1_310,
                FundLine.LAND_TAX to 940,
                FundLine.BOARD_FEES to 120,
                FundLine.STONE_AND_GRAVEL to 650,
                FundLine.CONTEST_PRIZES to 1_400,
            ),
        )
        val now = FundSeason(
            firstDay = 29,
            opening = last.closing,
            lines = mapOf(
                FundLine.RENT to 2_240,
                FundLine.PERMITS to 1_000,
                FundLine.SALES_TAX to 720,
                FundLine.BOARD_FEES to 60,
                FundLine.DONATIONS to 1_200,
                FundLine.STONE_AND_GRAVEL to 300,
                FundLine.PROJECTS to 7_600,
            ),
        )
        val entries = listOf(
            FundEntry(9, FundLine.STONE_AND_GRAVEL, 650, neighbour),
            FundEntry(14, FundLine.CONTEST_PRIZES, 800, me),
            FundEntry(14, FundLine.CONTEST_PRIZES, 400, neighbour),
            FundEntry(14, FundLine.CONTEST_PRIZES, 200, neighbour),
            FundEntry(30, FundLine.PROJECTS, 6_400, FundBook.VILLAGE, TownProject.QUARRY_ROAD),
            FundEntry(33, FundLine.STONE_AND_GRAVEL, 300, me),
            FundEntry(36, FundLine.DONATIONS, 1_200, me, TownProject.QUARRY_ROAD),
            FundEntry(36, FundLine.PROJECTS, 1_200, me, TownProject.QUARRY_ROAD),
        )
        return start.copy(
            fundBook = FundBook(now, last, entries),
            villageFund = now.closing,
            players = start.players.map { if (it.human) it.copy(clock = Clock.at(10, 0), cash = 4_250) else it },
        )
    }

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
                date = "Rainy 14 · Sun",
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
    fun rendersTheChiefDeskWithItsFundBoardButton() {
        shot("chief-desk", world(state()) { it.copy(projectsButton = true, fundBoardButton = true) })
    }

    @Test
    fun rendersThisSeasonAtTheHall() {
        val state = state()
        val board = state.fundBoard(state.human(), FundBoardView())
        assertEquals("Rainy · Year 1", board.season)
        assertEquals("Balance now ₱7,120", board.closing)
        shot("hall-this-season", world(state) { it.copy(fundBoard = board, fundBoardView = FundBoardView()) })
    }

    @Test
    fun rendersLastSeasonAtTheHall() {
        val state = state()
        val view = FundBoardView(FundBoardTab.LastSeason)
        val board = state.fundBoard(state.human(), view)
        assertEquals("Closed with ₱9,800", board.closing)
        shot("hall-last-season", world(state) { it.copy(fundBoard = board, fundBoardView = view) })
    }

    @Test
    fun rendersALinesEntries() {
        val state = state()
        val view = FundBoardView(line = FundLine.PROJECTS)
        val board = state.fundBoard(state.human(), view)
        val open = assertNotNull(board.open)
        assertEquals("Rainy 2 · road repair · ₱6,400 · by the Chief", open.entries.last())
        shot("hall-entries", world(state) { it.copy(fundBoard = board, fundBoardView = view) })
    }

    @Test
    fun rendersTheBankAppsVillageFundRow() {
        val state = state()
        val bank = state.phoneBank(state.human(), missed = null, fundSeen = true)
        val row = assertNotNull(bank.fund)
        assertEquals("Village Fund ₱7,120", row.balance)
        shot("phone-bank", world(state) { it.copy(inReach = null, phone = PhoneSheet.BankApp(bank)) })
    }

    @Test
    fun rendersTheBoardOnThePhone() {
        val state = state()
        val board = state.fundBoard(state.human(), FundBoardView())
        shot("phone-board", world(state) { it.copy(inReach = null, phone = PhoneSheet.FundBoardApp(board)) })
    }
}
