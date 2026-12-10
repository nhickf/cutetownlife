package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.CRAFTED_JEWELRY
import com.creativegrpcx.cutetownlife.core.sim.FestivalStallTunables
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.StallSale
import com.creativegrpcx.cutetownlife.core.sim.StallSales
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.festivalPool
import com.creativegrpcx.cutetownlife.core.sim.festivalSellable
import com.creativegrpcx.cutetownlife.core.sim.festivalStallOf
import com.creativegrpcx.cutetownlife.core.sim.festivalStallRefusal
import com.creativegrpcx.cutetownlife.core.sim.festivalStallRent
import com.creativegrpcx.cutetownlife.core.sim.foodCartsToday
import com.creativegrpcx.cutetownlife.core.sim.isCraftedJewelry
import com.creativegrpcx.cutetownlife.core.sim.isFestivalOwnGood
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.sim.salesBlocked
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.math.roundToLong

/** The map object kind of a festival stall slot on the plaza (CTL-927, `use: festivalstall`, `slot: 0..3`). */
internal const val FESTIVAL_STALL = "festivalstall"

/** The sprite a festival stall slot is drawn with while it is a placeholder on the map (CTL-927, CTL-913). */
internal const val FESTIVAL_STALL_SPRITE = "prop/stall"

/** The Calendar's festival detail and Today's festival line (CTL-927); the stalls open with the food carts. */
internal const val FESTIVAL_STALL_LINE = "Rent a festival stall from 12:00"

/** The tag a festival's own goods carry on the festival stall sheet (D-904). */
internal const val OWN_GOODS_TAG = "Festival goods sell more"

/** The slot number of a festival stall object (`slot`), or null for anything else. */
internal val Interactable.festivalSlot: Int?
    get() = if (kind == FESTIVAL_STALL) properties["slot"]?.toIntOrNull() else null

/**
 * The festival stall slots drawn while they are placeholders (CTL-927): each `use: festivalstall` object marked
 * `placeholder` gets the market stall's sprite ([FESTIVAL_STALL_SPRITE]) on its rectangle. Once Nhick places the
 * slots with their own art, the placeholder mark goes and so does this sprite.
 */
internal fun festivalStallSprites(interactables: List<Interactable>): List<MapSprite> =
    interactables.filter { it.kind == FESTIVAL_STALL && it.properties["placeholder"] == "true" }.map {
        MapSprite(it.id, it.name, FESTIVAL_STALL_SPRITE, it.rect, it.properties)
    }

/**
 * What the context button does at festival stall [slot] for [player] (CTL-927, D-904): your own slot is **Stall** (the
 * festival stall sheet); a slot another player rented is Disabled "Taken" (an AI neighbour's reads its name); a free
 * slot is **Rent**, Disabled with [festivalStallRefusal]'s words: "Taken", "Rented one", the rent when cash is short,
 * "Closed" out of hours.
 */
internal fun GameState.festivalStallVerb(player: Player, slot: Int): InReach {
    val stall = festivalStalls.firstOrNull { it.slot == slot }
    if (stall?.playerId == player.id) return InReach(Verb.Stall)
    if (stall != null) {
        val owner = players.firstOrNull { it.id == stall.playerId }
        val label = if (owner?.isNeighbor == true) owner.name else "Taken"
        return InReach(Verb.Rent, blocked = Blocked(label, "${owner?.name ?: "Someone"} rented this stall today."))
    }
    val refusal = festivalStallRefusal(player, slot) ?: return InReach(Verb.Rent)
    val label = when (refusal) {
        is Rejection.SlotTaken -> "Taken"
        Rejection.AlreadyRented -> "Rented one"
        is Rejection.NotEnoughCash -> pesos(festivalStallRent())
        else -> "Closed"
    }
    return InReach(Verb.Rent, blocked = Blocked(label, refusal.message()))
}

/** The rent confirm (CTL-927): "Rent this stall for ₱150? Unsold goods come home tonight." for [slot]. */
data class RentStallUi(val slot: Int, val message: String, val confirm: String)

/** The rent confirm for [slot] at today's rent. */
internal fun GameState.rentStallUi(slot: Int): RentStallUi {
    val rent = pesos(festivalStallRent())
    return RentStallUi(slot, "Rent this stall for $rent? Unsold goods come home tonight.", "Rent · $rent")
}

/** What the player chose on the festival stall sheet (CTL-927): the good, the amount (null: all) and the tier. */
data class FestivalStallView(val selected: String? = null, val quantity: Long? = null, val tier: Tier = Tier.FAIR)

/** One good from the bag on the festival stall sheet: what you [have], [own] when it is the festival's own good. */
data class FestivalGoodRow(
    val itemId: String,
    val name: String,
    val have: String,
    val own: Boolean,
    val enabled: Boolean,
    val why: String? = null,
)

/** One listing on your festival stall: the good at its [tier], [line] "8 kg on display", and Take back. */
data class FestivalListingRow(val itemId: String, val name: String, val tier: Tier, val line: String, val own: Boolean)

/**
 * The festival stall sheet (CTL-927, D-904; the stall sheet's layout, CTL-604): the [title] with the slot, the
 * [hours] line, what is [onDisplay] (each with Take back), the [goods] from the bag, the [selected] one with its
 * [quantity] (up to [maxQuantity]) at [tier], the day's estimated [prices] a unit for each tier, the [cost] of stocking
 * and whether you [canStock]; [blocked] says why nothing can go on now.
 */
data class FestivalStallSheet(
    val title: String,
    val hours: String,
    val onDisplay: List<FestivalListingRow>,
    val goods: List<FestivalGoodRow>,
    val selected: String?,
    val quantity: Long,
    val maxQuantity: Long,
    val tier: Tier,
    val prices: Map<Tier, String>,
    val cost: String,
    val canStock: Boolean,
    val blocked: String?,
)

private fun unitOf(itemId: String): String = if (Catalog.item(itemId).unit == ItemUnit.KG) "kg" else "pc"

private fun inCatalog(itemId: String): Boolean = Catalog.all.any { it.id == itemId }

/**
 * The festival stall sheet for [player] with [view]'s choice (the first good that can go on when none; all of it when
 * no amount is set). Goods are the bag's [festivalSellable] ones; prices read "≈" as the stall sheet's do (the stall
 * market's reference price, the roast pig at its catalog price), with "≈ N buyers today" from [festivalPool].
 */
fun GameState.festivalStallSheet(player: Player, view: FestivalStallView): FestivalStallSheet {
    val t = tunables
    val stall = festivalStallOf(player.id)
    val food = t.festivalFood
    val blocked = when {
        stall == null -> Rejection.NoFestivalStall.message()

        !foodCartsToday() -> Rejection.NoFestivalToday.message()

        player.clock < food.opens || player.clock.minutes + t.stallSetupCost.minutes > food.closes.minutes ->
            Rejection.StallClosed(food.opens, food.closes).message()

        else -> null
    }
    val listings = stall?.listings.orEmpty()
    val onDisplay = listings.map { listing ->
        FestivalListingRow(
            itemId = listing.itemId,
            name = itemName(listing.itemId),
            tier = listing.tier,
            line = "${listing.quantity} ${unitOf(listing.itemId)} on display",
            own = isFestivalOwnGood(listing.itemId),
        )
    }
    val sellable = (t.villageDemand.keys + FestivalStallTunables.WHOLE_ROAST_PIG + CRAFTED_JEWELRY).distinct()
        .filter { t.festivalSellable(it) && inCatalog(it) && player.inventory.count(it) > 0 }
    val goods = sellable.map { itemId ->
        val ban = saleBan(player.id, itemId)
        val why = when {
            ban != null -> ban.line
            salesBlocked(player.id, itemId) -> "${itemName(itemId)} can't be sold while the disease lasts."
            else -> null
        }
        FestivalGoodRow(
            itemId = itemId,
            name = itemName(itemId),
            have = "Have ${player.inventory.count(itemId)} · ≈ ${festivalPool(itemId)} buyers today",
            own = isFestivalOwnGood(itemId),
            enabled = blocked == null && why == null,
            why = why,
        )
    }
    val chosen = goods.firstOrNull { it.itemId == view.selected && it.enabled } ?: goods.firstOrNull { it.enabled }
    val max = chosen?.let { player.inventory.count(it.itemId) } ?: 0L
    val amount = (view.quantity ?: max).coerceIn(1, maxOf(1, max))
    val prices = chosen?.let { good ->
        val unit = if (good.itemId == FestivalStallTunables.WHOLE_ROAST_PIG || isCraftedJewelry(good.itemId)) {
            Catalog.item(good.itemId).basePrice.toDouble()
        } else {
            val listed = listings.filter { it.itemId == good.itemId }.sumOf { it.quantity } + amount
            StallSales.referencePrice(t, good.itemId, listed)
        }
        Tier.entries.associateWith { "≈ ${pesos((unit * it.priceFactor(t)).roundToLong())}/${unitOf(good.itemId)}" }
    }.orEmpty()
    return FestivalStallSheet(
        title = "Festival stall ${(stall?.slot ?: 0) + 1}",
        hours = "Open ${food.opens} to ${food.closes} · unsold goods come home tonight.",
        onDisplay = onDisplay,
        goods = goods,
        selected = chosen?.itemId,
        quantity = amount,
        maxQuantity = max,
        tier = view.tier,
        prices = prices,
        cost = "${costLabel(t.stallSetupCost)} · sales settle tonight",
        canStock = blocked == null && chosen != null,
        blocked = blocked,
    )
}

/**
 * The night summary's festival stall lines (CTL-927): "Festival stall · Pork · 6 of 8" a good with its income (every
 * tier of a good together).
 */
internal fun festivalSaleLines(sales: List<StallSale>): List<SummaryLine> = sales.groupBy { it.itemId }.map { (id, s) ->
    SummaryLine(
        "Festival stall · ${itemName(id)} · ${s.sumOf { it.sold }} of ${s.sumOf { it.stocked }}",
        s.sumOf { it.income },
        LineKind.Income,
    )
}

/**
 * An NPC vendor at a festival stall nobody rented (D-904: "NPC vendors take the slots nobody rents"): its [slot],
 * a stable [id] for its look, and where it stands ([at], behind the stall). Nothing to do with it.
 */
data class FestivalVendorUi(val slot: Int, val id: String, val at: PixelPoint)

/**
 * The NPC vendors on [map] (CTL-927): one behind each festival stall slot shown (the map is dressed, so only during
 * the festival afternoon) that no player rented today.
 */
internal fun GameState.festivalVendors(map: TiledMap): List<FestivalVendorUi> {
    val rented = festivalStalls.map { it.slot }.toSet()
    return map.interactables.mapNotNull { thing ->
        val slot = thing.festivalSlot ?: return@mapNotNull null
        if (slot in rented) return@mapNotNull null
        FestivalVendorUi(slot, "festival-vendor-$slot", PixelPoint(thing.rect.x + thing.rect.w / 2, thing.rect.y))
    }
}
