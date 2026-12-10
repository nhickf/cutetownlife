package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-858: the night writes village notices into each player's inbox. */
class NoticesTest {
    private val GameState.player: Player get() = players.first()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action, id: String? = null): GameState {
        val outcome = if (id == null) reduce(this, action) else reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.p(id: String): Player = players.first { it.id == id }

    private fun GameState.sleepAll(): GameState = players.fold(this) { s, p -> s.act(Action.Sleep, p.id) }

    // The AI Chief's town project notices (CTL-932) have their own tests (ProjectsTest).
    private fun GameState.noStorms() =
        copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap())).noTownProjects()

    private fun farmerOn(day: Int) = GameState.newFarmer(seed = 1).noStorms().copy(date = GameDate(day))

    @Test
    fun anOrdinaryNightWritesNothing() {
        val next = farmerOn(4).act(Action.Sleep)
        assertEquals(emptyList(), next.player.inbox)
    }

    @Test
    fun aStormAnnouncedTonightIsWarnedToEveryoneWithItsLandingDayAndLoss() {
        val rainy = GameState.newFarmer(seed = 1).noTownProjects().copy(date = GameDate(40))
        val stormy = rainy.copy(
            tunables = rainy.tunables.copy(
                stormTenthsPerSeason = mapOf(Season.RAINY to mapOf(StormStrength.STORM to 280)),
            ),
            forecast = emptyList(),
            storms = emptyList(),
        )
        val next = stormy.act(Action.Sleep)
        val warnings = next.player.inbox
        assertEquals(3, warnings.size)
        warnings.forEachIndexed { i, notice ->
            assertEquals(NoticeKind.STORM_WARNING, notice.kind)
            assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
            assertEquals(41, notice.day)
            val landing = 41 + i
            assertEquals(listOf("STORM", landing.toString()), notice.args.take(2))
            assertTrue(notice.args[2].toInt() in 0..100)
        }
    }

    @Test
    fun aFestivalTomorrowIsAnnouncedOnItsEveAndNotWithEventsOff() {
        val eve = farmerOn(9).act(Action.Sleep)
        assertEquals(
            listOf(Notice(10, NoticeFrom.VILLAGE_HALL, NoticeKind.FESTIVAL_TOMORROW, listOf("Summer Fruit Fair"))),
            eve.player.inbox,
        )
        val off = farmerOn(9).let { it.copy(tunables = it.tunables.copy(economyEvents = EventFrequency.OFF)) }
        assertEquals(emptyList(), off.act(Action.Sleep).player.inbox)
    }

    @Test
    fun landTaxIsAnnouncedOnTheNightOfDay27() {
        val state = farmerOn(27)
        val tax = state.landTax(state.player)
        assertTrue(tax > 0)
        val next = state.act(Action.Sleep)
        assertEquals(
            listOf(Notice(28, NoticeFrom.VILLAGE_HALL, NoticeKind.LAND_TAX_DUE, listOf(tax.toString()))),
            next.player.inbox,
        )
        assertEquals(emptyList(), farmerOn(26).act(Action.Sleep).player.inbox)
    }

    private val world: GameState = GameState.newFarmer(seed = 1).noStorms().let { state ->
        val farmer = state.players.single().copy(inventory = Inventory.of(TOMATO to 20L))
        val vendor = GameState.newVendor(seed = 1).players.single().copy(id = "p2", name = "Vendor")
        state.copy(players = listOf(farmer, vendor))
    }

    private fun GameState.contractNight(id: String) = lastNight!!.players.first { it.playerId == id }.contracts.single()

    private fun signed(): GameState {
        val price = world.wholesaleMidPrice("p2", TOMATO)
        return world.act(Action.OfferContract(TOMATO, 10, price, 7), "p2").act(Action.AcceptContract(1), "p1")
    }

    @Test
    fun aContractDeliveredInFullIsToldToBothSides() {
        val night2 = signed().sleepAll().sleepAll()
        val seller = night2.contractNight("p1")
        val delivered = night2.p("p1").inbox.single { it.kind == NoticeKind.CONTRACT_DELIVERED }
        assertEquals(NoticeFrom.VILLAGE_HALL, delivered.from)
        assertEquals(3, delivered.day)
        assertEquals(listOf(TOMATO, "10", seller.pesos.toString(), "seller"), delivered.args)
        val buyer = night2.p("p2").inbox.single { it.kind == NoticeKind.CONTRACT_DELIVERED }
        assertEquals(listOf(TOMATO, "10", seller.pesos.toString(), "buyer"), buyer.args)
    }

    @Test
    fun aShortContractIsToldWithTheMissingKgAndThePenalty() {
        val bare = signed().sleepAll().let { s ->
            s.copy(players = s.players.map { if (it.id == "p1") it.copy(inventory = Inventory.of()) else it })
        }
        val night2 = bare.sleepAll()
        val c = night2.contractNight("p1")
        assertTrue(c.missing > 0)
        val short = night2.p("p1").inbox.single { it.kind == NoticeKind.CONTRACT_SHORT }
        assertEquals(
            listOf(TOMATO, c.units.toString(), c.missing.toString(), c.penalty.toString(), "seller"),
            short.args,
        )
        assertTrue(night2.p("p2").inbox.single { it.kind == NoticeKind.CONTRACT_SHORT }.args.last() == "buyer")
    }

    @Test
    fun anOrderThatComesDownAtItsEndIsToldButACancelIsNot() {
        val sell = world.act(Action.PostOrder(TOMATO, quantity = 20, price = 80, days = 1), "p1")
        val ended = sell.sleepAll()
        assertTrue(ended.board.isEmpty())
        assertEquals(
            Notice(2, NoticeFrom.VILLAGE_HALL, NoticeKind.ORDER_ENDED, listOf("SELL", TOMATO, "20", "0")),
            ended.p("p1").inbox.single(),
        )

        val buy = world.act(Action.PostOrder(TOMATO, 10, 70, days = 1, side = OrderSide.BUY), "p2")
        val back = buy.sleepAll().p("p2").inbox.single()
        assertEquals(listOf("BUY", TOMATO, "10", "700"), back.args)

        val cancelled = sell.act(Action.CancelOrder(1), "p1").sleepAll()
        assertEquals(emptyList(), cancelled.p("p1").inbox)
    }

    @Test
    fun aMissedLoanPaymentComesFromTheCooperativeWithTheNewCreditScore() {
        val opening = GameState.new(seed = 1).noStorms().withPlayer { it.copy(cash = 10_000) }
            .withPlayer { it.copy(clock = Clock.at(8, 0)) }
        val spent = opening.act(Action.TakeLoan(5_000)).act(Action.Pay(-15_000))
        val next = spent.act(Action.Sleep)
        assertEquals(
            listOf(Notice(2, NoticeFrom.COOPERATIVE, NoticeKind.LOAN_MISSED, listOf("188", "188", "9"))),
            next.player.inbox,
        )
        // A payment that is made says nothing.
        val paid = opening.act(Action.TakeLoan(5_000)).act(Action.Sleep)
        assertEquals(emptyList(), paid.player.inbox)
    }

    @Test
    fun insurancePayingOutIsToldByTheCooperative() {
        val growing = Plot.Growing(ItemIds.RICE, 2, wateredToday = false, daysNeeded = 6, yieldUnits = 40, 0)
        val farm = farmerOn(29).withPlayer {
            it.copy(cash = 5_000, plots = listOf(growing, growing), clock = Clock.at(8, 0))
        }.act(Action.BuyCropInsurance)
        val stormTomorrow = farm.copy(
            storms = listOf(Storm(StormStrength.TYPHOON, farm.date.next(), farm.date, 50)),
        )
        val landed = stormTomorrow.act(Action.Sleep)
        assertEquals(emptyList(), landed.player.inbox)
        val expected = landed.insurancePayout(landed.player)
        val paid = landed.withPlayer { it.copy(clock = Clock.at(20, 0)) }.act(Action.Sleep)
        assertEquals(
            listOf(Notice(31, NoticeFrom.COOPERATIVE, NoticeKind.INSURANCE_PAID, listOf(expected.toString()))),
            paid.player.inbox.filter { it.kind == NoticeKind.INSURANCE_PAID },
        )
    }

    @Test
    fun theInboxKeepsTheNewest50() {
        val old = (1..MAX_NOTICES_KEPT).map {
            Notice(1, NoticeFrom.VILLAGE_HALL, NoticeKind.FESTIVAL_TOMORROW, listOf("old $it"))
        }
        val next = farmerOn(9).withPlayer { it.copy(inbox = old) }.act(Action.Sleep)
        assertEquals(MAX_NOTICES_KEPT, next.player.inbox.size)
        assertEquals(listOf("old 2"), next.player.inbox.first().args)
        assertEquals(listOf("Summer Fruit Fair"), next.player.inbox.last().args)
    }

    @Test
    fun readingMarksOnlyThatThreadAndUnreadNoticesFollow() {
        val inbox = listOf(
            Notice(5, NoticeFrom.VILLAGE_HALL, NoticeKind.FESTIVAL_TOMORROW, listOf("A")),
            Notice(5, NoticeFrom.COOPERATIVE, NoticeKind.INSURANCE_PAID, listOf("9")),
            Notice(9, NoticeFrom.VILLAGE_HALL, NoticeKind.LAND_TAX_DUE, listOf("1")),
        )
        val state = farmerOn(6).withPlayer { it.copy(inbox = inbox) }
        assertEquals(3, state.player.unreadNotices().size)
        val read = state.act(Action.ReadNotices(NoticeFrom.VILLAGE_HALL))
        assertEquals(mapOf(NoticeFrom.VILLAGE_HALL to 6), read.player.noticesReadUpTo)
        assertEquals(listOf(inbox[2]), read.player.unreadNotices(NoticeFrom.VILLAGE_HALL))
        assertEquals(listOf(inbox[1]), read.player.unreadNotices(NoticeFrom.COOPERATIVE))
        assertEquals(listOf(inbox[1], inbox[2]), read.player.unreadNotices())
        // Reading is no more than the mark (and the player's day of activity and today's goals, as any action).
        assertEquals(
            state.player.copy(
                noticesReadUpTo = read.player.noticesReadUpTo,
                lastActiveDay = read.player.lastActiveDay,
                daily = read.player.daily,
            ),
            read.player,
        )
    }

    @Test
    fun readingChangesNoRolls() {
        val start = farmerOn(26)
        val plain = (1..4).fold(start) { s, _ -> s.act(Action.Sleep) }
        val reading = (1..4).fold(start) { s, _ ->
            s.act(Action.ReadNotices(NoticeFrom.VILLAGE_HALL)).act(Action.ReadNotices(NoticeFrom.COOPERATIVE))
                .act(Action.Sleep)
        }
        val unmarked = reading.copy(
            players = reading.players.map {
                it.copy(noticesReadUpTo = emptyMap(), lastActiveDay = plain.player.lastActiveDay)
            },
        )
        assertEquals(plain, unmarked)
    }

    @Test
    fun anInboxSurvivesASaveRoundTrip() {
        val state = farmerOn(9).act(Action.Sleep)
            .act(Action.ReadNotices(NoticeFrom.VILLAGE_HALL))
        assertTrue(state.player.inbox.isNotEmpty())
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion19SaveLoadsWithAnEmptyInbox() {
        assertEquals(64, SaveCodec.CURRENT_VERSION)
        val state = farmerOn(3)
        val text = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":19")
            .replace(Regex("\"inbox\":\\[\\],?"), "").replace(Regex("\"noticesReadUpTo\":\\{\\},?"), "")
            .replace(",}", "}")
        assertTrue("inbox" !in text)
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(19, result.fromVersion)
        assertEquals(state, result.state)
        assertTrue(result.state.players.all { it.inbox.isEmpty() && it.noticesReadUpTo.isEmpty() })
    }
}
