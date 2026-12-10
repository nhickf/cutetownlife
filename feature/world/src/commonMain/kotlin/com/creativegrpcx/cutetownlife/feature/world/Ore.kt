package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.CRAFTED_JEWELRY
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.bandsMakePrice
import com.creativegrpcx.cutetownlife.core.sim.bandsOrderPrice
import com.creativegrpcx.cutetownlife.core.sim.blacksmithOpen
import com.creativegrpcx.cutetownlife.core.sim.braceletPrice
import com.creativegrpcx.cutetownlife.core.sim.braceletThreadPrice
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.craftPrice
import com.creativegrpcx.cutetownlife.core.sim.craftRefusal
import com.creativegrpcx.cutetownlife.core.sim.hardwareStoreOpen
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.junkshopOpen
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.ringMakePrice
import com.creativegrpcx.cutetownlife.core.sim.ringPrice
import com.creativegrpcx.cutetownlife.core.sim.shopPrice
import com.creativegrpcx.cutetownlife.core.ui.craftedLine
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.math.floor

/** An interactable's `use` for Ramon's forge (D-1104): smelting overnight. */
internal const val BLACKSMITH = "blacksmith"

/** An interactable's `use` for Joel's junkshop by the tricycle line (D-1104). */
internal const val JUNKSHOP = "junkshop"

/** An interactable's `use` for the Village Fund in the Village Hall (D-1104: Sell and Donate). */
internal const val FUND = "fund"

/** Which of the places that take mined goods has its sheet open (CTL-806). */
enum class OrePlace { Blacksmith, Junkshop, Fund }

/** Who a mined good is sold to: the Hardware Store's Sell tab, the junkshop, or the Village Fund. */
enum class OreBuyer { Hardware, Junkshop, Fund }

/** Ramon's forge tabs (CTL-900, D-1302): Smelt, then the friendship bracelet's Jewelry. */
enum class ForgeTab(val label: String) {
    Smelt("Smelt"),
    Jewelry("Jewelry"),
}

/** The Village Fund's tabs (D-1104). */
enum class FundTab(val label: String) {
    Sell("Sell"),
    Donate("Donate"),
}

/**
 * One good a buyer takes (D-1104): its [name], what you [have], today's [price] a unit, and the button ([button]:
 * "Sell all · ₱N", the engine's total) while [enabled]; [why] says what stops it (the fund can't pay).
 */
data class SellRow(
    val itemId: String,
    val name: String,
    val have: String,
    val price: String,
    val button: String,
    val enabled: Boolean,
    val why: String? = null,
)

/** The goods [buyer] takes, in the order its tunables list them. */
private fun GameState.goodsFor(buyer: OreBuyer): List<String> {
    val m = tunables.mining
    return when (buyer) {
        OreBuyer.Hardware -> m.hardwareBuys
        OreBuyer.Junkshop -> m.junkshopBuys
        OreBuyer.Fund -> m.fundPricePerKg.keys.toList()
    }
}

/** True while [buyer] takes a sale from [player] now (the fund keeps no hours). */
private fun GameState.buyerOpen(buyer: OreBuyer, player: Player): Boolean = when (buyer) {
    OreBuyer.Hardware -> tunables.hardwareStoreOpen(player.clock)
    OreBuyer.Junkshop -> tunables.junkshopOpen(player.clock)
    OreBuyer.Fund -> true
}

/** What [buyer] pays for [quantity] of [itemId], as the engine pays it (the wholesale formula, or the fund's rate). */
internal fun GameState.salePrice(buyer: OreBuyer, itemId: String, quantity: Long): Long = when (buyer) {
    OreBuyer.Fund -> (tunables.mining.fundPricePerKg[itemId] ?: 0) * quantity
    else -> floor(tunables.shopPrice(itemId) * quantity + 0.5).toLong()
}

/** "kg" or "pc". */
private fun unitOf(itemId: String): String = if (Catalog.item(itemId).unit == ItemUnit.KG) "kg" else "pc"

/** [count] of [itemId] as a line reads it: "12 kg stone", "3 copper ore". */
internal fun amountOf(itemId: String, count: Long): String {
    val unit = if (Catalog.item(itemId).unit == ItemUnit.KG) " kg" else ""
    return "$count$unit ${itemName(itemId).lowercase()}"
}

/**
 * The rows of what [player] holds that [buyer] takes, each sold whole ("Sell all"); prices are the engine's quote at
 * the moment the sheet opens (D-1104). A fund that can't pay the whole lot says so and its row is off (CTL-703).
 */
fun GameState.sellRows(player: Player, buyer: OreBuyer): List<SellRow> {
    val open = buyerOpen(buyer, player)
    return goodsFor(buyer).mapNotNull { itemId ->
        val held = player.inventory.count(itemId)
        if (held <= 0) return@mapNotNull null
        val total = salePrice(buyer, itemId, held)
        val unitPrice = salePrice(buyer, itemId, 1)
        val short = buyer == OreBuyer.Fund && villageFund < total
        SellRow(
            itemId = itemId,
            name = itemName(itemId),
            have = if (unitOf(itemId) == "kg") "Have $held kg" else "Have $held",
            price = "${pesos(unitPrice)}/${unitOf(itemId)}",
            button = "Sell all · ${pesos(total)}",
            enabled = open && !short,
            why = if (short) "The fund has ${pesos(villageFund)}: it can't pay ${pesos(total)} for it." else null,
        )
    }
}

/** The Hardware Store's Sell tab when the bag holds nothing Teddy buys. */
internal fun GameState.hardwareSellEmpty(): String =
    "Teddy buys ${tunables.mining.hardwareBuys.joinToString(", ") { itemName(it).lowercase() }}. You have none."

/**
 * Joel's junkshop (D-1104): the [hours] line in its [tone], the [rows] (or [empty]), and the [note] pointing the
 * dearer goods elsewhere.
 */
data class JunkshopSheet(
    val hours: String,
    val tone: Tone,
    val rows: List<SellRow>,
    val empty: String,
    val note: String,
)

/** The junkshop's sheet for [player]. */
fun GameState.junkshopSheet(player: Player): JunkshopSheet {
    val m = tunables.mining
    val open = tunables.junkshopOpen(player.clock)
    val reduced = m.junkshopReducedGoods.joinToString(", ") { itemName(it).lowercase() }
    return JunkshopSheet(
        hours = if (open) {
            "Open ${m.junkshopOpens}–${m.junkshopCloses}. Selling takes ${tunables.errandCost.minutes} min."
        } else {
            "Joel: Closed. Come back at ${m.junkshopOpens}. Open ${m.junkshopOpens}–${m.junkshopCloses}."
        },
        tone = if (open) Tone.Info else Tone.Danger,
        rows = sellRows(player, OreBuyer.Junkshop),
        empty = "Joel buys ${m.junkshopBuys.joinToString(", ") { itemName(it).lowercase() }}. You have none.",
        note = "Joel pays ${m.junkshopPricePercent}% for $reduced until the jeweler comes. " +
            "Bars, stone and gravel sell at the Hardware Store.",
    )
}

/**
 * The Village Fund (D-1104) on [tab]: [inFund] (what it holds now), the stone and gravel it buys ([rows], or
 * [empty]) at fixed rates ([rates]), paid out of the fund; the Donate tab's [donate] (CTL-933: the running town
 * project, the amount, stone and gravel).
 */
data class FundSheet(
    val tab: FundTab,
    val inFund: String,
    val rates: String,
    val rows: List<SellRow>,
    val empty: String,
    val donate: DonateUi,
)

/** The Village Fund's sheet for [player]; [donateAmount] is the Donate tab's chosen amount (null: the default). */
fun GameState.fundSheet(player: Player, tab: FundTab, donateAmount: Long? = null): FundSheet {
    val rates = tunables.mining.fundPricePerKg.entries.joinToString(", ") { (id, perKg) ->
        "${itemName(id).lowercase()} ${pesos(perKg)}/kg"
    }
    return FundSheet(
        tab = tab,
        inFund = "In the fund now ${pesos(villageFund)}",
        rates = "The fund buys $rates for the village's projects, paid out of the fund.",
        rows = sellRows(player, OreBuyer.Fund),
        empty = "Bring stone or gravel from the quarry.",
        donate = donateUi(player, donateAmount),
    )
}

/**
 * One ore at Ramon's (D-1104): the [line] ("Copper ore 9 → 2 bars", "Silver ore 2 (need 4)"), the [bars] the button
 * smelts ([button]: "Smelt 2 · ₱60") while [enabled], else [why] (no coal, the money, closed).
 */
data class SmeltRow(
    val oreId: String,
    val line: String,
    val bars: Long,
    val button: String,
    val enabled: Boolean,
    val why: String? = null,
)

/**
 * Ramon's Smelt tab (D-1104): the [hours] line in its [tone], the [intro], the [coal] held against a bar's need, a row
 * per smeltable ore held ([rows], or [empty]), and what is in the [furnace] tonight (ready the next morning, in the
 * bag).
 */
data class SmeltSheet(
    val hours: String,
    val tone: Tone,
    val intro: String,
    val coal: String,
    val rows: List<SmeltRow>,
    val empty: String,
    val furnace: String?,
    /** CTL-900: the open tab; [jewelry] is the Jewelry tab's content (always built, shown on that tab). */
    val tab: ForgeTab = ForgeTab.Smelt,
    val jewelry: JewelrySheet? = null,
)

/** A button on the Jewelry tab: its [label], [enabled], and [why] it isn't ("Mining 2", "No quartz", "Need ₱250"). */
data class JewelryButton(val label: String, val enabled: Boolean, val why: String? = null)

/**
 * The Jewelry tab (CTL-900, D-1302): the friendship bracelet ([sprite], [name], [inBag] "In bag 2"), the [intro], and
 * its two ways in: [buy] (Ramon's ready-made one, "Buy · ₱250") and [make] ("Make · 1 quartz + ₱60", Mining 2).
 */
data class JewelrySheet(
    val sprite: String,
    val name: String,
    val inBag: String,
    val intro: String,
    val buy: JewelryButton,
    val make: JewelryButton,
    /** CTL-904: the rings and the wedding bands after the bracelet, one row each. */
    val rows: List<JewelryRow> = emptyList(),
    /** CTL-970: the crafted pieces under Ramon's rings (the Craft section), in menu order. */
    val craft: List<CraftRow> = emptyList(),
)

/**
 * One crafted piece of the forge's Craft section (CTL-970): [itemId], [sprite], [name], its one [line], the [recipe]
 * ("1 jade + 1 silver bar + ₱150"), the [detail] ("Mining 6 · 30 min"), the [have] lines ("Jade 1 / 1") and [button]
 * ("Craft · ₱150", Disabled with the engine's reason).
 */
data class CraftRow(
    val itemId: String,
    val sprite: String,
    val name: String,
    val line: String,
    val recipe: String,
    val detail: String,
    val have: List<String>,
    val button: JewelryButton,
)

/** What a row of the Jewelry tab does (CTL-904): a ready-made ring, a made one, the bands made or ordered. */
enum class JewelryItem { SimpleRing, FineRing, MakeRing, MakeBands, OrderBands }

/**
 * A ring or bands row on the Jewelry tab (CTL-904, D-1303): the [item], its [sprite], [title] ("Simple ring · ₱3,000"),
 * the [detail] under it ("Mining 5 · 1 silver bar + 1 amethyst + ₱300") and its [button] (Buy, Make or Order; Disabled
 * with the engine's reason in [JewelryButton.why]).
 */
data class JewelryRow(
    val item: JewelryItem,
    val sprite: String,
    val title: String,
    val detail: String?,
    val button: JewelryButton,
)

/** The Jewelry tab for [player]: prices after inflation, the reasons in the engine's order (hours, level, quartz, cash). */
fun GameState.jewelrySheet(player: Player): JewelrySheet {
    val t = tunables.relationships
    val m = tunables.mining
    val price = braceletPrice()
    val thread = braceletThreadPrice()
    val held = player.inventory.count(ItemIds.FRIENDSHIP_BRACELET)
    val open = tunables.blacksmithOpen(player.clock)
    val makeOpen =
        player.clock >= m.blacksmithOpens && player.clock.minutes + t.braceletMinutes <= m.blacksmithCloses.minutes
    val buyWhy = when {
        !open -> "Closed"
        player.cash < price -> "Need ${pesos(price)}"
        else -> null
    }
    val makeWhy = when {
        !makeOpen -> "Closed"
        player.level(Skill.MINING) < t.braceletMiningLevel -> "Mining ${t.braceletMiningLevel}"
        player.inventory.count(ItemIds.QUARTZ) < 1 -> "No quartz"
        player.cash < thread -> "Need ${pesos(thread)}"
        else -> null
    }
    return JewelrySheet(
        sprite = BRACELET_SPRITE,
        name = itemName(ItemIds.FRIENDSHIP_BRACELET),
        inBag = "In bag $held",
        intro = "Jewelry given at ${tunables.relationships.askOutHearts} hearts asks a villager to date you.",
        buy = JewelryButton("Buy · ${pesos(price)}", buyWhy == null, buyWhy),
        make = JewelryButton("Make · 1 quartz + ${pesos(thread)}", makeWhy == null, makeWhy),
        rows = ringRows(player),
        craft = craftRows(player),
    )
}

/** The crafted pieces' pictures (our art; the necklace, charm and ruby ring arrive in v35). */
internal const val COPPER_RING_SPRITE = "Item/Copper ring"
internal const val SILVER_NECKLACE_SPRITE = "Item/Silver necklace"
internal const val JADE_CHARM_SPRITE = "Item/Jade charm"
internal const val RUBY_RING_SPRITE = "Item/Ruby ring"

private fun craftSprite(itemId: String): String = when (itemId) {
    ItemIds.COPPER_RING -> COPPER_RING_SPRITE
    ItemIds.SILVER_NECKLACE -> SILVER_NECKLACE_SPRITE
    ItemIds.JADE_CHARM -> JADE_CHARM_SPRITE
    else -> RUBY_RING_SPRITE
}

/** "1 jade", "2 silver bars". */
private fun unitsOf(itemId: String, units: Long): String {
    val name = itemName(itemId).lowercase()
    return if (units == 1L) "1 $name" else "$units ${name}s"
}

/** The Craft section's rows (CTL-970): the engine's [craftRefusal] in its words, in [CRAFTED_JEWELRY] order. */
private fun GameState.craftRows(player: Player): List<CraftRow> = CRAFTED_JEWELRY.mapNotNull { itemId ->
    val spec = tunables.relationships.crafted[itemId] ?: return@mapNotNull null
    val price = craftPrice(itemId)
    val why = when (val refusal = craftRefusal(player, itemId)) {
        null, is Rejection.NotOnMenu -> null

        Rejection.BlacksmithClosed -> "Forge closed"

        is Rejection.SkillTooLow -> "Mining ${refusal.needed}"

        is Rejection.NotEnoughGoods -> {
            val units = spec.ingredients.firstOrNull { refusal.itemId in it.anyOf }?.units ?: 1L
            if (refusal.available ==
                0L
            ) {
                "No ${itemName(refusal.itemId).lowercase()}"
            } else {
                "Need ${unitsOf(refusal.itemId, units)}"
            }
        }

        is Rejection.NotEnoughCash -> "Not enough cash"

        is Rejection.TooLate -> "Too late"

        else -> refusal.message()
    }
    CraftRow(
        itemId = itemId,
        sprite = craftSprite(itemId),
        name = itemName(itemId),
        line = craftedLine(itemId),
        recipe = (spec.ingredients.map { unitsOf(it.anyOf.first(), it.units) } + pesos(price)).joinToString(" + "),
        detail = "Mining ${spec.miningLevel} · ${spec.minutes} min",
        have = spec.ingredients.map {
            "${itemName(it.anyOf.first())} ${minOf(it.held(player.inventory), it.units)} / ${it.units}"
        },
        button = JewelryButton("Craft · ${pesos(price)}", why == null, why),
    )
}

private const val SILVER_BAR_NAME = "silver bar"

/**
 * The rings and bands rows (CTL-904): prices after inflation, each Disabled with the engine's reason in its order
 * (Rings.kt: hours, Mining level, goods, cash; an order: hours, already ordered, cash).
 */
private fun GameState.ringRows(player: Player): List<JewelryRow> {
    val t = tunables.relationships
    val m = tunables.mining
    val open = tunables.blacksmithOpen(player.clock)
    val makeOpen =
        player.clock >= m.blacksmithOpens && player.clock.minutes + t.ringMakeMinutes <= m.blacksmithCloses.minutes
    val level = player.level(Skill.MINING) >= t.ringMiningLevel
    val bars = player.inventory.count(ItemIds.SILVER_BAR)
    fun buy(item: JewelryItem, tier: RingTier, sprite: String, name: String): JewelryRow {
        val price = ringPrice(tier)
        val why = when {
            !open -> "Closed"
            player.cash < price -> "Need ${pesos(price)}"
            else -> null
        }
        return JewelryRow(item, sprite, "$name · ${pesos(price)}", null, JewelryButton("Buy", why == null, why))
    }
    val ringMake = ringMakePrice()
    val makeRingWhy = when {
        !makeOpen -> "Closed"
        !level -> "Mining ${t.ringMiningLevel}"
        bars < 1 -> "No $SILVER_BAR_NAME"
        player.inventory.count(ItemIds.AMETHYST) < 1 -> "No amethyst"
        player.cash < ringMake -> "Need ${pesos(ringMake)}"
        else -> null
    }
    val bandsMake = bandsMakePrice()
    val makeBandsWhy = when {
        !makeOpen -> "Closed"
        !level -> "Mining ${t.ringMiningLevel}"
        bars < 1 -> "No $SILVER_BAR_NAME"
        bars < 2 -> "Need 2 silver bars"
        player.cash < bandsMake -> "Need ${pesos(bandsMake)}"
        else -> null
    }
    val order = bandsOrderPrice()
    val orderWhy = when {
        !open -> "Closed"
        player.bandsOrder != null -> BANDS_ORDERED
        player.cash < order -> "Need ${pesos(order)}"
        else -> null
    }
    return listOf(
        buy(JewelryItem.SimpleRing, RingTier.SIMPLE, SIMPLE_RING_SPRITE, "Simple ring"),
        buy(JewelryItem.FineRing, RingTier.FINE, FINE_RING_SPRITE, "Fine ring"),
        JewelryRow(
            JewelryItem.MakeRing,
            SIMPLE_RING_SPRITE,
            "Make a simple ring",
            "Mining ${t.ringMiningLevel} · 1 silver bar + 1 amethyst + ${pesos(ringMake)}",
            JewelryButton("Make", makeRingWhy == null, makeRingWhy),
        ),
        JewelryRow(
            JewelryItem.MakeBands,
            BANDS_SPRITE,
            "Make the bands",
            "Mining ${t.ringMiningLevel} · 2 silver bars + ${pesos(bandsMake)}",
            JewelryButton("Make", makeBandsWhy == null, makeBandsWhy),
        ),
        JewelryRow(
            JewelryItem.OrderBands,
            BANDS_SPRITE,
            "Order the bands · ${pesos(order)}",
            "Ready tomorrow morning",
            JewelryButton(if (player.bandsOrder != null) BANDS_ORDERED else "Order", orderWhy == null, orderWhy),
        ),
    )
}

/** The bands row's label and reason while an order waits (CTL-904). */
internal const val BANDS_ORDERED = "Ordered"

/** The rings' and the bands' pictures (our art; the fine ring arrives in v27). */
internal const val SIMPLE_RING_SPRITE = "Item/Engagement ring"
internal const val FINE_RING_SPRITE = "Item/Fine ring"
internal const val BANDS_SPRITE = "Item/Wedding bands"

/** The friendship bracelet's picture (our art v15). */
internal const val BRACELET_SPRITE = "Item/Friendship bracelet"

/** Ramon's sheet for [player]; the price is the engine's (after inflation), the bars are as many as all three allow. */
fun GameState.smeltSheet(player: Player, tab: ForgeTab = ForgeTab.Smelt): SmeltSheet {
    val m = tunables.mining
    val open = tunables.blacksmithOpen(player.clock)
    val price = inflated(m.smeltPrice)
    val coal = player.inventory.count(ItemIds.COAL)
    val rows = m.bars.keys.mapNotNull { oreId ->
        val held = player.inventory.count(oreId)
        if (held <= 0) return@mapNotNull null
        val byOre = held / m.smeltOre
        val byCoal = coal / m.smeltCoalKg
        val byCash = if (price > 0) player.cash / price else byOre
        val bars = minOf(byOre, byCoal, byCash)
        val why = when {
            byOre == 0L -> "Need ${m.smeltOre} ${itemName(oreId).lowercase()} for a bar."
            byCoal == 0L -> "No coal: a bar takes ${m.smeltCoalKg} kg."
            byCash == 0L -> "A bar costs ${pesos(price)}; you have ${pesos(player.cash)}."
            !open -> "Ramon's forge is closed."
            else -> null
        }
        val line = if (byOre == 0L) {
            "${itemName(oreId)} $held (need ${m.smeltOre})"
        } else {
            "${itemName(oreId)} $held → ${barsOf(byOre)}"
        }
        SmeltRow(
            oreId = oreId,
            line = line,
            bars = bars,
            button = if (bars > 0) "Smelt $bars · ${pesos(price * bars)}" else "Smelt",
            enabled = why == null && bars > 0,
            why = why,
        )
    }
    val furnace = player.mining.smelting.takeIf { it.isNotEmpty() }?.let { smelting ->
        "In the furnace: ${barList(smelting)}. Ready tomorrow from ${Clock.DAY_START}, in your bag."
    }
    return SmeltSheet(
        hours = if (open) {
            "Open ${m.blacksmithOpens}–${m.blacksmithCloses}. Leaving ore takes ${tunables.errandCost.minutes} min."
        } else {
            "Ramon: The forge is cold. Open ${m.blacksmithOpens}–${m.blacksmithCloses}."
        },
        tone = if (open) Tone.Info else Tone.Danger,
        intro = "Ramon smelts overnight: ${m.smeltOre} ore and ${m.smeltCoalKg} coal make a bar. ${pesos(
            price,
        )} a bar.",
        coal = "Coal: $coal kg held · ${m.smeltCoalKg} kg a bar",
        rows = rows,
        empty = "Bring ${oreList(m.bars.keys.toList())} from the cave. Leftover ore stays in your bag.",
        furnace = furnace,
        tab = tab,
        jewelry = jewelrySheet(player),
    )
}

/** The ores Ramon smelts as a line reads them (CTL-964: gold too): "copper, iron, silver or gold ore". */
private fun oreList(ores: List<String>): String {
    val names = ores.map { itemName(it).lowercase().removeSuffix(" ore") }
    val list = if (names.size <
        2
    ) {
        names.joinToString()
    } else {
        names.dropLast(1).joinToString(", ") + " or " + names.last()
    }
    return "$list ore"
}

/** "1 bar", "2 bars". */
private fun barsOf(n: Long): String = if (n == 1L) "1 bar" else "$n bars"

/** The bars as a line reads them: "2 copper bars and 1 iron bar". */
internal fun barList(bars: Map<String, Long>): String = bars.entries.joinToString(" and ") { (bar, n) ->
    val name = itemName(bar).lowercase()
    if (n == 1L) "1 $name" else "$n ${name}s"
}

/** The morning after a smelt (D-1104's Ready state): the first line of the card says the bars are in the bag. */
internal fun MorningCard.withBars(bars: Map<String, Long>): MorningCard {
    if (bars.isEmpty()) return this
    val ready = "Ramon's bars are ready: ${barList(bars)}, in your bag"
    return copy(today = (listOf(ready) + today).take(MORNING_LINES))
}

/** Ramon's forge's context button: **Smelt**, or Closed with his line and the hours. */
fun GameState.forgeVerb(player: Player): InReach {
    val m = tunables.mining
    val closed = Blocked(
        "Closed",
        "Ramon: The forge is cold. Open ${m.blacksmithOpens}–${m.blacksmithCloses}.",
    ).takeIf { !tunables.blacksmithOpen(player.clock) }
    return InReach(Verb.Smelt, blocked = closed)
}

/** The junkshop's context button: **Sell**, or Closed with the hours. */
fun GameState.junkshopVerb(player: Player): InReach {
    val m = tunables.mining
    val closed = Blocked(
        "Closed",
        "Joel: Closed. Come back at ${m.junkshopOpens}. Open ${m.junkshopOpens}–${m.junkshopCloses}.",
    ).takeIf { !tunables.junkshopOpen(player.clock) }
    return InReach(Verb.Sell, blocked = closed)
}
