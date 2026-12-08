package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlinx.serialization.Serializable

/**
 * The house's storage (CTL-888, D-805; DECISIONS 2026-12-08): each chest placed in the house adds [slotsPerChest]
 * slots to one store shared by all of them; a slot is one item at one quality, any amount. Nested in
 * [Tunables.storage].
 */
@Serializable
data class StorageTunables(val slotsPerChest: Int = 24)

/** The chests [Player] has placed in the house (one in the box doesn't count). */
fun Player.chestsPlaced(): Int = furniture.placed.count { it.kind == FurnitureKind.CHEST }

/** The slots [Player.storage] has: [StorageTunables.slotsPerChest] for each chest placed. */
fun Player.storageSlots(t: Tunables): Int = chestsPlaced() * t.storage.slotsPerChest

/** The slots [Player.storage] fills: one per item and quality held. */
fun Player.storageSlotsUsed(): Int = storage.slotCount()

/** One per item and quality this inventory holds (a storage slot each, CTL-888). */
fun Inventory.slotCount(): Int = batches.values.sumOf { list -> list.map { it.quality }.distinct().size }

/** Units of [itemId] of [quality] this inventory holds. */
fun Inventory.countOf(itemId: String, quality: Quality): Long =
    batches[itemId].orEmpty().filter { it.quality == quality }.sumOf { it.quantity }

/** Whether [itemId] can't go in a chest: tools (as for gifts, [cantGive]). */
fun cantStore(itemId: String): Boolean = Catalog.item(itemId).category == ItemCategory.TOOL

/**
 * Why [Action.StoreItems] of [amount] [itemId] of [quality] would be refused for [player], or null when it goes
 * through: [Rejection.InvalidQuantity], [Rejection.CantStore], [Rejection.NoChest], [Rejection.NotInBag],
 * [Rejection.StorageFull] (a new slot past [storageSlots]; adding to a slot already in use always fits).
 */
fun Tunables.storeRefusal(player: Player, itemId: String, quality: Quality, amount: Long): Rejection? = when {
    amount < 1 -> Rejection.InvalidQuantity(amount)

    Catalog.all.none { it.id == itemId } || cantStore(itemId) -> Rejection.CantStore(itemId)

    player.chestsPlaced() == 0 -> Rejection.NoChest

    player.inventory.countOf(itemId, quality) < amount -> Rejection.NotInBag(itemId, quality)

    player.storage.countOf(itemId, quality) == 0L && player.storageSlotsUsed() >= player.storageSlots(this) ->
        Rejection.StorageFull(player.storageSlots(this))

    else -> null
}

/**
 * Why [Action.TakeItems] of [amount] [itemId] of [quality] would be refused for [player], or null:
 * [Rejection.InvalidQuantity], [Rejection.NoChest], [Rejection.NotInStorage].
 */
fun takeRefusal(player: Player, itemId: String, quality: Quality, amount: Long): Rejection? = when {
    amount < 1 -> Rejection.InvalidQuantity(amount)
    player.chestsPlaced() == 0 -> Rejection.NoChest
    player.storage.countOf(itemId, quality) < amount -> Rejection.NotInStorage(itemId, quality)
    else -> null
}

/**
 * [Action.StoreItems]: [amount] units of [itemId] of [quality] from the bag into the chests, oldest first, keeping
 * the day each batch arrived (they age on as in the bag). No clock or stamina.
 */
internal fun GameState.storeItems(actor: String, itemId: String, quality: Quality, amount: Long): Outcome {
    tunables.storeRefusal(player(actor), itemId, quality, amount)?.let { return reject(it) }
    return Outcome(
        updatePlayer(actor) {
            val (bag, moved) = it.inventory.takeOfQualityOldest(itemId, quality, amount)
            it.copy(inventory = bag, storage = it.storage.addAll(itemId, moved))
        },
    )
}

/** [Action.TakeItems]: [amount] units of [itemId] of [quality] from the chests into the bag, oldest first. */
internal fun GameState.takeItems(actor: String, itemId: String, quality: Quality, amount: Long): Outcome {
    takeRefusal(player(actor), itemId, quality, amount)?.let { return reject(it) }
    return Outcome(
        updatePlayer(actor) {
            val (store, moved) = it.storage.takeOfQualityOldest(itemId, quality, amount)
            it.copy(storage = store, inventory = it.inventory.addAll(itemId, moved))
        },
    )
}

/**
 * Whether storing placed chest [index] in the box would leave [Player.storage] more slots than the chests left hold
 * ([Rejection.StorageInUse]).
 */
internal fun Player.storageOverflowsWithout(index: Int, t: Tunables): Boolean {
    val piece = furniture.placed.getOrNull(index) ?: return false
    if (piece.kind != FurnitureKind.CHEST) return false
    return storageSlotsUsed() > (chestsPlaced() - 1) * t.storage.slotsPerChest
}

/** Takes [quantity] units of [itemId] of [quality], oldest first: the inventory left and the batches taken. */
private fun Inventory.takeOfQualityOldest(
    itemId: String,
    quality: Quality,
    quantity: Long,
): Pair<Inventory, List<Batch>> {
    val (ofQuality, others) = batches[itemId].orEmpty().partition { it.quality == quality }
    val (left, taken) = splitOldest(ofQuality, quantity)
    return Inventory(batches - itemId).addAll(itemId, others + left) to taken
}
