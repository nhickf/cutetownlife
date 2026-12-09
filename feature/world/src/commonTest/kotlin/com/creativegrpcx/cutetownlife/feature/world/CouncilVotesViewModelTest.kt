package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Proposal
import com.creativegrpcx.cutetownlife.core.sim.Rate
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.projectCost
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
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
 * Council votes on screen (CTL-940, D-1402): the vote card in Messages for a player Councilor (a project's and a
 * rate's words, No / Yes, the voted state), the badge and the phone's glow, Today's line, and the open proposal on the
 * Offices sheet for anyone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CouncilVotesViewModelTest {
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

    /** A worker on day 40 (Rainy 12), 10:00, on the council with Iris and Dante under Chief Rosa; no notices. */
    @BeforeTest
    fun aCouncilor() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        fake.update { it.copy(date = GameDate(40), villageFund = 20_000) }
        human {
            it.copy(clock = Clock.at(10, 0), stamina = 500, inbox = emptyList(), office = Office(Seat.COUNCILOR, 112))
        }
        val id = player.id
        fake.update {
            it.copy(
                offices = it.offices.copy(
                    chief = Holder.Villager("rosa"),
                    council = listOf(Holder.Player(id), Holder.Villager("iris"), Holder.Villager("dante")),
                ),
            )
        }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val state get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    /** Rosa proposes the covered market today. */
    private fun rosaProposesTheMarket(votes: Map<String, Boolean> = emptyMap()) = fake.update {
        it.copy(
            proposal = Proposal(
                1,
                Change.NextProject(TownProject.COVERED_MARKET),
                by = "rosa",
                day = 40,
                votes = votes,
            ),
        )
    }

    /** Ben takes the player's seat. */
    private fun offTheCouncil() = fake.update {
        it.copy(
            offices = it.offices.copy(
                council = listOf(Holder.Villager("ben"), Holder.Villager("iris"), Holder.Villager("dante")),
            ),
        )
    }

    private fun WorldViewModel.openHall(): MessageThread {
        onAction(WorldAction.OpenPhone)
        onAction(WorldAction.OpenPhoneApp(PhoneApp.Messages))
        onAction(WorldAction.OpenMessagesThread(NoticeFrom.VILLAGE_HALL))
        val messages = (ui.phone as PhoneSheet.MessagesApp).messages
        assertEquals(NoticeFrom.VILLAGE_HALL, messages.open)
        return messages.threads.first { it.from == NoticeFrom.VILLAGE_HALL }
    }

    private val WorldViewModel.home get() = (ui.phone as PhoneSheet.Home).home

    // ---- The card's words -----------------------------------------------------------------------------------------

    @Test
    fun aProjectCardNamesTheChiefTheProjectAndItsCost() = runTest {
        rosaProposesTheMarket(votes = mapOf("someone" to true))
        val cost = pesos(state.projectCost(TownProject.COVERED_MARKET))
        val thread = world().openHall()
        val card = assertNotNull(thread.vote, "a Councilor gets the card even with no notices in the thread")
        assertEquals(
            listOf(
                "Council vote.",
                "Chief Rosa proposes the covered market: $cost from the Fund.",
                "Votes close tonight; 1 of 3 has voted.",
            ),
            card.lines,
        )
        assertEquals("Rainy 12", card.day)
        assertTrue(card.canVote)
        assertNull(card.voted)
        assertEquals("Chief Rosa proposes the covered market: $cost from the Fund.", thread.lastLine)
        assertEquals(1, thread.unread, "the card waits: one unread")
        card.lines.forEach { assertTrue(it.length <= 70, it) }
    }

    @Test
    fun aRateCardSaysItStartsNextSeason() = runTest {
        val juan = state.players.first { !it.human }.id
        fake.update { s ->
            s.copy(
                players = s.players.map { if (it.id == juan) it.copy(name = "Juan") else it },
                offices = s.offices.copy(chief = Holder.Player(juan)),
                proposal = Proposal(2, Change.Rate(Rate.STALL_RENT, 110), by = juan, day = 40),
            )
        }
        val card = assertNotNull(world().openHall().vote)
        assertEquals("Chief Juan proposes stall rent 110% from next season.", card.lines[1])
        assertEquals("Votes close tonight; 0 of 3 have voted.", card.lines[2])
    }

    // ---- Voting ---------------------------------------------------------------------------------------------------

    @Test
    fun yesSendsCouncilVoteAndTheCardSaysSo() = runTest {
        rosaProposesTheMarket()
        val world = world()
        world.openHall()
        world.onAction(WorldAction.VoteOnProposal(yes = true))
        assertEquals(Action.CouncilVote(1, true), game.sent.last())
        assertEquals(mapOf(player.id to true), state.proposal!!.votes)

        val card = assertNotNull((world.ui.phone as PhoneSheet.MessagesApp).messages.threads.first().vote)
        assertFalse(card.canVote, "No / Yes go once voted")
        assertEquals("You voted yes.", card.voted)
        assertEquals("Votes close tonight; 1 of 3 has voted.", card.lines[2])
        assertEquals("You voted yes.", world.ui.toast?.message)

        world.onAction(WorldAction.VoteOnProposal(yes = false))
        assertEquals(1, game.sent.count { it is Action.CouncilVote }, "a second vote sends nothing")
    }

    @Test
    fun noIsANoVote() = runTest {
        rosaProposesTheMarket()
        val world = world()
        world.openHall()
        world.onAction(WorldAction.VoteOnProposal(yes = false))
        assertEquals(Action.CouncilVote(1, false), game.sent.last())
        assertEquals("You voted no.", (world.ui.phone as PhoneSheet.MessagesApp).messages.threads.first().vote?.voted)
    }

    // ---- Badge, glow, Today ---------------------------------------------------------------------------------------

    @Test
    fun anUnvotedCardCountsAsUnreadOnTheBadgeAndTheGlow() = runTest {
        rosaProposesTheMarket()
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertEquals("1", world.home.tiles.first { it.app == PhoneApp.Messages }.badge)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageDaily))
        assertTrue(world.ui.phoneGlow, "today's paper is read, but the vote still waits")

        world.onAction(WorldAction.VoteOnProposal(yes = true))
        assertFalse(world.ui.phoneGlow, "voted: nothing glows")
        world.onAction(WorldAction.PhoneBackToHome)
        assertNull(world.home.tiles.first { it.app == PhoneApp.Messages }.badge)
    }

    @Test
    fun todayInTheVillageNamesTheVoteForACouncilor() = runTest {
        rosaProposesTheMarket()
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertTrue("Council vote today: the covered market" in world.home.village, world.home.village.toString())

        val rate = state.copy(proposal = Proposal(3, Change.Rate(Rate.SALES_TAX, 90), by = "rosa", day = 40))
        assertTrue("Council vote today: sales tax 90%" in rate.villageToday(player))
    }

    @Test
    fun someoneOffTheCouncilGetsNoCardBadgeOrTodayLine() = runTest {
        rosaProposesTheMarket()
        offTheCouncil()
        human { it.copy(office = null) }
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertNull(world.home.tiles.first { it.app == PhoneApp.Messages }.badge)
        assertTrue(world.home.village.none { it.startsWith("Council vote") })
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Messages))
        assertTrue((world.ui.phone as PhoneSheet.MessagesApp).messages.threads.isEmpty())
        world.onAction(WorldAction.VoteOnProposal(yes = true))
        assertTrue(game.sent.none { it is Action.CouncilVote })
    }

    @Test
    fun noProposalNoCard() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertNull(world.home.tiles.first { it.app == PhoneApp.Messages }.badge)
        assertFalse(world.home.village.any { it.startsWith("Council vote") })
    }

    // ---- The Offices sheet ----------------------------------------------------------------------------------------

    @Test
    fun theOfficesSheetListsTheOpenProposalForAnyone() = runTest {
        rosaProposesTheMarket(votes = mapOf(player.id to true))
        offTheCouncil()
        human { it.copy(office = null) }
        val cost = pesos(state.projectCost(TownProject.COVERED_MARKET))
        val world = world()
        world.onAction(WorldAction.Moved(ORE_ROW_DOOR))
        world.onAction(WorldAction.Moved(BY_THE_DESK))
        world.onAction(WorldAction.OpenOffices)
        val offices = assertNotNull(world.ui.offices)
        assertEquals(
            listOf(
                "Council vote today: the covered market",
                "Chief Rosa proposes the covered market: $cost from the Fund.",
                "Votes so far: 1 yes, 0 no · 2 to vote tonight",
            ),
            offices.proposal,
        )

        fake.update { it.copy(proposal = null) }
        assertTrue(assertNotNull(world.ui.offices).proposal.isEmpty(), "no proposal, no rows")
    }

    private companion object {
        /** The test Village Hall's tiles (as OfficesViewModelTest's). */
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_DESK = Tile(6, 2)
    }
}
