package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.FundBook
import com.creativegrpcx.cutetownlife.core.sim.FundEntry
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.FundSeason
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The Fund board on screen and on the phone (CTL-935, D-1402): totals, tabs, a line's entries, the phone's unlock. */
@OptIn(ExperimentalCoroutinesApi::class)
class FundBoardViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    private val humanId get() = game.game.value!!.player.id
    private val neighbour get() = game.game.value!!.state.players.first { !it.human }

    /** Last season (Dry, opened at ₱9,000) and this one (Rainy, opened at its closing), with entries in both. */
    @BeforeTest
    fun aBook() = runTest {
        game.newGame(1, NewGame(role = Role.WORKER))
        val me = humanId
        val them = neighbour.id
        val last = FundSeason(
            firstDay = 1,
            opening = 9_000,
            lines = mapOf(FundLine.RENT to 2_000, FundLine.SALES_TAX to 600, FundLine.PROJECTS to 1_500),
        )
        val now = FundSeason(
            firstDay = 29,
            opening = last.closing,
            lines = mapOf(
                FundLine.RENT to 1_200,
                FundLine.PERMITS to 1_000,
                FundLine.DONATIONS to 1_000,
                FundLine.STONE_AND_GRAVEL to 200,
                FundLine.PROJECTS to 7_400,
            ),
        )
        val entries = listOf(
            FundEntry(12, FundLine.PROJECTS, 1_500, FundBook.VILLAGE, TownProject.QUARRY_ROAD),
            FundEntry(31, FundLine.STONE_AND_GRAVEL, 200, them),
            FundEntry(32, FundLine.DONATIONS, 1_000, me, TownProject.QUARRY_ROAD),
            FundEntry(32, FundLine.PROJECTS, 1_000, me, TownProject.QUARRY_ROAD),
            FundEntry(40, FundLine.PROJECTS, 6_400, FundBook.VILLAGE, TownProject.QUARRY_ROAD),
        )
        game.update { it.copy(fundBook = FundBook(now, last, entries), villageFund = now.closing) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value

    /** Into the ore row (the test's Village Hall), by the chief desk, the Fund board open. */
    private fun WorldViewModel.openAtTheHall() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
        assertTrue(ui.fundBoardButton, "the desk shows the Fund board button")
        onAction(WorldAction.OpenFundBoard)
    }

    @Test
    fun theBoardShowsThisSeasonsLinesTotalsAndBalances() = runTest {
        val world = world()
        world.openAtTheHall()
        val board = assertNotNull(world.ui.fundBoard)
        assertFalse(world.ui.fundBoardButton, "the buttons go while the board is open")
        assertFalse(world.ui.projectsButton)
        assertEquals(FundBoardTab.ThisSeason, board.tab)
        assertTrue(board.lastSeasonOpen)
        assertEquals("Rainy · Year 1", board.season)
        assertEquals("Opened with ₱10,100", board.opening)
        assertEquals(
            listOf(
                "Rent",
                "Permits",
                "Sales tax",
                "Land tax",
                "Board fees",
                "Festival stall rent",
                "Donations",
                "Fines",
                "Regional fair prizes",
            ),
            board.inLines.map { it.label },
        )
        assertEquals(
            listOf("₱1,200", "₱1,000", "₱0", "₱0", "₱0", "₱0", "₱1,000", "₱0", "₱0"),
            board.inLines.map { it.pesos },
        )
        assertEquals(
            listOf(
                "Stone and gravel",
                "Contest prizes",
                "Town projects",
                "Honoraria",
                "Fiesta budget",
                "Salaries",
                "Building upkeep",
            ),
            board.outLines.map { it.label },
        )
        assertEquals("₱3,200", board.totalIn)
        assertEquals("₱7,600", board.totalOut)
        // 10,100 + 3,200 − 7,600
        assertEquals("Balance now ₱5,700", board.closing)
        assertNull(board.open)
        assertTrue(world.ui.sheetOpen)
    }

    @Test
    fun lastSeasonsTabShowsItsOwnBookAndItsClosing() = runTest {
        val world = world()
        world.openAtTheHall()
        world.onAction(WorldAction.SelectFundTab(FundBoardTab.LastSeason))
        val board = assertNotNull(world.ui.fundBoard)
        assertEquals(FundBoardTab.LastSeason, board.tab)
        assertEquals("Dry · Year 1", board.season)
        assertEquals("Opened with ₱9,000", board.opening)
        assertEquals("₱2,600", board.totalIn)
        assertEquals("₱1,500", board.totalOut)
        assertEquals("Closed with ₱10,100", board.closing)

        world.onAction(WorldAction.SelectFundLine(FundLine.PROJECTS))
        val open = assertNotNull(world.ui.fundBoard?.open)
        assertEquals("Town projects · ₱1,500", open.title)
        assertEquals(listOf("Dry 12 · road repair · ₱1,500 · by the Chief"), open.entries, "only last season's")
    }

    @Test
    fun aTapOnALineListsItsEntriesNewestFirstAndBackGoesToTheLines() = runTest {
        val world = world()
        world.openAtTheHall()
        world.onAction(WorldAction.SelectFundLine(FundLine.PROJECTS))
        val open = assertNotNull(world.ui.fundBoard?.open)
        assertEquals("Town projects · ₱7,400", open.title)
        assertEquals(
            listOf(
                "Rainy 12 · road repair · ₱6,400 · by the Chief",
                "Rainy 4 · road repair · ₱1,000 · by you",
            ),
            open.entries,
        )
        assertNull(open.note)

        world.onAction(WorldAction.SelectFundLine(FundLine.STONE_AND_GRAVEL))
        assertEquals(
            listOf("Rainy 3 · ₱200 · to ${neighbour.name}"),
            world.ui.fundBoard?.open?.entries,
            "money out to a player",
        )

        world.onAction(WorldAction.SelectFundLine(FundLine.RENT))
        val rent = assertNotNull(world.ui.fundBoard?.open)
        assertEquals(emptyList(), rent.entries)
        assertEquals(FUND_TOTAL_ONLY, rent.note, "rent keeps only its total")

        world.onAction(WorldAction.SelectFundLine(FundLine.CONTEST_PRIZES))
        assertEquals(FUND_NO_ENTRIES, world.ui.fundBoard?.open?.note)

        // Back (Esc) goes from a line to the lines, then closes the board.
        world.onAction(WorldAction.Back)
        assertNotNull(world.ui.fundBoard)
        assertNull(world.ui.fundBoard?.open)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.fundBoard)
        assertTrue(world.ui.fundBoardButton, "back at the desk")
    }

    @Test
    fun theLastSeasonTabIsClosedInAWorldsFirstSeason() = runTest {
        game.update { it.copy(fundBook = FundBook.opened(it.villageFund, it.date)) }
        val world = world()
        world.openAtTheHall()
        world.onAction(WorldAction.SelectFundTab(FundBoardTab.LastSeason))
        val board = assertNotNull(world.ui.fundBoard)
        assertFalse(board.lastSeasonOpen)
        assertEquals(FundBoardTab.ThisSeason, board.tab, "no last season yet: this season stays")
        assertEquals("₱0", board.totalIn)
    }

    @Test
    fun theButtonIsOnlyAtTheChiefDesk() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(ORE_ROW_DOOR))
        world.onAction(WorldAction.Moved(BY_THE_FUND))
        assertFalse(world.ui.fundBoardButton)
        world.onAction(WorldAction.OpenFundBoard)
        assertNull(world.ui.fundBoard, "nothing opens away from the desk")
    }

    @Test
    fun thePhonesFundRowUnlocksOnceTheBoardWasSeenAtTheHall() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Bank))
        val before = assertIs<PhoneSheet.BankApp>(world.ui.phone).bank
        assertNull(before.fund, "not before the Hall")
        world.onAction(WorldAction.OpenPhoneFundBoard)
        assertIs<PhoneSheet.BankApp>(world.ui.phone, "the row is locked")
        world.onAction(WorldAction.CloseSheet)

        world.openAtTheHall()
        assertTrue(game.game.value!!.tutorial.fundBoardSeen, "kept with the slot")
        world.onAction(WorldAction.CloseSheet)

        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Bank))
        val row = assertNotNull(assertIs<PhoneSheet.BankApp>(world.ui.phone).bank.fund)
        assertEquals("Village Fund ₱5,700", row.balance)
        assertEquals("This season: in ₱3,200 · out ₱7,600", row.season)

        world.onAction(WorldAction.OpenPhoneFundBoard)
        val onPhone = assertIs<PhoneSheet.FundBoardApp>(world.ui.phone).board
        assertEquals(FundBoardTab.ThisSeason, onPhone.tab)
        assertEquals("₱3,200", onPhone.totalIn)
        assertNull(world.ui.fundBoard, "the Hall's board stays closed")

        world.onAction(WorldAction.SelectFundTab(FundBoardTab.LastSeason))
        world.onAction(WorldAction.SelectFundLine(FundLine.PROJECTS))
        assertEquals(1, assertIs<PhoneSheet.FundBoardApp>(world.ui.phone).board.open?.entries?.size)
        world.onAction(WorldAction.Back)
        assertNull(assertIs<PhoneSheet.FundBoardApp>(world.ui.phone).board.open)
        world.onAction(WorldAction.FundBoardBack)
        assertIs<PhoneSheet.BankApp>(world.ui.phone, "Back leads to the Bank app")
    }

    private companion object {
        /** The test Village Hall's tiles (as TownProjectsViewModelTest's). */
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_FUND = Tile(9, 1)
        val BY_THE_DESK = Tile(6, 2)
    }
}
