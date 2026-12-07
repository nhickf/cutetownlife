package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Loan
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Stall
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

/** The cooperative's bank window through the world screen, on the real engine (CTL-812, D-205). */
@OptIn(ExperimentalCoroutinesApi::class)
class BankViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            // Today's auto-claim (CTL-880) is not what these tests send.
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun aNewFisher() = runTest { fake.newGame(1, NewGame(role = Role.FISHER)) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private suspend fun at(clock: Clock) {
        game.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    /** Into the cooperative, along to the bank window, talk to Carmen, then Shop. */
    private fun WorldViewModel.openBank(): BankSheet {
        onAction(WorldAction.Moved(COOP_DOOR))
        assertEquals("cooperative", ui.map?.id)
        onAction(WorldAction.Moved(AT_THE_BANK))
        assertEquals(Verb.Talk, ui.inReach?.verb)
        assertNull(ui.inReach?.blocked)
        onAction(WorldAction.Use)
        val talk = assertNotNull(ui.talk)
        assertEquals(Counter.COOP_BANK, talk.counter)
        assertEquals("Carmen", talk.name)
        assertEquals("A good day starts with a plan. What's yours?", talk.line)
        onAction(WorldAction.Shop)
        return assertNotNull(ui.bank)
    }

    @Test
    fun aDepositOverTheCashIsRefusedWithBothAmounts() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.openBank()
        world.onAction(WorldAction.SetBankAmount(5_000))
        assertEquals("Deposit ₱5,000", world.ui.bank?.money?.button)

        world.onAction(WorldAction.Deposit)

        assertEquals(listOf<Action>(Action.Talk("carmen"), Action.Deposit(5_000)), game.sent)
        assertEquals("You have ₱3,000 in cash; a deposit of ₱5,000 is more.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(3_000, player.cash)
        assertEquals(0, player.savings)
    }

    @Test
    fun aWithdrawalOverTheSavingsIsRefusedWithBothAmounts() = runTest {
        at(Clock.at(9, 0))
        human { it.copy(savings = 200) }
        val world = world()
        world.openBank()
        world.onAction(WorldAction.ChooseBankTab(BankTab.Withdraw))
        assertEquals(200, world.ui.bank?.money?.amount, "the default is what the savings hold, up to 500")
        world.onAction(WorldAction.SetBankAmount(700))
        world.onAction(WorldAction.Withdraw)

        assertEquals("You have ₱200 in savings; a withdrawal of ₱700 is more.", world.ui.toast?.message)
        assertEquals(200, player.savings)
    }

    @Test
    fun aCleanDepositMovesCashToSavings() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        val sheet = world.openBank()
        assertEquals(BankTab.Save, sheet.tab)
        assertEquals("Open 08:00–17:00.", sheet.hours)
        assertEquals(Tone.Info, sheet.tone)
        assertEquals("Cash ₱3,000", sheet.cash)
        assertEquals("Savings ₱0", sheet.savings)
        val money = assertNotNull(sheet.money)
        assertEquals(500, money.amount, "the default is ₱500")
        assertEquals(listOf("₱500", "₱1,500", "All"), money.chips.map { it.label })
        assertEquals(listOf(true, false, false), money.chips.map { it.selected })
        assertEquals("10 min · no stamina", money.cost)
        assertNull(money.warning, "no loan or stall: nothing is due tonight")

        world.onAction(WorldAction.SetBankAmount(1_500))
        val chosen = assertNotNull(world.ui.bank?.money)
        assertEquals("Deposit ₱1,500", chosen.button)
        assertEquals("Cash after ₱1,500", chosen.cashAfter)
        assertEquals("Savings after ₱1,500", chosen.savingsAfter)
        world.onAction(WorldAction.Deposit)

        assertEquals(listOf<Action>(Action.Talk("carmen"), Action.Deposit(1_500)), game.sent)
        assertEquals(1_500, player.cash)
        assertEquals(1_500, player.savings)
        assertEquals("Deposited ₱1,500. Savings: ₱1,500.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals("Cash ₱1,500", world.ui.bank?.cash)
        assertEquals(500, world.ui.bank?.money?.amount, "the amount resets after a deposit")

        world.onAction(WorldAction.ChooseBankTab(BankTab.Withdraw))
        world.onAction(WorldAction.SetBankAmount(1_500))
        world.onAction(WorldAction.Withdraw)
        assertEquals(3_000, player.cash)
        assertEquals(0, player.savings)
    }

    @Test
    fun theBankWarnsWhenTonightsBillsWouldNotBeCovered() = runTest {
        at(Clock.at(9, 0))
        human { it.copy(stall = Stall(), loan = Loan(5_000, 188, 28, 28)) }
        val world = world()
        world.openBank()
        world.onAction(WorldAction.SetBankAmount(2_000))
        assertNull(world.ui.bank?.money?.warning, "₱1,000 stays in the wallet; ₱288 is due")

        world.onAction(WorldAction.SetBankAmount(2_800))
        assertEquals(
            "Tonight's rent and loan payment come from cash: keep at least ₱288 in your wallet",
            world.ui.bank?.money?.warning,
        )
    }

    @Test
    fun withALoanRunningTheLoanTabShowsItsProgressAndNoSizes() = runTest {
        at(Clock.at(9, 0))
        human { it.copy(loan = Loan(5_000, 188, 19, 28), debt = 40) }
        val world = world()
        world.openBank()
        world.onAction(WorldAction.ChooseBankTab(BankTab.Loan))

        val part = assertNotNull(world.ui.bank?.loan)
        assertNull(part.offer)
        assertEquals(0, part.offer?.chips?.size ?: 0)
        assertEquals("Credit score 10 / 10", part.credit)
        assertEquals("Debt to the Village Fund ₱40", part.debt)
        val running = assertNotNull(part.running)
        assertEquals("9 of 28 paid · left ₱3,572", running.progress)
        assertEquals("₱188 each night", running.payment)
        assertEquals("One loan at a time", running.note)
        assertEquals(9f / 28f, running.fraction)

        world.onAction(WorldAction.TakeLoan)
        assertEquals(1, game.sent.count { it is Action.TakeLoan })
        assertEquals(
            "You have a loan already: ₱5,000, 19 payments left. One loan at a time.",
            world.ui.toast?.message,
        )
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(19, player.loan?.paymentsLeft)
    }

    @Test
    fun aLoanOnOfferShowsTheLimitTheCostAndBorrows() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.openBank()
        world.onAction(WorldAction.ChooseBankTab(BankTab.Loan))

        val offer = assertNotNull(world.ui.bank?.loan?.offer)
        assertEquals("Limit ₱5,000 (credit 10 / 10)", offer.limit)
        assertNull(offer.creditNote)
        assertEquals(listOf("₱1,000", "₱2,500", "₱5,000"), offer.chips.map { it.label })
        assertEquals(listOf(false, false, true), offer.chips.map { it.selected }, "the largest allowed")
        assertEquals("Each night, for 28 nights ₱188", offer.payment)
        assertEquals("In total ₱5,264", offer.total)
        assertEquals("Interest ₱264", offer.interest)
        assertEquals("Borrow ₱5,000", offer.button)
        assertTrue(
            offer.terms.startsWith("A missed payment becomes debt to the Village Fund and costs 1 credit point."),
        )

        world.onAction(WorldAction.SetBankAmount(1_000))
        assertEquals("Borrow ₱1,000", world.ui.bank?.loan?.offer?.button)
        world.onAction(WorldAction.TakeLoan)

        assertEquals(listOf<Action>(Action.Talk("carmen"), Action.TakeLoan(1_000)), game.sent)
        assertEquals(4_000, player.cash)
        assertEquals(28, player.loan?.paymentsLeft)
        assertNotNull(world.ui.bank?.loan?.running)
    }

    @Test
    fun atCreditSixTheLimitIsHalvedAndOnlyTwoSizesShow() = runTest {
        at(Clock.at(9, 0))
        human { it.copy(creditScore = 6) }
        val world = world()
        world.openBank()
        world.onAction(WorldAction.ChooseBankTab(BankTab.Loan))

        val offer = assertNotNull(world.ui.bank?.loan?.offer)
        assertEquals("Limit ₱2,500 (credit 6 / 10)", offer.limit)
        assertEquals("Below credit 7 the limit is halved", offer.creditNote)
        assertEquals(listOf("₱1,000", "₱2,500"), offer.chips.map { it.label })
        assertEquals("Borrow ₱2,500", offer.button)
        assertEquals("Credit score 6 / 10", world.ui.bank?.loan?.credit)
    }

    @Test
    fun theBankIsClosedBeforeEightAndAfterTenToFive() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(COOP_DOOR))
        world.onAction(WorldAction.Moved(AT_THE_BANK))
        assertTrue(world.ui.clerks.isEmpty(), "Carmen isn't at her window yet")
        val closed = assertNotNull(world.ui.inReach?.blocked)
        assertEquals("Closed", closed.label)
        assertEquals("Carmen: The cooperative opens at eight. Open 08:00–17:00.", closed.detail)
        world.onAction(WorldAction.Use)
        assertNull(world.ui.talk)

        val early = fake.game.value!!.let { it.state.bankSheet(it.player, BankTab.Save, null) }
        assertEquals("The cooperative opens at eight. Open 08:00–17:00.", early.hours)
        assertEquals(Tone.Danger, early.tone)
        assertFalse(early.canUse)

        at(Clock.at(16, 55))
        val late = fake.game.value!!.let { it.state.bankSheet(it.player, BankTab.Loan, null) }
        assertEquals("The cooperative opens at eight. Open 08:00–17:00.", late.hours)
        assertFalse(late.canUse)
        assertEquals("Closed", world.ui.inReach?.blocked?.label)
        assertFalse(game.sent.any { it is Action.Deposit || it is Action.Withdraw || it is Action.TakeLoan })
    }

    @Test
    fun carmenStandsOnceAtTheBankWindowWhileTheCooperativeIsOpen() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.onAction(WorldAction.Moved(COOP_DOOR))
        val clerk = world.ui.clerks.single()
        assertEquals("Carmen", clerk.name)
        assertEquals("carmen", clerk.look)
        assertEquals(world.ui.map?.spawns?.get("clerk-bank"), clerk.at, "the bank window wins")
    }

    @Test
    fun aMissedLoanPaymentIsTheMorningCardsFirstLine() = runTest {
        val world = world()
        human { it.copy(cash = 0, savings = 0, loan = Loan(5_000, 188, 28, 28)) }
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)

        assertEquals(9, player.creditScore)
        val morning = assertNotNull(world.ui.morning)
        assertEquals(
            "Missed the ₱188 loan payment: it was added to your debt. Credit score 9.",
            morning.today.first(),
        )
        assertTrue(morning.today.size <= MORNING_LINES)
    }

    @Test
    fun aPaidLoanPaymentAddsNoMorningLine() = runTest {
        val world = world()
        human { it.copy(loan = Loan(5_000, 188, 28, 28)) }
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)

        assertEquals(27, player.loan?.paymentsLeft)
        assertTrue(world.ui.morning?.today.orEmpty().none { it.startsWith("Missed") })
    }

    private companion object {
        val COOP_DOOR = Tile(9, 0)
        val AT_THE_BANK = Tile(5, 3)
    }
}
