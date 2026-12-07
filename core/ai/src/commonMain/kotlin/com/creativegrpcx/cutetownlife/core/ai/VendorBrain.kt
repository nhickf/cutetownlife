package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Batch
import com.creativegrpcx.cutetownlife.core.sim.BoardBrainTunables
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.StallListing
import com.creativegrpcx.cutetownlife.core.sim.StallSales
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.contractsOf
import com.creativegrpcx.cutetownlife.core.sim.dailyDemand
import com.creativegrpcx.cutetownlife.core.sim.displayRoom
import com.creativegrpcx.cutetownlife.core.sim.fedDaysNeeded
import com.creativegrpcx.cutetownlife.core.sim.growDays
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm
import com.creativegrpcx.cutetownlife.core.sim.shelfExtraDays
import com.creativegrpcx.cutetownlife.core.sim.wholesaleBuyFactor
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice

/**
 * A vendor. At 05:00 it picks, within its cash, the goods and amounts the stall forecast says pay best, buys them
 * (from other players' sell orders on the marketplace board first, while they cost less, then at the wholesale
 * market), and has them on the stall at Fair by 06:00. When the forecast says a listing will be
 * (nearly) sold out by the afternoon, it also buys a reserve, and at 14:45 it checks the day's sales so far
 * ([StallSales.soldBy]) and puts the reserve out for the 15:00 wave if the morning listing really sold out. Morning and
 * reserve together stay within the day's display room ([displayRoom]). Leftovers count as worth
 * nothing in the plan, so it doesn't over-buy goods that spoil; what it still holds goes out first the next day.
 * A vendor whose day starts after the wholesale market closes, with nothing to list, works side jobs ([workShifts]).
 * Once the stall is stocked it posts buy orders for the next days' crops ([postBuyOrders], CTL-501); what the farmers
 * fill is in its inventory the next morning, where the plan counts it as held. Before it buys, it offers supply
 * contracts for the crops it sold most last week and renews those that delivered well ([offerContracts], CTL-511),
 * and for the meat and eggs it sold, as far as a butcher in the world would sign ([offerAnimalProducts], CTL-519).
 */
class VendorBrain(
    table: GameTable,
    playerId: String,
    style: Style = Style.CAREFUL,
    styleSeed: Int = 0,
    difficulty: Difficulty? = null,
) : Brain(table, playerId, style, styleSeed, difficulty) {
    constructor(seed: Int, start: GameState = GameState.newVendor(seed)) : this(Table(start), SOLO_PLAYER_ID)

    override val name = "Vendor"

    override fun planDay() {
        if (state.marketClosedByStorm) return // a super typhoon closes the market for the day
        offerContracts() // before the cash goes on today's stock
        val chosen = choose(player.cash - CASH_BUFFER)
        // A vendor that starts after the market closes and has nothing to list takes side jobs instead (CTL-412).
        if (chosen.isEmpty() && !Wholesale.isOpen(state.tunables, player.clock)) return workShifts()
        if (!player.stallDisplay) noteGain(DISPLAY, chosen.sumOf { displayGain(it) }.toDouble())
        chosen.forEach { plan ->
            if (plan.toBuy <= 0) return@forEach
            // Other players' sell orders first, while they cost less a unit than the wholesale quote (CTL-408).
            val quote = Wholesale.buyPrice(
                state.tunables,
                state.population,
                plan.itemId,
                state.wholesaleStock.getValue(plan.itemId),
                player.clock,
                state.wholesaleBuyFactor(plan.itemId),
            )
            val fromBoard = buyFromBoard(plan.itemId, plan.toBuy) { units, pesos -> pesos < quote * units }
            if (plan.toBuy > fromBoard) act(Action.BuyWholesale(plan.itemId, plan.toBuy - fromBoard))
        }
        chosen.forEach { act(Action.StockStall(it.itemId, it.morning, Tier.FAIR)) }
        noteListed(state.date.day, player.stall?.listings.orEmpty().map { it.itemId }.toSet())
        postBuyOrders()

        if (chosen.none { it.reserve > 0 } || player.clock >= RESTOCK_AT) return
        act(Action.Wait(RESTOCK_AT.minutes - player.clock.minutes)) // waiting at the stall isn't active time
        val soldOut = StallSales.soldBy(state, RESTOCK_AT)
            .filter { it.playerId == playerId && it.sold >= it.stocked * SOLD_OUT_SHARE }
            .map { it.itemId }
            .toSet()
        chosen.filter { it.reserve > 0 && it.itemId in soldOut }.forEach { plan ->
            val units = minOf(plan.reserve, player.inventory.count(plan.itemId))
            if (units > 0) act(Action.StockStall(plan.itemId, units, Tier.FAIR))
        }
    }

    /**
     * Buy orders for the next [Tunables.brainOrderDays] days (CTL-501, Design Review E4 choice b): for each good it
     * sold yesterday, that many units a day, less what it holds (today's reserve included), at the board's middle
     * price. Crops only with a farmer in the world, meat and eggs only while a butcher holds more of it than its
     * stall will sell ([butcherSurplus], CTL-508): they are the ones who fill them, and an order no one fills costs
     * its fee and holds its money for nothing.
     */
    private fun postBuyOrders() {
        val t = state.tunables
        val others = state.players.filter { it.id != playerId }
        fun filled(itemId: String): Boolean = when (Catalog.item(itemId).category) {
            ItemCategory.CROP -> others.any { it.role == Role.FARMER && it.canDeliver(itemId, t.brainOrderDays) }

            ItemCategory.ANIMAL_PRODUCT -> others.any {
                it.role == Role.BUTCHER && state.butcherSurplus(it.id, itemId) > 0
            }

            else -> false
        }
        // Crops by the best day of the last week (CTL-611): it lists two goods a day and turns them over, so yesterday
        // alone often says none of a crop it sells most days. Meat and eggs as before.
        val crops = week.flatMap { it.entries }.filter { Catalog.item(it.key).category == ItemCategory.CROP }
            .groupBy({ it.key }, { it.value }).mapValues { (_, sold) -> sold.max() }
        (player.soldYesterday + crops.mapValues { (itemId, best) -> maxOf(best, player.soldYesterday[itemId] ?: 0) })
            .filter { (itemId, sold) ->
                sold > 0 && itemId in Wholesale.goods(t) && filled(itemId)
            }.forEach { (itemId, sold) ->
                // What its supply contracts bring over those days is held already (CTL-511).
                val coming = contractIncoming(itemId, t.brainOrderDays)
                if (player.bedtime == null) {
                    postBuyOrder(itemId, need = sold * t.brainOrderDays, keep = CASH_BUFFER, held = coming)
                }
            }
    }

    /**
     * The afternoon run (CTL-883, [BoardBrainTunables.vendorAfternoonBoard]): after every player's day, once its
     * stall closes (the last buyer wave's end), the vendor fills other players' sell orders for the meat, eggs and fish it plans to list
     * tomorrow ([tomorrowsNeed]), cheapest first, while an order costs less a unit than tomorrow's wholesale quote
     * ([morningQuote]) and [CASH_BUFFER] stays in cash. Only units that keep past tonight change hands (the fill
     * rule, CTL-853), so all of them are there for tomorrow's stall. Tomorrow's 05:00 plan counts them as held and
     * buys only what is still missing. Off: nothing, as before.
     */
    override fun eveningErrand() {
        if (!state.tunables.boardBrains.vendorAfternoonBoard) return
        val need = tomorrowsNeed().filterValues { it > 0 }
        if (need.isEmpty()) return
        // After the stall closes: the last buyer wave's end.
        val closes = state.tunables.buyerWaves.maxOfOrNull { it.end } ?: player.clock
        if (player.clock < closes) act(Action.Wait(closes.minutes - player.clock.minutes))
        need.entries.sortedWith(compareBy({ -it.value }, { it.key })).forEach { (itemId, units) ->
            if (player.bedtime != null) return
            val quote = morningQuote(itemId)
            buyFromBoard(itemId, units, keep = CASH_BUFFER) { lot, pesos -> pesos < quote * lot }
        }
    }

    /**
     * What it plans to list tomorrow of each meat, egg and fish good (CTL-883): the best day of its last [WEEK] of
     * stall sales ([week]), less what it will hold tomorrow: the units in its bag and those left on its stall tonight
     * that keep past tonight, and tonight's contract deliveries.
     */
    internal fun tomorrowsNeed(): Map<String, Long> {
        val t = state.tunables
        val extra = player.shelfExtraDays(t)
        val sold = StallSales.soldByListing(state, playerId, Clock.DAY_END)
        val listings = player.stall?.listings.orEmpty()
        return week.flatMap { it.entries }
            .filter { (itemId, _) -> itemId in Wholesale.goods(t) && Catalog.item(itemId).category in AFTERNOON_GOODS }
            .groupBy({ it.key }, { it.value }).mapValues { (itemId, days) ->
                val inBag = player.inventory.keeping(itemId, state.date, extra)
                val onStall = listings.withIndex().filter { it.value.itemId == itemId }.sumOf { (i, listing) ->
                    val keeps = Inventory(mapOf(itemId to listing.batches)).keeping(itemId, state.date, extra)
                    minOf(keeps, (listing.batches.sumOf { it.quantity } - sold.getOrElse(i) { 0L }).coerceAtLeast(0))
                }
                (days.max() - inBag - onStall - contractIncoming(itemId, 1)).coerceAtLeast(0)
            }
    }

    /** What a unit of [itemId] would cost at the wholesale market tomorrow at 05:00, at its normal stock. */
    private fun morningQuote(itemId: String): Double {
        val t = state.tunables
        val normal = Wholesale.normalStock(t, state.population, itemId)
        return Wholesale.buyPrice(t, state.population, itemId, normal, Clock.at(5, 0), state.wholesaleBuyFactor(itemId))
    }

    /** What the stall sold of each good on each of the last [WEEK] days, oldest first ([noteSales]). */
    private val week = ArrayDeque<Map<String, Long>>()
    private var noted: Int = 0

    /** Remembers yesterday's stall sales, once a day. */
    private fun noteSales() {
        if (noted == state.date.day || state.date.day == 1) return
        noted = state.date.day
        noteSold(player.soldYesterday)
    }

    /** Remembers one day's stall [sold] per good as the newest of the [week]. */
    internal fun noteSold(sold: Map<String, Long>) {
        week.addLast(sold)
        while (week.size > WEEK) week.removeFirst()
    }

    /** The goods on its stall on each of the last days it listed: (day, item ids), oldest first ([noteListed]). */
    private val listings = ArrayDeque<Pair<Int, Set<String>>>()

    /** Remembers the goods [itemIds] it listed at its stall on [day] (CTL-848). */
    internal fun noteListed(day: Int, itemIds: Set<String>) {
        if (itemIds.isEmpty()) return
        listings.addLast(day to itemIds)
        while (listings.first().first < day - WEEK) listings.removeFirst()
    }

    /** The goods it listed at its stall on the last [WEEK] days, today's left out (CTL-848). */
    internal fun listedLastWeek(): Set<String> {
        val today = state.date.day
        return listings.filter { (day, _) -> day in today - WEEK until today }.flatMap { it.second }.toSet()
    }

    /**
     * Supply contracts (CTL-511, Design Review E4 choice a): it renews one ending tonight that delivered well
     * ([renewContracts]); then, with a week of sales remembered and a farmer in the world, it offers on the board
     * for each crop it sold last week, most sold first, [Tunables.vendorContractSharePercent] of its average day,
     * topped up when what it signed covers too little ([toOffer], CTL-518), starting when a farmer who plants it the
     * day it signs can deliver, plus [Tunables.brainContractSlackDays]. Only crops a farmer would grow for it in each
     * season it runs in ([offerNights]), and with a slot left for a part while an open offer can be split
     * ([offerSlots], CTL-516). CTL-848: it offers and renews only for goods it listed at its stall in the last [WEEK]
     * days ([listedLastWeek]); a good it no longer shows would spoil at home.
     */
    private fun offerContracts() {
        noteSales()
        if (state.tunables.brainContractDays <= 0) return
        val listed = listedLastWeek()
        renewContracts(keep = CASH_BUFFER, lead = ::lead) { it in listed }
        if (week.size < WEEK) return
        val weekSold = week.flatMap {
            it.entries
        }.groupBy({ it.key }, { it.value }).mapValues { (_, sold) -> sold.sum() }.filterKeys { it in listed }
        offerCrops(weekSold)
        offerAnimalProducts(weekSold)
    }

    /**
     * Days from signing to a contract's first night for [itemId], plus [Tunables.brainContractSlackDays]: a crop's
     * grow days (a farmer plants it that day); for eggs one night (laid tonight, delivered from tomorrow night); for
     * meat the days until a butcher's animal of that kind is ready, else a whole growing (CTL-519).
     */
    private fun lead(itemId: String): Int {
        val t = state.tunables
        val cycle = when {
            itemId == ItemIds.EGG -> 1

            isAnimalProduct(itemId) -> {
                val kind = if (itemId == ItemIds.PORK) AnimalKind.PIG else AnimalKind.CHICKEN
                state.players.filter { it.id != playerId && it.role == Role.BUTCHER }
                    .flatMap { it.animals }.filter { it.kind == kind }
                    .minOfOrNull { t.fedDaysNeeded(it) } ?: t.fedDaysNeeded(Animal(0, kind))
            }

            else -> t.growDays(Catalog.item(itemId), state.date.season, Role.FARMER)
        }
        return cycle + t.brainContractSlackDays
    }

    /**
     * Offers for the crops in [weekSold] (units sold over the last [WEEK] days), most sold first (CTL-518: each one,
     * not only the top one), while a farmer is in the world to grow them.
     */
    internal fun offerCrops(weekSold: Map<String, Long>) {
        val t = state.tunables
        if (state.players.none { it.id != playerId && it.role == Role.FARMER }) return
        weekSold.filterKeys { Catalog.item(it).category == ItemCategory.CROP && it in Wholesale.goods(t) }
            .entries.sortedWith(compareBy({ -it.value }, { it.key }))
            .forEach { (itemId, sold) ->
                val kg = toOffer(itemId, sold * t.vendorContractSharePercent / 100 / WEEK, lead(itemId))
                offerContract(itemId, kg, lead(itemId), keep = CASH_BUFFER)
            }
    }

    /**
     * Kg a night of [target] still to offer for [itemId] (CTL-518): all of it while it buys none of the crop on
     * contract; none while an offer for it is open; else the rest, once the signed contracts still delivering [lead]
     * nights on (when a new one would start) cover less than [Tunables.brainContractTopUpPercent] of [target]. So an
     * offer made while a crop's sales were still rising, small for the week behind it, no longer holds the crop to
     * that size until it ends.
     */
    internal fun toOffer(itemId: String, target: Long, lead: Int): Long {
        val crop = state.contractsOf(playerId, OrderSide.BUY).filter { it.itemId == itemId }
        if (crop.isEmpty()) return target
        if (crop.any { !it.signed }) return 0
        val covered = crop.filter { it.lastDay >= state.date.day + lead }.sumOf { it.kgPerDay }
        return if (covered * 100 < target * state.tunables.brainContractTopUpPercent) target - covered else 0
    }

    /**
     * Offers for the meat and eggs in [weekSold] (CTL-519), most sold first, sized as for crops ([toOffer]), while
     * the world has a butcher: at most what a butcher in it would sign ([butcherCanSign]; none, no offer), so no open
     * rest holds a contract slot for nights.
     */
    internal fun offerAnimalProducts(weekSold: Map<String, Long>) {
        val t = state.tunables
        val butchers = state.players.filter { it.id != playerId && it.role == Role.BUTCHER }
        if (butchers.isEmpty()) return
        weekSold.filterKeys { isAnimalProduct(it) && it in Wholesale.goods(t) }
            .entries.sortedWith(compareBy({ -it.value }, { it.key }))
            .forEach { (itemId, sold) ->
                val lead = lead(itemId)
                val target = toOffer(itemId, sold * t.vendorContractSharePercent / 100 / WEEK, lead)
                if (target < 1) return@forEach
                val price = state.wholesaleMidPrice(playerId, itemId)
                val nights = animalNights(itemId)
                val kg = butchers.maxOf { state.butcherCanSign(it.id, itemId, price, lead, nights, target) }
                offerContract(itemId, kg, lead, keep = CASH_BUFFER)
            }
    }

    /**
     * The nights a meat or egg contract runs (CTL-519): [Tunables.brainContractDays] for eggs, laid every night;
     * [Tunables.contractMinDays] for meat, which comes a batch at a time.
     */
    private fun animalNights(itemId: String): Int =
        if (itemId == ItemIds.EGG) state.tunables.brainContractDays else state.tunables.contractMinDays

    override fun contractSlots(): Int = offerSlots()

    override fun contractNights(itemId: String, kgPerDay: Long, price: Long, startsIn: Int): Int? =
        offerNights(itemId, kgPerDay, price, startsIn)

    /**
     * A slot for parts (CTL-516, choice g): one of [Tunables.maxContractsPerPlayer] stays free while one of its open
     * offers is big enough to split (at least 2 × [Tunables.contractMinPartKg] a night), so a farmer can sign a part.
     */
    internal fun offerSlots(): Int {
        val t = state.tunables
        val splittable = state.contractsOf(playerId, OrderSide.BUY).any {
            !it.signed && it.kgPerDay >= 2 * t.contractMinPartKg
        }
        return t.maxContractsPerPlayer - if (splittable) 1 else 0
    }

    /**
     * In season (CTL-516, choice e): the nights to offer [kgPerDay] of [itemId] a night at [price] for, starting
     * [startsIn] nights on. [Tunables.brainContractDays] when a farmer in the world would grow it at least as well a
     * plot-day as the best crop sold wholesale in each season those nights fall in ([contractPaysBetter], the test
     * farmers sign by); shortened to end on the first season's last night when only the next season fails, if that
     * leaves at least [Tunables.contractMinDays]; else null, no offer (until the season changes). The first night is
     * counted from the earliest day a farmer signs, tomorrow (CTL-882: brains sign the next morning, so an offer
     * shortened from today ran one night into the next season and was declined by construction).
     */
    internal fun offerNights(itemId: String, kgPerDay: Long, price: Long, startsIn: Int): Int? {
        val t = state.tunables
        val nights = t.brainContractDays
        if (isAnimalProduct(itemId)) {
            // Meat and eggs (CTL-519): only what a butcher in the world would sign, renewals too.
            val days = animalNights(itemId)
            return days.takeIf {
                state.players.any { butcher ->
                    butcher.id != playerId && butcher.role == Role.BUTCHER &&
                        state.butcherCanSign(butcher.id, itemId, price, startsIn, days, kgPerDay) >= kgPerDay
                }
            }
        }
        if (Catalog.item(itemId).crop == null) return nights
        val first = GameDate(state.date.day + 1 + startsIn)
        fun grown(season: Season) = state.players.any { farmer ->
            farmer.id != playerId && farmer.role == Role.FARMER && state.contractPaysBetter(
                itemId,
                kgPerDay,
                price,
                state.contractSupply(itemId, kgPerDay, season, farmer.role),
                season,
                farmer.role,
                farmer.level(Skill.FARMING),
            )
        }
        if (!grown(first.season)) return null
        val last = GameDate(first.day + nights - 1).season
        if (last == first.season || grown(last)) return nights
        return (GameDate.DAYS_PER_SEASON - first.dayOfSeason + 1).takeIf { it >= t.contractMinDays }
    }

    /** Today's plans within [budget]: the most profitable good, then the next, up to [Tunables.vendorGoodsPerDay]. */
    private fun choose(budget: Long): List<Plan> {
        val chosen = mutableListOf<Plan>()
        var left = budget
        repeat(state.tunables.vendorGoodsPerDay.coerceAtLeast(1)) {
            val best = (Wholesale.goods(state.tunables) - chosen.map { it.itemId }.toSet())
                .mapNotNull { plan(it, left) }
                .filter { it.profit > 0 }
                .maxByOrNull { it.profit } ?: return@repeat
            left -= best.cost
            chosen += best
        }
        return chosen
    }

    /** The stall display while the vendor has none, plus the ice box. */
    override fun purchaseOptions(): List<Purchase> =
        super.purchaseOptions() + if (player.stall != null && !player.stallDisplay) listOf(DISPLAY) else emptyList()

    /** What the display would add to [plan]'s forecast today: the same listings with and without it. */
    private fun displayGain(plan: Plan): Long = forecast(plan.itemId, plan.morning, plan.reserve, display = true) -
        forecast(plan.itemId, plan.morning, plan.reserve)

    /** More cash buys a bigger plan today: the forecast profit of [extraCash] more budget. */
    override fun extraDailyProfit(extraCash: Long): Long {
        if (state.marketClosedByStorm) return 0
        val budget = player.cash - CASH_BUFFER
        return choose(budget + extraCash).sumOf { it.profit } - choose(budget).sumOf { it.profit }
    }

    /**
     * One good's plan: [morning] units on the stall by 06:00, a [reserve] for the 14:45 restock, [toBuy] of them
     * bought now for [cost], and the profit the forecast expects.
     */
    private data class Plan(
        val itemId: String,
        val morning: Long,
        val reserve: Long,
        val toBuy: Long,
        val cost: Long,
        val profit: Long,
    )

    /** The most profitable plan for [itemId] that costs at most [budget], or null if none fits. */
    private fun plan(itemId: String, budget: Long): Plan? {
        val held = player.inventory.count(itemId)
        val stock = state.wholesaleStock.getValue(itemId)
        val demand = state.dailyDemand(itemId)

        // At the day's event prices ([wholesaleBuyFactor]); the plan leaves haggling out, as it always has.
        val factor = state.wholesaleBuyFactor(itemId)
        val quote = Wholesale.buyPrice(state.tunables, state.population, itemId, stock, player.clock, factor)

        // Tonight's contract deliveries restock it tomorrow (CTL-848): a reserve it buys and doesn't put out (the
        // morning listing didn't sell out by 14:45) would wait beside them, so it buys a reserve only past them; held
        // units still go out first.
        val tonight = contractIncoming(itemId, 1)

        fun candidate(morning: Long, wanted: Long): Plan? {
            val spareHeld = (held - morning).coerceAtLeast(0)
            val reserveBought = (wanted - spareHeld - tonight).coerceAtLeast(0)
            val reserve = minOf(wanted, spareHeld + reserveBought)
            val toBuy = (morning - held).coerceAtLeast(0) + reserveBought
            // Other players' cheaper sell orders on the board first (CTL-408), the rest at the wholesale market.
            val (fromBoard, boardCost) = boardOffer(itemId, toBuy, quote)
            val rest = toBuy - fromBoard
            if (rest > stock) return null
            // A vendor that starts after the market closes sells only what it holds (CTL-319's clock-skew).
            if (rest > 0 && !Wholesale.isOpen(state.tunables, player.clock)) return null
            val cost = boardCost + if (rest == 0L) {
                0L
            } else {
                Wholesale.buyTotal(state.tunables, state.population, itemId, stock, rest, player.clock, 0, factor)
            }
            if (cost > budget) return null
            return Plan(itemId, morning, reserve, toBuy, cost, forecast(itemId, morning, reserve) - cost)
        }

        // The stall shows at most the day's display room of each good (Design Review B2), morning and reserve together.
        val room = state.displayRoom(playerId, itemId)
        val canRestock = RESTOCK_AT.minutes + state.tunables.stallSetupCost.minutes <= dayEnds.minutes
        return steps(minOf(demand * 2, room)).flatMap { morning ->
            val left = room - morning
            val reserves = if (canRestock && left > 0 && soldOutByThree(itemId, morning)) {
                listOf(0L) + steps(minOf(demand, left))
            } else {
                listOf(0L)
            }
            reserves.mapNotNull { candidate(morning, it) }
        }.maxByOrNull { it.profit }
    }

    /** STEP, 2 × STEP, … up to [most], and [most] itself: the amounts a plan tries. */
    private fun steps(most: Long): List<Long> = ((STEP..most step STEP).toList() + most).filter { it > 0 }.distinct()

    /** Whether [morning] units listed at 06:00 would be (nearly) gone by 14:45 today. */
    private fun soldOutByThree(itemId: String, morning: Long): Boolean {
        val sale = StallSales.soldBy(trial(listOfNotNull(listing(itemId, morning, Clock.at(6, 0)))), RESTOCK_AT)
        return sale.single().sold >= morning * SOLD_OUT_SHARE
    }

    /**
     * Income less tax if [morning] units of [itemId] were on the stall at Fair from 06:00 and [reserve] more from
     * the end of the 14:45 restock (on display for the 15:00 wave).
     */
    private fun forecast(itemId: String, morning: Long, reserve: Long, display: Boolean = player.stallDisplay): Long {
        val listings = listOfNotNull(
            listing(itemId, morning, Clock.at(6, 0)),
            listing(itemId, reserve, RESTOCK_AT + state.tunables.stallSetupCost.minutes),
        )
        if (listings.isEmpty()) return 0
        return StallSales.resolve(trial(listings, display)).sales.sumOf { it.income - it.tax }
    }

    /** The day with only these [listings] on the stall, without haggles: their rolls are the day's, not foreseen. */
    private fun trial(listings: List<StallListing>, display: Boolean = player.stallDisplay): GameState = state.copy(
        players = listOf(player.copy(stall = Stall(listings), stallDisplay = display)),
        tunables = state.tunables.copy(haggling = state.tunables.haggling.copy(chancePercent = 0)),
    )

    private fun listing(itemId: String, units: Long, from: Clock): StallListing? =
        if (units > 0) StallListing(itemId, listOf(Batch(units, state.date)), Tier.FAIR, from) else null

    /**
     * Whether this farmer can fill a buy order for crop [itemId] within [days] (CTL-611): it holds some, or a plot of
     * it is ready or ready within [days].
     */
    private fun Player.canDeliver(itemId: String, days: Int): Boolean = inventory.count(itemId) > 0 ||
        plots.any { plot ->
            when (plot) {
                is Plot.Ready -> plot.cropId == itemId
                is Plot.Growing -> plot.cropId == itemId && plot.daysNeeded - plot.daysGrown <= days
                Plot.Empty -> false
            }
        }

    private companion object {
        val DISPLAY = Purchase.Store(Upgrade.STALL_DISPLAY)

        /**
         * When the vendor checks the day's sales and restocks: 14:45, so the reserve is on display when the 15:00
         * wave starts and counts toward what the NPC vendors leave it (Design Review B2: they top up at a wave's start).
         */
        val RESTOCK_AT: Clock = Clock.at(14, 45)

        /**
         * A listing counts as sold out at the restock once this share is gone: buyers split by remaining stock, so
         * the last units of a stall go slowly and an exact sell-out by then almost never happens.
         */
        const val SOLD_OUT_SHARE = 0.9

        /** Cash kept back for the night's rent. */
        const val CASH_BUFFER = 200L

        const val STEP = 5L

        /** Days of stall sales a contract offer looks back on ("last week"). */
        const val WEEK = 7

        /** The goods the afternoon run buys: those that come in after the 05:00 buy (CTL-883). */
        val AFTERNOON_GOODS = setOf(ItemCategory.ANIMAL_PRODUCT, ItemCategory.FISH)
    }
}
