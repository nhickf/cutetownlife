package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/**
 * The kinds of economy event (Design Review E3). Each one's [EconomyEvent.strength] is its headline percent; the
 * numbers it moves are [Tunables].
 */
@Serializable
enum class EconomyEventKind {
    /** The fuel index rises by the strength: feed at the cooperative and the wholesale market's outside stock cost more. */
    FUEL_HIKE,

    /**
     * A conflict overseas: fuel up by the strength, rice demand × [Tunables.conflictRiceDemandPercent], the NPC
     * household budget × [Tunables.conflictBudgetPercent].
     */
    CONFLICT_OVERSEAS,

    /** Dry season only: crops need [Tunables.droughtWaterings] waterings a day; vegetable harvests lose the strength. */
    DROUGHT,

    /** One crop's ([EconomyEvent.itemId]) wholesale stock rises by the strength of its normal stock, and stays up. */
    BUMPER_HARVEST,

    /** Pork or chicken ([EconomyEvent.itemId]): live animals of that kind can't be bought or sold, demand falls by the strength. */
    ANIMAL_DISEASE,

    /** A festival: the NPC household budget and every good's demand rise by the strength. */
    FESTIVAL_BOOM,

    /** A New Year step: seed, upgrade and permit prices rise by the strength, and the wage index follows. */
    INFLATION,
}

/** The host setting for economy events: how often a season rolls one (Normal, Low) or none at all (Off). */
@Serializable
enum class EventFrequency { NORMAL, LOW, OFF }

/**
 * One economy event: [kind] runs from the morning of [startDay] for [days] days with [strength] (its headline
 * percent), on [itemId] for a kind that targets a good. It is announced on the night of [announcedOn], so it shows
 * in that night's [NightSummary.news] before it starts.
 */
@Serializable
data class EconomyEvent(
    val kind: EconomyEventKind,
    val startDay: Int,
    val days: Int,
    val strength: Int,
    val itemId: String? = null,
    val announcedOn: Int = startDay,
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
data class EventNews(val event: EconomyEvent, val what: NewsKind)

/** The events that raise the fuel index. */
private val FUEL_KINDS = setOf(EconomyEventKind.FUEL_HIKE, EconomyEventKind.CONFLICT_OVERSEAS)

/** Whether [this] raises the fuel index (a fuel hike or a conflict overseas). */
val EconomyEvent.raisesFuel: Boolean get() = kind in FUEL_KINDS

/** The events running today. */
val GameState.eventsToday: List<EconomyEvent> get() = economyEvents.filter { it.runsOn(date.day) }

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
 * Today's factor on [itemId]'s wholesale prices (1.0: none): the fuel index passes [Tunables.fuelWholesalePassPercent]
 * of its rise to the outside stock, and a good's demand ([goodDemandPercent]) moves its price as the market's
 * √(demand ÷ supply) does.
 */
fun GameState.wholesaleFactor(itemId: String): Double {
    val fuel = 1 + (fuelPercent() - 100) * tunables.fuelWholesalePassPercent / 10_000.0
    return fuel * sqrt(goodDemandPercent(itemId) / 100.0)
}

/** Today's events' multiplier on the NPC household budget, in percent (a festival's is in [demandMultiplierPercent]). */
fun GameState.eventBudgetPercent(): Int =
    if (running(EconomyEventKind.CONFLICT_OVERSEAS).isNotEmpty()) tunables.conflictBudgetPercent else 100

/** Today's festival boom, in percent of the day's buyers and budget (null without one). */
fun GameState.festivalPercent(): Int? = running(EconomyEventKind.FESTIVAL_BOOM).maxOfOrNull { 100 + it.strength }

/** Whether a drought runs today. */
val GameState.droughtToday: Boolean get() = running(EconomyEventKind.DROUGHT).isNotEmpty()

/** The waterings a crop needs today to grow tonight: [Tunables.droughtWaterings] in a drought, else 1. */
fun GameState.wateringsNeeded(): Int = if (droughtToday) tunables.droughtWaterings.coerceAtLeast(1) else 1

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

/** Whether live animals of [kind] can't be bought or sold today (an animal disease on its meat). */
fun GameState.animalSalesBlocked(kind: AnimalKind): Boolean =
    running(EconomyEventKind.ANIMAL_DISEASE).any { it.itemId == kind.meat() }

/** [price] after the inflation so far ([GameState.priceIndexPermille]), rounded half up. */
fun GameState.inflated(price: Long): Long = (price * priceIndexPermille + 500) / 1_000

/** A seed pack of the crop [cropId] today. */
fun GameState.seedPrice(cropId: String): Long = inflated(checkNotNull(Catalog.item(cropId).crop).seedPrice.toLong())

/** [upgrade]'s price at the Hardware Store today. */
fun GameState.upgradePrice(upgrade: Upgrade): Long = inflated(tunables.price(upgrade))

/** What the livestock permit costs [player] today ([Tunables.permitPrice] after inflation). */
fun GameState.livestockPermitPrice(player: Player): Long =
    inflated(tunables.permitPrice(player, tunables.livestockPermitPrice))

/** The livestock permit's season renewal today. */
fun GameState.livestockPermitRenewal(): Long = inflated(tunables.livestockPermitRenewal)

/** Salt for the events' own random stream, so rolling them never moves the weather's. */
private const val EVENT_STREAM = 0x4E3E_5EED

/**
 * The events rolled on the night of [tonight] for the season that starts tomorrow ([firstDay]), from a stream of
 * their own seeded by [seed] (the game's stream as it stands, which they never advance). Off rolls none. Each New
 * Year from year 2 rolls inflation ([Tunables.inflationChancePercent]); every season rolls at most one other event
 * ([Tunables.eventChancePercent]), announced [Tunables.eventNoticeDays] ahead and over by the season's end, and none
 * that would start in a player's first season ([Player.joinedDay]). A drought only comes in the Dry season.
 */
internal fun GameState.rollEvents(seed: Int, tonight: GameDate, firstDay: GameDate): List<EconomyEvent> {
    val t = tunables
    if (t.economyEvents == EventFrequency.OFF) return emptyList()
    val random = SeededRandom(seed xor EVENT_STREAM)
    val rolled = mutableListOf<EconomyEvent>()
    val inflationChance = t.inflationChancePercent[t.economyEvents] ?: 0
    if (firstDay.season == Season.DRY && firstDay.day > 1 && random.nextDouble() * 100 < inflationChance) {
        val strength = t.roll(random, EconomyEventKind.INFLATION)
        rolled += EconomyEvent(EconomyEventKind.INFLATION, firstDay.day, 1, strength, announcedOn = tonight.day)
    }
    if (random.nextDouble() * 100 >= (t.eventChancePercent[t.economyEvents] ?: 0)) return rolled
    val kinds = SEASONAL_KINDS.filter { it != EconomyEventKind.DROUGHT || firstDay.season == Season.DRY }
    val kind = kinds[random.nextInt(0, kinds.size)]
    val notice = t.eventNoticeDays.coerceIn(0, GameDate.DAYS_PER_SEASON - 1)
    val days = (t.eventDays[kind] ?: 1).coerceIn(1, GameDate.DAYS_PER_SEASON - notice)
    val start = firstDay.day + random.nextInt(notice, GameDate.DAYS_PER_SEASON - days + 1)
    val strength = t.roll(random, kind)
    val item = when (kind) {
        EconomyEventKind.BUMPER_HARVEST -> {
            val crops = Wholesale.goods(t).filter { Catalog.item(it).category == ItemCategory.CROP }.sorted()
            crops.getOrNull(random.nextInt(0, crops.size.coerceAtLeast(1)))
        }

        EconomyEventKind.ANIMAL_DISEASE -> AnimalKind.entries[random.nextInt(0, AnimalKind.entries.size)].meat()

        else -> null
    }
    if (players.any { start < it.joinedDay + GameDate.DAYS_PER_SEASON }) return rolled
    return rolled + EconomyEvent(kind, start, days, strength, item, announcedOn = start - notice)
}

/** The kinds a season may roll (inflation comes at New Year on its own). */
private val SEASONAL_KINDS = EconomyEventKind.entries - EconomyEventKind.INFLATION

/** A strength for [kind], rolled in its [Tunables.eventStrengthPercent] range. */
private fun Tunables.roll(random: SeededRandom, kind: EconomyEventKind): Int {
    val range = eventStrengthPercent[kind] ?: PercentRange(0, 0)
    return random.nextInt(range.from, maxOf(range.from, range.to) + 1)
}

/**
 * What an event does on its first morning: a bumper harvest brings its stock in at once, inflation raises the price
 * index (and the wage index follows).
 */
internal fun GameState.eventStarts(event: EconomyEvent): GameState = when (event.kind) {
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

    else -> this
}

/** Tonight's news ([NightSummary.news]): events announced tonight, starting tomorrow, or over today. */
internal fun GameState.newsTonight(tonight: GameDate): List<EventNews> = economyEvents.flatMap { event ->
    listOfNotNull(
        EventNews(event, NewsKind.ANNOUNCED).takeIf { event.announcedOn == tonight.day },
        EventNews(event, NewsKind.STARTS).takeIf { event.startDay == tonight.day + 1 },
        EventNews(event, NewsKind.ENDS).takeIf { event.endDay == tonight.day },
    )
}
