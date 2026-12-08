package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.cantStore
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.countOf
import com.creativegrpcx.cutetownlife.core.sim.shelfExtraDays
import com.creativegrpcx.cutetownlife.core.sim.storageSlots
import com.creativegrpcx.cutetownlife.core.sim.storageSlotsUsed
import com.creativegrpcx.cutetownlife.core.sim.storeRefusal
import com.creativegrpcx.cutetownlife.core.sim.takeRefusal
import com.creativegrpcx.cutetownlife.core.ui.itemName

/** What the player chose on the chest's sheet (CTL-888): the cell, the side it is on and the stepper's amount. */
data class StorageView(
    val itemId: String? = null,
    val quality: Quality = Quality.NORMAL,
    val fromChest: Boolean = false,
    val amount: Int = 1,
)

/** One cell: an item at a quality and what is held; [enabled] is false for tools; [spoilsTonight] marks the batch. */
data class StorageCell(
    val itemId: String,
    val quality: Quality,
    val name: String,
    val count: Long,
    val enabled: Boolean,
    val spoilsTonight: Boolean,
)

/**
 * The chest's sheet: the [chestLine] ("12 of 24 slots"), the [chest] and [bag] grids, the [selected] cell, the
 * stepper's [amount] of at most [max] (the All chip sends [max]) and the [button] (Store from the bag, Take from the
 * chest); [why] is the engine's reason when [canMove] is false.
 */
data class StorageSheet(
    val chestLine: String,
    val chest: List<StorageCell>,
    val bag: List<StorageCell>,
    val selected: StorageCell?,
    val fromChest: Boolean,
    val amount: Int,
    val max: Int,
    val button: String,
    val canMove: Boolean,
    val why: String?,
)

/** Whether any batch of [itemId] of [quality] in [inventory] is gone in tonight's night (the engine's rule). */
private fun GameState.spoilsTonight(player: Player, inventory: Inventory, itemId: String, quality: Quality): Boolean {
    val shelf = Catalog.item(itemId).shelfDays ?: return false
    val extra = player.shelfExtraDays(tunables)
    return inventory.batches[itemId].orEmpty().any {
        it.quality == quality && date.day - it.acquiredOn.day + 1 >= shelf + extra
    }
}

private fun GameState.cells(player: Player, inventory: Inventory): List<StorageCell> = Catalog.all.flatMap { item ->
    Quality.entries.mapNotNull { quality ->
        val count = inventory.countOf(item.id, quality)
        if (count > 0) {
            StorageCell(
                item.id,
                quality,
                itemName(item.id),
                count,
                enabled = !cantStore(item.id),
                spoilsTonight = spoilsTonight(player, inventory, item.id, quality),
            )
        } else {
            null
        }
    }
}

/** The chest's sheet for [player] with [view]'s choice (a cell no longer held is no choice). */
fun GameState.storageSheet(player: Player, view: StorageView): StorageSheet {
    val chest = cells(player, player.storage)
    val bag = cells(player, player.inventory)
    val side = if (view.fromChest) chest else bag
    val selected = side.firstOrNull { it.itemId == view.itemId && it.quality == view.quality && it.enabled }
    val max = selected?.count?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0
    val amount = view.amount.coerceIn(1, maxOf(1, max))
    val refusal = selected?.let {
        if (view.fromChest) {
            takeRefusal(player, it.itemId, it.quality, amount.toLong())
        } else {
            tunables.storeRefusal(player, it.itemId, it.quality, amount.toLong())
        }
    }
    return StorageSheet(
        chestLine = "${player.storageSlotsUsed()} of ${player.storageSlots(tunables)} slots",
        chest = chest,
        bag = bag,
        selected = selected,
        fromChest = view.fromChest,
        amount = amount,
        max = max,
        button = if (view.fromChest) "Take" else "Store",
        canMove = selected != null && refusal == null,
        why = refusal?.message(),
    )
}
