package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.model.Weekday
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GiftReaction
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.WeddingPlace
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.filingCloses
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.sim.landTax
import com.creativegrpcx.cutetownlife.core.sim.stormWarnings
import com.creativegrpcx.cutetownlife.core.ui.FAIR_CALENDAR_DETAIL
import com.creativegrpcx.cutetownlife.core.ui.REGIONAL_FAIR_TITLE
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.dayWeekLabel
import com.creativegrpcx.cutetownlife.core.ui.festivalContestLine
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.short

/**
 * A day cell's marker on the Calendar (CTL-822, D-301), drawn from the atlas's `Mark/` sprites (our art). Birthdays of
 * present villagers since CTL-864; school waits for the engine (DECISIONS 2026-12-06).
 */
enum class CalendarMark(val sprite: String, val label: String) {
    Festival("Mark/Festival", "Festival"),
    Birthday("Mark/Birthday", "Birthday"),
    Payday("Mark/Payday", "Payday"),
    Storm("Mark/Storm", "Storm"),

    /** CTL-904: the player's own wedding day (D-1303), the heart icon. */
    Wedding("Icon/Heart", "Wedding"),

    /** CTL-917: the day your baby arrives or your adopted child comes home (D-1304), the heart icon too. */
    Arrival("Icon/Heart", "Arrival"),

    /** CTL-937: the election's filing-close and voting days (D-1401), the festival flag standing in. */
    Election("Mark/Festival", "Election"),

    /** CTL-999: the regional fair's day (Cool 20) from Town, the festival flag standing in. */
    Fair("Mark/Festival", "Fair"),
}

/** What a day-detail row is about; [mark] is the marker it shares with the grid (null: the player's own). */
enum class CalendarEntryKind(val mark: CalendarMark?) {
    Festival(CalendarMark.Festival),
    Birthday(CalendarMark.Birthday),
    Payday(CalendarMark.Payday),
    Storm(CalendarMark.Storm),
    Wedding(CalendarMark.Wedding),
    Arrival(CalendarMark.Arrival),
    Election(CalendarMark.Election),
    Fair(CalendarMark.Fair),
    LandTax(null),
    Order(null),
    Contract(null),
    Loan(null),
}

/** One row of a day's detail: [title] ("Payday · more shoppers at the stalls") and an optional [detail] line. */
data class CalendarEntryUi(val kind: CalendarEntryKind, val title: String, val detail: String? = null)

/**
 * A cell of the season grid: the absolute [day], its [number] in the season, up to two [marks], and whether it is
 * [past], [today] or the [selected] day.
 */
data class CalendarDayUi(
    val day: Int,
    val number: Int,
    val marks: List<CalendarMark>,
    val past: Boolean,
    val today: Boolean,
    val selected: Boolean,
)

/** The selected day: [header] "Rainy 11 · Thu · in 2 days", its [entries], or [empty] when it has none. */
data class CalendarDetail(val header: String, val entries: List<CalendarEntryUi>, val empty: String?)

/**
 * The Calendar app (CTL-822, D-301): the season [title] ("Rainy · Year 1"), whether `<` and `>` page ([canPrevious]:
 * not into the past; [canNext]: up to three seasons on), the Mo–Su [weekdays], the 28 [days] (4 rows of 7), the
 * [legend], the selected day's [detail] and the [nextPayday] line.
 */
data class PhoneCalendar(
    val title: String,
    val page: Int,
    val canPrevious: Boolean,
    val canNext: Boolean,
    val weekdays: List<String>,
    val days: List<CalendarDayUi>,
    val legend: List<CalendarMark>,
    val detail: CalendarDetail?,
    val nextPayday: String,
)

/** The Calendar pages from this season ([page] 0) to three seasons on. */
internal const val CALENDAR_LAST_PAGE = 3

internal const val CALENDAR_EMPTY_DAY = "Nothing on this day."

/** Two cells' worth of markers at most (D-301). */
private const val MARKS_PER_DAY = 2

/** "today", "tomorrow", "in 4 days", "yesterday", "3 days ago": [day] seen from [today]. */
internal fun daysAway(today: Int, day: Int): String = when (val n = day - today) {
    0 -> "today"
    1 -> "tomorrow"
    -1 -> "yesterday"
    else -> if (n > 0) "in $n days" else "${-n} days ago"
}

/** The first day (absolute) of the season [page] seasons after [date]'s. */
internal fun calendarPageStart(date: GameDate, page: Int): Int =
    date.day - date.dayOfSeason + 1 + page * GameDate.DAYS_PER_SEASON

/** Whether the calendar's festivals boom in this world: none with economy events off, as the paper says. */
private val GameState.festivalsOn: Boolean get() = tunables.economyEvents != EventFrequency.OFF

/**
 * The grid's markers on [date]: a storm first (it is the one to act on), then [player]'s own wedding (CTL-904), the
 * festival, a present villager's birthday (met or not: the village is small; CTL-864) or the payday.
 */
internal fun GameState.calendarMarks(date: GameDate, player: Player? = null): List<CalendarMark> = listOfNotNull(
    CalendarMark.Storm.takeIf { stormWarnings.any { it.landsOn == date } },
    CalendarMark.Wedding.takeIf { player?.engaged?.day == date },
    CalendarMark.Arrival.takeIf { player?.family?.expecting?.arrivesOn == date.day },
    CalendarMark.Election.takeIf { player != null && date.day in electionDays(player) },
    CalendarMark.Fair.takeIf { isFairDay(date) },
    CalendarMark.Festival.takeIf { festivalsOn && Calendar.festivalOn(date) != null },
    CalendarMark.Birthday.takeIf { Calendar.birthdaysOn(date).any { it.present } },
    CalendarMark.Payday.takeIf { Calendar.isPayday(date) },
).take(MARKS_PER_DAY)

/** CTL-999: [date] is the regional fair's day (Cool [regionalFairDay]) and the village is a Town or more. */
internal fun GameState.isFairDay(date: GameDate): Boolean = townLevel >= TownLevel.TOWN &&
    date.season == Season.COOL && date.dayOfSeason == tunables.government.town.regionalFairDay

/**
 * CTL-937: the days of this term's election the Calendar marks for [player], once they have filed or will have lived
 * [com.creativegrpcx.cutetownlife.core.sim.GovernmentTunables.daysToRun] days in the village when filing closes:
 * the filing's last day, then voting day (the term's last day). None otherwise.
 */
internal fun GameState.electionDays(player: Player): List<Int> {
    val closes = filingCloses()
    val filed = offices.candidates.any { it.playerId == player.id }
    val eligible = closes - player.joinedDay + 1 >= tunables.government.daysToRun
    return if (filed || eligible) listOf(closes, offices.termEnds) else emptyList()
}

private fun StormStrength.title(): String = when (this) {
    StormStrength.STORM -> "Storm · level 1"
    StormStrength.TYPHOON -> "Typhoon · level 2"
    StormStrength.SUPER_TYPHOON -> "Super typhoon · level 3"
}

private fun amount(itemId: String, quantity: Long): String = if (Catalog.item(itemId).unit ==
    ItemUnit.KG
) {
    "$quantity kg ${itemName(itemId)}"
} else {
    "$quantity ${itemName(itemId)}"
}

/**
 * Everything on [date] for [player]: their wedding (CTL-904), the festival, present villagers' birthdays ("Mel's birthday", and the loved
 * gifts [player] has seen them take; CTL-864), the payday, a storm warning landing that day, land tax on the
 * season's last night (the engine's amount for the player now), and the player's own deadlines: a board order's
 * last day, a signed contract's last delivery, the loan's last payment.
 */
internal fun GameState.calendarEntries(player: Player, date: GameDate): List<CalendarEntryUi> = buildList {
    player.engaged?.takeIf { it.day == date }?.let {
        add(
            CalendarEntryUi(CalendarEntryKind.Wedding, weddingLine(it.villagerId, it.place ?: WeddingPlace.PLAZA)),
        )
    }
    player.family.expecting?.takeIf { it.arrivesOn == date.day }?.let {
        add(CalendarEntryUi(CalendarEntryKind.Arrival, it.arrivalTitle()))
    }
    if (date.day in electionDays(player)) {
        val g = tunables.government
        add(
            if (date.day == offices.termEnds) {
                CalendarEntryUi(
                    CalendarEntryKind.Election,
                    "Voting day",
                    "Vote at the Village Hall, ${g.pollsOpen.short()} to ${g.pollsClose.short()}",
                )
            } else {
                CalendarEntryUi(
                    CalendarEntryKind.Election,
                    "Filing for office closes",
                    "File at the Village Hall, ${g.hallOpens.short()} to ${g.hallCloses.short()}",
                )
            },
        )
    }
    if (isFairDay(date)) add(CalendarEntryUi(CalendarEntryKind.Fair, REGIONAL_FAIR_TITLE, FAIR_CALENDAR_DETAIL))
    Calendar.festivalOn(date)?.takeIf { festivalsOn }?.let {
        add(
            CalendarEntryUi(
                CalendarEntryKind.Festival,
                it.name,
                "${festivalContestLine(it)} · more shoppers at the stalls\n$FESTIVAL_STALL_LINE",
            ),
        )
    }
    Calendar.birthdaysOn(date).filter { it.present }.forEach { villager ->
        val loved = player.friendshipWith(villager.id).seen.filterValues { it == GiftReaction.LOVED }.keys
            .map { itemName(it) }.sorted()
        add(
            CalendarEntryUi(
                CalendarEntryKind.Birthday,
                "${villager.name}'s birthday",
                loved.takeIf { it.isNotEmpty() }?.let { "Loves ${it.joinToString(", ")}" },
            ),
        )
    }
    if (Calendar.isPayday(date)) {
        add(CalendarEntryUi(CalendarEntryKind.Payday, "Payday · more shoppers at the stalls"))
    }
    stormWarnings.filter { it.landsOn == date }.forEach {
        add(CalendarEntryUi(CalendarEntryKind.Storm, "${it.strength.title()} · harvest before it lands"))
    }
    if (date.dayOfSeason == GameDate.DAYS_PER_SEASON) {
        val tax = landTax(player)
        if (tax > 0) {
            val title = if (date == this@calendarEntries.date) "Land tax tonight" else "Land tax that night"
            add(CalendarEntryUi(CalendarEntryKind.LandTax, "$title · ${pesos(tax)}", "From your property's value"))
        }
    }
    board.filter { it.playerId == player.id && it.lastDay == date.day }.forEach { order ->
        val what = if (order.side == OrderSide.SELL) "Selling" else "Buying"
        add(
            CalendarEntryUi(
                CalendarEntryKind.Order,
                "Board order ends · $what ${amount(order.itemId, order.quantity)}",
                "Comes down that night",
            ),
        )
    }
    contracts.filter { it.signed && it.lastDay == date.day && (it.seller == player.id || it.buyer == player.id) }
        .forEach { contract ->
            val what = if (contract.seller == player.id) "Selling" else "Buying"
            add(
                CalendarEntryUi(
                    CalendarEntryKind.Contract,
                    "Contract's last delivery · $what ${amount(contract.itemId, contract.kgPerDay)} a night",
                ),
            )
        }
    player.loan?.takeIf { it.paymentsLeft > 0 }?.let { loan ->
        // Tonight's payment is the first of those left.
        if (this@calendarEntries.date.day + loan.paymentsLeft - 1 == date.day) {
            add(
                CalendarEntryUi(
                    CalendarEntryKind.Loan,
                    "Loan's last payment · ${pesos(loan.dailyPayment)}",
                    "Then the loan is paid off",
                ),
            )
        }
    }
}

/** How many entries today has for [player]: the Calendar tile's badge (null: none). */
internal fun GameState.calendarBadge(player: Player): String? =
    calendarEntries(player, date).size.takeIf { it > 0 }?.toString()

/** "Next payday: Rainy 15 · in 4 days", or "Payday today". */
internal fun GameState.nextPaydayLine(): String {
    if (Calendar.isPayday(date)) return "Payday today"
    val next = (date.day + 1..date.day + GameDate.DAYS_PER_SEASON).first { Calendar.isPayday(GameDate(it)) }
    return "Next payday: ${GameDate(next).dayLabel} · ${daysAway(date.day, next)}"
}

/** The Calendar for [player] on [page] (0 = this season), with [selected] (an absolute day) detailed. */
internal fun GameState.phoneCalendar(player: Player, page: Int, selected: Int?): PhoneCalendar {
    val shown = page.coerceIn(0, CALENDAR_LAST_PAGE)
    val start = calendarPageStart(date, shown)
    val first = GameDate(start)
    val days = (start until start + GameDate.DAYS_PER_SEASON).map { day ->
        CalendarDayUi(
            day = day,
            number = day - start + 1,
            marks = calendarMarks(GameDate(day), player),
            past = day < date.day,
            today = day == date.day,
            selected = day == selected,
        )
    }
    val detail = selected?.takeIf { it >= 1 }?.let { day ->
        val on = GameDate(day)
        val entries = calendarEntries(player, on)
        CalendarDetail(
            header = "${on.dayWeekLabel} · ${daysAway(date.day, day)}",
            entries = entries,
            empty = CALENDAR_EMPTY_DAY.takeIf { entries.isEmpty() },
        )
    }
    return PhoneCalendar(
        title = "${first.season.label} · Year ${first.year}",
        page = shown,
        canPrevious = shown > 0,
        canNext = shown < CALENDAR_LAST_PAGE,
        weekdays = Weekday.entries.map { it.short.take(2) },
        days = days,
        // CTL-904: the wedding's mark joins the legend only while a wedding day is set (the portrait row fits four).
        // CTL-917: the arrival's mark joins it only while a child is on the way.
        legend = CalendarMark.entries.filter {
            (it != CalendarMark.Wedding || player.engaged?.day != null) &&
                (it != CalendarMark.Arrival || player.family.expecting != null) &&
                (it != CalendarMark.Election || electionDays(player).isNotEmpty()) &&
                (it != CalendarMark.Fair || townLevel >= TownLevel.TOWN)
        },
        detail = detail,
        nextPayday = nextPaydayLine(),
    )
}
