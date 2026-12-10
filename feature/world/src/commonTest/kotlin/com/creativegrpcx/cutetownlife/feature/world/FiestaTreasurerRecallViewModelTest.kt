package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.CouncilResult
import com.creativegrpcx.cutetownlife.core.sim.FundEntry
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Proposal
import com.creativegrpcx.cutetownlife.core.sim.Recall
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.text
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
 * The fiesta budget, the Treasurer and recall on screen (CTL-948, D-1402): the desk's two rows and their pages, the
 * proposal's words, the Offices sheet's Treasurer and recall button, the recall card in Messages and its vote, the
 * result, and the Fund board's lines.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FiestaTreasurerRecallViewModelTest {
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

    /** A worker on day 40 (Rainy 12), 10:00 (the Hall is open), elected Chief; the Fund holds ₱20,000; no notices. */
    @BeforeTest
    fun aChief() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        fake.update { it.copy(date = GameDate(40), villageFund = 20_000) }
        human { it.copy(clock = Clock.at(10, 0), stamina = 500, inbox = emptyList()) }
        chief()
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val state get() = fake.game.value!!.state

    /** An AI neighbour's player id and name. */
    private val neighbour get() = state.players.first { !it.human }

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private fun chief() {
        val id = fake.game.value!!.player.id
        fake.update { it.copy(offices = it.offices.copy(chief = Holder.Player(id))) }
        human { it.copy(office = Office(Seat.CHIEF, 112)) }
    }

    /** A neighbour is the Chief: the player isn't. */
    private fun neighbourChief() {
        val id = neighbour.id
        fake.update { it.copy(offices = it.offices.copy(chief = Holder.Player(id))) }
        human { it.copy(office = null) }
    }

    private fun WorldViewModel.toDesk() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
    }

    private fun WorldViewModel.openDesk(): ChiefDeskUi {
        toDesk()
        onAction(WorldAction.OpenChiefDesk)
        return assertNotNull(ui.chiefDesk)
    }

    private fun WorldViewModel.openOffices(): OfficesUi {
        toDesk()
        onAction(WorldAction.OpenOffices)
        return assertNotNull(ui.offices)
    }

    private fun WorldViewModel.openHall(): MessageThread {
        onAction(WorldAction.OpenPhone)
        onAction(WorldAction.OpenPhoneApp(PhoneApp.Messages))
        onAction(WorldAction.OpenMessagesThread(NoticeFrom.VILLAGE_HALL))
        val messages = (ui.phone as PhoneSheet.MessagesApp).messages
        return messages.threads.first { it.from == NoticeFrom.VILLAGE_HALL }
    }

    private val WorldViewModel.thread
        get() = (ui.phone as PhoneSheet.MessagesApp).messages.threads.first { it.from == NoticeFrom.VILLAGE_HALL }

    // ---- The desk's rows ----------------------------------------------------------------------------------------

    @Test
    fun theDeskEndsWithTheFiestaBudgetAndTheTreasurer() = runTest {
        val desk = world().openDesk()
        assertEquals(8, desk.rows.size, "the next project, five rates, then the two new rows")
        val fiesta = desk.rows[6]
        assertEquals(DeskPage.Fiesta, fiesta.page)
        assertEquals("Fiesta budget", fiesta.title)
        assertEquals("₱0 a festival", fiesta.value)
        val treasurer = desk.rows[7]
        assertEquals(DeskPage.Treasurer, treasurer.page)
        assertEquals("Treasurer", treasurer.title)
        assertEquals("Carmen", treasurer.value)
    }

    // ---- The fiesta budget --------------------------------------------------------------------------------------

    @Test
    fun theFiestaBudgetStepsWithinItsRange() = runTest {
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskFiesta)
        var page = assertNotNull(world.ui.chiefDesk?.fiesta)
        assertEquals("₱0 → ₱0 a festival", page.amounts)
        assertEquals("−₱500", page.down.label)
        assertEquals("+₱500", page.up.label)
        assertFalse(page.down.enabled, "₱0 is the bottom")
        assertEquals("₱0 to ₱5,000", page.limit)
        assertEquals("No extra buyers", page.buyers)
        assertFalse(page.send.enabled)
        assertEquals("Pick a new budget", page.send.why)

        world.onAction(WorldAction.StepDeskBudget(up = false))
        assertEquals("₱0 to ₱5,000", world.ui.toast?.message, "a Disabled step toasts the range")

        repeat(3) { world.onAction(WorldAction.StepDeskBudget(up = true)) }
        page = assertNotNull(world.ui.chiefDesk?.fiesta)
        assertEquals("₱0 → ₱1,500 a festival", page.amounts)
        assertEquals("+3% buyers that day", page.buyers)
        assertTrue(page.down.enabled && page.up.enabled)
        assertNull(page.limit)
        assertTrue(page.send.enabled)
        assertEquals(
            listOf("Paid the night before, from the Fund above ₱3,000.", "Contest prizes stay the same."),
            page.notes,
        )

        repeat(10) { world.onAction(WorldAction.StepDeskBudget(up = true)) }
        page = assertNotNull(world.ui.chiefDesk?.fiesta)
        assertEquals("₱0 → ₱5,000 a festival", page.amounts, "₱5,000 is the top")
        assertEquals("+10% buyers that day", page.buyers)
        assertFalse(page.up.enabled)
        assertEquals("₱0 to ₱5,000", page.up.why)
    }

    @Test
    fun theFiestaPageNamesTheNextFestival() = runTest {
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskFiesta)
        val (name, day) = assertNotNull(state.nextFestival())
        assertTrue(day.day > 40)
        assertEquals("Next festival: $name, ${day.dayLabel}", world.ui.chiefDesk?.fiesta?.festival)

        fake.update { it.copy(date = GameDate(1)) }
        assertEquals("Next festival: Summer Fruit Fair, Dry 10", world.ui.chiefDesk?.fiesta?.festival)
    }

    @Test
    fun sendingAFiestaBudgetProposesIt() = runTest {
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskFiesta)
        repeat(3) { world.onAction(WorldAction.StepDeskBudget(up = true)) }
        world.onAction(WorldAction.SendToCouncil)
        assertEquals(Action.ProposeChange(Change.FiestaBudget(1_500)), game.sent.last())
        val desk = assertNotNull(world.ui.chiefDesk)
        assertEquals(DeskPage.Home, desk.page)
        assertEquals("Sent: Fiesta budget ₱1,500. Votes close tonight.", desk.open)
    }

    @Test
    fun aFiestaBudgetPassesAndToastsTheMorningAfter() = runTest {
        // The Fund holds ₱20,000 (≥ ₱5,000): the AI councilors back a raise (3–0).
        fake.update {
            it.copy(proposal = Proposal(1, Change.FiestaBudget(1_500), by = player.id, day = 40), nextProposalId = 2)
        }
        val world = world()
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        assertEquals("The council approved a ₱1,500 fiesta budget (3–0).", world.ui.toast?.message)
        assertEquals(1_500L, state.fiestaBudget)
        assertEquals("₱1,500 a festival", state.chiefDesk(player, ChiefDeskView()).rows[6].value)
    }

    // ---- The Treasurer ------------------------------------------------------------------------------------------

    @Test
    fun theTreasurerPageListsWhoMayBeNamed() = runTest {
        human { it.copy(reputation = 7) }
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskTreasurer)
        val page = assertNotNull(world.ui.chiefDesk?.treasurer)
        assertEquals("Now: Carmen", page.now)
        val you = page.rows.first()
        assertEquals(Holder.Player(player.id), you.holder, "players with reputation come first")
        assertEquals(player.name, you.name)
        assertEquals("You · Reputation 7", you.detail)
        assertTrue(page.rows.none { it.holder == Holder.Villager("carmen") }, "not the Treasurer now")
        assertTrue(page.rows.any { it.holder == Holder.Villager("rosa") })
        assertTrue(page.rows.none { it.holder is Holder.Player && it.holder.id != player.id }, "neighbours at 0")
        assertEquals("Villagers, or players with reputation 5. A player earns ₱300 a week.", page.note)
        assertFalse(page.send.enabled)
        assertEquals("Pick a Treasurer", page.send.why)
    }

    @Test
    fun aPlayerBelowTheReputationIsNotListed() = runTest {
        human { it.copy(reputation = 4) }
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskTreasurer)
        val page = assertNotNull(world.ui.chiefDesk?.treasurer)
        assertTrue(page.rows.none { it.holder == Holder.Player(player.id) })
    }

    @Test
    fun pickingAndSendingATreasurerProposesIt() = runTest {
        human { it.copy(reputation = 7) }
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskTreasurer)
        world.onAction(WorldAction.SelectDeskTreasurer(Holder.Player(player.id)))
        val page = assertNotNull(world.ui.chiefDesk?.treasurer)
        assertTrue(page.rows.first().selected)
        assertTrue(page.send.enabled)
        world.onAction(WorldAction.SendToCouncil)
        assertEquals(Action.ProposeChange(Change.Treasurer(Holder.Player(player.id))), game.sent.last())
        assertEquals("Sent: Treasurer: ${player.name}. Votes close tonight.", world.ui.chiefDesk?.open)
    }

    @Test
    fun theCouncilCardAndToastNameAPlayerTreasurer() = runTest {
        human { it.copy(reputation = 7, office = Office(Seat.COUNCILOR, 112)) }
        val id = player.id
        fake.update {
            it.copy(
                offices = it.offices.copy(
                    chief = Holder.Villager("rosa"),
                    council = listOf(Holder.Player(id), Holder.Villager("iris"), Holder.Villager("dante")),
                ),
                proposal = Proposal(1, Change.Treasurer(Holder.Player(id)), by = "rosa", day = 40),
            )
        }
        val world = world()
        val card = assertNotNull(world.openHall().vote)
        assertEquals("Chief Rosa proposes ${player.name} as Treasurer.", card.lines[1])
        assertEquals(
            "The council approved ${player.name} as Treasurer (3–0).",
            councilResultToast(
                CouncilResult(
                    Change.Treasurer(Holder.Player(id)),
                    yes = 3,
                    no = 0,
                    abstained = 0,
                    passed = true,
                    by = "rosa",
                ),
                GameDate(40),
                player.name,
            ),
        )
        assertEquals(
            "The council approved Lita as Treasurer (3–0).",
            councilResultToast(
                CouncilResult(
                    Change.Treasurer(Holder.Villager("lita")),
                    yes = 3,
                    no = 0,
                    abstained = 0,
                    passed = true,
                    by = "rosa",
                ),
                GameDate(40),
            ),
        )
    }

    @Test
    fun theOfficesSheetListsTheTreasurer() = runTest {
        val offices = world().openOffices()
        assertEquals("Treasurer: Carmen", offices.treasurer)
    }

    // ---- Recall ---------------------------------------------------------------------------------------------------

    @Test
    fun noRecallButtonUnderAVillagerChief() = runTest {
        fake.update { it.copy(offices = it.offices.copy(chief = Holder.Villager("rosa"))) }
        human { it.copy(office = null) }
        assertNull(world().openOffices().recall)
    }

    @Test
    fun thePlayerChiefSeesTheCountButNoButton() = runTest {
        fake.update { it.copy(recallAskers = listOf("someone")) }
        val recall = assertNotNull(world().openOffices().recall)
        assertEquals(listOf("1 of 3 has asked"), recall.lines)
        assertNull(recall.ask)
    }

    @Test
    fun askingForARecallCountsAndThenWaits() = runTest {
        neighbourChief()
        val world = world()
        var recall = assertNotNull(world.openOffices().recall)
        assertEquals(listOf("0 of 3 have asked"), recall.lines)
        val ask = assertNotNull(recall.ask)
        assertEquals("Ask for a recall", ask.label)
        assertTrue(ask.enabled)

        world.onAction(WorldAction.AskRecall)
        assertEquals(Action.AskRecall, game.sent.last())
        assertEquals("You asked for a recall (1 of 3 has asked).", world.ui.toast?.message)
        recall = assertNotNull(world.ui.offices?.recall)
        assertEquals(listOf("1 of 3 has asked"), recall.lines)
        assertFalse(recall.ask!!.enabled)
        assertEquals("You asked", recall.ask!!.why)

        val count = game.sent.size
        world.onAction(WorldAction.AskRecall)
        assertEquals(count, game.sent.size, "a Disabled button sends nothing")
        assertEquals("You asked", world.ui.toast?.message)
    }

    @Test
    fun theThirdAskerOpensTheRecall() = runTest {
        neighbourChief()
        fake.update { it.copy(recallAskers = listOf("a", "b")) }
        val world = world()
        world.openOffices()
        world.onAction(WorldAction.AskRecall)
        assertEquals("The recall vote is open.", world.ui.toast?.message)
        val recall = assertNotNull(world.ui.offices?.recall)
        assertEquals(listOf("Recall vote open · closes Rainy 19", "Vote on your phone, in Messages."), recall.lines)
        assertNull(recall.ask)
    }

    @Test
    fun theHallClosedDisablesTheButton() = runTest {
        neighbourChief()
        human { it.copy(clock = Clock.at(18, 0)) }
        val recall = assertNotNull(world().openOffices().recall)
        assertFalse(recall.ask!!.enabled)
        assertEquals("Hall open 8:00 to 17:00", recall.ask!!.why)
    }

    @Test
    fun anOpenRecallIsACardInTheHallThread() = runTest {
        neighbourChief()
        fake.update { it.copy(recall = Recall(chief = neighbour.id, opened = 40, closesOn = 47)) }
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        val home = (world.ui.phone as PhoneSheet.Home).home
        assertEquals("1", home.tiles.first { it.app == PhoneApp.Messages }.badge)
        world.onAction(WorldAction.OpenPhone)
        val card = assertNotNull(world.openHall().recall)
        assertEquals(
            listOf(
                "Recall vote.",
                "Three players asked to recall Chief ${neighbour.name}.",
                "Vote by Rainy 19; a majority of voters removes the Chief.",
            ),
            card.lines,
        )
        assertTrue(card.lines.all { it.length <= 70 })
        assertTrue(card.canVote)
        assertNull(card.voted)
    }

    @Test
    fun keepAndRecallSendTheVote() = runTest {
        neighbourChief()
        fake.update { it.copy(recall = Recall(chief = neighbour.id, opened = 40, closesOn = 47)) }
        val world = world()
        world.openHall()
        assertTrue(world.ui.phoneGlow, "the recall waits for a vote")
        world.onAction(WorldAction.VoteOnRecall(keep = true))
        assertEquals(Action.RecallVote(keep = true), game.sent.last())
        assertEquals("You voted to keep.", world.ui.toast?.message)
        val card = assertNotNull(world.thread.recall)
        assertFalse(card.canVote)
        assertEquals("You voted to keep.", card.voted)
        assertEquals(0, world.thread.unread)

        val count = game.sent.size
        world.onAction(WorldAction.VoteOnRecall(keep = false))
        assertEquals(count, game.sent.size, "one vote")
    }

    @Test
    fun theChiefSeesTheCardButDoesNotVote() = runTest {
        fake.update { it.copy(recall = Recall(chief = player.id, opened = 40, closesOn = 47)) }
        val world = world()
        val card = assertNotNull(world.openHall().recall)
        assertFalse(card.canVote)
        assertEquals("The Chief doesn't vote on a recall.", card.voted)
        assertTrue(card.lines[1].endsWith("Chief ${player.name}."))
    }

    @Test
    fun aPassedRecallToastsAndReachesMessages() = runTest {
        neighbourChief()
        fake.update {
            it.copy(
                recall = Recall(chief = neighbour.id, opened = 33, closesOn = 40, votes = mapOf(player.id to false)),
            )
        }
        val name = neighbour.name
        val world = world()
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        assertEquals("Recalled: Chief $name (1–0). Chief now: Rosa.", world.ui.toast?.message)
        assertEquals(Holder.Villager("rosa"), state.offices.chief)
        val notice = player.inbox.last { it.kind == NoticeKind.RECALL_RESULT }
        assertEquals("The Chief was recalled (1–0). Chief now: Rosa.", notice.text())
        assertNull(world.openHall().recall, "the card goes with the recall")
    }

    @Test
    fun aKeptChiefStays() = runTest {
        neighbourChief()
        fake.update {
            it.copy(recall = Recall(chief = neighbour.id, opened = 33, closesOn = 40, votes = mapOf(player.id to true)))
        }
        val name = neighbour.name
        val world = world()
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        assertEquals("Chief $name stays (0–1).", world.ui.toast?.message)
    }

    // ---- The Fund board -------------------------------------------------------------------------------------------

    @Test
    fun theFundBoardNamesTheTreasurerOnMoneyOut() {
        val viewer = player
        val fiesta = FundEntry(39, FundLine.FIESTA, 1_500, who = "carmen", approvedBy = "carmen")
        assertEquals("Rainy 11 · ₱1,500 · by Carmen", state.fundEntryText(fiesta, viewer))
        val salary = FundEntry(35, FundLine.SALARIES, 300, who = viewer.id, approvedBy = viewer.id)
        assertEquals("Rainy 7 · ₱300 · to you", state.fundEntryText(salary, viewer))
        val prize = FundEntry(30, FundLine.CONTEST_PRIZES, 800, who = viewer.id, approvedBy = "carmen")
        assertEquals("Rainy 2 · ₱800 · to you · approved by Carmen", state.fundEntryText(prize, viewer))
        assertEquals("Fiesta budget", FundLine.FIESTA.label)
        assertEquals("Salaries", FundLine.SALARIES.label)
    }

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)

        val BY_THE_DESK = Tile(6, 2)
    }
}
