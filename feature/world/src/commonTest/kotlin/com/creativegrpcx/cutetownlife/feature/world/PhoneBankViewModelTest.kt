package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Loan
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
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

/** The phone's Bank app (CTL-827, D-205), on the real engine. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneBankViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    @BeforeTest
    fun aNewFisher() = runTest { game.newGame(1, NewGame(role = Role.FISHER)) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.bank get() = (state.value.phone as PhoneSheet.BankApp).bank

    private val player get() = game.game.value!!.player

    private fun human(change: (Player) -> Player) {
        game.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun WorldViewModel.openBank() {
        onAction(WorldAction.OpenPhone)
        onAction(WorldAction.OpenPhoneApp(PhoneApp.Bank))
    }

    @Test
    fun withoutALoanTheBankSaysNoLoanAndTheCounter() = runTest {
        human { it.copy(cash = 3_000, savings = 1_200, lowestSavings = 800, loan = null, debt = 0) }
        val world = world()
        world.openBank()

        val bank = world.bank
        assertNull(world.state.value.toast, "the Bank opens: no 'Coming soon'")
        assertEquals("Cash ₱3,000", bank.cash)
        assertEquals("Savings ₱1,200", bank.savings)
        // Dry 1: the season's last day is Dry 28; 2% of the lowest so far (₱800) is ₱16.
        assertEquals("Interest: 2% of the lowest savings this season, paid on Dry 28", bank.interest)
        assertEquals("So far ₱16", bank.interestSoFar)
        assertNull(bank.loan)
        assertEquals("No loan", bank.noLoan)
        assertEquals("Credit score 10 / 10", bank.credit)
        assertEquals(Tone.Info, bank.creditTone)
        assertEquals("Debt to the Village Fund ₱0", bank.debt)
        assertFalse(bank.debtRed)
        assertNull(bank.missed)
        assertEquals("At the cooperative counter, 08:00 to 17:00 (10 min, no stamina)", bank.counter)

        world.onAction(WorldAction.PhoneBackToHome)
        assertTrue(world.state.value.phone is PhoneSheet.Home)
    }

    @Test
    fun aRunningLoanShowsItsAmountPaymentBarAndWhatIsLeft() = runTest {
        human { it.copy(loan = Loan(5_000, 188, paymentsLeft = 19, days = 28)) }
        val world = world()
        world.openBank()

        val loan = assertNotNull(world.bank.loan)
        assertNull(world.bank.noLoan)
        assertEquals("Loan ₱5,000", loan.amount)
        assertEquals("₱188 each night", loan.payment)
        assertEquals("9 of 28 nights paid", loan.paid)
        assertEquals(9f / 28, loan.fraction)
        assertEquals("Left ₱3,572", loan.left)
    }

    @Test
    fun debtIsRedAndALowCreditScoreTakesItsTone() = runTest {
        human { it.copy(debt = 376, creditScore = 6) }
        val world = world()
        world.openBank()

        assertEquals("Debt to the Village Fund ₱376", world.bank.debt)
        assertTrue(world.bank.debtRed)
        assertEquals("Credit score 6 / 10", world.bank.credit)
        assertEquals(Tone.Danger, world.bank.creditTone, "below 7 the limit halves")
        human { it.copy(creditScore = 9) }
        assertEquals(Tone.Warning, world.bank.creditTone)
    }

    @Test
    fun theMorningAfterAMissedPaymentShowsTheRedCardThatDayOnly() = runTest {
        val world = world()
        human { it.copy(cash = 0, savings = 0, loan = Loan(5_000, 188, 28, 28)) }
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        assertEquals(9, player.creditScore)

        world.openBank()
        val card = assertNotNull(world.bank.missed)
        assertEquals("Missed loan payment", card.title)
        assertEquals(
            listOf(
                "Last night's ₱188 payment wasn't covered: it was added to your debt.",
                "Debt now ₱${player.debt}",
                "Credit score 10 → 9",
            ),
            card.lines,
        )
        assertTrue(player.debt >= 188)
        assertEquals("Your next income pays the debt first.", card.note)
        assertTrue(world.bank.debtRed)
        assertEquals(Tone.Warning, world.bank.creditTone)

        // The next day the card is gone (the debt line stays red).
        game.update { it.copy(date = GameDate(it.date.day + 1)) }
        assertNull(world.bank.missed)
    }

    @Test
    fun aPaidPaymentShowsNoCard() = runTest {
        val world = world()
        human { it.copy(cash = 5_000, loan = Loan(5_000, 188, 28, 28)) }
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)

        world.openBank()
        assertNull(world.bank.missed)
        assertEquals("1 of 28 nights paid", world.bank.loan?.paid)
    }
}
