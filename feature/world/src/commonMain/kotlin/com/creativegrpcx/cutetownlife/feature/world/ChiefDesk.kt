package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.CouncilResult
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GrowingPain
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.ProjectSize
import com.creativegrpcx.cutetownlife.core.sim.Proposal
import com.creativegrpcx.cutetownlife.core.sim.Rate
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.calendarEvents
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.polluted
import com.creativegrpcx.cutetownlife.core.sim.projectCost
import com.creativegrpcx.cutetownlife.core.sim.projectOpen
import com.creativegrpcx.cutetownlife.core.sim.proposeRefusal
import com.creativegrpcx.cutetownlife.core.sim.rateNext
import com.creativegrpcx.cutetownlife.core.sim.rateNow
import com.creativegrpcx.cutetownlife.core.sim.rateSeasonEstimate
import com.creativegrpcx.cutetownlife.core.sim.skimPesos
import com.creativegrpcx.cutetownlife.core.sim.skimRefusal
import com.creativegrpcx.cutetownlife.core.sim.traffic
import com.creativegrpcx.cutetownlife.core.sim.treasurerEligible
import com.creativegrpcx.cutetownlife.core.ui.FRANCHISE_CAP_ROW
import com.creativegrpcx.cutetownlife.core.ui.KEEP_IT_CLEAN
import com.creativegrpcx.cutetownlife.core.ui.PAINS_ONLY_AT_CITY
import com.creativegrpcx.cutetownlife.core.ui.PROJECT_FUNDS_ROW
import com.creativegrpcx.cutetownlife.core.ui.QUARRY_QUOTA_FIXES
import com.creativegrpcx.cutetownlife.core.ui.QUARRY_QUOTA_ROW
import com.creativegrpcx.cutetownlife.core.ui.chiefTitle
import com.creativegrpcx.cutetownlife.core.ui.councilResultLine
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.fiestaBudgetLine
import com.creativegrpcx.cutetownlife.core.ui.fiestaBuyersLine
import com.creativegrpcx.cutetownlife.core.ui.fiestaNotes
import com.creativegrpcx.cutetownlife.core.ui.franchiseCapFixes
import com.creativegrpcx.cutetownlife.core.ui.franchiseCapLine
import com.creativegrpcx.cutetownlife.core.ui.growingPainsTitle
import com.creativegrpcx.cutetownlife.core.ui.nextFestivalLine
import com.creativegrpcx.cutetownlife.core.ui.onOffLine
import com.creativegrpcx.cutetownlife.core.ui.painNowLine
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.quarryQuotaLine
import com.creativegrpcx.cutetownlife.core.ui.skimButton
import com.creativegrpcx.cutetownlife.core.ui.skimCardLines
import com.creativegrpcx.cutetownlife.core.ui.subject
import com.creativegrpcx.cutetownlife.core.ui.text
import com.creativegrpcx.cutetownlife.core.ui.title
import com.creativegrpcx.cutetownlife.core.ui.treasurerNote

// The Chief's desk on screen (CTL-939, D-1402): the desk sheet, a rate, the next project, the open proposal, and the
// council's result the morning after.

/** The chief desk's button for a player Chief, above Offices (CTL-939). */
internal const val CHIEF_DESK_BUTTON = "Chief's desk"

/** The sheet's title. */
internal const val CHIEF_DESK_TITLE = "Chief's desk"

/** The desk's name at [level]: "Chief's desk" or, from Town, "Mayor's desk" (CTL-996). */
internal fun chiefDeskTitle(level: TownLevel): String = "${chiefTitle(level)}'s desk"

internal const val SEND_TO_COUNCIL = "Send to the council"
internal const val RATES_NOTE = "Villagers like lower rates; the Fund likes higher ones."
internal const val CAN_PAY_NOW = "Can pay now"
internal const val ALL_PROJECTS = "All"
internal const val NONE_PAYABLE = "The Fund can't pay for any yet. Try All."
internal const val ALL_BUILT = "All built"
internal const val PICK_A_PROJECT = "Pick a project"
internal const val SENT_TOAST = "Sent to the council. Votes close tonight."
internal const val FIESTA_BUDGET = "Fiesta budget"
internal const val TREASURER = "Treasurer"
internal const val PICK_A_TREASURER = "Pick a Treasurer"
internal const val NO_TREASURER_CHOICE = "Nobody else can be Treasurer yet."

/** A rate's name on the desk: "Stall rent". */
internal val Rate.title: String
    get() = when (this) {
        Rate.STALL_RENT -> "Stall rent"
        Rate.PLOT_RENT -> "Plot rent"
        Rate.SALES_TAX -> "Sales tax"
        Rate.LAND_TAX -> "Land tax"
        Rate.PERMITS -> "Permits"
    }

/** A project's size on the desk. */
internal val ProjectSize.title: String
    get() = when (this) {
        ProjectSize.SMALL -> "Small"
        ProjectSize.MEDIUM -> "Medium"
        ProjectSize.BIG -> "Big"
    }

/** Which page of the desk is open: the rows, a rate, the next project, the fiesta budget or the Treasurer (CTL-948). */
enum class DeskPage { Home, Rate, Project, Fiesta, Treasurer, Skim, Franchise, Quota }

/**
 * What the desk remembers while it is open (VM memory, not saved): the [page], the [rate] being set and its [percent]
 * draft (null: the rate's next-season percent), the [project] picked and the [canPayOnly] chip; the fiesta [budget]
 * draft (null: the budget now) and the [treasurer] picked (CTL-948).
 */
data class ChiefDeskView(
    val page: DeskPage = DeskPage.Home,
    val rate: Rate? = null,
    val percent: Int? = null,
    val project: TownProject? = null,
    val canPayOnly: Boolean = true,
    val budget: Long? = null,
    val treasurer: Holder? = null,
)

/**
 * A row of the desk: the [page] it opens and the [rate] for a rate's row, its [title] and [value] ("100% → 110% from
 * …", "₱1,500 a festival", "Carmen").
 */
data class DeskRowUi(val page: DeskPage, val rate: Rate?, val title: String, val value: String)

/**
 * The fiesta budget's page (CTL-948): [amounts] ("₱0 → ₱1,500 a festival"), **−₱500** ([down]) and **+₱500** ([up]),
 * each Disabled at the ends with [limit] ("₱0 to ₱5,000"), the [festival] line, the [buyers] line ("+3% buyers that
 * day"), the [notes], and [send].
 */
data class FiestaSheetUi(
    val amounts: String,
    val down: OfficeButton,
    val up: OfficeButton,
    val limit: String?,
    val festival: String,
    val buyers: String,
    val notes: List<String>,
    val send: OfficeButton,
)

/**
 * The skim card (CTL-961, D-1404): its [lines] (core:ui's skimCardLines), **Keep it clean** ([keep], first, the default:
 * it only closes the card) and **Skim ₱1,500** ([skim], Disabled with why from the engine's skimRefusal).
 */
data class SkimSheetUi(val lines: List<String>, val keep: OfficeButton, val skim: OfficeButton)

/**
 * A growing pains switch's page (CTL-1027): [change] ("Off → On"), what it [does], the pain it [fixes], whether the pain
 * runs now ([now]), and [send].
 */
data class PainSwitchSheetUi(
    val change: String,
    val does: String,
    val fixes: String,
    val now: String,
    val send: OfficeButton,
)

/** Someone who may be named Treasurer: the [holder], [name], [detail] (a villager's role, a player's reputation). */
data class TreasurerPickRow(val holder: Holder, val name: String, val detail: String, val selected: Boolean)

/** The Treasurer's page (CTL-948): who it is [now] ("Now: Carmen"), the [rows] (or [empty]), the [note], and [send]. */
data class TreasurerSheetUi(
    val now: String,
    val rows: List<TreasurerPickRow>,
    val empty: String?,
    val note: String,
    val send: OfficeButton,
)

/**
 * A rate's page: [percents] ("100% → 110%"), [amounts] ("₱100 a night → ₱110"), the [estimate] line, **−10%** ([down])
 * and **+10%** ([up]), each Disabled at the band's edge with [limit] ("At most ±20%"), the [notes], and [send].
 */
data class RateSheetUi(
    val rate: Rate,
    val title: String,
    val percents: String,
    val amounts: String,
    val estimate: String,
    val down: OfficeButton,
    val up: OfficeButton,
    val limit: String?,
    val notes: List<String>,
    val send: OfficeButton,
)

/** A project on the next-project page: [cost] after inflation, [detail] (size and residents), [opens], picked or not. */
data class ProjectPickRow(
    val project: TownProject,
    val name: String,
    val cost: String,
    val detail: String,
    val opens: String?,
    val affordable: Boolean,
    val selected: Boolean,
)

/** The next-project page: the **Can pay now** / **All** chips ([canPayOnly]), the [rows] (or [empty]), and [send]. */
data class ProjectPickUi(
    val canPayOnly: Boolean,
    val rows: List<ProjectPickRow>,
    val empty: String?,
    val send: OfficeButton,
)

/**
 * The Chief's desk (CTL-939, D-1402): the Fund's balance ([fund]), the [open] proposal's line while one waits for the
 * council, the [rows] (the next project, then the five rates); [rate] and [project] on their pages.
 */
data class ChiefDeskUi(
    val page: DeskPage,
    val fund: String,
    val open: String?,
    val rows: List<DeskRowUi>,
    val rate: RateSheetUi?,
    val project: ProjectPickUi?,
    val fiesta: FiestaSheetUi? = null,
    val treasurer: TreasurerSheetUi? = null,
    val skim: SkimSheetUi? = null,
    /** CTL-1027: the franchise cap's and the quarry quota's pages. */
    val franchise: PainSwitchSheetUi? = null,
    val quota: PainSwitchSheetUi? = null,
    /** CTL-996: the desk's name, "Chief's desk" or "Mayor's desk" from Town. */
    val title: String = CHIEF_DESK_TITLE,
    /** CTL-1031: "Upkeep this Sunday: ₱1,000" while the Fund owes upkeep (upkeepDue). */
    val upkeep: String? = null,
)

/** Whether [player] holds the Chief's seat: only then the desk shows **Chief's desk**. */
internal fun GameState.isPlayerChief(player: Player): Boolean = offices.chief == Holder.Player(player.id)

/**
 * True when the desk shows **Project funds** (CTL-961): [player] is the Chief, a project is being built and not
 * skimmed yet, and the world's politics is Drama. Not in Clean or AI only, nor once skimmed.
 */
internal fun GameState.skimRowShown(player: Player): Boolean {
    val run = townProject ?: return false
    return isPlayerChief(player) && run.building && run.doneOn != null && run.skim == null &&
        tunables.drama.politics == Politics.DRAMA
}

private fun GameState.skimSheet(player: Player): SkimSheetUi? {
    val run = townProject ?: return null
    val pesos = skimPesos(run.project)
    val refusal = skimRefusal(player)
    return SkimSheetUi(
        lines = skimCardLines(run.project, pesos, tunables.drama),
        keep = OfficeButton(KEEP_IT_CLEAN),
        skim = OfficeButton(skimButton(pesos), refusal == null, refusal?.let { deskWhy(it) }),
    )
}

/** The first day of the season after [date]'s: "Typhoon 1". */
internal fun nextSeasonStart(date: GameDate): GameDate =
    GameDate((date.day - 1) / GameDate.DAYS_PER_SEASON * GameDate.DAYS_PER_SEASON + GameDate.DAYS_PER_SEASON + 1)

/** A proposal refused, as a Disabled reason on the desk. */
internal fun GameState.deskWhy(refusal: Rejection): String {
    val g = tunables.government
    return when (refusal) {
        Rejection.NotChief -> "Only the ${chiefTitle(townLevel)} proposes"

        is Rejection.NotHere -> "Go to the Village Hall"

        is Rejection.HallClosed -> "Hall open ${refusal.opens.short()} to ${refusal.closes.short()}"

        Rejection.ProposalOpen -> "One vote at a time"

        is Rejection.OutOfRange -> if (refusal.percent in g.rateMinPercent..g.rateMaxPercent &&
            (refusal.percent - 100) % g.rateStepPercent == 0
        ) {
            "Pick a new rate"
        } else {
            limitLine()
        }

        is Rejection.NotAProject -> "Can't start that one"

        is Rejection.BudgetOutOfRange -> if (refusal.pesos == fiestaBudget) "Pick a new budget" else budgetLimitLine()

        is Rejection.SameTreasurer -> "Already the Treasurer"

        is Rejection.NotEligible -> "Needs reputation ${refusal.minReputation}"

        Rejection.NoGrowingPains -> PAINS_ONLY_AT_CITY

        is Rejection.CapUnchanged, is Rejection.QuotaUnchanged -> "Already ${growingPainsTitle(refusal.isOn())}"

        else -> refusal.message()
    }
}

private fun Rejection.isOn(): Boolean = when (this) {
    is Rejection.CapUnchanged -> on
    is Rejection.QuotaUnchanged -> on
    else -> false
}

/** "At most ±20%": the band's widest step from the default. */
private fun GameState.limitLine(): String {
    val g = tunables.government
    return "At most ±${maxOf(g.rateMaxPercent - 100, 100 - g.rateMinPercent)}%"
}

/** "₱0 to ₱5,000": the fiesta budget's range. */
private fun GameState.budgetLimitLine(): String = "${pesos(0)} to ${pesos(tunables.government.fiestaBudgetMaxPesos)}"

/** [num] / [den] with at most two decimals: 2.2, 0.8, 1. */
private fun decimal(num: Long, den: Long): String {
    val hundredths = (num * 200 + den) / (2 * den)
    val whole = hundredths / 100
    val frac = hundredths % 100
    return when {
        frac == 0L -> "$whole"
        frac % 10 == 0L -> "$whole.${frac / 10}"
        else -> "$whole.${frac.toString().padStart(2, '0')}"
    }
}

private fun half(pesos: Long, percent: Int): Long = (pesos * percent * 2 + 100) / 200

/** What [rate] costs at [percent]: the amount ("₱110", "2.2%") and the unit after it ("a night", "of stall sales"). */
internal fun GameState.rateAmount(rate: Rate, percent: Int): Pair<String, String> {
    val t = tunables
    return when (rate) {
        Rate.STALL_RENT -> pesos(half(t.stallRent, percent)) to "a night"
        Rate.PLOT_RENT -> pesos(half(t.plotRentPerSeason, percent)) to "a plot a season"
        Rate.SALES_TAX -> "${decimal(t.salesTaxPercent.toLong() * percent, 100)}%" to "of stall sales"
        Rate.LAND_TAX -> "${decimal(t.landTaxPermille.toLong() * percent, 1_000)}%" to "of property"
        Rate.PERMITS -> pesos(inflated(half(t.livestock.livestockPermitPrice, percent))) to "livestock permit"
    }
}

/** "100%", or "100% → 110% from Typhoon 1" while the council passed a new one. */
private fun GameState.rateValue(rate: Rate): String {
    val now = rateNow(rate)
    val next = rateNext(rate)
    return if (next == now) "$now%" else "$now% → $next% from ${nextSeasonStart(date).dayLabel}"
}

/** The project the village starts next: the council's choice, else the AI order's next not built, running or skipped. */
internal fun GameState.nextProjectLine(): String {
    val g = tunables.government
    fun open(p: TownProject) = p !in projects && p in g.projects && p != townProject?.project && projectOpen(p)
    chosenProject?.takeIf { open(it) }?.let { return "Chosen: ${it.title}" }
    val order = g.projectOrder.filter { open(it) }
    val next = order.firstOrNull { it !in skippedOnce } ?: order.firstOrNull() ?: return ALL_BUILT
    val chief = Roster.byId(g.startingChief)?.name ?: g.startingChief
    return "$chief's order: ${next.title}"
}

/** A Treasurer's name as the desk and the council's words say it: a villager's or a player's name. */
internal fun GameState.treasurerName(holder: Holder): String = when (holder) {
    is Holder.Villager -> Roster.byId(holder.id)?.name ?: holder.id
    is Holder.Player -> players.firstOrNull { it.id == holder.id }?.name ?: holder.id
}

/** A player Treasurer's name for the council's words (null for a villager: core:ui names them). */
internal fun GameState.treasurerOf(change: Change): String? =
    ((change as? Change.Treasurer)?.holder as? Holder.Player)?.let { treasurerName(it) }

/**
 * What a proposal changes, for the desk and the vote card: "Stall rent 110%", "Waiting shed next", "Fiesta budget
 * ₱1,500", "Treasurer: Mara".
 */
internal fun GameState.changeLabel(change: Change): String = when (change) {
    is Change.Rate -> "${change.rate.title} ${change.percent}%"
    is Change.NextProject -> "${change.project.title} next"
    is Change.FiestaBudget -> "$FIESTA_BUDGET ${pesos(change.pesos)}"
    is Change.Treasurer -> "$TREASURER: ${treasurerName(change.holder)}"
    is Change.CapFranchises -> if (change.on) "Franchise cap on" else "Franchise cap off"
    is Change.QuarryQuota -> if (change.on) "Quarry quota on" else "Quarry quota off"
}

/** "Sent: Stall rent 110%. Votes close tonight." for the Chief's own proposal, else "Council vote: …". */
private fun GameState.openLine(proposal: Proposal, player: Player): String {
    val head = if (proposal.by == player.id) "Sent" else "Council vote"
    return "$head: ${changeLabel(proposal.change)}. Votes close tonight."
}

/** The Chief's desk for [player] at [view]. */
fun GameState.chiefDesk(player: Player, view: ChiefDeskView): ChiefDeskUi {
    val skimRow = townProject?.takeIf { skimRowShown(player) }
        ?.let { listOf(DeskRowUi(DeskPage.Skim, null, PROJECT_FUNDS_ROW, it.project.title)) }.orEmpty()
    val rows = listOf(DeskRowUi(DeskPage.Project, null, "Next project", nextProjectLine())) +
        Rate.entries.map { DeskRowUi(DeskPage.Rate, it, it.title, rateValue(it)) } +
        DeskRowUi(DeskPage.Fiesta, null, FIESTA_BUDGET, "${pesos(fiestaBudget)} a festival") +
        DeskRowUi(DeskPage.Treasurer, null, TREASURER, treasurerName(offices.treasurer)) + painRows() + skimRow
    return ChiefDeskUi(
        page = view.page,
        fund = "Village Fund ${pesos(villageFund)}",
        open = proposal?.let { openLine(it, player) },
        rows = rows,
        rate = view.rate?.takeIf { view.page == DeskPage.Rate }?.let { rateSheet(player, it, view.percent) },
        project = projectPick(player, view).takeIf { view.page == DeskPage.Project },
        fiesta = fiestaSheet(player, view.budget).takeIf { view.page == DeskPage.Fiesta },
        treasurer = treasurerSheet(player, view.treasurer).takeIf { view.page == DeskPage.Treasurer },
        skim = skimSheet(player).takeIf { view.page == DeskPage.Skim && skimRowShown(player) },
        franchise = franchiseSheet(player).takeIf { view.page == DeskPage.Franchise && townLevel == TownLevel.CITY },
        quota = quotaSheet(player).takeIf { view.page == DeskPage.Quota && townLevel == TownLevel.CITY },
        title = chiefDeskTitle(townLevel),
        upkeep = upkeepDueDeskLine(),
    )
}

/** The franchise cap's and the quarry quota's rows, at City only (CTL-1027). */
private fun GameState.painRows(): List<DeskRowUi> = if (townLevel != TownLevel.CITY) {
    emptyList()
} else {
    listOf(
        DeskRowUi(DeskPage.Franchise, null, FRANCHISE_CAP_ROW, growingPainsTitle(franchiseCap)),
        DeskRowUi(DeskPage.Quota, null, QUARRY_QUOTA_ROW, growingPainsTitle(quarryQuota)),
    )
}

private fun GameState.painSend(player: Player, change: Change): OfficeButton {
    val refusal = proposeRefusal(player, change)
    return OfficeButton(SEND_TO_COUNCIL, refusal == null, refusal?.let { deskWhy(it) })
}

private fun GameState.franchiseSheet(player: Player): PainSwitchSheetUi {
    val pains = tunables.government.town.pains
    return PainSwitchSheetUi(
        change = onOffLine(franchiseCap, !franchiseCap),
        does = franchiseCapLine(pains.franchiseCap),
        fixes = franchiseCapFixes(pains.trafficPercent),
        now = painNowLine(GrowingPain.TRAFFIC, traffic()),
        send = painSend(player, Change.CapFranchises(!franchiseCap)),
    )
}

private fun GameState.quotaSheet(player: Player): PainSwitchSheetUi {
    val pains = tunables.government.town.pains
    return PainSwitchSheetUi(
        change = onOffLine(quarryQuota, !quarryQuota),
        does = quarryQuotaLine(pains.quarryQuotaKg),
        fixes = QUARRY_QUOTA_FIXES,
        now = painNowLine(GrowingPain.POLLUTION, polluted()),
        send = painSend(player, Change.QuarryQuota(!quarryQuota)),
    )
}

/** The fiesta budget [budget] kept to 0..max on the step, else the budget now (CTL-948). */
internal fun GameState.draftBudget(budget: Long?): Long {
    val g = tunables.government
    val pesos = (budget ?: fiestaBudget).coerceIn(0, g.fiestaBudgetMaxPesos)
    return pesos - pesos % g.fiestaBudgetStepPesos
}

/** The next festival after today with its boom (economy events on), and its date; null when none comes in a year. */
internal fun GameState.nextFestival(): Pair<String, GameDate>? = (1..GameDate.DAYS_PER_SEASON * 4).asSequence()
    .map { GameDate(date.day + it) }
    .firstNotNullOfOrNull { day ->
        Calendar.festivalOn(day)
            ?.takeIf { tunables.calendarEvents(day).any { it.kind == EconomyEventKind.FESTIVAL_BOOM } }
            ?.let { it.name to day }
    }

/** The demand points a [pesos] fiesta budget buys a festival: 1 a ₱500 (CTL-947's fiestaDemandPercent). */
internal fun GameState.fiestaPoints(pesos: Long): Int {
    val g = tunables.government
    return (pesos / g.fiestaBudgetStepPesos).toInt() * g.fiestaDemandPercentPer500
}

private fun GameState.fiestaSheet(player: Player, budget: Long?): FiestaSheetUi {
    val g = tunables.government
    val draft = draftBudget(budget)
    val canDown = draft - g.fiestaBudgetStepPesos >= 0
    val canUp = draft + g.fiestaBudgetStepPesos <= g.fiestaBudgetMaxPesos
    val limit = budgetLimitLine()
    val step = pesos(g.fiestaBudgetStepPesos)
    val festival = nextFestival()
    val refusal = proposeRefusal(player, Change.FiestaBudget(draft))
    return FiestaSheetUi(
        amounts = fiestaBudgetLine(fiestaBudget, draft),
        down = OfficeButton("−$step", canDown, limit.takeIf { !canDown }),
        up = OfficeButton("+$step", canUp, limit.takeIf { !canUp }),
        limit = limit.takeIf { !canDown || !canUp },
        festival = nextFestivalLine(festival?.first, festival?.second?.dayLabel),
        buyers = fiestaBuyersLine(fiestaPoints(draft)),
        notes = fiestaNotes(g.fundReservePesos),
        send = OfficeButton(SEND_TO_COUNCIL, refusal == null, refusal?.let { deskWhy(it) }),
    )
}

/**
 * Who the Chief may name Treasurer (CTL-948), not the one now: players with the reputation, most first, then the
 * present villagers in the roster's order.
 */
internal fun GameState.treasurerChoices(): List<Holder> {
    val people = players.sortedByDescending { it.reputation }
        .map { Holder.Player(it.id) }
    val villagers = Roster.ALL.filter { it.present }.map { Holder.Villager(it.id) }
    return (people + villagers).filter { it != offices.treasurer && treasurerEligible(it) }
}

private fun GameState.treasurerSheet(player: Player, picked: Holder?): TreasurerSheetUi {
    val g = tunables.government
    val choices = treasurerChoices()
    val chosen = picked?.takeIf { it in choices }
    val send = when {
        chosen != null -> proposeRefusal(player, Change.Treasurer(chosen)).let {
            OfficeButton(SEND_TO_COUNCIL, it == null, it?.let { r -> deskWhy(r) })
        }

        proposal != null -> OfficeButton(SEND_TO_COUNCIL, false, deskWhy(Rejection.ProposalOpen))

        else -> OfficeButton(SEND_TO_COUNCIL, false, PICK_A_TREASURER)
    }
    return TreasurerSheetUi(
        now = "Now: ${treasurerName(offices.treasurer)}",
        rows = choices.map { holder ->
            val detail = when (holder) {
                is Holder.Villager -> Roster.byId(holder.id)?.role ?: ""

                is Holder.Player -> {
                    val rep = "Reputation ${players.first { it.id == holder.id }.reputation}"
                    if (holder.id == player.id) "You · $rep" else rep
                }
            }
            TreasurerPickRow(holder, treasurerName(holder), detail, holder == chosen)
        },
        empty = NO_TREASURER_CHOICE.takeIf { choices.isEmpty() },
        note = treasurerNote(g.treasurerMinReputation, g.treasurerSalaryPesos),
        send = send,
    )
}

/** The draft percent of [rate]: [percent] kept to the band, else the next season's. */
internal fun GameState.draftPercent(rate: Rate, percent: Int?): Int {
    val g = tunables.government
    return (percent ?: rateNext(rate)).coerceIn(g.rateMinPercent, g.rateMaxPercent)
}

private fun GameState.rateSheet(player: Player, rate: Rate, percent: Int?): RateSheetUi {
    val g = tunables.government
    val draft = draftPercent(rate, percent)
    val now = rateNow(rate)
    val (before, unit) = rateAmount(rate, now)
    val after = rateAmount(rate, draft).first
    val estimate = rateSeasonEstimate(rate, draft)
    val payers = when (estimate.payers) {
        0 -> "nobody pays it yet"
        1 -> "1 pays it"
        else -> "${estimate.payers} pay it"
    }
    val canDown = draft - g.rateStepPercent >= g.rateMinPercent
    val canUp = draft + g.rateStepPercent <= g.rateMaxPercent
    val limit = limitLine()
    val step = g.rateReputationPerStep
    val refusal = proposeRefusal(player, Change.Rate(rate, draft))
    return RateSheetUi(
        rate = rate,
        title = rate.title,
        percents = "$now% → $draft%",
        amounts = "$before $unit → $after",
        estimate = "≈ ${pesos(estimate.pesos)} a season to the Fund · $payers",
        down = OfficeButton("−${g.rateStepPercent}%", canDown, limit.takeIf { !canDown }),
        up = OfficeButton("+${g.rateStepPercent}%", canUp, limit.takeIf { !canUp }),
        limit = limit.takeIf { !canDown || !canUp },
        notes = listOf(RATES_NOTE, "Reputation −$step a step up, +$step a step down."),
        send = OfficeButton(SEND_TO_COUNCIL, refusal == null, refusal?.let { deskWhy(it) }),
    )
}

/** The projects the Chief can put next: the Village list not built and not running, in the AI Chief's order. */
internal fun GameState.deskProjects(): List<TownProject> {
    val g = tunables.government
    return g.projectOrder.filter {
        it !in projects && it in g.projects && it != townProject?.project && projectOpen(it)
    }
}

private fun GameState.projectPick(player: Player, view: ChiefDeskView): ProjectPickUi {
    val all = deskProjects()
    val shown = if (view.canPayOnly) all.filter { projectCost(it) <= villageFund } else all
    val picked = view.project?.takeIf { it in shown }
    val send = if (picked == null) {
        proposal?.let { OfficeButton(SEND_TO_COUNCIL, false, deskWhy(Rejection.ProposalOpen)) }
            ?: OfficeButton(SEND_TO_COUNCIL, false, PICK_A_PROJECT)
    } else {
        proposeRefusal(player, Change.NextProject(picked)).let {
            OfficeButton(SEND_TO_COUNCIL, it == null, it?.let { r -> deskWhy(r) })
        }
    }
    return ProjectPickUi(
        canPayOnly = view.canPayOnly,
        rows = shown.map {
            val size = tunables.government.projects[it]?.size
            ProjectPickRow(
                project = it,
                name = it.title,
                cost = pesos(projectCost(it)),
                detail = listOfNotNull(size?.title, "+${projectResidents(it)} residents").joinToString(" · "),
                opens = it.opensLine(),
                affordable = projectCost(it) <= villageFund,
                selected = it == picked,
            )
        },
        empty = (if (view.canPayOnly) NONE_PAYABLE else ALL_BUILT).takeIf { shown.isEmpty() },
        send = send,
    )
}

/** The change [view] would send: the drafted rate, or the picked project while it is shown. */
internal fun GameState.deskChange(view: ChiefDeskView): Change? = when (view.page) {
    DeskPage.Home, DeskPage.Skim -> null

    DeskPage.Rate -> view.rate?.let { Change.Rate(it, draftPercent(it, view.percent)) }

    DeskPage.Project -> view.project?.takeIf { p ->
        p in deskProjects() && (!view.canPayOnly || projectCost(p) <= villageFund)
    }?.let { Change.NextProject(it) }

    DeskPage.Fiesta -> Change.FiestaBudget(draftBudget(view.budget))

    DeskPage.Treasurer -> view.treasurer?.takeIf { it in treasurerChoices() }?.let { Change.Treasurer(it) }

    DeskPage.Franchise -> Change.CapFranchises(!franchiseCap)

    DeskPage.Quota -> Change.QuarryQuota(!quarryQuota)
}

/**
 * The council's result as the morning's toast (CTL-939): the COUNCIL_RESULT notice's words ("The council approved
 * stall rent 110% (2–1).") and, for a rate that passed, when it starts (" From Typhoon 1."). [night] is the voting day.
 */
internal fun councilResultToast(result: CouncilResult, night: GameDate, treasurer: String? = null): String {
    if (treasurer != null && result.change is Change.Treasurer) {
        return councilResultLine(result.change.subject(treasurer), result.passed, result.yes, result.no)
    }
    val notice = Notice(
        night.day + 1,
        NoticeFrom.VILLAGE_HALL,
        NoticeKind.COUNCIL_RESULT,
        listOf(
            when (result.change) {
                is Change.Rate -> "rate"
                is Change.NextProject -> "project"
                is Change.FiestaBudget -> "fiesta"
                is Change.Treasurer -> "treasurer"
                is Change.CapFranchises -> "franchiseCap"
                is Change.QuarryQuota -> "quarryQuota"
            },
            when (val c = result.change) {
                is Change.Rate -> c.rate.name
                is Change.NextProject -> c.project.name
                is Change.FiestaBudget -> c.pesos.toString()
                is Change.Treasurer -> c.holder.id
                is Change.CapFranchises -> if (c.on) "on" else "off"
                is Change.QuarryQuota -> if (c.on) "on" else "off"
            },
            (result.change as? Change.Rate)?.percent?.toString().orEmpty(),
            result.yes.toString(),
            result.no.toString(),
            result.abstained.toString(),
            if (result.passed) "passed" else "rejected",
            result.by,
        ),
    ).text()
    return if (result.passed && result.change is Change.Rate) {
        "$notice From ${nextSeasonStart(night).dayLabel}."
    } else {
        notice
    }
}

/** The night summary's "New rates: stall rent 110%, sales tax 90%" on a rate's first night (CTL-939). */
internal fun newRatesLine(rates: Map<Rate, Int>): String? {
    if (rates.isEmpty()) return null
    return "New rates: " + Rate.entries.filter { it in rates }
        .joinToString(", ") { "${it.title.lowercase()} ${rates.getValue(it)}%" }
}
