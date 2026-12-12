package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-958: scandals in the engine (D-1404, D-1403): the skim, the scandal lead and its story, the hearing. */
class ScandalsTest {
    private val rosa = Holder.Villager("rosa")
    private val ben = Holder.Villager("ben")
    private val iris = Holder.Villager("iris")
    private val dante = Holder.Villager("dante")
    private val me = Holder.Player("p1")

    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.with(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action by $id")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    private fun GameState.night(): GameState = players.fold(this) { s, p -> s.act(Action.Sleep, p.id) }

    private fun GameState.withDrama(change: (DramaTunables) -> DramaTunables) =
        copy(tunables = tunables.copy(drama = change(tunables.drama)))

    /**
     * Farmers "p1" (the Chief unless [chief] says otherwise) and "p2" (a reporter) on day 40 at 09:00, no plots, storms,
     * events, tips or incidents, the AI Chief's own projects off, the road repair funded and building (done the night of
     * day 46), the fund at [fund].
     */
    private fun world(chief: Holder = me, fund: Long = 20_000, building: Boolean = true): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val base = farmer.copy(
            date = GameDate(40),
            villageFund = fund,
            economyEvents = emptyList(),
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                economyEvents = EventFrequency.OFF,
                haggling = HaggleTunables(chancePercent = 0),
                news = NewsTunables(tipChancePercent = 0),
                government = farmer.tunables.government.copy(aiChiefBuilds = false),
                drama = DramaTunables(incidents = IncidentLevel.OFF),
            ),
            offices = farmer.offices.copy(chief = chief, council = listOf(ben, iris, dante), termEnds = 112),
        ).with { it.copy(plots = emptyList(), clock = Clock.at(9, 0), cash = 1_000) }
        val reporter = base.p().copy(id = "p2", name = "Nora's helper", reporter = Reporter(5))
        val cost = base.projectCost(TownProject.QUARRY_ROAD)
        val run = if (building) {
            ProjectRun(TownProject.QUARRY_ROAD, funded = cost, startedOn = 35, buildingFrom = 40, doneOn = 46)
        } else {
            ProjectRun(TownProject.QUARRY_ROAD, funded = 1_000, startedOn = 35)
        }
        return base.copy(
            players = base.players + reporter,
            townProject = run,
            fundBook = FundBook.opened(fund, GameDate(40)),
        )
    }

    private fun GameState.scandalLead(id: String = "p2"): Lead = p(id).reporter!!.leads.single {
        it.kind ==
            LeadKind.SCANDAL
    }

    private fun photo(
        id: String,
        day: Int,
        clock: Clock = Clock.at(12, 0),
        map: String = VILLAGE_HALL_PLACE,
        place: String? = null,
    ) = Photo(id, day, clock, map, place)

    @Test
    fun theDefaultsAreTheDecision() {
        val d = DramaTunables()
        assertEquals(10, d.skimPercent)
        assertEquals(2, d.skimDelayDays)
        assertEquals(20, d.aiSkimChancePercent)
        assertEquals(14, d.scandalLeadDays)
        assertEquals(2 to 3, d.scandalFairPieces to d.scandalStrongPieces)
        assertEquals(200, d.scandalPayPercent)
        assertEquals(50, d.finePercent)
        assertEquals(15, d.scandalReputation)
        assertEquals(7, d.scandalSalesDays)
        assertEquals(80, d.scandalDemandPercent)
        assertEquals(2, d.aiCaughtLimit)
        assertEquals(0, Tunables.CONSTRUCTOR_SLOTS_LEFT, "the numbers live in Tunables.drama") // CTL-980 took the last
        val s = GameState.newFarmer(seed = 1)
        assertTrue(s.scandals.isEmpty())
        assertTrue(s.offices.caught.isEmpty())
        assertNull(s.players.single().scandalUntil)
    }

    // The player Chief's skim.

    @Test
    fun everySkimRefusalInOrder() {
        assertEquals(Rejection.NotChief, world(chief = rosa).refused(Action.SkimProject))
        assertEquals(Rejection.NotChief, world().refused(Action.SkimProject, "p2"))
        val quarry = world().with { it.copy(mining = it.mining.copy(atQuarry = true)) }
        assertEquals(Rejection.NotHere(VILLAGE_HALL_PLACE), quarry.refused(Action.SkimProject))
        val late = world().with { it.copy(clock = Clock.at(17, 0)) }
        assertIs<Rejection.HallClosed>(late.refused(Action.SkimProject))
        assertEquals(Rejection.NoProject, world().copy(townProject = null).refused(Action.SkimProject))
        assertEquals(Rejection.NoProject, world(building = false).refused(Action.SkimProject))
        val twice = world().act(Action.SkimProject)
        assertEquals(Rejection.AlreadySkimmed, twice.refused(Action.SkimProject))
        assertEquals(
            Rejection.PoliticsClean,
            world().withDrama {
                it.copy(politics = Politics.CLEAN)
            }.refused(Action.SkimProject),
        )
        assertEquals(
            Rejection.PoliticsClean,
            world().withDrama {
                it.copy(politics = Politics.AI_ONLY)
            }.refused(Action.SkimProject),
        )
        assertEquals(Rejection.FundEmpty, world(fund = 0).refused(Action.SkimProject))
    }

    @Test
    fun aSkimMovesTenPercentToCashWithoutAReceiptAndDelaysTheProject() {
        val before = world()
        val cost = before.projectCost(TownProject.QUARRY_ROAD)
        val pesos = (cost * 10 / 100 + 5) / 10 * 10
        assertEquals(1_500, pesos)
        assertEquals(pesos, before.skimPesos(TownProject.QUARRY_ROAD))
        val after = before.act(Action.SkimProject)
        assertEquals(before.p().cash + pesos, after.p().cash)
        assertEquals(pesos, after.p().flowsToday[MoneyFlow.SKIM])
        assertEquals(FlowClass.TRANSFER, MoneyFlow.SKIM.flowClass)
        assertEquals(before.villageFund - pesos, after.villageFund)
        assertEquals(after.villageFund, after.fundBook.thisSeason.closing)
        val entry = after.fundBook.entries.last()
        assertEquals(FundLine.PROJECTS, entry.line)
        assertEquals("p1", entry.who)
        assertEquals(TownProject.QUARRY_ROAD, entry.project)
        assertFalse(entry.receipt)
        assertTrue(before.fundBook.entries.all { it.receipt })
        assertEquals(48, after.townProject!!.doneOn)
        assertEquals(Skim(me, pesos, 40, Clock.at(9, 0)), after.townProject!!.skim)
        assertEquals(Scandal(me, TownProject.QUARRY_ROAD, pesos, 40, Clock.at(9, 0), "carmen"), after.scandals.single())
        // No clock or stamina.
        assertEquals(before.p().clock, after.p().clock)
        assertEquals(before.p().stamina, after.p().stamina)
    }

    @Test
    fun aSkimRoundsToTenAndTakesNoMoreThanTheFundHolds() {
        val odd = world().copy(
            tunables = world().tunables.copy(
                government = world().tunables.government.copy(
                    projects = GovernmentTunables.DEFAULT_PROJECTS +
                        (TownProject.QUARRY_ROAD to ProjectSpec(15_046, ProjectSize.MEDIUM, 7)),
                ),
            ),
        )
        assertEquals(1_500, odd.skimPesos(TownProject.QUARRY_ROAD))
        assertEquals(1_200, world(fund = 1_200).skimPesos(TownProject.QUARRY_ROAD))
    }

    @Test
    fun theWitnessIsAVillagerTreasurerElseJoel() {
        assertEquals("carmen", world().skimWitness())
        val playerTreasurer = world().copy(offices = world().offices.copy(treasurer = Holder.Player("p2")))
        assertEquals(JOEL, playerTreasurer.skimWitness())
        assertEquals(JOEL, playerTreasurer.act(Action.SkimProject).scandals.single().witness)
    }

    @Test
    fun theNightOfASkimEveryReporterGetsAScandalLeadForFourteenDays() {
        val night = world().act(Action.SkimProject).night()
        val lead = night.scandalLead()
        assertEquals("p1", lead.subject)
        assertEquals("carmen", lead.witness)
        assertEquals(TownProject.QUARRY_ROAD, lead.project)
        assertEquals(1_500, lead.pesos)
        assertEquals(40, lead.day)
        assertEquals(54, lead.expires)
        // The skimmer isn't a reporter: no lead.
        assertNull(night.p().reporter)
        // Only the night of the skim.
        assertEquals(1, night.night().p("p2").reporter!!.leads.count { it.kind == LeadKind.SCANDAL })
    }

    // The AI Chief's skim.

    /** Rosa's road, funded tonight from a full fund, on world seed [seed]. */
    private fun fundedTonight(seed: Int, politics: Politics = Politics.DRAMA, chief: Holder = rosa): GameState {
        val w = world(chief = chief, building = false, fund = 50_000).withDrama { it.copy(politics = politics) }
        return w.copy(worldSeed = seed).projectOvernight().state
    }

    @Test
    fun theAiChiefSkimsAtTwentyPercentFromItsOwnStream() {
        val seeds = 1..400
        val skimmed = seeds.filter { fundedTonight(it).townProject!!.skim != null }
        assertTrue(skimmed.size in 60..100, "${skimmed.size} of 400")
        // Its own stream: the world seed and the project only; the game's stream never moves.
        val seed = skimmed.first()
        val world = world(chief = rosa, building = false, fund = 50_000).copy(worldSeed = seed)
        val night = world.projectOvernight().state
        assertEquals(world.rngState, night.rngState)
        val roll = SeededRandom(world.aiSkimSeed(TownProject.QUARRY_ROAD)).nextInt(0, 100)
        assertTrue(roll < 20)
        val run = night.townProject!!
        val pesos = 1_500L
        assertEquals(Skim(rosa, pesos, 40, null), run.skim)
        assertEquals(41 + 7 - 1 + 2, run.doneOn)
        // The pesos leave the fund to nobody; the book has the receipt-less entry by Rosa.
        val entry = night.fundBook.entries.last()
        assertEquals(FundLine.PROJECTS to "rosa", entry.line to entry.who)
        assertFalse(entry.receipt)
        assertEquals(night.villageFund, night.fundBook.thisSeason.closing)
        assertEquals(world.players.map { it.cash }, night.players.map { it.cash })
        assertEquals(Scandal(rosa, TownProject.QUARRY_ROAD, pesos, 40, null, "carmen"), night.scandals.single())
    }

    @Test
    fun noAiSkimInCleanPoliticsButInAiOnlyAndNeverForAPlayerChief() {
        val seed = (1..400).first { fundedTonight(it).townProject!!.skim != null }
        assertNull(fundedTonight(seed, Politics.CLEAN).townProject!!.skim)
        assertNotNull(fundedTonight(seed, Politics.AI_ONLY).townProject!!.skim)
        assertNull(fundedTonight(seed, chief = me).townProject!!.skim)
    }

    @Test
    fun anAiSkimBecomesALeadForTheReporterThatNight() {
        val seed = (1..400).first { fundedTonight(it).townProject!!.skim != null }
        val w = world(chief = rosa, building = false, fund = 50_000).copy(worldSeed = seed)
        val night = w.night()
        assertNotNull(night.townProject!!.skim)
        val lead = night.scandalLead()
        assertEquals("rosa", lead.subject)
        assertEquals(1_500, lead.pesos)
    }

    // Evidence.

    private fun skimmedWithLead(): GameState = world().act(Action.SkimProject).night().with {
        it.copy(clock = Clock.at(9, 0))
    }

    @Test
    fun aScandalLeadTakesTheLedgerTheWitnessAndAPhotoAtTheHall() {
        val w = skimmedWithLead()
        val lead = w.scandalLead()
        val noted = w.act(Action.NoteEvidence(lead.id, Evidence.LEDGER), "p2")
            .act(Action.NoteEvidence(lead.id, Evidence.WITNESS, villager = "carmen"), "p2")
        assertEquals(
            Rejection.WrongWitness(lead.id, "carmen"),
            w.refused(Action.NoteEvidence(lead.id, Evidence.WITNESS, villager = "rosa"), "p2"),
        )
        val withPhoto = noted.with("p2") { it.copy(album = listOf(photo("photo-1", day = 41))) }
            .act(Action.NoteEvidence(lead.id, Evidence.PHOTO, photoId = "photo-1"), "p2")
        assertEquals(setOf(Evidence.LEDGER, Evidence.WITNESS, Evidence.PHOTO), withPhoto.scandalLead().evidence)
        assertEquals(
            Rejection.AlreadyNoted(lead.id, Evidence.PHOTO),
            withPhoto.refused(Action.NoteEvidence(lead.id, Evidence.PHOTO, photoId = "photo-1"), "p2"),
        )
    }

    @Test
    fun aPhotoIsProofOnlyAtTheHallAndAfterTheSkim() {
        val w = skimmedWithLead()
        val lead = w.scandalLead()
        fun proof(p: Photo?, id: String? = p?.id): Rejection? = w.with("p2") { it.copy(album = listOfNotNull(p)) }
            .refused(Action.NoteEvidence(lead.id, Evidence.PHOTO, photoId = id), "p2")
        assertNull(proof(photo("a", day = 41)))
        assertNull(proof(photo("a", day = 41, map = VILLAGE_MAP, place = VILLAGE_HALL_NAME)))
        assertNull(proof(photo("a", day = 40, clock = Clock.at(9, 0))), "the same day, at the skim")
        assertEquals(Rejection.NotProof("a"), proof(photo("a", day = 40, clock = Clock.at(8, 30))), "before the skim")
        assertEquals(Rejection.NotProof("a"), proof(photo("a", day = 39)))
        assertEquals(Rejection.NotProof("a"), proof(photo("a", day = 41, map = VILLAGE_MAP, place = "Plaza")))
        assertEquals(Rejection.NotProof("b"), proof(photo("a", day = 41), id = "b"))
        assertEquals(Rejection.NotProof(null), proof(null))
        // A photo isn't evidence on a good-news lead.
        val tip = w.with("p2") {
            it.copy(
                album = listOf(photo("a", day = 41)),
                reporter = it.reporter!!.copy(leads = listOf(Lead("t", LeadKind.TIP, "lita", "lita", 40, 47))),
            )
        }
        assertEquals(
            Rejection.NotProof("a"),
            tip.refused(Action.NoteEvidence("t", Evidence.PHOTO, photoId = "a"), "p2"),
        )
        // An AI Chief's night skim: any later day's photo.
        val ai = w.copy(scandals = w.scandals.map { it.copy(clock = null) })
            .with("p2") { it.copy(album = listOf(photo("a", day = 40, clock = Clock.at(23, 0)))) }
        assertEquals(
            Rejection.NotProof("a"),
            ai.refused(Action.NoteEvidence(lead.id, Evidence.PHOTO, photoId = "a"), "p2"),
        )
    }

    // The story.

    private fun GameState.noted(vararg pieces: Evidence): GameState {
        val lead = scandalLead()
        return with("p2") { player ->
            val reporter = player.reporter!!
            player.copy(
                reporter = reporter.copy(
                    leads = reporter.leads.map {
                        if (it.id ==
                            lead.id
                        ) {
                            it.copy(evidence = pieces.toSet())
                        } else {
                            it
                        }
                    },
                ),
            )
        }
    }

    @Test
    fun aScandalStoryNeedsTwoPiecesAndRunsOnPageOne() {
        val w = skimmedWithLead()
        val id = w.scandalLead().id
        assertEquals(Rejection.NotEnoughEvidence(2, 0), w.refused(Action.FileStory(id), "p2"))
        assertEquals(Rejection.NotEnoughEvidence(2, 1), w.noted(Evidence.LEDGER).refused(Action.FileStory(id), "p2"))
        // Another story already runs tomorrow: the scandal still takes page one.
        val busy = w.noted(Evidence.LEDGER, Evidence.WITNESS)
            .copy(stories = listOf(Story(42, LeadKind.TIP, "lita", "p9", Page.ONE)))
        val filed = busy.act(Action.FileStory(id, bold = true), "p2")
        val story = filed.stories.last()
        assertEquals(
            Story(
                42,
                LeadKind.SCANDAL,
                "p1",
                "p2",
                Page.ONE,
                bold = true,
                evidence = 2,
                project = TownProject.QUARRY_ROAD,
            ),
            story,
        )
        assertTrue(filed.scandalLead().done)
        val scandal = filed.scandals.single()
        assertEquals(42 to 2, scandal.storyOn to scandal.evidence)
    }

    @Test
    fun aScandalStoryPaysTwiceThePageOnePay() {
        val w = skimmedWithLead()
        assertEquals((w.storyPay(Page.ONE, 5, bold = false) * 2), w.scandalStoryPay(5, bold = false))
        assertEquals(1_500, w.scandalStoryPay(5, bold = false))
        assertEquals(1_800, w.scandalStoryPay(5, bold = true))
        val filed = w.noted(
            Evidence.LEDGER,
            Evidence.WITNESS,
            Evidence.PHOTO,
        ).act(Action.FileStory(w.scandalLead().id), "p2")
        val paid = filed.night()
        assertEquals(1_500, paid.lastNight!!.players.first { it.playerId == "p2" }.flows[MoneyFlow.STORY_PAY])
        assertEquals(6, paid.p("p2").reporter!!.credibility, "a bold fair scandal isn't weak")
    }

    @Test
    fun noraRunsAnUnfiledSkimHerselfTheMorningAfterTheLeadsLastDay() {
        val skimmed = world().act(Action.SkimProject).copy(players = world().players.filter { it.id == "p1" })
        val lastDay = skimmed.copy(date = GameDate(54))
        assertTrue(skimmed.copy(date = GameDate(53)).norasScandalStories().stories.isEmpty())
        val ran = lastDay.norasScandalStories()
        assertEquals(
            Story(55, LeadKind.SCANDAL, "p1", NORA, Page.ONE, evidence = 2, project = TownProject.QUARRY_ROAD),
            ran.stories.single(),
        )
        assertEquals(55, ran.scandals.single().storyOn)
        // Once only.
        assertEquals(1, ran.norasScandalStories().stories.size)
        // A filed one isn't run again.
        val filed = lastDay.copy(scandals = lastDay.scandals.map { it.copy(storyOn = 50, evidence = 3) })
        assertTrue(filed.norasScandalStories().stories.isEmpty())
    }

    @Test
    fun noraStoryRunsAndIsHeardInFullNights() {
        // A solo Chief with no reporter: day 54's night runs Nora's story, day 55's night holds the hearing (fair).
        val solo = world().act(Action.SkimProject).let { s -> s.copy(players = s.players.filter { it.id == "p1" }) }
            .with { it.copy(reputation = 20) }
        val beforeStory = solo.copy(date = GameDate(54), townProject = null)
        val story = beforeStory.night()
        assertEquals(NORA, story.stories.single { it.leadKind == LeadKind.SCANDAL }.by)
        val heard = story.night()
        val hearing = heard.lastNight!!.hearing!!
        assertEquals(HearingResult(me, TownProject.QUARRY_ROAD, 1_500, fine = 0, strong = false), hearing)
        assertEquals(5, heard.p().reputation)
        assertEquals(55 + 7, heard.p().scandalUntil)
        assertNotNull(heard.recall)
        val notice = heard.p().inbox.single { it.kind == NoticeKind.HEARING }
        assertEquals(listOf("p1", "QUARRY_ROAD", "1500", "0"), notice.args)
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        // A recall opened by the hearing reaches every human that night.
        assertEquals(1, heard.p().inbox.count { it.kind == NoticeKind.RECALL_OPEN })
    }

    // The hearing.

    private fun scandalRunning(official: Holder, evidence: Int, today: Int = 50): GameState {
        val w = world(chief = official).copy(date = GameDate(today), townProject = null)
        return w.copy(
            scandals = listOf(Scandal(official, TownProject.QUARRY_ROAD, 1_500, 40, null, "carmen", today, evidence)),
        )
    }

    @Test
    fun aStrongHearingClawsBackWithAFineAndDebtWhenCashIsShort() {
        val w = scandalRunning(me, evidence = 3).with { it.copy(cash = 500, reputation = 10) }
        val (after, results) = w.hearingsHeld()
        assertEquals(HearingResult(me, TownProject.QUARRY_ROAD, 1_500, fine = 750, strong = true), results.single())
        assertEquals(0, after.p().cash)
        assertEquals(w.p().debt + 1_750, after.p().debt)
        assertEquals(-2_250, after.p().flowsToday[MoneyFlow.FINE])
        assertEquals(w.villageFund + 2_250, after.villageFund)
        val entry = after.fundBook.entries.last()
        assertEquals(FundLine.FINES to 2_250L, entry.line to entry.pesos)
        assertEquals(after.villageFund, after.fundBook.thisSeason.closing)
        assertEquals(0, after.p().reputation)
        assertEquals(57, after.p().scandalUntil)
        val recall = after.recall!!
        assertEquals(Recall("p1", 50, 57), recall)
        assertTrue(after.scandals.single().heard)
        // Once.
        assertTrue(after.hearingsHeld().second.isEmpty())
    }

    @Test
    fun aFairHearingClawsNothingBackButStillCosts() {
        val w = scandalRunning(me, evidence = 2).with { it.copy(reputation = 30) }
        val (after, results) = w.hearingsHeld()
        assertEquals(HearingResult(me, TownProject.QUARRY_ROAD, 1_500, fine = 0, strong = false), results.single())
        assertEquals(w.p().cash, after.p().cash)
        assertEquals(w.villageFund, after.villageFund)
        assertEquals(15, after.p().reputation)
        assertEquals(57, after.p().scandalUntil)
        assertNotNull(after.recall)
    }

    @Test
    fun aHearingKeepsAnOpenRecallAndOpensNoneForAnExChief() {
        val open = Recall("p1", 48, 55, mapOf("p2" to false))
        assertEquals(open, scandalRunning(me, 2).copy(recall = open).hearingsHeld().first.recall)
        val exChief = scandalRunning(me, 2).copy(offices = world().offices.copy(chief = rosa))
        assertNull(exChief.hearingsHeld().first.recall)
    }

    @Test
    fun anAiOfficialPaysFromNowhereAndIsCaught() {
        val strong = scandalRunning(rosa, evidence = 3)
        val (after, _) = strong.hearingsHeld()
        assertEquals(strong.villageFund + 2_250, after.villageFund)
        assertEquals(strong.players, after.players)
        assertEquals(mapOf("rosa" to 1), after.offices.caught)
        val fair = scandalRunning(rosa, evidence = 2).copy(offices = strong.offices.copy(caught = mapOf("rosa" to 1)))
        val (twice, _) = fair.hearingsHeld()
        assertEquals(fair.villageFund, twice.villageFund)
        assertEquals(mapOf("rosa" to 2), twice.offices.caught)
        assertTrue(twice.caughtOut(rosa))
        assertFalse(after.caughtOut(rosa))
    }

    @Test
    fun anAiCaughtTwiceDoesntRunOrSitAgain() {
        val w = world(chief = rosa).copy(
            offices = world(chief = rosa).offices.copy(
                caught = mapOf(
                    "rosa" to 2,
                    "iris" to 2,
                ),
            ),
        )
        // The ballot drops them.
        assertTrue(rosa !in w.ballotFor(Seat.CHIEF))
        assertEquals(listOf(ben, dante), w.ballotFor(Seat.COUNCILOR))
        // No election: Rosa's seat goes to the top AI councilor, Iris's to a villager not caught, kept across the term.
        val next = w.withNewTerm(null).offices
        assertEquals(ben, next.chief)
        assertEquals(3, next.council.size)
        assertTrue(rosa !in next.council && iris !in next.council && ben !in next.council, "${next.council}")
        assertTrue(dante in next.council)
        assertEquals(mapOf("rosa" to 2, "iris" to 2), next.caught)
        // Once is not enough.
        val once = world(chief = rosa).copy(offices = world(chief = rosa).offices.copy(caught = mapOf("rosa" to 1)))
        assertEquals(rosa, once.withNewTerm(null).offices.chief)
    }

    @Test
    fun villagersBuyLessAtAScandalousStallForSevenDays() {
        val t = Balance.DEFAULT
        val shown = StallSales.buyerWeight(t, Tier.FAIR, regulars = 10, role = Role.FARMER)
        val scandal = StallSales.buyerWeight(t, Tier.FAIR, regulars = 10, role = Role.FARMER, scandalPercent = 80)
        assertEquals(shown * 0.8, scandal, 1e-9)
        val player = Player(id = "x", name = "X", cash = 0, scandalUntil = 57)
        assertEquals(80, player.scandalBuyerPercent(t, 50))
        assertEquals(80, player.scandalBuyerPercent(t, 57))
        assertEquals(100, player.scandalBuyerPercent(t, 58))
        assertEquals(100, player.copy(scandalUntil = null).scandalBuyerPercent(t, 50))
    }

    @Test
    fun aScandalousStallSellsLessOnTheSameDay() {
        val base = GameState.newVendor(seed = 3).let { v ->
            v.copy(
                tunables = v.tunables.copy(
                    haggling = HaggleTunables(chancePercent = 0),
                    stormTenthsPerSeason = emptyMap(),
                ),
            )
        }
        val stocked = base.copy(
            players = base.players.map {
                it.copy(inventory = Inventory.of("tomato" to 40L, on = base.date))
            },
        )
            .act(Action.StockStall("tomato", 20, Tier.FAIR), base.players.first().id)
        val id = stocked.players.first().id
        // Through the day fewer buyers come to the scandalous stall: never more sold, and fewer at some hour.
        val scandalous = stocked.copy(players = stocked.players.map { it.copy(scandalUntil = stocked.date.day) })
        val hours = (6..20).map { Clock.at(it, 0) }
        fun sold(state: GameState, at: Clock) =
            StallSales.soldBy(state, at).filter { it.playerId == id }.sumOf { it.sold }
        val normal = hours.map { sold(stocked, it) }
        val scandal = hours.map { sold(scandalous, it) }
        assertTrue(normal.zip(scandal).all { (n, s) -> s <= n } && normal != scandal, "$scandal vs $normal")
    }

    // Save.

    @Test
    fun scandalsSurviveASave() {
        val state = world().act(Action.SkimProject).with { it.copy(scandalUntil = 60) }
            .copy(offices = world().offices.copy(caught = mapOf("rosa" to 1)))
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion53SaveLoadsWithNoScandalsAndReceiptsOnEveryEntry() {
        assertEquals(92, SaveCodec.CURRENT_VERSION)
        val state = world().copy(players = world().players.map { it.copy(reporter = null) })
            .let {
                it.copy(fundBook = it.fundBook.written(FundLine.PROJECTS, 500, 40, "village", TownProject.QUARRY_ROAD))
            }
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val saved = root.getValue("state").jsonObject
        val newNumbers = setOf(
            "skimPercent", "skimDelayDays", "aiSkimChancePercent", "scandalLeadDays", "scandalFairPieces",
            "scandalStrongPieces", "scandalPayPercent", "finePercent", "scandalReputation", "scandalSalesDays",
            "scandalDemandPercent", "aiCaughtLimit",
        )
        val tunables = saved.getValue("tunables").jsonObject
        val oldTunables = tunables["drama"]?.let { d ->
            JsonObject(tunables + ("drama" to JsonObject(d.jsonObject.filterKeys { it !in newNumbers })))
        } ?: tunables
        // A version 53 book's entries have no receipt field.
        val book = saved.getValue("fundBook").jsonObject
        val oldBook = book["entries"]?.let { entries ->
            JsonObject(
                book + (
                    "entries" to JsonArray(
                        (entries as JsonArray).map {
                            JsonObject(it.jsonObject - "receipt")
                        },
                    )
                    ),
            )
        } ?: book
        val old = JsonObject(
            root + ("version" to JsonPrimitive(53)) +
                ("state" to JsonObject(saved - "scandals" + ("tunables" to oldTunables) + ("fundBook" to oldBook))),
        )
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(53, result.fromVersion)
        assertEquals(DramaTunables(incidents = IncidentLevel.OFF), result.state.tunables.drama)
        assertTrue(result.state.scandals.isEmpty())
        assertTrue(result.state.offices.caught.isEmpty())
        assertTrue(result.state.fundBook.entries.isNotEmpty() && result.state.fundBook.entries.all { it.receipt })
        assertNull(result.state.townProject!!.skim)
        assertEquals(state, result.state)
    }
}
