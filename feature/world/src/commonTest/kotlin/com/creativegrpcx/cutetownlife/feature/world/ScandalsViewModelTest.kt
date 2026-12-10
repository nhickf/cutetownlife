package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Evidence
import com.creativegrpcx.cutetownlife.core.sim.FundBook
import com.creativegrpcx.cutetownlife.core.sim.FundEntry
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.FundSeason
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Lead
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.NORA
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Page
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.ProjectRun
import com.creativegrpcx.cutetownlife.core.sim.Reporter
import com.creativegrpcx.cutetownlife.core.sim.Scandal
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.Skim
import com.creativegrpcx.cutetownlife.core.sim.Story
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.scandalStoryPay
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakePhotoRepository
import com.creativegrpcx.cutetownlife.core.ui.HEARING_TONIGHT
import com.creativegrpcx.cutetownlife.core.ui.KEEP_IT_CLEAN
import com.creativegrpcx.cutetownlife.core.ui.NORA_BYLINE
import com.creativegrpcx.cutetownlife.core.ui.NO_RECEIPT
import com.creativegrpcx.cutetownlife.core.ui.PROJECT_FUNDS_ROW
import com.creativegrpcx.cutetownlife.core.ui.USE_AS_EVIDENCE
import com.creativegrpcx.cutetownlife.core.ui.WONT_RUN_AGAIN
import com.creativegrpcx.cutetownlife.core.ui.hearingFairToast
import com.creativegrpcx.cutetownlife.core.ui.hearingPaidToast
import com.creativegrpcx.cutetownlife.core.ui.newsFacts
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.scandalEvidenceLine
import com.creativegrpcx.cutetownlife.core.ui.scandalEvidenceToast
import com.creativegrpcx.cutetownlife.core.ui.scandalSalesToast
import com.creativegrpcx.cutetownlife.core.ui.skimButton
import com.creativegrpcx.cutetownlife.core.ui.skimCardLines
import com.creativegrpcx.cutetownlife.core.ui.skimToast
import com.creativegrpcx.cutetownlife.core.ui.storyBody
import com.creativegrpcx.cutetownlife.core.ui.storyHeadline
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * Scandals on screen (CTL-961, D-1404): the skim card on the Chief's desk, the Notebook's scandal lead, noting evidence
 * (witness, ledger, photo), the paper's scandal story, the hearing and People's "Won't run again".
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScandalsViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)
    private val files = FakePhotoRepository()

    @BeforeTest
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = HallPlaceMaps, photos = files)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    /** TestMaps whose village also holds the "Village Hall" place at (0, 32) 64 x 48 (the hall's own room isn't walkable). */
    private object HallPlaceMaps : WorldResources {
        override suspend fun read(path: String): ByteArray {
            val bytes = TestMaps.read(path)
            if (path != "files/maps/village-v1.tmj") return bytes
            val places = """{"type":"objectgroup","name":"places","objects":["""
            return bytes.decodeToString()
                .replace(places, places + """{"id":69,"name":"Village Hall","x":0,"y":32,"width":64,"height":48},""")
                .encodeToByteArray()
        }
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state
    private val today get() = engine.date.day
    private val road = TownProject.QUARRY_ROAD

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    /** A Chief at 10:00 (the Hall is open) with ₱20,000 in the Fund and the road being built (skim ₱1,500). */
    private fun aChiefBuildingTheRoad(skim: Skim? = null) {
        val id = player.id
        fake.update {
            it.copy(
                villageFund = 20_000,
                offices = it.offices.copy(chief = Holder.Player(id)),
                townProject = ProjectRun(road, 15_000, startedOn = 1, buildingFrom = 2, doneOn = 8, skim = skim),
            )
        }
        human { it.copy(clock = Clock.at(10, 0), stamina = 500, office = Office(Seat.CHIEF, 112)) }
    }

    private fun politics(politics: Politics) = fake.update {
        it.copy(tunables = it.tunables.copy(drama = it.tunables.drama.copy(politics = politics)))
    }

    private fun WorldViewModel.openDesk(): ChiefDeskUi {
        onAction(WorldAction.Moved(Tile(11, 0)))
        onAction(WorldAction.Moved(Tile(6, 2)))
        onAction(WorldAction.OpenChiefDesk)
        return assertNotNull(ui.chiefDesk)
    }

    // ---- The skim card -------------------------------------------------------------------------------------

    @Test
    fun theProjectFundsRowShowsWhileBuildingInDrama() = runTest {
        aChiefBuildingTheRoad()
        val desk = world().openDesk()
        val row = desk.rows.first { it.page == DeskPage.Skim }
        assertEquals(PROJECT_FUNDS_ROW, row.title)
        assertEquals("Road repair", row.value)
    }

    @Test
    fun noRowInCleanOrAiOnlyNorOnceSkimmedNorWhileFunding() = runTest {
        aChiefBuildingTheRoad()
        politics(Politics.CLEAN)
        val world = world()
        assertTrue(world.openDesk().rows.none { it.page == DeskPage.Skim }, "Clean")
        politics(Politics.AI_ONLY)
        assertTrue(assertNotNull(world.ui.chiefDesk).rows.none { it.page == DeskPage.Skim }, "AI only")
        politics(Politics.DRAMA)
        assertTrue(assertNotNull(world.ui.chiefDesk).rows.any { it.page == DeskPage.Skim })
        aChiefBuildingTheRoad(skim = Skim(Holder.Player(player.id), 1_500, today, Clock.at(10, 0)))
        assertTrue(assertNotNull(world.ui.chiefDesk).rows.none { it.page == DeskPage.Skim }, "skimmed")
        fake.update { it.copy(townProject = it.townProject?.copy(buildingFrom = null, doneOn = null, skim = null)) }
        assertTrue(assertNotNull(world.ui.chiefDesk).rows.none { it.page == DeskPage.Skim }, "still funding")
    }

    @Test
    fun theRowIsNotForAVillagerChief() = runTest {
        aChiefBuildingTheRoad()
        val world = world()
        world.openDesk()
        fake.update { it.copy(offices = it.offices.copy(chief = Holder.Villager("rosa"))) }
        assertNull(world.ui.chiefDesk?.rows?.firstOrNull { it.page == DeskPage.Skim })
        assertFalse(world.ui.chiefDeskButton)
    }

    @Test
    fun theSkimCardOffersKeepItCleanFirstAndSkim() = runTest {
        aChiefBuildingTheRoad()
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskSkim)
        val card = assertNotNull(world.ui.chiefDesk?.skim)
        assertEquals(skimCardLines(road, 1_500, engine.tunables.drama), card.lines)
        assertEquals(KEEP_IT_CLEAN, card.keep.label)
        assertTrue(card.keep.enabled)
        assertEquals(skimButton(1_500), card.skim.label)
        assertTrue(card.skim.enabled)
    }

    @Test
    fun keepItCleanSendsNothingAndClosesTheCard() = runTest {
        aChiefBuildingTheRoad()
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskSkim)
        game.sent.clear()
        world.onAction(WorldAction.ChiefDeskBack)
        assertTrue(game.sent.isEmpty())
        assertEquals(DeskPage.Home, world.ui.chiefDesk?.page)
        assertNull(world.ui.chiefDesk?.skim)
        assertNull(engine.townProject?.skim)
    }

    @Test
    fun skimSendsSkimProjectPaysAndToasts() = runTest {
        aChiefBuildingTheRoad()
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskSkim)
        val before = player.cash
        game.sent.clear()
        world.onAction(WorldAction.SkimProject)
        assertEquals(listOf<Action>(Action.SkimProject), game.sent)
        assertEquals(before + 1_500, player.cash)
        assertNotNull(engine.townProject?.skim)
        assertEquals(skimToast(1_500), world.ui.toast?.message)
        assertEquals(DeskPage.Home, world.ui.chiefDesk?.page)
        assertTrue(world.ui.chiefDesk!!.rows.none { it.page == DeskPage.Skim }, "the row goes once skimmed")
        assertTrue(engine.scandals.any { it.project == road && it.pesos == 1_500L })
    }

    @Test
    fun aClosedHallDisablesSkimWithTheReason() = runTest {
        aChiefBuildingTheRoad()
        val world = world()
        world.openDesk()
        human { it.copy(clock = Clock.at(20, 0)) }
        world.onAction(WorldAction.OpenDeskSkim)
        val skim = assertNotNull(world.ui.chiefDesk?.skim).skim
        assertFalse(skim.enabled)
        assertTrue(assertNotNull(skim.why).startsWith("Hall open"), "${skim.why}")
        game.sent.clear()
        world.onAction(WorldAction.SkimProject)
        assertTrue(game.sent.isEmpty(), "a Disabled button sends nothing")
        assertEquals(skim.why, world.ui.toast?.message)
    }

    // ---- The Notebook and the builder -------------------------------------------------------------------------

    private fun scandalLead(
        number: Int = 1,
        witness: String = "pilar",
        evidence: Set<Evidence> = emptySet(),
        pesos: Long = 1_500,
    ) = Lead("lead-$number", LeadKind.SCANDAL, player.id, witness, today, today + 14, evidence, false, road, pesos)

    private fun reporter(vararg leads: Lead, credibility: Int = 5) = human {
        it.copy(reporter = Reporter(credibility, leads.toList(), null, leads.size + 1))
    }

    private fun skimmed(day: Int = today - 1, clock: Clock? = Clock.at(9, 0), storyOn: Int? = null, evidence: Int = 0) =
        fake.update {
            it.copy(
                scandals = listOf(
                    Scandal(Holder.Player(player.id), road, 1_500, day, clock, "carmen", storyOn, evidence),
                ),
            )
        }

    @Test
    fun aScandalLeadShowsThreeChipsAndTheEvidenceLine() = runTest {
        skimmed()
        reporter(scandalLead(evidence = setOf(Evidence.LEDGER)))
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Notebook))
        val lead = (world.ui.phone as PhoneSheet.NotebookApp).notebook.leads.single()
        assertEquals(listOf("Ledger ✓", "Witness", "Photo"), lead.chips.map { it.label })
        assertEquals(listOf(Evidence.LEDGER, Evidence.WITNESS, Evidence.PHOTO), lead.chips.map { it.evidence })
        assertEquals(scandalEvidenceLine(engine.tunables.drama), lead.note)
        assertEquals("2 of 3 for a fair story, 3 for a strong one.", lead.note)
        assertTrue(lead.line.contains("road repair"), lead.line)
    }

    @Test
    fun otherLeadsHaveNoNote() = runTest {
        reporter(Lead("lead-1", LeadKind.RECORD_HARVEST, player.id, "pilar", today, today + 3))
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Notebook))
        val lead = (world.ui.phone as PhoneSheet.NotebookApp).notebook.leads.single()
        assertNull(lead.note)
        assertEquals(listOf("Witness"), lead.chips.map { it.label })
    }

    @Test
    fun theBuilderPaysAScandalOnPageOneEvenWithAStoryTomorrow() = runTest {
        skimmed()
        reporter(scandalLead(evidence = setOf(Evidence.LEDGER, Evidence.WITNESS)), credibility = 6)
        fake.update {
            it.copy(stories = listOf(Story(today + 1, LeadKind.WEDDING, player.id, player.id, Page.ONE)))
        }
        val builder = assertNotNull(world().storyBuilderOf())
        assertEquals("Pays ${pesos(engine.scandalStoryPay(6, false))}", builder.pay)
        assertEquals("Runs on page one tomorrow", builder.where)
        assertEquals(scandalEvidenceLine(engine.tunables.drama), builder.leads.single().note)
    }

    private fun WorldViewModel.storyBuilderOf(): StoryBuilderUi {
        // The builder opens from Nora's box; the pure function is the screen's source.
        return assertNotNull(engine.storyBuilder(player, StoryVisit()))
    }

    // ---- Noting evidence -------------------------------------------------------------------------------------

    @Test
    fun noteItOnAWitnessOfAScandalToastsTheScandalWords() = runTest {
        skimmed()
        reporter(scandalLead(witness = "pilar"))
        fake.act(Action.Wait(3 * 60 - player.clock.minutes))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        world.onAction(WorldAction.Use)
        assertEquals("pilar", world.ui.talk?.villagerId)
        assertEquals("Note it", world.ui.talk?.noteIt)
        game.sent.clear()
        world.onAction(WorldAction.NoteWitness)
        assertEquals(listOf<Action>(Action.NoteEvidence("lead-1", Evidence.WITNESS, "pilar")), game.sent)
        assertEquals(scandalEvidenceToast(Evidence.WITNESS, 1, engine.tunables.drama), world.ui.toast?.message)
        val facts = newsFacts(LeadKind.SCANDAL, player.id, { player.name }, 0, road, 1_500)
        assertEquals(
            com.creativegrpcx.cutetownlife.core.ui.witnessLine(LeadKind.SCANDAL, "pilar", facts),
            world.ui.talk?.line,
        )
    }

    private fun aSkimBook() = fake.update {
        val now = FundSeason(firstDay = 1, opening = 20_000, lines = mapOf(FundLine.PROJECTS to 1_500))
        val entries = listOf(
            FundEntry(1, FundLine.PROJECTS, 1_500, FundBook.VILLAGE, road),
            FundEntry(1, FundLine.PROJECTS, 1_500, player.id, road, receipt = false),
        )
        it.copy(fundBook = FundBook(now, null, entries), villageFund = now.closing)
    }

    private fun TestScope.atTheBoard(): WorldViewModel {
        val world = world()
        world.onAction(WorldAction.Moved(Tile(11, 0)))
        world.onAction(WorldAction.Moved(Tile(6, 2)))
        world.onAction(WorldAction.OpenFundBoard)
        world.onAction(WorldAction.SelectFundLine(FundLine.PROJECTS))
        return world
    }

    @Test
    fun theFundBoardTagsASkimWithNoReceiptAndNotesTheLedger() = runTest {
        aSkimBook()
        skimmed()
        reporter(
            Lead("lead-1", LeadKind.PROJECT_STARTED, road.name, "rosa", today, today + 3, project = null),
            scandalLead(2),
        )
        val world = atTheBoard()
        val open = assertNotNull(world.ui.fundBoard?.open)
        assertEquals(2, open.entries.size)
        assertEquals(1, open.entries.count { it.endsWith(NO_RECEIPT) }, "${open.entries}")
        assertEquals("Note it", open.noteIt)

        game.sent.clear()
        world.onAction(WorldAction.NoteLedger)
        assertEquals(
            listOf<Action>(Action.NoteEvidence("lead-2", Evidence.LEDGER, null)),
            game.sent,
            "the scandal lead of the skimmed project first",
        )
        assertEquals(scandalEvidenceToast(Evidence.LEDGER, 1, engine.tunables.drama), world.ui.toast?.message)
    }

    // ---- Photo mode ----------------------------------------------------------------------------------------

    /** A shot whose middle is in the Village Hall place ([hall]) or on the plaza. */
    private fun TestScope.shotIn(hall: Boolean): WorldViewModel {
        val world = world()
        world.onAction(WorldAction.OpenPhotoMode)
        val shot = if (hall) PixelRect(0, 32, 64, 48) else PixelRect(96, 56, 64, 32)
        world.onAction(WorldAction.Shutter(shot, byteArrayOf(1, 2, 3)))
        return world
    }

    @Test
    fun aShotAtTheHallAfterTheSkimOffersUseAsEvidence() = runTest {
        skimmed()
        reporter(scandalLead())
        val world = shotIn(hall = true)
        val card = assertNotNull(world.ui.photo?.card)
        assertTrue(card.saved, card.line)
        assertEquals("lead-1", card.evidence)
        assertEquals("Village Hall", player.album.single().place)

        game.sent.clear()
        world.onAction(WorldAction.UsePhotoAsEvidence)
        assertEquals(
            listOf<Action>(Action.NoteEvidence("lead-1", Evidence.PHOTO, null, player.album.single().id)),
            game.sent,
        )
        assertEquals(scandalEvidenceToast(Evidence.PHOTO, 1, engine.tunables.drama), world.ui.toast?.message)
        assertNull(world.ui.photo?.card?.evidence, "the button goes")
        assertTrue(Evidence.PHOTO in player.reporter!!.leads.single().evidence)
        // The card still shows the saved photo.
        assertTrue(world.ui.photo!!.card!!.saved)
    }

    @Test
    fun aShotElsewhereOrBeforeTheSkimOrByANonReporterDoesNot() = runTest {
        skimmed()
        reporter(scandalLead())
        assertNull(shotIn(hall = false).ui.photo?.card?.evidence, "the plaza proves nothing")
        // The skim at 09:00 today, a shot in the Hall today before it: no proof.
        skimmed(day = today, clock = Clock.at(23, 0))
        assertNull(shotIn(hall = true).ui.photo?.card?.evidence, "taken before the skim")
        skimmed()
        human { it.copy(reporter = null) }
        assertNull(shotIn(hall = true).ui.photo?.card?.evidence, "no reporter job")
    }

    @Test
    fun usePhotoAsEvidenceIsOneWithoutAProvingShotAndPassesPhotoMode() = runTest {
        skimmed()
        reporter(scandalLead())
        val world = shotIn(hall = false)
        game.sent.clear()
        world.onAction(WorldAction.UsePhotoAsEvidence)
        assertTrue(game.sent.isEmpty())
    }

    @Test
    fun theCardsEqualityCountsTheEvidenceButton() {
        val a = PhotoCardUi("photo-1", byteArrayOf(1), "Saved", "lead-1")
        assertEquals(a, PhotoCardUi("photo-1", byteArrayOf(1), "Saved", "lead-1"))
        assertEquals(a.hashCode(), PhotoCardUi("photo-1", byteArrayOf(1), "Saved", "lead-1").hashCode())
        assertTrue(a != a.withEvidence(null))
        assertEquals(USE_AS_EVIDENCE, "Use as evidence")
    }

    // ---- The paper -----------------------------------------------------------------------------------------

    private fun theStoryRuns(by: String, evidence: Int) {
        skimmed(storyOn = today, evidence = evidence)
        fake.update {
            it.copy(
                stories = listOf(
                    Story(today, LeadKind.SCANDAL, player.id, by, Page.ONE, evidence = evidence, project = road),
                ),
            )
        }
    }

    private fun TestScope.thePaper(): List<PaperStoryUi> {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        return (world.ui.phone as PhoneSheet.Paper).paper.stories
    }

    @Test
    fun aStrongScandalStoryNamesTheOfficialAndTheMoney() = runTest {
        theStoryRuns(by = NORA, evidence = 3)
        val story = thePaper().single()
        val facts = newsFacts(LeadKind.SCANDAL, player.id, { player.name }, 0, road, 1_500)
        assertEquals(storyHeadline(LeadKind.SCANDAL, false, facts, player.id, strong = true), story.headline)
        assertEquals(storyBody(LeadKind.SCANDAL, facts, strong = true), story.body)
        assertTrue(story.headline.contains("skimmed") && story.headline.contains("₱1,500"), story.headline)
        assertEquals(NORA_BYLINE, story.byline)
        assertEquals("Page one", story.section)
    }

    @Test
    fun aFairScandalStoryAsksQuestionsAndAReportersBylineIsTheirs() = runTest {
        theStoryRuns(by = player.id, evidence = 2)
        val story = thePaper().single()
        assertTrue(story.headline.startsWith("Questions over"), story.headline)
        assertEquals("By ${player.name}", story.byline)
    }

    // ---- The morning toast and the hearing -------------------------------------------------------------------

    @Test
    fun theMorningTheStoryRunsToastsHearingTonightAfterTheCards() = runTest {
        skimmed(storyOn = today + 1, evidence = 3)
        fake.update {
            it.copy(
                stories = listOf(
                    Story(today + 1, LeadKind.SCANDAL, player.id, NORA, Page.ONE, evidence = 3, project = road),
                ),
            )
        }
        val world = world()
        game.act(Action.Sleep)
        assertNotEquals(HEARING_TONIGHT, world.ui.toast?.message, "not over the night summary")
        world.onAction(WorldAction.DismissNight)
        assertNotEquals(HEARING_TONIGHT, world.ui.toast?.message, "not over the morning card")
        world.onAction(WorldAction.DismissMorning)
        assertEquals(HEARING_TONIGHT, world.ui.toast?.message)
        assertNull(world.ui.hearingToast, "once")
    }

    @Test
    fun anOrdinaryMorningHasNoHearingToast() = runTest {
        val world = world()
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        assertNotEquals(HEARING_TONIGHT, world.ui.toast?.message)
        assertNull(world.ui.hearingToast)
    }

    @Test
    fun theCouncilsToastComesFirstAndHearingTonightAfterIt() = runTest {
        skimmed(storyOn = today + 1, evidence = 3)
        fake.update {
            it.copy(
                stories = listOf(
                    Story(today + 1, LeadKind.SCANDAL, player.id, NORA, Page.ONE, evidence = 3, project = road),
                ),
            )
        }
        val world = world()
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        assertNotNull(world.ui.toast)
        world.onAction(WorldAction.ToastShown)
        assertNull(world.ui.councilToast)
        assertNull(world.ui.hearingToast)
    }

    private fun theHearingTonight(official: Holder, evidence: Int) {
        skimmed(day = today - 3, storyOn = today, evidence = evidence)
        fake.update { s ->
            s.copy(
                scandals = s.scandals.map { it.copy(official = official) },
                stories = listOf(
                    Story(today, LeadKind.SCANDAL, player.id, NORA, Page.ONE, evidence = evidence, project = road),
                ),
            )
        }
    }

    @Test
    fun aStrongHearingPlaysAfterTheSummaryAndBeforeTheMorningCard() = runTest {
        theHearingTonight(Holder.Player(player.id), evidence = 3)
        val world = world()
        game.act(Action.Sleep)
        assertNotNull(world.ui.night)
        assertNull(world.ui.heartScene, "the summary comes first")
        assertNotNull(world.ui.hearing)

        world.onAction(WorldAction.DismissNight)
        val scene = assertNotNull(world.ui.heartScene)
        val hearing = assertNotNull(scene.hearing)
        assertTrue(hearing.strong)
        assertEquals(750L, hearing.fine)
        assertNull(world.ui.hearing, "the pending hearing became the scene")
        assertNotNull(world.ui.morning, "the morning card waits behind it")
        assertEquals(engine.offices.council.filterIsInstance<Holder.Villager>().first().id, scene.villagerId)
        assertTrue(world.ui.holdsWalking)

        game.sent.clear()
        world.onAction(WorldAction.FinishHeartScene(listOf(0)))
        assertTrue(game.sent.isEmpty(), "the hearing already happened")
        assertNull(world.ui.heartScene)
        val t = engine.tunables.drama
        assertEquals(hearingPaidToast(1_500, 750, t), world.ui.toast?.message)
        testScheduler.advanceTimeBy(WorldViewModel.HEARING_TOAST_GAP_MS + 1)
        testScheduler.runCurrent()
        assertEquals(scandalSalesToast(t), world.ui.toast?.message)
        assertNotNull(world.ui.morning)
    }

    @Test
    fun aFairHearingToastsNoMoneyBackAndLeavingStillToasts() = runTest {
        theHearingTonight(Holder.Player(player.id), evidence = 2)
        val world = world()
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        val hearing = assertNotNull(world.ui.heartScene?.hearing)
        assertFalse(hearing.strong)
        assertEquals(0L, hearing.fine)

        world.onAction(WorldAction.LeaveHeartScene)
        world.onAction(WorldAction.ConfirmLeaveScene(true))
        assertNull(world.ui.heartScene)
        assertEquals(hearingFairToast(engine.tunables.drama), world.ui.toast?.message)
    }

    @Test
    fun noHearingSceneForAnotherPlayerOrAnAiOfficial() = runTest {
        theHearingTonight(Holder.Player("someone-else"), evidence = 3)
        val world = world()
        game.act(Action.Sleep)
        assertNull(world.ui.hearing)
        world.onAction(WorldAction.DismissNight)
        assertNull(world.ui.heartScene)

        fake.update { it.copy(date = it.date) }
        theHearingTonight(Holder.Villager("rosa"), evidence = 3)
        val second = world()
        game.act(Action.Sleep)
        second.onAction(WorldAction.DismissNight)
        assertNull(second.ui.heartScene)
    }

    // ---- People --------------------------------------------------------------------------------------------

    @Test
    fun aVillagerCaughtTwiceWontRunAgain() {
        val ben = Villagers.byId("ben")!!
        assertNull(engine.personProfile(player, ben).caught)
        fake.update { it.copy(offices = it.offices.copy(caught = mapOf("ben" to 1))) }
        assertNull(engine.personProfile(player, ben).caught, "once is a warning")
        fake.update { it.copy(offices = it.offices.copy(caught = mapOf("ben" to 2))) }
        assertEquals(WONT_RUN_AGAIN, engine.personProfile(player, ben).caught)
        assertNull(engine.personProfile(player, Villagers.byId("rosa")!!).caught)
    }
}
