package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.model.Weekday
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** CTL-936: offices and elections in the engine: filing, voting, the night's count, the handover, the honoraria. */
class ElectionsTest {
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

    /**
     * A farmer "p1" on [day] at [clock] with no plots, no storms or events, the AI Chief's projects off (so the fund
     * moves only by what a test does), the fund at [fund]; with [second], a second human "p2" like it.
     */
    private fun world(
        day: Int = 40,
        clock: Clock = Clock.at(9, 0),
        fund: Long = 5_000,
        second: Boolean = false,
    ): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val g = farmer.tunables.government.copy(aiChiefBuilds = false)
        val base = farmer.copy(
            date = GameDate(day),
            villageFund = fund,
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                economyEvents = EventFrequency.OFF,
                government = g,
            ),
        ).withPlayer { it.copy(plots = emptyList(), clock = clock, cash = 1_000) }
        val withTwo = if (second) base.copy(players = base.players + base.p().copy(id = "p2", name = "Two")) else base
        return withTwo.copy(fundBook = FundBook.opened(fund, GameDate(day)))
    }

    /** [world] on the term's last day (Cool 28, day 112), polls open. */
    private fun votingDay(second: Boolean = false): GameState = world(day = 112, second = second)

    private fun GameState.filed(vararg candidacies: Candidacy) =
        copy(offices = offices.copy(candidates = offices.candidates + candidacies))

    private fun GameState.notices(kind: NoticeKind, id: String = "p1"): List<Notice> =
        p(id).inbox.filter { it.kind == kind }

    @Test
    fun theDefaultsAreTheDecision() {
        val g = Balance.DEFAULT.government
        assertEquals(3, g.councilSeats)
        assertEquals("rosa", g.startingChief)
        assertEquals(listOf("ben", "iris", "dante"), g.startingCouncil)
        assertEquals(Clock.at(8, 0), g.hallOpens)
        assertEquals(Clock.at(17, 0), g.hallCloses)
        assertEquals(30, g.daysToRun)
        assertEquals(14, g.filingCloseDay)
        assertEquals(Clock.at(6, 0), g.pollsOpen)
        assertEquals(Clock.at(18, 0), g.pollsClose)
        assertEquals(10, g.voteNoise)
        assertEquals(10, g.promiseBonus)
        assertEquals(40, g.aiChiefScore)
        assertEquals(20, g.aiCouncilScore)
        assertEquals(700, g.chiefHonorariumPesos)
        assertEquals(400, g.councilorHonorariumPesos)
        assertEquals(FlowClass.TRANSFER, MoneyFlow.HONORARIUM.flowClass)
    }

    @Test
    fun aNewWorldHasRosaAndHerCouncilToCool28() {
        val offices = GameState.newFarmer(seed = 1).offices
        assertEquals(rosa, offices.chief)
        assertEquals(listOf(ben, iris, dante), offices.council)
        assertEquals(112, offices.termEnds)
        assertEquals(Weekday.SUNDAY, GameDate(112).weekday)
        assertTrue(offices.candidates.isEmpty())
        assertEquals(98, GameState.newFarmer(seed = 1).filingCloses())
        assertNull(GameState.newFarmer(seed = 1).p().office)
    }

    @Test
    fun filingIsFreeAndListsTheCandidate() {
        val s = world()
        val filed = s.act(Action.FileForOffice(Seat.COUNCILOR, TownProject.WAITING_SHED))
        assertEquals(
            listOf(Candidacy("p1", Seat.COUNCILOR, TownProject.WAITING_SHED, filedOn = 40)),
            filed.offices.candidates,
        )
        assertEquals(s.p().cash, filed.p().cash)
        assertEquals(s.p().clock, filed.p().clock)
        assertEquals(s.p().stamina, filed.p().stamina)
    }

    @Test
    fun everyFilingRefusal() {
        val s = world()
        val file = Action.FileForOffice(Seat.CHIEF)
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            s.withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(file),
        )
        val closed = Rejection.HallClosed(Clock.at(8, 0), Clock.at(17, 0))
        assertEquals(closed, s.withPlayer { it.copy(clock = Clock.at(7, 59)) }.refused(file))
        assertEquals(closed, s.withPlayer { it.copy(clock = Clock.at(17, 0)) }.refused(file))
        assertNull(s.withPlayer { it.copy(clock = Clock.at(16, 59)) }.refused(file))
        // 30 days in the village: day 29 is too soon for a player who came on day 1, day 30 isn't.
        assertEquals(Rejection.TooNew(30, 29), world(day = 29).refused(file))
        assertNull(world(day = 30).refused(file))
        assertEquals(Rejection.TooNew(30, 11), s.withPlayer { it.copy(joinedDay = 30) }.refused(file))
        // Filing closes after Cool 14 (day 98).
        assertNull(world(day = 98).refused(file))
        assertEquals(Rejection.FilingClosed(GameDate(98)), world(day = 99).refused(file))
        assertEquals(Rejection.AlreadyFiled, s.act(Action.FileForOffice(Seat.COUNCILOR)).refused(file))
        val built = s.copy(projects = setOf(TownProject.QUARRY_ROAD))
        assertEquals(
            Rejection.NotAProject(TownProject.QUARRY_ROAD),
            built.refused(Action.FileForOffice(Seat.CHIEF, TownProject.QUARRY_ROAD)),
        )
        // The running project can be promised: it isn't built yet.
        val running = built.copy(townProject = ProjectRun(TownProject.WAITING_SHED, startedOn = 1))
        assertNull(running.refused(Action.FileForOffice(Seat.CHIEF, TownProject.WAITING_SHED)))
    }

    @Test
    fun aCandidateWithdrawsBeforeFilingCloses() {
        val s = world()
        assertEquals(Rejection.NotFiled, s.refused(Action.WithdrawCandidacy))
        val filed = s.act(Action.FileForOffice(Seat.CHIEF))
        val withdrawn = filed.act(Action.WithdrawCandidacy)
        assertTrue(withdrawn.offices.candidates.isEmpty())
        // Then free to file again, for the other seat.
        val again = withdrawn.act(Action.FileForOffice(Seat.COUNCILOR))
        assertEquals(Seat.COUNCILOR, again.offices.candidates.single().seat)
        val late = world(day = 99).filed(Candidacy("p1", Seat.CHIEF, filedOn = 40))
        assertEquals(Rejection.FilingClosed(GameDate(98)), late.refused(Action.WithdrawCandidacy))
        assertEquals(
            Rejection.HallClosed(Clock.at(8, 0), Clock.at(17, 0)),
            filed.withPlayer { it.copy(clock = Clock.at(6, 0)) }.refused(Action.WithdrawCandidacy),
        )
    }

    @Test
    fun theBallotHasTheAiIncumbentsAndTheFiledPlayers() {
        val s = votingDay(second = true).filed(
            Candidacy("p2", Seat.COUNCILOR, filedOn = 50),
            Candidacy("p1", Seat.CHIEF, filedOn = 60),
        )
        assertEquals(listOf(rosa, me), s.ballotFor(Seat.CHIEF))
        assertEquals(listOf(ben, iris, dante, them), s.ballotFor(Seat.COUNCILOR))
        // On a server with as many players running as seats, the AI incumbents leave a race the players fill.
        val crowded = votingDay().filed(
            Candidacy("a", Seat.COUNCILOR, filedOn = 1),
            Candidacy("b", Seat.COUNCILOR, filedOn = 2),
            Candidacy("c", Seat.COUNCILOR, filedOn = 3),
            Candidacy("d", Seat.COUNCILOR, filedOn = 4),
        )
        assertEquals(listOf("a", "b", "c", "d"), crowded.ballotFor(Seat.COUNCILOR).map { it.id })
        assertEquals(listOf(rosa), crowded.ballotFor(Seat.CHIEF))
    }

    @Test
    fun everyVotingRefusal() {
        val s = votingDay().filed(Candidacy("p1", Seat.COUNCILOR, filedOn = 40))
        val vote = Action.CastVote(rosa, listOf(me, ben))
        assertNull(s.refused(vote))
        assertEquals(Rejection.HumansOnly, s.withPlayer { it.copy(human = false) }.refused(vote))
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            s.withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(vote),
        )
        // Only on the term's last day, and only when someone filed.
        assertEquals(Rejection.NotVotingDay(GameDate(112)), s.copy(date = GameDate(111)).refused(vote))
        assertEquals(Rejection.NotVotingDay(GameDate(112)), votingDay().refused(Action.CastVote(rosa)))
        val polls = Rejection.PollsClosed(Clock.at(6, 0), Clock.at(18, 0))
        assertEquals(polls, s.withPlayer { it.copy(clock = Clock.at(5, 59)) }.refused(vote))
        assertEquals(polls, s.withPlayer { it.copy(clock = Clock.at(18, 0)) }.refused(vote))
        assertNull(s.withPlayer { it.copy(clock = Clock.at(6, 0)) }.refused(vote))
        assertEquals(Rejection.AlreadyVoted, s.act(vote).refused(Action.CastVote()))
        assertEquals(Rejection.NotACandidate("ben"), s.refused(Action.CastVote(ben)))
        assertEquals(Rejection.NotACandidate("p1"), s.refused(Action.CastVote(me)))
        assertEquals(Rejection.NotACandidate("rosa"), s.refused(Action.CastVote(null, listOf(rosa))))
        assertEquals(Rejection.NotACandidate("ben"), s.refused(Action.CastVote(null, listOf(ben, ben))))
        assertEquals(Rejection.TooManyVotes(3), s.refused(Action.CastVote(null, listOf(ben, iris, dante, me))))
        // A vote is free and kept until the night.
        val voted = s.act(vote)
        assertEquals(listOf(Ballot("p1", rosa, listOf(me, ben))), voted.offices.ballots)
        assertEquals(s.p().clock, voted.p().clock)
    }

    @Test
    fun reputation45BeatsACouncilorInASoloElection() {
        val s = votingDay().filed(Candidacy("p1", Seat.COUNCILOR, filedOn = 40)).withPlayer { it.copy(reputation = 45) }
        val result = assertNotNull(s.election())
        assertEquals(Villagers.ALL.count { it.present }, result.council.voters)
        // 45 + a roll beats every AI councilor's 20 + a roll: every villager puts the player on their council.
        assertEquals(me, result.council.tally.first().holder)
        assertEquals(result.council.voters, result.council.tally.first().votes)
        assertEquals(100, result.council.tally.first().percent)
        assertTrue(me in result.council.winners)
        assertEquals(3, result.council.winners.size)
        assertEquals(listOf(rosa), result.chief.winners)
        // The night: the summary, the notice, and the new term from the morning.
        val after = s.night()
        assertEquals(result, after.lastNight?.election)
        assertEquals(Office(Seat.COUNCILOR, 224), after.p().office)
        assertTrue(me in after.offices.council)
        assertEquals(3, after.offices.council.size)
        assertEquals(rosa, after.offices.chief)
        assertEquals(224, after.offices.termEnds)
        assertTrue(after.offices.candidates.isEmpty() && after.offices.ballots.isEmpty())
        val notice = after.notices(NoticeKind.ELECTION_RESULTS).single()
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(113, notice.day)
        assertEquals(listOf("rosa", "100", "COUNCILOR", "100"), notice.args.take(4))
        assertEquals(after.offices.council.map { it.id }, notice.args.drop(4))
    }

    @Test
    fun reputation30LosesToRosa() {
        val s = votingDay().filed(Candidacy("p1", Seat.CHIEF, filedOn = 40)).withPlayer { it.copy(reputation = 30) }
        val result = assertNotNull(s.election())
        // 30 + at most 10 never passes Rosa's 40 + a roll; a tie goes to her, the incumbent.
        assertEquals(listOf(rosa), result.chief.winners)
        assertEquals(CandidateVotes(me, 0, 0), result.chief.tally.last())
        val after = s.night()
        assertNull(after.p().office)
        assertEquals(rosa, after.offices.chief)
        assertEquals(listOf(ben, iris, dante), after.offices.council)
        assertEquals(listOf("rosa", "100", "", "0"), after.notices(NoticeKind.ELECTION_RESULTS).single().args.take(4))
        // Losing costs nothing: the cash ends as on the same night with nobody filed (the season's land tax is due).
        assertEquals(votingDay().withPlayer { it.copy(reputation = 30) }.night().p().cash, after.p().cash)
    }

    @Test
    fun aBuiltPromiseAddsItsBonus() {
        val base = votingDay().withPlayer { it.copy(reputation = 31) }
        val promised = base.filed(Candidacy("p1", Seat.CHIEF, TownProject.QUARRY_ROAD, filedOn = 40))
        // Not built: 31 + a roll may lose to Rosa; built: 41 + a roll beats 40 + a roll for most villagers.
        val built = assertNotNull(promised.copy(projects = setOf(TownProject.QUARRY_ROAD)).election())
        val unbuilt = assertNotNull(promised.election())
        val mine = { r: ElectionResult -> r.chief.tally.first { it.holder == me }.votes }
        assertTrue(mine(built) > mine(unbuilt), "${mine(built)} vs ${mine(unbuilt)}")
    }

    @Test
    fun theNoiseRollIsFixedForASeed() {
        val s = votingDay().filed(Candidacy("p1", Seat.CHIEF, filedOn = 40)).withPlayer { it.copy(reputation = 35) }
        assertEquals(s.election(), s.election())
        val rolls = Villagers.ALL.map { s.voteRoll(it.id) }
        assertEquals(rolls, Villagers.ALL.map { s.copy(rngState = 99).voteRoll(it.id) })
        assertTrue(rolls.all { it in 0..10 })
        // The world seed and the year move it; the game's own stream doesn't.
        assertNotEquals(rolls, Villagers.ALL.map { s.copy(worldSeed = 2).voteRoll(it.id) })
        val nextYear = s.copy(offices = s.offices.copy(termEnds = 224))
        assertNotEquals(rolls, Villagers.ALL.map { nextYear.voteRoll(it.id) })
    }

    @Test
    fun tiesGoToTheIncumbentThenTheEarlierFiling() {
        val flat = { s: GameState, g: GovernmentTunables -> s.copy(tunables = s.tunables.copy(government = g)) }
        val g = Balance.DEFAULT.government.copy(voteNoise = 0, aiChiefBuilds = false)
        // A player at the AI councilors' 20: every villager ties them, the incumbents win.
        val tied = flat(votingDay(), g).filed(Candidacy("p1", Seat.COUNCILOR, filedOn = 40))
            .withPlayer { it.copy(reputation = 20) }
        val council = assertNotNull(tied.election()).council
        assertEquals(listOf(ben, iris, dante), council.winners)
        assertEquals(0, council.tally.first { it.holder == me }.votes)
        // Two players at Rosa's score: she keeps the seat; with her lower, the earlier filing wins the tie.
        val two = flat(votingDay(second = true), g.copy(aiChiefScore = 20)).filed(
            Candidacy("p2", Seat.CHIEF, filedOn = 50),
            Candidacy("p1", Seat.CHIEF, filedOn = 60),
        ).copy(players = votingDay(second = true).players.map { it.copy(reputation = 20) })
        assertEquals(listOf(rosa), assertNotNull(two.election()).chief.winners)
        val rosaLower = flat(two, g.copy(aiChiefScore = 10))
        val chief = assertNotNull(rosaLower.election()).chief
        assertEquals(listOf(them), chief.winners)
        // A human ballot adds one vote: p1's own.
        val voted = assertNotNull(rosaLower.act(Action.CastVote(me)).election()).chief
        assertEquals(1, voted.tally.first { it.holder == me }.votes)
        assertEquals(Villagers.ALL.count { it.present } + 1, voted.voters)
    }

    @Test
    fun theWinnerTakesOfficeAndTheNextTermEndsAYearLater() {
        val g = Balance.DEFAULT.government.copy(aiChiefBuilds = false, aiChiefScore = 0)
        val s = votingDay().filed(Candidacy("p1", Seat.CHIEF, filedOn = 40))
            .withPlayer { it.copy(reputation = 50) }
            .let { it.copy(tunables = it.tunables.copy(government = g)) }
        val after = s.night()
        assertEquals(me, after.offices.chief)
        assertEquals(Office(Seat.CHIEF, 224), after.p().office)
        // A year on, nobody files: the player Chief stays, the term rolls, no result is written.
        val nextYear = after.copy(date = GameDate(224)).withPlayer { it.copy(bedtime = null) }.night()
        assertEquals(me, nextYear.offices.chief)
        assertEquals(Office(Seat.CHIEF, 336), nextYear.p().office)
        assertNull(nextYear.lastNight?.election)
    }

    @Test
    fun noElectionResultWithoutAFiledPlayer() {
        val s = votingDay()
        assertNull(s.election())
        val after = s.night()
        assertNull(after.lastNight?.election)
        assertTrue(after.notices(NoticeKind.ELECTION_RESULTS).isEmpty())
        assertEquals(Offices(rosa, listOf(ben, iris, dante), termEnds = 224), after.offices)
        // Any other night leaves the offices as they are.
        val ordinary = world(day = 50).filed(Candidacy("p1", Seat.CHIEF, filedOn = 40))
        assertEquals(ordinary.offices, ordinary.night().offices)
    }

    @Test
    fun aSeatNobodyWonGoesBackToItsVillager() {
        // A player councilor who doesn't run again while another player runs for Chief: the seat has no candidate.
        val s = votingDay(second = true).copy(offices = Offices(rosa, listOf(me, ben, iris), termEnds = 112))
            .filed(Candidacy("p2", Seat.CHIEF, filedOn = 40))
        val after = s.night()
        assertEquals(listOf(ben, iris, dante), after.offices.council)
        assertNull(after.p().office)
    }

    @Test
    fun sundayHonorariaArePaidFromTheFund() {
        val sunday = 7
        assertEquals(Weekday.SUNDAY, GameDate(sunday).weekday)
        val s = world(day = sunday, fund = 5_000, second = true)
            .copy(offices = Offices(me, listOf(ben, them, iris), termEnds = 112))
        val after = s.night()
        assertEquals(5_000 - 700 - 400, after.villageFund)
        assertEquals(1_700, after.p().cash)
        assertEquals(1_400, after.p("p2").cash)
        assertEquals(700, after.lastNight!!.players.first { it.playerId == "p1" }.flows[MoneyFlow.HONORARIUM])
        assertEquals(1_100, after.fundBook.thisSeason.total(FundLine.HONORARIA))
        assertEquals(
            listOf(
                FundEntry(7, FundLine.HONORARIA, 700, "p1", approvedBy = "carmen"),
                FundEntry(7, FundLine.HONORARIA, 400, "p2", approvedBy = "carmen"),
            ),
            after.fundBook.entries,
        )
        assertEquals(after.villageFund, after.fundBook.thisSeason.closing)
        // Debt first, as any income.
        val owing = s.withPlayer { it.copy(debt = 300) }.night()
        assertEquals(1_400, owing.p().cash)
        assertEquals(0, owing.p().debt)
        // Not on a weekday, and AI holders draw nothing.
        assertEquals(5_000, world(day = 6, second = true).copy(offices = s.offices).night().villageFund)
        assertEquals(5_000, world(day = sunday).night().villageFund)
    }

    @Test
    fun aFundThatCantPayAllPaysTheChiefFirst() {
        val s = world(day = 7, fund = 900, second = true)
            .copy(offices = Offices(them, listOf(me, ben, iris), termEnds = 112))
        val after = s.night()
        assertEquals(0, after.villageFund)
        assertEquals(1_700, after.p("p2").cash)
        assertEquals(1_200, after.p().cash)
        assertEquals(0, world(day = 7, fund = 0, second = true).copy(offices = s.offices).night().villageFund)
    }

    @Test
    fun theOfficesAreSavedAndAVersion43SaveMigrates() {
        val s = votingDay().filed(Candidacy("p1", Seat.CHIEF, TownProject.WAITING_SHED, filedOn = 40))
            .act(Action.CastVote(me, listOf(ben)))
            .withPlayer { it.copy(office = Office(Seat.COUNCILOR, 112)) }
        assertEquals(DecodeResult.Ok(s, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(s)))
        assertEquals(92, SaveCodec.CURRENT_VERSION)
        // A version 43 save on day 150 (year 2): no `offices`, no player `office`.
        val old43 = world(day = 150)
        val root = Json.parseToJsonElement(SaveCodec.encode(old43)).jsonObject
        val state = root.getValue("state").jsonObject
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "office") })
        val tunables = state.getValue("tunables").jsonObject
        val government = JsonObject(
            tunables.getValue("government").jsonObject.filterKeys { it in OLD_GOVERNMENT_KEYS },
        )
        val oldTunables = JsonObject(tunables + ("government" to government))
        val oldState = JsonObject(state - "offices" + ("players" to players) + ("tunables" to oldTunables))
        val old = JsonObject(root + ("version" to JsonPrimitive(43)) + ("state" to oldState))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(43, loaded.fromVersion)
        assertEquals(Offices(rosa, listOf(ben, iris, dante), termEnds = 224), loaded.state.offices)
        assertEquals(old43.offices.copy(termEnds = 224), loaded.state.offices)
        assertEquals(old43.copy(offices = loaded.state.offices), loaded.state)
    }

    private companion object {
        /** GovernmentTunables' fields as version 43 saved them (CTL-932). */
        val OLD_GOVERNMENT_KEYS = setOf(
            "projects",
            "projectOrder",
            "fundReservePesos",
            "aiChiefBuilds",
            "donationReputationPesos",
        )
    }
}
