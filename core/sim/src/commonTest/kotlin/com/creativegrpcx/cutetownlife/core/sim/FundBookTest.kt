package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.STONE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-934: the Village Fund's book: each line from its source, the season roll, the entries, the save. */
class FundBookTest {
    private fun GameState.p(): Player = players.first { it.id == "p1" }

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = players.map(change))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, PlayerAction("p1", action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.night(): GameState = act(Action.Sleep)

    /** A fresh book at [villageFund] on today's date (the world's own was opened at the default fund). */
    private fun GameState.booked(): GameState = copy(fundBook = FundBook.opened(villageFund, date))

    /** A farmer on Dry [day] with no plots, no storms or events, the AI Chief off, the fund at [fund]. */
    private fun world(day: Int = 2, fund: Long = 5_000, cash: Long = 20_000): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(
            date = GameDate(day),
            villageFund = fund,
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap(), economyEvents = EventFrequency.OFF),
        ).noTownProjects().withPlayer { it.copy(cash = cash, plots = emptyList()) }.booked()
    }

    private fun GameState.assertBalanced() = assertEquals(villageFund, fundBook.thisSeason.closing)

    @Test
    fun aNewWorldsBookOpensAtTheFund() {
        val state = GameState.newSolo(seed = 1, role = Role.FARMER)
        assertEquals(FundBook(FundSeason(firstDay = 1, opening = state.villageFund)), state.fundBook)
        assertEquals(FundBook(FundSeason(firstDay = 29, opening = 700)), FundBook.opened(700, GameDate(40)))
    }

    @Test
    fun theIncomeLinesAreTheFundsIncome() {
        assertEquals(FUND_INCOME, FUND_INCOME_LINES.keys)
        assertEquals(FUND_INCOME_LINES.values.toSet(), FundLine.entries.filter { it.inflow && !it.entries }.toSet())
    }

    @Test
    fun eachIncomeFlowGoesOnItsLine() {
        val flows = mapOf(
            MoneyFlow.RENT to -120L,
            MoneyFlow.PERMITS to -500L,
            MoneyFlow.SALES_TAX to -33L,
            MoneyFlow.LAND_TAX to -250L,
            MoneyFlow.BOARD_FEE to -9L,
            MoneyFlow.FESTIVAL_STALL_RENT to -150L,
        )
        val day = world().withPlayer { it.copy(flowsToday = flows) }
        val after = day.night()
        val book = after.fundBook.thisSeason
        assertEquals(120, book.total(FundLine.RENT))
        assertEquals(500, book.total(FundLine.PERMITS))
        assertEquals(33, book.total(FundLine.SALES_TAX))
        assertEquals(250, book.total(FundLine.LAND_TAX))
        assertEquals(9, book.total(FundLine.BOARD_FEES))
        assertEquals(150, book.total(FundLine.FESTIVAL_STALL_RENT))
        assertEquals(1_062, book.totalIn)
        assertEquals(0, book.totalOut)
        assertEquals(6_062, after.villageFund)
        after.assertBalanced()
        // Income keeps totals only: no entries.
        assertEquals(emptyList(), after.fundBook.entries)
    }

    @Test
    fun stoneAndGravelBoughtIsAnOutEntryByTheSeller() {
        val s = world().build(TownProject.QUARRY_ROAD)
            .withPlayer { it.copy(clock = Clock.at(6, 0), inventory = it.inventory.add(STONE, 100, GameDate.FIRST)) }
        val sold = s.act(Action.SellToFund(STONE, 100))
        assertEquals(4_500, sold.villageFund)
        assertEquals(500, sold.fundBook.thisSeason.total(FundLine.STONE_AND_GRAVEL))
        assertEquals(
            listOf(FundEntry(2, FundLine.STONE_AND_GRAVEL, 500, "p1", approvedBy = "carmen")),
            sold.fundBook.entries,
        )
        sold.assertBalanced()
    }

    @Test
    fun contestPrizesAreOutEntriesByTheWinners() {
        val result = ContestResult(
            festival = "Planting Festival",
            contest = "Biggest tomato",
            organiser = "joy",
            ranking = listOf(
                ContestPlace("p1", "Player", score = 90, place = 1, prize = 800),
                ContestPlace("p1", "Player", score = 10, place = 4, prize = 0),
            ),
        )
        val paid = world().contestPrizesPaid(result)
        assertEquals(4_200, paid.villageFund)
        assertEquals(800, paid.fundBook.thisSeason.total(FundLine.CONTEST_PRIZES))
        assertEquals(
            listOf(FundEntry(2, FundLine.CONTEST_PRIZES, 800, "p1", approvedBy = "carmen")),
            paid.fundBook.entries,
        )
        paid.assertBalanced()
    }

    @Test
    fun theFundsShareToAProjectIsAnOutEntryByTheVillage() {
        val s = world(fund = 10_000).copy(townProject = ProjectRun(TownProject.QUARRY_ROAD, startedOn = 1))
        val after = s.night()
        assertEquals(3_000, after.villageFund)
        assertEquals(7_000, after.fundBook.thisSeason.total(FundLine.PROJECTS))
        assertEquals(
            listOf(FundEntry(2, FundLine.PROJECTS, 7_000, FundBook.VILLAGE, TownProject.QUARRY_ROAD, "carmen")),
            after.fundBook.entries,
        )
        after.assertBalanced()
    }

    @Test
    fun donationsComeInAndGoStraightToTheProject() {
        val s = world().copy(townProject = ProjectRun(TownProject.WAITING_SHED, startedOn = 1))
        val money = s.act(Action.Donate(1_000))
        assertEquals(5_000, money.villageFund)
        assertEquals(1_000, money.fundBook.thisSeason.total(FundLine.DONATIONS))
        assertEquals(1_000, money.fundBook.thisSeason.total(FundLine.PROJECTS))
        assertEquals(
            listOf(
                FundEntry(2, FundLine.DONATIONS, 1_000, "p1", TownProject.WAITING_SHED),
                FundEntry(2, FundLine.PROJECTS, 1_000, "p1", TownProject.WAITING_SHED, "carmen"),
            ),
            money.fundBook.entries,
        )
        money.assertBalanced()
        // Goods count at their value (stone ₱5 a kg).
        val goods = money.withPlayer { it.copy(inventory = it.inventory.add(STONE, 40, GameDate.FIRST)) }
            .act(Action.DonateGoods(STONE, 40))
        assertEquals(1_200, goods.fundBook.thisSeason.total(FundLine.DONATIONS))
        assertEquals(1_200, goods.fundBook.thisSeason.total(FundLine.PROJECTS))
        assertEquals(
            FundEntry(2, FundLine.PROJECTS, 200, "p1", TownProject.WAITING_SHED, "carmen"),
            goods.fundBook.entries.last(),
        )
        goods.assertBalanced()
    }

    @Test
    fun theSeasonsLastNightMovesThisSeasonToLastSeason() {
        val s = world(day = 28).withPlayer { it.copy(flowsToday = mapOf(MoneyFlow.BOARD_FEE to -30L)) }
        val after = s.night()
        assertEquals(GameDate(29), after.date)
        val last = assertIs<FundSeason>(after.fundBook.lastSeason)
        assertEquals(1, last.firstDay)
        assertEquals(5_000, last.opening)
        // The season's land tax (the farmer's house) and the board fee belong to the season that ends.
        assertEquals(30, last.total(FundLine.BOARD_FEES))
        assertEquals(after.villageFund, last.closing)
        assertEquals(FundSeason(firstDay = 29, opening = last.closing), after.fundBook.thisSeason)
        after.assertBalanced()
        // A second season's end drops the oldest.
        val later = after.copy(date = GameDate(56)).night()
        val second = assertIs<FundSeason>(later.fundBook.lastSeason)
        assertEquals(29, second.firstDay)
        assertEquals(last.closing, second.opening)
        assertEquals(last.total(FundLine.LAND_TAX), second.total(FundLine.LAND_TAX))
        assertEquals(57, later.fundBook.thisSeason.firstDay)
        later.assertBalanced()
    }

    @Test
    fun aDayInsideASeasonKeepsTheSeason() {
        val after = world(day = 10).night()
        assertNull(after.fundBook.lastSeason)
        assertEquals(1, after.fundBook.thisSeason.firstDay)
    }

    @Test
    fun theNewestFiftyEntriesAreKept() {
        val book = (1..60).fold(FundBook.opened(0, GameDate.FIRST)) { b, i ->
            b.written(FundLine.STONE_AND_GRAVEL, i.toLong(), day = 1, who = "p$i")
        }
        assertEquals(FundBook.MAX_ENTRIES, book.entries.size)
        assertEquals("p11", book.entries.first().who)
        assertEquals("p60", book.entries.last().who)
        // The totals keep every payment.
        assertEquals((1..60).sum().toLong(), book.thisSeason.total(FundLine.STONE_AND_GRAVEL))
        // Nothing moved writes nothing.
        assertEquals(book, book.written(FundLine.CONTEST_PRIZES, 0, day = 1, who = "p1"))
    }

    @Test
    fun theBookIsSavedAndAVersion42SaveMigrates() {
        val s = world().copy(townProject = ProjectRun(TownProject.WAITING_SHED, startedOn = 1))
            .act(Action.Donate(500))
        assertEquals(DecodeResult.Ok(s, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(s)))
        assertEquals(51, SaveCodec.CURRENT_VERSION)
        // A version 42 save on Dry 40 (the Rainy season's 12th day) with ₱7,300 in the fund: no `fundBook`.
        val old42 = world().copy(date = GameDate(40), villageFund = 7_300)
        val root = Json.parseToJsonElement(SaveCodec.encode(old42)).jsonObject
        val state = root.getValue("state").jsonObject
        val old = JsonObject(root + ("version" to JsonPrimitive(42)) + ("state" to JsonObject(state - "fundBook")))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(42, loaded.fromVersion)
        assertEquals(FundBook(FundSeason(firstDay = 29, opening = 7_300)), loaded.state.fundBook)
        assertEquals(old42.copy(fundBook = FundBook(FundSeason(29, 7_300))), loaded.state)
    }
}
