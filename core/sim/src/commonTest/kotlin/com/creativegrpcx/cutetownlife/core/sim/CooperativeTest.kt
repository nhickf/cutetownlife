package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CooperativeTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.at(clock: Clock) = withPlayer { it.copy(clock = clock) }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    /** Sleeps [nights] nights; each morning the player is back at the cooperative's opening time. */
    private fun GameState.sleep(nights: Int): GameState {
        var state = this
        repeat(nights) { state = state.act(Action.Sleep).at(Balance.DEFAULT.cooperativeOpens) }
        return state
    }

    private val opening = GameState.new(seed = 1).withPlayer { it.copy(cash = 10_000) }.at(Clock.at(8, 0))

    @Test
    fun tenThousandSavedAllSeasonEarns200OnTheLastNight() {
        var state = opening.act(Action.Deposit(10_000))
        assertEquals(0, state.player.cash)

        state = state.sleep(27)
        assertEquals(GameDate(28), state.date)
        assertEquals(10_000, state.player.savings)
        assertEquals(0, state.lastNight!!.players.single().interest)

        state = state.sleep(1) // the night of day 28, the season's last
        assertEquals(10_200, state.player.savings)
        assertEquals(200, state.lastNight!!.players.single().interest)
        assertEquals(0, state.player.cash)
    }

    @Test
    fun interestIsPaidOnTheLowestBalanceOfTheSeason() {
        var state = opening.act(Action.Deposit(10_000)).sleep(9)
        state = state.act(Action.Withdraw(5_000)).sleep(1)
        state = state.act(Action.Deposit(5_000)).sleep(18)
        assertEquals(GameDate(29), state.date)
        assertEquals(10_100, state.player.savings) // 2% of ₱5,000, held on the night of day 10

        // The next season counts afresh: ₱10,100 held all season.
        state = state.sleep(28)
        assertEquals(10_100 + 202, state.player.savings)
    }

    @Test
    fun aDepositOnTheLastDayEarnsNothingThatSeason() {
        val state = opening.sleep(27).act(Action.Deposit(10_000)).sleep(1)
        assertEquals(10_000, state.player.savings)
    }

    @Test
    fun aVisitTakesTenMinutesAndNoStamina() {
        val state = opening.act(Action.Deposit(1_000))
        assertEquals(Clock.at(8, 10), state.player.clock)
        assertEquals(Balance.MAX_STAMINA, state.player.stamina)
        val back = state.act(Action.Withdraw(400))
        assertEquals(9_400, back.player.cash)
        assertEquals(600, back.player.savings)
    }

    @Test
    fun theCooperativeIsOpenFromEightUntilFive() {
        listOf(Clock.at(7, 50), Clock.at(16, 51), Clock.at(20, 0)).forEach { clock ->
            assertEquals(Rejection.CooperativeClosed, reduce(opening.at(clock), Action.Deposit(1)).rejection, "$clock")
        }
        assertTrue(reduce(opening.at(Clock.at(16, 50)), Action.TakeLoan(100)).accepted)
    }

    @Test
    fun badAmountsAreRejected() {
        assertEquals(Rejection.InvalidAmount(0), reduce(opening, Action.Deposit(0)).rejection)
        assertEquals(Rejection.InvalidAmount(-5), reduce(opening, Action.Withdraw(-5)).rejection)
        assertEquals(Rejection.InvalidAmount(0), reduce(opening, Action.TakeLoan(0)).rejection)
        assertEquals(Rejection.NotEnoughCash(10_001, 10_000), reduce(opening, Action.Deposit(10_001)).rejection)
        assertEquals(Rejection.NotEnoughSavings(1, 0), reduce(opening, Action.Withdraw(1)).rejection)
        assertEquals(Rejection.OverLoanLimit(5_001, 5_000), reduce(opening, Action.TakeLoan(5_001)).rejection)
    }

    @Test
    fun theDailyPaymentIsPrincipalTimes105Over28RoundedUp() {
        assertEquals(188, Balance.DEFAULT.loanDailyPayment(5_000)) // 187.5
        assertEquals(75, Balance.DEFAULT.loanDailyPayment(2_000)) // 75 exactly
        assertEquals(1, Balance.DEFAULT.loanDailyPayment(1))
    }

    @Test
    fun aFiveThousandLoanCharges188ANightFor28NightsThenEnds() {
        var state = opening.withPlayer { it.copy(cash = 1_000) }.act(Action.TakeLoan(5_000))
        assertEquals(6_000, state.player.cash)
        assertEquals(Loan(principal = 5_000, dailyPayment = 188, paymentsLeft = 28), state.player.loan)

        // Night 28 is the season's last: the land tax (CTL-407, 1% of the ₱20,800 house and tools) is due too.
        val landTax = 208L
        repeat(28) { night ->
            val before = state.player.cash
            state = state.sleep(1)
            val tax = if (night == 27) landTax else 0
            assertEquals(before - 188 - tax, state.player.cash, "night ${night + 1}")
            assertEquals(188, state.lastNight!!.players.single().loanPayment)
        }
        assertNull(state.player.loan)
        assertEquals(6_000 - 28 * 188L - landTax, state.player.cash)

        state = state.sleep(1)
        assertEquals(6_000 - 28 * 188L - landTax, state.player.cash)
        assertEquals(0, state.lastNight!!.players.single().loanPayment)
        assertEquals(Balance.MAX_CREDIT_SCORE, state.player.creditScore)
    }

    @Test
    fun oneLoanAtATime() {
        val state = opening.act(Action.TakeLoan(1_000))
        assertEquals(
            Rejection.LoanOutstanding(Loan(1_000, 38, 28)),
            reduce(state, Action.TakeLoan(500)).rejection,
        )
        // Once repaid, a new loan can be taken.
        assertTrue(reduce(state.sleep(28), Action.TakeLoan(500)).accepted)
    }

    @Test
    fun twoMissedPaymentsLowerTheCreditScoreTo8AndAtSixTheLimitIs2500() {
        var state = opening.act(Action.TakeLoan(5_000)).act(Action.Pay(-15_000)) // spent it all
        assertEquals(0, state.player.cash)

        state = state.sleep(2)
        assertEquals(8, state.player.creditScore)
        assertEquals(2 * 188, state.player.debt)
        assertEquals(0, state.player.cash)
        assertEquals(26, state.player.loan!!.paymentsLeft)

        assertEquals(5_000, Balance.DEFAULT.loanLimit(creditScore = 7))
        assertEquals(2_500, Balance.DEFAULT.loanLimit(creditScore = 6))
        val lowCredit = opening.withPlayer { it.copy(creditScore = 6) }
        assertEquals(Rejection.OverLoanLimit(2_501, 2_500), reduce(lowCredit, Action.TakeLoan(2_501)).rejection)
        assertTrue(reduce(lowCredit, Action.TakeLoan(2_500)).accepted)
    }

    @Test
    fun theCreditScoreNeverDropsBelowZero() {
        val state = opening.withPlayer { it.copy(creditScore = 0) }.act(Action.TakeLoan(100)).act(Action.Pay(-10_100))
        assertEquals(0, state.sleep(1).player.creditScore)
    }

    @Test
    fun theLoanPaymentComesAfterRentAndDoesNotSuspendTheStall() {
        var state = GameState.newVendor(seed = 1).at(Clock.at(8, 0)).act(Action.TakeLoan(5_000))
        state = state.withPlayer { it.copy(cash = 150) }.sleep(1)
        // Rent ₱100 is paid in full; ₱50 of the ₱188 payment is paid and ₱138 becomes debt.
        assertEquals(0, state.player.cash)
        assertEquals(138, state.player.debt)
        assertEquals(0, state.player.unpaidRentDays)
        assertEquals(9, state.player.creditScore)
        assertEquals(138, state.lastNight!!.players.single().debt)
    }

    @Test
    fun savingsAreNeverTakenForRentOrLoans() {
        var state = GameState.newVendor(seed = 1).at(Clock.at(8, 0)).act(Action.TakeLoan(5_000))
        state = state.act(Action.Deposit(state.player.cash)).sleep(1)
        assertEquals(7_000, state.player.savings) // the vendor's P2,000 and the loan
        assertEquals(100 + 188, state.player.debt)
        assertEquals(9, state.player.creditScore)
    }

    @Test
    fun aLoanRepaidWithNoMissRaisesTheCreditScoreByOne() {
        var state = opening.withPlayer { it.copy(creditScore = 8) }.act(Action.TakeLoan(1_000))
        state = state.sleep(27)
        assertEquals(8, state.player.creditScore) // not before the last payment
        state = state.sleep(1)
        assertNull(state.player.loan)
        assertEquals(9, state.player.creditScore)
    }

    @Test
    fun aRepaidLoanNeverRaisesTheScorePastTen() {
        val state = opening.act(Action.TakeLoan(1_000)).sleep(28)
        assertNull(state.player.loan)
        assertEquals(Balance.MAX_CREDIT_SCORE, state.player.creditScore)
    }

    @Test
    fun aLoanWithAMissedPaymentRaisesNothingWhenRepaid() {
        var state = opening.withPlayer { it.copy(creditScore = 8) }.act(Action.TakeLoan(1_000))
        val cash = state.player.cash
        state = state.withPlayer { it.copy(cash = 0) }.sleep(1) // the first payment (₱38) is missed
        assertEquals(7, state.player.creditScore)
        assertTrue(state.player.loan!!.missedAny)
        state = state.withPlayer { it.copy(cash = cash) }.sleep(27)
        assertNull(state.player.loan)
        assertEquals(7, state.player.creditScore)
    }

    @Test
    fun aMissOnTheLastPaymentRaisesNothing() {
        var state = opening.withPlayer { it.copy(creditScore = 8) }.act(Action.TakeLoan(1_000)).sleep(27)
        state = state.withPlayer { it.copy(cash = 0, savings = 0) }.sleep(1)
        assertNull(state.player.loan)
        assertEquals(7, state.player.creditScore)
    }

    @Test
    fun aLoanSavedBeforeTheMissFlagLoadsAsNoMiss() {
        val state = opening.act(Action.TakeLoan(2_000))
        val json = SaveCodec.encode(state).replace(Regex(",\\s*\"missedAny\"\\s*:\\s*(true|false)"), "")
        val decoded = SaveCodec.decode(json) as DecodeResult.Ok
        assertEquals(false, decoded.state.players.single().loan!!.missedAny)
        assertEquals(state, decoded.state)
    }

    @Test
    fun savingsAndLoansSurviveASave() {
        val state = opening.act(Action.Deposit(4_000)).act(Action.TakeLoan(2_000)).sleep(3)
        val decoded = SaveCodec.decode(SaveCodec.encode(state))
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), decoded)
    }
}
