package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-941: the reporter in the engine: the job, leads, evidence, stories, the night's news and pay, and the save. */
class ReporterTest {
    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.with(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    private fun GameState.night(): GameState = players.fold(this) { s, p -> s.act(Action.Sleep, p.id) }

    private fun GameState.leads(id: String = "p1"): List<Lead> = p(id).reporter?.leads.orEmpty()

    /** A farmer "p1" on [day] with no plots, storms or events and no tips (unless [tip]); a reporter when [reporter]. */
    private fun world(day: Int = 40, reporter: Boolean = true, tip: Int = 0, credibility: Int = 5): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(
            date = GameDate(day),
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                economyEvents = EventFrequency.OFF,
                haggling = HaggleTunables(chancePercent = 0),
                news = NewsTunables(tipChancePercent = tip),
                government = farmer.tunables.government.copy(aiChiefBuilds = false),
            ),
        ).with { it.copy(plots = emptyList(), cash = 1_000, reporter = Reporter(credibility).takeIf { reporter }) }
    }

    private fun lead(
        id: String,
        kind: LeadKind = LeadKind.TIP,
        witness: String = "lita",
        day: Int = 39,
        expires: Int = 46,
    ) = Lead(id, kind, witness, witness, day, expires)

    private fun GameState.withLeads(vararg leads: Lead) =
        with { it.copy(reporter = it.reporter!!.copy(leads = leads.toList())) }

    @Test
    fun theDefaultsAreTheDecision() {
        val n = Balance.DEFAULT.news
        assertEquals(
            listOf(5, 10, 60, 15, 5, 7, 600, 250, 5, 50, 120, -2, 15),
            listOf(
                n.startCredibility, n.maxCredibility, n.recordHarvestKg.toInt(), n.tipChancePercent, n.maxLeads,
                n.leadDays, n.pageOnePesos.toInt(), n.insidePesos.toInt(), n.credibilityBonusPercent,
                n.maxBonusPercent, n.boldPercent, n.boldWeakCredibility, n.storyXp.toInt(),
            ),
        )
        assertNull(GameState.newFarmer(seed = 1).p().reporter)
        assertEquals(emptyList(), GameState.newFarmer(seed = 1).stories)
        assertEquals(FlowClass.FAUCET, MoneyFlow.STORY_PAY.flowClass)
    }

    // The job

    @Test
    fun takingTheJobStartsAtFiveAndAnyRoleCan() {
        listOf(GameState.newFarmer(seed = 1), GameState.newWorker(seed = 1), GameState.newFisher(seed = 1)).forEach {
            val taken = it.act(Action.TakeReporterJob())
            assertEquals(Reporter(credibility = 5), taken.p().reporter)
        }
    }

    @Test
    fun everyTakeAndQuitRefusal() {
        val s = world(reporter = false)
        assertEquals(Rejection.HumansOnly, s.with { it.copy(human = false) }.refused(Action.TakeReporterJob()))
        assertEquals(Rejection.NotHere("lita"), s.refused(Action.TakeReporterJob("lita")))
        assertEquals(Rejection.NotHere("ghost"), s.refused(Action.TakeReporterJob("ghost")))
        assertEquals(Rejection.NotAReporter, s.refused(Action.QuitReporterJob))
        val taken = s.act(Action.TakeReporterJob())
        assertEquals(Rejection.AlreadyReporter, taken.refused(Action.TakeReporterJob()))
        assertNull(taken.act(Action.QuitReporterJob).p().reporter)
    }

    @Test
    fun noraMustBeAmongThePresentVillagers() {
        assertTrue(Villagers.byId("nora")!!.present)
    }

    // Evidence

    @Test
    fun everyNoteEvidenceRefusalAndTheWitnessNote() {
        val s = world().withLeads(
            lead("a", LeadKind.TIP, "lita"),
            lead("b", LeadKind.PROJECT_STARTED, "rosa"),
            lead("done").copy(done = true),
            lead("old", expires = 39),
        )
        assertEquals(
            Rejection.NotAReporter,
            world(reporter = false).refused(Action.NoteEvidence("a", Evidence.WITNESS)),
        )
        listOf("done", "old", "nothing").forEach {
            assertEquals(Rejection.NoSuchLead(it), s.refused(Action.NoteEvidence(it, Evidence.WITNESS, "lita")), it)
        }
        assertEquals(Rejection.WrongWitness("a", "lita"), s.refused(Action.NoteEvidence("a", Evidence.WITNESS, "ben")))
        assertEquals(Rejection.WrongWitness("a", "lita"), s.refused(Action.NoteEvidence("a", Evidence.WITNESS)))
        assertEquals(Rejection.NotALedgerLead("a"), s.refused(Action.NoteEvidence("a", Evidence.LEDGER)))
        val noted = s.act(Action.NoteEvidence("a", Evidence.WITNESS, "lita"))
        assertEquals(setOf(Evidence.WITNESS), noted.leads().first { it.id == "a" }.evidence)
        assertEquals(
            Rejection.AlreadyNoted("a", Evidence.WITNESS),
            noted.refused(Action.NoteEvidence("a", Evidence.WITNESS, "lita")),
        )
        val ledger = noted.act(Action.NoteEvidence("b", Evidence.LEDGER))
        assertEquals(
            Rejection.AlreadyNoted("b", Evidence.LEDGER),
            ledger.refused(Action.NoteEvidence("b", Evidence.LEDGER)),
        )
        // Both pieces on a project lead.
        val both = ledger.act(Action.NoteEvidence("b", Evidence.WITNESS, "rosa"))
        assertEquals(setOf(Evidence.LEDGER, Evidence.WITNESS), both.leads().first { it.id == "b" }.evidence)
        // The last day still counts; the day after, the lead is gone.
        assertNull(
            s.with {
                it.copy()
            }.copy(date = GameDate(46)).refused(Action.NoteEvidence("a", Evidence.WITNESS, "lita")),
        )
        assertEquals(
            Rejection.NoSuchLead("a"),
            s.copy(date = GameDate(47)).refused(Action.NoteEvidence("a", Evidence.WITNESS, "lita")),
        )
    }

    // Filing

    @Test
    fun everyFileStoryRefusalAndNothingCharged() {
        val s = world().withLeads(lead("a"), lead("b", witness = "ben"))
        assertEquals(Rejection.NotAReporter, world(reporter = false).refused(Action.FileStory("a")))
        assertEquals(Rejection.NotHere("lita"), s.refused(Action.FileStory("a", villager = "lita")))
        assertEquals(Rejection.NoSuchLead("zzz"), s.refused(Action.FileStory("zzz")))
        assertEquals(Rejection.NotEnoughEvidence(1, 0), s.refused(Action.FileStory("a")))
        val refused = reduce(s, PlayerAction("p1", Action.FileStory("a")))
        assertEquals(s, refused.state)
        val noted = s.act(
            Action.NoteEvidence("a", Evidence.WITNESS, "lita"),
        ).act(Action.NoteEvidence("b", Evidence.WITNESS, "ben"))
        val filed = noted.act(Action.FileStory("a"))
        assertEquals(Rejection.StoryToday, filed.refused(Action.FileStory("b")))
        assertEquals(Rejection.NoSuchLead("a"), filed.refused(Action.FileStory("a")))
        // Tomorrow another one can be filed.
        assertNull(filed.copy(date = GameDate(41)).refused(Action.FileStory("b")))
    }

    @Test
    fun theFirstStoryForADayIsPageOneAndTheNextInside() {
        val s = world().copy(players = world().players + world().p().copy(id = "p2", name = "Two"))
            .withLeads(lead("a")).with("p2") { it.copy(reporter = Reporter(5, listOf(lead("a")))) }
            .with {
                it.copy(
                    reporter = it.reporter!!.copy(
                        leads = it.reporter!!.leads.map { l ->
                            l.copy(evidence = setOf(Evidence.WITNESS))
                        },
                    ),
                )
            }
            .with("p2") {
                it.copy(
                    reporter = it.reporter!!.copy(
                        leads = it.reporter!!.leads.map { l ->
                            l.copy(evidence = setOf(Evidence.WITNESS))
                        },
                    ),
                )
            }
        val first = s.act(Action.FileStory("a", bold = true))
        assertEquals(
            Story(41, LeadKind.TIP, "lita", "p1", Page.ONE, bold = true, evidence = 1),
            first.stories.single(),
        )
        assertTrue(first.leads().single().done)
        assertEquals(40, first.p().reporter!!.storyToday)
        val second = first.act(Action.FileStory("a"), "p2")
        assertEquals(listOf(Page.ONE, Page.INSIDE), second.stories.map { it.page })
        assertEquals(listOf("p1", "p2"), second.stories.map { it.by })
    }

    // The night's leads

    @Test
    fun aProjectStartingAndFinishingBecomeLeadsWithRosaAsWitness() {
        val s = world().copy(
            tunables = world().tunables.copy(government = world().tunables.government.copy(aiChiefBuilds = true)),
        )
        val started = s.night()
        assertEquals(
            listOf(Lead("lead-1", LeadKind.PROJECT_STARTED, "QUARRY_ROAD", "rosa", 40, 47)),
            started.leads(),
        )
        // Built tonight: the finished lead, then (the AI Chief on) the next project's start.
        val running = s.copy(
            townProject = ProjectRun(
                TownProject.QUARRY_ROAD,
                funded = 15_000,
                startedOn = 30,
                buildingFrom = 31,
                doneOn = 40,
            ),
        )
        val done = running.night()
        assertEquals(
            listOf(LeadKind.PROJECT_FINISHED to "QUARRY_ROAD"),
            done.leads().map { it.kind to it.subject }.take(1),
        )
        assertEquals("rosa", done.leads().first().witness)
    }

    @Test
    fun aRecordHarvestBecomesALeadWithPilar() {
        val s = world().with { it.copy(tally = it.tally.copy(harvestedKg = 60)) }
        val night = s.night()
        assertEquals(
            listOf(Lead("lead-1", LeadKind.RECORD_HARVEST, "p1", "pilar", 40, 47)),
            night.leads(),
        )
        assertEquals(60, night.p().harvestMark)
        // 59 kg is not a record; the mark means the next day starts from 60.
        assertEquals(emptyList(), world().with { it.copy(tally = it.tally.copy(harvestedKg = 59)) }.night().leads())
        val next = night.with { it.copy(tally = it.tally.copy(harvestedKg = 100)) }.night()
        assertEquals(1, next.leads().size)
        assertEquals(
            listOf(LeadKind.RECORD_HARVEST),
            night.with { it.copy(tally = it.tally.copy(harvestedKg = 119)) }.night().leads().map { it.kind },
        )
    }

    @Test
    fun aWeddingHeldTodayBecomesALeadWithPilar() {
        val s = world().with { it.copy(spouse = Spouse("ivy", GameDate(40), RingTier.SIMPLE)) }
        assertEquals(
            listOf(Lead("lead-1", LeadKind.WEDDING, "p1", "pilar", 40, 47)),
            s.night().leads(),
        )
        assertEquals(
            emptyList(),
            s.with {
                it.copy(spouse = Spouse("ivy", GameDate(30), RingTier.SIMPLE))
            }.night().leads(),
        )
    }

    @Test
    fun aJudgedContestsWinnerBecomesALeadWithTheOrganiser() {
        val fair = GameDate(10)
        val s = world(day = 10).with { it.copy(clock = Clock.at(12, 0)) }
            .copy(contestEntries = listOf(ContestEntry("p1", 80, Clock.at(12, 0))))
        val night = s.night()
        assertEquals(
            listOf(Lead("lead-1", LeadKind.CONTEST_WINNER, "p1", "rudy", fair.day, fair.day + 7)),
            night.leads(),
        )
        // No contest judged, no lead.
        assertEquals(emptyList(), world(day = 10).night().leads())
    }

    @Test
    fun aTipIsRolledFromItsOwnStreamAndFixedForASeed() {
        val s = world(tip = 100)
        val tipped = s.night()
        val lead = tipped.leads().single()
        assertEquals(LeadKind.TIP, lead.kind)
        assertEquals(lead.subject, lead.witness)
        assertTrue(Villagers.byId(lead.subject)!!.present)
        // The same roll again, and as the stream says it.
        assertEquals(tipped.leads(), s.night().leads())
        val random = SeededRandom(s.newsSeed(40, "p1"))
        random.nextInt(0, 100)
        val present = Villagers.ALL.filter { it.present }
        assertEquals(present[random.nextInt(0, present.size)].id, lead.subject)
        // 0% never tips, and the shared stream is left alone.
        assertEquals(emptyList(), world(tip = 0).night().leads())
        assertEquals(s.rngState, s.newsWritten(null).rngState)
        // At the default 15% the days that tip are the ones the stream picks: pinned for the world seed.
        val day = world(tip = 15)
        val tipDays = (1..200).filter { d ->
            val g = day.copy(date = GameDate(d))
            g.newsWritten(null).leads().isNotEmpty()
        }
        val expected = (1..200).filter { d -> SeededRandom(day.newsSeed(d, "p1")).nextInt(0, 100) < 15 }
        assertEquals(expected, tipDays)
        assertTrue(tipDays.size in 15..45, "about 15% of 200: ${tipDays.size}")
    }

    @Test
    fun atMostFiveOpenLeadsTheOldestDropped() {
        var s = world(tip = 100)
        (40..46).forEach { d -> s = s.copy(date = GameDate(d)).newsWritten(null) }
        assertEquals(listOf("lead-3", "lead-4", "lead-5", "lead-6", "lead-7"), s.leads().map { it.id })
        // A filed lead doesn't count as open.
        val filed = s.withLeads(*s.leads().toTypedArray()).with { p ->
            p.copy(
                reporter = p.reporter!!.copy(
                    leads = p.reporter!!.leads.mapIndexed { i, l ->
                        if (i <
                            2
                        ) {
                            l.copy(done = true)
                        } else {
                            l
                        }
                    },
                ),
            )
        }
        val more = filed.copy(date = GameDate(47)).newsWritten(null).copy(date = GameDate(48)).newsWritten(null)
        assertEquals(7, more.leads().size)
        assertEquals(5, more.leads().count { !it.done })
    }

    @Test
    fun aLeadLastsSevenDaysAfterItsEvent() {
        val s = world(tip = 100).newsWritten(null)
        val lead = s.leads().single()
        assertEquals(40, lead.day)
        assertEquals(47, lead.expires)
        val off = s.with { it.copy(reporter = it.reporter!!.copy()) }
        // Night 46: kept (it can still be filed on 47); night 47: dropped.
        val n = world(tip = 0).copy(players = listOf(off.p()))
        assertEquals(1, n.copy(date = GameDate(46)).newsWritten(null).leads().size)
        assertEquals(0, n.copy(date = GameDate(47)).newsWritten(null).leads().size)
    }

    @Test
    fun nobodyButAReporterGetsLeadsAndNothingElseMoves() {
        val busy = world(reporter = false, tip = 100).with { it.copy(tally = it.tally.copy(harvestedKg = 500)) }
        val after = busy.newsWritten(null)
        assertNull(after.p().reporter)
        assertEquals(busy.with { it.copy(harvestMark = 500) }, after)
        assertEquals(emptyList(), busy.stories)
    }

    // The pay

    @Test
    fun aStoryPaysByPageCredibilityAndBold() {
        fun pay(page: Page, credibility: Int, bold: Boolean = false) = world().storyPay(page, credibility, bold)
        assertEquals(600, pay(Page.ONE, 0))
        assertEquals(750, pay(Page.ONE, 5))
        assertEquals(900, pay(Page.ONE, 10))
        assertEquals(250, pay(Page.INSIDE, 0))
        assertEquals(313, pay(Page.INSIDE, 5)) // 312.5 rounds half up
        assertEquals(375, pay(Page.INSIDE, 10))
        assertEquals(900, pay(Page.ONE, 5, bold = true)) // 600 x 125% x 120%
        assertEquals(720, pay(Page.ONE, 0, bold = true))
        assertEquals(1_080, pay(Page.ONE, 10, bold = true))
        // Prices inflate like every other: the base first.
        val dear = world().copy(priceIndexPermille = 1_100)
        assertEquals(660, dear.storyBasePay(Page.ONE))
        assertEquals(990, dear.storyPay(Page.ONE, 10, false))
    }

    private fun GameState.filedOn(id: String = "p1", bold: Boolean = false, pieces: Int = 1): GameState {
        val evidence = listOf(Evidence.WITNESS, Evidence.LEDGER).take(pieces).toSet()
        return withLeads(lead("a", LeadKind.PROJECT_STARTED, "rosa").copy(subject = "QUARRY_ROAD", evidence = evidence))
            .act(Action.FileStory("a", bold = bold), id)
    }

    @Test
    fun theNightPaysTheStoryAndAddsTheXpAndANotice() {
        val filed = world().filedOn()
        val cash = filed.p().cash
        val xp = filed.p().skillMilliXp[Skill.PUBLIC_SERVICE] ?: 0L
        val after = filed.night()
        assertEquals(750, after.lastNight!!.players.single().flows[MoneyFlow.STORY_PAY])
        assertTrue(after.p().cash >= cash + 750 - 1_000, "cash ${after.p().cash}")
        assertEquals(15_000L, (after.p().skillMilliXp[Skill.PUBLIC_SERVICE] ?: 0L) - xp)
        assertEquals(6, after.p().reporter!!.credibility)
        assertEquals(750, after.stories.single().pesos)
        val notice = after.p().inbox.single { it.kind == NoticeKind.STORY_RUNS }
        assertEquals(NoticeFrom.DAILY, notice.from)
        assertEquals(41, notice.day)
        assertEquals(listOf("PROJECT_STARTED", "QUARRY_ROAD", "ONE", "750"), notice.args)
        // Not paid twice.
        assertEquals(1, after.night().p().inbox.count { it.kind == NoticeKind.STORY_RUNS })
        assertEquals(6, after.night().p().reporter!!.credibility)
    }

    @Test
    fun theNightsPayGoesToDebtFirst() {
        val filed = world().filedOn().with { it.copy(cash = 0, debt = 300) }
        val paid = filed.storiesPaid().first.p()
        assertEquals(0, paid.debt)
        assertEquals(450, paid.cash)
    }

    @Test
    fun credibilityRisesToTenAndStops() {
        val a = world(credibility = 9).filedOn().night()
        assertEquals(10, a.p().reporter!!.credibility)
        val b = world(credibility = 10).filedOn().night()
        assertEquals(10, b.p().reporter!!.credibility)
        assertEquals(900, b.stories.single().pesos)
    }

    @Test
    fun aBoldStoryWithOnePieceIsPaidButCostsTwoCredibility() {
        val weak = world().filedOn(bold = true, pieces = 1).night()
        assertEquals(900, weak.stories.single().pesos)
        assertEquals(3, weak.p().reporter!!.credibility)
        val strong = world().filedOn(bold = true, pieces = 2).night()
        assertEquals(900, strong.stories.single().pesos)
        assertEquals(6, strong.p().reporter!!.credibility)
        assertEquals(0, world(credibility = 1).filedOn(bold = true, pieces = 1).night().p().reporter!!.credibility)
    }

    @Test
    fun aStoryFiledTodayRunsTomorrowAndOnlyTheLastSevenDaysAreKept() {
        val filed = world().filedOn()
        assertEquals(41, filed.stories.single().day)
        val old = (1..9).map { Story(30 + it, LeadKind.TIP, "lita", "p2", Page.ONE) }
        val kept = filed.copy(stories = old).with { it.copy(reporter = it.reporter!!.copy(storyToday = null)) }
            .withLeads(lead("b").copy(evidence = setOf(Evidence.WITNESS))).act(Action.FileStory("b"))
        assertEquals(listOf(35, 36, 37, 38, 39, 41), kept.stories.map { it.day })
        assertTrue(kept.stories.all { it.day > 41 - 7 })
    }

    @Test
    fun aFilerWhoQuitIsStillPaidWithoutABonus() {
        val quit = world().filedOn().act(Action.QuitReporterJob)
        val night = quit.night()
        assertEquals(600, night.stories.single().pesos)
        assertNull(night.p().reporter)
    }

    // Brains and the save

    @Test
    fun aBrainsNightNeverTouchesTheReporterOrTheStream() {
        val s = GameState.newSolo(seed = 3, role = Role.FARMER)
        assertTrue(s.players.none { it.reporter != null })
        val rng = s.rngState
        val after = s.newsWritten(null)
        assertEquals(rng, after.rngState)
        assertEquals(s.stories, after.stories)
        assertTrue(after.players.none { it.reporter != null })
    }

    @Test
    fun aVersion45SaveLoadsWithNobodyAReporter() {
        assertEquals(52, SaveCodec.CURRENT_VERSION)
        val state = world(reporter = false).with { it.copy(tally = it.tally.copy(harvestedKg = 80)) }
        val text = SaveCodec.encode(state)
            .replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":45")
            .replace(",\"harvestMark\":0", "")
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(45, result.fromVersion)
        assertNull(result.state.p().reporter)
        assertEquals(emptyList(), result.state.stories)
        assertEquals(NewsTunables(tipChancePercent = 0), result.state.tunables.news)
        // The mark starts at the harvest so far: only a day's own kg count.
        assertEquals(80, result.state.p().harvestMark)
        assertEquals(state.with { it.copy(harvestMark = 80) }, result.state)
        // A reporter with a story survives a round trip.
        val filed = world().filedOn()
        assertEquals(DecodeResult.Ok(filed, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(filed)))
        assertNotNull(filed.stories.firstOrNull())
    }
}
