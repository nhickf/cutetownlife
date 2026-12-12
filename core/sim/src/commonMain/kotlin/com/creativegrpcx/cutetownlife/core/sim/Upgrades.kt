package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlinx.serialization.Serializable

/** What the Hardware Store sells (CTL-311, CTL-407); each is bought once. */
enum class Upgrade {
    /** Buyers weigh the stall × [Tunables.stallDisplayWeightPercent]; needs a stall. */
    STALL_DISPLAY,

    /** Goods keep [Tunables.iceBoxExtraDays] longer before they spoil. */
    ICE_BOX,

    /** A tier 2 watering can: watering costs [Tunables.toolTier2StaminaPercent] of the stamina. */
    WATERING_CAN_2,

    /** A tier 2 hoe: planting and harvesting cost [Tunables.toolTier2StaminaPercent] of the stamina. */
    HOE_2,

    /** House upgrade 1: +[Tunables.houseUpgrade1Stamina] max stamina, goods keep a day longer at home. */
    HOUSE_UPGRADE_1,

    /** A tier 2 fishing rod (CTL-701): casts bite more often ([FishingTunables.biteChanceByTier]). */
    ROD_2,

    /** House upgrade 2 (CTL-828, D-804): +[HouseTunables.upgrade2Stamina] more max stamina; needs [HOUSE_UPGRADE_1]. */
    HOUSE_UPGRADE_2,

    /** A lock for the door (CTL-956): nobody steals from the house again ([DramaTunables.doorLockPrice]). */
    DOOR_LOCK,

    /** A fire extinguisher (CTL-965): no kitchen fire again ([DramaTunables.extinguisherPrice]). */
    FIRE_EXTINGUISHER,
}

/** House upgrade 2's numbers (CTL-828, D-804's starting values). Nested in [Tunables.house]. */
@Serializable
data class HouseTunables(
    /** House upgrade 2 at the Hardware Store. */
    val upgrade2Price: Long = 80_000,
    /** ...adds this much more max stamina (on top of upgrade 1's). */
    val upgrade2Stamina: Int = 10,
)

/** [upgrade]'s price. */
fun Tunables.price(upgrade: Upgrade): Long = when (upgrade) {
    Upgrade.STALL_DISPLAY -> stallDisplayPrice
    Upgrade.ICE_BOX -> iceBoxPrice
    Upgrade.WATERING_CAN_2, Upgrade.HOE_2 -> toolTier2Price
    Upgrade.HOUSE_UPGRADE_1 -> houseUpgrade1Price
    Upgrade.ROD_2 -> fishing.rodTier2Price
    Upgrade.HOUSE_UPGRADE_2 -> house.upgrade2Price
    Upgrade.DOOR_LOCK -> drama.doorLockPrice
    Upgrade.FIRE_EXTINGUISHER -> drama.extinguisherPrice
}

/** True while the Hardware Store takes an [Tunables.errandCost]-long visit starting at [clock] (08:00, ending by 18:00). */
fun Tunables.hardwareStoreOpen(clock: Clock): Boolean =
    clock >= hardwareOpens && clock.minutes + errandCost.minutes <= hardwareCloses.minutes

/** Whether [Player] owns [upgrade]. */
fun Player.owns(upgrade: Upgrade): Boolean = when (upgrade) {
    Upgrade.STALL_DISPLAY -> stallDisplay
    Upgrade.ICE_BOX -> iceBox
    Upgrade.WATERING_CAN_2 -> tool(Tool.WATERING_CAN).tier >= 2
    Upgrade.HOE_2 -> tool(Tool.HOE).tier >= 2
    Upgrade.HOUSE_UPGRADE_1 -> houseUpgrade1
    Upgrade.ROD_2 -> tool(Tool.ROD).tier >= 2
    Upgrade.HOUSE_UPGRADE_2 -> houseUpgrade2
    Upgrade.DOOR_LOCK -> doorLock
    Upgrade.FIRE_EXTINGUISHER -> extinguisher
}

/** The tool a tier 2 [upgrade] replaces, or null for an upgrade that isn't a tool. */
val Upgrade.tool: Tool?
    get() = when (this) {
        Upgrade.WATERING_CAN_2 -> Tool.WATERING_CAN

        Upgrade.HOE_2 -> Tool.HOE

        Upgrade.ROD_2 -> Tool.ROD

        Upgrade.STALL_DISPLAY, Upgrade.ICE_BOX, Upgrade.HOUSE_UPGRADE_1, Upgrade.HOUSE_UPGRADE_2,
        Upgrade.DOOR_LOCK, Upgrade.FIRE_EXTINGUISHER,
        -> null
    }

/** Buys [upgrade] at the Hardware Store: its price ([MoneyFlow.UPGRADES]), 10 minutes, no stamina. */
internal fun GameState.buyUpgrade(actor: String, upgrade: Upgrade): Outcome {
    val player = player(actor)
    val price = upgradePrice(upgrade)
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> reject(Rejection.HardwareStoreClosed)

        player.owns(upgrade) -> reject(Rejection.AlreadyOwned(upgrade))

        upgrade == Upgrade.STALL_DISPLAY && player.stall == null -> reject(Rejection.NoStall)

        upgrade == Upgrade.HOUSE_UPGRADE_2 && !player.houseUpgrade1 -> reject(Rejection.NeedsHouseUpgrade1)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            val bought = when (upgrade) {
                Upgrade.STALL_DISPLAY -> it.copy(stallDisplay = true)

                Upgrade.ICE_BOX -> it.copy(iceBox = true)

                Upgrade.WATERING_CAN_2, Upgrade.HOE_2, Upgrade.ROD_2 -> it.copy(
                    tools =
                        it.tools + (upgrade.tool!! to HeldTool(tier = 2)),
                )

                Upgrade.HOUSE_UPGRADE_1 -> it.copy(houseUpgrade1 = true)

                Upgrade.HOUSE_UPGRADE_2 -> it.copy(houseUpgrade2 = true)

                Upgrade.DOOR_LOCK -> it.copy(doorLock = true)

                Upgrade.FIRE_EXTINGUISHER -> it.copy(extinguisher = true)
            }
            bought.copy(cash = it.cash - price).flow(MoneyFlow.UPGRADES, -price)
        }
    }
}

/**
 * A tool (CTL-407): each player holds a watering can and a hoe, tier 1 at the start ([Player.tool]); a rod only once
 * it is in [Player.tools] ([holdsRod]).
 */
@Serializable
enum class Tool {
    /** Used to water ([Action.Water]). */
    WATERING_CAN,

    /** Used to plant and to harvest ([Action.Plant], [Action.Harvest], [Action.EarlyHarvest]). */
    HOE,

    /** Used to fish ([Action.Cast], CTL-701); a fisher starts with a bamboo one. */
    ROD,
}

/** A tool as a player holds it: its [tier] (1 or 2) and its [condition], 0..[MAX_CONDITION]. */
@Serializable
data class HeldTool(val tier: Int = 1, val condition: Int = MAX_CONDITION) {
    companion object {
        /** A new or repaired tool's condition. */
        const val MAX_CONDITION = 100
    }
}

/** The [tool] [Player] holds: a fresh tier 1 one until it is used or replaced. */
fun Player.tool(tool: Tool): HeldTool = tools[tool] ?: HeldTool()

/** True when [held] is worn: below [Tunables.wornToolBelow], its action costs more stamina. */
fun Tunables.worn(held: HeldTool): Boolean = held.condition < wornToolBelow

/** [cost] done with [held]: a tier 2 tool saves stamina, a worn one costs more (rounded half up). */
fun Tunables.withTool(cost: Cost, held: HeldTool): Cost {
    val tier = if (held.tier >= 2) toolTier2StaminaPercent else 100
    val wear = if (worn(held)) wornToolStaminaPercent else 100
    return cost.copy(stamina = roundDiv(cost.stamina.toLong() * tier * wear, 10_000).toInt())
}

/** What [held]'s tier counts for: its price, a tier 1 tool at [Tunables.toolTier1Price]. */
fun Tunables.toolPrice(held: HeldTool): Long = if (held.tier >= 2) toolTier2Price else toolTier1Price

/** What [tool] at [held]'s tier counts for: a tier 2 rod at [FishingTunables.rodTier2Price], else [toolPrice]. */
fun Tunables.toolPrice(tool: Tool, held: HeldTool): Long =
    if (tool == Tool.ROD && held.tier >= 2) fishing.rodTier2Price else toolPrice(held)

/** Repairing [held] today: [Tunables.toolRepairPercent] of its tier price (rounded half up), after inflation. */
fun GameState.repairPrice(held: HeldTool): Long =
    inflated(roundDiv(tunables.toolPrice(held) * tunables.toolRepairPercent, 100))

/** Repairing [tool] as [held] today: [repairPrice], a tier 2 rod at its own price. */
fun GameState.repairPrice(tool: Tool, held: HeldTool): Long =
    inflated(roundDiv(tunables.toolPrice(tool, held) * tunables.toolRepairPercent, 100))

/** [cost] for [player]'s next use of [tool]. */
internal fun GameState.toolCost(player: Player, cost: Cost, tool: Tool): Cost =
    tunables.withTool(cost, player.tool(tool))

/** One use of [tool]: its condition drops by [Tunables.toolWearPerUse], never below 0. */
internal fun Player.used(tool: Tool, t: Tunables): Player {
    if (t.toolWearPerUse == 0) return this
    val held = tool(tool)
    return copy(tools = tools + (tool to held.copy(condition = (held.condition - t.toolWearPerUse).coerceAtLeast(0))))
}

/** Repairs [tool] at the Hardware Store ([repairPrice], [MoneyFlow.REPAIRS]): back to 100, 10 minutes, no stamina. */
internal fun GameState.repairTool(actor: String, tool: Tool): Outcome {
    val player = player(actor)
    val held = player.tool(tool)
    val price = repairPrice(tool, held)
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> reject(Rejection.HardwareStoreClosed)

        tool == Tool.ROD && !player.holdsRod -> reject(Rejection.NoRod)

        held.condition >= HeldTool.MAX_CONDITION -> reject(Rejection.NothingToRepair(tool))

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            it.copy(cash = it.cash - price, tools = it.tools + (tool to held.copy(condition = HeldTool.MAX_CONDITION)))
                .flow(MoneyFlow.REPAIRS, -price)
        }
    }
}

/**
 * [Player]'s most stamina: [Balance.MAX_STAMINA], plus [Tunables.houseUpgrade1Stamina] with house upgrade 1 and
 * [HouseTunables.upgrade2Stamina] more with upgrade 2; while [Player.sick] [DramaTunables.sickStamina] less and while
 * [Player.scorched] [DramaTunables.scorchStamina] less (CTL-965), together never below [DramaTunables.sickStaminaFloor].
 */
fun Player.maxStamina(t: Tunables): Int {
    val normal = Balance.MAX_STAMINA + (if (houseUpgrade1) t.houseUpgrade1Stamina else 0) +
        if (houseUpgrade2) t.house.upgrade2Stamina else 0
    // A cold (CTL-956) and a scorched kitchen (CTL-965) take theirs off the most, never below the floor.
    val off = (if (sick != null) t.drama.sickStamina else 0) + if (scorched != null) t.drama.scorchStamina else 0
    return if (off > 0) (normal - off).coerceAtLeast(t.drama.sickStaminaFloor) else normal
}

/** How far [Player]'s house has grown on D-804's ladder: 0 the starter house, 1 and 2 after each upgrade. */
val Player.houseLevel: Int get() = if (houseUpgrade2) {
    2
} else if (houseUpgrade1) {
    1
} else {
    0
}

/**
 * What [player]'s property is worth today, for the land tax: the house ([Tunables.starterHouseValue], plus house
 * upgrade 1's and upgrade 2's prices), the stall display, the ice box, the door lock and the fire extinguisher
 * (CTL-965) at their price, each tool held at its tier's price and a vehicle at [VehicleTunables.valuePercent] of its
 * price (CTL-1001), after inflation. Plot leases and animals aren't
 * property.
 */
fun GameState.propertyValue(player: Player): Long = inflated(propertyBase(player))

/** [propertyValue] before inflation. */
private fun GameState.propertyBase(player: Player): Long {
    val t = tunables
    val house = t.starterHouseValue + (if (player.houseUpgrade1) t.houseUpgrade1Price else 0) +
        if (player.houseUpgrade2) t.house.upgrade2Price else 0
    val upgrades = listOf(Upgrade.STALL_DISPLAY, Upgrade.ICE_BOX, Upgrade.DOOR_LOCK, Upgrade.FIRE_EXTINGUISHER).filter {
        player.owns(it)
    }.sumOf { t.price(it) }
    // A rod counts only when held: everyone has a watering can and a hoe, not everyone fishes.
    val tools = Tool.entries.filter { it != Tool.ROD || player.holdsRod }.sumOf { t.toolPrice(it, player.tool(it)) }
    val vehicle = t.vehiclesValue(player)
    return house + upgrades + tools + vehicle
}

/**
 * [player]'s land tax for a season: [Tunables.landTaxPermille] of the [propertyValue], rounded half up; while costs rise
 * (CTL-1024, [risingCosts]) the value is × [GrowingPainsTunables.risingCostsPercent] before inflation.
 */
fun GameState.landTax(player: Player): Long =
    roundDiv(inflated(risenCost(propertyBase(player))) * tunables.landTaxPermille * ratePercent(Rate.LAND_TAX), 100_000)
