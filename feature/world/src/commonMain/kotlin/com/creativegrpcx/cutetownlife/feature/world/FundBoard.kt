package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.FundBook
import com.creativegrpcx.cutetownlife.core.sim.FundEntry
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.FundSeason
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.ui.NO_RECEIPT
import com.creativegrpcx.cutetownlife.core.ui.UPKEEP_TITLE
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.title

// The Fund board (CTL-935, D-1402 "The public ledger"): the chief desk's read-only view of core:sim's FundBook, and the
// phone's Bank app row that opens the same board once the player has looked at it in the Village Hall.

/** The chief desk's third button, beside Projects and Permits (D-1401's name). */
internal const val FUND_BOARD_BUTTON = "Fund board"

/** The sheet's title. */
internal const val FUND_BOARD_TITLE = "The Fund board"

/** The board's two tabs. */
enum class FundBoardTab(val label: String) {
    ThisSeason("This season"),
    LastSeason("Last season"),
}

/** What the board shows: the [tab] and the [line] whose entries are listed (null: the lines). VM memory, not saved. */
data class FundBoardView(val tab: FundBoardTab = FundBoardTab.ThisSeason, val line: FundLine? = null)

/** A line of the board: its [label] ("Sales tax") and the season's total [pesos]. */
data class FundLineRow(val line: FundLine, val label: String, val pesos: String)

/**
 * A line's entries (a tap on a line): the [title] ("Town projects · ₱15,000"), one text a payment, newest first
 * ("Dry 12 · road repair · ₱6,400 · by the Chief"), or [note] when the line keeps only its total or nothing is listed.
 */
data class FundEntriesUi(
    val line: FundLine,
    val title: String,
    val entries: List<String>,
    val note: String?,
    /** CTL-943: **Note it** for a reporter with an open project lead, on the project money lines; null otherwise. */
    val noteIt: String? = null,
)

/**
 * The Fund board (CTL-935): the [tab] chosen ([lastSeasonOpen] false in a world's first season, the tab disabled),
 * the [season] it shows ("Dry · Year 1"), the [opening] balance, the [inLines] and [outLines] with [totalIn] and
 * [totalOut], the [closing] balance at the bottom; [open] a line's entries in place of the lines. Read only.
 */
data class FundBoardUi(
    val tab: FundBoardTab,
    val lastSeasonOpen: Boolean,
    val season: String,
    val opening: String,
    val inLines: List<FundLineRow>,
    val totalIn: String,
    val outLines: List<FundLineRow>,
    val totalOut: String,
    val closing: String,
    val open: FundEntriesUi?,
)

/** The phone Bank app's Village Fund row (CTL-935): the [balance] and this season's [season] in and out. */
data class PhoneFundRow(val balance: String, val season: String)

internal const val FUND_TOTAL_ONLY = "Paid by many: the board keeps this line's total for the season."
internal const val FUND_NO_ENTRIES = "Nothing on this line this season."
internal const val FUND_ENTRIES_PRUNED = "Older payments are no longer listed."

/** A line's name on the board. */
val FundLine.label: String
    get() = when (this) {
        FundLine.RENT -> "Rent"
        FundLine.PERMITS -> "Permits"
        FundLine.SALES_TAX -> "Sales tax"
        FundLine.LAND_TAX -> "Land tax"
        FundLine.BOARD_FEES -> "Board fees"
        FundLine.FESTIVAL_STALL_RENT -> "Festival stall rent"
        FundLine.DONATIONS -> "Donations"
        FundLine.STONE_AND_GRAVEL -> "Stone and gravel"
        FundLine.CONTEST_PRIZES -> "Contest prizes"
        FundLine.PROJECTS -> "Town projects"
        FundLine.HONORARIA -> "Honoraria"
        FundLine.FIESTA -> "Fiesta budget"
        FundLine.SALARIES -> "Salaries"
        FundLine.FINES -> "Fines"
        FundLine.FAIR_PRIZE -> "Regional fair prizes"
        FundLine.UPKEEP -> UPKEEP_TITLE
    }

/** "Dry · Year 1" for the season opening on [FundSeason.firstDay]. */
internal val FundSeason.seasonTitle: String
    get() = GameDate(firstDay).let { "${it.season.label} · Year ${it.year}" }

/** Whether [entry] was paid in [season] (its 28 days from the first). */
internal fun FundSeason.holds(entry: FundEntry): Boolean =
    entry.day >= firstDay && entry.day < firstDay + GameDate.DAYS_PER_SEASON

/** A name on the board: the fund's own share "the Chief", [viewer] "you", a player's or a villager's name, else the id. */
private fun GameState.fundName(id: String, viewer: Player): String = when (id) {
    FundBook.VILLAGE -> "the Chief"
    viewer.id -> "you"
    else -> players.firstOrNull { it.id == id }?.name ?: Roster.byId(id)?.name ?: id
}

/**
 * Who paid or was paid, as the board says it ([fundName]). Money in, into a project and the fiesta budget (paid by the
 * Treasurer, CTL-947) is "by"; the rest of the money out is "to".
 */
internal fun GameState.fundWho(entry: FundEntry, viewer: Player): String {
    val name = fundName(entry.who, viewer)
    val by = entry.line.inflow || entry.line == FundLine.PROJECTS || entry.line == FundLine.FIESTA
    return if (by) "by $name" else "to $name"
}

/**
 * One payment as a line of text: "Dry 12 · road repair · ₱6,400 · by the Chief", and "approved by Carmen" on money out
 * the Treasurer approved (CTL-948; not when the Treasurer is the one named). No project: no middle part.
 */
internal fun GameState.fundEntryText(entry: FundEntry, viewer: Player): String = listOfNotNull(
    GameDate(entry.day).dayLabel,
    entry.project?.title?.lowercase(),
    pesos(entry.pesos),
    // CTL-1031: the village's own upkeep reads "Rainy 7 · health center · ₱500", nobody named.
    fundWho(entry, viewer).takeUnless { entry.line == FundLine.UPKEEP && entry.who == FundBook.VILLAGE },
    entry.approvedBy?.takeIf { it != entry.who }?.let { "approved by ${fundName(it, viewer)}" },
    NO_RECEIPT.takeUnless { entry.receipt },
).joinToString(" · ")

/** The Fund board for [viewer] at [view] (the last season falls back to this one while there is none). */
fun GameState.fundBoard(viewer: Player, view: FundBoardView): FundBoardUi {
    val book = fundBook
    val last = book.lastSeason
    val tab = if (view.tab == FundBoardTab.LastSeason &&
        last != null
    ) {
        FundBoardTab.LastSeason
    } else {
        FundBoardTab.ThisSeason
    }
    val season = if (tab == FundBoardTab.LastSeason) last!! else book.thisSeason
    fun rows(inflow: Boolean) = FundLine.entries.filter { it.inflow == inflow }
        .map { FundLineRow(it, it.label, pesos(season.total(it))) }
    val open = view.line?.let { line ->
        val title = "${line.label} · ${pesos(season.total(line))}"
        if (!line.entries) {
            FundEntriesUi(line, title, emptyList(), FUND_TOTAL_ONLY, noteIt = noteIt(viewer, line))
        } else {
            val listed = book.entries.filter { it.line == line && season.holds(it) }.asReversed()
            val listedSum = listed.sumOf { it.pesos }
            FundEntriesUi(
                line = line,
                title = title,
                entries = listed.map { fundEntryText(it, viewer) },
                note = when {
                    listed.isEmpty() && season.total(line) == 0L -> FUND_NO_ENTRIES
                    listedSum < season.total(line) -> FUND_ENTRIES_PRUNED
                    else -> null
                },
                noteIt = noteIt(viewer, line),
            )
        }
    }
    val thisOne = tab == FundBoardTab.ThisSeason
    return FundBoardUi(
        tab = tab,
        lastSeasonOpen = last != null,
        season = season.seasonTitle,
        opening = "Opened with ${pesos(season.opening)}",
        inLines = rows(inflow = true),
        totalIn = pesos(season.totalIn),
        outLines = rows(inflow = false),
        totalOut = pesos(season.totalOut),
        closing = if (thisOne) "Balance now ${pesos(season.closing)}" else "Closed with ${pesos(season.closing)}",
        open = open,
    )
}

/** CTL-943: **Note it** on the town projects' and the donations' lines while [viewer] has a project lead to prove. */
private fun GameState.noteIt(viewer: Player, line: FundLine): String? =
    NOTE_IT_BUTTON.takeIf { (line == FundLine.PROJECTS || line == FundLine.DONATIONS) && ledgerLead(viewer) != null }

/** The Bank app's Village Fund row: "Village Fund ₱12,400" and "This season: in ₱3,200 · out ₱1,000". */
internal fun GameState.phoneFundRow(): PhoneFundRow {
    val season = fundBook.thisSeason
    return PhoneFundRow(
        balance = "Village Fund ${pesos(villageFund)}",
        season = "This season: in ${pesos(season.totalIn)} · out ${pesos(season.totalOut)}",
    )
}
