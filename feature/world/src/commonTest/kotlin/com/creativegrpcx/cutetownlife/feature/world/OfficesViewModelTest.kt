package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Candidacy
import com.creativegrpcx.cutetownlife.core.sim.CandidateVotes
import com.creativegrpcx.cutetownlife.core.sim.ElectionResult
import com.creativegrpcx.cutetownlife.core.sim.FundBook
import com.creativegrpcx.cutetownlife.core.sim.FundEntry
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.RaceResult
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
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

/** Offices and elections on screen (CTL-937, D-1401): the sheet, filing, the ballot, the results card and the oath. */
@OptIn(ExperimentalCoroutinesApi::class)
class OfficesViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    /** A worker on day 40, 10:00 (the Hall is open), 39 days in the village. */
    @BeforeTest
    fun aNewWorker() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        at(day = 40, Clock.at(10, 0))
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val state get() = fake.game.value!!.state
    private val neighbour get() = state.players.first { !it.human }

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private fun at(day: Int, clock: Clock) {
        fake.update { it.copy(date = GameDate(day)) }
        human { it.copy(clock = clock, stamina = 500) }
    }

    private fun file(playerId: String, seat: Seat, promise: TownProject? = null) = fake.update {
        it.copy(
            offices = it.offices.copy(
                candidates = it.offices.candidates + Candidacy(playerId, seat, promise, filedOn = it.date.day),
            ),
        )
    }

    /** Into the ore row (the test's Village Hall), by the chief desk, the Offices sheet open. */
    private fun WorldViewModel.openOffices() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
        assertTrue(ui.officesButton, "the desk shows the Offices button")
        onAction(WorldAction.OpenOffices)
    }

    // ---- The sheet ----------------------------------------------------------------------------------------------

    @Test
    fun theSheetShowsTheChiefTheCouncilTheRuleAndYourRecord() = runTest {
        human { it.copy(reputation = 7) }
        fake.update {
            it.copy(
                fundBook = FundBook(
                    it.fundBook.thisSeason,
                    null,
                    listOf(
                        FundEntry(30, FundLine.DONATIONS, 1_000, player.id, TownProject.QUARRY_ROAD),
                        FundEntry(31, FundLine.DONATIONS, 500, neighbour.id, TownProject.QUARRY_ROAD),
                        FundEntry(32, FundLine.DONATIONS, 250, player.id, TownProject.QUARRY_ROAD),
                    ),
                ),
            )
        }
        val world = world()
        world.openOffices()
        val offices = assertNotNull(world.ui.offices)
        assertFalse(world.ui.officesButton, "the buttons go while the sheet is open")
        assertTrue(world.ui.sheetOpen)
        assertEquals(OfficesPage.Home, offices.page)
        assertEquals("Chief: Rosa · to Cool 28", offices.chief)
        assertEquals("Council: 3 seats", offices.council)
        assertEquals(listOf("Ben", "Iris", "Dante"), offices.holders)
        assertEquals("Elections at the end of each year. 30 days in the village to run.", offices.rule)
        assertEquals(
            listOf("Days in the village: 40 ✓", "Reputation: 7", "Given to the Fund: ₱1,250"),
            offices.record.map { it.text },
        )
        assertTrue(offices.record.first().done)
        assertNull(offices.standing)
        assertEquals("Run for office", offices.run?.label)
        assertNull(offices.withdraw)
        assertNull(offices.vote, "no election is held today")
    }

    @Test
    fun aNewcomersRecordSaysHowManyDaysAreLeftToRun() = runTest {
        human { it.copy(joinedDay = 29) }
        val world = world()
        world.openOffices()
        val record = assertNotNull(world.ui.offices).record.first()
        assertEquals("Days in the village: 12 of 30", record.text)
        assertFalse(record.done)
    }

    @Test
    fun theSheetNamesYouWhenYouHoldASeat() = runTest {
        fake.update { it.copy(offices = it.offices.copy(chief = Holder.Player(player.id))) }
        human { it.copy(office = com.creativegrpcx.cutetownlife.core.sim.Office(Seat.CHIEF, 112)) }
        val world = world()
        world.openOffices()
        val offices = assertNotNull(world.ui.offices)
        assertEquals("Chief: you · to Cool 28", offices.chief)
        assertEquals("You're the Chief · to Cool 28", offices.standing)
    }

    @Test
    fun backGoesFromFilingToTheOfficesThenClosesTheSheet() = runTest {
        val world = world()
        world.openOffices()
        world.onAction(WorldAction.OpenFiling)
        assertEquals(OfficesPage.Filing, world.ui.offices?.page)
        world.onAction(WorldAction.Back)
        assertEquals(OfficesPage.Home, world.ui.offices?.page)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.offices)
        assertNull(world.ui.pause, "Back closed the sheet, no pause menu")
    }

    // ---- Filing -------------------------------------------------------------------------------------------------

    @Test
    fun theFilingSheetHasSeatChipsAndThePromisesNotBuilt() = runTest {
        fake.update { it.copy(projects = setOf(TownProject.WAITING_SHED)) }
        val world = world()
        world.openOffices()
        world.onAction(WorldAction.OpenFiling)
        val filing = assertNotNull(world.ui.offices?.filing)
        assertEquals(listOf("Chief", "Councilor"), filing.seats.map { it.label })
        assertEquals(Seat.COUNCILOR, filing.seats.first { it.selected }.seat)
        assertEquals(
            listOf(
                "No promise",
                "Road repair · ₱15,000",
                "Fishing pier · ₱40,000",
                "Basketball court · ₱15,000",
                "Covered market · ₱40,000",
                "Health center · ₱100,000",
                "Public school · ₱100,000",
            ),
            filing.promises.map { it.label },
            "the waiting shed is built",
        )
        assertTrue(filing.promises.first().selected)
        assertEquals("File · Councilor", filing.file.label)
        assertTrue(filing.file.enabled)
        world.onAction(WorldAction.SelectOfficeSeat(Seat.CHIEF))
        assertEquals("File · Chief", world.ui.offices?.filing?.file?.label)
    }

    @Test
    fun filingSendsFileForOfficeToastsAndGoesBackToTheOffices() = runTest {
        val world = world()
        world.openOffices()
        world.onAction(WorldAction.OpenFiling)
        world.onAction(WorldAction.SelectPromise(TownProject.QUARRY_ROAD))
        world.onAction(WorldAction.SubmitFiling)
        assertEquals(Action.FileForOffice(Seat.COUNCILOR, TownProject.QUARRY_ROAD), game.sent.last())
        assertEquals("You filed for Councilor.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        val offices = assertNotNull(world.ui.offices)
        assertEquals(OfficesPage.Home, offices.page)
        assertEquals("You're running for Councilor · promise: road repair", offices.standing)
        assertNull(offices.run)
        assertEquals("Withdraw", offices.withdraw?.label)
        assertEquals(
            Candidacy(player.id, Seat.COUNCILOR, TownProject.QUARRY_ROAD, 40),
            state.offices.candidates.single(),
        )
    }

    @Test
    fun withdrawingTakesYouOffTheBallot() = runTest {
        file(player.id, Seat.CHIEF)
        val world = world()
        world.openOffices()
        assertEquals("You're running for Chief · no promise", world.ui.offices?.standing)
        world.onAction(WorldAction.WithdrawCandidacy)
        assertEquals(Action.WithdrawCandidacy, game.sent.last())
        assertEquals("You withdrew from the race.", world.ui.toast?.message)
        assertTrue(state.offices.candidates.isEmpty())
        assertNull(world.ui.offices?.withdraw)
        assertEquals("Run for office", world.ui.offices?.run?.label)
    }

    private fun WorldViewModel.fileButton(): OfficeButton {
        onAction(WorldAction.OpenFiling)
        return assertNotNull(ui.offices?.filing).file
    }

    @Test
    fun theFileButtonIsDisabledWithTheEnginesReasons() = runTest {
        val world = world()
        world.openOffices()

        human { it.copy(clock = Clock.at(7, 0)) }
        assertEquals("Hall open 8:00 to 17:00", world.fileButton().why)
        human { it.copy(clock = Clock.at(17, 0)) }
        assertEquals("Hall open 8:00 to 17:00", assertNotNull(world.ui.offices?.filing).file.why)
        human { it.copy(clock = Clock.at(10, 0), joinedDay = 29) }
        assertEquals("30 days in the village to run (you have 12)", assertNotNull(world.ui.offices?.filing).file.why)
        human { it.copy(joinedDay = 1) }
        assertTrue(assertNotNull(world.ui.offices?.filing).file.enabled)

        world.onAction(WorldAction.SelectPromise(TownProject.QUARRY_ROAD))
        fake.update { it.copy(projects = setOf(TownProject.QUARRY_ROAD)) }
        val built = assertNotNull(world.ui.offices?.filing).file
        assertEquals("Already built", built.why)
        assertFalse(built.enabled)
        world.onAction(WorldAction.SubmitFiling)
        assertEquals("Already built", world.ui.toast?.message, "a Disabled File toasts why, sends nothing")
        assertTrue(game.sent.none { it is Action.FileForOffice })

        at(day = 99, Clock.at(10, 0))
        assertEquals("Filing closed on Cool 14", assertNotNull(world.ui.offices?.filing).file.why)
    }

    @Test
    fun filedTwiceReadsAlreadyFiledAndWithdrawingAfterTheCloseReadsFilingClosed() = runTest {
        file(player.id, Seat.COUNCILOR)
        val sheet = state.officesSheet(player, OfficesView(page = OfficesPage.Filing))
        assertEquals("Already filed", sheet.filing?.file?.why)
        assertEquals(true, sheet.withdraw?.enabled)

        fake.update { it.copy(date = GameDate(99)) }
        val late = state.officesSheet(player, OfficesView())
        assertEquals("Filing closed on Cool 14", late.withdraw?.why)
        human { it.copy(clock = Clock.at(6, 0)) }
        assertEquals("Hall open 8:00 to 17:00", state.officesSheet(player, OfficesView()).withdraw?.why)
    }

    // ---- The Calendar and the day's lines -----------------------------------------------------------------------

    @Test
    fun theCalendarMarksFilingAndVotingDaysForAnEligiblePlayerOrOneWhoFiled() = runTest {
        val s = state
        // Joined on day 1: 98 days in the village when filing closes.
        assertEquals(listOf(98, 112), s.electionDays(player))
        assertTrue(CalendarMark.Election in s.calendarMarks(GameDate(98), player))
        assertTrue(CalendarMark.Election in s.calendarMarks(GameDate(112), player))
        assertFalse(CalendarMark.Election in s.calendarMarks(GameDate(97), player))
        assertEquals("Mark/Festival", CalendarMark.Election.sprite)

        val filing = s.calendarEntries(player, GameDate(98)).first { it.kind == CalendarEntryKind.Election }
        assertEquals("Filing for office closes", filing.title)
        val voting = s.calendarEntries(player, GameDate(112)).first { it.kind == CalendarEntryKind.Election }
        assertEquals("Voting day", voting.title)
        assertEquals("Vote at the Village Hall, 6:00 to 18:00", voting.detail)
        assertTrue(CalendarMark.Election in s.phoneCalendar(player, 3, null).legend)
    }

    @Test
    fun aPlayerWithTooFewDaysByTheCloseGetsNoMarksUntilTheyFile() = runTest {
        // Joined on day 90: 9 days in the village on day 98.
        human { it.copy(joinedDay = 90) }
        assertEquals(emptyList(), state.electionDays(player))
        assertTrue(state.calendarMarks(GameDate(98), player).none { it == CalendarMark.Election })
        assertTrue(CalendarMark.Election !in state.phoneCalendar(player, 0, null).legend)
        assertTrue(state.calendarEntries(player, GameDate(112)).none { it.kind == CalendarEntryKind.Election })

        file(player.id, Seat.COUNCILOR)
        assertEquals(listOf(98, 112), state.electionDays(player))
        assertTrue(CalendarMark.Election in state.calendarMarks(GameDate(112), player))
    }

    @Test
    fun votingDayIsInTodayAndOnTheMorningCard() = runTest {
        val world = world()
        at(day = 111, Clock.at(21, 0))
        file(player.id, Seat.COUNCILOR)
        assertNull(state.votingLine(), "not the day yet")
        assertTrue(state.villageToday(player).none { it.startsWith("Voting day") })

        game.act(Action.Sleep)
        assertEquals(112, state.date.day)
        assertEquals("Voting day: the Hall is open 6:00 to 18:00.", state.votingLine())
        assertTrue("Voting day: the Hall is open 6:00 to 18:00." in state.villageToday(player))
        assertTrue("Voting day: the Hall is open 6:00 to 18:00." in assertNotNull(world.ui.morning).today)
    }

    @Test
    fun noElectionNoVotingLine() = runTest {
        at(day = 112, Clock.at(10, 0))
        assertNull(state.votingLine(), "nobody filed")
    }

    // ---- The ballot ---------------------------------------------------------------------------------------------

    private fun WorldViewModel.openBallot(): BallotUi {
        onAction(WorldAction.OpenBallot)
        return assertNotNull(ui.offices?.ballot)
    }

    @Test
    fun voteShowsOnVotingDayAndTheBallotHasOneChiefAndUpToThreeCouncil() = runTest {
        at(day = 112, Clock.at(10, 0))
        file(player.id, Seat.COUNCILOR)
        file(neighbour.id, Seat.CHIEF)
        val world = world()
        world.openOffices()
        assertEquals("Vote", world.ui.offices?.vote?.label)
        val ballot = world.openBallot()
        assertEquals("Chief", ballot.chiefTitle)
        assertEquals(listOf("Rosa", neighbour.name), ballot.chief.map { it.name })
        assertEquals("Council · up to 3", ballot.councilTitle)
        assertEquals(listOf("Ben", "Iris", "Dante", "${player.name} (you)"), ballot.council.map { it.name })
        assertEquals("Votes stay secret.", ballot.secret)
        assertEquals("Cast your vote", ballot.cast.label)

        // One for Chief: another replaces; the same again takes it back.
        val rosa = Holder.Villager("rosa")
        val them = Holder.Player(neighbour.id)
        world.onAction(WorldAction.PickCandidate(Seat.CHIEF, rosa))
        world.onAction(WorldAction.PickCandidate(Seat.CHIEF, them))
        assertEquals(listOf(false, true), assertNotNull(world.ui.offices?.ballot).chief.map { it.selected })
        world.onAction(WorldAction.PickCandidate(Seat.CHIEF, them))
        assertTrue(assertNotNull(world.ui.offices?.ballot).chief.none { it.selected })

        // Up to three for Council: the fourth tap is ignored and the rest dim.
        val council = listOf("ben", "iris", "dante").map { Holder.Villager(it) }
        council.forEach { world.onAction(WorldAction.PickCandidate(Seat.COUNCILOR, it)) }
        world.onAction(WorldAction.PickCandidate(Seat.COUNCILOR, Holder.Player(player.id)))
        val full = assertNotNull(world.ui.offices?.ballot).council
        assertEquals(listOf(true, true, true, false), full.map { it.selected })
        assertEquals(listOf(true, true, true, false), full.map { it.enabled })
        world.onAction(WorldAction.PickCandidate(Seat.COUNCILOR, council[0]))
        assertTrue(assertNotNull(world.ui.offices?.ballot).council.all { it.enabled })
    }

    @Test
    fun castingSendsTheBallotAndTheSheetSaysYouVoted() = runTest {
        at(day = 112, Clock.at(10, 0))
        file(player.id, Seat.COUNCILOR)
        val world = world()
        world.openOffices()
        world.openBallot()
        val rosa = Holder.Villager("rosa")
        val ben = Holder.Villager("ben")
        world.onAction(WorldAction.PickCandidate(Seat.CHIEF, rosa))
        world.onAction(WorldAction.PickCandidate(Seat.COUNCILOR, ben))
        world.onAction(WorldAction.PickCandidate(Seat.COUNCILOR, Holder.Player(player.id)))
        world.onAction(WorldAction.SubmitBallot)
        assertEquals(Action.CastVote(rosa, listOf(ben, Holder.Player(player.id))), game.sent.last())
        assertEquals("Your vote is cast.", world.ui.toast?.message)
        val offices = assertNotNull(world.ui.offices)
        assertEquals(OfficesPage.Home, offices.page)
        assertEquals("You voted today.", offices.voted)
        assertNull(offices.vote)
        assertEquals(1, state.offices.ballots.size)
    }

    @Test
    fun theBallotIsDisabledWhenThePollsAreClosedOrYouVoted() = runTest {
        at(day = 112, Clock.at(5, 30))
        file(player.id, Seat.COUNCILOR)
        val world = world()
        world.openOffices()
        val vote = assertNotNull(world.ui.offices?.vote)
        assertFalse(vote.enabled)
        assertEquals("Polls open 6:00 to 18:00", vote.why)
        assertEquals("Polls open 6:00 to 18:00", world.openBallot().cast.why)
        world.onAction(WorldAction.SubmitBallot)
        assertTrue(game.sent.none { it is Action.CastVote })
        assertEquals("Polls open 6:00 to 18:00", world.ui.toast?.message)

        human { it.copy(clock = Clock.at(18, 0)) }
        assertEquals("Polls open 6:00 to 18:00", assertNotNull(world.ui.offices?.ballot).cast.why)
        human { it.copy(clock = Clock.at(9, 0)) }
        assertTrue(assertNotNull(world.ui.offices?.ballot).cast.enabled)
        world.onAction(WorldAction.SubmitBallot)
        assertEquals(1, state.offices.ballots.size)
        val again = state.officesSheet(player, OfficesView(page = OfficesPage.Ballot))
        assertEquals("You voted", again.ballot?.cast?.why)
    }

    // ---- The results card ---------------------------------------------------------------------------------------

    /** The election night: day 112, 21:00, [reputation], filed for [seat], no neighbour filed. */
    private fun electionNight(seat: Seat, reputation: Int) {
        at(day = 112, Clock.at(21, 0))
        human { it.copy(reputation = reputation) }
        file(player.id, seat)
    }

    @Test
    fun theResultsCardComesAfterTheSummaryAndBeforeTheMorningCardAndAWinTakesOffice() = runTest {
        val world = world()
        electionNight(Seat.COUNCILOR, reputation = 100)
        game.act(Action.Sleep)
        assertNotNull(world.ui.night)
        val card = assertNotNull(world.ui.electionResults)
        assertNull(world.ui.contestResults)
        assertEquals(Seat.COUNCILOR, card.won)
        assertTrue(card.headline.startsWith("Chief: Rosa ("), card.headline)
        assertTrue("Council: you (" in card.headline, card.headline)
        assertEquals(listOf("Your term starts tomorrow."), card.notes)
        assertEquals(2, card.details.size)
        assertEquals("Chief", card.details.first().title)
        assertTrue(card.details.last().rows.any { it.startsWith("You ") }, "your share is in the details")
        assertNotNull(world.ui.morning, "the morning card waits behind it")
        assertEquals(Seat.COUNCILOR, player.office?.seat, "the term starts in the morning")

        world.onAction(WorldAction.DismissNight)
        assertNotNull(world.ui.electionResults, "after the summary")
        assertNotNull(world.ui.morning)
        assertNull(world.ui.tip, "no tip over the cards")

        world.onAction(WorldAction.TakeOffice)
        assertNull(world.ui.electionResults)
        val scene = assertNotNull(world.ui.heartScene)
        assertEquals("rosa", scene.villagerId, "Rosa swears you in")
        assertEquals("The Village Hall", scene.scene.setting)
        val beat = scene.scene.beats.single()
        assertEquals("Serve the village, keep the books open, and mind the Fund. Ready?", beat.line)
        assertEquals(listOf("Take the oath"), beat.replies)
        assertEquals("Then welcome to the council.", scene.scene.closing(listOf(0)))
        assertTrue(world.ui.holdsWalking)
        assertTrue(game.sent.none { it is Action.PlayHeartEvent }, "nothing is sent")
        val sentBefore = game.sent.size

        world.onAction(WorldAction.FinishHeartScene(listOf(0)))
        assertNull(world.ui.heartScene)
        assertEquals("You took office: Councilor until Cool 28 next year.", world.ui.toast?.message)
        assertEquals(sentBefore, game.sent.size)
    }

    @Test
    fun aChiefWinSaysChiefInTheOathAndTheToast() = runTest {
        val world = world()
        electionNight(Seat.CHIEF, reputation = 100)
        game.act(Action.Sleep)
        val card = assertNotNull(world.ui.electionResults)
        assertEquals(Seat.CHIEF, card.won)
        assertTrue(card.headline.startsWith("Chief: you ("), card.headline)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.TakeOffice)
        assertEquals("Then the village is yours to mind.", assertNotNull(world.ui.heartScene).scene.closing(listOf(0)))
        world.onAction(WorldAction.FinishHeartScene(listOf(0)))
        assertEquals("You took office: Chief until Cool 28 next year.", world.ui.toast?.message)
    }

    @Test
    fun leavingTheOathStillToasts() = runTest {
        val world = world()
        electionNight(Seat.COUNCILOR, reputation = 100)
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.TakeOffice)
        world.onAction(WorldAction.LeaveHeartScene)
        world.onAction(WorldAction.ConfirmLeaveScene(leave = true))
        assertNull(world.ui.heartScene)
        assertEquals("You took office: Councilor until Cool 28 next year.", world.ui.toast?.message)
    }

    @Test
    fun aLossGetsTheNotThisYearCardAndOk() = runTest {
        val world = world()
        electionNight(Seat.CHIEF, reputation = 0)
        game.act(Action.Sleep)
        val card = assertNotNull(world.ui.electionResults)
        assertNull(card.won)
        assertTrue(card.lost)
        assertEquals("Not this year. Rosa stays Chief.", card.headline)
        assertTrue(card.notes[0].matches(Regex("You had \\d+% of the votes\\.")), card.notes[0])
        assertEquals("Your record carries over: run again next year.", card.notes[1])
        assertNull(player.office)

        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissElectionResults)
        assertNull(world.ui.electionResults)
        assertNotNull(world.ui.morning)
    }

    @Test
    fun aCouncilLossNamesTheCouncilThatStays() = runTest {
        val world = world()
        electionNight(Seat.COUNCILOR, reputation = 0)
        game.act(Action.Sleep)
        val card = assertNotNull(world.ui.electionResults)
        assertTrue(card.lost)
        assertEquals("Not this year. Ben, Iris and Dante stay on the council.", card.headline)
    }

    @Test
    fun aPlayerWhoDidntRunSeesTheHeadlineAndOk() = runTest {
        val world = world()
        at(day = 112, Clock.at(21, 0))
        file(neighbour.id, Seat.COUNCILOR)
        game.act(Action.Sleep)
        val card = assertNotNull(world.ui.electionResults)
        assertNull(card.won)
        assertFalse(card.lost)
        assertTrue(card.notes.isEmpty())
        assertTrue(card.headline.startsWith("Chief: Rosa ("), card.headline)
        assertTrue(card.headline.contains("Council: "), card.headline)
    }

    @Test
    fun noOneFiledNoCard() = runTest {
        val world = world()
        at(day = 112, Clock.at(21, 0))
        game.act(Action.Sleep)
        assertNull(world.ui.electionResults)
    }

    @Test
    fun theHeadlineNamesTheChiefWithTheShareAndTheViewerFirstInTheCouncil() {
        val me = player
        val you = Holder.Player(me.id)
        val rosa = Holder.Villager("rosa")
        val ben = Holder.Villager("ben")
        val iris = Holder.Villager("iris")
        val dante = Holder.Villager("dante")
        val result = ElectionResult(
            year = 1,
            chief = RaceResult(Seat.CHIEF, 100, listOf(CandidateVotes(rosa, 58, 58)), listOf(rosa)),
            council = RaceResult(
                Seat.COUNCILOR,
                100,
                listOf(
                    CandidateVotes(you, 41, 41),
                    CandidateVotes(ben, 38, 38),
                    CandidateVotes(iris, 35, 35),
                    CandidateVotes(dante, 30, 30),
                ),
                listOf(you, ben, iris),
            ),
        )
        val card = electionResultsCard(state, result, me)
        assertEquals("Chief: Rosa (58%). Council: you (41%), Ben, Iris.", card.headline)
        assertEquals(Seat.COUNCILOR, card.won)
        assertEquals(
            listOf("You 41%", "Ben 38%", "Iris 35%", "Dante 30%"),
            card.details.last().rows,
        )
        assertEquals(listOf("Rosa 58%"), card.details.first().rows)
        assertEquals(2 * GameDate.DAYS_PER_YEAR, card.termEnds)
        assertEquals(
            "You took office: Councilor until Cool 28 next year.",
            tookOfficeToast(OathUi(Seat.COUNCILOR, 224)),
        )
    }

    // ---- People -------------------------------------------------------------------------------------------------

    @Test
    fun anOfficeHoldersRowSaysCouncilorOrChief() {
        val s = state
        assertEquals("Village Chief", s.roleWithOffice("rosa", "Village Chief"), "the role already says it")
        assertEquals("Councilor", s.roleWithOffice("ben", "Councilor"))
        assertEquals("Librarian · Councilor", s.roleWithOffice("iris", "Librarian"))
        assertEquals("Carpenter · Councilor", s.roleWithOffice("dante", "Carpenter"))
        assertEquals("Nurse", s.roleWithOffice("ivy", "Nurse"), "no seat, no change")
        val ivyChief = s.copy(offices = s.offices.copy(chief = Holder.Villager("ivy")))
        assertEquals("Nurse · Chief", ivyChief.roleWithOffice("ivy", "Nurse"))
    }

    private companion object {
        /** The test Village Hall's tiles (as FundBoardViewModelTest's). */
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_DESK = Tile(6, 2)
    }
}
