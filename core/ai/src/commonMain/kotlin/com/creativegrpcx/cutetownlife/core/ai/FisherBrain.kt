package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.CastTiming
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.FishingTunables
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.biteChancePercent
import com.creativegrpcx.cutetownlife.core.sim.castCost
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.cooperativeOpen
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm
import com.creativegrpcx.cutetownlife.core.sim.maxStamina
import com.creativegrpcx.cutetownlife.core.sim.owns
import com.creativegrpcx.cutetownlife.core.sim.salesBlocked
import com.creativegrpcx.cutetownlife.core.sim.spotRefusal
import com.creativegrpcx.cutetownlife.core.sim.tool

/**
 * A fisher (Design Review F1, CTL-702). Each morning it collects its crab traps and sells what it holds from before
 * today (fish keep 2 days, so yesterday's catch goes now); then it casts at the spot that pays most a bite among those
 * open to it ([bestSpot]: the pond from day 1, the river from Fishing 2, the coast once the pier is built) until the
 * wholesale market is about to close ([SELL_MARGIN_MINUTES]), sells that morning's catch, buys bait when a bite's
 * value gained pays for it ([baitPays]), sets its traps in the river and casts again until its stamina is spent; the
 * afternoon's catch is sold the next morning. Every cast is [CastTiming.Auto] (normal quality: a bot has no mini-game).
 *
 * Selling ([sell]): other players' buy orders first while they pay more than the wholesale market; then its stall at
 * Fair, as much as it can show, on a day that pays the stall's rent ([stallPays], the butcher's rule: a fisher starts
 * without a stall and takes one then, and gives it up when it stands empty); the rest of today's normal-quality fish
 * go on the board up to what the vendors sell of them ([postToBoard], for a day), only the units a vendor could still
 * fill tomorrow morning (CTL-882: they keep past tomorrow's night; today's 2-day fish don't, so none go up), and what is
 * left is sold wholesale.
 *
 * Purchases go through the shared [PurchaseRule] with its reserve: the tier 2 rod (more bites a day) and, from
 * Fishing [FishingTunables.trapLevel], crab traps up to [FishingTunables.maxTraps]; bait only with the reserve left.
 */
class FisherBrain(
    table: GameTable,
    playerId: String,
    style: Style = Style.CAREFUL,
    styleSeed: Int = 0,
    difficulty: Difficulty? = null,
) : Brain(table, playerId, style, styleSeed, difficulty) {
    constructor(seed: Int, start: GameState = GameState.newFisher(seed)) : this(Table(start), SOLO_PLAYER_ID)

    override val name = "Fisher"

    /** Casts made on the last day played: what a batch of bait is sized by. */
    private var castsADay = 0

    override fun planDay() {
        if (player.fishing.trapGrams > 0) act(Action.CollectTraps)
        sell()
        val t = state.tunables
        fish(until = Clock(t.wholesaleCloses.minutes - SELL_MARGIN_MINUTES), keep = errandStamina())
        sell()
        buyBait()
        repeat(player.fishing.traps - player.fishing.trapsSet) { act(Action.SetTrap) }
        fish(until = dayEnds, keep = 0)
        castsADay = player.fishing.castsToday
    }

    /**
     * Casts at the [bestSpot] (with bait when it [baitPays] and the bag holds some) while a cast ends by [until] and
     * leaves more than [keep] stamina (never 0: that passes out); stops at the first refusal.
     */
    private fun fish(until: Clock, keep: Int) {
        while (player.bedtime == null) {
            val cost = state.tunables.castCost(player)
            if (cost.stamina + keep >= player.stamina || player.clock.minutes + cost.minutes > until.minutes) return
            val spot = bestSpot() ?: return
            val bait = player.inventory.count(ItemIds.BAIT) > 0 && baitPays(spot)
            val refused = rejections.size
            act(Action.Cast(spot, CastTiming.Auto, bait))
            if (rejections.size > refused) return
        }
    }

    /**
     * The stamina the morning's casting keeps back for the errands after it: a stall listing or a trade for each kind
     * of fish it may land ([SOLD_KINDS]) and setting its traps.
     */
    private fun errandStamina(): Int {
        val t = state.tunables
        val trade = maxOf(t.stallSetupCost.stamina, t.wholesaleTradeCost.stamina)
        return SOLD_KINDS * trade + (player.fishing.traps - player.fishing.trapsSet) * t.fishing.trapCost.stamina
    }

    /** The open spot (deep sea aside: it needs a trip) whose bite is worth most now ([biteValue]), or null. */
    private fun bestSpot(): FishingSpot? = FishingSpot.entries.filter { it != FishingSpot.DEEP_SEA }
        .filter { state.spotRefusal(player, it) == null }.maxByOrNull { biteValue(it) }

    /**
     * What a bite at [spot] is worth now at the wholesale market: each catch row open to the player (its level and
     * the night hours) by its weight, the fisher's perk on rare rows, at the middle of its range as landed
     * ([FishingTunables.fishKgPercent]).
     */
    private fun biteValue(spot: FishingSpot): Double {
        val f = state.tunables.fishing
        val level = player.level(Skill.FISHING)
        val rows = f.spots.getValue(spot).catches.filter {
            level >= it.fromLevel && (it.nightFrom == null || player.clock >= it.nightFrom!!)
        }
        val perk = if (player.role == Role.FISHER) f.rarePerkPercent else 0
        val weights = rows.map { it.weightPercent + if (it.rare) perk else 0 }
        if (weights.sum() <= 0) return 0.0
        return rows.zip(weights).sumOf { (row, weight) ->
            val units = if (Catalog.item(row.itemId).unit == ItemUnit.PIECE) {
                1.0
            } else {
                (row.minGrams + row.maxGrams) / 2.0 * f.fishKgPercent / 100 / GRAMS_PER_KG
            }
            weight * units * wholesaleSellQuote(row.itemId)
        } / weights.sum()
    }

    /** Whether bait pays at [spot]: the bites it adds are worth more than a piece costs. */
    private fun baitPays(spot: FishingSpot): Boolean {
        val f = state.tunables.fishing
        return f.baitBitePercent / 100.0 * biteValue(spot) > state.inflated(f.baitPrice)
    }

    /**
     * Bait for [BAIT_DAYS] days of casts (as many as the last day's, or what a full day's stamina casts) when it pays
     * at the [bestSpot] and the bag holds less than a day's, at the cooperative in its hours, with the [reserve] kept.
     */
    private fun buyBait() {
        val t = state.tunables
        val spot = bestSpot() ?: return
        if (!baitPays(spot) || !t.cooperativeOpen(player.clock)) return
        val perDay = castsADay.takeIf { it > 0 }?.toLong()
            ?: (player.maxStamina(t) / t.fishing.castCost.stamina).toLong()
        val held = player.inventory.count(ItemIds.BAIT)
        if (held >= perDay) return
        val price = state.inflated(t.fishing.baitPrice)
        val count = minOf(perDay * BAIT_DAYS - held, ((player.cash - reserve()) / price).coerceAtLeast(0))
        if (count > 0) act(Action.BuyBait(count))
    }

    /**
     * Sells the fish it holds: other players' buy orders first while they pay more than the wholesale market; then
     * its stall at Fair, as much as the stall can show today, when what it would show earns more after tax than the
     * night's rent ([stallPays], the butcher's rule, CTL-509; a fisher starts without one and takes one then); the
     * rest from before today wholesale (it spoils tonight), today's normal-quality fish on the board for a day up to
     * what the vendors sell of them, and what is left wholesale. A super typhoon closes the market: only the board and
     * buy orders take fish then.
     */
    private fun sell() {
        val t = state.tunables
        val open = !state.marketClosedByStorm
        val stall = open && stallPays()
        fishHeld().forEach { itemId ->
            if (player.bedtime != null || state.salesBlocked(playerId, itemId)) return@forEach
            val filled = sellToBuyOrders(itemId) { price -> price > wholesaleSellQuote(itemId) }
            val shown = if (stall) minOf(player.inventory.count(itemId), state.stallRoom(playerId, itemId)) else 0L
            if (shown > 0) act(Action.StockStall(itemId, shown, Tier.FAIR))
            if (player.inventory.count(itemId) == 0L) return@forEach
            val wholesale = open && Wholesale.isOpen(t, player.clock)
            val older = player.inventory.batches[itemId].orEmpty().filter { it.acquiredOn != state.date }
                .sumOf { it.quantity }
            if (wholesale && older > 0) act(Action.SellWholesale(itemId, older))
            // CTL-882: vendors fill board orders at their 05:00 plan, so only fish that still keeps past tomorrow's
            // night would change hands; today's catch (2 days' shelf) spoils then, and a post would pay the fee for
            // nothing. CTL-883: with the vendors' afternoon run they fill it this evening, so what keeps past tonight.
            val afternoon = t.boardBrains.vendorAfternoonBoard
            postToBoard(itemId, supplied = filled, fillOn = GameDate(state.date.day + if (afternoon) 0 else 1))
            val left = player.inventory.count(itemId)
            if (wholesale && left > 0) act(Action.SellWholesale(itemId, left))
        }
    }

    /** The fish in the bag: the goods the markets trade. */
    private fun fishHeld(): List<String> = player.inventory.batches.keys.filter {
        it in Wholesale.goods(state.tunables)
    }

    /**
     * Whether its stall pays today: what it would show of the fish it holds ([stallRoom]) earns more after sales tax
     * at the day's reference price than the night's [Tunables.stallRent] ([stallEarnings], as the butcher's,
     * CTL-509). Listings already up count as paying (the rent is due tonight anyway).
     */
    private fun stallPays(): Boolean {
        if (player.stall?.listings?.isNotEmpty() == true) return true
        val shown = fishHeld().filter { !state.salesBlocked(playerId, it) }
            .associateWith { minOf(player.inventory.count(it), state.stallRoom(playerId, it)) }
        return state.stallEarnings(shown) > state.tunables.stallRent
    }

    /** The tier 2 rod until it has one, crab traps from Fishing 5 up to the most allowed, plus the ice box. */
    override fun purchaseOptions(): List<Purchase> {
        val f = state.tunables.fishing
        val rod = Purchase.Store(Upgrade.ROD_2).takeIf { !player.owns(Upgrade.ROD_2) }
        val trap = Purchase.Trap.takeIf {
            player.level(Skill.FISHING) >= f.trapLevel && player.fishing.traps < f.maxTraps &&
                player.fishing.smallBangka
        }
        return super.purchaseOptions() + listOfNotNull(rod, trap)
    }

    /**
     * The rod's extra profit a day: the bites its tier adds on a day's casts at today's best spot; a trap's: its
     * chance of a crab, at the middle of the crab's range as landed, at the wholesale market.
     */
    override fun expectedGain(purchase: Purchase): Double {
        val f = state.tunables.fishing
        return when (purchase) {
            Purchase.Store(Upgrade.ROD_2) -> {
                val spot = bestSpot() ?: return 0.0
                val tiers = f.biteChanceByTier
                val now = state.tunables.biteChancePercent(player, bait = false)
                val more = (tiers.getOrElse(player.tool(Tool.ROD).tier) { now } - now).coerceAtLeast(0)
                castsADay * more / 100.0 * biteValue(spot)
            }

            Purchase.Trap -> {
                val kg = (f.trapCrabMinGrams + f.trapCrabMaxGrams) / 2.0 * f.fishKgPercent / 100 / GRAMS_PER_KG
                f.trapCrabPercent / 100.0 * kg * wholesaleSellQuote(ItemIds.CRAB)
            }

            else -> super.expectedGain(purchase)
        }
    }

    private companion object {
        /** Minutes before the wholesale market closes that the morning's casting stops, to sell the catch. */
        const val SELL_MARGIN_MINUTES = 20

        /** Kinds of fish a morning's casting may land (the river's two, a crab): trades kept stamina for. */
        const val SOLD_KINDS = 3

        /** Days of casts a batch of bait covers. */
        const val BAIT_DAYS = 7L

        const val GRAMS_PER_KG = 1_000.0
    }
}
