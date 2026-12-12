package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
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

/** CTL-938: the Chief's desk and the council's votes in the engine: proposals, votes, the night, the rates. */
class CouncilTest {
    private val rosa = Holder.Villager("rosa")
    private val ben = Holder.Villager("ben")
    private val iris = Holder.Villager("iris")
    private val dante = Holder.Villager("dante")
    private val me = Holder.Player("p1")
    private val them = Holder.Player("p2")

    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    /** One night: every player goes to bed. */
    private fun GameState.night(): GameState = players.fold(this) { s, p -> s.act(Action.Sleep, p.id) }

    private fun GameState.withRates(vararg rates: Pair<Rate, Int>) = copy(rates = this.rates + rates)

    /**
     * A farmer "p1" (the Chief) on [day] at [clock], no plots, no storms or events, the AI Chief's projects off, the
     * fund at [fund], prosperity [prosperity]; the council [council]; with [second], a human "p2" like it.
     */
    private fun world(
        day: Int = 40,
        clock: Clock = Clock.at(9, 0),
        fund: Long = 5_000,
        prosperity: Int = 50,
        chief: Holder = me,
        council: List<Holder> = listOf(ben, iris, dante),
        second: Boolean = false,
        aiChiefBuilds: Boolean = false,
    ): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val g = farmer.tunables.government.copy(aiChiefBuilds = aiChiefBuilds)
        val base = farmer.copy(
            date = GameDate(day),
            villageFund = fund,
            prosperity = prosperity,
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                economyEvents = EventFrequency.OFF,
                government = g,
                haggling = HaggleTunables(chancePercent = 0),
            ),
            offices = farmer.offices.copy(chief = chief, council = council, termEnds = 112),
        ).withPlayer { it.copy(plots = emptyList(), clock = clock, cash = 1_000) }
        val withTwo = if (second) base.copy(players = base.players + base.p().copy(id = "p2", name = "Two")) else base
        return withTwo.copy(fundBook = FundBook.opened(fund, GameDate(day)))
    }

    private fun GameState.result(): CouncilResult = assertNotNull(night().lastNight?.councilVote)

    private fun rate(rate: Rate, percent: Int) = Change.Rate(rate, percent)

    @Test
    fun theDefaultsAreTheDecision() {
        val g = Balance.DEFAULT.government
        assertEquals(10, g.rateStepPercent)
        assertEquals(80, g.rateMinPercent)
        assertEquals(120, g.rateMaxPercent)
        assertEquals(40, g.aiYesProsperity)
        assertEquals(5_000, g.aiRaiseBelowFund)
        assertEquals(1, g.rateReputationPerStep)
        val s = GameState.newFarmer(seed = 1)
        assertEquals(Rate.entries.associateWith { 100 }, s.rates)
        assertNull(s.proposal)
    }

    @Test
    fun everyProposeChangeRefusal() {
        val s = world()
        val raise = Action.ProposeChange(rate(Rate.SALES_TAX, 110))
        assertNull(s.refused(raise))
        assertEquals(Rejection.NotChief, s.copy(offices = s.offices.copy(chief = rosa)).refused(raise))
        assertEquals(Rejection.NotChief, s.copy(offices = s.offices.copy(chief = them)).refused(raise))
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            s.withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(raise),
        )
        val closed = Rejection.HallClosed(Clock.at(8, 0), Clock.at(17, 0))
        assertEquals(closed, s.withPlayer { it.copy(clock = Clock.at(7, 59)) }.refused(raise))
        assertEquals(closed, s.withPlayer { it.copy(clock = Clock.at(17, 0)) }.refused(raise))
        assertEquals(Rejection.ProposalOpen, s.act(raise).refused(Action.ProposeChange(rate(Rate.PERMITS, 90))))
        fun outOfRange(rate: Rate, percent: Int) = Rejection.OutOfRange(rate, percent, 80, 120, 10)
        assertEquals(outOfRange(Rate.SALES_TAX, 130), s.refused(Action.ProposeChange(rate(Rate.SALES_TAX, 130))))
        assertEquals(outOfRange(Rate.SALES_TAX, 70), s.refused(Action.ProposeChange(rate(Rate.SALES_TAX, 70))))
        assertEquals(outOfRange(Rate.SALES_TAX, 105), s.refused(Action.ProposeChange(rate(Rate.SALES_TAX, 105))))
        assertEquals(outOfRange(Rate.SALES_TAX, 100), s.refused(Action.ProposeChange(rate(Rate.SALES_TAX, 100))))
        // Unchanged means against the rate from next season: a pending 90 can't be proposed again.
        val pending = s.copy(pendingRates = mapOf(Rate.PERMITS to 90))
        assertEquals(outOfRange(Rate.PERMITS, 90), pending.refused(Action.ProposeChange(rate(Rate.PERMITS, 90))))
        assertNull(pending.refused(Action.ProposeChange(rate(Rate.PERMITS, 100))))
        val road = Action.ProposeChange(Change.NextProject(TownProject.QUARRY_ROAD))
        assertNull(s.refused(road))
        assertEquals(Rejection.NotAProject(TownProject.QUARRY_ROAD), s.build(TownProject.QUARRY_ROAD).refused(road))
        val running = s.copy(townProject = ProjectRun(TownProject.QUARRY_ROAD, startedOn = 40))
        assertEquals(Rejection.NotAProject(TownProject.QUARRY_ROAD), running.refused(road))
        val chosen = s.copy(chosenProject = TownProject.QUARRY_ROAD)
        assertEquals(Rejection.NotAProject(TownProject.QUARRY_ROAD), chosen.refused(road))
        val short = s.copy(
            tunables = s.tunables.copy(
                government = s.tunables.government.copy(
                    projects =
                        s.tunables.government.projects - TownProject.QUARRY_ROAD,
                ),
            ),
        )
        assertEquals(Rejection.NotAProject(TownProject.QUARRY_ROAD), short.refused(road))
    }

    @Test
    fun aProposalCostsNoClockOrStamina() {
        val s = world()
        val proposed = s.act(Action.ProposeChange(rate(Rate.LAND_TAX, 110)))
        assertEquals(Proposal(1, rate(Rate.LAND_TAX, 110), by = "p1", day = 40), proposed.proposal)
        assertEquals(2, proposed.nextProposalId)
        assertEquals(s.p().clock, proposed.p().clock)
        assertEquals(s.p().stamina, proposed.p().stamina)
    }

    @Test
    fun everyCouncilVoteRefusal() {
        val s = world(
            second = true,
            council = listOf(them, ben, iris),
        ).act(Action.ProposeChange(rate(Rate.PERMITS, 90)))
        assertNull(s.refused(Action.CouncilVote(1, true), "p2"))
        assertEquals(Rejection.NotCouncilor, s.refused(Action.CouncilVote(1, true), "p1"))
        assertEquals(Rejection.NoSuchProposal(2), s.refused(Action.CouncilVote(2, true), "p2"))
        assertEquals(
            Rejection.NoSuchProposal(1),
            world(second = true, council = listOf(them)).refused(Action.CouncilVote(1, true), "p2"),
        )
        assertEquals(
            Rejection.HumansOnly,
            s.withPlayer("p2") { it.copy(human = false) }.refused(Action.CouncilVote(1, true), "p2"),
        )
        val voted = s.act(Action.CouncilVote(1, false), "p2")
        assertEquals(Rejection.AlreadyVoted, voted.refused(Action.CouncilVote(1, true), "p2"))
        assertEquals(mapOf("p2" to false), voted.proposal?.votes)
        // Any hour, anywhere, free.
        val away = s.withPlayer("p2") { it.copy(clock = Clock.at(2, 0), mining = it.mining.copy(atQuarry = true)) }
        assertNull(away.refused(Action.CouncilVote(1, true), "p2"))
        assertEquals(s.p("p2").cash, voted.p("p2").cash)
        assertEquals(s.p("p2").clock, voted.p("p2").clock)
    }

    private fun price(base: Long, percent: Int) = roundDiv(base * percent, 100)

    @Test
    fun stallRentIsChargedAtTheRate() {
        listOf(80, 120).forEach { percent ->
            val s = world().withRates(Rate.STALL_RENT to percent).withPlayer { it.copy(stall = Stall()) }
            assertEquals(price(s.tunables.stallRent, percent), s.stallRentNow())
            assertEquals(price(s.tunables.stallRent, percent), s.night().lastNight?.players?.first()?.rent)
        }
        val plain = world().withPlayer { it.copy(stall = Stall()) }
        assertEquals(plain.tunables.stallRent, plain.night().lastNight?.players?.first()?.rent)
    }

    @Test
    fun plotRentIsChargedAtTheRateOnASeasonsFirstNight() {
        listOf(80, 120).forEach { percent ->
            val start = world(day = 29).withRates(Rate.PLOT_RENT to percent)
            val s = start.withPlayer { it.copy(plots = GameState.newFarmer(seed = 1).p().plots.take(2)) }
            assertEquals(2, s.p().plots.size)
            assertEquals(price(s.tunables.plotRentPerSeason, percent), s.plotRentNow())
            assertEquals(2 * s.plotRentNow(), s.night().lastNight?.players?.first()?.rent)
        }
    }

    @Test
    fun salesTaxIsTakenAtTheRate() {
        val taxes = listOf(80, 100, 120).map { percent ->
            val s = world().withRates(Rate.SALES_TAX to percent)
                .withPlayer { it.copy(stall = Stall(), inventory = Inventory.of(TOMATO to 200)) }
                .act(Action.StockStall(TOMATO, 200, Tier.FAIR))
            val sale = StallSales.resolve(s).sales.single()
            assertEquals((sale.income * 2 * percent + 5_000) / 10_000, sale.tax, "$percent%")
            if (percent == 100) assertEquals((sale.income * 2 + 50) / 100, sale.tax)
            sale.tax
        }
        assertTrue(taxes[0] < taxes[1] && taxes[1] < taxes[2], "$taxes")
    }

    @Test
    fun landTaxIsChargedAtTheRate() {
        val base = world()
        val value = base.propertyValue(base.p())
        val default = roundDiv(value * base.tunables.landTaxPermille, 1_000)
        assertEquals(default, base.landTax(base.p()))
        listOf(80, 120).forEach { percent ->
            val s = base.withRates(Rate.LAND_TAX to percent)
            assertEquals(roundDiv(value * base.tunables.landTaxPermille * percent, 100_000), s.landTax(s.p()))
        }
        assertTrue(base.withRates(Rate.LAND_TAX to 80).landTax(base.p()) < default)
        assertTrue(base.withRates(Rate.LAND_TAX to 120).landTax(base.p()) > default)
    }

    @Test
    fun theLivestockPermitAndItsRenewalAreAtTheRate() {
        val base = world().withPlayer { it.copy(cash = 10_000) }
        listOf(80, 120).forEach { percent ->
            val s = base.withRates(Rate.PERMITS to percent)
            assertEquals(price(base.tunables.livestock.livestockPermitPrice, percent), s.livestockPermitPrice(s.p()))
            assertEquals(price(base.tunables.livestock.livestockPermitRenewal, percent), s.livestockPermitRenewal())
            val bought = s.act(Action.BuyPermit)
            assertEquals(-s.livestockPermitPrice(s.p()), bought.p().flowsToday[MoneyFlow.PERMITS])
        }
        assertEquals(2_500, base.livestockPermitPrice(base.p()))
        assertEquals(250, base.livestockPermitRenewal())
    }

    @Test
    fun theQuarryPassIsAtTheRate() {
        val base = world().withPlayer { it.copy(cash = 10_000) }
        assertEquals(1_000, base.quarryPassPrice())
        listOf(80, 120).forEach { percent ->
            val s = base.withRates(Rate.PERMITS to percent)
            assertEquals(price(1_000, percent), s.quarryPassPrice())
            val bought = s.act(Action.BuyQuarryPass)
            assertEquals(-price(1_000, percent), bought.p().flowsToday[MoneyFlow.PERMITS])
            assertEquals(s.p().cash - price(1_000, percent), bought.p().cash)
        }
    }

    @Test
    fun aPassedRateAppliesFromTheNextSeasonsFirstNight() {
        // Day 27 (Dry): the Chief cuts stall rent to 90%; the council (rich fund) passes it tonight.
        val proposed = world(day = 27).withPlayer { it.copy(stall = Stall()) }
            .act(Action.ProposeChange(rate(Rate.STALL_RENT, 90)))
        val default = proposed.tunables.stallRent
        val day27 = proposed.night()
        assertEquals(true, day27.lastNight?.councilVote?.passed)
        assertEquals(mapOf(Rate.STALL_RENT to 90), day27.pendingRates)
        assertEquals(100, day27.rateNow(Rate.STALL_RENT))
        assertEquals(90, day27.rateNext(Rate.STALL_RENT))
        assertTrue(day27.lastNight?.newRates.orEmpty().isEmpty())
        // The season's last night still charges the old rate.
        val day28 = day27.night()
        assertEquals(GameDate(29), day28.date)
        assertEquals(default, day28.lastNight?.players?.first()?.rent)
        assertEquals(emptyMap(), day28.lastNight?.newRates)
        // The new season's first night (day 29) charges the new one and says so.
        val day29 = day28.night()
        assertEquals(price(default, 90), day29.lastNight?.players?.first()?.rent)
        assertEquals(mapOf(Rate.STALL_RENT to 90), day29.lastNight?.newRates)
        assertEquals(90, day29.rateNow(Rate.STALL_RENT))
        assertTrue(day29.pendingRates.isEmpty())
    }

    @Test
    fun theChiefsReputationFallsAStepRaisedAndRisesAStepLowered() {
        // The fund is below ₱5,000: the AI councilors say yes to a raise and no to a cut.
        val poor = world(fund = 1_000).withPlayer { it.copy(reputation = 5) }
        assertEquals(4, poor.act(Action.ProposeChange(rate(Rate.SALES_TAX, 110))).night().p().reputation)
        assertEquals(3, poor.act(Action.ProposeChange(rate(Rate.SALES_TAX, 120))).night().p().reputation)
        assertEquals(
            0,
            poor.withPlayer { it.copy(reputation = 1) }
                .act(Action.ProposeChange(rate(Rate.SALES_TAX, 120))).night().p().reputation,
        )
        // A cut that fails changes nothing.
        val failed = poor.act(Action.ProposeChange(rate(Rate.SALES_TAX, 80))).night()
        assertEquals(5, failed.p().reputation)
        assertEquals(false, failed.lastNight?.councilVote?.passed)
        assertTrue(failed.pendingRates.isEmpty())
        // The fund is rich: a cut passes and the Chief gains a step each.
        val rich = world(fund = 9_000).withPlayer { it.copy(reputation = 5) }
        assertEquals(6, rich.act(Action.ProposeChange(rate(Rate.PERMITS, 90))).night().p().reputation)
        assertEquals(7, rich.act(Action.ProposeChange(rate(Rate.PERMITS, 80))).night().p().reputation)
    }

    @Test
    fun theAiCouncilorsVoteAProjectByProsperity() {
        val road = Action.ProposeChange(Change.NextProject(TownProject.WAITING_SHED))
        val low = world(prosperity = 39).act(road).result()
        assertEquals(listOf(0, 3, 0, false), listOf(low.yes, low.no, low.abstained, low.passed))
        val high = world(prosperity = 40).act(road).result()
        assertEquals(listOf(3, 0, 0, true), listOf(high.yes, high.no, high.abstained, high.passed))
    }

    @Test
    fun theAiCouncilorsVoteARaiseOnlyWhileTheFundIsBelowFiveThousand() {
        val raise = Action.ProposeChange(rate(Rate.PLOT_RENT, 110))
        assertEquals(3, world(fund = 4_999).act(raise).result().yes)
        val atLimit = world(fund = 5_000).act(raise).result()
        assertEquals(listOf(0, 3, false), listOf(atLimit.yes, atLimit.no, atLimit.passed))
    }

    @Test
    fun theAiCouncilorsVoteACutOnlyWhileTheFundHoldsFiveThousand() {
        val cut = Action.ProposeChange(rate(Rate.PLOT_RENT, 90))
        assertEquals(3, world(fund = 5_000).act(cut).result().yes)
        val below = world(fund = 4_999).act(cut).result()
        assertEquals(listOf(0, 3, false), listOf(below.yes, below.no, below.passed))
    }

    @Test
    fun aPlayerCouncilorWhoDidntVoteAbstains() {
        val raise = Action.ProposeChange(rate(Rate.PLOT_RENT, 110))
        // Ben says no (the fund is rich), Iris no, the player abstains: 0-2 rejected.
        val council = listOf(them, ben, iris)
        val rejected = world(second = true, council = council).act(raise).result()
        assertEquals(listOf(0, 2, 1, false), listOf(rejected.yes, rejected.no, rejected.abstained, rejected.passed))
        // The player votes yes: 1-2, still rejected; the abstention is gone.
        val voted = world(second = true, council = council).act(raise).act(Action.CouncilVote(1, true), "p2").result()
        assertEquals(listOf(1, 2, 0, false), listOf(voted.yes, voted.no, voted.abstained, voted.passed))
        // A lone abstaining seat is a 0-0 tie, which passes.
        val lone = world(second = true, council = listOf(them)).act(raise).result()
        assertEquals(listOf(0, 0, 1, true), listOf(lone.yes, lone.no, lone.abstained, lone.passed))
    }

    @Test
    fun aTieOnTheCouncilPasses() {
        val raise = Action.ProposeChange(rate(Rate.PLOT_RENT, 110))
        // A poor fund: Ben says yes; the player votes no: 1-1 passes (the Chief's casting vote).
        val s = world(second = true, fund = 1_000, council = listOf(them, ben)).act(raise)
            .act(Action.CouncilVote(1, false), "p2")
        val result = s.result()
        assertEquals(listOf(1, 1, 0, true), listOf(result.yes, result.no, result.abstained, result.passed))
        assertEquals(mapOf(Rate.PLOT_RENT to 110), s.night().pendingRates)
    }

    @Test
    fun aPassedProjectStartsTonightWhenNoneRuns() {
        val s = world(prosperity = 50).act(Action.ProposeChange(Change.NextProject(TownProject.FISHING_PIER)))
        val night = s.night()
        assertEquals(TownProject.FISHING_PIER, night.townProject?.project)
        assertNull(night.chosenProject)
        // Passed and chosen before the step that starts it.
        val (voted, _) = s.councilVoteClosed()
        assertEquals(TownProject.FISHING_PIER, voted.chosenProject)
        assertNull(voted.proposal)
    }

    @Test
    fun aPassedProjectStartsAfterTheRunningOneFinishes() {
        val finishing =
            ProjectRun(TownProject.WAITING_SHED, funded = 15_000, startedOn = 30, buildingFrom = 36, doneOn = 40)
        val s = world(prosperity = 50).copy(townProject = finishing)
            .act(Action.ProposeChange(Change.NextProject(TownProject.FISHING_PIER)))
        val first = s.night()
        assertEquals(TownProject.WAITING_SHED, first.lastNight?.projectFinished)
        assertNull(first.townProject)
        assertEquals(TownProject.FISHING_PIER, first.chosenProject)
        val second = first.night()
        assertEquals(TownProject.FISHING_PIER, second.townProject?.project)
        assertNull(second.chosenProject)
        // While a project is still running, the chosen one waits.
        val running = world(prosperity = 50)
            .copy(townProject = ProjectRun(TownProject.WAITING_SHED, funded = 0, startedOn = 30))
            .act(Action.ProposeChange(Change.NextProject(TownProject.FISHING_PIER))).night()
        assertEquals(TownProject.WAITING_SHED, running.townProject?.project)
        assertEquals(TownProject.FISHING_PIER, running.chosenProject)
    }

    @Test
    fun aRejectedProjectIsSkippedOnceInTheAiOrder() {
        val s = world(prosperity = 10, aiChiefBuilds = true)
            .act(Action.ProposeChange(Change.NextProject(TownProject.QUARRY_ROAD)))
        val (voted, result) = s.councilVoteClosed()
        assertEquals(false, result?.passed)
        assertEquals(setOf(TownProject.QUARRY_ROAD), voted.skippedOnce)
        assertNull(voted.chosenProject)
        assertEquals(TownProject.WAITING_SHED, voted.nextToStart())
        // The night starts the next unbuilt one, and the skip is spent.
        val night = s.night()
        assertEquals(TownProject.WAITING_SHED, night.townProject?.project)
        assertTrue(night.skippedOnce.isEmpty())
        // When every unbuilt project is skipped, the first of them is taken again.
        val all = world().copy(skippedOnce = TownProject.entries.toSet())
        assertEquals(TownProject.QUARRY_ROAD, all.nextToStart())
    }

    @Test
    fun theAiChiefProposesWhenAPlayerSitsOnTheCouncil() {
        val s = world(prosperity = 50, chief = rosa, council = listOf(me, ben, iris), aiChiefBuilds = true)
        val first = s.night()
        assertNull(first.townProject)
        val proposal = assertNotNull(first.proposal)
        assertEquals(Change.NextProject(TownProject.QUARRY_ROAD), proposal.change)
        assertEquals("rosa", proposal.by)
        assertEquals(41, proposal.day)
        // The player votes yes; the council passes it the next night and it starts at once.
        val voted = first.copy(prosperity = 50).act(Action.CouncilVote(proposal.id, true))
        val second = voted.night()
        val vote = assertNotNull(second.lastNight?.councilVote)
        assertEquals(listOf(3, 0, true), listOf(vote.yes, vote.no, vote.passed))
        assertEquals(TownProject.QUARRY_ROAD, second.townProject?.project)
        assertNull(second.proposal)
    }

    @Test
    fun aRejectedAiProposalSkipsItAndTheNextOneIsProposed() {
        val first = world(prosperity = 10, chief = rosa, council = listOf(me, ben, iris), aiChiefBuilds = true).night()
        val proposal = assertNotNull(first.proposal)
        val second = first.copy(prosperity = 10).act(Action.CouncilVote(proposal.id, false)).night()
        assertEquals(false, second.lastNight?.councilVote?.passed)
        assertNull(second.townProject)
        assertEquals(Change.NextProject(TownProject.WAITING_SHED), second.proposal?.change)
        assertEquals(setOf(TownProject.QUARRY_ROAD), second.skippedOnce)
    }

    @Test
    fun theAiChiefProposesTheNightTheLastProjectFinishes() {
        val finishing =
            ProjectRun(TownProject.QUARRY_ROAD, funded = 15_000, startedOn = 30, buildingFrom = 36, doneOn = 40)
        val s = world(prosperity = 50, chief = rosa, council = listOf(me, ben, iris), aiChiefBuilds = true)
            .copy(townProject = finishing)
        val night = s.night()
        assertEquals(TownProject.QUARRY_ROAD, night.lastNight?.projectFinished)
        assertEquals(Change.NextProject(TownProject.WAITING_SHED), night.proposal?.change)
        assertNull(night.townProject)
    }

    @Test
    fun theAiChiefStartsDirectlyWhenNoPlayerSitsOnTheCouncil() {
        val night = world(prosperity = 50, chief = rosa, aiChiefBuilds = true).night()
        assertEquals(TownProject.QUARRY_ROAD, night.townProject?.project)
        assertNull(night.proposal)
        assertNull(night.lastNight?.councilVote)
        // A player Chief with the AI order on starts directly too.
        assertEquals(TownProject.QUARRY_ROAD, world(aiChiefBuilds = true).night().townProject?.project)
    }

    @Test
    fun everyHumanGetsTheCouncilResultNotice() {
        val s = world(second = true, council = listOf(them, ben, iris), fund = 1_000)
            .act(Action.ProposeChange(rate(Rate.LAND_TAX, 110)))
            .act(Action.CouncilVote(1, true), "p2")
        val night = s.night()
        listOf("p1", "p2").forEach { id ->
            val notice = night.p(id).inbox.single { it.kind == NoticeKind.COUNCIL_RESULT }
            assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
            assertEquals(41, notice.day)
            assertEquals(listOf("rate", "LAND_TAX", "110", "3", "0", "0", "passed", "p1"), notice.args)
        }
        val projectNight = world(prosperity = 0).act(Action.ProposeChange(Change.NextProject(TownProject.WAITING_SHED)))
            .night()
        assertEquals(
            listOf("project", "WAITING_SHED", "", "0", "3", "0", "rejected", "p1"),
            projectNight.p().inbox.single { it.kind == NoticeKind.COUNCIL_RESULT }.args,
        )
    }

    @Test
    fun theSeasonEstimateReadsTonightsPayers() {
        val s = world().withPlayer { it.copy(stall = Stall()) }
        val t = s.tunables
        assertEquals(RateEstimate(price(t.stallRent, 110) * 28, 1), s.rateSeasonEstimate(Rate.STALL_RENT, 110))
        assertEquals(RateEstimate(t.stallRent * 28, 1), s.rateSeasonEstimate(Rate.STALL_RENT))
        val farmer = s.withPlayer { it.copy(plots = GameState.newFarmer(seed = 1).p().plots.take(3)) }
        assertEquals(RateEstimate(3 * price(t.plotRentPerSeason, 80), 1), farmer.rateSeasonEstimate(Rate.PLOT_RENT, 80))
        val taxed = s.withPlayer { it.copy(lastSeasonFlows = mapOf(MoneyFlow.SALES_TAX to -200L)) }
        assertEquals(RateEstimate(240, 1), taxed.rateSeasonEstimate(Rate.SALES_TAX, 120))
        assertEquals(RateEstimate(0, 0), s.rateSeasonEstimate(Rate.PERMITS, 90))
        val permits = s.withPlayer { it.copy(lastSeasonFlows = mapOf(MoneyFlow.PERMITS to -250L)) }
        assertEquals(RateEstimate(200, 1), permits.rateSeasonEstimate(Rate.PERMITS, 80))
        val value = s.landTax(s.p())
        assertEquals(value > 0, s.rateSeasonEstimate(Rate.LAND_TAX, 100).payers == 1)
    }

    @Test
    fun theCouncilIsSavedAndAVersion44SaveMigrates() {
        assertEquals(90, SaveCodec.CURRENT_VERSION)
        val s = world(second = true, council = listOf(them, ben, iris))
            .act(Action.ProposeChange(rate(Rate.LAND_TAX, 90)))
            .copy(pendingRates = mapOf(Rate.PERMITS to 110), chosenProject = TownProject.FISHING_PIER)
            .withRates(Rate.SALES_TAX to 120)
        assertEquals(DecodeResult.Ok(s, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(s)))
        // A version 44 save: none of the new fields, and the government's older numbers only.
        val plain = world()
        val root = Json.parseToJsonElement(SaveCodec.encode(plain)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = JsonObject(tunables.getValue("government").jsonObject.filterKeys { it in OLD_GOVERNMENT_KEYS })
        val oldTunables = JsonObject(tunables + ("government" to government))
        val oldState = JsonObject(
            (state - NEW_STATE_KEYS) + ("tunables" to oldTunables),
        )
        val old = JsonObject(root + ("version" to JsonPrimitive(44)) + ("state" to oldState))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(44, loaded.fromVersion)
        assertEquals(Rate.entries.associateWith { 100 }, loaded.state.rates)
        assertTrue(loaded.state.pendingRates.isEmpty())
        assertNull(loaded.state.proposal)
        assertEquals(1, loaded.state.nextProposalId)
        assertNull(loaded.state.chosenProject)
        assertTrue(loaded.state.skippedOnce.isEmpty())
        assertEquals(GovernmentTunables().copy(aiChiefBuilds = false), loaded.state.tunables.government)
        assertEquals(plain, loaded.state)
    }

    private companion object {
        val NEW_STATE_KEYS =
            setOf("rates", "pendingRates", "proposal", "nextProposalId", "chosenProject", "skippedOnce")

        /** GovernmentTunables' fields as version 44 saved them (CTL-936). */
        val OLD_GOVERNMENT_KEYS = setOf(
            "projects", "projectOrder", "fundReservePesos", "aiChiefBuilds", "donationReputationPesos",
            "councilSeats", "startingChief", "startingCouncil", "hallOpens", "hallCloses", "daysToRun",
            "filingCloseDay", "pollsOpen", "pollsClose", "voteNoise", "promiseBonus", "aiChiefScore",
            "aiCouncilScore", "chiefHonorariumPesos", "councilorHonorariumPesos",
        )
    }
}
