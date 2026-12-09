package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.savingsInterest
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.pesos

/**
 * The running loan on the phone: the [amount] borrowed ("Loan ₱5,000"), the [payment] line, the bar's [fraction]
 * and its [paid] line ("9 of 28 nights paid"), and what's [left] to pay.
 */
data class PhoneLoan(val amount: String, val payment: String, val fraction: Float, val paid: String, val left: String)

/**
 * The red card the morning after a missed loan payment (D-205): the [title], the [lines] (how much, the debt, the
 * new credit score) and the [note] that the next income pays the debt first.
 */
data class MissedPaymentCard(val title: String, val lines: List<String>, val note: String)

/**
 * The phone's Bank app (CTL-827, D-205), read only: [cash] and [savings]; the season's [interest] rule and the
 * amount [interestSoFar]; the [loan] or [noLoan]; the [credit] line in its [creditTone]; the [debt] line, [debtRed]
 * while above 0; the [missed] card on the morning after a missed payment; the [counter] line under the disabled
 * Deposit / Withdraw buttons; and the Village [fund] row once the Fund board was looked at in the Hall (CTL-935).
 */
data class PhoneBank(
    val cash: String,
    val savings: String,
    val interest: String,
    val interestSoFar: String,
    val loan: PhoneLoan?,
    val noLoan: String?,
    val credit: String,
    val creditTone: Tone,
    val debt: String,
    val debtRed: Boolean,
    val missed: MissedPaymentCard?,
    val counter: String,
    val fund: PhoneFundRow? = null,
)

/** A loan payment missed last night (the VM's, not saved): seen on the morning of [day]. */
internal data class MissedPayment(val day: Int, val payment: Long, val scoreBefore: Int)

internal const val NO_LOAN = "No loan"
internal const val NEXT_INCOME_PAYS_DEBT = "Your next income pays the debt first."

/**
 * The Bank app for [player]; [missed] is last night's missed payment, shown only on its morning; [fundSeen] adds the
 * Village Fund row (CTL-935).
 */
internal fun GameState.phoneBank(player: Player, missed: MissedPayment?, fundSeen: Boolean = false): PhoneBank {
    val t = tunables
    val lastDay = GameDate(date.day + GameDate.DAYS_PER_SEASON - date.dayOfSeason)
    // The night counts tonight's balance too (savingsOvernight), so the lowest so far includes today's.
    val lowest = minOf(player.lowestSavings ?: player.savings, player.savings)
    val loan = player.loan?.let {
        val paid = it.days - it.paymentsLeft
        PhoneLoan(
            amount = "Loan ${pesos(it.principal)}",
            payment = "${pesos(it.dailyPayment)} each night",
            fraction = paid.toFloat() / it.days.coerceAtLeast(1),
            paid = "$paid of ${it.days} nights paid",
            left = "Left ${pesos(it.dailyPayment * it.paymentsLeft)}",
        )
    }
    val score = player.creditScore
    val cost = t.errandCost
    val visit = if (cost.stamina == 0) "${cost.minutes} min, no stamina" else costLabel(cost)
    return PhoneBank(
        cash = "Cash ${pesos(player.cash)}",
        savings = "Savings ${pesos(player.savings)}",
        interest = "Interest: ${t.savingsInterestPercent}% of the lowest savings this season, " +
            "paid on ${lastDay.dayLabel}",
        interestSoFar = "So far ${pesos(t.savingsInterest(lowest))}",
        loan = loan,
        noLoan = NO_LOAN.takeIf { loan == null },
        credit = "Credit score $score / ${Balance.MAX_CREDIT_SCORE}",
        creditTone = when {
            score < t.goodCreditScore -> Tone.Danger
            score < Balance.MAX_CREDIT_SCORE -> Tone.Warning
            else -> Tone.Info
        },
        debt = "Debt to the Village Fund ${pesos(player.debt)}",
        debtRed = player.debt > 0,
        missed = missed?.takeIf { it.day == date.day && it.payment > 0 }?.let {
            MissedPaymentCard(
                title = "Missed loan payment",
                lines = listOf(
                    "Last night's ${pesos(it.payment)} payment wasn't covered: it was added to your debt.",
                    "Debt now ${pesos(player.debt)}",
                    "Credit score ${it.scoreBefore} → $score",
                ),
                note = NEXT_INCOME_PAYS_DEBT,
            )
        },
        counter = "At the cooperative counter, ${hours(Counter.COOP_BANK).replace("–", " to ")} ($visit)",
        fund = if (fundSeen) phoneFundRow() else null,
    )
}
