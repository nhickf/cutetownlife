package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlinx.serialization.Serializable

/**
 * A line of the Village Fund's book (CTL-934, D-1402 "The public ledger"): money in ([inflow]) or out. [entries] lines
 * keep each payment as a [FundEntry] too (the Out lines and donations); the rest only their season's total.
 */
@Serializable
enum class FundLine(val inflow: Boolean, val entries: Boolean) {
    /** Stall and plot rent ([MoneyFlow.RENT]). */
    RENT(inflow = true, entries = false),

    /** Permits: the livestock permit, the quarry pass ([MoneyFlow.PERMITS]). */
    PERMITS(inflow = true, entries = false),

    /** Sales tax on stall sales ([MoneyFlow.SALES_TAX]). */
    SALES_TAX(inflow = true, entries = false),

    /** Land tax, each season's last night ([MoneyFlow.LAND_TAX]). */
    LAND_TAX(inflow = true, entries = false),

    /** The marketplace board's fees ([MoneyFlow.BOARD_FEE]). */
    BOARD_FEES(inflow = true, entries = false),

    /** Festival stall rent ([MoneyFlow.FESTIVAL_STALL_RENT]). */
    FESTIVAL_STALL_RENT(inflow = true, entries = false),

    /**
     * Players' donations to the running project, money and goods' value (CTL-932): they pass through the fund into the
     * project, so each is also a [PROJECTS] payment by the donor.
     */
    DONATIONS(inflow = true, entries = true),

    /** Stone and gravel the fund bought ([Action.SellToFund], [MoneyFlow.FUND_SALES]). */
    STONE_AND_GRAVEL(inflow = false, entries = true),

    /** Festival contest prizes ([MoneyFlow.CONTEST_PRIZE]). */
    CONTEST_PRIZES(inflow = false, entries = true),

    /** Pesos into the running town project: the AI Chief's nightly share and the donations ([MoneyFlow.PROJECT_FUNDING]). */
    PROJECTS(inflow = false, entries = true),

    /** Player office holders' Sunday honoraria (CTL-936, [MoneyFlow.HONORARIUM]). */
    HONORARIA(inflow = false, entries = true),

    /** The fiesta budget paid the night before a festival (CTL-947, [MoneyFlow.FIESTA]), by the Treasurer. */
    FIESTA(inflow = false, entries = true),

    /** A player Treasurer's Sunday salary (CTL-947, [MoneyFlow.HONORARIUM]). */
    SALARIES(inflow = false, entries = true),

    /** What a scandal's hearing made an official pay back: the skim and its fine (CTL-958, [MoneyFlow.FINE]). */
    FINES(inflow = true, entries = true),

    /** The regional fair's prize for a category won (CTL-998, [MoneyFlow.FAIR_PRIZE]), by the winning entrant. */
    FAIR_PRIZE(inflow = true, entries = true),

    /** A town building's weekly upkeep and its arrears (CTL-1030, [MoneyFlow.UPKEEP]), by the village. */
    UPKEEP(inflow = false, entries = true),
}

/** The day rent, taxes, permits and fees ([FUND_INCOME]) reach the fund: each [MoneyFlow] and its [FundLine]. */
val FUND_INCOME_LINES: Map<MoneyFlow, FundLine> = mapOf(
    MoneyFlow.RENT to FundLine.RENT,
    MoneyFlow.PERMITS to FundLine.PERMITS,
    MoneyFlow.SALES_TAX to FundLine.SALES_TAX,
    MoneyFlow.LAND_TAX to FundLine.LAND_TAX,
    MoneyFlow.BOARD_FEE to FundLine.BOARD_FEES,
    MoneyFlow.FESTIVAL_STALL_RENT to FundLine.FESTIVAL_STALL_RENT,
)

/**
 * One payment in the book: on the night or day of [day], [pesos] on [line], by or to [who] (a player id, or
 * [FundBook.VILLAGE] for the fund's own nightly share to a project), for [project] when it went to one. Money out
 * names the Treasurer who approved it ([approvedBy], a villager or player id; CTL-947), null for money in and for
 * entries written before.
 */
@Serializable
data class FundEntry(
    val day: Int,
    val line: FundLine,
    val pesos: Long,
    val who: String,
    val project: TownProject? = null,
    val approvedBy: String? = null,
    /** False for a payment with no receipt behind it: a skim (CTL-958), the ledger's evidence. Saved entries have one. */
    val receipt: Boolean = true,
)

/**
 * One season of the book: it opened with [opening] pesos on [firstDay] (the season's first day) and [lines] are each
 * line's total so far. [closing] is the opening plus what came in less what went out.
 */
@Serializable
data class FundSeason(val firstDay: Int, val opening: Long, val lines: Map<FundLine, Long> = emptyMap()) {
    val totalIn: Long get() = lines.filterKeys { it.inflow }.values.sum()
    val totalOut: Long get() = lines.filterKeys { !it.inflow }.values.sum()
    val closing: Long get() = opening + totalIn - totalOut

    /** The line's total this season (0 when nothing moved on it). */
    fun total(line: FundLine): Long = lines[line] ?: 0L
}

/**
 * The Village Fund's public book (CTL-934, [GameState.fundBook]): [thisSeason] and [lastSeason] (null in a world's
 * first season) and the newest [MAX_ENTRIES] [entries] of the lines that keep them, oldest first. The night that turns
 * the season moves this season to last season and opens a new one at its closing balance ([rolled]).
 */
@Serializable
data class FundBook(
    val thisSeason: FundSeason,
    val lastSeason: FundSeason? = null,
    val entries: List<FundEntry> = emptyList(),
) {
    /** [pesos] on [line] this season, and an entry on [day] by [who] when the line keeps them. */
    fun written(
        line: FundLine,
        pesos: Long,
        day: Int,
        who: String,
        project: TownProject? = null,
        approvedBy: String? = null,
        receipt: Boolean = true,
    ): FundBook {
        if (pesos == 0L) return this
        val season = thisSeason.copy(lines = thisSeason.lines + (line to thisSeason.total(line) + pesos))
        val kept = if (line.entries) {
            (
                entries + FundEntry(
                    day,
                    line,
                    pesos,
                    who,
                    project,
                    approvedBy.takeIf { !line.inflow },
                    receipt,
                )
                ).takeLast(MAX_ENTRIES)
        } else {
            entries
        }
        return copy(thisSeason = season, entries = kept)
    }

    /** The new season from [firstDay]: this season becomes last season, the new one opens at its closing. */
    fun rolled(firstDay: Int): FundBook =
        copy(thisSeason = FundSeason(firstDay, thisSeason.closing), lastSeason = thisSeason)

    companion object {
        /** The entries kept, newest (CTL-934). */
        const val MAX_ENTRIES = 50

        /** [FundEntry.who] for the fund's own nightly share to a project (the Chief's). */
        const val VILLAGE = "village"

        /** An empty book for a fund holding [fund] on [date]: the season opens at [fund]. */
        fun opened(fund: Long, date: GameDate): FundBook =
            FundBook(FundSeason(firstDay = date.day - date.dayOfSeason + 1, opening = fund))
    }
}

/**
 * [pesos] on [line] into the Village Fund (an inflow) or out of it, written in the [GameState.fundBook] in the same
 * step, by [who] on today's date, money out approved by the Treasurer. Every change to [GameState.villageFund] goes through here.
 */
internal fun GameState.fundMoved(
    line: FundLine,
    pesos: Long,
    who: String,
    project: TownProject? = null,
    receipt: Boolean = true,
): GameState {
    if (pesos == 0L) return this
    return copy(
        villageFund = if (line.inflow) villageFund + pesos else villageFund - pesos,
        fundBook = fundBook.written(line, pesos, date.day, who, project, offices.treasurer.id, receipt),
    )
}

/**
 * A donation of [pesos] by [donor] to [project] (CTL-932): in on [FundLine.DONATIONS] and straight out on
 * [FundLine.PROJECTS], so the fund's balance doesn't change.
 */
internal fun GameState.donationBooked(donor: String, pesos: Long, project: TownProject): GameState = copy(
    fundBook = fundBook
        .written(FundLine.DONATIONS, pesos, date.day, donor, project)
        .written(FundLine.PROJECTS, pesos, date.day, donor, project, offices.treasurer.id),
)
