package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.CollectionProgress
import com.creativegrpcx.cutetownlife.core.sim.CollectionSet
import com.creativegrpcx.cutetownlife.core.sim.CollectionTunables
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.NewFind
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.collectionSetOf

// The collection book's words (CTL-945, D-1201): set titles, bonus lines, an entry's kind and a not-found hint, the
// first-find toast and card, the set-complete card. Facts come from core:sim's catalog and tables, never typed here.
// Every line ≤ COLLECTION_MAX_LINE characters (CollectionTextsTest scans them all).

/** The longest line any collection text may be. */
const val COLLECTION_MAX_LINE: Int = 70

/** The set's page title: "Crop log". */
fun CollectionSet.title(): String = when (this) {
    CollectionSet.CROPS -> "Crop log"
    CollectionSet.FISH -> "Fish log"
    CollectionSet.MINED -> "Mined log"
    CollectionSet.DISHES -> "Dish log"
}

/** What a complete [set] gives, from [tunables]: "Seeds cost 5% less". */
fun setBonusLine(set: CollectionSet, tunables: CollectionTunables): String = when (set) {
    CollectionSet.CROPS -> "Seeds cost ${tunables.cropSeedDiscountPercent}% less"
    CollectionSet.FISH -> "Rare fish bite ${tunables.fishRarePercent}% more often"
    CollectionSet.MINED -> "${tunables.minedFindPercent - 100}% more from every rock"
    CollectionSet.DISHES -> "Meals restore ${tunables.dishStaminaPercent - 100}% more stamina"
}

/**
 * The entry's kind and where it comes from, from core:sim's tables in [tunables]: "Crop · 4 days to grow", "Fish · pond
 * and river", "Mined · floors 11–20", "Mined · quarry rocks", "Dish · Cooking 4". An item in no set gets its name.
 */
fun entryKind(itemId: String, tunables: Tunables = Tunables()): String = when (collectionSetOf(itemId)) {
    CollectionSet.CROPS -> "Crop · ${growDays(itemId)} days to grow"
    CollectionSet.FISH -> "Fish · ${fishPlaces(itemId, tunables).joinToString(" and ") { it.where }}"
    CollectionSet.MINED -> "Mined · ${minedPlaces(itemId, tunables).joinToString(", ") { it.short }}"
    CollectionSet.DISHES -> "Dish · Cooking ${recipeLevel(itemId, tunables)}"
    null -> itemName(itemId)
}

/**
 * How to find an entry not yet in the book, never naming it: "Plant its seeds on one of your plots", "River · Fishing 2
 * and a bangka", "Cave floors 11–20", "A recipe at Cooking 6". The rarest fish (a row of weight 1 or less) is "???";
 * a fossil (core:sim's `MiningTunables.wholeFinds`, CTL-963) is [FOSSIL_HINT].
 */
fun notFoundHint(itemId: String, tunables: Tunables = Tunables()): String = when (collectionSetOf(itemId)) {
    CollectionSet.CROPS -> "Plant its seeds on one of your plots"

    CollectionSet.FISH -> fishPlaces(itemId, tunables).first().let { if (it.secret) "???" else it.hint }

    CollectionSet.MINED -> if (itemId in tunables.mining.wholeFinds) {
        FOSSIL_HINT
    } else {
        minedPlaces(itemId, tunables).joinToString(" or ") { it.hint }.replaceFirstChar { it.uppercase() }
    }

    CollectionSet.DISHES -> "A recipe at Cooking ${recipeLevel(itemId, tunables)}"

    null -> "???"
}

/** The not-found hint of a fossil (CTL-963): never where exactly, never the name. */
const val FOSSIL_HINT: String = "Something old, deep down."

/** The toast on a first find: "New in your book: milkfish". */
fun firstFindToast(itemId: String): String = "New in your book: ${itemName(itemId).lowercase()}"

/** The first-find card's lines (D-1201): [title] "New find: Milkfish", [where] (its kind), [quality], [progress]. */
data class FirstFindCard(val title: String, val where: String, val quality: String, val progress: String)

/** The card for [find], with its set's [progress] after it: "Fish log 2 of 7". */
fun firstFindCard(find: NewFind, progress: CollectionProgress, tunables: Tunables = Tunables()): FirstFindCard =
    FirstFindCard(
        title = "New find: ${itemName(find.itemId)}",
        where = entryKind(find.itemId, tunables),
        quality = "Quality: ${find.quality.title().lowercase()}",
        progress = "${find.set.title()} ${progress.found} of ${progress.total}",
    )

/** The set-complete card: [title] "Crop log complete!", [bonus] "From now on seeds cost 5% less". */
data class SetCompleteCard(val title: String, val bonus: String)

/** The card shown when [set] is complete, its bonus from [tunables]. */
fun setCompleteCard(set: CollectionSet, tunables: CollectionTunables): SetCompleteCard = SetCompleteCard(
    title = "${set.title()} complete!",
    bonus = "From now on ${setBonusLine(set, tunables).replaceFirstChar { it.lowercase() }}",
)

/** The app's set line (CTL-946, D-1201): "Crop log · 5 of 7". */
fun bookSetLine(set: CollectionSet, found: Int, total: Int): String = "${set.title()} · $found of $total"

/** The set line's bonus once [set] is complete: "Complete: seeds cost 5% less". */
fun bookCompleteLine(set: CollectionSet, tunables: CollectionTunables): String =
    "Complete: ${setBonusLine(set, tunables).replaceFirstChar { it.lowercase() }}"

/** When an entry was first found, from its [day] number: "First found Rainy 9, year 1". */
fun firstFoundLine(day: Int): String = GameDate(day).let { "First found ${it.dayLabel}, year ${it.year}" }

/** How much of [itemId] the player has found in all, by its set and unit: "You have grown 120 kg". */
fun bookCountLine(itemId: String, count: Long): String {
    val verb = when (collectionSetOf(itemId)) {
        CollectionSet.CROPS -> "grown"
        CollectionSet.FISH -> "caught"
        CollectionSet.DISHES -> "cooked"
        else -> "found"
    }
    val unit = if (Catalog.item(itemId).unit == ItemUnit.KG) " kg" else ""
    return "You have $verb $count$unit"
}

/** A quality page not reached yet. */
const val BOOK_NOT_YET: String = "Not yet"

/** A quality's name: "Normal", "Silver", "Gold". */
fun Quality.title(): String = name.lowercase().replaceFirstChar { it.uppercase() }

private fun growDays(itemId: String): Int = Catalog.item(itemId).crop?.growDays ?: 0

private fun recipeLevel(itemId: String, tunables: Tunables): Int =
    tunables.cooking.recipes.values.firstOrNull { it.dish == itemId }?.level ?: 1

/** A place a fish is caught: [where] for its kind line, [hint] with what it needs, [secret] for the rarest row. */
private class FishPlace(val where: String, val hint: String, val secret: Boolean)

/** Where [itemId] bites, spot by spot in the enum's order (the easiest first), then the river's traps for the crab. */
private fun fishPlaces(itemId: String, tunables: Tunables): List<FishPlace> {
    val fishing = tunables.fishing
    val spots = FishingSpot.entries.mapNotNull { spot ->
        val rules = fishing.spots[spot] ?: return@mapNotNull null
        val row = rules.catches.firstOrNull { it.itemId == itemId } ?: return@mapNotNull null
        val level = maxOf(rules.level, row.fromLevel)
        val night = row.nightFrom != null
        val (where, hint) = when (spot) {
            FishingSpot.POND -> "pond" to "Pond · any rod"

            FishingSpot.RIVER -> "river" to "River · Fishing $level and a bangka"

            FishingSpot.COAST -> "coast" to if (level > 1) {
                "Coast and pier · Fishing $level and the fishing pier"
            } else {
                "Coast and pier · needs the fishing pier"
            }

            FishingSpot.DEEP_SEA -> "deep sea" to "Deep sea · Fishing $level"
        }
        FishPlace(
            where = if (night) "$where at night" else where,
            hint = if (night) "$hint · at night" else hint,
            secret = row.weightPercent <= 1,
        )
    }
    val traps = if (itemId == TRAP_CATCH) {
        listOf(FishPlace("river traps", "River traps · Fishing ${fishing.trapLevel}", secret = false))
    } else {
        emptyList()
    }
    return (spots + traps).ifEmpty { listOf(FishPlace("water", "???", secret = true)) }
}

/** What the river's traps hold (core:sim's CollectTraps lands crab). */
private const val TRAP_CATCH = "crab"

/** A place a find turns up: [short] for its kind line ("quarry rocks", "floors 1–10"), [hint] for the not-found line. */
private class MinedPlace(val short: String, val hint: String)

/** The quarry's rocks when its nodes hold [itemId], then each run of cave floors whose band holds it. */
private fun minedPlaces(itemId: String, tunables: Tunables): List<MinedPlace> {
    val mining = tunables.mining
    val places = mutableListOf<MinedPlace>()
    if (mining.nodeFinds.any { it.itemId == itemId }) places += MinedPlace("quarry rocks", "quarry rocks")
    val bands = mining.floorBands.sortedBy { it.fromFloor }
    val floors = bands.flatMapIndexed { i, band ->
        val last = (bands.getOrNull(i + 1)?.fromFloor?.minus(1)) ?: mining.floors
        if (band.finds.any { it.itemId == itemId }) (band.fromFloor..last).toList() else emptyList()
    }
    runs(floors).forEach { (from, to) ->
        val range = if (from == to) "$from" else "$from–$to"
        val noun = if (from == to) "floor" else "floors"
        places += MinedPlace("$noun $range", "cave $noun $range")
    }
    return places.ifEmpty { listOf(MinedPlace("quarry", "the quarry")) }
}

/** [floors] (ascending) as runs of consecutive numbers: 1..10, 15..20. */
private fun runs(floors: List<Int>): List<Pair<Int, Int>> {
    val out = mutableListOf<Pair<Int, Int>>()
    for (f in floors) {
        val last = out.lastOrNull()
        if (last != null && last.second + 1 == f) out[out.lastIndex] = last.first to f else out += f to f
    }
    return out
}
