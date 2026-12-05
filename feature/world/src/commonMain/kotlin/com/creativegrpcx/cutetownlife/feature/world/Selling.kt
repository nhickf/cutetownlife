package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Haggle
import com.creativegrpcx.cutetownlife.core.sim.HaggleAnswer
import com.creativegrpcx.cutetownlife.core.sim.HaggleDeal
import com.creativegrpcx.cutetownlife.core.sim.Haggling
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.StallSales
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.displayLimit
import com.creativegrpcx.cutetownlife.core.sim.displayRoom
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm
import com.creativegrpcx.cutetownlife.core.sim.salesBlocked
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.math.roundToLong

/** An interactable's `use` for your market stall (CTL-604). */
internal const val STALL = "stall"

/** Tending the stall waits this long at most for a haggler (one tap of Tend). */
internal const val TEND_MINUTES = 30

/** How a tier reads on the sheet. */
val Tier.label: String
    get() = when (this) {
        Tier.CHEAP -> "Cheap"
        Tier.FAIR -> "Fair"
        Tier.PREMIUM -> "Premium"
    }

/**
 * One good from the bag on the stall sheet (D-105): what you [have], the [room] left on today's display (D-404: the
 * cap of 35 a good, less after a slow day), and [enabled]; [why] says what keeps it off the stall.
 */
data class StallGoodRow(
    val itemId: String,
    val name: String,
    val have: String,
    val room: Long,
    val enabled: Boolean,
    val why: String? = null,
)

/** One listing on display today: the good at its [tier] and how it is going ("12 of 35 sold so far"). */
data class StallListingRow(val name: String, val tier: Tier, val line: String)

/**
 * The stall sheet (D-105's stall part): the buyer [wave] now, what is [onDisplay] and how it sells, your open
 * [boardOrders] (D-404), the [goods] from the bag, the [selected] one with its [quantity] (up to [maxQuantity]) at
 * [tier], the day's estimated [prices] a unit for each tier, the [cost] of stocking and whether you [canStock]. Tend
 * waits at the stall for a haggler ([canTend]; [tendLine] counts the prompts left today).
 */
data class StallSheet(
    val wave: String,
    val onDisplay: List<StallListingRow>,
    val boardOrders: List<String>,
    val goods: List<StallGoodRow>,
    val selected: String?,
    val quantity: Long,
    val maxQuantity: Long,
    val tier: Tier,
    val prices: Map<Tier, String>,
    val cost: String,
    val canStock: Boolean,
    val blocked: String?,
    val canTend: Boolean,
    val tendLine: String,
)

/**
 * A haggler at the stall (Design Review N2): the [item], their [offer] against the tier's price ([tierPrice], at
 * [tier]), the [counter] at the midpoint and its [counterChance]; prices are the day's estimate, the sale settles
 * at night.
 */
data class HaggleUi(
    val item: String,
    val tier: Tier,
    val offer: String,
    val tierPrice: String,
    val counter: String,
    val counterChance: Int,
)

/** "kg" or "pc". */
private fun unitOf(itemId: String): String = if (Catalog.item(itemId).unit == ItemUnit.KG) "kg" else "pc"

/**
 * The stall sheet for [player] with the [selected] good, [quantity] and [tier] they set (null: the first good they
 * can show, all the room allows). Sales so far are the engine's split up to now ([StallSales.soldByListing]);
 * prices are the reference price on an ordinary day with what would be on display, so they read "≈".
 */
fun GameState.stallSheet(player: Player, selected: String?, quantity: Long?, tier: Tier): StallSheet {
    val t = tunables
    val stall = player.stall
    val blocked = when {
        stall == null -> "You don't lease a stall."
        player.stallSuspended(t) -> "Unpaid rent: pay ${pesos(player.debt)} to open the stall again."
        marketClosedByStorm -> "The stalls stay shut through the super typhoon."
        else -> null
    }
    val listings = stall?.listings.orEmpty()
    val sold = StallSales.soldByListing(this, player.id, player.clock)
    val onDisplay = listings.mapIndexed { i, listing ->
        val name = itemName(listing.itemId)
        StallListingRow(name, listing.tier, "${sold.getOrElse(i) { 0L }} of ${listing.quantity} sold so far")
    }
    val goods = t.villageDemand.keys.filter { player.inventory.count(it) > 0 }.map { itemId ->
        val room = displayRoom(player.id, itemId)
        val ban = saleBan(player.id, itemId)
        val why = when {
            ban != null -> ban.line
            salesBlocked(player.id, itemId) -> "${itemName(itemId)} can't be sold while the disease lasts."
            room == 0L -> "Display full today (${t.displayLimit(itemId, player.soldYesterday[itemId] ?: 0)})."
            else -> null
        }
        StallGoodRow(
            itemId = itemId,
            name = itemName(itemId),
            have = "Have ${player.inventory.count(itemId)} · room $room",
            room = room,
            enabled = blocked == null && why == null,
            why = why,
        )
    }
    val chosen = goods.firstOrNull { it.itemId == selected && it.enabled } ?: goods.firstOrNull { it.enabled }
    val max = chosen?.let { minOf(it.room, player.inventory.count(it.itemId)) } ?: 0L
    val amount = (quantity ?: max).coerceIn(1, maxOf(1, max))
    val prices = chosen?.let { good ->
        val listed = listings.filter { it.itemId == good.itemId }.sumOf { it.quantity } + amount
        val reference = StallSales.referencePrice(t, good.itemId, listed)
        Tier.entries.associateWith {
            "≈ ${pesos((reference * it.priceFactor(t)).roundToLong())}/${unitOf(good.itemId)}"
        }
    }.orEmpty()
    val promptsLeft = (t.haggling.promptsPerDay - player.hagglePromptsToday).coerceAtLeast(0)
    return StallSheet(
        wave = waveLine(player.clock),
        onDisplay = onDisplay,
        boardOrders = board.filter { it.playerId == player.id }.map { order ->
            val verb = if (order.side == OrderSide.SELL) "Selling" else "Buying"
            val left = order.lastDay - date.day + 1
            "Board: $verb ${order.quantity} ${unitOf(order.itemId)} ${itemName(order.itemId).lowercase()} at " +
                "${pesos(order.price)} · ${if (left == 1) "last day" else "$left days left"}"
        },
        goods = goods,
        selected = chosen?.itemId,
        quantity = amount,
        maxQuantity = max,
        tier = tier,
        prices = prices,
        cost = "${costLabel(t.stallSetupCost)} · sales settle tonight",
        canStock = blocked == null && chosen != null,
        blocked = blocked,
        canTend = blocked == null && listings.isNotEmpty() && player.haggle == null,
        tendLine = if (promptsLeft > 0) {
            "Tend: wait up to $TEND_MINUTES min for a haggler. $promptsLeft of ${t.haggling.promptsPerDay} left today."
        } else {
            "No more haggling prompts today: the rest settle within each tier."
        },
    )
}

/** The buyer wave at [clock]: which shoppers are out, and until when (Design Review B2's three waves). */
internal fun GameState.waveLine(clock: Clock): String {
    val waves = tunables.buyerWaves
    val names = listOf("Morning", "Midday", "Evening")
    val now = waves.indexOfFirst { clock >= it.start && clock < it.end }
    return when {
        now >= 0 -> "${names.getOrElse(now) { "Shoppers" }} shoppers until ${waves[now].end}."
        clock < waves.first().start -> "Shoppers come from ${waves.first().start}. Stock up before then."
        else -> "The shoppers have gone home. Sales settle tonight."
    }
}

/** The haggler waiting at [player]'s stall, priced as the stall sheet prices its goods. */
fun GameState.haggleUi(player: Player, haggle: Haggle): HaggleUi {
    val t = tunables
    val listed = player.stall?.listings?.getOrNull(haggle.listing)?.quantity ?: 1L
    val price = StallSales.referencePrice(t, haggle.itemId, listed) * haggle.tier.priceFactor(t)
    fun at(percent: Int) = pesos((price * percent / 100).roundToLong())
    return HaggleUi(
        item = itemName(haggle.itemId).lowercase(),
        tier = haggle.tier,
        offer = at(haggle.offerPercent),
        tierPrice = at(100),
        counter = at(Haggling.counterPercent(haggle.offerPercent)),
        counterChance = Haggling.counterChancePercent(t, player.level(Skill.BUSINESS)),
    )
}

/** What a toast says after the player answered a haggler ([deal]), with the prompt's prices ([ui]). */
internal fun haggleResult(deal: HaggleDeal, ui: HaggleUi): String = when {
    deal.answer == HaggleAnswer.ACCEPT -> "Sold for ${ui.offer}. They'll be back."
    deal.answer == HaggleAnswer.COUNTER && deal.pricePercent != null -> "They took it at ${ui.counter}."
    deal.answer == HaggleAnswer.COUNTER -> "They walked away."
    else -> "You kept it. They walked away."
}
