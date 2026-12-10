package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.insuranceRefusal
import com.creativegrpcx.cutetownlife.core.sim.insuredOn
import com.creativegrpcx.cutetownlife.core.sim.loanDailyPayment
import com.creativegrpcx.cutetownlife.core.sim.loanLimit
import com.creativegrpcx.cutetownlife.core.sim.seasonStart
import com.creativegrpcx.cutetownlife.core.sim.stallRentNow
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.pesos

/** The bank window's tabs (D-205): put money in savings, take it out, the micro-loan, and crop insurance (CTL-847). */
enum class BankTab(val label: String) {
    Save("Save"),
    Withdraw("Withdraw"),
    Loan("Loan"),
    Insure("Insure"),
}

/** A quick amount (or loan size): its [label] ("₱500", "All"), the [amount] it sets, and whether it is [selected]. */
data class BankChip(val label: String, val amount: Long, val selected: Boolean)

/**
 * The Save and Withdraw tabs: the [amount] and its [label], the most it can be ([max], at least 1), the quick [chips],
 * the [cashAfter] and [savingsAfter] lines, the [warning] about tonight's bills (null when it doesn't apply), the
 * [cost] line and the [button] ("Deposit ₱1,500"). [step] is what the minus and plus buttons move it by.
 */
data class BankMoney(
    val amount: Long,
    val label: String,
    val max: Long,
    val step: Long,
    val chips: List<BankChip>,
    val cashAfter: String,
    val savingsAfter: String,
    val warning: String?,
    val cost: String,
    val button: String,
)

/** A loan running: its [progress] ("9 of 28 paid · left ₱3,572"), the [payment] line, the bar's [fraction], the [note]. */
data class LoanRunning(val progress: String, val payment: String, val fraction: Float, val note: String)

/**
 * A loan on offer: the [limit] line, the [creditNote] below credit 7 (else null), the size [chips] (only those within
 * the limit), the [amount] chosen, what it costs ([payment] each night, the [total], the [interest]), the [terms]
 * for a missed payment, the [cost] line and the [button] ("Borrow ₱5,000").
 */
data class LoanOffer(
    val limit: String,
    val creditNote: String?,
    val chips: List<BankChip>,
    val amount: Long,
    val payment: String,
    val total: String,
    val interest: String,
    val terms: String,
    val cost: String,
    val button: String,
)

/**
 * The Insure tab (CTL-847): the [season] it covers ("Covers Rainy · Year 1"), the [price] line ("₱180 a plot · 4 plots ·
 * ₱720"; null in a season without a policy), what it [pays], the [buyBy] line ("Until Rainy 3"), [insured] once bought
 * (the [status] then says so), else the engine's reason it can't be bought today in [status] (null: it can), the
 * [cost] line and the [button] ("Buy · ₱720"), enabled only when [canBuy].
 */
data class InsurePart(
    val season: String,
    val price: String?,
    val pays: String,
    val buyBy: String?,
    val insured: Boolean,
    val status: String?,
    val cost: String,
    val button: String,
    val canBuy: Boolean,
)

/**
 * The Loan tab: the [credit] line ("Credit score 9 / 10"), the [debt] line while the player owes the Village Fund,
 * and either the [running] loan or the [offer] of a new one.
 */
data class LoanPart(val credit: String, val debt: String?, val running: LoanRunning?, val offer: LoanOffer?)

/**
 * The cooperative's bank window (CTL-812, D-205): the [hours] line in its [tone], the [tab] open, the [cash] and
 * [savings] lines, whether the visit can go ahead ([canUse]: while open; the engine refuses the rest with its
 * reason), and the tab's part: [money] on Save and Withdraw, [loan] on Loan, [insure] on Insure (CTL-847).
 */
data class BankSheet(
    val hours: String,
    val tone: Tone,
    val tab: BankTab,
    val canUse: Boolean,
    val cash: String,
    val savings: String,
    val money: BankMoney? = null,
    val loan: LoanPart? = null,
    val insure: InsurePart? = null,
)

/** The bank window for [player] on [tab], with the [amount] they set (null: the tab's default). */
fun GameState.bankSheet(player: Player, tab: BankTab, amount: Long?): BankSheet {
    val open = isOpen(Counter.COOP_BANK, player.clock)
    val hours = if (open) {
        "Open ${hours(Counter.COOP_BANK)}."
    } else {
        "${shopkeeper(Counter.COOP_BANK).closedLine} Open ${hours(Counter.COOP_BANK)}."
    }
    return BankSheet(
        hours = hours,
        tone = if (open) Tone.Info else Tone.Danger,
        tab = tab,
        canUse = open,
        cash = "Cash ${pesos(player.cash)}",
        savings = "Savings ${pesos(player.savings)}",
        money = if (tab == BankTab.Save || tab == BankTab.Withdraw) bankMoney(player, tab, amount) else null,
        loan = if (tab == BankTab.Loan) loanPart(player, amount) else null,
        insure = if (tab == BankTab.Insure) insurePart(player, open) else null,
    )
}

/** "10 min · no stamina": what a visit to the window costs. */
private fun GameState.visitCost(): String {
    val cost = tunables.errandCost
    return if (cost.stamina == 0) "${cost.minutes} min · no stamina" else costLabel(cost)
}

/** What tonight takes from the wallet: the loan's payment and the stall's rent (the night's CASH_FLOWS step). */
internal fun GameState.tonightsBills(player: Player): Long =
    (player.loan?.dailyPayment ?: 0L) + (if (player.stall != null) stallRentNow() else 0L)

private fun GameState.bankMoney(player: Player, tab: BankTab, amount: Long?): BankMoney {
    val saving = tab == BankTab.Save
    val max = (if (saving) player.cash else player.savings).coerceAtLeast(1)
    val chosen = (amount ?: minOf(DEFAULT_AMOUNT, max)).coerceAtLeast(1)
    val cashAfter = if (saving) player.cash - chosen else player.cash + chosen
    val savingsAfter = if (saving) player.savings + chosen else player.savings - chosen
    val bills = tonightsBills(player)
    val warning = "Tonight's rent and loan payment come from cash: keep at least ${pesos(bills)} in your wallet"
        .takeIf { saving && bills > 0 && cashAfter < bills }
    val chips = (
        listOf(500L, 1_500L).filter { it <= max }.map { BankChip(pesos(it), it, chosen == it) } +
            BankChip("All", max, chosen == max && chosen !in listOf(500L, 1_500L))
        )
    return BankMoney(
        amount = chosen,
        label = pesos(chosen),
        max = max,
        step = AMOUNT_STEP,
        chips = chips,
        cashAfter = "Cash after ${pesos(cashAfter.coerceAtLeast(0))}",
        savingsAfter = "Savings after ${pesos(savingsAfter.coerceAtLeast(0))}",
        warning = warning,
        cost = visitCost(),
        button = "${if (saving) "Deposit" else "Withdraw"} ${pesos(chosen)}",
    )
}

private fun GameState.loanPart(player: Player, amount: Long?): LoanPart {
    val t = tunables
    val credit = "Credit score ${player.creditScore} / ${Balance.MAX_CREDIT_SCORE}"
    val debt = "Debt to the Village Fund ${pesos(player.debt)}".takeIf { player.debt > 0 }
    val loan = player.loan
    if (loan != null) {
        val paid = loan.days - loan.paymentsLeft
        return LoanPart(
            credit = credit,
            debt = debt,
            running = LoanRunning(
                progress = "$paid of ${loan.days} paid · left ${pesos(loan.dailyPayment * loan.paymentsLeft)}",
                payment = "${pesos(loan.dailyPayment)} each night",
                fraction = paid.toFloat() / loan.days.coerceAtLeast(1),
                note = "One loan at a time",
            ),
            offer = null,
        )
    }
    val limit = t.loanLimit(player.creditScore)
    val sizes = LOAN_SIZES.filter { it <= limit }
    val chosen = amount?.takeIf { it in sizes } ?: sizes.maxOrNull() ?: limit
    val payment = t.loanDailyPayment(chosen)
    val total = payment * t.loanDays
    return LoanPart(
        credit = credit,
        debt = debt,
        running = null,
        offer = LoanOffer(
            limit = "Limit ${pesos(limit)} (credit ${player.creditScore} / ${Balance.MAX_CREDIT_SCORE})",
            creditNote = "Below credit ${t.goodCreditScore} the limit is halved"
                .takeIf { player.creditScore < t.goodCreditScore },
            chips = sizes.map { BankChip(pesos(it), it, it == chosen) },
            amount = chosen,
            payment = "Each night, for ${t.loanDays} nights ${pesos(payment)}",
            total = "In total ${pesos(total)}",
            interest = "Interest ${pesos(total - chosen)}",
            terms = "A missed payment becomes debt to the Village Fund and costs ${t.missedPaymentCreditPenalty} " +
                "credit point${if (t.missedPaymentCreditPenalty == 1) "" else "s"}. " +
                "Your next income pays debt first. A loan never takes your house or tools.",
            cost = visitCost(),
            button = "Borrow ${pesos(chosen)}",
        ),
    )
}

/**
 * The Insure tab for [player] while the window is [open] or not: this season's premium a plot (after inflation, as the
 * engine charges it) × the plots leased, and the engine's own refusal ([insuranceRefusal]) as the status line.
 */
private fun GameState.insurePart(player: Player, open: Boolean): InsurePart {
    val t = tunables.insurance
    val perPlot = t.premiumPerPlot[date.season]?.let { inflated(it) }
    val plots = player.plots.size
    val total = (perPlot ?: 0L) * plots
    val insured = player.insuredOn(date)
    val refusal = insuranceRefusal(player)
    val lastDay = GameDate(seasonStart(date).day + t.buyByDay - 1)
    return InsurePart(
        season = "Covers ${date.season.label} · Year ${date.year}",
        price = perPlot?.let {
            "${pesos(it)} a plot · ${if (plots == 1) "1 plot" else "$plots plots"} · ${pesos(total)}"
        },
        pays = "Pays back ${percentWords(t.payoutPercent)} of what a storm takes from your field",
        buyBy = "Until ${lastDay.dayLabel}".takeIf { perPlot != null },
        insured = insured,
        status = if (insured) "Insured for this season" else refusal?.let { insuranceRefusalLine(it) },
        cost = visitCost(),
        button = if (insured) "Insured" else "Buy · ${pesos(total)}",
        canBuy = open && refusal == null,
    )
}

/** "half" at 50, else "N%". */
private fun percentWords(percent: Int): String = if (percent == 50) "half" else "$percent%"

/** The engine's crop insurance refusals as the player reads them (the Insure tab's status line and the toast). */
internal fun insuranceRefusalLine(rejection: Rejection): String = when (rejection) {
    Rejection.AlreadyInsured -> "Insured for this season"

    is Rejection.TooLateToInsure -> "Too late: crop insurance is sold on a season's first ${rejection.buyByDay} days"

    Rejection.NothingToInsure -> "You lease no plots: there is no field to insure"

    Rejection.NoStormRisk -> "No storms expected this season"

    is Rejection.NotEnoughCash ->
        "You have ${pesos(rejection.available)} in cash; the premium is ${pesos(rejection.needed)}"

    else -> "You can't buy crop insurance now"
}

/**
 * The morning after a night whose loan payment ([payment]) went unpaid: the card's first line says it became debt,
 * with the credit score the morning shows ([score]). No line for a payment of 0.
 */
internal fun MorningCard.withMissedPayment(payment: Long, score: Int): MorningCard {
    if (payment <= 0) return this
    val line = "Missed the ${pesos(payment)} loan payment: it was added to your debt. Credit score $score."
    return copy(today = (listOf(line) + today).take(MORNING_LINES))
}

/** The loan sizes a player may pick (D-205); only those within the limit show. */
private val LOAN_SIZES = listOf(1_000L, 2_500L, 5_000L)

/** What a new deposit or withdrawal starts at, at most. */
private const val DEFAULT_AMOUNT = 500L

/** What the minus and plus buttons move the amount by. */
private const val AMOUNT_STEP = 100L
