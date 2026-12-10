package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Evidence
import com.creativegrpcx.cutetownlife.core.sim.FundBook
import com.creativegrpcx.cutetownlife.core.sim.FundEntry
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.FundSeason
import com.creativegrpcx.cutetownlife.core.sim.Lead
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Page
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Reporter
import com.creativegrpcx.cutetownlife.core.sim.Story
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.storyPay
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.BOLD_NOTE
import com.creativegrpcx.cutetownlife.core.ui.NORA_PITCH
import com.creativegrpcx.cutetownlife.core.ui.NORA_QUIT
import com.creativegrpcx.cutetownlife.core.ui.NORA_TAKEN
import com.creativegrpcx.cutetownlife.core.ui.newsFacts
import com.creativegrpcx.cutetownlife.core.ui.noraFiledLine
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.storyByline
import com.creativegrpcx.cutetownlife.core.ui.storyHeadline
import com.creativegrpcx.cutetownlife.core.ui.witnessLine
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

/**
 * The reporter on screen (CTL-943, D-1403): Nora's Work and Story, the story builder, Note it in a witness's box and
 * at the Fund board, the phone's Notebook, the Village Daily's stories, the summary and the morning lines.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReporterViewModelTest {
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

    @BeforeTest
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state
    private val today get() = engine.date.day

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun lead(
        number: Int = 1,
        kind: LeadKind = LeadKind.RECORD_HARVEST,
        witness: String = "pilar",
        subject: String = player.id,
        expires: Int = today + 3,
        evidence: Set<Evidence> = emptySet(),
        done: Boolean = false,
    ) = Lead("lead-$number", kind, subject, witness, today, expires, evidence, done)

    private fun reporter(vararg leads: Lead, credibility: Int = 5, storyToday: Int? = null) = human {
        it.copy(reporter = Reporter(credibility, leads.toList(), storyToday, leads.size + 1))
    }

    /** Waits until [hour]:[minute] (the day starts at 05:00). */
    private suspend fun waitUntil(hour: Int, minute: Int = 0) {
        fake.act(Action.Wait((hour - 5) * 60 + minute - player.clock.minutes))
        game.sent.clear()
    }

    /** 11:50: Nora stands on the plaza; the talk box open with her. */
    private suspend fun TestScope.talkingToNora(): WorldViewModel {
        waitUntil(11, 50)
        val world = world()
        val nora = world.ui.clerks.first { it.villagerId == "nora" }
        world.onAction(WorldAction.Moved(Tile(nora.at.x / 16 - 1, nora.at.y / 16)))
        assertEquals(Verb.Talk, world.ui.inReach?.verb)
        world.onAction(WorldAction.Use)
        assertEquals("nora", world.ui.talk?.villagerId)
        game.sent.clear()
        return world
    }

    /** 08:00, standing beside Grandma Pilar (she stands at tile (3, 3)), the talk box open. */
    private suspend fun TestScope.talkingToPilar(): WorldViewModel {
        waitUntil(8)
        val world = world()
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        world.onAction(WorldAction.Use)
        assertEquals("pilar", world.ui.talk?.villagerId)
        game.sent.clear()
        return world
    }

    private val WorldViewModel.builder get() = assertNotNull(ui.storyBuilder)

    // Nora's box.

    @Test
    fun noraOffersWorkWithoutTheJobAndThePitchTakesIt() = runTest {
        val world = talkingToNora()
        val talk = assertNotNull(world.ui.talk)
        assertEquals("Work", talk.work)
        assertNull(talk.story)
        assertNull(talk.pitch)

        world.onAction(WorldAction.OpenPitch)
        val pitching = assertNotNull(world.ui.talk)
        assertEquals(NORA_PITCH, pitching.line)
        assertEquals("Take the job", pitching.pitch?.take)
        assertEquals("Not now", pitching.pitch?.notNow)

        world.onAction(WorldAction.TakeReporterJob)
        assertEquals(listOf<Action>(Action.TakeReporterJob("nora")), game.sent)
        assertNotNull(player.reporter)
        assertEquals(5, player.reporter?.credibility)
        val after = assertNotNull(world.ui.talk)
        assertEquals(NORA_TAKEN, after.line)
        assertNull(after.work)
        assertEquals("Story", after.story)
        assertNull(after.pitch)
        assertEquals("You work for the Village Daily now.", world.ui.toast?.message)
    }

    @Test
    fun notNowClosesThePitchAndSendsNothing() = runTest {
        val world = talkingToNora()
        world.onAction(WorldAction.OpenPitch)
        world.onAction(WorldAction.ClosePitch)
        assertNull(world.ui.talk?.pitch)
        assertEquals("Work", world.ui.talk?.work)
        assertTrue(game.sent.isEmpty())
        assertNull(player.reporter)
    }

    @Test
    fun aReportersNoraBoxHasStoryNotWork() = runTest {
        reporter()
        val world = talkingToNora()
        val talk = assertNotNull(world.ui.talk)
        assertNull(talk.work)
        assertEquals("Story", talk.story)
        world.onAction(WorldAction.OpenPitch)
        assertNull(world.ui.talk?.pitch, "a reporter has no pitch to hear")
    }

    @Test
    fun otherVillagersHaveNeitherWorkNorStory() = runTest {
        reporter()
        val world = talkingToPilar()
        val talk = assertNotNull(world.ui.talk)
        assertNull(talk.work)
        assertNull(talk.story)
    }

    // The story builder.

    @Test
    fun theBuilderWithNoLeadsSaysSoAndCantSend() = runTest {
        reporter(credibility = 6)
        val world = talkingToNora()
        world.onAction(WorldAction.OpenStory)
        val builder = world.builder
        assertEquals("Credibility 6 / 10", builder.credibility)
        assertEquals(emptyList(), builder.leads)
        assertEquals("No open leads", builder.empty)
        assertEquals("No open leads", builder.blocked)
        assertNull(builder.pay)
    }

    @Test
    fun aLeadWithNoEvidenceNeedsAPiece() = runTest {
        reporter(lead())
        val world = talkingToNora()
        world.onAction(WorldAction.OpenStory)
        val builder = world.builder
        val card = builder.leads.single()
        assertEquals("lead-1", builder.selected)
        assertTrue(card.line.endsWith("· easy"), card.line)
        assertEquals("3 days left", card.daysLeft)
        assertEquals(listOf("Witness"), card.chips.map { it.label })
        assertEquals("Needs a piece of evidence", builder.blocked)
        world.onAction(WorldAction.SendStory)
        assertTrue(game.sent.isEmpty(), "a Disabled Send sends nothing")
        assertEquals("Needs a piece of evidence", world.ui.toast?.message)
    }

    @Test
    fun aReadyLeadShowsThePayAndWhereItRuns() = runTest {
        reporter(lead(evidence = setOf(Evidence.WITNESS), expires = today), credibility = 5)
        val world = talkingToNora()
        world.onAction(WorldAction.OpenStory)
        val builder = world.builder
        assertNull(builder.blocked)
        assertEquals("Last day", builder.leads.single().daysLeft)
        assertEquals(listOf("Witness ✓"), builder.leads.single().chips.map { it.label })
        assertEquals("Pays ${pesos(engine.storyPay(Page.ONE, 5, bold = false))}", builder.pay)
        assertEquals("Runs on page one tomorrow", builder.where)
        assertEquals(BOLD_NOTE, builder.boldNote)
        assertFalse(builder.bold)

        world.onAction(WorldAction.SetBold(true))
        val bold = world.builder
        assertTrue(bold.bold)
        assertEquals("Pays ${pesos(engine.storyPay(Page.ONE, 5, bold = true))}", bold.pay)
        assertTrue(engine.storyPay(Page.ONE, 5, true) > engine.storyPay(Page.ONE, 5, false))
    }

    @Test
    fun aSecondStoryTomorrowRunsInsideAndPaysLess() = runTest {
        reporter(lead(evidence = setOf(Evidence.WITNESS)))
        fake.update { it.copy(stories = listOf(Story(today + 1, LeadKind.TIP, "rosa", "someone", Page.ONE))) }
        val world = talkingToNora()
        world.onAction(WorldAction.OpenStory)
        val builder = world.builder
        assertEquals(Page.INSIDE, builder.page)
        assertEquals("Runs inside tomorrow", builder.where)
        assertEquals("Pays ${pesos(engine.storyPay(Page.INSIDE, 5, false))}", builder.pay)
    }

    @Test
    fun oneStoryADayDisablesSend() = runTest {
        reporter(lead(evidence = setOf(Evidence.WITNESS)), storyToday = today)
        val world = talkingToNora()
        world.onAction(WorldAction.OpenStory)
        assertEquals("One story a day", world.builder.blocked)
    }

    @Test
    fun theBuilderSelectsALeadAndFilesIt() = runTest {
        reporter(
            lead(1, evidence = setOf(Evidence.WITNESS)),
            lead(2, LeadKind.PROJECT_STARTED, "rosa", TownProject.QUARRY_ROAD.name, evidence = setOf(Evidence.LEDGER)),
        )
        val world = talkingToNora()
        world.onAction(WorldAction.OpenStory)
        assertEquals("lead-1", world.builder.selected, "the first lead with evidence")
        world.onAction(WorldAction.SelectLead("lead-2"))
        assertEquals("lead-2", world.builder.selected)
        assertEquals(listOf("Witness", "Ledger ✓"), world.builder.leads[1].chips.map { it.label })

        world.onAction(WorldAction.SetBold(true))
        world.onAction(WorldAction.SendStory)
        assertEquals(listOf<Action>(Action.FileStory("lead-2", bold = true, villager = "nora")), game.sent)
        assertNull(world.ui.storyBuilder, "the builder closes")
        assertEquals(noraFiledLine(Page.ONE, ledger = true), world.ui.talk?.line)
        assertTrue(player.reporter!!.leads.first { it.id == "lead-2" }.done)
        val story = engine.stories.single()
        assertEquals(Page.ONE, story.page)
        assertTrue(story.bold)
        assertEquals(today + 1, story.day)
    }

    @Test
    fun aWitnessStoryAnswersWithTheWitnessLine() = runTest {
        reporter(
            lead(evidence = setOf(Evidence.WITNESS)),
            lead(2, LeadKind.TIP, "lita", "lita", evidence = setOf(Evidence.WITNESS)),
        )
        val world = talkingToNora()
        world.onAction(WorldAction.OpenStory)
        world.onAction(WorldAction.SendStory)
        assertEquals(noraFiledLine(Page.ONE, ledger = false), world.ui.talk?.line)
        // One a day now: the builder says so.
        world.onAction(WorldAction.OpenStory)
        assertEquals("One story a day", world.builder.blocked)
    }

    @Test
    fun quitJobSendsItAndNoraSaysGoodbye() = runTest {
        reporter(lead())
        val world = talkingToNora()
        world.onAction(WorldAction.OpenStory)
        world.onAction(WorldAction.QuitReporterJob)
        assertEquals(listOf<Action>(Action.QuitReporterJob), game.sent)
        assertNull(player.reporter)
        assertNull(world.ui.storyBuilder)
        val talk = assertNotNull(world.ui.talk)
        assertEquals(NORA_QUIT, talk.line)
        assertEquals("Work", talk.work, "she'd take you back")
    }

    // Evidence in the world.

    @Test
    fun noteItShowsOnlyInTheWitnesssBox() = runTest {
        reporter(lead(witness = "rosa"))
        assertNull(talkingToPilar().ui.talk?.noteIt, "Pilar isn't this lead's witness")
    }

    @Test
    fun noteItNotesTheWitnessAndTheirWordsAreTheLine() = runTest {
        reporter(lead(witness = "pilar"))
        val world = talkingToPilar()
        assertEquals("Note it", world.ui.talk?.noteIt)

        world.onAction(WorldAction.NoteWitness)
        assertEquals(
            listOf<Action>(Action.NoteEvidence("lead-1", Evidence.WITNESS, "pilar")),
            game.sent,
        )
        assertEquals(setOf(Evidence.WITNESS), player.reporter!!.leads.single().evidence)
        assertEquals("Evidence: a witness (1 of 1 for a good-news story).", world.ui.toast?.message)
        val facts = newsFacts(LeadKind.RECORD_HARVEST, player.id, { player.name }, engine.tunables.news.recordHarvestKg)
        assertEquals(witnessLine(LeadKind.RECORD_HARVEST, "pilar", facts), world.ui.talk?.line)
        assertNull(world.ui.talk?.noteIt, "noted once a lead")
    }

    @Test
    fun noteItIsNotForAPlayerWithoutTheJobOrAnExpiredLead() = runTest {
        assertNull(talkingToPilar().ui.talk?.noteIt, "no reporter job")
        reporter(lead(witness = "pilar", expires = today - 1))
        val world = world()
        assertNull(world.ui.talk?.noteIt, "an expired lead is shut")
    }

    // The Fund board.

    private fun TestScope.atTheHallsBoard(): WorldViewModel {
        val world = world()
        world.onAction(WorldAction.Moved(Tile(11, 0)))
        world.onAction(WorldAction.Moved(Tile(6, 2)))
        assertTrue(world.ui.fundBoardButton)
        world.onAction(WorldAction.OpenFundBoard)
        return world
    }

    private fun aBookWithMoneyOnTheRoad() = fake.update {
        val now = FundSeason(
            firstDay = 1,
            opening = 5_000,
            lines = mapOf(
                FundLine.PROJECTS to 1_500,
                FundLine.RENT to 200,
            ),
        )
        val entries = listOf(FundEntry(1, FundLine.PROJECTS, 1_500, FundBook.VILLAGE, TownProject.QUARRY_ROAD))
        it.copy(fundBook = FundBook(now, null, entries), villageFund = now.closing)
    }

    @Test
    fun theFundBoardNotesTheLedgerOnAProjectLeadsMoneyLine() = runTest {
        aBookWithMoneyOnTheRoad()
        reporter(lead(1, LeadKind.PROJECT_STARTED, "rosa", TownProject.QUARRY_ROAD.name))
        val world = atTheHallsBoard()
        assertNull(world.ui.fundBoard?.open?.noteIt, "the lines first")
        world.onAction(WorldAction.SelectFundLine(FundLine.RENT))
        assertNull(world.ui.fundBoard?.open?.noteIt, "rent isn't a project's money")
        world.onAction(WorldAction.SelectFundLine(FundLine.PROJECTS))
        assertEquals("Note it", world.ui.fundBoard?.open?.noteIt)

        game.sent.clear()
        world.onAction(WorldAction.NoteLedger)
        assertEquals(listOf<Action>(Action.NoteEvidence("lead-1", Evidence.LEDGER, null)), game.sent)
        assertEquals(setOf(Evidence.LEDGER), player.reporter!!.leads.single().evidence)
        assertEquals("Evidence: the Fund book (1 of 1 for a good-news story).", world.ui.toast?.message)
        assertNull(world.ui.fundBoard?.open?.noteIt, "noted once")
    }

    @Test
    fun theFundBoardOffersNothingForANonProjectLeadOrANonReporter() = runTest {
        aBookWithMoneyOnTheRoad()
        val plain = atTheHallsBoard()
        plain.onAction(WorldAction.SelectFundLine(FundLine.PROJECTS))
        assertNull(plain.ui.fundBoard?.open?.noteIt, "no reporter job")
        plain.onAction(WorldAction.NoteLedger)
        assertTrue(game.sent.none { it is Action.NoteEvidence })

        reporter(lead(1, LeadKind.RECORD_HARVEST))
        assertNull(plain.ui.fundBoard?.open?.noteIt, "a harvest has no ledger")
    }

    @Test
    fun thePhonesFundBoardIsReadOnly() = runTest {
        aBookWithMoneyOnTheRoad()
        reporter(lead(1, LeadKind.PROJECT_FINISHED, "rosa", TownProject.QUARRY_ROAD.name))
        val world = atTheHallsBoard()
        world.onAction(WorldAction.CloseSheet)
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Bank))
        world.onAction(WorldAction.OpenPhoneFundBoard)
        world.onAction(WorldAction.SelectFundLine(FundLine.PROJECTS))
        val board = (world.ui.phone as PhoneSheet.FundBoardApp).board
        assertNull(board.open?.noteIt)
        world.onAction(WorldAction.NoteLedger)
        assertTrue(game.sent.none { it is Action.NoteEvidence })
    }

    // The Notebook.

    private val WorldViewModel.notebook get() = (ui.phone as PhoneSheet.NotebookApp).notebook

    private fun WorldViewModel.openNotebook() {
        onAction(WorldAction.OpenPhone)
        onAction(WorldAction.OpenPhoneApp(PhoneApp.Notebook))
    }

    @Test
    fun theNotebookTileIsMutedForANonReporterAndOpensForAReporter() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertTrue((world.ui.phone as PhoneSheet.Home).home.tiles.first { it.app == PhoneApp.Notebook }.muted)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Notebook))
        assertTrue(world.ui.phone is PhoneSheet.Home, "still on the home")
        assertEquals("Coming soon", world.ui.toast?.message)

        reporter()
        assertFalse((world.ui.phone as PhoneSheet.Home).home.tiles.first { it.app == PhoneApp.Notebook }.muted)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Notebook))
        assertEquals(NotebookTab.Open, world.notebook.tab)
    }

    @Test
    fun theOpenTabListsLeadsWithDaysAndEvidence() = runTest {
        reporter(
            lead(1, expires = today + 5, evidence = setOf(Evidence.WITNESS)),
            lead(2, LeadKind.PROJECT_STARTED, "rosa", TownProject.QUARRY_ROAD.name, expires = today),
            lead(3, done = true),
            lead(4, expires = today - 1),
            credibility = 6,
        )
        val world = world()
        world.openNotebook()
        val book = world.notebook
        assertEquals("Credibility 6 / 10", book.credibility)
        assertEquals(listOf("lead-1", "lead-2"), book.leads.map { it.id })
        assertEquals(listOf("5 days left", "Last day"), book.leads.map { it.daysLeft })
        assertEquals(listOf("Witness ✓"), book.leads[0].chips.map { it.label })
        assertEquals(listOf("Witness", "Ledger"), book.leads[1].chips.map { it.label })
        assertNull(book.empty)
    }

    @Test
    fun anEmptyNotebookSaysSo() = runTest {
        reporter()
        val world = world()
        world.openNotebook()
        assertEquals(NOTEBOOK_EMPTY, world.notebook.empty)
        world.onAction(WorldAction.SelectNotebookTab(NotebookTab.Published))
        assertEquals(NotebookTab.Published, world.notebook.tab)
        assertEquals(PUBLISHED_EMPTY, world.notebook.empty)
    }

    @Test
    fun thePublishedTabListsMyStoriesAndNobodyElses() = runTest {
        reporter(lead(1, done = true), credibility = 5)
        val me = player.id
        fake.update {
            it.copy(
                stories = listOf(
                    Story(today, LeadKind.RECORD_HARVEST, me, me, Page.ONE, bold = false, evidence = 1, pesos = 720),
                    Story(today + 1, LeadKind.TIP, "rosa", me, Page.INSIDE, evidence = 1),
                    Story(today, LeadKind.TIP, "rosa", "someone-else", Page.INSIDE, pesos = 300),
                ),
            )
        }
        val world = world()
        world.openNotebook()
        world.onAction(WorldAction.SelectNotebookTab(NotebookTab.Published))
        val published = world.notebook.published
        assertEquals(2, published.size)
        assertEquals("Inside · runs tomorrow", published[0].detail)
        assertEquals("Page one · ₱720", published[1].detail)
        assertEquals(
            storyHeadline(
                LeadKind.RECORD_HARVEST,
                false,
                newsFacts(LeadKind.RECORD_HARVEST, me, { player.name }, engine.tunables.news.recordHarvestKg),
                me,
            ),
            published[1].headline,
        )
        assertNull(world.notebook.empty)
    }

    @Test
    fun backFromTheNotebookGoesToTheHome() = runTest {
        reporter()
        val world = world()
        world.openNotebook()
        world.onAction(WorldAction.Back)
        assertTrue(world.ui.phone is PhoneSheet.Home)
    }

    // The Village Daily.

    private val WorldViewModel.paper get() = (ui.phone as PhoneSheet.Paper).paper

    @Test
    fun theDailyOpensWithPageOneThenAnInsideStory() = runTest {
        val me = player.id
        fake.update {
            it.copy(
                stories = listOf(
                    Story(today, LeadKind.TIP, "lita", me, Page.INSIDE, evidence = 1),
                    Story(today, LeadKind.RECORD_HARVEST, me, me, Page.ONE, bold = true, evidence = 1),
                    Story(today + 1, LeadKind.WEDDING, me, me, Page.ONE, evidence = 1),
                ),
            )
        }
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        val stories = world.paper.stories
        assertEquals(listOf("Page one", "Inside"), stories.map { it.section }, "tomorrow's isn't printed yet")
        val one = stories[0]
        assertTrue(one.bold)
        assertEquals(storyByline(player.name), one.byline)
        assertEquals(2, one.body.size)
        assertEquals(
            storyHeadline(
                LeadKind.RECORD_HARVEST,
                true,
                newsFacts(LeadKind.RECORD_HARVEST, me, { player.name }, engine.tunables.news.recordHarvestKg),
                me,
            ),
            one.headline,
        )
        assertFalse(stories[1].bold)
    }

    @Test
    fun theDailyWithNoStoriesIsAsBefore() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        assertEquals(emptyList(), world.paper.stories)
    }

    @Test
    fun theTileStillShowsNewOnAStoryMorning() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        val tile = (world.ui.phone as PhoneSheet.Home).home.tiles.first { it.app == PhoneApp.VillageDaily }
        assertEquals("NEW", tile.badge)
    }

    // The summary and the morning card.

    @Test
    fun theNightPaysTheStoryAndTheMorningSaysItIsOnPageOne() = runTest {
        reporter(lead(1, evidence = setOf(Evidence.WITNESS), done = true))
        val me = player.id
        fake.update {
            it.copy(stories = listOf(Story(today + 1, LeadKind.RECORD_HARVEST, me, me, Page.ONE, evidence = 1)))
        }
        val world = world()
        game.act(Action.Sleep)
        val sheet = assertNotNull(world.ui.night)
        val pay = sheet.today.first { it.label == "Story pay" }
        assertTrue(checkNotNull(pay.amount) > 0, "${sheet.today}")

        world.onAction(WorldAction.DismissNight)
        val morning = assertNotNull(world.ui.morning)
        assertEquals("Your story is on page one.", morning.today.first())
    }

    @Test
    fun anInsideStoryHasItsOwnMorningLine() = runTest {
        val me = player.id
        fake.update {
            it.copy(
                stories = listOf(
                    Story(today, LeadKind.TIP, "rosa", "other", Page.ONE),
                    Story(today, LeadKind.WEDDING, me, me, Page.INSIDE),
                ),
            )
        }
        val card = MorningCard("t", WeatherIcon.Clear, "Clear", listOf("a", "b", "c"))
        assertEquals(
            listOf("Your story runs inside today.", "a", "b"),
            card.withStory(engine, player).today.take(3),
        )
        fake.update { it.copy(stories = emptyList()) }
        assertEquals(card, card.withStory(engine, player))
    }
}
