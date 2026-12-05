package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlinx.serialization.Serializable

/**
 * A micro-loan from the cooperative: [dailyPayment] comes out every night until [paymentsLeft] reaches 0, of
 * [days] payments in all (the term it was taken with). Each payment repays an even share of the [principal] (the
 * last one the rest); what's left of the payment is interest. [missedAny]: a payment was short (CTL-812), so paying
 * it off doesn't raise the credit score.
 */
@Serializable
data class Loan(
    val principal: Long,
    val dailyPayment: Long,
    val paymentsLeft: Int,
    val days: Int = Balance.DEFAULT.loanDays,
    val missedAny: Boolean = false,
) {
    /** The principal still owed: the [principal] less an even share for each payment made (rounded down). */
    val principalLeft: Long get() = principal - principal * (days - paymentsLeft) / days
}

/** The nightly payment for a loan of [principal], shown before it's taken: principal × 1.05 / 28, rounded up. */
fun Tunables.loanDailyPayment(principal: Long): Long {
    val total = principal * (100 + loanInterestPercent)
    val perDay = 100L * loanDays
    return (total + perDay - 1) / perDay
}

/** The most a player with [creditScore] may borrow: [Tunables.maxLoan], halved below a score of 7. */
fun Tunables.loanLimit(creditScore: Int): Long = if (creditScore < goodCreditScore) {
    maxLoan * lowCreditLimitPercent / 100
} else {
    maxLoan
}

/** A season's savings interest on its [lowestBalance]: 2%, rounded down. */
fun Tunables.savingsInterest(lowestBalance: Long): Long = lowestBalance * savingsInterestPercent / 100

/** True while the cooperative takes an [Tunables.errandCost]-long visit starting at [clock] (08:00, ending by 17:00). */
fun Tunables.cooperativeOpen(clock: Clock): Boolean =
    clock >= cooperativeOpens && clock.minutes + errandCost.minutes <= cooperativeCloses.minutes

internal fun GameState.deposit(actor: String, amount: Long): Outcome {
    val player = player(actor)
    return when {
        amount <= 0 -> reject(Rejection.InvalidAmount(amount))
        !tunables.cooperativeOpen(player.clock) -> reject(Rejection.CooperativeClosed)
        amount > player.cash -> reject(Rejection.NotEnoughCash(amount, player.cash))
        else -> spend(tunables.errandCost, actor) { it.copy(cash = it.cash - amount, savings = it.savings + amount) }
    }
}

/** Savings come back as cash, not income: withdrawing doesn't pay debt. */
internal fun GameState.withdraw(actor: String, amount: Long): Outcome {
    val player = player(actor)
    return when {
        amount <= 0 -> reject(Rejection.InvalidAmount(amount))
        !tunables.cooperativeOpen(player.clock) -> reject(Rejection.CooperativeClosed)
        amount > player.savings -> reject(Rejection.NotEnoughSavings(amount, player.savings))
        else -> spend(tunables.errandCost, actor) { it.copy(cash = it.cash + amount, savings = it.savings - amount) }
    }
}

/** One loan at a time, up to the credit score's limit. The principal goes to cash (it isn't income). */
internal fun GameState.takeLoan(actor: String, amount: Long): Outcome {
    val player = player(actor)
    val limit = tunables.loanLimit(player.creditScore)
    return when {
        amount <= 0 -> reject(Rejection.InvalidAmount(amount))

        !tunables.cooperativeOpen(player.clock) -> reject(Rejection.CooperativeClosed)

        player.loan != null -> reject(Rejection.LoanOutstanding(player.loan))

        amount > limit -> reject(Rejection.OverLoanLimit(amount, limit))

        else -> spend(tunables.errandCost, actor) {
            it.copy(
                cash = it.cash + amount,
                loan = Loan(amount, tunables.loanDailyPayment(amount), tunables.loanDays, tunables.loanDays),
            )
                .flow(MoneyFlow.LOAN_OUT, amount)
        }
    }
}

/**
 * The night's loan payment, after rent. What cash can't cover becomes debt (like rent, but it doesn't count towards
 * suspending the stall) and costs a credit score point. The loan ends after its last payment; paid off with no
 * payment missed, it raises the credit score by [Tunables.loanRepaidCreditBonus] (up to [Balance.MAX_CREDIT_SCORE]).
 */
internal fun Player.loanPaid(t: Tunables): Player {
    val loan = loan ?: return this
    val left = loan.paymentsLeft - 1
    val repaid = loan.principalLeft - (if (left > 0) loan.copy(paymentsLeft = left).principalLeft else 0)
    // A missed payment still counts as made: what cash can't cover moves to debt, so the flows stay whole.
    val charged = charge(loan.dailyPayment, unpaidRent = false)
        .flow(MoneyFlow.LOAN_REPAY, -repaid)
        .flow(MoneyFlow.LOAN_INTEREST, -(loan.dailyPayment - repaid))
    val missed = charged.debt > debt
    val next = if (left > 0) loan.copy(paymentsLeft = left, missedAny = loan.missedAny || missed) else null
    val score = when {
        missed -> (creditScore - t.missedPaymentCreditPenalty).coerceAtLeast(0)

        next == null && !loan.missedAny -> (creditScore + t.loanRepaidCreditBonus).coerceAtMost(
            Balance.MAX_CREDIT_SCORE,
        )

        else -> creditScore
    }
    return charged.copy(loan = next, creditScore = score)
}

/**
 * Tonight's savings balance counts towards the season's lowest; on the last night of the season (the night of
 * [date]) the interest on that lowest balance is added to savings and a new season starts counting.
 */
internal fun Player.savingsOvernight(t: Tunables, date: GameDate): Player {
    val lowest = minOf(lowestSavings ?: savings, savings)
    if (date.next().season == date.season) return copy(lowestSavings = lowest)
    val interest = t.savingsInterest(lowest)
    return copy(savings = savings + interest, lowestSavings = null).flow(MoneyFlow.SAVINGS_INTEREST, interest)
}
