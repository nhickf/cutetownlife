package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-947: the fiesta budget, the Treasurer and recall in the engine. */
class FiestaTreasurerRecallTest {
    private val rosa = Holder.Villager("rosa")
    private val ben = Holder.Villager("ben")
    private val iris = Holder.Villager("iris")
    private val dante = Holder.Villager("dante")
    private val carmen = Holder.Villager("carmen")
    private val me = Holder.Player("p1")

    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action by $id")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    /** One night: every player goes to bed. */
    private fun GameState.night(): GameState = players.fold(this) { s, p -> s.act(Action.Sleep, p.id) }

    /**
     * A farmer "p1" (the Chief) on [day] at 09:00, no plots, no storms, economy events [events] (none rolled), the AI
     * Chief's projects off, the fund at [fund]; [humans] humans in all ("p1".."pN").
     */
    private fun world(
        day: Int = 40,
        fund: Long = 20_000,
        chief: Holder = me,
        humans: Int = 1,
        events: EventFrequency = EventFrequency.OFF,
    ): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val base = farmer.copy(
            date = GameDate(day),
            villageFund = fund,
            economyEvents = emptyList(),
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                economyEvents = events,
                government = farmer.tunables.government.copy(aiChiefBuilds = false),
                haggling = HaggleTunables(chancePercent = 0),
            ),
            offices = farmer.offices.copy(chief = chief, council = listOf(ben, iris, dante), termEnds = 112),
        ).withPlayer { it.copy(plots = emptyList(), clock = Clock.at(9, 0), cash = 1_000) }
        val others = (2..humans).map { base.p().copy(id = "p$it", name = "Player $it") }
        val all = base.copy(players = base.players + others)
        return all.copy(fundBook = FundBook.opened(fund, GameDate(day)))
    }

    @Test
    fun theDefaultsAreTheDecision() {
        val g = Balance.DEFAULT.government
        assertEquals(5_000, g.fiestaBudgetMaxPesos)
        assertEquals(500, g.fiestaBudgetStepPesos)
        assertEquals(1, g.fiestaDemandPercentPer500)
        assertEquals("carmen", g.startingTreasurer)
        assertEquals(5, g.treasurerMinReputation)
        assertEquals(300, g.treasurerSalaryPesos)
        assertEquals(3, g.recallAskers)
        assertEquals(7, g.recallDays)
        val s = GameState.newFarmer(seed = 1)
        assertEquals(0, s.fiestaBudget)
        assertEquals(carmen, s.offices.treasurer)
        assertNull(s.recall)
        assertTrue(s.recallAskers.isEmpty())
    }

    // The fiesta budget.

    @Test
    fun aFiestaBudgetOutsideTheBandOrUnchangedIsRefused() {
        val s = world()
        fun budget(pesos: Long) = Action.ProposeChange(Change.FiestaBudget(pesos))
        fun out(pesos: Long) = Rejection.BudgetOutOfRange(pesos, 5_000, 500)
        assertNull(s.refused(budget(1_500)))
        assertNull(s.refused(budget(5_000)))
        assertEquals(out(5_500), s.refused(budget(5_500)))
        assertEquals(out(-500), s.refused(budget(-500)))
        assertEquals(out(1_200), s.refused(budget(1_200)))
        assertEquals(out(0), s.refused(budget(0)))
        assertEquals(out(1_500), s.copy(fiestaBudget = 1_500).refused(budget(1_500)))
        assertNull(s.copy(fiestaBudget = 1_500).refused(budget(0)))
        assertEquals(Rejection.NotChief, s.copy(offices = s.offices.copy(chief = rosa)).refused(budget(1_500)))
    }

    @Test
    fun aPassedBudgetAppliesAtOnceAndTheAiCouncilVotesByTheFund() {
        val rich = world(fund = 20_000).act(Action.ProposeChange(Change.FiestaBudget(1_500))).night()
        assertEquals(1_500, rich.fiestaBudget)
        assertEquals(true, rich.lastNight?.councilVote?.passed)
        val poor = world(fund = 4_000).act(Action.ProposeChange(Change.FiestaBudget(1_500))).night()
        assertEquals(0, poor.fiestaBudget)
        assertEquals(false, poor.lastNight?.councilVote?.passed)
        val cut = world(fund = 4_000).copy(fiestaBudget = 2_000)
            .act(Action.ProposeChange(Change.FiestaBudget(500))).night()
        assertEquals(500, cut.fiestaBudget)
        val notice = cut.p().inbox.last { it.kind == NoticeKind.COUNCIL_RESULT }
        assertEquals(listOf("fiesta", "500", ""), notice.args.take(3))
    }

    @Test
    fun theFundPaysTheBudgetTheNightBeforeAFestivalAndItsDemandPoints() {
        // Dry 10 is the Summer Fruit Fair: the night of Dry 9 pays.
        val s = world(day = 9, fund = 20_000, events = EventFrequency.NORMAL).copy(fiestaBudget = 5_000)
        val festival = s.night()
        assertEquals(10, festival.date.day)
        assertEquals(5_000, festival.lastNight?.fiestaPaid)
        assertEquals(FiestaSpend(10, 5_000), festival.fiestaSpent)
        val entry = festival.fundBook.entries.last { it.line == FundLine.FIESTA }
        assertEquals(FundEntry(9, FundLine.FIESTA, 5_000, "carmen", approvedBy = "carmen"), entry)
        assertEquals(5_000, festival.fundBook.thisSeason.total(FundLine.FIESTA))
        assertEquals(festival.fundBook.thisSeason.closing, festival.villageFund)
        // +1 point per ₱500 paid, multiplied with the festival boom (150): 150 × 110%.
        assertEquals(110, festival.fiestaDemandPercent())
        assertEquals(165, festival.demandMultiplierPercent())
        val without = s.copy(fiestaBudget = 0).night()
        assertEquals(150, without.demandMultiplierPercent())
        // The day after the festival, the points are gone.
        assertNull(festival.night().fiestaDemandPercent())
    }

    @Test
    fun theBudgetIsCappedByTheReserveAndNothingIsPaidAtZero() {
        // The fund holds ₱4,200 by the time it pays: ₱1,200 above the ₱3,000 reserve, so 2 points.
        val capped = world(day = 9, fund = 4_200, events = EventFrequency.NORMAL).copy(fiestaBudget = 5_000).night()
        assertEquals(1_200, capped.lastNight?.fiestaPaid)
        assertEquals(102, capped.fiestaDemandPercent())
        val reserveOnly = world(
            day = 9,
            fund = 3_000,
            events = EventFrequency.NORMAL,
        ).copy(fiestaBudget = 5_000).night()
        assertEquals(0, reserveOnly.lastNight?.fiestaPaid)
        assertNull(reserveOnly.fiestaSpent)
        val zero = world(day = 9, events = EventFrequency.NORMAL).night()
        assertEquals(0, zero.lastNight?.fiestaPaid)
        assertTrue(zero.fundBook.entries.none { it.line == FundLine.FIESTA })
        assertNull(zero.fiestaDemandPercent())
        // No festival tomorrow: nothing is paid.
        val ordinary = world(day = 20, events = EventFrequency.NORMAL).copy(fiestaBudget = 5_000).night()
        assertEquals(0, ordinary.lastNight?.fiestaPaid)
    }

    // The Treasurer.

    @Test
    fun aTreasurerWhoIsAlreadyOrNotEligibleIsRefused() {
        val s = world(humans = 2)
        fun name(holder: Holder) = Action.ProposeChange(Change.Treasurer(holder))
        assertEquals(Rejection.SameTreasurer(carmen), s.refused(name(carmen)))
        assertNull(s.refused(name(Holder.Villager("lita"))))
        assertEquals(
            Rejection.NotEligible(Holder.Villager("nobody"), 5),
            s.refused(name(Holder.Villager("nobody"))),
        )
        val two = Holder.Player("p2")
        assertEquals(Rejection.NotEligible(two, 5), s.withPlayer("p2") { it.copy(reputation = 4) }.refused(name(two)))
        assertNull(s.withPlayer("p2") { it.copy(reputation = 5) }.refused(name(two)))
        assertEquals(Rejection.NotEligible(Holder.Player("p9"), 5), s.refused(name(Holder.Player("p9"))))
    }

    @Test
    fun aPassedTreasurerIsSeatedAndPaidOnSundayAfterTheCouncilors() {
        val two = Holder.Player("p2")
        val s = world(humans = 2).withPlayer("p2") { it.copy(reputation = 6) }
            .act(Action.ProposeChange(Change.Treasurer(two))).night()
        assertEquals(two, s.offices.treasurer)
        // Day 42 is a Sunday (every season starts on a Monday): its night pays the Chief and the Treasurer.
        val sunday = s.copy(date = GameDate(42)).withPlayer("p2") { it.copy(cash = 0) }
        assertEquals(com.creativegrpcx.cutetownlife.core.model.Weekday.SUNDAY, sunday.date.weekday)
        val paid = sunday.night()
        assertEquals(300, paid.p("p2").cash)
        val lines = paid.fundBook.entries.filter { it.day == 42 }.map { it.line to it.who }
        assertEquals(listOf(FundLine.HONORARIA to "p1", FundLine.SALARIES to "p2"), lines)
        assertEquals(300, paid.fundBook.thisSeason.total(FundLine.SALARIES))
        // A villager Treasurer draws nothing.
        val villager = sunday.copy(offices = sunday.offices.copy(treasurer = carmen)).night()
        assertTrue(villager.fundBook.entries.none { it.line == FundLine.SALARIES })
    }

    @Test
    fun moneyOutNamesTheTreasurerAndTheNewTermKeepsThem() {
        val lita = Holder.Villager("lita")
        val s = world(day = 42).copy(offices = world().offices.copy(treasurer = lita))
        val night = s.night()
        assertEquals("lita", night.fundBook.entries.last { it.line == FundLine.HONORARIA }.approvedBy)
        val handedOver = s.withNewTerm(null)
        assertEquals(lita, handedOver.offices.treasurer)
    }

    // Recall.

    @Test
    fun everyAskRecallRefusal() {
        val s = world(humans = 4)
        assertNull(s.refused(Action.AskRecall, "p2"))
        assertEquals(Rejection.IsChief, s.refused(Action.AskRecall, "p1"))
        assertEquals(
            Rejection.NoPlayerChief,
            s.copy(offices = s.offices.copy(chief = rosa)).refused(Action.AskRecall, "p2"),
        )
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            s.withPlayer("p2") { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(Action.AskRecall, "p2"),
        )
        assertEquals(
            Rejection.HallClosed(Clock.at(8, 0), Clock.at(17, 0)),
            s.withPlayer("p2") { it.copy(clock = Clock.at(17, 0)) }.refused(Action.AskRecall, "p2"),
        )
        assertEquals(Rejection.AlreadyAsked, s.act(Action.AskRecall, "p2").refused(Action.AskRecall, "p2"))
        assertEquals(
            Rejection.HumansOnly,
            s.withPlayer("p2") {
                it.copy(human = false)
            }.refused(Action.AskRecall, "p2"),
        )
        val open = s.act(Action.AskRecall, "p2").act(Action.AskRecall, "p3").act(Action.AskRecall, "p4")
        assertEquals(Rejection.RecallOpen, open.refused(Action.AskRecall, "p2"))
    }

    @Test
    fun threeDistinctAskersOpenARecallAndEveryHumanHearsOfIt() {
        val s = world(humans = 4)
        val two = s.act(Action.AskRecall, "p2").act(Action.AskRecall, "p3")
        assertEquals(listOf("p2", "p3"), two.recallAskers)
        assertNull(two.recall)
        val three = two.act(Action.AskRecall, "p4")
        assertEquals(Recall(chief = "p1", opened = 40, closesOn = 47), three.recall)
        assertTrue(three.recallAskers.isEmpty())
        val night = three.night()
        night.players.forEach { player ->
            val notice = player.inbox.single { it.kind == NoticeKind.RECALL_OPEN }
            assertEquals(listOf("p1", "47"), notice.args)
        }
        // Still open after the first night.
        assertNotNull(night.recall)
    }

    @Test
    fun everyRecallVoteRefusal() {
        val s = world(humans = 4)
        assertEquals(Rejection.NoRecall, s.refused(Action.RecallVote(keep = false), "p2"))
        val open = s.copy(recall = Recall("p1", 40, 47))
        assertEquals(Rejection.IsChief, open.refused(Action.RecallVote(keep = true), "p1"))
        assertEquals(
            Rejection.HumansOnly,
            open.withPlayer("p2") { it.copy(human = false) }.refused(Action.RecallVote(keep = false), "p2"),
        )
        // Anywhere, any hour.
        val atQuarry = open.withPlayer("p2") {
            it.copy(clock = Clock.at(22, 0), mining = it.mining.copy(atQuarry = true))
        }
        val voted = atQuarry.act(Action.RecallVote(keep = false), "p2")
        assertEquals(mapOf("p2" to false), voted.recall?.votes)
        assertEquals(Rejection.AlreadyVoted, voted.refused(Action.RecallVote(keep = true), "p2"))
    }

    private fun lastElection(): ElectionResult {
        fun votes(holder: Holder, n: Int) = CandidateVotes(holder, n, 0)
        return ElectionResult(
            year = 1,
            chief = RaceResult(Seat.CHIEF, 20, listOf(votes(me, 12), votes(rosa, 8)), listOf(me)),
            council = RaceResult(
                Seat.COUNCILOR,
                20,
                listOf(votes(iris, 15), votes(ben, 11), votes(dante, 9), votes(Holder.Villager("lita"), 2)),
                listOf(iris, ben, dante),
            ),
        )
    }

    @Test
    fun aRecallPassesOnMoreRecallThanKeepVotesAndTheTopCouncilorTakesTheSeat() {
        val s = world(humans = 4).copy(lastElection = lastElection())
            .withPlayer { it.copy(office = Office(Seat.CHIEF, 112)) }
            .copy(recall = Recall("p1", 33, 40))
            .act(Action.RecallVote(keep = false), "p2")
            .act(Action.RecallVote(keep = false), "p3")
            .act(Action.RecallVote(keep = true), "p4")
        val night = s.night()
        assertNull(night.recall)
        assertEquals(iris, night.offices.chief)
        // Iris's council seat goes to the last election's next councilor not seated: Lita.
        assertEquals(listOf(ben, dante, Holder.Villager("lita")), night.offices.council)
        assertNull(night.p().office)
        val result = assertNotNull(night.lastNight?.recall)
        assertEquals(RecallResult("p1", 2, 1, passed = true, successor = iris), result)
        night.players.forEach { player ->
            val notice = player.inbox.single { it.kind == NoticeKind.RECALL_RESULT }
            assertEquals(listOf("passed", "p1", "2", "1", "iris"), notice.args)
        }
        // A player Chief recalled draws no honorarium.
        assertTrue(night.offices.chief !is Holder.Player)
    }

    @Test
    fun aTieOrMoreKeepVotesKeepsTheChief() {
        val s = world(humans = 3).copy(recall = Recall("p1", 33, 40))
            .act(Action.RecallVote(keep = false), "p2")
            .act(Action.RecallVote(keep = true), "p3")
        val night = s.night()
        assertEquals(me, night.offices.chief)
        assertNull(night.recall)
        assertEquals(RecallResult("p1", 1, 1, passed = false), night.lastNight?.recall)
        assertEquals(
            listOf("kept", "p1", "1", "1", ""),
            night.p("p2").inbox.single {
                it.kind ==
                    NoticeKind.RECALL_RESULT
            }.args,
        )
        // Not its night yet: it stays open.
        assertNotNull(world(humans = 3).copy(recall = Recall("p1", 35, 42)).night().recall)
    }

    @Test
    fun withNoElectionRecordedRosaTakesTheSeat() {
        val s = world(humans = 2).copy(recall = Recall("p1", 33, 40)).act(Action.RecallVote(keep = false), "p2")
        val night = s.night()
        assertEquals(rosa, night.offices.chief)
        assertEquals(listOf(ben, iris, dante), night.offices.council)
    }

    @Test
    fun theSuccessorIsTheTopCouncilorStillSeated() {
        val council = listOf(ben, Holder.Player("p2"), dante)
        val s = world(humans = 2).copy(lastElection = lastElection())
        val seated = s.copy(offices = s.offices.copy(council = council))
        assertEquals(ben, seated.recallSuccessor())
    }

    @Test
    fun theNewTermEndsARecallAndKeepsTheElection() {
        val s = world(humans = 4).copy(recall = Recall("p1", 100, 107), recallAskers = listOf("p2"))
        val next = s.withNewTerm(lastElection())
        assertNull(next.recall)
        assertTrue(next.recallAskers.isEmpty())
        assertEquals(lastElection(), next.lastElection)
        assertEquals(s.offices.treasurer, next.offices.treasurer)
    }

    @Test
    fun aSoloWorldNeverOpensARecall() {
        // One human: the Chief can't ask, nobody else can.
        val s = world(humans = 1)
        assertEquals(Rejection.IsChief, s.refused(Action.AskRecall))
    }

    // Saves.

    @Test
    fun theNewStateIsSavedAndAVersion47SaveMigrates() {
        assertEquals(77, SaveCodec.CURRENT_VERSION)
        val s = world(humans = 3).copy(
            fiestaBudget = 1_500,
            fiestaSpent = FiestaSpend(10, 1_500),
            recall = Recall("p1", 40, 47, mapOf("p2" to false)),
            recallAskers = listOf("p3"),
            lastElection = lastElection(),
        ).let { it.copy(offices = it.offices.copy(treasurer = Holder.Player("p2"))) }
        assertEquals(DecodeResult.Ok(s, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(s)))
        // A version 47 save: none of the new fields, and the government's older numbers only.
        val plain = world()
        val root = Json.parseToJsonElement(SaveCodec.encode(plain)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government =
            JsonObject(tunables.getValue("government").jsonObject.filterKeys { it !in NEW_GOVERNMENT_KEYS })
        val offices = JsonObject(state.getValue("offices").jsonObject - "treasurer")
        val oldState = JsonObject(
            (state - NEW_STATE_KEYS) + ("tunables" to JsonObject(tunables + ("government" to government))) +
                ("offices" to offices),
        )
        val old = JsonObject(root + ("version" to JsonPrimitive(47)) + ("state" to oldState))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(47, loaded.fromVersion)
        assertEquals(0, loaded.state.fiestaBudget)
        assertNull(loaded.state.fiestaSpent)
        assertEquals(carmen, loaded.state.offices.treasurer)
        assertNull(loaded.state.recall)
        assertTrue(loaded.state.recallAskers.isEmpty())
        assertNull(loaded.state.lastElection)
        assertEquals(GovernmentTunables().copy(aiChiefBuilds = false), loaded.state.tunables.government)
        assertEquals(plain, loaded.state)
    }

    private companion object {
        val NEW_STATE_KEYS = setOf("fiestaBudget", "fiestaSpent", "recall", "recallAskers", "lastElection")

        val NEW_GOVERNMENT_KEYS = setOf(
            "fiestaBudgetMaxPesos",
            "fiestaBudgetStepPesos",
            "fiestaDemandPercentPer500",
            "startingTreasurer",
            "treasurerMinReputation",
            "treasurerSalaryPesos",
            "recallAskers",
            "recallDays",
        )
    }
}
