package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Item
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.boardOrders
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.contractFee
import com.creativegrpcx.cutetownlife.core.sim.contractsOf
import com.creativegrpcx.cutetownlife.core.sim.cooperativeOpen
import com.creativegrpcx.cutetownlife.core.sim.earlyHarvestMinGrowth
import com.creativegrpcx.cutetownlife.core.sim.eventsAhead
import com.creativegrpcx.cutetownlife.core.sim.eventsToday
import com.creativegrpcx.cutetownlife.core.sim.growDays
import com.creativegrpcx.cutetownlife.core.sim.insurancePremium
import com.creativegrpcx.cutetownlife.core.sim.insuranceRefusal
import com.creativegrpcx.cutetownlife.core.sim.insuredOn
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm
import com.creativegrpcx.cutetownlife.core.sim.plotCap
import com.creativegrpcx.cutetownlife.core.sim.seedPrice
import com.creativegrpcx.cutetownlife.core.sim.shelfExtraDays
import com.creativegrpcx.cutetownlife.core.sim.stormWarnings
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import com.creativegrpcx.cutetownlife.core.sim.yieldUnits

/**
 * A farmer with the starting 4 plots. Every morning it harvests what is ready, sells the whole harvest at the
 * wholesale market (before 08:00, so no late hours), replants empty plots with the best crop for the season and
 * waters every plot the rain hasn't. When a typhoon or super typhoon is announced for tomorrow, a careful or greedy
 * farmer first harvests early every crop far enough along (Design Review B8). Economy events (Design Review E3): in
 * its one rule: while a conflict overseas is announced or running it plants rice on half its empty plots (rounded
 * up), when it may plant rice and rice planted today is ready by the conflict's last day (CTL-845). The
 * marketplace board (Design Review E4, CTL-408): part of today's harvest goes up as a sell order at the middle of the
 * wholesale quotes ([wholesaleMidPrice]) for [Tunables.brainOrderDays] days, as much as the vendors sold of it
 * yesterday ([sellHarvest]); what comes back unsold is sold wholesale the next morning.
 * With [Tunables.brainOrderDays] 0 it posts nothing (CTL-409: the board switched off for a run). Before any of that
 * it fills the vendors' and butchers' buy orders (CTL-501), which pay the board's middle price. Supply contracts
 * (CTL-511): after the harvest it signs the offers it can grow for ([acceptContracts]), plants their crops first
 * ([contractCrops]) and keeps their kg until its next harvest back from the market ([contractKeep]).
 */
class FarmerBrain(
    table: GameTable,
    playerId: String,
    style: Style = Style.CAREFUL,
    styleSeed: Int = 0,
    difficulty: Difficulty? = null,
) : Brain(table, playerId, style, styleSeed, difficulty) {
    constructor(seed: Int) : this(Table(GameState.newFarmer(seed)), SOLO_PLAYER_ID)

    override val name = "Farmer"

    override fun planDay() {
        noteYesterdaysPlotProfit()
        player.plots.forEachIndexed { i, plot -> if (plot is Plot.Ready) act(Action.Harvest(i)) }
        if (typhoonTomorrow() && (style == Style.CAREFUL || style == Style.GREEDY)) {
            // The engine's floor: 25% before a super typhoon, 50% before a typhoon (CTL-837).
            val floor = state.earlyHarvestMinGrowth() ?: 100
            player.plots.forEachIndexed { i, plot ->
                if (plot is Plot.Growing && plot.daysGrown * 100 / plot.daysNeeded >= floor) {
                    act(Action.EarlyHarvest(i))
                }
            }
        }
        acceptContracts()
        val crop =
            bestCrop(state.date.season, player.role, player.level(Skill.FARMING), state.tunables, state.population)
        val empty = player.plots.indices.filter { player.plots[it] == Plot.Empty }
        // Plots for the supply contracts first (CTL-511), then as before.
        val contracted = contractCrops().take(empty.size)
        val rest = empty.size - contracted.size
        val rice = if (preferRice()) (rest + 1) / 2 else 0
        val seeds = contracted.sumOf { state.seedPrice(it) } +
            rice * (if (rice > 0) state.seedPrice(ItemIds.RICE) else 0L) + (rest - rice) * state.seedPrice(crop.id)
        sellHarvest(seeds)
        empty.forEachIndexed { n, i ->
            val cropId = when {
                n < contracted.size -> contracted[n]
                n - contracted.size < rice -> ItemIds.RICE
                else -> crop.id
            }
            act(Action.Plant(i, cropId))
            if (n < contracted.size) plantedFor[cropId] = state.date.day
        }
        player.plots.forEachIndexed { i, plot ->
            if (plot is Plot.Growing && !plot.wateredToday) act(Action.Water(i))
        }
        insureCrops()
    }

    /**
     * Crop insurance (CTL-843): in a season with a typhoon or super typhoon chance ([Tunables.stormTenthsPerSeason]),
     * on its first day (or the next days of the buy window while cash was short), at the bank window once it opens,
     * when the premium leaves the purchase rule's [reserve] in cash. Never in a season with only storms (a Rainy
     * season's 10–15% loss passes Bad luck uninsured; auto-PO on PR #239) or none.
     */
    private fun insureCrops() {
        val t = state.tunables
        if (player.bedtime != null || player.insuredOn(state.date)) return
        if (state.date.dayOfSeason > t.insurance.buyByDay) return
        val odds = t.stormTenthsPerSeason[state.date.season].orEmpty()
        if (INSURED_STRENGTHS.none { (odds[it] ?: 0) > 0 }) return
        if (player.cash - state.insurancePremium(player) < reserve()) return
        if (state.insuranceRefusal(player) != null) return
        if (player.clock < t.cooperativeOpens) act(Action.Wait(t.cooperativeOpens.minutes - player.clock.minutes))
        if (player.bedtime == null && t.cooperativeOpen(player.clock)) act(Action.BuyCropInsurance)
    }

    /**
     * The harvest goes out: other players' buy orders are filled first, oldest goods first, while they pay more a
     * unit than the wholesale market ([sellToBuyOrders], CTL-501); then goods held from before today are sold
     * wholesale, part of today's harvest goes on the board ([postToBoard], less what the buy orders took) while the
     * cash left after the fee still buys today's [seeds] (the board pays later), and the rest is sold wholesale. A
     * super typhoon closes the market: only the board takes goods then.
     */
    private fun sellHarvest(seeds: Long) {
        val t = state.tunables
        val open = !state.marketClosedByStorm
        val goods = player.inventory.batches.keys.filter { it in Wholesale.goods(t) }
        goods.forEach { itemId ->
            // The supply contracts' kg until the next harvest stay home for their deliveries (CTL-511).
            val kept = contractKeep(itemId)
            fun spare() = (player.inventory.count(itemId) - kept).coerceAtLeast(0)
            if (open) sellSpoiling(itemId, spare())
            val filled = sellToBuyOrders(itemId, most = spare()) { price -> price > wholesaleSellQuote(itemId) }
            val older = player.inventory.batches[itemId].orEmpty().filter { it.acquiredOn != state.date }
            val olderUnits = minOf(older.sumOf { it.quantity }, spare())
            if (open && olderUnits > 0) act(Action.SellWholesale(itemId, olderUnits))
            // Oldest first, then normal quality first: what goes up now is today's normal units.
            postToBoard(itemId, keep = seeds, most = spare(), supplied = filled, days = boardDays(itemId))
            val left = spare()
            if (open && left > 0) act(Action.SellWholesale(itemId, left))
        }
    }

    /**
     * Sells wholesale, up to [most], the units of [itemId] that would spoil tonight at the buyer of another player's
     * buy order for it (the fewest extra shelf days among them), before it fills those orders (CTL-848): the buyer
     * gets goods that keep, as a supply contract's delivery does, and these go to the market as they would later.
     */
    private fun sellSpoiling(itemId: String, most: Long) {
        val buyers = state.boardOrders(itemId, OrderSide.BUY).filter { it.playerId != playerId }
            .map { order -> state.players.first { it.id == order.playerId } }
        if (buyers.isEmpty()) return
        val extra = buyers.minOf { it.shelfExtraDays(state.tunables) }
        val spoiling = player.inventory.count(itemId) - player.inventory.keeping(itemId, state.date, extra)
        val units = minOf(spoiling, most)
        if (units > 0) act(Action.SellWholesale(itemId, units))
    }

    /**
     * The days of the vendors' sales a sell order of today's [itemId] covers (CTL-611): until its next harvest of it
     * (the soonest plot growing it, else a new planting), at most [Tunables.brainOrderDays] (the order's life) and the
     * mornings the goods still keep (shelf life less today). What the board holds is what the vendors buy first each
     * morning, and what one day's order leaves on the farm went wholesale the next morning, to the same vendors.
     */
    internal fun boardDays(itemId: String): Int {
        val t = state.tunables
        val crop = Catalog.item(itemId)
        val keeps = (crop.shelfDays ?: t.brainOrderDays + 1) - 1
        val next = player.plots.filterIsInstance<Plot.Growing>().filter { it.cropId == itemId }
            .minOfOrNull { it.daysNeeded - it.daysGrown } ?: t.growDays(crop, state.date.season, player.role)
        return minOf(t.brainOrderDays, keeps, next).coerceAtLeast(1)
    }

    /** The day it last planted each crop for its contracts: staggered groups go in [Supply.every] days apart. */
    private val plantedFor = mutableMapOf<String, Int>()

    /** How [contract]'s kg grow in [season] for this farmer ([Supply]). */
    private fun supply(contract: Contract, season: Season = state.date.season): Supply =
        state.contractSupply(contract.itemId, contract.kgPerDay, season, player.role)

    /** What [contract] needs to the end, [lastDay]: grown for the slower of this season and the one it ends in. */
    private fun needs(contract: Contract, lastDay: Int = contract.lastDay): Supply =
        maxOf(supply(contract), supply(contract, GameDate(lastDay).season), compareBy { it.plots })

    /**
     * Why it last left each open buy offer unsigned, by contract id (CTL-861): what the bots' findings read to name
     * the farmers' declines. Only the offers it looked at on its last [acceptContracts]; nothing in the game reads it.
     */
    val declines: Map<Int, ContractDecline> get() = declined

    private val declined = mutableMapOf<Int, ContractDecline>()

    /**
     * Signs the open offers to buy a crop that it can fill (CTL-511), oldest first, up to
     * [Tunables.maxContractsPerPlayer]: all of an offer, or the biggest part of it (at least
     * [Tunables.contractMinPartKg] a night, CTL-513) that it can fill ([canFill]) and whose fee the buyer can pay now.
     * Each offer it leaves goes into [declines] with the reason (the whole offer's).
     */
    private fun acceptContracts() {
        val t = state.tunables
        if (t.brainContractDays <= 0) return
        declined.clear()
        val offers = state.contracts.filter {
            !it.signed && it.side == OrderSide.BUY && it.offeredBy != playerId && (it.to == null || it.to == playerId)
        }
        offers.forEachIndexed { i, offer ->
            if (player.bedtime != null) return
            if (state.contractsOf(playerId, OrderSide.SELL).size >= t.maxContractsPerPlayer) {
                offers.drop(i).forEach { declined[it.id] = ContractDecline.SLOTS_FULL }
                return
            }
            val buyer = state.players.first { it.id == offer.offeredBy }
            // A part is a contract of the buyer's too, so only while the buyer has room for one more.
            val parts = state.contractsOf(buyer.id, OrderSide.BUY).size < t.maxContractsPerPlayer
            val sizes =
                listOf(offer.kgPerDay) + if (parts) offer.kgPerDay - 1 downTo t.contractMinPartKg else emptyList()
            val kg = sizes.firstOrNull { kg ->
                // The buyer pays the fee at signing: a part it can't pay for now waits.
                buyer.cash >= t.contractFee(kg, offer.price, offer.days) && canFill(offer.copy(kgPerDay = kg))
            }
            if (kg == null) {
                declined[offer.id] = decline(offer) ?: ContractDecline.BUYER_CASH
                return@forEachIndexed
            }
            act(Action.AcceptContract(offer.id, kg.takeIf { it < offer.kgPerDay }))
        }
    }

    /** Whether it can fill [offer]: [decline] finds no reason not to. */
    private fun canFill(offer: Contract): Boolean = decline(offer) == null

    /**
     * Why it can't fill [offer], or null when it can: a crop it may plant, starting no sooner than a crop planted
     * today is ready (unless it renews one it already grows for that buyer), that pays more a plot-day than its best
     * crop sold wholesale ([paysBetter]), with plots for it ([Supply.plots]) not promised to its other contracts over
     * the same nights, the first group of them free in time. One plot more counts when the [PurchaseRule] would lease
     * it for the contract ([leasableForContracts], CTL-513). An offer that runs into the next season is grown for the
     * slower of the two, and must pay better there too, against that season's best crop.
     */
    private fun decline(offer: Contract): ContractDecline? {
        val crop = Catalog.item(offer.itemId)
        val info = crop.crop ?: return ContractDecline.NOT_A_CROP
        if (info.farmingLevel > player.level(Skill.FARMING) || offer.itemId !in Wholesale.goods(state.tunables)) {
            return ContractDecline.CANT_PLANT
        }
        val supply = supply(offer)
        val mine = signedContracts(OrderSide.SELL)
        val renewal = offer.to == playerId && mine.any { it.itemId == offer.itemId && it.buyer == offer.offeredBy }
        if (!renewal && offer.startsIn < supply.grow) return ContractDecline.TOO_SOON
        val firstDay = state.date.day + offer.startsIn
        val lastDay = firstDay + offer.days - 1
        val next = GameDate(lastDay).season
        // Each season's days must pay better than that season's best crop, at that season's yields and grow days
        // (CTL-513: the days in the next season too); the plots are sized for the slower of the two ([needs]).
        if (!paysBetter(offer, supply)) return ContractDecline.PAYS_LESS
        if (next != state.date.season && !paysBetter(offer, supply(offer, next), next)) {
            return ContractDecline.PAYS_LESS_NEXT_SEASON
        }
        val needs = needs(offer, lastDay)
        val promised = mine.filter { it.lastDay >= firstDay && it.firstDay <= lastDay }.sumOf { supply(it).plots }
        // A plot leased today is empty tomorrow: in time when the first group may go in a day late.
        val leased = if (leasableForContracts(plotDayPesos(offer, needs))) 1 else 0
        val inTime = if (renewal) {
            player.plots.size
        } else {
            player.plots.count { plot ->
                when (plot) {
                    Plot.Empty, is Plot.Ready -> true
                    is Plot.Growing -> plot.daysNeeded - plot.daysGrown <= offer.startsIn - supply.grow
                }
            } + if (offer.startsIn > supply.grow) leased else 0
        }
        if (player.plots.size + leased - promised < needs.plots) return ContractDecline.NO_PLOTS
        if (inTime - promised < supply.group) return ContractDecline.PLOTS_BUSY
        return null
    }

    /** Whether [offer] pays this farmer at least its best crop a plot-day in [season] ([contractPaysBetter]). */
    private fun paysBetter(offer: Contract, supply: Supply, season: Season = state.date.season): Boolean =
        state.contractPaysBetter(
            offer.itemId,
            offer.kgPerDay,
            offer.price,
            supply,
            season,
            player.role,
            player.level(Skill.FARMING),
        )

    /** What [offer] earns a plot-day grown as [supply] in [season] ([contractPlotDayPesos]). */
    private fun plotDayPesos(offer: Contract, supply: Supply, season: Season = state.date.season): Double =
        state.contractPlotDayPesos(offer.itemId, offer.kgPerDay, offer.price, supply, season)

    /** A plot's rent a day, spread over the season. */
    private fun rentPerDay(): Double = state.tunables.plotRentPerSeason.toDouble() / GameDate.DAYS_PER_SEASON

    /**
     * Plots for contract demand (CTL-513): whether one plot more may be counted for a contract earning [pesosPerDay]
     * a plot-day, because the signed contracts don't already need more plots than it leases ([contractPlotsNeeded])
     * and the [PurchaseRule] would lease one at that gain (less its rent).
     */
    private fun leasableForContracts(pesosPerDay: Double): Boolean =
        contractPlotsNeeded() <= player.plots.size && Purchase.Plot in purchaseOptions() &&
            wouldBuy(Purchase.Plot, pesosPerDay - rentPerDay())

    /**
     * The most plots its signed contracts need on any one day, from when their first group goes in until their last
     * night, staggered groups and the slower season included.
     */
    private fun contractPlotsNeeded(): Int {
        val today = state.date.day
        val spans = signedContracts(OrderSide.SELL).filter { it.lastDay >= today }.map { contract ->
            val needs = needs(contract)
            Triple(contract.firstDay - needs.grow, contract.lastDay, needs.plots)
        }
        if (spans.isEmpty()) return 0
        return (today..spans.maxOf { it.second }).maxOf { day ->
            spans.filter { (from, to) -> day in from..to }.sumOf { it.third }
        }
    }

    /**
     * The purchase rule's gain for a plot (CTL-513): when its signed contracts need more plots than it leases, a new
     * plot earns what the least paying of them earns a plot-day, less its rent, if that is more than the usual
     * estimate (a plot's share of yesterday's farm profit).
     */
    override fun expectedGain(purchase: Purchase): Double {
        val usual = super.expectedGain(purchase)
        if (purchase != Purchase.Plot || contractPlotsNeeded() <= player.plots.size) return usual
        val today = state.date.day
        val perPlot = signedContracts(OrderSide.SELL).filter { it.lastDay >= today }.minOfOrNull { contract ->
            plotDayPesos(contract, needs(contract))
        } ?: return usual
        return maxOf(usual, perPlot - rentPerDay())
    }

    /**
     * The crops to plant first today for the contracts it sells on: per crop, the plots they need less the plots
     * growing it, for contracts whose nights a crop planted today still reaches; a crop that keeps less long than it
     * grows goes in one group at a time, [Supply.every] days apart.
     */
    private fun contractCrops(): List<String> {
        val today = state.date.day
        return signedContracts(OrderSide.SELL).filter { contract ->
            val supply = supply(contract)
            today + supply.grow <= contract.lastDay && today + supply.grow + supply.every > contract.firstDay
        }.groupBy { it.itemId }.flatMap { (itemId, contracts) ->
            val supplies = contracts.map { supply(it) }
            val missing = supplies.sumOf { it.plots } - player.plots.count { (it as? Plot.Growing)?.cropId == itemId }
            val last = plantedFor[itemId]
            val now = when {
                missing <= 0 -> 0
                supplies.all { it.groups == 1 } -> missing
                last != null && today - last < supplies.minOf { it.every } -> 0
                else -> minOf(missing, supplies.sumOf { it.group })
            }
            List(now) { itemId }
        }
    }

    /** What of [itemId] stays home for its supply contracts: their kg on the nights until the next harvest. */
    private fun contractKeep(itemId: String): Long {
        val crop = Catalog.item(itemId)
        if (crop.crop == null) return 0
        val today = state.date.day
        return signedContracts(OrderSide.SELL).filter { it.itemId == itemId }.sumOf { contract ->
            val nights = supply(contract).every
            val from = maxOf(today, contract.firstDay)
            val to = minOf(today + nights - 1, contract.lastDay)
            (to - from + 1).coerceAtLeast(0) * contract.kgPerDay
        }
    }

    /**
     * The one rule for a conflict overseas: rice while one is announced or running, if rice may be planted and rice
     * planted today is ready by the conflict's last day (CTL-845: rice that ripens after it sells at normal demand,
     * and off-season it held 9 of 10 plots for 35 nights, the farmer's worst event window).
     */
    private fun preferRice(): Boolean {
        val rice = Catalog.crops.firstOrNull { it.id == ItemIds.RICE } ?: return false
        if (rice.crop!!.farmingLevel > player.level(Skill.FARMING)) return false
        val ready = state.date.day + state.tunables.growDays(rice, state.date.season, player.role)
        return (state.eventsToday + state.eventsAhead).any {
            it.kind == EconomyEventKind.CONFLICT_OVERSEAS && ready <= it.endDay
        }
    }

    /** One more plot while under the cap and a day's stamina still covers it, plus the ice box. */
    override fun purchaseOptions(): List<Purchase> {
        val more = player.plots.size < minOf(state.plotCap(), plotsByStamina(state.tunables))
        return super.purchaseOptions() + if (more) listOf(Purchase.Plot) else emptyList()
    }

    /** A plot's share of yesterday's farm profit (sales less seeds), less its rent spread over the season. */
    private fun noteYesterdaysPlotProfit() {
        val night = state.lastNight?.players?.firstOrNull { it.playerId == playerId } ?: return
        if (player.plots.isEmpty()) return
        val farm = listOf(MoneyFlow.WHOLESALE_SELL, MoneyFlow.TOWN_BUYERS, MoneyFlow.FEED_AND_SEED)
            .sumOf { night.flows[it] ?: 0L }
        noteGain(Purchase.Plot, farm.toDouble() / player.plots.size - rentPerDay())
    }

    /** True when a typhoon or super typhoon is announced to land tomorrow morning. */
    private fun typhoonTomorrow(): Boolean = state.stormWarnings.any {
        it.landsOn == state.date.next() &&
            (it.strength == StormStrength.TYPHOON || it.strength == StormStrength.SUPER_TYPHOON)
    }

    companion object {
        /**
         * The most plots a day's stamina covers when every plot is harvested, replanted and watered on the same day,
         * with [SALES_A_DAY] wholesale sales on top.
         */
        fun plotsByStamina(t: Tunables): Int {
            val perPlot = t.harvestCost.stamina + t.plantCost.stamina + t.waterCost.stamina
            return (Balance.MAX_STAMINA - SALES_A_DAY * t.wholesaleTradeCost.stamina) / perPlot
        }

        /** Wholesale sales a farmer's day allows for in [plotsByStamina]. */
        private const val SALES_A_DAY = 4

        /** The storms whose chance in a season makes the farmer insure its crops (auto-PO on PR #239). */
        private val INSURED_STRENGTHS = listOf(StormStrength.TYPHOON, StormStrength.SUPER_TYPHOON)

        /**
         * The crop with the most wholesale pesos per plot-day in [season]: yield at the normal-stock sell price,
         * less the seed pack, over the days needed (eggplant's regrow counted). In-season crops win when there are
         * any, because off-season yields and days are worse; Typhoon has none, so it picks the best off-season one.
         * Only crops the farmer can plant at [farmingLevel] and the wholesale market trades count.
         */
        fun bestCrop(
            season: Season,
            role: Role?,
            farmingLevel: Int = 1,
            tunables: Tunables = Balance.DEFAULT,
            population: Int = tunables.basePopulation,
        ): Item = Catalog.crops.filter { crop ->
            crop.id in Wholesale.goods(tunables) && crop.crop!!.farmingLevel <= farmingLevel
        }.maxBy { crop ->
            val info = crop.crop!!
            val days = tunables.growDays(crop, season, role)
            val harvests = 1 + info.regrows
            val totalDays = days + info.regrows * ((days + 1) / 2)
            val price = Wholesale.sellPrice(
                tunables,
                population,
                crop.id,
                Wholesale.normalStock(tunables, population, crop.id),
            )
            (price * tunables.yieldUnits(crop, season) * harvests - info.seedPrice) / totalDays
        }
    }
}
