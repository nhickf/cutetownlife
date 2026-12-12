package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.ContractNight
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.NewsKind
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.eventsToday
import com.creativegrpcx.cutetownlife.core.sim.foodCartsToday
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.sim.healerFee
import com.creativegrpcx.cutetownlife.core.sim.healerWake
import com.creativegrpcx.cutetownlife.core.sim.maxStamina
import com.creativegrpcx.cutetownlife.core.sim.netWorth
import com.creativegrpcx.cutetownlife.core.sim.xp
import com.creativegrpcx.cutetownlife.core.ui.DELIVERIES_LINE
import com.creativegrpcx.cutetownlife.core.ui.HEALTH_DESK_OPEN_LINE
import com.creativegrpcx.cutetownlife.core.ui.WATCH_ON_DUTY_LINE
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.dayWeekLabel
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.letterNightLine
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.postPayLabel

/** How a [SummaryLine] reads (D-105's `Summary line`): money in, money out, a total, or a warning. */
enum class LineKind { Plain, Income, Cost, Total, Danger }

/** One line of the night summary: [label] and, for money, its signed [amount]. */
data class SummaryLine(val label: String, val amount: Long? = null, val kind: LineKind = LineKind.Plain) {
    /** "+₱2,550", "-₱100", or the plain amount for a total. */
    val amountText: String?
        get() = amount?.let {
            when {
                kind == LineKind.Total -> pesos(it)
                it >= 0 -> "+${pesos(it)}"
                else -> pesos(it)
            }
        }
}

/**
 * The night summary (D-105, from `NightSummary` / `PlayerNight`): the [stall]'s sales, tax and rent, the rest of
 * [today]'s money, and their [total] (the day's change in money: every line is one of the day's money flows).
 * [goods] went back to the bag or spoiled, [growth] is XP, level-ups and regulars, [storms] the warnings (D-206).
 * Then [cashNow], what is [owed] to the Village Fund, [tomorrow]'s date and weather, and how you [wake].
 * [livestock] (CTL-809): the eggs the hens laid and the animals that went hungry. Under a warning, the
 * [stormAdvice] (CTL-813): harvest or pick early, with the engine's numbers. [village] (CTL-939): the rates the
 * council passed that start tonight ("New rates: stall rent 110%").
 */
data class NightSheet(
    val title: String,
    val stall: List<SummaryLine>,
    val today: List<SummaryLine>,
    val total: SummaryLine,
    val goods: List<SummaryLine>,
    val growth: List<SummaryLine>,
    val storms: List<String>,
    val cashNow: SummaryLine,
    val owed: SummaryLine?,
    val tomorrow: String,
    val wake: String,
    val livestock: List<SummaryLine> = emptyList(),
    val stormAdvice: String? = null,
    val village: List<SummaryLine> = emptyList(),
    /** On a server (CTL-989): "Everyone slept." under the title; null offline. */
    val heading: String? = null,
    /** On a server (CTL-989): the **Between players** lines, your board trades with other players. */
    val between: List<SummaryLine> = emptyList(),
    /**
     * The tricycle's lines (CTL-1009): "Tricycle rides · 9" with the fares, the fuel and the lease (out of [today]),
     * and their [transportNet]; empty on a day without a ride.
     */
    val transport: List<SummaryLine> = emptyList(),
    val transportNet: SummaryLine? = null,
) {
    /** Every money line: they add up to [total]. */
    val moneyLines: List<SummaryLine> get() = stall + today + transport
}

/** The first morning of a season (D-604): the season card's recap instead of the day's lines. */
data class SeasonRecap(
    val subtitle: String,
    val lastSeason: List<String>,
    val thisSeason: String,
    val notes: List<String>,
)

/**
 * The morning card (D-604): the date and weekday ([title]), today's [weather] and its [weatherLine], then at most
 * [MORNING_LINES] lines for [today] (a storm, a festival, a payday, an economy event); a season's first day adds
 * its [season] recap. It goes on a tap or the first step.
 */
data class MorningCard(
    val title: String,
    val weather: WeatherIcon,
    val weatherLine: String,
    val today: List<String>,
    val season: SeasonRecap? = null,
)

/** The pass-out screen (D-206): the healer's [fee] (the engine's), whether cash [canAfford]s it, and each wake. */
data class WakeUi(val healerFee: String, val healerStamina: Int, val restStamina: Int, val canAfford: Boolean)

/**
 * The bedtime question (D-206): going to bed after midnight asks once ([title] "Go to bed?", the stamina line), and so
 * does going to bed before [SLEEP_AT_DOOR_FROM] ("Sleep now?", the rest of the day skipped; CTL-876).
 */
data class LateSleepUi(val message: String, val title: String = "Go to bed?")

/**
 * The night summary for the human of [morning] (the state the night left), from [summary] and the player as they
 * started the day ([dayStart]): XP, levels and regulars are the difference.
 */
internal fun nightSheet(
    summary: NightSummary,
    dayStart: Player,
    morning: RunningGame,
    rides: Int = 0,
    jeepney: JeepneyDay? = null,
    haulPay: Long = 0L,
    boundaries: List<BoundaryPart> = emptyList(),
): NightSheet {
    val me = summary.players.first { it.playerId == morning.playerId }
    val player = morning.player
    val flows = me.flows
    val stall = buildList {
        me.sales.forEach { sale ->
            val what = "${itemName(sale.itemId)} · ${sale.tier.label} · ${sale.sold} of ${sale.stocked}"
            add(SummaryLine(what, sale.income, LineKind.Income))
        }
        // The festival stall's goods (CTL-927), a line a good.
        addAll(festivalSaleLines(me.festivalSales))
        // The sale lines are the stall's income; anything the ledger has besides them gets a line of its own.
        val rest = (flows[MoneyFlow.TOWN_BUYERS] ?: 0L) - me.sales.sumOf { it.income } -
            me.festivalSales.sumOf { it.income }
        if (rest != 0L) add(moneyLine(MoneyFlow.TOWN_BUYERS, rest))
        listOf(MoneyFlow.SALES_TAX, MoneyFlow.RENT).forEach { kind ->
            flows[kind]?.takeIf { it != 0L }?.let { add(moneyLine(kind, it)) }
        }
    }
    // Supply contracts get a line each (CTL-826); the board's lines keep the rest of their flows.
    val contracts = contractLines(me.contracts)
    val delivered = me.contracts.filter { it.seller }.sumOf { it.pesos }
    val received = me.contracts.filter { !it.seller }.sumOf { it.pesos }
    val penalties = me.contracts.sumOf { if (it.seller) -it.penalty else it.penalty }
    // CTL-955: the photo contest's prize is a line of its own, out of the CONTEST_PRIZE flow (the total is the same).
    val photoPrize = minOf(
        summary.photoContest?.placeOf(me.playerId)?.prize ?: 0L,
        flows[MoneyFlow.CONTEST_PRIZE] ?: 0L,
    ).coerceAtLeast(0L)
    // CTL-972: each moved-out child's letter is a line of its own ("Letter from Luz"), out of FAMILY_GIFT.
    val letters = player.lettersOn(summary.night.next().day).filter { it.second > 0L }
        .takeIf { list -> list.sumOf { it.second } <= (flows[MoneyFlow.FAMILY_GIFT] ?: 0L) }.orEmpty()
    val boardFlows = flows.toMutableMap().apply {
        put(MoneyFlow.FAMILY_GIFT, (get(MoneyFlow.FAMILY_GIFT) ?: 0L) - letters.sumOf { it.second })
        put(MoneyFlow.CONTEST_PRIZE, (get(MoneyFlow.CONTEST_PRIZE) ?: 0L) - photoPrize)
        put(MoneyFlow.PLAYER_TO_PLAYER, (get(MoneyFlow.PLAYER_TO_PLAYER) ?: 0L) - delivered)
        put(MoneyFlow.BOARD_PURCHASES, (get(MoneyFlow.BOARD_PURCHASES) ?: 0L) + received)
        put(MoneyFlow.CONTRACT_PENALTY, (get(MoneyFlow.CONTRACT_PENALTY) ?: 0L) - penalties)
        // CTL-968: a post shift's pay is a line of its own, out of the HONORARIUM flow (the total is the same).
        put(MoneyFlow.HONORARIUM, (get(MoneyFlow.HONORARIUM) ?: 0L) - me.postPay)
    }
    // CTL-1016: the hauls' pay reads "Deliveries", out of the requests' pay; the boundaries between players a line each
    // ("Boundary from Kai", "Boundary to Mara") when they add up to the night's BOUNDARY flow.
    val deliveries = minOf(haulPay, flows[MoneyFlow.REQUEST_PAY] ?: 0L).coerceAtLeast(0L)
    boardFlows[MoneyFlow.REQUEST_PAY] = (boardFlows[MoneyFlow.REQUEST_PAY] ?: 0L) - deliveries
    val boundaryLines = boundaries.takeIf { parts ->
        parts.isNotEmpty() && parts.sumOf { it.pesos } == (flows[MoneyFlow.BOUNDARY] ?: 0L)
    }?.map { moneyLine(it.label(), it.pesos) }.orEmpty()
    if (boundaryLines.isNotEmpty()) boardFlows[MoneyFlow.BOUNDARY] = 0L
    // CTL-1009: a day of driving gets its own section (fares, fuel, lease); without a ride fuel and lease stay here.
    // CTL-1015: the jeepney's trips and a hired driver's day (its wage out of the helpers' wages) join it.
    val transport = transportLines(flows, rides, jeepney, me.driver)
    if (transport.isNotEmpty()) {
        me.driver?.wage?.takeIf { it > 0L }?.let { wage ->
            boardFlows[MoneyFlow.HELPER_WAGES] = (boardFlows[MoneyFlow.HELPER_WAGES] ?: 0L) + wage
        }
    }
    val today = MoneyFlow.entries.filter { it !in STALL_FLOWS && (transport.isEmpty() || it !in TRANSPORT_FLOWS) }
        .mapNotNull { kind -> boardFlows[kind]?.takeIf { it != 0L }?.let { moneyLine(kind, it) } } + contracts +
        listOfNotNull(
            photoPrize.takeIf { it > 0L }?.let { moneyLine(PHOTO_PRIZE_LINE, it) },
            me.postPay.takeIf { it > 0L }?.let { moneyLine(postPayLabel(player.post ?: dayStart.post), it) },
            deliveries.takeIf { it > 0L }?.let { moneyLine(DELIVERIES_LINE, it) },
        ) + letters.map { (name, pesos) -> moneyLine(letterNightLine(name), pesos) } + boundaryLines
    val goods = buildList {
        (me.sales + me.festivalSales).filter { it.stocked > it.sold }.forEach {
            add(SummaryLine("${units(it.itemId, it.stocked - it.sold)} back to the bag"))
        }
        me.spoiled.filterValues { it > 0 }.forEach { (itemId, gone) ->
            add(SummaryLine("${units(itemId, gone)} spoiled", kind = LineKind.Danger))
        }
    }
    val growth = buildList {
        Skill.entries.forEach { skill ->
            val gained = player.xp(skill) - dayStart.xp(skill)
            if (gained > 0) add(SummaryLine("${skill.label()} +$gained XP"))
        }
        levelUps(dayStart, player).forEach { add(SummaryLine(it, kind = LineKind.Income)) }
        if (player.regulars != dayStart.regulars) {
            add(SummaryLine("Regulars ${dayStart.regulars} → ${player.regulars}"))
        }
    }
    val livestock = livestockLines(dayStart, player)
    val storms = listOfNotNull(summary.landfall?.let { "${it.strength.label()} lands tomorrow: ${it.does()}" }) +
        summary.stormWarnings.map { storm ->
            val days = storm.landsOn.day - summary.night.day
            "${storm.strength.label()} lands ${storm.landsOn.dayLabel}, in $days days: ${storm.does()}"
        }
    val t = morning.state.tunables
    val wake = when {
        player.mustChooseWake -> "You passed out. Choose how to wake."
        player.stamina < player.maxStamina(t) -> "Wake at 05:00 with ${player.stamina} stamina"
        else -> "Wake at 05:00 with full stamina"
    }
    val tomorrow = summary.night.next()
    return NightSheet(
        title = "${summary.night.dayLabel} is done",
        stall = stall,
        today = today,
        total = SummaryLine("Today", flows.values.sum(), LineKind.Total),
        goods = goods,
        growth = growth,
        storms = storms,
        cashNow = SummaryLine("Cash now", player.cash, LineKind.Total),
        owed = player.debt.takeIf { it > 0 }?.let { SummaryLine("Owed to the Village Fund", -it, LineKind.Cost) },
        tomorrow = "${tomorrow.dayWeekLabel} · ${summary.weatherTomorrow.word()}",
        wake = wake,
        livestock = livestock,
        stormAdvice = stormAdvice(
            t,
            superTyphoon = (listOfNotNull(summary.landfall) + summary.stormWarnings)
                .any { it.strength == StormStrength.SUPER_TYPHOON },
        ).takeIf { storms.isNotEmpty() },
        transport = transport,
        transportNet = transportNet(transport),
        heading = EVERYONE_SLEPT.takeIf { morning.server != null },
        between = if (morning.server != null) betweenPlayers(me.boardTrades, morning.state) else emptyList(),
        village = listOfNotNull(
            newRatesLine(summary.newRates)?.let { SummaryLine(it) },
            // CTL-968: the posts' guards tonight.
            SummaryLine(WATCH_ON_DUTY_LINE).takeIf { summary.watchOnDuty },
            SummaryLine(HEALTH_DESK_OPEN_LINE).takeIf { summary.healthDeskOpen },
        ) + nightPainLines(summary.pains?.started.orEmpty(), summary.pains?.ended.orEmpty()) +
            // CTL-1031: the upkeep the Fund paid tonight and the buildings that closed or reopened.
            morning.state.nightUpkeepLines(summary),
    )
}

/**
 * The night's animal lines (CTL-809), from the player as the day started ([dayStart]) and as the night left them
 * ([morning]): the eggs laid (the tally's) and the animals that went hungry (no fed day added overnight: an animal
 * bought today counts from 0).
 */
internal fun livestockLines(dayStart: Player, morning: Player): List<SummaryLine> = buildList {
    val eggs = morning.tally.eggsCollected - dayStart.tally.eggsCollected
    if (eggs > 0) add(SummaryLine("Your hens laid $eggs ${if (eggs == 1L) "egg" else "eggs"}"))
    val before = dayStart.animals.associate { it.id to it.fedDays }
    val hungry = morning.animals.count { it.fedDays == (before[it.id] ?: 0) }
    if (hungry > 0) {
        val who = if (hungry == 1) "1 animal went hungry" else "$hungry animals went hungry"
        add(SummaryLine("$who: no growth, fewer hearts", kind = LineKind.Danger))
    }
}

/**
 * The morning card for [morning] after [summary]'s night. A season's first day gets the season card with last
 * season's money (the ledger's) and, from the night, the land tax and the New Year's inflation.
 */
internal fun morningCard(summary: NightSummary, morning: RunningGame): MorningCard {
    val state = morning.state
    val date = state.date
    val storm = state.stormToday
    val weatherLine = when {
        storm != null -> "${storm.strength.label()} today: ${storm.today()}"
        state.weather == Weather.RAIN -> "Rain all day: the plots are watered"
        else -> "Clear: water your crops"
    }
    val today = buildList {
        val warning = summary.stormWarnings.minByOrNull { it.landsOn.day }
        if (storm == null && warning != null) {
            val days = warning.landsOn.day - date.day
            add("${warning.strength.label()} on ${warning.landsOn.dayLabel}, in $days days")
        }
        state.eventsToday.filter { it.kind == EconomyEventKind.FESTIVAL_BOOM }.forEach { add("${it.title()} today") }
        if (state.foodCartsToday()) add("Food carts at the plaza from ${state.tunables.festivalFood.opens.short()}.")
        // CTL-937: an election is held today.
        state.votingLine()?.let { add(it) }
        birthdayLines(morning.player, date).forEach { add(it) }
        if (date.isPayday) add("Payday")
        summary.news.filter { it.what == NewsKind.STARTS && it.event.kind !in CALENDAR_KINDS }
            .forEach { add("${it.event.title()} starts: ${it.event.change()}") }
        summary.news.filter { it.what == NewsKind.ANNOUNCED }.forEach { news ->
            add("${news.event.title()} from ${GameDate(news.event.startDay).dayLabel}: ${news.event.change()}")
        }
    }.take(MORNING_LINES)
    val season = if (date.dayOfSeason == 1) seasonRecap(summary, morning) else null
    return MorningCard(
        title = if (season != null) "${date.season.label} season" else date.dayWeekLabel,
        weather = when {
            storm != null -> WeatherIcon.Storm
            state.weather == Weather.RAIN -> WeatherIcon.Rain
            else -> WeatherIcon.Clear
        },
        weatherLine = weatherLine,
        today = today,
        season = season,
    )
}

private fun seasonRecap(summary: NightSummary, morning: RunningGame): SeasonRecap {
    val date = morning.state.date
    val player = morning.player
    val last = player.lastSeasonFlows.filterKeys { !it.isLoanPrincipal }.values
    val me = summary.players.first { it.playerId == morning.playerId }
    val inflation = summary.news.firstOrNull {
        it.what == NewsKind.STARTS && it.event.kind == EconomyEventKind.INFLATION
    }
    return SeasonRecap(
        subtitle = "Year ${date.year} · day 1 of ${GameDate.DAYS_PER_SEASON}",
        lastSeason = listOf("Earned ${pesos(last.filter { it > 0 }.sum())}"),
        thisSeason = date.season.line(),
        notes = listOfNotNull(
            "Land tax and permits were paid last night".takeIf { me.landTax > 0 },
            inflation?.let { "Prices from the city rose ${it.event.strength}%" },
        ),
    )
}

/** The pass-out screen for [running]: the healer's fee as the engine charges it ([healerFee] on net worth). */
internal fun wakeOf(running: RunningGame): WakeUi {
    val t = running.state.tunables
    val fee = t.healerFee(running.player, running.state.netWorth(running.playerId))
    return WakeUi(pesos(fee), t.healerWake(running.player), t.restStamina, canAfford = running.player.cash >= fee)
}

/** The early-sleep question (CTL-876): before 18:00 the rest of the day would be skipped. */
internal val EARLY_SLEEP = LateSleepUi(title = "Sleep now?", message = "The rest of the day is skipped.")

/** Whether going to bed at [clock] asks first (CTL-876): before 18:00, and after midnight; 18:00 to midnight never. */
internal fun sleepAsks(clock: Clock): Boolean = clock.isAfterMidnight || clock < SLEEP_AT_DOOR_FROM

/** The late-sleep notice's line, with the engine's numbers. */
internal fun lateSleepOf(running: RunningGame): LateSleepUi {
    val t = running.state.tunables
    val max = running.player.maxStamina(t)
    return LateSleepUi("It's past midnight, so you wake at 05:00 with ${t.lateSleepStamina} stamina instead of $max.")
}

/** "It's Mel's birthday today.": a line a met, present villager whose birthday is [date] (CTL-864). */
internal fun birthdayLines(player: Player, date: GameDate): List<String> = Calendar.birthdaysOn(date)
    .filter { it.present && player.friendshipWith(it.id).met }
    .map { "It's ${it.name}'s birthday today." }

/** The most lines the morning card shows; the rest stays in the phone (D-604). */
const val MORNING_LINES = 3

/** Flows the summary's stall section shows: the sales (as their own lines), the tax and the rent. */
private val STALL_FLOWS = setOf(MoneyFlow.TOWN_BUYERS, MoneyFlow.SALES_TAX, MoneyFlow.RENT)

/** Events from the calendar, which the morning card names as such (a festival) or on the season card (inflation). */
private val CALENDAR_KINDS = setOf(EconomyEventKind.FESTIVAL_BOOM, EconomyEventKind.INFLATION)

/**
 * The night's supply-contract lines (CTL-826): "Contract: delivered 6 kg tomato" (or "received" for the buyer) and
 * "Contract: short 2 kg tomato · penalty" (or "· penalty to you"), each with its money.
 */
internal fun contractLines(nights: List<ContractNight>): List<SummaryLine> = buildList {
    nights.forEach { c ->
        if (c.units > 0) {
            val verb = if (c.seller) "delivered" else "received"
            add(moneyLine("Contract: $verb ${units(c.itemId, c.units)}", if (c.seller) c.pesos else -c.pesos))
        }
        if (c.missing > 0) {
            val whose = if (c.seller) "penalty" else "penalty to you"
            add(
                moneyLine(
                    "Contract: short ${units(c.itemId, c.missing)} · $whose",
                    if (c.seller) -c.penalty else c.penalty,
                ),
            )
        }
    }
}

private fun moneyLine(label: String, amount: Long): SummaryLine =
    SummaryLine(label, amount, if (amount >= 0) LineKind.Income else LineKind.Cost)

/** A money line for [amount] of [kind]: income when positive, a cost when negative. */
private fun moneyLine(kind: MoneyFlow, amount: Long): SummaryLine =
    SummaryLine(kind.label(), amount, if (amount >= 0) LineKind.Income else LineKind.Cost)

/** What a flow reads as in the night summary. */
private fun MoneyFlow.label(): String = when (this) {
    MoneyFlow.TOWN_BUYERS -> "Other stall sales"
    MoneyFlow.WHOLESALE_SELL -> "Sold at the market"
    MoneyFlow.SALARY -> "Wages"
    MoneyFlow.LOAN_OUT -> "Loan paid out"
    MoneyFlow.SAVINGS_INTEREST -> "Savings interest"
    MoneyFlow.WHOLESALE_BUY -> "Bought at the market"
    MoneyFlow.SALES_TAX -> "Sales tax"
    MoneyFlow.RENT -> "Rent"
    MoneyFlow.PERMITS -> "Permits"
    MoneyFlow.ANIMALS -> "Animals bought"
    MoneyFlow.FEED_AND_SEED -> "Feed and seeds"
    MoneyFlow.UPGRADES -> "Upgrades"
    MoneyFlow.LOAN_INTEREST -> "Loan interest"
    MoneyFlow.LOAN_REPAY -> "Loan repaid"
    MoneyFlow.HILOT -> "Healer"
    MoneyFlow.PLAYER_TO_PLAYER -> "Board sales"
    MoneyFlow.OTHER -> "Other"
    MoneyFlow.JOIN_GRANT -> "Welcome grant"
    MoneyFlow.ANIMAL_SALES -> "Animals sold"
    MoneyFlow.LAND_TAX -> "Land tax"
    MoneyFlow.REPAIRS -> "Repairs"
    MoneyFlow.BOARD_PURCHASES -> "Board purchases"
    MoneyFlow.BOARD_FEE -> "Board fee"
    MoneyFlow.CONTRACT_PENALTY -> "Contract penalty"
    MoneyFlow.MEALS -> "Meals"
    MoneyFlow.GOAL_GIFT -> "Grandma Pilar's gift"
    MoneyFlow.FARES -> "Fares and deliveries"
    MoneyFlow.SHOP_SALES -> "Sold to the shops"
    MoneyFlow.FUND_SALES -> "Sold to the Village Fund"
    MoneyFlow.SMELTING -> "Smelting"
    MoneyFlow.INSURANCE_PREMIUM -> "Crop insurance"
    MoneyFlow.INSURANCE_PAYOUT -> "Insurance paid"
    MoneyFlow.FURNITURE -> "Furniture"
    MoneyFlow.REQUEST_PAY -> "Requests"
    MoneyFlow.DAILY_GOAL -> "Today's goals"
    MoneyFlow.CONTEST_PRIZE -> "Contest prize"
    MoneyFlow.JEWELRY -> "Jewelry"
    MoneyFlow.PETS -> "Pet treats"
    MoneyFlow.FAMILY -> "Adoption fee"
    MoneyFlow.SCHOOL_FEE -> "School fees"
    MoneyFlow.PANTRY -> "Pantry goods"
    MoneyFlow.FESTIVAL_STALL_RENT -> "Festival stall rent"
    MoneyFlow.DONATION -> "Donations"
    MoneyFlow.PROJECT_FUNDING -> "Town project"
    MoneyFlow.HONORARIUM -> "Honorarium"
    MoneyFlow.STORY_PAY -> "Story pay"
    MoneyFlow.READER_PHOTO -> "Reader's photo"
    MoneyFlow.FIESTA -> "Fiesta budget"
    MoneyFlow.SKIM -> "From the Fund"
    MoneyFlow.FINE -> "Fine"
    MoneyFlow.HELPER_WAGES -> "Helper wages"
    MoneyFlow.FAMILY_GIFT -> "Family letter"
    MoneyFlow.FAIR_PRIZE -> "Regional fair prize"
    MoneyFlow.VEHICLES -> "Vehicles"
    MoneyFlow.FUEL -> "Fuel"
    MoneyFlow.LEASE -> "Tricycle lease"
    MoneyFlow.FARES_EARNED -> "Fares"
    MoneyFlow.BOUNDARY -> "Tricycle boundary"
    MoneyFlow.MATERIALS -> "Materials"
    MoneyFlow.COURSES -> "Trades course"
    MoneyFlow.UPKEEP -> "Building upkeep"
}

/** "5 kg tomato", "3 eggs" without the plural: "3 egg". */
private fun units(itemId: String, count: Long): String {
    val unit = if (Catalog.item(itemId).unit == ItemUnit.KG) " kg" else ""
    return "$count$unit ${itemName(itemId).lowercase()}"
}

private fun Weather.word(): String = if (this == Weather.RAIN) "Rain" else "Clear"

internal fun StormStrength.label(): String = when (this) {
    StormStrength.STORM -> "Storm"
    StormStrength.TYPHOON -> "Typhoon"
    StormStrength.SUPER_TYPHOON -> "Super typhoon"
}

/** What a storm does to the fields (D-206's warning). */
private fun Storm.does(): String = "crops −$cropLossPercent%"

/** What a storm changes on the day (D-206). */
private fun Storm.today(): String = when (strength) {
    StormStrength.STORM -> "fewer shoppers"
    StormStrength.TYPHOON -> "animals stay in"
    StormStrength.SUPER_TYPHOON -> "market closed today"
}

/** One line about the season (D-604's placeholder, until the doc's season descriptions are written for it). */
private fun Season.line(): String = when (this) {
    Season.DRY -> "Hot and dry: water every day. Rice and corn like the long days."
    Season.RAINY -> "Rain most days waters the plots for you. Watch for the first storms."
    Season.TYPHOON -> "Typhoon season: read the Village Daily for warnings and pick early when one comes."
    Season.COOL -> "Cool and calm: a good season for vegetables. The year ends with it."
}
