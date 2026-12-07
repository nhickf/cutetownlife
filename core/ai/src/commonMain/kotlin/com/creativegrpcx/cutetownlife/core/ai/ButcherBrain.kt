package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.LivestockTunables
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.StallSales
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.contractFee
import com.creativegrpcx.cutetownlife.core.sim.contractsOf
import com.creativegrpcx.cutetownlife.core.sim.displayLimit
import com.creativegrpcx.cutetownlife.core.sim.displayRoom
import com.creativegrpcx.cutetownlife.core.sim.eventsAhead
import com.creativegrpcx.cutetownlife.core.sim.feedPrice
import com.creativegrpcx.cutetownlife.core.sim.growDays
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.livestockPermitPrice
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm
import com.creativegrpcx.cutetownlife.core.sim.meat
import com.creativegrpcx.cutetownlife.core.sim.raisesFuel
import com.creativegrpcx.cutetownlife.core.sim.salesBlocked
import com.creativegrpcx.cutetownlife.core.sim.wholesaleBuyFactor
import com.creativegrpcx.cutetownlife.core.sim.wholesaleBuyTotal
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import com.creativegrpcx.cutetownlife.core.sim.wholesaleSellFactor
import kotlin.math.floor

/**
 * A butcher. It buys the livestock permit, fills the coop with chicks and, from Livestock 2, the pen with piglets;
 * feeds everything every day (buying a week of feed when the stock runs short, or what the cash buys) and keeps the
 * hens laying. It buys an animal only with its feed in cash ([feedReserve], CTL-403). A ready
 * pig is butchered only on a day the market is open, so the pork (2 days' shelf) goes straight onto the stall.
 * Every morning it puts its eggs and meat on the stall at Fair, but only goods the stall market takes
 * ([Tunables.villageDemand]); on a super typhoon day the market is closed and it only feeds. A typhoon day lays no
 * eggs, which needs nothing from the bot. Economy events (Design Review E3), one rule: when a fuel hike (or a
 * conflict overseas) is announced it stocks up to [Tunables.fuelHikeFeedDays] of feed. An animal disease that
 * affects it only keeps it from offering that meat (the engine refuses the sale). Corn for feed comes from other
 * players' sell orders on the marketplace board first, while it costs less than feed (CTL-408), and it posts a buy
 * order for the next days' corn while that costs less than feed ([postCornBuyOrder], CTL-501). It signs vendors'
 * offers for its meat and eggs that its herd can deliver at a price that pays ([acceptContracts], CTL-519) and keeps
 * their units back from the stall, the board and the market ([contractKeep]). With
 * [Tunables.butcherPostsSellOrders] (off by default, CTL-501) it posts its fresh meat and eggs on the board like a
 * farmer, up to what the vendors sold of each yesterday, before the stall (CTL-411); with [Tunables.brainOrderDays]
 * 0 it posts nothing. What the stall won't sell goes to vendors' buy orders for it first (CTL-508). Between batches
 * it gives its stall up ([idleDaysAhead], CTL-412). It offers a supply contract for feed corn on the same terms as
 * its corn buy orders ([offerCornContract], CTL-511).
 */
class ButcherBrain(
    table: GameTable,
    playerId: String,
    style: Style = Style.CAREFUL,
    styleSeed: Int = 0,
    /** Sells each ready pig live to the butcher shop (any day) instead of butchering it (CTL-315 findings). */
    private val sellLive: Boolean = false,
    difficulty: Difficulty? = null,
) : Brain(table, playerId, style, styleSeed, difficulty) {
    constructor(seed: Int, start: GameState = GameState.newButcher(seed)) : this(Table(start), SOLO_PLAYER_ID)

    override val name = "Butcher"

    override fun planDay() {
        if (sellLive && !state.salesBlocked(playerId, AnimalKind.PIG.meat())) {
            player.animals.filter { it.kind == AnimalKind.PIG && it.grown(state.tunables) }
                .forEach { act(Action.SellAnimal(it.id)) }
        }
        val open = !state.marketClosedByStorm
        if (open) {
            player.animals.filter {
                it.kind == AnimalKind.PIG && it.grown(state.tunables)
            }.forEach { act(Action.Butcher(it.id)) }
        }
        acceptContracts()
        sell(open)
        buyAnimals()
        feed()
    }

    /**
     * Other players' buy orders for meat and eggs are filled first (CTL-508), dearest first, while they pay more a
     * unit than the wholesale market ([sellToBuyOrders], as a farmer does), but only with what the stall won't sell
     * ([butcherSurplus]): the stall pays more than an order's middle price, and meat it would sell tomorrow sold to a
     * vendor today costs the butcher that difference. With [Tunables.butcherPostsSellOrders], the rest of that surplus
     * then goes on the board ([postSurplus], CTL-885; was what the stall can't show today, CTL-411), while
     * [CASH_BUFFER] stays in cash. The rest goes on the stall (or wholesale) when the market is open: a butcher's
     * stall pays more than the board, and meat sold to a vendor competes with the butcher's own stall, so a board
     * order never takes what the stall would sell today or tomorrow. The price is the midpoint the vendors will see
     * ([morningMid]): the butcher posts after the vendors have bought, when today's midpoint is above the next
     * morning's quote, and an order no vendor fills keeps the meat off the stall for most of its shelf life. The stall
     * is used only when what it would show today earns more than the night's rent ([butcherStallPays], CTL-509): a
     * few eggs go wholesale instead, and the empty stall is given up at the end of the day. Eggs that keep until the
     * next pork day stay home for it ([eggsHeldForPork], CTL-833): no buy order and no wholesale sale takes them, and
     * on the pork day the stall shows them with the pork, oldest first, up to its display room.
     */
    private fun sell(open: Boolean) {
        val t = state.tunables
        val since = if (state.date.day > 1) GameDate(state.date.day - 1) else state.date
        val stall = state.butcherStallPays(playerId)
        PRODUCTS.forEach { itemId ->
            if (player.inventory.count(itemId) == 0L || state.salesBlocked(playerId, itemId)) return@forEach
            // Its supply contracts' units stay home for their deliveries (CTL-519).
            val kept = state.contractKeep(playerId, itemId)
            if (itemId in Wholesale.goods(t)) {
                val surplus = state.butcherSurplus(playerId, itemId, holdEggs = !sellLive)
                val filled =
                    if (surplus >
                        0
                    ) {
                        sellToBuyOrders(itemId, surplus) { price -> price > wholesaleSellQuote(itemId) }
                    } else {
                        0L
                    }
                if (t.butcherPostsSellOrders) postSurplus(itemId, since, surplus - filled, kept)
            }
            val units = player.inventory.count(itemId) - kept
            if (!open || units <= 0L) return@forEach
            // Eggs for the next pork day stay home (CTL-833); on the pork day the stall shows them, oldest first.
            val held = if (itemId == ItemIds.EGG && !sellLive) state.eggsHeldForPork(playerId) else 0L
            when {
                stall && itemId in t.villageDemand && !player.stallSuspended(t) ->
                    act(Action.StockStall(itemId, units, Tier.FAIR))

                itemId in Wholesale.goods(t) && Wholesale.isOpen(t, player.clock) && units - held > 0L ->
                    act(Action.SellWholesale(itemId, units - held))
            }
        }
    }

    /**
     * Puts up a sell order for what its stall won't sell (CTL-885): [left] units of [itemId]'s [butcherSurplus] that
     * the buy orders didn't take, never its supply contracts' units ([kept]) nor the eggs held for the next pork day
     * ([eggsHeldForPork]), so a board order never takes meat off its own stall. The order lasts 1 day while the
     * vendors' afternoon run is on ([Tunables.boardBrains]: they fill it that evening and what is
     * left comes back before it spoils), else [Tunables.brainOrderDays]. The price is [morningMid].
     */
    private fun postSurplus(itemId: String, since: GameDate, left: Long, kept: Long) {
        val t = state.tunables
        val forPork = if (itemId == ItemIds.EGG && !sellLive) state.eggsHeldForPork(playerId) else 0L
        val most = minOf(left, player.inventory.count(itemId) - kept - forPork)
        if (most <= 0L) return
        val days = if (t.boardBrains.vendorAfternoonBoard) 1 else t.brainOrderDays
        postToBoard(itemId, since, keep = CASH_BUFFER, price = morningMid(itemId), most = most, orderDays = days)
    }

    /**
     * Signs the open offers to buy its meat and eggs (CTL-519), oldest first, up to [Tunables.maxContractsPerPlayer]:
     * all of an offer, or the biggest part of it (at least [Tunables.contractMinPartKg] a night, CTL-513) that its herd
     * can deliver at a price that pays at least its stall or the wholesale market ([butcherCanSign]) and whose fee the
     * buyer can pay now.
     */
    private fun acceptContracts() {
        val t = state.tunables
        if (t.brainContractDays <= 0) return
        state.contracts.filter {
            !it.signed && it.side == OrderSide.BUY && it.itemId in PRODUCTS && it.offeredBy != playerId &&
                (it.to == null || it.to == playerId)
        }.forEach { offer ->
            if (player.bedtime != null) return
            if (state.contractsOf(playerId, OrderSide.SELL).size >= t.maxContractsPerPlayer) return
            val buyer = state.players.first { it.id == offer.offeredBy }
            // A part is a contract of the buyer's too, so only while the buyer has room for one more.
            val parts = state.contractsOf(buyer.id, OrderSide.BUY).size < t.maxContractsPerPlayer
            val most =
                state.butcherCanSign(playerId, offer.itemId, offer.price, offer.startsIn, offer.days, offer.kgPerDay)
            val sizes =
                listOf(offer.kgPerDay) + if (parts) offer.kgPerDay - 1 downTo t.contractMinPartKg else emptyList()
            // The buyer pays the fee at signing: a part it can't pay for now waits.
            val kg = sizes.firstOrNull { it <= most && buyer.cash >= t.contractFee(it, offer.price, offer.days) }
                ?: return@forEach
            act(Action.AcceptContract(offer.id, kg.takeIf { it < offer.kgPerDay }))
        }
    }

    /**
     * The middle of the wholesale quotes for [itemId] as a vendor meets them: at 05:00 with the market at its normal
     * stock, at today's event prices, rounded half up, inside the board's price limits around today's midpoint.
     */
    private fun morningMid(itemId: String): Long {
        val t = state.tunables
        val normal = Wholesale.normalStock(t, state.population, itemId)
        val buy = Wholesale.buyPrice(
            t,
            state.population,
            itemId,
            normal,
            VENDORS_BUY_AT,
            state.wholesaleBuyFactor(itemId),
        )
        val sell = Wholesale.sellPrice(t, state.population, itemId, normal, state.wholesaleSellFactor(itemId))
        val today = state.wholesaleMidPrice(playerId, itemId)
        val lowest = (today * t.boardMinPricePercent + 99) / 100
        return floor((buy + sell) / 2 + 0.5).toLong().coerceIn(lowest, today * t.boardMaxPricePercent / 100)
            .coerceAtLeast(1)
    }

    /**
     * Between batches (CTL-412): the days after today before the first egg or meat worth a stall, while what it holds
     * isn't ([butcherStallPays], CTL-509). A hen lays from [LivestockTunables.chickenAdultFedDays] fed days, a pig is
     * ready at [LivestockTunables.pigReadyFedDays], each counting today's feeding; tonight's eggs are on the stall
     * tomorrow. Hens count only when the whole flock's eggs of a day would earn more than the rent ([eggsPay]).
     */
    override fun idleDaysAhead(): Int {
        val t = state.tunables.livestock
        if (state.butcherStallPays(playerId)) return 0
        val hens = player.animals.count { it.kind == AnimalKind.CHICKEN }
        return player.animals.filter { it.kind != AnimalKind.CHICKEN || state.eggsPay(hens) }.minOfOrNull { animal ->
            val fedDays = animal.fedDays + if (animal.fedToday) 1 else 0
            when (animal.kind) {
                AnimalKind.CHICKEN -> (t.chickenAdultFedDays - fedDays).coerceAtLeast(0)
                AnimalKind.PIG -> (t.pigReadyFedDays - fedDays).coerceAtLeast(0)
            }
        } ?: Int.MAX_VALUE / 2
    }

    private fun buyAnimals() {
        val t = state.tunables
        if (!player.livestockPermit) {
            if (player.cash < state.livestockPermitPrice(player) + CASH_BUFFER) return
            act(Action.BuyPermit)
        }
        // The coop that comes with the role is filled as before: a hen kept for eggs pays back in about 32 days, so
        // the purchase rule would never stock it, and without hens there is no Livestock XP to reach piglets. A week
        // of feed for the flock with the new chick stays in cash (CTL-403).
        while (player.animals.count { it.kind == AnimalKind.CHICKEN } < player.coopCapacity &&
            player.cash >= t.livestock.chickPrice + CASH_BUFFER + feedReserve(Purchase.Animal(AnimalKind.CHICKEN))
        ) {
            act(Action.BuyAnimal(AnimalKind.CHICKEN))
        }
        // Piglets go through the shared purchase rule ([purchaseOptions], [expectedGain]); without it, as before.
        if (t.brainPurchaseRule) return
        while (player.level(Skill.LIVESTOCK) >= t.livestock.pigletLivestockLevel &&
            player.animals.count { it.kind == AnimalKind.PIG } < player.penCapacity &&
            player.cash >= t.livestock.pigletPrice + CASH_BUFFER
        ) {
            act(Action.BuyAnimal(AnimalKind.PIG))
        }
    }

    /** A piglet from Livestock 2 while the pen has room (one a day), plus the ice box. */
    override fun purchaseOptions(): List<Purchase> {
        val t = state.tunables.livestock
        val piglet = player.livestockPermit && player.level(Skill.LIVESTOCK) >= t.pigletLivestockLevel &&
            player.animals.count { it.kind == AnimalKind.PIG } < player.penCapacity
        return super.purchaseOptions() + listOfNotNull(Purchase.Animal(AnimalKind.PIG).takeIf { piglet })
    }

    /**
     * An animal's extra profit a day before the brain owns one to learn from: what this brain does with it, at the
     * stall's reference price after tax, less its feed. A hen lays [LivestockTunables.eggsPerHenPerDay] eggs a day; a
     * pig is butchered into [LivestockTunables.porkYield] kg of pork after [LivestockTunables.pigReadyFedDays] fed days.
     */
    override fun expectedGain(purchase: Purchase): Double {
        if (purchase !is Purchase.Animal) return super.expectedGain(purchase)
        val t = state.tunables
        val l = t.livestock
        val afterTax = (100 - t.salesTaxPercent) / 100.0
        return when (purchase.kind) {
            AnimalKind.CHICKEN -> {
                val eggs = l.eggsPerHenPerDay.toLong()
                eggs * StallSales.referencePrice(t, ItemIds.EGG, eggs * player.coopCapacity) * afterTax -
                    state.feedPrice(player, 1) * l.chickenFeedGrams / 1_000.0
            }

            AnimalKind.PIG -> {
                val pork = l.porkYield * StallSales.referencePrice(t, ItemIds.PORK, l.porkYield) * afterTax
                pork / l.pigReadyFedDays - state.feedPrice(player, 1) * l.pigFeedGrams / 1_000.0
            }
        }
    }

    private fun feed() {
        if (player.animals.isEmpty()) return
        val daily = player.animals.sumOf { it.feedGrams(state.tunables) }
        stockBeforeFuelHike(daily)
        if (short(daily)) {
            buyBoardCorn(daily)
            if (short(daily)) buyCorn(daily)
            if (short(daily)) {
                // A week's feed, or as much as the cash buys when that is short, so the animals keep growing (CTL-403).
                val week = (daily * FEED_DAYS - player.feedGrams + 999) / 1_000
                val kg = (week downTo 1).firstOrNull { state.feedPrice(player, it) <= player.cash }
                if (kg != null) act(Action.BuyFeed(kg))
            }
        }
        if (!short(daily)) act(Action.FeedAnimals)
        postCornBuyOrder(daily)
        offerCornContract(daily)
    }

    /**
     * A supply contract for feed corn (CTL-511): renewed when one ending tonight delivered well; otherwise, with
     * none for corn offered or running, [Tunables.brainContractSharePercent] of the herd's [daily] need, starting
     * [cornContractLead] nights on. Only with a
     * farmer in the world and while corn at the board's middle price with the fee costs less than feed, as for its
     * buy orders.
     */
    private fun offerCornContract(daily: Long) {
        val t = state.tunables
        if (t.brainContractDays <= 0 || ItemIds.CORN !in Wholesale.goods(t) || player.bedtime != null) return
        if (state.players.none { it.id != playerId && it.role == Role.FARMER }) return
        val price = state.wholesaleMidPrice(playerId, ItemIds.CORN)
        if (price * (100 + t.boardFeePercent) * 1_000 >=
            state.feedPrice(player, 1) * 100 * t.livestock.cornFeedPermille
        ) {
            return
        }
        val lead = cornContractLead(t, state.date.season)
        renewContracts(keep = CASH_BUFFER, lead = { lead })
        if (state.contractsOf(playerId, OrderSide.BUY).any { it.itemId == ItemIds.CORN }) return
        offerContract(ItemIds.CORN, daily * t.brainContractSharePercent / 100 / 1_000, lead, keep = CASH_BUFFER)
    }

    /**
     * A buy order for feed corn (CTL-501): the herd's [daily] need over the next [Tunables.brainOrderDays] days, less
     * the feed and corn held, at the board's middle price, but only while a kilo of it with the board's fee costs
     * less than a kilo of feed (Design Review E4: 1 kg corn = 1 kg feed); otherwise the feed store stays cheaper.
     */
    private fun postCornBuyOrder(daily: Long) {
        val t = state.tunables
        if (ItemIds.CORN !in Wholesale.goods(t) || player.bedtime != null) return
        if (state.players.none { it.id != playerId && it.role == Role.FARMER }) return // no one to fill it
        val price = state.wholesaleMidPrice(playerId, ItemIds.CORN)
        if (price * (100 + t.boardFeePercent) * 1_000 >=
            state.feedPrice(player, 1) * 100 * t.livestock.cornFeedPermille
        ) {
            return
        }
        val need = cornKgFor(daily * t.brainOrderDays - player.feedGrams)
        val coming = contractIncoming(ItemIds.CORN, t.brainOrderDays) // a supply contract's corn (CTL-511)
        postBuyOrder(ItemIds.CORN, need, keep = CASH_BUFFER, held = coming, price = price)
    }

    /** Grams of feed the stock and the corn held (at [Tunables.livestock]'s ratio) come to. */
    private fun heldFeedGrams(): Long =
        player.feedGrams + player.inventory.count(ItemIds.CORN) * state.tunables.livestock.cornFeedPermille

    /** Whole kg of corn that feed [grams] (CTL-801, CTL-881: a kg of corn feeds like 2 kg of feed). */
    private fun cornKgFor(grams: Long): Long {
        val perKg = state.tunables.livestock.cornFeedPermille
        return (grams + perKg - 1) / perKg
    }

    /** What the feed [kg] of corn replaces would cost at the cooperative: corn is bought against this. */
    private fun cornFeedValue(kg: Long): Long =
        (state.feedPrice(player, kg * state.tunables.livestock.cornFeedPermille) + 500) / 1_000

    /** True while the feed stock and the corn held don't cover a day's [daily] need. */
    private fun short(daily: Long): Boolean = heldFeedGrams() < daily

    /**
     * Corn from other players' sell orders on the marketplace board first (CTL-408), while it costs less than feed:
     * the herd's need for as many days as [buyCorn] buys, less the feed and corn held.
     */
    private fun buyBoardCorn(daily: Long) {
        val days = minOf(FEED_DAYS, Catalog.item(ItemIds.CORN).shelfDays?.toLong() ?: FEED_DAYS)
        val held = heldFeedGrams()
        val need = cornKgFor(daily * days - held)
        if (need <= 0) return
        buyFromBoard(ItemIds.CORN, need, keep = CASH_BUFFER) { kg, pesos -> pesos < cornFeedValue(kg) }
    }

    /**
     * Corn from the wholesale market instead of feed when it costs less (Design Review E4: 1 kg corn = 1 kg feed),
     * e.g. after a farmer's harvest floods the market: the herd's need for as many days as corn keeps (its shelf
     * life, at most a week), or what the market holds and the cash buys.
     */
    private fun buyCorn(daily: Long) {
        val t = state.tunables
        if (ItemIds.CORN !in Wholesale.goods(t) || state.marketClosedByStorm || !Wholesale.isOpen(t, player.clock)) {
            return
        }
        val days = minOf(FEED_DAYS, Catalog.item(ItemIds.CORN).shelfDays?.toLong() ?: FEED_DAYS)
        val stock = state.wholesaleStock[ItemIds.CORN] ?: 0L
        val need = minOf(cornKgFor(daily * days - player.feedGrams), stock)
        fun cost(kg: Long) = state.wholesaleBuyTotal(playerId, ItemIds.CORN, kg)
        val kg = (need downTo 1).firstOrNull { cost(it) <= player.cash } ?: return
        if (cost(kg) < cornFeedValue(kg)) act(Action.BuyWholesale(ItemIds.CORN, kg))
    }

    /**
     * The one rule for a fuel hike (Design Review E3): while one (or a conflict overseas) is announced and not yet
     * started, top the feed stock up to the herd's [daily] need until it ends, at most [Tunables.fuelHikeFeedDays],
     * at today's price, as far as the cash buys with [CASH_BUFFER] kept back.
     */
    private fun stockBeforeFuelHike(daily: Long) {
        val hike = state.eventsAhead.firstOrNull { it.raisesFuel } ?: return
        val days = minOf(hike.endDay - state.date.day + 1, state.tunables.fuelHikeFeedDays).toLong()
        val kg = (daily * days - player.feedGrams + 999) / 1_000
        if (kg <= 0) return
        val affordable =
            (kg downTo 1).firstOrNull { state.feedPrice(player, it) <= player.cash - CASH_BUFFER } ?: return
        act(Action.BuyFeed(affordable))
    }

    internal companion object {
        /**
         * The nights a corn contract offered in [season] starts after its signing: when a farmer who plants corn the
         * day it signs can deliver, plus [Tunables.brainContractSlackDays], but at most [Tunables.contractMaxStartDays]
         * while the corn itself grows within that (CTL-807): off its best season corn takes a farmer 27 days, and
         * 27 + 2 slack is past the 28 an offer may wait, so no corn contract was ever offered outside the dry season.
         */
        internal fun cornContractLead(t: Tunables, season: Season): Int {
            val grow = t.growDays(Catalog.item(ItemIds.CORN), season, Role.FARMER)
            val lead = grow + t.brainContractSlackDays
            return if (grow <= t.contractMaxStartDays) minOf(lead, t.contractMaxStartDays) else lead
        }

        private val PRODUCTS = BUTCHER_PRODUCTS

        /** Cash kept back for the night's stall rent. */
        private const val CASH_BUFFER = 200L

        /** Feed bought at a time, in days of the herd's need. */
        private const val FEED_DAYS = 7L

        /** When vendor brains buy (VendorBrain: at 05:00, the wholesale market's opening). */
        private val VENDORS_BUY_AT: Clock = Clock.at(5, 0)
    }
}

/**
 * What of [itemId] butcher [playerId]'s stall won't sell (CTL-508), what it fills vendors' buy orders with: all of
 * it when the stall doesn't take it (it goes wholesale); otherwise what spoils tonight beyond today's [stallRoom], and
 * what is left beyond tomorrow's room too (as much as today's limit; the stall shows the oldest first). Tomorrow's new
 * eggs and meat are left out, so it errs on the stall's side. A vendor posts a meat or egg buy order only while a
 * butcher has some. All of it, too, on a day the stall doesn't pay its rent ([butcherStallPays], CTL-509). What its
 * supply contracts need ([contractKeep], CTL-519) is never surplus, nor are the eggs kept for the next pork day
 * ([eggsHeldForPork], CTL-833; [holdEggs] false for a butcher that sells its pigs live).
 */
internal fun GameState.butcherSurplus(playerId: String, itemId: String, holdEggs: Boolean = true): Long {
    val t = tunables
    val player = players.first { it.id == playerId }
    val held = player.inventory.count(itemId) - contractKeep(playerId, itemId) // a contract's units stay (CTL-519)
    if (held <= 0L || salesBlocked(playerId, itemId)) return 0
    if (itemId !in t.villageDemand || player.stallSuspended(t) || !butcherStallPays(playerId)) {
        val forPork = if (itemId == ItemIds.EGG && holdEggs) eggsHeldForPork(playerId) else 0L
        return (held - forPork).coerceAtLeast(0)
    }
    val today = stallRoom(playerId, itemId)
    val tomorrow = t.displayLimit(itemId, player.soldYesterday[itemId] ?: 0)
    val spoils = spoilsTonight(player, itemId)
    return (spoils - today).coerceAtLeast(0) +
        (held - spoils - (today - spoils).coerceAtLeast(0) - tomorrow).coerceAtLeast(0)
}

/**
 * Whether butcher [playerId]'s stall pays today (CTL-509): what it would show of its eggs and meat ([stallRoom], the
 * goods it may sell) earns more after sales tax at the day's reference price ([StallSales.referencePrice]) than the
 * night's [Tunables.stallRent]. A few eggs don't: they go wholesale and the stall stays given up. The eggs held for a
 * pork day ([eggsHeldForPork], CTL-833) count only with the pork: on the days between they don't take the stall.
 */
internal fun GameState.butcherStallPays(playerId: String): Boolean {
    val player = players.first { it.id == playerId }
    val forPork = eggsHeldForPork(playerId) // only with the pork (CTL-833): 0 on a pork day
    val shown = BUTCHER_PRODUCTS.filter { !salesBlocked(playerId, it) }.associateWith {
        val held = player.inventory.count(it) - contractKeep(playerId, it) - if (it == ItemIds.EGG) forPork else 0
        minOf(held, stallRoom(playerId, it))
    }
    return stallEarnings(shown) > tunables.stallRent
}

/** Whether [hens] laying hens' eggs of one day would pay the stall's rent on their own ([butcherStallPays]). */
internal fun GameState.eggsPay(hens: Int): Boolean =
    stallEarnings(mapOf(ItemIds.EGG to hens.toLong() * tunables.livestock.eggsPerHenPerDay)) > tunables.stallRent

/** What [shown] units of each good earn on a stall after sales tax, at the reference price for that many units. */
internal fun GameState.stallEarnings(shown: Map<String, Long>): Double {
    val t = tunables
    return shown.entries.filter { it.value > 0 }.sumOf { (itemId, units) ->
        units * StallSales.referencePrice(t, itemId, units)
    } * (100 - t.salesTaxPercent) / 100
}

/**
 * The eggs butcher [playerId] keeps home for its next pork day (CTL-833): its stall doesn't pay for eggs alone
 * ([eggsPay]), so they wait for the pork rather than go wholesale below a hen's feed. Only once the butcher has
 * butchered its first animal (`Player.tally.animalsButchered` ≥ 1, PO on PR #223): before that its eggs go as before,
 * so its first weeks (Early targets) are what they were. The next pork day is the first morning after today a pig is
 * ready to butcher, counting today's feeding (fed days rise at night); without a pig none are kept. An egg batch waits
 * while it keeps at least [EGG_HOLD_MIN_DAYS] days on every day before the pork day, so it is still good on the day
 * and never drops below [EGG_HOLD_MIN_DAYS] days while held; eggs with less go as before (buy orders, contracts,
 * wholesale). None while the stall can't show eggs or pork (suspended, a sales ban), and none on a pork day (pork
 * held): the stall pays then ([butcherStallPays]) and shows them with it. On the days between, this keeps them off
 * the wholesale market and buy orders, and from taking the stall on their own. At most what its supply contracts
 * ([contractKeep]) leave, and at most what the pork day's stall shows ([displayLimit] with no eggs sold the day
 * before): the market sells the oldest first, so the freshest wait.
 */
internal fun GameState.eggsHeldForPork(playerId: String): Long {
    val t = tunables
    val player = players.first { it.id == playerId }
    if (player.tally.animalsButchered < 1) return 0 // the first pork day comes as before (PO, PR #223)
    if (player.stallSuspended(t) || ItemIds.EGG !in t.villageDemand || ItemIds.PORK !in t.villageDemand) return 0
    if (salesBlocked(playerId, ItemIds.EGG) || salesBlocked(playerId, ItemIds.PORK)) return 0
    if (player.inventory.count(ItemIds.PORK) > 0) return 0 // a pork day: the stall shows them with it
    val porkIn = player.animals.filter { it.kind == AnimalKind.PIG }
        .minOfOrNull { (t.livestock.pigReadyFedDays - it.fedDays).coerceAtLeast(1) } ?: return 0
    val shelf = shelfWith(player, ItemIds.EGG) ?: return 0
    val waiting = player.inventory.batches[ItemIds.EGG].orEmpty().filter { batch ->
        val left = shelf - (date.day - batch.acquiredOn.day) // mornings it still keeps, today included
        // The morning before the pork day it still has EGG_HOLD_MIN_DAYS left.
        left - (porkIn - 1) >= EGG_HOLD_MIN_DAYS
    }.sumOf { it.quantity }
    // No more than the pork day's stall shows (no eggs sold the day before): the rest would go wholesale in one lot.
    val room = t.displayLimit(ItemIds.EGG, 0)
    return minOf(waiting, room, player.inventory.count(ItemIds.EGG) - contractKeep(playerId, ItemIds.EGG))
        .coerceAtLeast(0)
}

/** Eggs with fewer days of shelf left than this go as before (CTL-833): buy orders, contracts, wholesale. */
internal const val EGG_HOLD_MIN_DAYS = 3

private val BUTCHER_PRODUCTS = listOf(ItemIds.EGG, ItemIds.CHICKEN_MEAT, ItemIds.PORK)

/** [itemId]'s shelf days for [player]: the catalog's plus the ice box and house upgrade days; null if it keeps. */
private fun GameState.shelfWith(player: Player, itemId: String): Int? {
    val shelf = Catalog.item(itemId).shelfDays ?: return null
    return shelf + (if (player.iceBox) tunables.iceBoxExtraDays else 0) +
        if (player.houseUpgrade1) tunables.houseUpgrade1ExtraDays else 0
}

/** Units of [itemId] [player] holds that age out tonight (shelf life plus the ice box and house upgrade days). */
private fun GameState.spoilsTonight(player: Player, itemId: String): Long {
    val shelf = shelfWith(player, itemId) ?: return 0
    return player.inventory.batches[itemId].orEmpty()
        .filter { date.day - it.acquiredOn.day + 1 >= shelf }.sumOf { it.quantity }
}

/** What [playerId]'s stall can still show of [itemId] today ([displayRoom]); none while closed or suspended. */
internal fun GameState.stallRoom(playerId: String, itemId: String): Long {
    val player = players.first { it.id == playerId }
    if (marketClosedByStorm || itemId !in tunables.villageDemand || player.stallSuspended(tunables)) return 0
    return displayRoom(playerId, itemId)
}
