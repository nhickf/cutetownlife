package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlinx.serialization.Serializable

/**
 * The helpers' numbers (CTL-980, D-1003; the design doc's helper rates): each helper's wage a night, the stall keeper's
 * cut of the stall's sales and the share of the night's buyers it keeps, and the away days the helpers work before the
 * player is put on hold.
 */
@Serializable
data class HelperTunables(
    /** The farmhand's wage a night (inflated): waters every growing plot, harvests the ripe ones into storage. */
    val farmhandPesos: Long = 120,
    /** The animal keeper's wage a night (inflated): feeds the herd from the feed stock; the eggs come in as usual. */
    val animalKeeperPesos: Long = 100,
    /** The stall keeper's wage a night (inflated), before its cut: lists what the player last listed. */
    val stallKeeperPesos: Long = 150,
    /** The stall keeper's cut, a percent of the stall's gross sales that night (rounded half up). */
    val stallKeeperCutPercent: Int = 5,
    /** The share of what the night's buyers would have taken from the player that they take from the stall keeper. */
    val stallKeeperSalesPercent: Int = 70,
    /** Away nights the helpers work; from the next the player is on hold ([onHold]). */
    val maxAwayDays: Int = 7,
)

/** The helpers a player hired before leaving a server world (CTL-980, [Action.HireHelpers]). */
@Serializable
data class Helpers(
    val farmhand: Boolean = false,
    val animalKeeper: Boolean = false,
    val stallKeeper: Boolean = false,
) {
    /** True when nobody is hired. */
    val none: Boolean get() = !farmhand && !animalKeeper && !stallKeeper
}

/**
 * What the player listed on the last day they stocked their stall (CTL-980): [day] and each good's [tiers] (the last
 * tier it was listed at that day), in the order first listed. The stall keeper lists these ([stallKept]).
 */
@Serializable
data class LastListed(val day: Int, val tiers: Map<String, Tier> = emptyMap())

/** Why the helpers stopped (CTL-980, [HelperNight.stopped]). */
@Serializable
enum class HelpersStopped {
    /** Cash couldn't cover the night's wages. */
    NO_MONEY,

    /** The player was away past [HelperTunables.maxAwayDays]: on hold. */
    AWAY_TOO_LONG,
}

/**
 * An away player's night (CTL-980, [PlayerNight.helpers]): what the helpers did ([watered] plots, [harvested] units a
 * crop into storage or the bag, [fed] animals, [eggs] laid, [listed] units a good on the stall), the [wages] paid
 * (the stall keeper's cut included), why they [stopped] tonight if they did, and whether the player was [onHold].
 * Stall sales are the night's [PlayerNight.sales].
 */
@Serializable
data class HelperNight(
    val awayDay: Int,
    val watered: Int = 0,
    val harvested: Map<String, Long> = emptyMap(),
    val fed: Int = 0,
    val eggs: Long = 0,
    val listed: Map<String, Long> = emptyMap(),
    val wages: Long = 0,
    val stopped: HelpersStopped? = null,
    val onHold: Boolean = false,
)

/** [Action.HireHelpers]: the helpers that work while the player is away; none hired clears them. No clock. */
internal fun GameState.hireHelpers(actor: String, action: Action.HireHelpers): Outcome {
    if (!player(actor).human) return reject(Rejection.HumansOnly)
    val helpers = Helpers(action.farmhand, action.animalKeeper, action.stallKeeper)
    return Outcome(updatePlayer(actor) { it.copy(helpers = helpers.takeUnless { h -> h.none }) })
}

/** The night of [date] is the player's how-manyth away night (1 = the day they left); null while here. */
fun Player.awayDay(today: Int): Int? = away?.let { today - it.day + 1 }

/** True on an away night past [HelperTunables.maxAwayDays] (CTL-980): growth and feed frozen, nothing runs. */
fun Player.onHold(t: Tunables, today: Int): Boolean = (awayDay(today) ?: 0) > t.helpers.maxAwayDays

/** What [helpers] cost a night before the stall keeper's cut, inflated. */
fun GameState.helperWages(helpers: Helpers): Long {
    val h = tunables.helpers
    return inflated(
        (if (helpers.farmhand) h.farmhandPesos else 0L) +
            (if (helpers.animalKeeper) h.animalKeeperPesos else 0L) +
            (if (helpers.stallKeeper) h.stallKeeperPesos else 0L),
    )
}

/** True while [player]'s stall keeper works tonight: away with one hired (the night clears helpers that stop). */
internal fun Player.stallKept(): Boolean = away != null && helpers?.stallKeeper == true

/** A note for the night: the helpers stopped. Args as [NoticeKind.HELPERS_STOPPED]. */
internal data class HelperStop(val playerId: String, val args: List<String>)

/** The helpers' night for every away player (CTL-980), in the night's [NightStep.AI_AND_HELPERS]. */
internal data class HelpersNight(
    val state: GameState,
    val nights: Map<String, HelperNight>,
    val stops: List<HelperStop>,
)

/**
 * The helpers' work before the stall sales (CTL-980), for every away player only (offline nobody is away, so nothing
 * runs): an away night past [HelperTunables.maxAwayDays] puts the player on hold (the helpers stop, noted "7 days");
 * otherwise the night's wages are paid first ([MoneyFlow.HELPER_WAGES]) or, when cash can't cover them, the helpers
 * stop (noted with the day) and do nothing. Then the stall keeper lists, the farmhand waters and harvests, the animal
 * keeper feeds.
 */
internal fun GameState.helpersAtWork(): HelpersNight {
    val nights = mutableMapOf<String, HelperNight>()
    val stops = mutableListOf<HelperStop>()
    val players = players.map { player ->
        val awayDay = player.awayDay(date.day) ?: return@map player
        if (player.onHold(tunables, date.day)) {
            val stopped = player.helpers != null
            if (stopped) stops += HelperStop(player.id, listOf("${tunables.helpers.maxAwayDays} days"))
            nights[player.id] = HelperNight(
                awayDay,
                stopped = HelpersStopped.AWAY_TOO_LONG.takeIf { stopped },
                onHold = true,
            )
            return@map player.copy(helpers = null)
        }
        val helpers = player.helpers
        if (helpers == null) {
            nights[player.id] = HelperNight(awayDay)
            return@map player
        }
        val wages = helperWages(helpers)
        if (player.cash < wages) {
            stops += HelperStop(player.id, listOf(date.day.toString()))
            nights[player.id] = HelperNight(awayDay, stopped = HelpersStopped.NO_MONEY)
            return@map player.copy(helpers = null)
        }
        var p = player.copy(cash = player.cash - wages).flow(MoneyFlow.HELPER_WAGES, -wages)
        var night = HelperNight(awayDay, wages = wages)
        if (helpers.stallKeeper) {
            val (listed, units) = stallListed(p)
            p = listed
            night = night.copy(listed = units)
        }
        if (helpers.farmhand) {
            val (tended, watered, harvested) = farmTended(p)
            p = tended
            night = night.copy(watered = watered, harvested = harvested)
        }
        if (helpers.animalKeeper) {
            val hungry = p.animals.filter { !it.fedToday }.map { it.id }.toSet()
            var stock = p.feedGrams
            var fed = 0
            val herd = p.animals.map { animal ->
                val need = animal.feedGrams(tunables)
                if (animal.id in hungry && need <= stock) {
                    stock -= need
                    fed++
                    animal.copy(fedToday = true)
                } else {
                    animal
                }
            }
            p = p.copy(animals = herd, feedGrams = stock)
            night = night.copy(fed = fed)
        }
        nights[player.id] = night
        p
    }
    return HelpersNight(copy(players = players), nights, stops)
}

/**
 * The stall keeper's listings: each good the player last listed ([Player.lastListed]), at its tier, as much as the
 * day's display room allows from the bag, then storage, oldest first; on display all day. Nothing when the player has
 * no stall, it is suspended, the market is closed by a storm, or the good can't be sold today.
 */
private fun GameState.stallListed(player: Player): Pair<Player, Map<String, Long>> {
    val stall = player.stall ?: return player to emptyMap()
    val last = player.lastListed ?: return player to emptyMap()
    if (player.stallSuspended(tunables) || marketClosedByStorm) return player to emptyMap()
    var p = player
    val units = mutableMapOf<String, Long>()
    var listings = stall.listings
    last.tiers.forEach { (itemId, tier) ->
        if (itemId !in tunables.villageDemand || salesBlocked(player.id, itemId)) return@forEach
        val limit = tunables.displayLimit(itemId, p.soldYesterday[itemId] ?: 0)
        val room = (limit - (p.shownToday[itemId] ?: 0)).coerceAtLeast(0)
        val fromBag = minOf(room, p.inventory.count(itemId))
        val fromStorage = minOf(room - fromBag, p.storage.count(itemId))
        if (fromBag + fromStorage == 0L) return@forEach
        val (bag, bagTaken) = p.inventory.take(itemId, fromBag)
        val (store, storeTaken) = p.storage.take(itemId, fromStorage)
        val batches = (bagTaken + storeTaken).sortedBy { it.acquiredOn.day }
        listings = listings + StallListing(itemId, batches, tier, stockedAt = Clock.DAY_START)
        units[itemId] = fromBag + fromStorage
        p = p.copy(
            inventory = bag,
            storage = store,
            shownToday = p.shownToday + (itemId to (p.shownToday[itemId] ?: 0) + fromBag + fromStorage),
        )
    }
    return p.copy(stall = stall.copy(listings = listings)) to units
}

/**
 * The farmhand's night: every ripe plot harvested (normal quality, a drought takes its share as for the player; a
 * regrowing crop starts again) into storage, or the bag when there is no chest or no slot for it; then every growing
 * plot watered (tonight it grows). Never plants or sells; no stamina, XP, tool wear or tally.
 */
private fun GameState.farmTended(player: Player): Triple<Player, Int, Map<String, Long>> {
    var p = player
    val harvested = mutableMapOf<String, Long>()
    p.plots.forEachIndexed { index, plot ->
        if (plot !is Plot.Ready) return@forEachIndexed
        val after = if (plot.regrowsLeft > 0) {
            Plot.Growing(
                cropId = plot.cropId,
                daysGrown = 0,
                wateredToday = false,
                daysNeeded = (tunables.bestSeasonDays(Catalog.item(plot.cropId)) + 1) / 2,
                yieldUnits = plot.yieldUnits,
                regrowsLeft = plot.regrowsLeft - 1,
            )
        } else {
            Plot.Empty
        }
        val units = droughtHarvest(plot.cropId, plot.yieldUnits)
        p = p.withPlot(index, after)
        if (units <= 0) return@forEachIndexed
        val fits = p.chestsPlaced() > 0 &&
            (p.storage.countOf(plot.cropId, Quality.NORMAL) > 0 || p.storageSlotsUsed() < p.storageSlots(tunables))
        p = if (fits) {
            p.copy(storage = p.storage.add(plot.cropId, units, on = date))
        } else {
            p.copy(inventory = p.inventory.add(plot.cropId, units, on = date))
        }
        harvested[plot.cropId] = (harvested[plot.cropId] ?: 0L) + units
    }
    var watered = 0
    p = p.copy(
        plots = p.plots.map { plot ->
            if (plot is Plot.Growing && !plot.wateredToday) {
                watered++
                plot.copy(wateredToday = true)
            } else {
                plot
            }
        },
    )
    return Triple(p, watered, harvested)
}

/**
 * The stall keeper's cut after the stall sales (CTL-980): [HelperTunables.stallKeeperCutPercent] of each kept stall's
 * gross [sales] tonight, rounded half up, out of cash as [MoneyFlow.HELPER_WAGES]. Returns the state and each cut.
 */
internal fun GameState.stallKeeperCuts(sales: List<StallSale>): Pair<GameState, Map<String, Long>> {
    val cuts = mutableMapOf<String, Long>()
    val players = players.map { player ->
        if (!player.stallKept()) return@map player
        val gross = sales.filter { it.playerId == player.id }.sumOf { it.income }
        val cut = (gross * tunables.helpers.stallKeeperCutPercent + 50) / 100
        if (cut <= 0) return@map player
        cuts[player.id] = cut
        player.charge(cut, unpaidRent = false).flow(MoneyFlow.HELPER_WAGES, -cut)
    }
    return copy(players = players) to cuts
}
