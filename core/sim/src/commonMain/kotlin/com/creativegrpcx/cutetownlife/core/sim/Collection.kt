package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlinx.serialization.Serializable

/** The four sets of the collection book (CTL-944, D-1201). Their entries are derived, see [collectionEntries]. */
enum class CollectionSet {
    /** Every crop in the catalog. */
    CROPS,

    /** Every fish in the catalog (the crab and the giant grouper too). */
    FISH,

    /** Everything the quarry's nodes and the cave's rocks can turn up (bars are smelted, so not entries). */
    MINED,

    /** The dish of every cooking recipe (Mel's bought fruit shake is not one). */
    DISHES,
}

/**
 * One item in a player's book ([Player.book]): the day it was first found ([firstFoundOn], a [GameDate.day]), the best
 * [Quality] seen and how many units (kg or pieces) were found in all ([count]).
 */
@Serializable
data class BookEntry(val firstFoundOn: Int, val best: Quality, val count: Long)

/**
 * The collection set's numbers ([Tunables.collection], CTL-944, D-1201). Each bonus works only while that player's
 * set is complete: [cropSeedDiscountPercent] off seed packs, [fishRarePercent] added to rare catch rows' weight (like
 * the fisher's perk, on top of it), [minedFindPercent] of each node's or rock's find (rounded down to whole kg),
 * [dishStaminaPercent] of a DISH's or snack's stamina when eaten (after the gold rule, rounded down).
 */
@Serializable
data class CollectionTunables(
    val cropSeedDiscountPercent: Int = 5,
    val fishRarePercent: Int = 5,
    val minedFindPercent: Int = 110,
    val dishStaminaPercent: Int = 110,
)

/** An entry that is new to the book after one action ([Outcome.found]), for the first-find card. */
@Serializable
data class NewFind(val itemId: String, val set: CollectionSet, val quality: Quality)

/** How far a player is in a set ([collectionProgress]): entries [found] of [total], [gold] of them found at GOLD. */
data class CollectionProgress(val found: Int, val total: Int, val gold: Int)

private val ENTRIES: Map<CollectionSet, List<String>> by lazy {
    val mining = MiningTunables()
    mapOf(
        CollectionSet.CROPS to Catalog.all.filter { it.category == ItemCategory.CROP }.map { it.id },
        CollectionSet.FISH to Catalog.all.filter { it.category == ItemCategory.FISH }.map { it.id },
        CollectionSet.MINED to (mining.nodeFinds + mining.floorBands.flatMap { it.finds }).map { it.itemId }.distinct(),
        CollectionSet.DISHES to CookingTunables.DEFAULT_RECIPES.values.map { it.dish }.distinct(),
    )
}

/** The item ids of [set], derived from the catalog, the mining tables and the default recipes, in a stable order. */
fun collectionEntries(set: CollectionSet): List<String> = ENTRIES.getValue(set)

/** The set [itemId] belongs to, or null when no set has it (such an item never enters the book). */
fun collectionSetOf(itemId: String): CollectionSet? = ENTRIES.entries.firstOrNull { itemId in it.value }?.key

/** [player]'s book entry for [itemId], or null while it hasn't been found. */
fun bookEntry(player: Player, itemId: String): BookEntry? = player.book[itemId]

/** [player]'s progress in [set]. */
fun collectionProgress(player: Player, set: CollectionSet): CollectionProgress {
    val found = collectionEntries(set).mapNotNull { player.book[it] }
    return CollectionProgress(found.size, collectionEntries(set).size, found.count { it.best == Quality.GOLD })
}

/** True once every entry of [set] is in [Player.book]: the set's bonus is on. */
fun Player.setComplete(set: CollectionSet): Boolean = set in setsComplete

/**
 * [units] of [itemId] found at [quality] on [day] (a harvest, a catch, a mined find, a cooked batch; never a purchase,
 * a trade or a gift): the entry is created or updated ([BookEntry.best] the highest, [BookEntry.count] added). Items
 * in no set change nothing. Completing a set records its day in [Player.setsComplete].
 */
internal fun Player.bookFound(itemId: String, quality: Quality, units: Long, day: Int): Player {
    val set = collectionSetOf(itemId) ?: return this
    val old = book[itemId]
    val entry = if (old == null) {
        BookEntry(day, quality, units)
    } else {
        old.copy(best = maxOf(old.best, quality), count = old.count + units)
    }
    val updated = book + (itemId to entry)
    val done = set !in setsComplete && collectionEntries(set).all { it in updated }
    return copy(book = updated, setsComplete = if (done) setsComplete + (set to day) else setsComplete)
}

/** What [after] added to [before]'s book and the sets it completed ([Outcome.found] and its sibling). */
internal fun newFinds(before: Player?, after: Player?): Pair<List<NewFind>, List<CollectionSet>> {
    if (before == null || after == null) return emptyList<NewFind>() to emptyList()
    val found = after.book.filterKeys { it !in before.book }.map { (id, entry) ->
        NewFind(id, checkNotNull(collectionSetOf(id)), entry.best)
    }
    val sets = after.setsComplete.keys.filter { it !in before.setsComplete }
    return found to sets
}

/** A seed pack for [player]: [seedPrice] less [CollectionTunables.cropSeedDiscountPercent] with the crops set, half up. */
fun GameState.seedPrice(player: Player, cropId: String): Long {
    val price = seedPrice(cropId)
    return if (player.setComplete(CollectionSet.CROPS)) {
        (price * (100 - tunables.collection.cropSeedDiscountPercent) + 50) / 100
    } else {
        price
    }
}
