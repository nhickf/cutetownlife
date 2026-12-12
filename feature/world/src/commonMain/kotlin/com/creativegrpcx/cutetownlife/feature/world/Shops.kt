package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.render.CharacterFacing
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.EconomyEvent
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HeldTool
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.buyVehicleRefusal
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.cooperativeOpen
import com.creativegrpcx.cutetownlife.core.sim.eateryOpen
import com.creativegrpcx.cutetownlife.core.sim.eventsToday
import com.creativegrpcx.cutetownlife.core.sim.fuelPrice
import com.creativegrpcx.cutetownlife.core.sim.hardwareStoreOpen
import com.creativegrpcx.cutetownlife.core.sim.holdsRod
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.kitchenRepairPrice
import com.creativegrpcx.cutetownlife.core.sim.landTax
import com.creativegrpcx.cutetownlife.core.sim.leasePrice
import com.creativegrpcx.cutetownlife.core.sim.leaseRefusal
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm
import com.creativegrpcx.cutetownlife.core.sim.materialPrice
import com.creativegrpcx.cutetownlife.core.sim.materialRefusal
import com.creativegrpcx.cutetownlife.core.sim.owns
import com.creativegrpcx.cutetownlife.core.sim.raisesFuel
import com.creativegrpcx.cutetownlife.core.sim.repairPrice
import com.creativegrpcx.cutetownlife.core.sim.repairVehicleRefusal
import com.creativegrpcx.cutetownlife.core.sim.salesBlocked
import com.creativegrpcx.cutetownlife.core.sim.tool
import com.creativegrpcx.cutetownlife.core.sim.tricyclesOwned
import com.creativegrpcx.cutetownlife.core.sim.upgradePrice
import com.creativegrpcx.cutetownlife.core.sim.vehiclePrice
import com.creativegrpcx.cutetownlife.core.sim.vehicleRepairPrice
import com.creativegrpcx.cutetownlife.core.sim.vehicleSpec
import com.creativegrpcx.cutetownlife.core.sim.vehicleWorn
import com.creativegrpcx.cutetownlife.core.sim.wholesaleBuyFactor
import com.creativegrpcx.cutetownlife.core.sim.wholesaleBuyTotal
import com.creativegrpcx.cutetownlife.core.sim.wholesaleSellFactor
import com.creativegrpcx.cutetownlife.core.sim.worn
import com.creativegrpcx.cutetownlife.core.ui.BROKEN_DOWN
import com.creativegrpcx.cutetownlife.core.ui.END_LEASE
import com.creativegrpcx.cutetownlife.core.ui.END_LEASE_TITLE
import com.creativegrpcx.cutetownlife.core.ui.FROM_THE_CITY
import com.creativegrpcx.cutetownlife.core.ui.FUEL_INDEX_LINE
import com.creativegrpcx.cutetownlife.core.ui.KEEP_LEASE
import com.creativegrpcx.cutetownlife.core.ui.LICENSE_NEEDED
import com.creativegrpcx.cutetownlife.core.ui.MATERIALS_HEADING
import com.creativegrpcx.cutetownlife.core.ui.ORDERED
import com.creativegrpcx.cutetownlife.core.ui.PRO_LICENSE_NEEDED
import com.creativegrpcx.cutetownlife.core.ui.RAIN_SLOWER
import com.creativegrpcx.cutetownlife.core.ui.TOWN_ONLY
import com.creativegrpcx.cutetownlife.core.ui.TOWN_ONLY_NOTE
import com.creativegrpcx.cutetownlife.core.ui.buyAnotherButton
import com.creativegrpcx.cutetownlife.core.ui.buyMaterialButton
import com.creativegrpcx.cutetownlife.core.ui.endLeaseMessage
import com.creativegrpcx.cutetownlife.core.ui.endPlayerLeaseMessage
import com.creativegrpcx.cutetownlife.core.ui.fleetLine
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.leaseButton
import com.creativegrpcx.cutetownlife.core.ui.leaseOfferLine
import com.creativegrpcx.cutetownlife.core.ui.leasingFromLine
import com.creativegrpcx.cutetownlife.core.ui.leasingLine
import com.creativegrpcx.cutetownlife.core.ui.materialPriceLine
import com.creativegrpcx.cutetownlife.core.ui.materialUseLine
import com.creativegrpcx.cutetownlife.core.ui.noun
import com.creativegrpcx.cutetownlife.core.ui.orderVehicleButton
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.repairKitchenButton
import com.creativegrpcx.cutetownlife.core.ui.vehicleShopLine

/** An interactable's `use` for a shop counter; its `shop` property names the [Counter]. */
internal const val SHOP = "shop"

/**
 * The counters the player can shop at (the maps' `shop` property). [COOP_ANIMALS] is the cooperative's animals and
 * feed counter (CTL-707: bait only until sprint 8's animal screens); [COOP_BANK] is its bank window (CTL-812, D-205).
 */
enum class Counter { WHOLESALE_MARKET, HARDWARE_STORE, EATERY, COOP_ANIMALS, COOP_BANK }

/**
 * The map spawn [this] counter's shopkeeper stands on: the cooperative's `clerk-animals` (D-503) or `clerk-bank`,
 * else `clerk`.
 */
internal val Counter.clerkSpawn: String
    get() = when (this) {
        Counter.COOP_ANIMALS -> COOP_CLERK_SPAWN
        Counter.COOP_BANK -> BANK_CLERK_SPAWN
        else -> CLERK_SPAWN
    }

/** The counter this map object is, or null when it isn't one the game knows. */
val Interactable.counter: Counter?
    get() = if (kind == SHOP) Counter.entries.firstOrNull { it.name == properties["shop"] } else null

/**
 * The person behind a counter (D-702): their [villagerId] (core:model's roster, the key of their look and lines),
 * [name] and [role], their [look] (a named look in the atlas, CTL-601) drawn at the map's `clerk` spawn while the
 * counter is open, and the [closedLine] when it's shut. What they say when you talk is core:ui's `villagerLines`.
 */
data class Shopkeeper(
    val villagerId: String,
    val name: String,
    val role: String,
    val look: String,
    val closedLine: String,
)

/** Who runs [counter] (D-702's cast). */
fun shopkeeper(counter: Counter): Shopkeeper = when (counter) {
    Counter.WHOLESALE_MARKET -> Shopkeeper(
        villagerId = "rudy",
        name = "Rudy",
        role = "Wholesale market manager",
        look = "rudy",
        closedLine = "Market's done for today. Come early!",
    )

    Counter.HARDWARE_STORE -> Shopkeeper(
        villagerId = "teddy",
        name = "Teddy",
        role = "Hardware Store owner",
        look = "teddy",
        closedLine = "Closed for today. Back at eight!",
    )

    Counter.EATERY -> Shopkeeper(
        villagerId = "mel",
        name = "Mel",
        role = "Eatery owner",
        look = "mel",
        closedLine = "Kitchen's closed, sorry!",
    )

    // D-702 names no clerk for animals and feed: Carmen, the cooperative's manager, minds it for now.
    Counter.COOP_ANIMALS -> Shopkeeper(
        villagerId = "carmen",
        name = "Carmen",
        role = "Cooperative manager",
        look = "carmen",
        closedLine = "The cooperative opens at eight.",
    )

    // D-702 puts Carmen at the Bank window.
    Counter.COOP_BANK -> Shopkeeper(
        villagerId = "carmen",
        name = "Carmen",
        role = "Cooperative manager",
        look = "carmen",
        closedLine = "The cooperative opens at eight.",
    )
}

/** [counter]'s opening hours from the engine's numbers: "05:00–10:00". */
fun GameState.hours(counter: Counter): String = when (counter) {
    Counter.WHOLESALE_MARKET -> "${Clock.DAY_START}–${tunables.wholesaleCloses}"
    Counter.HARDWARE_STORE -> "${tunables.hardwareOpens}–${tunables.hardwareCloses}"
    Counter.EATERY -> "${tunables.eating.eateryOpens}–${tunables.eating.eateryCloses}"
    Counter.COOP_ANIMALS, Counter.COOP_BANK -> "${tunables.cooperativeOpens}–${tunables.cooperativeCloses}"
}

/**
 * Whether [counter] takes a trade at [clock], as the engine decides it: the market until it closes (and not on a
 * super typhoon's day), the Hardware Store while a whole errand fits its hours.
 */
fun GameState.isOpen(counter: Counter, clock: Clock): Boolean = when (counter) {
    Counter.WHOLESALE_MARKET -> !marketClosedByStorm && Wholesale.isOpen(tunables, clock)
    Counter.HARDWARE_STORE -> tunables.hardwareStoreOpen(clock)
    Counter.EATERY -> tunables.eateryOpen(clock)
    Counter.COOP_ANIMALS, Counter.COOP_BANK -> tunables.cooperativeOpen(clock)
}

/**
 * When the counter closes: the market's closing time, the store's, the eatery's and the cooperative's (a visit ends
 * by then).
 */
internal fun GameState.lastCall(counter: Counter): Clock = when (counter) {
    Counter.WHOLESALE_MARKET -> tunables.wholesaleCloses
    Counter.HARDWARE_STORE -> tunables.hardwareCloses
    Counter.EATERY -> tunables.eating.eateryCloses
    Counter.COOP_ANIMALS, Counter.COOP_BANK -> tunables.cooperativeCloses
}

/** Why the counter can't be used at [clock] (D-702): Closed, and the owner's closed line with the hours. */
fun GameState.closed(counter: Counter, clock: Clock): Blocked? {
    if (isOpen(counter, clock)) return null
    val keeper = shopkeeper(counter)
    val why = if (counter == Counter.WHOLESALE_MARKET && marketClosedByStorm) {
        "${keeper.name}: The market stays shut through the super typhoon."
    } else {
        "${keeper.name}: ${keeper.closedLine} Open ${hours(counter)}."
    }
    return Blocked("Closed", why)
}

/**
 * A person standing on the map (CTL-863): their [villagerId], [name] and named [look] at [at], a shopkeeper behind
 * an open counter (D-702) or a [standing] villager anywhere else (CTL-878: at their post, on the plaza, at lunch, or
 * [walking] their day, looking the way of [facing]).
 */
data class ClerkUi(
    val name: String,
    val look: String,
    val at: PixelPoint,
    val villagerId: String = "",
    val standing: Boolean = false,
    val facing: CharacterFacing = CharacterFacing.Down,
    val walking: Boolean = false,
)

/**
 * [map]'s people at [clock]: a shopkeeper at each open counter's spawn while they are behind it (D-702: a closed
 * counter stands empty; CTL-878: so does one whose keeper is out, at lunch or on the way), then the other villagers
 * drawn on this map ([standingOn]). A shopkeeper stands once, though two counters are hers (Carmen: the bank window
 * wins over the animals counter). A keeper without a schedule in [villagers] stands whenever the counter is open.
 */
fun GameState.clerksOn(map: TiledMap, clock: Clock, villagers: List<VillagerUi>): List<ClerkUi> =
    map.interactables.mapNotNull { it.counter }
        .distinct()
        .sortedBy { it != Counter.COOP_BANK }
        .filter { isOpen(it, clock) && villagers.keeperOf(it)?.atCounter != false }
        .mapNotNull { counter ->
            val keeper = shopkeeper(counter)
            map.spawns[counter.clerkSpawn]?.let { ClerkUi(keeper.name, keeper.look, it, keeper.villagerId) }
        }
        .distinctBy { it.name } + standingOn(map, villagers)

/** How a status line reads (D-104): info, warning, or danger (closed). */
enum class Tone { Info, Warning, Danger }

/** A price arrow (D-403): which way an economy event moves the good's price today. */
enum class Trend { Up, Down }

/** The wholesale sheet's tabs. */
enum class MarketTab(val label: String) {
    Buy("Buy"),
    Sell("Sell"),
}

/**
 * One good on the wholesale sheet (D-104): its [status] (stock on the Buy tab, "Market wants" on Sell; [low] in
 * warning), today's [price] per unit with the event's [trend], what you [have], and [enabled] (sold out, none held,
 * or a sale blocked by an animal disease: [why]).
 */
data class MarketRow(
    val itemId: String,
    val name: String,
    val status: String,
    val low: Boolean,
    val price: String,
    val trend: Trend?,
    val have: String,
    val enabled: Boolean,
    val why: String? = null,
)

/**
 * The wholesale market sheet (D-104, D-403, D-404): the [hours] line in its [tone], the [event] chip, the rows of
 * the chosen [tab], the [selected] good with its [quantity] (the stepper stops at [maxQuantity]: the stock and the
 * cash, or what you hold), the engine's [total] for it, the [cost] line, and whether [canTrade].
 */
data class MarketSheet(
    val tab: MarketTab,
    val hours: String,
    val tone: Tone,
    val event: String?,
    val rows: List<MarketRow>,
    val selected: String?,
    val quantity: Long,
    val maxQuantity: Long,
    val total: String?,
    val cost: String,
    val canTrade: Boolean,
) {
    /** "Total" when buying, "You get" when selling. */
    val totalLabel: String get() = if (tab == MarketTab.Buy) "Total" else "You get"
}

/** The goods the market trades, in the catalog's order. */
private fun GameState.goods(): List<String> = Wholesale.goods(tunables).let { traded ->
    Catalog.all.map { it.id }.filter { it in traded }
}

/** "kg" or "pc". */
private fun unitOf(itemId: String): String = if (Catalog.item(itemId).unit == ItemUnit.KG) "kg" else "pc"

/**
 * The wholesale sheet for [player] on [tab], with [selected] and [quantity] as the player set them (null: the first
 * good they can trade, 1 to buy or all they hold to sell). Prices are the engine's: the buy quote with the hour's
 * surcharge, haggling and the day's events; the sell quote with the events; the total is what the trade will move.
 */
fun GameState.marketSheet(player: Player, tab: MarketTab, selected: String?, quantity: Long?): MarketSheet {
    val t = tunables
    val clock = player.clock
    val open = isOpen(Counter.WHOLESALE_MARKET, clock)
    val rows = goods().map { itemId ->
        val stock = wholesaleStock[itemId] ?: 0
        val normal = Wholesale.normalStock(t, population, itemId)
        val held = player.inventory.count(itemId)
        val unit = unitOf(itemId)
        when (tab) {
            MarketTab.Buy -> MarketRow(
                itemId = itemId,
                name = itemName(itemId),
                status = "Stock: " + when {
                    stock <= 0 -> "sold out"
                    stock * LOW_STOCK_DIVISOR < normal -> "low"
                    else -> "plenty"
                },
                low = stock > 0 && stock * LOW_STOCK_DIVISOR < normal,
                price = "${pesos(wholesaleBuyTotal(player.id, itemId, 1))}/$unit",
                trend = trendOf(itemId),
                have = "Have $held",
                enabled = open && stock > 0,
            )

            MarketTab.Sell -> {
                val blocked = salesBlocked(player.id, itemId)
                val quote = Wholesale.sellTotal(t, population, itemId, stock, 1, wholesaleSellFactor(itemId))
                MarketRow(
                    itemId = itemId,
                    name = itemName(itemId),
                    status = "Market wants: " + if (stock < normal) "a lot" else "some",
                    low = false,
                    price = "${pesos(quote)}/$unit",
                    trend = trendOf(itemId),
                    have = "Have $held",
                    enabled = open && held > 0 && !blocked,
                    why = if (blocked) {
                        saleBan(player.id, itemId)?.line ?: "${itemName(itemId)} can't be sold while the disease lasts."
                    } else {
                        null
                    },
                )
            }
        }
    }
    val chosen = rows.firstOrNull { it.itemId == selected && it.enabled } ?: rows.firstOrNull { it.enabled }
    val itemId = chosen?.itemId
    val max = when {
        itemId == null -> 0
        tab == MarketTab.Buy -> maxAffordable(player, itemId)
        else -> player.inventory.count(itemId)
    }
    val amount = (quantity ?: if (tab == MarketTab.Buy) 1 else max).coerceAtLeast(1)
    val total = itemId?.let { tradeTotal(player, it, tab, amount) }
    val (hours, tone) = hoursLine(clock)
    return MarketSheet(
        tab = tab,
        hours = hours,
        tone = tone,
        event = eventChip(),
        rows = rows,
        selected = itemId,
        quantity = amount,
        maxQuantity = max,
        total = total?.let(::pesos),
        cost = "${costLabel(t.wholesaleTradeCost)} · cash ${pesos(player.cash)}",
        canTrade = open && itemId != null,
    )
}

/** The most of [itemId] [player] can buy now: the market's stock, or what their cash covers at the midpoint price. */
internal fun GameState.maxAffordable(player: Player, itemId: String): Long {
    var low = 0L
    var high = wholesaleStock[itemId] ?: 0
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (wholesaleBuyTotal(player.id, itemId, mid) <= player.cash) low = mid else high = mid - 1
    }
    return low
}

/** What [quantity] of [itemId] costs or pays as the engine prices it; null when the stock or the bag can't cover it. */
private fun GameState.tradeTotal(player: Player, itemId: String, tab: MarketTab, quantity: Long): Long? {
    val stock = wholesaleStock[itemId] ?: return null
    return when (tab) {
        MarketTab.Buy -> if (quantity > stock) null else wholesaleBuyTotal(player.id, itemId, quantity)

        MarketTab.Sell -> if (quantity > player.inventory.count(itemId)) {
            null
        } else {
            val batches = player.inventory.take(itemId, quantity).second
            Wholesale.sellTotal(tunables, population, itemId, stock, batches, wholesaleSellFactor(itemId))
        }
    }
}

/**
 * The hours line (D-104, Design Review B4): open with the coming surcharges, the early or late surcharge while it
 * applies (warning), or closed (danger).
 */
private fun GameState.hoursLine(clock: Clock): Pair<String, Tone> {
    val t = tunables
    return when {
        marketClosedByStorm -> "Closed for the super typhoon." to Tone.Danger

        !Wholesale.isOpen(t, clock) -> "Closed for today. Last trade is before ${t.wholesaleCloses}." to Tone.Danger

        clock >= t.wholesaleLateFrom ->
            "Late hours: buy prices +${t.lateBuySurchargePercent}% until ${t.wholesaleCloses}." to Tone.Warning

        clock >= t.wholesaleEarlyFrom ->
            "Buy prices +${t.earlyBuySurchargePercent}% until ${t.wholesaleLateFrom}, " +
                "then +${t.lateBuySurchargePercent}%. Open until ${t.wholesaleCloses}." to Tone.Warning

        else ->
            "Open until ${t.wholesaleCloses}. Buying costs ${t.earlyBuySurchargePercent}% more from " +
                "${t.wholesaleEarlyFrom}, ${t.lateBuySurchargePercent}% from ${t.wholesaleLateFrom}." to Tone.Info
    }
}

/**
 * The price arrow on [itemId] while an economy event moves it (D-403): up when fuel or demand raise what the market
 * charges, down when demand falls or a bumper harvest floods it. None without an event.
 */
private fun GameState.trendOf(itemId: String): Trend? {
    val bumper = eventsToday.any { it.kind == EconomyEventKind.BUMPER_HARVEST && it.itemId == itemId }
    val factor = wholesaleBuyFactor(itemId)
    return when {
        bumper -> Trend.Down
        factor > 1.0 + EPSILON -> Trend.Up
        factor < 1.0 - EPSILON -> Trend.Down
        else -> null
    }
}

/** The event chip under the hours (D-403): "<event>, day N: <what it changes>", for the first event running today. */
internal fun GameState.eventChip(): String? = eventsToday.firstOrNull()?.let { event ->
    val day = date.day - event.startDay + 1
    "${event.title()}, day $day: ${event.change()}"
}

internal fun EconomyEvent.title(): String = when (kind) {
    EconomyEventKind.FUEL_HIKE -> "Fuel hike"
    EconomyEventKind.CONFLICT_OVERSEAS -> "Oil up abroad"
    EconomyEventKind.DROUGHT -> "Drought"
    EconomyEventKind.BUMPER_HARVEST -> "Bumper harvest"
    EconomyEventKind.ANIMAL_DISEASE -> if (itemId == ItemIds.PORK) "Swine fever" else "Bird flu"
    EconomyEventKind.FESTIVAL_BOOM -> Calendar.festivalOn(GameDate(startDay))?.name ?: "Festival"
    EconomyEventKind.INFLATION -> "New Year"
}

internal fun EconomyEvent.change(): String = when (kind) {
    EconomyEventKind.FUEL_HIKE -> "goods from outside cost more"
    EconomyEventKind.CONFLICT_OVERSEAS -> "fuel up, rice in demand"
    EconomyEventKind.DROUGHT -> "smaller vegetable harvests"
    EconomyEventKind.BUMPER_HARVEST -> "plenty of ${itemId?.let(::itemName)?.lowercase() ?: "one crop"}, cheaper"
    EconomyEventKind.ANIMAL_DISEASE -> "less demand for ${itemId?.let(::itemName)?.lowercase() ?: "meat"}"
    EconomyEventKind.FESTIVAL_BOOM -> "more shoppers in the village"
    EconomyEventKind.INFLATION -> "prices up $strength%"
}

/** The Hardware Store's tabs (D-401). */
enum class StoreTab(val label: String) {
    Tools("Tools"),
    Stall("Stall"),
    House("House"),

    /** Furniture for your house (CTL-855, D-805): bought pieces go to the box. */
    Furniture("Furniture"),

    /** The kariton, the bicycle, the motorcycle and the tricycle (CTL-1006, D-1502); the tricycle's lease too. */
    Vehicles("Vehicles"),

    /** Stone, gravel, clay and bars (D-1104), at today's price. */
    Sell("Sell"),
}

/** What a Hardware Store row sells: an [Upgrade], a repair of a [Tool], or a crab [Trap] (CTL-705). */
sealed interface StoreItem {
    data class Buy(val upgrade: Upgrade) : StoreItem

    data class Repair(val tool: Tool) : StoreItem

    data object Trap : StoreItem

    /** The backpack: +10 kg to carry on a quarry trip (CTL-804). */
    data object Backpack : StoreItem

    /** A piece of furniture (CTL-855, D-805): into the furniture box. */
    data class Furniture(val kind: FurnitureKind) : StoreItem

    /** The scorched kitchen's repair (CTL-966): Action.RepairKitchen, shown only while scorched. */
    data object RepairKitchen : StoreItem

    /** A vehicle (CTL-1001, CTL-1006): Action.BuyVehicle. */
    data class Vehicle(val kind: VehicleKind) : StoreItem

    /** A vehicle's repair (CTL-1001): Action.RepairVehicle([kind]), shown while it is owned and below 100 or broken. */
    data class RepairVehicle(val kind: VehicleKind) : StoreItem

    /**
     * The tricycle's lease (CTL-1006): Action.LeaseTricycle, or **End lease** (asks first) while leasing. CTL-1016:
     * [from] another player's offer (their id), else Raf's.
     */
    data class Lease(val kind: VehicleKind, val from: String? = null) : StoreItem

    /** Offer your tricycle for lease to another player (CTL-1016): Action.OfferLease at the stepper's boundary. */
    data class LeaseOut(val kind: VehicleKind) : StoreItem

    /** Take your open lease offer down (CTL-1016): Action.WithdrawLease. */
    data object WithdrawLease : StoreItem

    /** A tricycle of yours out with [lessee] (CTL-1016): a row to read, no action. */
    data class LeasedTo(val lessee: String) : StoreItem

    /** Lumber or spare parts (CTL-1019): Action.BuyMaterial at the row's stepper. */
    data class Material(val itemId: String) : StoreItem

    /** A piece you built, in the box (CTL-1019): Action.SellFurniture back to the Hardware Store. */
    data class SellBuilt(val kind: FurnitureKind) : StoreItem

    /** The mansion (D-804's third step, the design doc's legacy goal): shown as "Later", not for sale in v1. */
    data object Mansion : StoreItem
}

/**
 * One Hardware Store row (D-401): the [name], what it does in one [line], its [price], the button's [action]
 * ("Upgrade", "Repair", "Buy", "Owned", "Need ₱N more") and whether it is [enabled]; [income] is the price in days
 * of the player's income (D-402), [condition] a tool's bar (amber when [worn]), [note] the land tax it brings (or
 * furniture waiting in the box) and [sprite] the atlas picture a furniture row shows (CTL-855).
 */
data class StoreRow(
    val item: StoreItem,
    val name: String,
    val line: String,
    val price: String,
    val action: String,
    val enabled: Boolean,
    val income: String? = null,
    val condition: Int? = null,
    val worn: Boolean = false,
    val note: String? = null,
    val sprite: String? = null,
    /** The lease-out row's boundary stepper (CTL-1016); null on every other row. */
    val stepper: BoundaryStepperUi? = null,
    /** A group heading drawn above this row ("Materials", CTL-1019); null on every other row. */
    val heading: String? = null,
    /** A material row's amount stepper (CTL-1019); null on every other row. */
    val amount: AmountStepperUi? = null,
)

/** A material row's amount stepper (CTL-1019): [value] of 1..[max], kept per item in the VM. */
data class AmountStepperUi(val itemId: String, val value: Int, val max: Int)

/**
 * The Hardware Store sheet (D-401): the chosen [tab]'s rows, and the [hours] line in its [tone]. On the Sell tab
 * (D-1104) the mined goods Teddy buys are [sell] instead (or [sellEmpty]). On the Vehicles tab (CTL-1006) [note] is
 * "Prices follow the fuel index." while a fuel hike runs, and [endLease] the question before a lease ends.
 */
data class StoreSheet(
    val tab: StoreTab,
    val rows: List<StoreRow>,
    val hours: String,
    val tone: Tone,
    val sell: List<SellRow> = emptyList(),
    val sellEmpty: String? = null,
    val note: String? = null,
    val endLease: EndLeaseAsk? = null,
)

/** The question before a lease ends (CTL-1006): its [title], [message] and the buttons' words. */
data class EndLeaseAsk(
    val kind: VehicleKind,
    val title: String = END_LEASE_TITLE,
    val message: String,
    val confirm: String = END_LEASE,
    val dismiss: String = KEEP_LEASE,
)

/** The Hardware Store for [player] on [tab]: prices after inflation, as the engine charges them. */
fun GameState.storeSheet(
    player: Player,
    tab: StoreTab,
    endingLease: Boolean = false,
    boundary: Long? = null,
    materials: Map<String, Int> = emptyMap(),
): StoreSheet {
    val t = tunables
    val open = isOpen(Counter.HARDWARE_STORE, player.clock)
    val daily = dailyIncome(player)

    fun row(
        item: StoreItem,
        name: String,
        line: String,
        price: Long,
        verb: String,
        owned: Boolean,
        needs: String? = null,
        held: HeldTool? = null,
        note: String? = null,
    ): StoreRow {
        val short = price - player.cash
        val action = when {
            owned -> "Owned"
            needs != null -> needs
            short > 0 -> "Need ${pesos(short)} more"
            else -> verb
        }
        return StoreRow(
            item = item,
            name = name,
            line = line,
            price = pesos(price),
            action = action,
            enabled = open && action == verb,
            income = if (owned) null else daysOfIncome(price, daily),
            condition = held?.condition,
            worn = held != null && t.worn(held),
            note = note,
        )
    }

    val tier2 = "${100 - t.toolTier2StaminaPercent}% less stamina on every plot"
    val bites = t.fishing.biteChanceByTier
    val rows = when (tab) {
        // The farm tools, then the rod and the crab traps for a player who fishes (CTL-705).
        StoreTab.Tools -> (listOf(Tool.HOE, Tool.WATERING_CAN) + listOfNotNull(Tool.ROD.takeIf { player.holdsRod }))
            .flatMap { tool ->
                val held = player.tool(tool)
                val upgrade = when (tool) {
                    Tool.HOE -> Upgrade.HOE_2
                    Tool.WATERING_CAN -> Upgrade.WATERING_CAN_2
                    Tool.ROD -> Upgrade.ROD_2
                }
                val name = tool.label()
                val worn = if (t.worn(held)) " · worn: ${wornExtra(this)}" else ""
                listOf(
                    row(
                        StoreItem.Buy(upgrade),
                        "Tier 2 $name",
                        if (tool ==
                            Tool.ROD
                        ) {
                            "Bites ${bites.getOrElse(1) { 0 }}% of casts, not ${bites[0]}%"
                        } else {
                            tier2
                        },
                        upgradePrice(upgrade),
                        "Upgrade",
                        owned = player.owns(upgrade),
                    ),
                    row(
                        StoreItem.Repair(tool),
                        "Repair ${if (held.tier >= 2) "tier 2 " else ""}$name",
                        "Condition ${held.condition}$worn",
                        repairPrice(held),
                        "Repair",
                        owned = false,
                        needs = "Like new".takeIf { held.condition >= HeldTool.MAX_CONDITION },
                        held = held,
                    ),
                )
            } + listOfNotNull(
            trapRow(player)?.let { (price, needs) ->
                val f = t.fishing
                row(
                    StoreItem.Trap,
                    "Crab trap",
                    "Have ${player.fishing.traps} of ${f.maxTraps} · a crab by morning ${f.trapCrabPercent}% of nights",
                    price,
                    "Buy",
                    owned = false,
                    needs = needs,
                )
            },
            backpackRow(player)?.let { (price, owned) ->
                row(
                    StoreItem.Backpack,
                    "Backpack",
                    "+${t.mining.backpackKg} kg to carry from the quarry (${t.mining.carryKg} kg on foot)",
                    price,
                    "Buy",
                    owned = owned,
                )
            },
            // CTL-960: the lock keeps thieves out of the house.
            row(
                StoreItem.Buy(Upgrade.DOOR_LOCK),
                "Door lock",
                "Keeps thieves out of your house",
                upgradePrice(Upgrade.DOOR_LOCK),
                "Buy",
                owned = player.owns(Upgrade.DOOR_LOCK),
            ),
            // CTL-966: the extinguisher stops kitchen fires.
            row(
                StoreItem.Buy(Upgrade.FIRE_EXTINGUISHER),
                "Fire extinguisher",
                "Stops kitchen fires in your house",
                upgradePrice(Upgrade.FIRE_EXTINGUISHER),
                "Buy",
                owned = player.owns(Upgrade.FIRE_EXTINGUISHER),
            ).copy(sprite = EXTINGUISHER_SPRITE),
        ) + listOfNotNull(
            // CTL-966: while the kitchen is scorched, its repair (Disabled with the engine's refusal in words).
            player.scorched?.let {
                val price = kitchenRepairPrice()
                val verb = repairKitchenButton(price)
                val blocked = repairBlocked(player, price)
                row(
                    StoreItem.RepairKitchen,
                    "Kitchen repair",
                    "Cook again and get your stamina back · ${t.drama.fireRepairMinutes} min",
                    price,
                    verb,
                    owned = false,
                    needs = blocked,
                )
            },
        ) + materialRows(player, materials)

        StoreTab.Stall -> listOf(
            row(
                StoreItem.Buy(Upgrade.STALL_DISPLAY),
                "Stall display",
                "+${t.stallDisplayWeightPercent - 100}% buyers at your stall",
                upgradePrice(Upgrade.STALL_DISPLAY),
                "Buy",
                owned = player.owns(Upgrade.STALL_DISPLAY),
                needs = "Needs a stall".takeIf { player.stall == null },
            ),
            row(
                StoreItem.Buy(Upgrade.ICE_BOX),
                "Ice box",
                "Goods keep ${t.iceBoxExtraDays} days longer",
                upgradePrice(Upgrade.ICE_BOX),
                "Buy",
                owned = player.owns(Upgrade.ICE_BOX),
            ),
        )

        // D-804's ladder (CTL-828): upgrade 1, upgrade 2 once upgrade 1 is owned, and the mansion "Later".
        StoreTab.House -> {
            val tax1 = landTax(player.copy(houseUpgrade1 = true)) - landTax(player)
            val tax2 = landTax(player.copy(houseUpgrade2 = true)) - landTax(player)
            val price1 = upgradePrice(Upgrade.HOUSE_UPGRADE_1)
            val price2 = upgradePrice(Upgrade.HOUSE_UPGRADE_2)
            listOf(
                row(
                    StoreItem.Buy(Upgrade.HOUSE_UPGRADE_1),
                    "House upgrade 1",
                    "+${t.houseUpgrade1Stamina} max stamina, goods keep a day longer at home",
                    price1,
                    "Buy · ${pesos(price1)}",
                    owned = player.owns(Upgrade.HOUSE_UPGRADE_1),
                    note = "Land tax +${pesos(tax1)} a season. Builders finish overnight."
                        .takeUnless { player.owns(Upgrade.HOUSE_UPGRADE_1) },
                ),
                row(
                    StoreItem.Buy(Upgrade.HOUSE_UPGRADE_2),
                    "House upgrade 2",
                    "+${t.house.upgrade2Stamina} more max stamina, one big room",
                    price2,
                    "Buy · ${pesos(price2)}",
                    owned = player.owns(Upgrade.HOUSE_UPGRADE_2),
                    needs = HOUSE_NEEDS_UPGRADE_1.takeUnless { player.owns(Upgrade.HOUSE_UPGRADE_1) },
                    note = "Land tax +${pesos(tax2)} a season. Builders finish overnight."
                        .takeUnless { player.owns(Upgrade.HOUSE_UPGRADE_2) },
                ),
                StoreRow(
                    item = StoreItem.Mansion,
                    name = "Mansion",
                    line = "A house of your own on the hill: a goal for later",
                    price = "",
                    action = "Later",
                    enabled = false,
                ),
            )
        }

        StoreTab.Furniture -> furnitureRows(player) { item, name, line, price, verb ->
            row(item, name, line, price, verb, owned = false)
        }

        StoreTab.Vehicles -> vehicleRows(player, open, boundary)

        StoreTab.Sell -> emptyList()
    }
    val hours = if (open) {
        val doing = if (tab == StoreTab.Sell) "Selling" else "Buying"
        "Open ${hours(Counter.HARDWARE_STORE)}. $doing takes ${t.errandCost.minutes} min."
    } else {
        "${shopkeeper(Counter.HARDWARE_STORE).closedLine} Open ${hours(Counter.HARDWARE_STORE)}."
    }
    val sell = if (tab == StoreTab.Sell) sellRows(player, OreBuyer.Hardware) else emptyList()
    return StoreSheet(
        tab = tab,
        rows = rows,
        hours = hours,
        tone = if (open) Tone.Info else Tone.Danger,
        sell = sell,
        sellEmpty = if (tab == StoreTab.Sell && sell.isEmpty()) hardwareSellEmpty() else null,
        note = FUEL_INDEX_LINE.takeIf { tab == StoreTab.Vehicles && eventsToday.any { it.raisesFuel } }
            ?: stallRentLine().takeIf { tab == StoreTab.Stall },
        endLease = player.lease?.takeIf { endingLease && tab == StoreTab.Vehicles }?.let { lease ->
            val pesos = lease.pesos ?: leasePrice(lease.kind)
            val owner = lease.owner?.let { id -> players.firstOrNull { it.id == id }?.name }
            EndLeaseAsk(
                lease.kind,
                message = owner?.let { endPlayerLeaseMessage(it, lease.kind, pesos) }
                    ?: endLeaseMessage(lease.kind, pesos),
            )
        },
    )
}

/**
 * The Vehicles tab's rows (CTL-1006): a row a kind the table sells, in its order: "60 kg · 20 min across the village ·
 * no fuel" or "40 kg · 7 min · ₱20 fuel a day ridden", **Buy · ₱N** (Disabled with [buyVehicleRefusal]'s words) or
 * **Owned**, [LICENSE_NEEDED] under a motor row without a license (the button still buys); after a kind with a lease
 * price its lease row (**Lease · ₱300 a day**, Disabled with [leaseRefusal]'s words; **End lease** while leasing); then a
 * repair row for each owned vehicle below 100 or broken (Disabled with [repairVehicleRefusal]'s words).
 */
private fun GameState.vehicleRows(player: Player, open: Boolean, boundary: Long?): List<StoreRow> {
    val sold = VehicleKind.entries.mapNotNull { kind -> tunables.vehicleSpec(kind)?.let { kind to it } }
    val buying = sold.flatMap { (kind, spec) ->
        val vehicle = player.vehicles[kind]
        val price = vehiclePrice(kind)
        val name = vehicleName(kind)
        val line = vehicleShopLine(spec.cargoKg, spec.minutesAcross, fuelPrice(kind))
        // CTL-1022: a rain-slowed kind says so.
        val rain = RAIN_SLOWER.takeIf { spec.rainSlowed }
        val license = when {
            spec.professional && player.license?.professional != true -> PRO_LICENSE_NEEDED
            spec.needsLicense && player.license == null -> LICENSE_NEEDED
            else -> null
        }
        // CTL-1015: a Town vehicle is ordered from the City: greyed "Town" below it, else Order / Ordered.
        if (spec.townLevel > TownLevel.VILLAGE && (vehicle == null || vehicle.leased)) {
            return@flatMap listOf(townVehicleRow(player, kind, spec.townLevel, name, line, price, license, open))
        }
        // CTL-1016: a tricycle owner may buy another, up to the fleet's size ("Fleet 2 of 3").
        val fleetMax = tunables.government.town.vehicles.fleetMax
        val owned = if (kind == VehicleKind.TRICYCLE) player.tricyclesOwned else 0
        val buy = if (owned > 0 && fleetMax > 1) {
            val refusal = buyVehicleRefusal(player.id, kind)
            val full = owned >= fleetMax
            StoreRow(
                StoreItem.Vehicle(kind),
                name,
                line,
                pesos(price),
                if (full) "Owned" else buyAnotherButton(price),
                enabled = !full && open && refusal == null,
                income = if (full) null else daysOfIncome(price, dailyIncome(player)),
                note = listOfNotNull(fleetLine(owned, fleetMax), refusal?.message().takeUnless { full })
                    .joinToString(" · "),
            )
        } else if (vehicle != null && !vehicle.leased) {
            StoreRow(
                StoreItem.Vehicle(kind),
                name,
                line,
                pesos(price),
                "Owned",
                enabled = false,
                note = rain,
            )
        } else {
            val refusal = buyVehicleRefusal(player.id, kind)
            StoreRow(
                StoreItem.Vehicle(kind),
                name,
                line,
                pesos(price),
                "Buy · ${pesos(price)}",
                enabled = open && refusal == null,
                income = daysOfIncome(price, dailyIncome(player)),
                note = listOfNotNull(rain, license, refusal?.message()).joinToString(" · ").ifEmpty { null },
            )
        }
        val lease = spec.leasePesosPerDay?.let {
            val perDay = leasePrice(kind)
            val leasing = player.lease?.kind == kind
            val refusal = if (leasing) null else leaseRefusal(player.id)
            // CTL-1016: leasing another player's tricycle names them and their boundary.
            val owner = player.lease?.takeIf { leasing }?.owner?.let { id -> players.firstOrNull { it.id == id } }
            val leasingLine = owner?.let { leasingFromLine(it.name, player.lease?.pesos ?: perDay) }
                ?: leasingLine(perDay)
            StoreRow(
                StoreItem.Lease(kind),
                "Lease a ${kind.noun()}",
                if (leasing) leasingLine else leaseOfferLine(spec.cargoKg, fuelPrice(kind)),
                "${pesos(perDay)} a day",
                if (leasing) END_LEASE else leaseButton(perDay),
                enabled = leasing || (open && refusal == null),
                note = if (leasing) {
                    null
                } else {
                    listOfNotNull(license, refusal?.message()).joinToString(" · ").ifEmpty {
                        null
                    }
                },
            )
        }
        // CTL-1016: the other players' offers before Raf's; then your own lease-out rows.
        val offers = if (spec.leasePesosPerDay != null) playerLeaseRows(player, kind, open, license) else emptyList()
        val leaseOut = if (kind == VehicleKind.TRICYCLE) leaseOutRows(player, open, boundary) else emptyList()
        listOfNotNull(buy) + offers + listOfNotNull(lease) + leaseOut
    }
    val repairs = VehicleKind.entries.mapNotNull { player.vehicles[it] }
        .filter { !it.leased && (it.condition < 100 || it.broken) }
        .map {
            val repairPrice = vehicleRepairPrice(it.kind)
            val refusal = repairVehicleRefusal(player.id, it.kind)
            StoreRow(
                StoreItem.RepairVehicle(it.kind),
                "Repair ${it.kind.noun()}",
                if (it.broken) "$BROKEN_DOWN · condition ${it.condition}%" else "Condition ${it.condition}%",
                pesos(repairPrice),
                "Repair · ${pesos(repairPrice)}",
                enabled = refusal == null,
                condition = it.condition,
                worn = tunables.vehicleWorn(it) || it.broken,
                note = refusal?.message(),
            )
        }
    return buying + repairs
}

/**
 * A Town vehicle's row (CTL-1015, D-1502) while not owned: below [level] greyed with [TOWN_ONLY] ("Sold once the
 * village is a Town"); from it **Order · ₱60,000** with [FROM_THE_CITY] (or, Disabled, [buyVehicleRefusal]'s words),
 * and [ORDERED] while its order waits for the morning.
 */
private fun GameState.townVehicleRow(
    player: Player,
    kind: VehicleKind,
    level: TownLevel,
    name: String,
    line: String,
    price: Long,
    license: String?,
    open: Boolean,
): StoreRow {
    val item = StoreItem.Vehicle(kind)
    return when {
        townLevel < level -> StoreRow(item, name, line, pesos(price), TOWN_ONLY, enabled = false, note = TOWN_ONLY_NOTE)

        player.vehicleOrder?.kind == kind -> StoreRow(item, name, line, pesos(price), ORDERED, enabled = false)

        else -> {
            val refusal = buyVehicleRefusal(player.id, kind)
            StoreRow(
                item,
                name,
                line,
                pesos(price),
                orderVehicleButton(price),
                enabled = open && refusal == null,
                income = daysOfIncome(price, dailyIncome(player)),
                note = listOfNotNull(refusal?.message() ?: FROM_THE_CITY, license).joinToString(" · "),
            )
        }
    }
}

/** House upgrade 2's button before upgrade 1 is owned (CTL-828). */
internal const val HOUSE_NEEDS_UPGRADE_1 = "Needs upgrade 1"

/**
 * The crab trap's row for a player with a fishing license (CTL-705): its price after inflation, and what keeps it
 * from sale ("Fishing 5" below the traps' level, "4 of 4" at the most a player may own); null without a license.
 */
private fun GameState.trapRow(player: Player): Pair<Long, String?>? {
    if (!player.fishing.license) return null
    val f = tunables.fishing
    val needs = when {
        player.level(Skill.FISHING) < f.trapLevel -> "Fishing ${f.trapLevel}"
        player.fishing.traps >= f.maxTraps -> "${f.maxTraps} of ${f.maxTraps}"
        else -> null
    }
    return inflated(f.trapPrice) to needs
}

/** The backpack's row (CTL-804) once the quarry road is built or the pass is held: its price, and whether it is owned. */
private fun GameState.backpackRow(player: Player): Pair<Long, Boolean>? =
    if (player.mining.pass || TownProject.QUARRY_ROAD in projects) {
        inflated(tunables.mining.backpackPrice) to player.mining.backpack
    } else {
        null
    }

/**
 * [player]'s income a day (D-402's "days of income"): this season's money in less what they spent running the
 * business (every flow but loan principal, upgrades, animals bought and a join grant), over the days so far; last
 * season's over its 28 days when this one hasn't earned yet. Null when neither earned anything.
 */
internal fun GameState.dailyIncome(player: Player): Long? {
    fun perDay(flows: Map<MoneyFlow, Long>, days: Int): Long? {
        val net = flows.filterKeys { it.isOperating }.values.sum()
        return (net / days).takeIf { it > 0 }
    }
    return perDay(player.flowsSeason, date.dayOfSeason) ?: perDay(player.lastSeasonFlows, GameDate.DAYS_PER_SEASON)
}

/** A flow from running the business: not loan principal, nor something bought to keep (upgrades, animals), nor a grant. */
private val MoneyFlow.isOperating: Boolean
    get() = !isLoanPrincipal && this != MoneyFlow.UPGRADES && this != MoneyFlow.ANIMALS &&
        this != MoneyFlow.JOIN_GRANT && this != MoneyFlow.FURNITURE && this != MoneyFlow.JEWELRY &&
        this != MoneyFlow.DONATION && this != MoneyFlow.VEHICLES && this != MoneyFlow.COURSES

/** "≈ 12 days of income", rounded up; null without an income to measure. */
internal fun daysOfIncome(price: Long, daily: Long?): String? {
    if (daily == null || daily <= 0) return null
    val days = (price + daily - 1) / daily
    return if (days == 1L) "≈ 1 day of income" else "≈ $days days of income"
}

/** The map spawn the shopkeeper stands on (D-502, D-503). */
internal const val CLERK_SPAWN = "clerk"

/** Where the cooperative's animals and feed clerk stands (D-503); the bank window's is `clerk-bank`. */
internal const val COOP_CLERK_SPAWN = "clerk-animals"

/** Where Carmen stands at the cooperative's bank window (D-205, D-702). */
internal const val BANK_CLERK_SPAWN = "clerk-bank"

/** The talk box warns of closing this many minutes before the last trade (D-702). */
internal const val CLOSING_SOON_MINUTES = 20

/** Stock under 1/this of normal reads "low" (a placeholder, D-104 gives no threshold). */
private const val LOW_STOCK_DIVISOR = 2

private const val EPSILON = 1e-9

/** The fire extinguisher's picture on its Tools row (our art v34, CTL-966). */
internal const val EXTINGUISHER_SPRITE = "Upgrade/Extinguisher"

/** The most of a material the stepper offers. */
private const val MAX_MATERIAL_AMOUNT = 99

/**
 * The Tools tab's Materials group (CTL-1019): lumber and spare parts, each with its picture, "₱60 a piece", an amount
 * stepper (kept in [amounts]), **Buy · ₱N** or the engine's [materialRefusal] in short words; the first row carries
 * the group's heading.
 */
private fun GameState.materialRows(player: Player, amounts: Map<String, Int>): List<StoreRow> =
    tunables.furniture.trades.materials.mapIndexed { index, id ->
        val price = materialPrice(id)
        val max = (player.cash / price).toInt().coerceIn(1, MAX_MATERIAL_AMOUNT)
        val value = (amounts[id] ?: 1).coerceIn(1, max)
        val refusal = materialRefusal(player, id, value.toLong())
        StoreRow(
            item = StoreItem.Material(id),
            name = itemName(id),
            line = materialPriceLine(price),
            price = "",
            action = if (refusal == null) buyMaterialButton(price * value) else refusal.shortWhy(),
            enabled = refusal == null,
            note = materialUseLine(id),
            sprite = materialSprite(id),
            heading = MATERIALS_HEADING.takeIf { index == 0 },
            amount = AmountStepperUi(id, value, max),
        )
    }
