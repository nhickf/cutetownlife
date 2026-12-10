package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Cost
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MiningFind
import com.creativegrpcx.cutetownlife.core.sim.MiningTunables
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.blacksmithOpen
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.caveFloor
import com.creativegrpcx.cutetownlife.core.sim.deliveryPrice
import com.creativegrpcx.cutetownlife.core.sim.findPercent
import com.creativegrpcx.cutetownlife.core.sim.hardwareStoreOpen
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.junkshopOpen
import com.creativegrpcx.cutetownlife.core.sim.shopPrice
import com.creativegrpcx.cutetownlife.core.sim.swingCost

/**
 * The miner sub-role (CTL-704, Design Reviews F2, M12), a layer on a farmer's or a worker's brain ([Brain.miner]):
 * after its role's plan, with the stamina left. Without the quarry pass it notes what a trip would earn a day
 * ([estimate]); the [PurchaseRule] buys the pass on that ([Purchase.QuarryPass]). With it, on a day a trip earns more
 * than its fares ([mine]): it sells what it holds, goes to the quarry by jeep or on foot (whichever earns more an
 * hour), dives the cave from the deepest elevator toward its best floor ([targetFloor]), mines the open quarry's nodes
 * when the cave is closed or its floor runs out, comes back in time, has full loads of quarry storage delivered and
 * sells again. A cave-in warning: a careful miner steps back (and mines the nodes); one that [keepsSwinging] (the
 * greedy style) keeps swinging. It never buys the backpack or safety gear. Every find has a buyer
 * (CTL-803: clay at the Hardware Store, silver ore and gems at the junkshop's 60%), coal only through smelting, and
 * only the ore the junkshop also buys is smelted.
 */
internal class Miner(
    private val playerId: String,
    private val keepsSwinging: Boolean,
    private val game: () -> GameState,
    private val dayEnds: () -> Clock,
    private val act: (Action) -> Unit,
) {
    private val state: GameState get() = game()
    private val player: Player get() = state.players.first { it.id == playerId }
    private val t: Tunables get() = state.tunables
    private val m: MiningTunables get() = state.tunables.mining

    /** One trip as planned: on foot or by jeep, the swings the stamina allows, its profit and its minutes. */
    class Trip(val walk: Boolean, val swings: Int, val profit: Double, val minutes: Int)

    /**
     * What one unit of [itemId] brings: the best of the Village Fund's price (while the fund has money), the shops'
     * and, for ore the junkshop buys, its share of a bar after the smelting fee; 0 for a good no one buys.
     */
    fun unitValue(itemId: String): Double {
        val shop = if (itemId in m.hardwareBuys || itemId in m.junkshopBuys) t.shopPrice(itemId) else 0.0
        val fund = if (state.villageFund > 0) m.fundPricePerKg[itemId]?.toDouble() ?: 0.0 else 0.0
        return maxOf(shop, fund, smeltValue(itemId) ?: 0.0)
    }

    /** One ore's share of its bar at the Hardware Store less the smelting fee, or null when it isn't smelted. */
    private fun smeltValue(oreId: String): Double? {
        val bar = m.bars[oreId] ?: return null
        if (oreId !in m.junkshopBuys || bar !in m.hardwareBuys) return null
        return (t.shopPrice(bar) - state.inflated(m.smeltPrice)) / m.smeltOre
    }

    /**
     * What a swing at [finds] on [floor] (0: the open quarry) brings on average, [MiningTunables.findPercent] included
     * (the drop multiplier, and the deep floors' own, CTL-839).
     */
    private fun swingValue(finds: List<MiningFind>, floor: Int): Double {
        val total = finds.sumOf { it.weight }.toDouble()
        return finds.sumOf { it.weight / total * (it.min + it.max) / 2.0 * unitValue(it.itemId) } *
            m.findPercent(floor) / 100.0
    }

    private fun nodeValue(): Double = swingValue(m.nodeFinds, 0)

    private fun rockValue(floor: Int): Double = swingValue(m.floorBands.last { it.fromFloor <= floor }.finds, floor)

    private fun perStamina(floor: Int): Double = rockValue(floor) / t.swingCost(floor).stamina

    /** The deepest floor the brain goes to: the cave's bottom, at most [MiningTunables.brainMaxFloor] (CTL-962). */
    private val deepest: Int get() = minOf(m.floors, m.brainMaxFloor)

    /** The floor whose rocks bring most a point of stamina, the shallowest of equals. */
    fun targetFloor(): Int = (1..deepest).maxBy { perStamina(it) }

    /** Where it enters the cave: the deepest elevator floor on the way to [targetFloor], else floor 1. */
    fun entryFloor(): Int {
        val target = targetFloor()
        val elevators = (m.elevatorEvery..player.mining.elevator step m.elevatorEvery).filter { it <= target }
        return elevators.maxOrNull() ?: 1
    }

    /** Down the ladder: on the way to [targetFloor], or when the next floor brings as much a point of stamina. */
    private fun wantsDeeper(floor: Int): Boolean =
        floor < deepest && (floor < targetFloor() || perStamina(floor + 1) >= perStamina(floor))

    private fun caveOpen(): Boolean =
        state.stormToday?.strength.let { it != StormStrength.TYPHOON && it != StormStrength.SUPER_TYPHOON }

    /** The last minute an action may end at today: the style's bedtime, short of 02:00. */
    private val limit: Int get() = minOf(dayEnds().minutes, Clock.DAY_END.minutes - 1)

    /**
     * Today's best trip from now (or [from], minutes of the day) with the stamina left (or [stamina]), or null when
     * none earns anything: each swing at the better of the open quarry and the cave's entry floor, by jeep (fares both
     * ways) or on foot, whichever earns more an hour, as long as it is back by [limit].
     */
    fun bestTrip(stamina: Int = player.stamina, from: Int = player.clock.minutes): Trip? {
        if (TownProject.QUARRY_ROAD !in state.projects || player.mining.injured) return null
        val swing = t.swingCost(0)
        val swings = ((stamina - KEEP_STAMINA) / swing.stamina).coerceAtLeast(0)
        if (swings == 0) return null
        val perSwing = maxOf(nodeValue(), if (caveOpen()) rockValue(entryFloor()) else 0.0)
        val work = swings * swing.minutes + CAVE_MOVES * m.caveMoveCost.minutes + ERRANDS * t.errandCost.minutes
        val fare = state.inflated(m.tripFare)
        val trips = listOf(
            Trip(walk = true, swings, swings * perSwing, 2 * m.walkMinutes + work),
            Trip(walk = false, swings, swings * perSwing - 2 * fare, 2 * m.tripMinutes + work)
                .takeIf { player.cash >= 2 * fare },
        ).filterNotNull().filter { it.profit > 0 && from + it.minutes <= limit }
        return trips.maxByOrNull { it.profit / it.minutes }
    }

    /** What a trip today would earn, for the quarry pass's payback (0 before the road is built). */
    fun estimate(): Double = bestTrip()?.profit ?: 0.0

    /**
     * Whether a side job's shift at [at] (its [cost], paid [pay] at night) costs today's trip more than it pays (the
     * PO's review of #181: a worker with the pass mines with the stamina a shift would take): the trip from now with
     * every point of stamina, against the trip after the shift with what it leaves.
     */
    fun ratherMine(at: Clock, cost: Cost, pay: Long): Boolean {
        if (!player.mining.pass) return false
        val now = bestTrip()?.profit ?: return false
        val after = bestTrip(player.stamina - cost.stamina, at.minutes + cost.minutes)?.profit ?: 0.0
        return now - after > pay
    }

    /** Today's mining, when it holds the pass and a trip pays. */
    fun mine() {
        if (!player.mining.pass || player.bedtime != null) return
        sell()
        val trip = bestTrip() ?: return
        val back = if (trip.walk) m.walkMinutes else m.tripMinutes
        act(Action.GoToQuarry(trip.walk))
        if (!player.mining.atQuarry) return
        if (caveOpen()) cave(back)
        nodes(back)
        if (player.mining.atQuarry) {
            val walk = trip.walk || player.cash < state.inflated(m.tripFare)
            act(Action.LeaveQuarry(walk))
        }
        deliver()
        sell()
    }

    /** Whether [cost] fits now with [moves] cave moves and the way [back] after it. */
    private fun fits(cost: Cost, back: Int, moves: Int = 0): Boolean = player.stamina - cost.stamina >= KEEP_STAMINA &&
        player.clock.minutes + cost.minutes + moves * m.caveMoveCost.minutes + back <= limit

    /** [action] through the table; false when it changed nothing (refused), so no loop runs forever. */
    private fun moved(action: Action): Boolean {
        val before = player
        act(action)
        return player != before
    }

    /** Down the cave from [entryFloor], rock by rock, the ladder whenever it [wantsDeeper], until the floor or the day runs out. */
    private fun cave(back: Int) {
        if (!fits(m.caveMoveCost, back, moves = 1) || !moved(Action.EnterCave(entryFloor()))) return
        while (player.bedtime == null) {
            val floor = player.mining.floor ?: return
            if (player.mining.warning) {
                if (!answer(floor, back)) return
                continue
            }
            val broken = player.mining.rocksBroken[floor] ?: 0
            val rocks = state.caveFloor(playerId, floor)
            val ladder = rocks.take(broken).any { it.ladder }
            val step = when {
                ladder && wantsDeeper(floor) && fits(m.caveMoveCost, back, moves = 1) -> Action.DescendLadder
                broken < rocks.size && fits(t.swingCost(floor), back, moves = 1) -> Action.MineRock
                else -> Action.LeaveCave
            }
            if (!moved(step) || step == Action.LeaveCave) return
        }
    }

    /**
     * A cave-in warning on [floor]: keep swinging when it [keepsSwinging] and the swing fits, else step back. False
     * when nothing changed.
     */
    private fun answer(floor: Int, back: Int): Boolean {
        val rocksLeft = (player.mining.rocksBroken[floor] ?: 0) < state.caveFloor(playerId, floor).size
        val swing = keepsSwinging && rocksLeft && fits(t.swingCost(floor), back, moves = 1)
        return moved(if (swing) Action.KeepSwinging else Action.StepBack)
    }

    /** The open quarry's nodes left today, while the stamina and the day allow. */
    private fun nodes(back: Int) {
        while (player.bedtime == null && player.mining.atQuarry && player.mining.floor == null &&
            player.mining.nodesToday < m.nodesPerDay && fits(t.swingCost(0), back)
        ) {
            if (!moved(Action.MineNode)) return
        }
    }

    /** Quarry storage comes home by delivery once it is a full load ([MiningTunables.deliveryKg]) worth its price. */
    private fun deliver() {
        val storage = player.mining.storage
        val kg = storage.entries.sumOf { (id, units) -> units * Catalog.item(id).weightKg }
        val worth = storage.entries.sumOf { (id, units) -> units * unitValue(id) }
        val price = state.deliveryPrice(player)
        if (kg >= m.deliveryKg && worth > price && player.cash >= price && errandFits()) {
            act(Action.DeliverQuarryStorage)
        }
    }

    private fun errandFits(): Boolean =
        player.bedtime == null && !player.mining.atQuarry && player.clock.minutes + t.errandCost.minutes <= limit

    /**
     * Sells what it mined where it is open: stone and gravel to the Village Fund as far as the fund pays (it pays more
     * than the Hardware Store), the rest to the store; ore smelted when a bar pays more and there is coal, else to the
     * junkshop; bars to the Hardware Store. What stays shut today waits for another day.
     */
    private fun sell() {
        m.fundPricePerKg.forEach { (itemId, perKg) ->
            val held = player.inventory.count(itemId)
            val fundKg = minOf(held, state.villageFund / perKg)
            val shop = if (itemId in m.hardwareBuys) t.shopPrice(itemId) else 0.0
            if (fundKg > 0 && perKg >= shop && errandFits()) act(Action.SellToFund(itemId, fundKg))
        }
        m.junkshopBuys.forEach { ore ->
            val smelts = (smeltValue(ore) ?: 0.0) > t.shopPrice(ore) && player.inventory.count(ItemIds.COAL) > 0
            if (smelts) {
                val bars = minOf(
                    player.inventory.count(ore) / m.smeltOre,
                    player.inventory.count(ItemIds.COAL) / m.smeltCoalKg,
                    player.cash / state.inflated(m.smeltPrice).coerceAtLeast(1),
                )
                if (bars > 0 && t.blacksmithOpen(player.clock) && errandFits()) act(Action.Smelt(ore, bars))
            } else {
                val held = player.inventory.count(ore)
                if (held > 0 && t.junkshopOpen(player.clock) && errandFits()) act(Action.SellToJunkshop(ore, held))
            }
        }
        m.hardwareBuys.forEach { itemId ->
            val held = player.inventory.count(itemId)
            if (held > 0 && t.hardwareStoreOpen(player.clock) && errandFits()) act(Action.SellToHardware(itemId, held))
        }
    }

    private companion object {
        /** Stamina kept back: a swing that ends at 0 passes out. */
        const val KEEP_STAMINA = 1

        /** Cave moves a trip plans for (in, down, out) and errands (selling, delivery). */
        const val CAVE_MOVES = 3
        const val ERRANDS = 2
    }
}
