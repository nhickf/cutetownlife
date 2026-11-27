package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlinx.serialization.Serializable

/**
 * A micro-loan from the cooperative: [dailyPayment] comes out every night until [paymentsLeft] reaches 0. Each
 * payment repays an even share of the [principal] (the last one the rest); what's left of the payment is interest.
 */
@Serializable
data class Loan(val principal: Long, val dailyPayment: Long, val paymentsLeft: Int) {
    /** The principal still owed: the [principal] less an even share for each payment made (rounded down). */
    val principalLeft: Long get() = principal - principal * (Balance.LOAN_DAYS - paymentsLeft) / Balance.LOAN_DAYS
}

/** The nightly payment for a loan of [principal], shown before it's taken: principal × 1.05 / 28, rounded up. */
fun loanDailyPayment(principal: Long): Long {
    val total = principal * (100 + Balance.LOAN_INTEREST_PERCENT)
    val perDay = 100L * Balance.LOAN_DAYS
    return (total + perDay - 1) / perDay
}

/** The most a player with [creditScore] may borrow: [Balance.MAX_LOAN], halved below a score of 7. */
fun loanLimit(creditScore: Int): Long = if (creditScore < Balance.GOOD_CREDIT_SCORE) {
    Balance.MAX_LOAN * Balance.LOW_CREDIT_LIMIT_PERCENT / 100
} else {
    Balance.MAX_LOAN
}

/** A season's savings interest on its [lowestBalance]: 2%, rounded down. */
fun savingsInterest(lowestBalance: Long): Long = lowestBalance * Balance.SAVINGS_INTEREST_PERCENT / 100

/** True while the cooperative takes a [Balance.ERRAND]-long visit starting at [clock] (08:00, ending by 17:00). */
fun cooperativeOpen(clock: Clock): Boolean =
    clock >= Balance.COOPERATIVE_OPENS && clock.minutes + Balance.ERRAND.minutes <= Balance.COOPERATIVE_CLOSES.minutes

internal fun GameState.deposit(actor: String, amount: Long): Outcome {
    val player = player(actor)
    return when {
        amount <= 0 -> reject(Rejection.InvalidAmount(amount))
        !cooperativeOpen(player.clock) -> reject(Rejection.CooperativeClosed)
        amount > player.cash -> reject(Rejection.NotEnoughCash(amount, player.cash))
        else -> spend(Balance.ERRAND, actor) { it.copy(cash = it.cash - amount, savings = it.savings + amount) }
    }
}

/** Savings come back as cash, not income: withdrawing doesn't pay debt. */
internal fun GameState.withdraw(actor: String, amount: Long): Outcome {
    val player = player(actor)
    return when {
        amount <= 0 -> reject(Rejection.InvalidAmount(amount))
        !cooperativeOpen(player.clock) -> reject(Rejection.CooperativeClosed)
        amount > player.savings -> reject(Rejection.NotEnoughSavings(amount, player.savings))
        else -> spend(Balance.ERRAND, actor) { it.copy(cash = it.cash + amount, savings = it.savings - amount) }
    }
}

/** One loan at a time, up to the credit score's limit. The principal goes to cash (it isn't income). */
internal fun GameState.takeLoan(actor: String, amount: Long): Outcome {
    val player = player(actor)
    val limit = loanLimit(player.creditScore)
    return when {
        amount <= 0 -> reject(Rejection.InvalidAmount(amount))

        !cooperativeOpen(player.clock) -> reject(Rejection.CooperativeClosed)

        player.loan != null -> reject(Rejection.LoanOutstanding(player.loan))

        amount > limit -> reject(Rejection.OverLoanLimit(amount, limit))

        else -> spend(Balance.ERRAND, actor) {
            it.copy(cash = it.cash + amount, loan = Loan(amount, loanDailyPayment(amount), Balance.LOAN_DAYS))
                .flow(MoneyFlow.LOAN_OUT, amount)
        }
    }
}

/**
 * The night's loan payment, after rent. What cash can't cover becomes debt (like rent, but it doesn't count towards
 * suspending the stall) and costs a credit score point. The loan ends after its last payment.
 */
internal fun Player.loanPaid(): Player {
    val loan = loan ?: return this
    val left = loan.paymentsLeft - 1
    val next = if (left > 0) loan.copy(paymentsLeft = left) else null
    val repaid = loan.principalLeft - (next?.principalLeft ?: 0)
    // A missed payment still counts as made: what cash can't cover moves to debt, so the flows stay whole.
    val charged = charge(loan.dailyPayment, unpaidRent = false)
        .flow(MoneyFlow.LOAN_REPAY, -repaid)
        .flow(MoneyFlow.LOAN_INTEREST, -(loan.dailyPayment - repaid))
    val missed = charged.debt > debt
    return charged.copy(
        loan = next,
        creditScore = if (missed) {
            (creditScore - Balance.MISSED_PAYMENT_CREDIT_PENALTY).coerceAtLeast(0)
        } else {
            creditScore
        },
    )
}

/**
 * Tonight's savings balance counts towards the season's lowest; on the last night of the season (the night of
 * [date]) the interest on that lowest balance is added to savings and a new season starts counting.
 */
internal fun Player.savingsOvernight(date: GameDate): Player {
    val lowest = minOf(lowestSavings ?: savings, savings)
    if (date.next().season == date.season) return copy(lowestSavings = lowest)
    val interest = savingsInterest(lowest)
    return copy(savings = savings + interest, lowestSavings = null).flow(MoneyFlow.SAVINGS_INTEREST, interest)
}
