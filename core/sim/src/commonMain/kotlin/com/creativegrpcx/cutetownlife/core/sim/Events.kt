package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Festival
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/**
 * The kinds of economy event (Design Review E3). Each one's [EconomyEvent.strength] is its headline percent; the
 * numbers it moves are [Tunables]. The first five are rolled each season ([ROLLED_KINDS], at most one running at a
 * time); a festival and inflation come from the calendar ([calendarEvents]).
 */
@Serializable
enum class EconomyEventKind {
    /**
     * The fuel index rises by the strength: feed at the cooperative costs × the index, the wholesale market's buy
     * price × (1 + (index − 1) × [Tunables.fuelWholesalePassPercent]).
     */
    FUEL_HIKE,

    /**
     * A conflict overseas: fuel up by the strength, rice demand × [Tunables.conflictRiceDemandPercent], the NPC
     * household budget × [Tunables.conflictBudgetPercent].
     */
    CONFLICT_OVERSEAS,

    /** Dry season only: vegetable harvests ([Tunables.droughtCrops]) lose the strength. */
    DROUGHT,

    /** One crop's ([EconomyEvent.itemId]) wholesale stock rises by the strength of its normal stock, and stays up. */
    BUMPER_HARVEST,

    /**
     * Pork or chicken meat ([EconomyEvent.itemId]): the [EconomyEvent.affected] players can't sell it (stall,
     * wholesale, live), and demand for it falls by the strength for everyone.
     */
    ANIMAL_DISEASE,

    /** A festival day: the NPC household budget and every good's demand × (100 + the strength) %. */
    FESTIVAL_BOOM,

    /** A New Year step: seed, upgrade and permit prices rise by the strength, and the wage index follows. */
    INFLATION,
}

/** The host setting for economy events: each rolled kind's chance as set (Normal), halved (Low), or none (Off). */
@Serializable
enum class EventFrequency { NORMAL, LOW, OFF }

/**
 * One economy event: [kind] runs from the morning of [startDay] for [days] days with [strength] (its headline
 * percent), on [itemId] for a kind that targets a good. It is announced on the night of [announcedOn], so it shows
 * in that night's [NightSummary.news] before it starts. An animal disease's [affected] players are chosen on its
 * first morning (null until then).
 */
@Serializable
data class EconomyEvent(
    val kind: EconomyEventKind,
    val startDay: Int,
    val days: Int,
    val strength: Int,
    val itemId: String? = null,
    val announcedOn: Int = startDay,
    val affected: List<String>? = null,
) {
    /** The event's last day. */
    val endDay: Int get() = startDay + days - 1

    /** Whether the event runs on [day]. */
    fun runsOn(day: Int): Boolean = day in startDay..endDay
}

/** What a night's news says about an event. */
@Serializable
enum class NewsKind {
    /** The event was announced tonight: it starts on a later morning. */
    ANNOUNCED,

    /** The event starts tomorrow morning. */
    STARTS,

    /** Today was the event's last day. */
    ENDS,
}

/** One news item of the night ([NightSummary.news]), for the UI and the Village Daily. */
@Serializable
data class EventNews(val event: EconomyEvent, val what: NewsKind) {
    /** The festival a festival boom is ([Calendar.festivalOn] its day; null for any other event or an unnamed day). */
    val festival: Festival?
        get() = Calendar.festivalOn(GameDate(event.startDay)).takeIf { event.kind == EconomyEventKind.FESTIVAL_BOOM }
}

/** The kinds a season rolls, under the one-at-a-time cap. */
val ROLLED_KINDS: List<EconomyEventKind> = listOf(
    EconomyEventKind.FUEL_HIKE,
    EconomyEventKind.CONFLICT_OVERSEAS,
    EconomyEventKind.DROUGHT,
    EconomyEventKind.BUMPER_HARVEST,
    EconomyEventKind.ANIMAL_DISEASE,
)

/** The events that raise the fuel index. */
private val FUEL_KINDS = setOf(EconomyEventKind.FUEL_HIKE, EconomyEventKind.CONFLICT_OVERSEAS)

/** Whether [this] raises the fuel index (a fuel hike or a conflict overseas). */
val EconomyEvent.raisesFuel: Boolean get() = kind in FUEL_KINDS

/**
 * The calendar's effects on [date], outside the one-at-a-time cap and none when Off: a festival on each of
 * [Calendar.festivals]' days (CTL-821), at [Tunables.festivalBoostPercent], inflation ([Tunables.inflationPercent])
 * on day 1 of each year after the first. Each is a one-day event, announced the night before.
 */
fun Tunables.calendarEvents(date: GameDate): List<EconomyEvent> {
    if (economyEvents == EventFrequency.OFF) return emptyList()
    val newYear = date.year > 1 && date.season == Season.DRY && date.dayOfSeason == 1
    return listOfNotNull(
        EconomyEvent(EconomyEventKind.FESTIVAL_BOOM, date.day, 1, festivalBoostPercent, announcedOn = date.day - 1)
            .takeIf { Calendar.festivalOn(date) != null },
        EconomyEvent(EconomyEventKind.INFLATION, date.day, 1, inflationPercent, announcedOn = date.day - 1)
            .takeIf { newYear },
    )
}

/** The events running today: the rolled or scheduled ones and the calendar's ([calendarEvents]). */
val GameState.eventsToday: List<EconomyEvent>
    get() = economyEvents.filter { it.runsOn(date.day) } + tunables.calendarEvents(date)

/** The events announced by last night that haven't started yet, soonest first. */
val GameState.eventsAhead: List<EconomyEvent>
    get() = economyEvents.filter { it.announcedOn < date.day && it.startDay > date.day }.sortedBy { it.startDay }

private fun GameState.running(kind: EconomyEventKind): List<EconomyEvent> = eventsToday.filter { it.kind == kind }

/** Today's fuel index in percent (100: normal): every running fuel hike and conflict add their strength. */
fun GameState.fuelPercent(): Int = 100 + eventsToday.filter { it.raisesFuel }.sumOf { it.strength }

/**
 * What [kg] of feed costs [player] at the cooperative today: [Tunables.feedPrice] × the fuel index ([fuelPercent]),
 * rounded half up.
 */
fun GameState.feedPrice(player: Player, kg: Long): Long = (tunables.feedPrice(player, kg) * fuelPercent() + 50) / 100

/** Today's demand for [itemId] in percent of normal, from the running events (stall and wholesale alike). */
fun GameState.goodDemandPercent(itemId: String): Int {
    var percent = 100L
    if (itemId == ItemIds.RICE && running(EconomyEventKind.CONFLICT_OVERSEAS).isNotEmpty()) {
        percent = percent * tunables.conflictRiceDemandPercent / 100
    }
    running(EconomyEventKind.ANIMAL_DISEASE).filter { it.itemId == itemId }.forEach {
        percent = percent * (100 - it.strength).coerceAtLeast(0) / 100
    }
    return percent.toInt()
}

/**
 * Today's factor on [itemId]'s wholesale sell price (what players get; 1.0: none): a good's demand
 * ([goodDemandPercent]) moves it as the market's √(demand ÷ supply) does. Fuel leaves it unchanged.
 */
fun GameState.wholesaleSellFactor(itemId: String): Double = sqrt(goodDemandPercent(itemId) / 100.0)

/**
 * Today's factor on [itemId]'s wholesale buy price (what players pay; 1.0: none): the outside stock's fuel,
 * 1 + (index − 1) × [Tunables.fuelWholesalePassPercent], × the demand's ([wholesaleSellFactor]).
 */
fun GameState.wholesaleBuyFactor(itemId: String): Double {
    val fuel = 1 + (fuelPercent() - 100) * tunables.fuelWholesalePassPercent / 10_000.0
    return fuel * wholesaleSellFactor(itemId)
}

/** Today's events' multiplier on the NPC household budget, in percent (a festival's is in [demandMultiplierPercent]). */
fun GameState.eventBudgetPercent(): Int =
    if (running(EconomyEventKind.CONFLICT_OVERSEAS).isNotEmpty()) tunables.conflictBudgetPercent else 100

/** Today's festival boom, in percent of the day's buyers and budget (null without one). */
fun GameState.festivalPercent(): Int? = running(EconomyEventKind.FESTIVAL_BOOM).maxOfOrNull { 100 + it.strength }

/** What a harvest of [units] of [cropId] gives today: a drought takes its strength from the vegetables. */
fun GameState.droughtHarvest(cropId: String, units: Long): Long {
    if (cropId !in tunables.droughtCrops) return units
    val loss = running(EconomyEventKind.DROUGHT).maxOfOrNull { it.strength } ?: return units
    return (units * (100 - loss).coerceAtLeast(0) + 50) / 100
}

/** [itemId]'s normal wholesale stock today, in percent: a bumper harvest raises it by its strength. */
fun GameState.bumperStockPercent(itemId: String): Int =
    100 + running(EconomyEventKind.BUMPER_HARVEST).filter { it.itemId == itemId }.sumOf { it.strength }

/** The meat an animal disease is about, by kind. */
fun AnimalKind.meat(): String = when (this) {
    AnimalKind.CHICKEN -> ItemIds.CHICKEN_MEAT
    AnimalKind.PIG -> ItemIds.PORK
}

/**
 * Whether [playerId] can't sell [itemId] today (at the stall, at wholesale, or as live animals): an animal disease
 * on that meat has the player among its [EconomyEvent.affected].
 */
fun GameState.salesBlocked(playerId: String, itemId: String): Boolean =
    running(EconomyEventKind.ANIMAL_DISEASE).any { it.itemId == itemId && playerId in it.affected.orEmpty() }

/** [price] after the inflation so far ([GameState.priceIndexPermille]), rounded half up. */
fun GameState.inflated(price: Long): Long = (price * priceIndexPermille + 500) / 1_000

/** A seed pack of the crop [cropId] today. */
fun GameState.seedPrice(cropId: String): Long = inflated(checkNotNull(Catalog.item(cropId).crop).seedPrice.toLong())

/** [upgrade]'s price at the Hardware Store today. */
fun GameState.upgradePrice(upgrade: Upgrade): Long = inflated(tunables.price(upgrade))

/** What the livestock permit costs [player] today ([Tunables.permitPrice] after inflation). */
fun GameState.livestockPermitPrice(player: Player): Long =
    inflated(tunables.permitPrice(player, rated(Rate.PERMITS, tunables.livestock.livestockPermitPrice)))

/** The livestock permit's season renewal today. */
fun GameState.livestockPermitRenewal(): Long = inflated(rated(Rate.PERMITS, tunables.livestock.livestockPermitRenewal))

/** Salt for the events' own random stream, so rolling them never moves the weather's. */
private const val EVENT_STREAM = 0x4E3E_5EED

/** Salt for the weather's own random stream (CTL-850), so the players' rolls never move the rain or the storms. */
private const val WEATHER_STREAM = 0x0057_0A11

/** Salt for the stream that picks an animal disease's affected players. */
private const val DISEASE_STREAM = 0x0D15_EA5E

/** [a] and [b] mixed into one seed (murmur3's finalizer), so nearby inputs give unrelated streams. */
internal fun mix(a: Int, b: Int): Int {
    var h = a xor (b * -0x61C8_8647)
    h = (h xor (h ushr 16)) * -0x7A14_3595
    h = (h xor (h ushr 13)) * -0x3D4D_51CB
    return h xor (h ushr 16)
}

/**
 * The seed of the season that starts on [firstDay]'s events: from [GameState.worldSeed] and the season's index only
 * (CTL-517), so whatever the players do, the same world rolls the same events in the same seasons.
 */
internal fun GameState.eventSeed(firstDay: GameDate): Int =
    mix(mix(worldSeed, EVENT_STREAM), (firstDay.day - 1) / GameDate.DAYS_PER_SEASON)

/**
 * The seed of the weather rolled for [on] (its rain, then its storm): from [GameState.worldSeed] and the day only
 * (CTL-850), so the same world has the same weather whatever the players do and whichever night rolls it.
 */
internal fun GameState.weatherSeed(on: GameDate): Int = mix(mix(worldSeed, WEATHER_STREAM), on.day)

/**
 * The seed of [event]'s own rolls on its first morning (an animal disease's affected players): from
 * [GameState.worldSeed], the event's kind and its start day only (CTL-517).
 */
internal fun GameState.eventStartSeed(event: EconomyEvent): Int =
    mix(mix(mix(worldSeed, DISEASE_STREAM), event.kind.ordinal), event.startDay)

/**
 * The events rolled on the night of [tonight] for the season that starts tomorrow ([firstDay]), seeded by [seed]
 * (the season's [eventSeed]; the game's stream is never advanced). Each of [ROLLED_KINDS] rolls its
 * [Tunables.eventChancePercent] (Low: × [Tunables.lowEventChancePercent], Off: none) on a stream of its own; a
 * drought only for a Dry season, a bumper harvest only for the season after a Rainy one. The kinds that hit are
 * placed in a random order, each at a random start that keeps it from running with another one, announced its
 * [Tunables.eventNoticeDays] ahead, over by the season's end and not in a player's first season ([Player.joinedDay]);
 * one that doesn't fit is dropped.
 */
internal fun GameState.rollEvents(seed: Int, tonight: GameDate, firstDay: GameDate): List<EconomyEvent> {
    val t = tunables
    val scale = when (t.economyEvents) {
        EventFrequency.NORMAL -> 100
        EventFrequency.LOW -> t.lowEventChancePercent
        EventFrequency.OFF -> return emptyList()
    }
    val random = SeededRandom(seed)
    val previous = Season.entries[(firstDay.season.ordinal + Season.entries.size - 1) % Season.entries.size]
    // Every kind rolls on its own stream whether its season allows it or not, so one kind never moves another's roll.
    val hits = ROLLED_KINDS.filter { kind ->
        val chance = SeededRandom(mix(seed, kind.ordinal + 1)).nextDouble()
        val roll = chance * 100 < (t.eventChancePercent[kind] ?: 0) * scale / 100.0
        roll && when (kind) {
            EconomyEventKind.DROUGHT -> firstDay.season == Season.DRY
            EconomyEventKind.BUMPER_HARVEST -> previous == Season.RAINY
            else -> true
        }
    }.toMutableList()
    val lastDay = firstDay.day + GameDate.DAYS_PER_SEASON - 1
    val placed = mutableListOf<EconomyEvent>()
    while (hits.isNotEmpty()) {
        val kind = hits.removeAt(random.nextInt(0, hits.size))
        val notice = (t.eventNoticeDays[kind] ?: 0).coerceIn(0, GameDate.DAYS_PER_SEASON - 1)
        val days = (t.eventDays[kind] ?: 1).coerceIn(1, GameDate.DAYS_PER_SEASON - notice)
        val starts = (firstDay.day + notice..lastDay - days + 1).filter { start ->
            placed.none { start <= it.endDay && it.startDay <= start + days - 1 } &&
                players.none { start < it.joinedDay + GameDate.DAYS_PER_SEASON }
        }
        if (starts.isEmpty()) continue
        val start = starts[random.nextInt(0, starts.size)]
        val strength = t.roll(random, kind)
        val item = when (kind) {
            EconomyEventKind.BUMPER_HARVEST -> {
                val crops = Wholesale.goods(t).filter { Catalog.item(it).category == ItemCategory.CROP }.sorted()
                crops.getOrNull(random.nextInt(0, crops.size.coerceAtLeast(1)))
            }

            EconomyEventKind.ANIMAL_DISEASE -> AnimalKind.entries[random.nextInt(0, AnimalKind.entries.size)].meat()

            else -> null
        }
        placed += EconomyEvent(kind, start, days, strength, item, announcedOn = start - notice)
    }
    return placed.sortedBy { it.startDay }
}

/** A strength for [kind], rolled in its [Tunables.eventStrengthPercent] range. */
private fun Tunables.roll(random: SeededRandom, kind: EconomyEventKind): Int {
    val range = eventStrengthPercent[kind] ?: PercentRange(0, 0)
    return random.nextInt(range.from, maxOf(range.from, range.to) + 1)
}

/**
 * What [event] does on its first morning, with [seed] for its own rolls ([eventStartSeed]): a bumper harvest brings its stock in at
 * once; inflation raises the price index (and the wage index follows); an animal disease picks its affected players,
 * each livestock-permit holder with [Tunables.diseaseAffectedPercent] chance (unless a scenario named them).
 */
internal fun GameState.eventStarts(event: EconomyEvent, seed: Int): GameState = when (event.kind) {
    EconomyEventKind.BUMPER_HARVEST -> {
        val itemId = event.itemId
        val stock = itemId?.let { wholesaleStock[it] }
        if (itemId == null || stock == null) {
            this
        } else {
            val extra = (Wholesale.normalStock(tunables, population, itemId) * event.strength + 50) / 100
            copy(wholesaleStock = wholesaleStock + (itemId to stock + extra))
        }
    }

    EconomyEventKind.INFLATION -> copy(
        priceIndexPermille = (priceIndexPermille * (100L + event.strength) / 100).toInt(),
    )
        .let { it.copy(wageIndexPermille = it.wageIndex()) }

    EconomyEventKind.ANIMAL_DISEASE -> if (event.affected != null) {
        this
    } else {
        // Every player rolls, permit or not, so who holds one never moves another player's roll.
        val random = SeededRandom(seed)
        val affected = players.filter { random.nextDouble() * 100 < tunables.diseaseAffectedPercent }
            .filter { it.livestockPermit }.map { it.id }
        copy(economyEvents = economyEvents.map { if (it == event) it.copy(affected = affected) else it })
    }

    else -> this
}

/**
 * Tonight's news ([NightSummary.news]): events announced tonight, starting tomorrow, or over today, the calendar's
 * included (announced and starting the same night).
 */
internal fun GameState.newsTonight(tonight: GameDate): List<EventNews> {
    val calendar = tunables.calendarEvents(tonight) + tunables.calendarEvents(tonight.next())
    return (economyEvents + calendar).flatMap { event ->
        listOfNotNull(
            EventNews(event, NewsKind.ANNOUNCED).takeIf { event.announcedOn == tonight.day },
            EventNews(event, NewsKind.STARTS).takeIf { event.startDay == tonight.day + 1 },
            EventNews(event, NewsKind.ENDS).takeIf { event.endDay == tonight.day },
        )
    }
}

/**
 * The calendar's numbers (CTL-821, [Tunables.calendar]): a payday ([Calendar.paydays]) puts the day's demand at
 * [paydayDemandPercent] (the design doc's stall demand row: payday ×1.3), multiplied with the day's others and capped.
 */
@Serializable
data class CalendarTunables(val paydayDemandPercent: Int = 130)
