package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.feedPrice
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.livestockPermitPrice
import com.creativegrpcx.cutetownlife.core.sim.livestockPermitRenewal
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/** The cooperative counter's tabs (D-203): animals, feed, and bait with the pet treat (CTL-908) and the pantry (CTL-925). */
enum class CoopTab(val label: String) {
    Animals("Animals"),
    Feed("Feed"),
    Bait("Bait · Treats · Pantry"),
}

/**
 * The livestock permit row on the Animals tab: its [title] ("Livestock permit", then "Livestock permit · held"), the
 * [price] while it isn't [held], and the [note] once it is ("Renews for ₱250 each season"). **Buy permit** shows
 * while it isn't held.
 */
data class PermitRow(val title: String, val price: String, val held: Boolean, val note: String?)

/**
 * One animal for sale: its [name] ("Chick", "Piglet"), the [price] the engine charges, the room left ([room]: "Coop 5
 * of 8") and [needs] ("Needs Livestock 2") while the player's level is below it. The Buy button sends
 * [WorldAction.BuyAnimal] for [kind].
 */
data class AnimalBuyRow(val kind: AnimalKind, val name: String, val price: String, val room: String, val needs: String?)

/**
 * The Animals tab: for a butcher ([butcher]) the [permit] row and a row per [animals] kind; for any other role
 * [note] says "Butchers keep animals" and nothing is listed.
 */
data class CoopAnimals(
    val butcher: Boolean,
    val note: String?,
    val permit: PermitRow?,
    val animals: List<AnimalBuyRow>,
)

/**
 * The Feed tab: [price] ("Feed ₱25 a kg"), the butcher's [discount] line (null for other roles), what the bag
 * [has], the [corn] line, the [quantity] in kg (the stepper stops at [maxQuantity], what the cash covers, at least
 * 1), the [total] the engine charges and the [cost] line.
 */
data class CoopFeed(
    val price: String,
    val discount: String?,
    val has: String,
    val corn: String,
    val quantity: Long,
    val maxQuantity: Long,
    val total: String,
    val cost: String,
)

/**
 * The Bait tab (CTL-707): its [name] and the atlas [icon] (the name alone without it), the [price] a piece after
 * inflation, what the bag [has], the [quantity] (the stepper stops at [maxQuantity], what the cash covers, at least
 * 1), the [total] and the [cost] line.
 */
data class CoopBait(
    val name: String,
    val icon: String,
    val price: String,
    val has: String,
    val quantity: Long,
    val maxQuantity: Long,
    val total: String,
    val cost: String,
)

/**
 * The cooperative's animals and feed counter (CTL-707, CTL-808): the [hours] line in its [tone], the [tab] open (the
 * Animals tab by default) with its [animals], [feed] and [bait] parts, and whether [canBuy] (while open; the engine
 * refuses what the cash, the permit, the room or the level won't allow, with its reason).
 */
data class CoopSheet(
    val hours: String,
    val tone: Tone,
    val tab: CoopTab,
    val canBuy: Boolean,
    val animals: CoopAnimals,
    val feed: CoopFeed,
    val bait: CoopBait,
    /** CTL-908: the pet treat row under the bait, for every role. */
    val treats: CoopTreats,
    /** CTL-925: a row per pantry good under the treats, for every role. */
    val pantry: List<PantryRow> = emptyList(),
)

/**
 * The animals and feed counter for [player] on [tab], with the [quantity] they set (null: 1), the treat stepper's
 * [treatQuantity] and each pantry good's [pantryQuantities] (missing: 1).
 */
fun GameState.coopSheet(
    player: Player,
    tab: CoopTab,
    quantity: Long?,
    treatQuantity: Long? = null,
    pantryQuantities: Map<String, Long> = emptyMap(),
): CoopSheet {
    val open = isOpen(Counter.COOP_ANIMALS, player.clock)
    val amount = (quantity ?: 1).coerceAtLeast(1)
    val hours = if (open) {
        "Open ${hours(Counter.COOP_ANIMALS)}."
    } else {
        "${shopkeeper(Counter.COOP_ANIMALS).closedLine} Open ${hours(Counter.COOP_ANIMALS)}."
    }
    val cost = "${costLabel(tunables.errandCost)} · cash ${pesos(player.cash)}"
    return CoopSheet(
        hours = hours,
        tone = if (open) Tone.Info else Tone.Danger,
        tab = tab,
        canBuy = open,
        animals = coopAnimals(player),
        feed = coopFeed(player, amount, cost),
        bait = coopBait(player, amount, cost),
        treats = coopTreats(player, (treatQuantity ?: 1).coerceAtLeast(1)),
        pantry = pantryRows(player, pantryQuantities),
    )
}

private fun GameState.coopAnimals(player: Player): CoopAnimals {
    if (player.role != Role.BUTCHER) return CoopAnimals(false, "Butchers keep animals", null, emptyList())
    val l = tunables.livestock
    val permit = if (player.livestockPermit) {
        PermitRow(
            "Livestock permit · held",
            "",
            held = true,
            note = "Renews for ${pesos(livestockPermitRenewal())} each season",
        )
    } else {
        PermitRow("Livestock permit", pesos(livestockPermitPrice(player)), held = false, note = null)
    }
    fun kept(kind: AnimalKind) = player.animals.count { it.kind == kind }
    // The engine charges chicks and piglets as listed, without inflation; only the permit is inflated.
    val rows = listOf(
        AnimalBuyRow(
            AnimalKind.CHICKEN,
            "Chick",
            pesos(l.chickPrice),
            "Coop ${kept(AnimalKind.CHICKEN)} of ${player.coopCapacity}",
            needs = null,
        ),
        AnimalBuyRow(
            AnimalKind.PIG,
            "Piglet",
            pesos(l.pigletPrice),
            "Pen ${kept(AnimalKind.PIG)} of ${player.penCapacity}",
            needs = "Needs ${Skill.LIVESTOCK.label()} ${l.pigletLivestockLevel}"
                .takeIf { player.level(Skill.LIVESTOCK) < l.pigletLivestockLevel },
        ),
    )
    return CoopAnimals(true, null, permit, rows)
}

private fun GameState.coopFeed(player: Player, amount: Long, cost: String): CoopFeed {
    val t = tunables
    val butcher = player.role == Role.BUTCHER
    // The most kilos the cash covers at the engine's price (rounded half up once), at least 1.
    val percent = if (butcher) 100 - t.livestock.butcherFeedDiscountPercent else 100
    var most = (player.cash * 100 / (t.livestock.feedPricePerKg.toLong() * percent).coerceAtLeast(1))
        .coerceAtLeast(0) + 1
    while (most > 1 && t.feedPrice(player, most) > player.cash) most--
    return CoopFeed(
        price = "Feed ${pesos(t.livestock.feedPricePerKg.toLong())} a kg",
        discount = "Butcher's price: ${t.livestock.butcherFeedDiscountPercent}% off".takeIf { butcher },
        has = "Have ${kgOf(player.feedGrams)} kg of feed",
        corn = "1 kg of corn feeds like ${kgOf(t.livestock.cornFeedPermille)} kg of feed",
        quantity = amount,
        maxQuantity = most,
        total = pesos(t.feedPrice(player, amount)),
        cost = cost,
    )
}

private fun GameState.coopBait(player: Player, amount: Long, cost: String): CoopBait {
    val price = inflated(tunables.fishing.baitPrice)
    return CoopBait(
        name = itemName(ItemIds.BAIT),
        icon = BAIT_ICON,
        price = "${pesos(price)} each",
        has = "Have ${player.inventory.count(ItemIds.BAIT)}",
        quantity = amount,
        maxQuantity = (if (price > 0) player.cash / price else 0).coerceAtLeast(1),
        total = pesos(price * amount),
        cost = cost,
    )
}

/** D-1101's bait tin in the atlas (our-art v8 on). */
internal const val BAIT_ICON = "Icon/Bait"
