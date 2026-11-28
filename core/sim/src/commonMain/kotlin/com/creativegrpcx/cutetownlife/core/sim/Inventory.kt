package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlinx.serialization.Serializable

/** A harvest's quality (CTL-310): silver and gold sell for more at the stall and the wholesale market. */
@Serializable
enum class Quality { NORMAL, SILVER, GOLD }

/**
 * [quantity] units of one good that arrived on [acquiredOn], of one [quality]; goods age (and spoil) per batch.
 */
@Serializable
data class Batch(val quantity: Long, val acquiredOn: GameDate, val quality: Quality = Quality.NORMAL)

/**
 * What a player holds: per item id, batches of whole units, oldest first. Goods leave oldest first (FIFO), so the
 * freshest stay longest. Every quantity is a whole number of the item's units.
 */
@Serializable
data class Inventory(val batches: Map<String, List<Batch>> = emptyMap()) {
    /** Units of [itemId] held, or null when there are none (reads like a map). */
    operator fun get(itemId: String): Long? = batches[itemId]?.sumOf { it.quantity }

    /** Units of [itemId] held, 0 when there are none. */
    fun count(itemId: String): Long = get(itemId) ?: 0L

    /** Every item held with its total units. */
    val totals: Map<String, Long> get() = batches.mapValues { (_, list) -> list.sumOf { it.quantity } }

    /**
     * [quantity] more units of [itemId] of [quality] that arrived on [on]; goods from the same day and of the same
     * quality share a batch.
     */
    fun add(itemId: String, quantity: Long, on: GameDate, quality: Quality = Quality.NORMAL): Inventory =
        addAll(itemId, listOf(Batch(quantity, on, quality)))

    /** These [incoming] batches of [itemId] back in the inventory, keeping their dates and qualities. */
    fun addAll(itemId: String, incoming: List<Batch>): Inventory {
        val merged = (batches[itemId].orEmpty() + incoming.filter { it.quantity > 0 })
            .groupBy { it.acquiredOn to it.quality }
            .map { (key, same) -> Batch(same.sumOf { it.quantity }, key.first, key.second) }
            .sortedWith(compareBy({ it.acquiredOn.day }, { it.quality.ordinal }))
        return withItem(itemId, merged)
    }

    /** Takes [quantity] units of [itemId], oldest first: the inventory left and the batches taken. */
    fun take(itemId: String, quantity: Long): Pair<Inventory, List<Batch>> {
        require(quantity <= count(itemId)) { "only ${count(itemId)} $itemId held, asked for $quantity" }
        val (left, taken) = splitOldest(batches[itemId].orEmpty(), quantity)
        return withItem(itemId, left) to taken
    }

    /**
     * The night's aging on [night]: a batch spoils on the night it has aged its shelf life (plus [extraDays]).
     * Returns the inventory left and the units spoiled per item. Goods without a shelf life never spoil.
     */
    internal fun spoil(night: GameDate, extraDays: Int): Pair<Inventory, Map<String, Long>> {
        val spoiled = mutableMapOf<String, Long>()
        val kept = batches.mapValues { (itemId, list) ->
            val shelf = Catalog.item(itemId).shelfDays ?: return@mapValues list
            list.filter { batch ->
                val nights = night.day - batch.acquiredOn.day + 1
                val gone = nights >= shelf + extraDays
                if (gone) spoiled[itemId] = (spoiled[itemId] ?: 0L) + batch.quantity
                !gone
            }
        }.filterValues { it.isNotEmpty() }
        return Inventory(kept) to spoiled
    }

    private fun withItem(itemId: String, list: List<Batch>): Inventory =
        Inventory(if (list.isEmpty()) batches - itemId else batches + (itemId to list))

    companion object {
        /** An inventory of single batches that all arrived on [on]; handy for tests and new games. */
        fun of(vararg items: Pair<String, Long>, on: GameDate = GameDate.FIRST): Inventory =
            items.fold(Inventory()) { inventory, (itemId, quantity) -> inventory.add(itemId, quantity, on) }
    }
}

/** Splits [quantity] units off the oldest of [batches]: (what is left, what was taken), both oldest first. */
internal fun splitOldest(batches: List<Batch>, quantity: Long): Pair<List<Batch>, List<Batch>> {
    var needed = quantity
    val taken = mutableListOf<Batch>()
    val left = mutableListOf<Batch>()
    batches.forEach { batch ->
        when {
            needed == 0L -> left += batch

            batch.quantity <= needed -> {
                taken += batch
                needed -= batch.quantity
            }

            else -> {
                taken += batch.copy(quantity = needed)
                left += batch.copy(quantity = batch.quantity - needed)
                needed = 0
            }
        }
    }
    return left to taken
}
