package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlinx.serialization.Serializable

/** Which way a [BoardOrder] trades: the poster sells goods, or wants to buy them. */
@Serializable
enum class OrderSide { SELL, BUY }

/**
 * One open order on the marketplace board at the Village Hall (Design Review E4): [playerId] sells or wants
 * [quantity] units of [itemId] at [price] pesos a unit, up on the board until the night of [lastDay]. The board's
 * storage holds what the order needs, so it fills while the poster is away: a sell order holds its [goods] (they age
 * as they would at home), a buy order holds quantity × price in the poster's [Player.boardCash].
 */
@Serializable
data class BoardOrder(
    val id: Int,
    val playerId: String,
    val side: OrderSide,
    val itemId: String,
    val quantity: Long,
    val price: Long,
    val lastDay: Int,
    val goods: List<Batch> = emptyList(),
)

/** The listing fee for [quantity] units at [price]: [Tunables.boardFeePercent] of the order's value, rounded half up. */
fun Tunables.boardFee(quantity: Long, price: Long): Long = (quantity * price * boardFeePercent + 50) / 100

/**
 * The middle of today's wholesale quotes for [itemId] at player [playerId]'s hour, what they'd pay and what they'd
 * get a unit, rounded half up: the price at which a direct deal pays both sides better than the market (Design
 * Review E4).
 */
fun GameState.wholesaleMidPrice(playerId: String, itemId: String): Long = midPriceAt(itemId, player(playerId).clock)

/**
 * The wholesale market's middle price for [itemId] as it opens (05:00, before the hour's surcharge), rounded half up:
 * the price the Village Daily prints, and what [GameState.middleHistory] keeps each night (CTL-819, CTL-825).
 */
fun GameState.wholesaleMiddle(itemId: String): Long = midPriceAt(itemId, Clock.DAY_START)

/** How many days of wholesale middles [GameState.middleHistory] keeps, today's included (CTL-825). */
const val MIDDLE_HISTORY_DAYS = 7

/**
 * [itemId]'s wholesale middles as the market opened, oldest first and today's last, at most [MIDDLE_HISTORY_DAYS]
 * (CTL-825): the Market board app's chart. A world before its first night has today's only.
 */
fun GameState.middleHistory(itemId: String): List<Long> =
    middleHistory[itemId]?.takeIf { it.isNotEmpty() } ?: listOf(wholesaleMiddle(itemId))

/** [itemId]'s middle as yesterday's market opened: the history's second-to-last (null before a world's first night). */
fun GameState.yesterdayMiddle(itemId: String): Long? = middleHistory(itemId).let { it.getOrNull(it.size - 2) }

/**
 * This state with each wholesale good's middle now ([wholesaleMiddle]) added as today's to [GameState.middleHistory],
 * the oldest dropped past [MIDDLE_HISTORY_DAYS]: the last thing a night does, so it is the price the market opens at.
 */
internal fun GameState.withTodayInHistory(): GameState = copy(
    middleHistory = Wholesale.goods(tunables).associateWith {
        (middleHistory[it].orEmpty() + wholesaleMiddle(it)).takeLast(MIDDLE_HISTORY_DAYS)
    },
)

private fun GameState.midPriceAt(itemId: String, clock: Clock): Long {
    val stock = wholesaleStock.getValue(itemId)
    val buy = Wholesale.buyPrice(tunables, population, itemId, stock, clock, wholesaleBuyFactor(itemId))
    val sell = Wholesale.sellPrice(tunables, population, itemId, stock, wholesaleSellFactor(itemId))
    return total((buy + sell) / 2, 1).coerceAtLeast(1)
}

/** The board's open orders for [itemId] on [side], cheapest first for sell orders and dearest first for buy orders. */
fun GameState.boardOrders(itemId: String, side: OrderSide): List<BoardOrder> = board
    .filter { it.itemId == itemId && it.side == side }
    .sortedWith(compareBy({ if (side == OrderSide.SELL) it.price else -it.price }, { it.id }))

/**
 * [Action.PostOrder]: the listing fee goes to the Village Fund (a sink, like rent), and the goods (a sell order) or
 * the money (a buy order) move into the board's storage.
 */
internal fun GameState.postOrder(
    actor: String,
    itemId: String,
    quantity: Long,
    price: Long,
    days: Int,
    side: OrderSide,
): Outcome {
    val player = player(actor)
    when {
        itemId !in Wholesale.goods(tunables) -> return reject(Rejection.NotTraded(itemId))
        quantity < 1 -> return reject(Rejection.InvalidQuantity(quantity))
        price < 1 -> return reject(Rejection.InvalidAmount(price))
        days !in 1..tunables.boardMaxDays -> return reject(Rejection.InvalidDays(days, tunables.boardMaxDays))
    }
    val mid = wholesaleMidPrice(actor, itemId)
    if (price * 100 < mid * tunables.boardMinPricePercent || price * 100 > mid * tunables.boardMaxPricePercent) {
        val min = (mid * tunables.boardMinPricePercent + 99) / 100
        return reject(Rejection.PriceOutOfRange(price, min = min, max = mid * tunables.boardMaxPricePercent / 100))
    }
    val fee = tunables.boardFee(quantity, price)
    val held = if (side == OrderSide.BUY) quantity * price else 0L
    if (player.cash < fee + held) return reject(Rejection.NotEnoughCash(needed = fee + held, available = player.cash))
    if (side == OrderSide.SELL) {
        if (salesBlocked(actor, itemId)) return reject(Rejection.SalesBlocked(itemId))
        val count = player.inventory.count(itemId)
        if (count < quantity) return reject(Rejection.NotEnoughGoods(itemId, available = count))
    }
    val goods = if (side == OrderSide.SELL) player.inventory.take(itemId, quantity) else null
    val order = BoardOrder(
        id = nextOrderId,
        playerId = actor,
        side = side,
        itemId = itemId,
        quantity = quantity,
        price = price,
        lastDay = date.day + days - 1,
        goods = goods?.second.orEmpty(),
    )
    return copy(board = board + order, nextOrderId = nextOrderId + 1)
        .spend(tunables.errandCost, actor) {
            it.copy(
                cash = it.cash - fee - held,
                boardCash = it.boardCash + held,
                inventory = goods?.first ?: it.inventory,
            ).flow(MoneyFlow.BOARD_FEE, -fee).gainXp(tunables, XpAction.WHOLESALE_TRADE)
        }
        .unlessRejected(this)
}

/**
 * The shelf days past an item's shelf life that goods changing hands on [order] keep, for [filler] (CTL-853): the
 * fewer of where they are and where they go, as a supply contract's delivery ([shelfExtraDays], CTL-848). A sell
 * order's goods are on the board, which ages them with none ([boardOvernight]); a buy order's are in the filler's
 * inventory and go to the poster's.
 */
private fun GameState.fillExtraDays(filler: String, order: BoardOrder): Int = when (order.side) {
    OrderSide.SELL -> 0
    OrderSide.BUY -> minOf(player(filler).shelfExtraDays(tunables), player(order.playerId).shelfExtraDays(tunables))
}

/**
 * The units of [order] that [filler] may fill today because they keep at least one more night at the buyer
 * (CTL-853): a sell order's goods that don't spoil tonight, or, for a buy order, the filler's units of the good that
 * don't, at most what the order still wants. Units that spoil tonight stay where they are and spoil there.
 */
fun GameState.keepingForFill(filler: String, order: BoardOrder): Long {
    val extra = fillExtraDays(filler, order)
    return when (order.side) {
        OrderSide.SELL -> Inventory(mapOf(order.itemId to order.goods)).keeping(order.itemId, date, extra)
        OrderSide.BUY -> player(filler).inventory.keeping(order.itemId, date, extra)
    }.coerceAtMost(order.quantity)
}

/**
 * One fill as one party saw it (CTL-989), for the night summary's "Between players": order [orderId] on [side],
 * [units] of [itemId] that changed hands for [pesos] (no fee), with [otherPlayerId]. [posted] is true for the
 * order's poster, false for the filler.
 */
@Serializable
data class BoardTrade(
    val orderId: Int,
    val side: OrderSide,
    val itemId: String,
    val units: Long,
    val pesos: Long,
    val otherPlayerId: String,
    val posted: Boolean,
)

/**
 * [Action.FillOrder]: [quantity] units of order [orderId] change hands once. Filling a sell order pays the poster
 * and takes its goods from the board; filling a buy order hands the filler's goods to the poster and pays the filler
 * from the money the board holds. The poster may be away (or asleep): the board does it for them. Only units that
 * keep at least one more night at the buyer change hands, the oldest of those first ([keepingForFill], CTL-853);
 * asking for more is [Rejection.NotEnoughFresh].
 */
internal fun GameState.fillOrder(actor: String, orderId: Int, quantity: Long): Outcome {
    val order = board.firstOrNull { it.id == orderId } ?: return reject(Rejection.NoSuchOrder(orderId))
    val filler = player(actor)
    when {
        order.playerId == actor -> return reject(Rejection.OwnOrder(orderId))
        quantity < 1 -> return reject(Rejection.InvalidQuantity(quantity))
        quantity > order.quantity -> return reject(Rejection.NotEnoughStock(order.itemId, available = order.quantity))
    }
    val pesos = quantity * order.price
    val left = order.copy(quantity = order.quantity - quantity)
    return when (order.side) {
        OrderSide.SELL -> {
            if (salesBlocked(order.playerId, order.itemId)) return reject(Rejection.SalesBlocked(order.itemId))
            val fresh = keepingForFill(actor, order)
            if (quantity > fresh) return reject(Rejection.NotEnoughFresh(order.itemId, keeping = fresh))
            if (filler.cash < pesos) return reject(Rejection.NotEnoughCash(needed = pesos, available = filler.cash))
            val (kept, taken) = Inventory(mapOf(order.itemId to order.goods))
                .takeKeeping(order.itemId, quantity, date, fillExtraDays(actor, order))
            withOrder(left.copy(goods = kept.batches[order.itemId].orEmpty()))
                .updatePlayer(order.playerId) { it.earn(pesos).flow(MoneyFlow.PLAYER_TO_PLAYER, pesos) }
                .spend(tunables.errandCost, actor) {
                    it.copy(cash = it.cash - pesos, inventory = it.inventory.addAll(order.itemId, taken))
                        .flow(MoneyFlow.BOARD_PURCHASES, -pesos)
                        .gainXp(tunables, XpAction.WHOLESALE_TRADE)
                }
        }

        OrderSide.BUY -> {
            if (salesBlocked(actor, order.itemId)) return reject(Rejection.SalesBlocked(order.itemId))
            val count = filler.inventory.count(order.itemId)
            if (count < quantity) return reject(Rejection.NotEnoughGoods(order.itemId, available = count))
            val fresh = keepingForFill(actor, order)
            if (quantity > fresh) return reject(Rejection.NotEnoughFresh(order.itemId, keeping = fresh))
            val (inventory, taken) =
                filler.inventory.takeKeeping(order.itemId, quantity, date, fillExtraDays(actor, order))
            withOrder(left)
                .updatePlayer(order.playerId) {
                    it.copy(boardCash = it.boardCash - pesos, inventory = it.inventory.addAll(order.itemId, taken))
                        .flow(MoneyFlow.BOARD_PURCHASES, -pesos)
                }
                .spend(tunables.errandCost, actor) {
                    it.copy(inventory = inventory).earn(pesos).flow(MoneyFlow.PLAYER_TO_PLAYER, pesos)
                        .gainXp(tunables, XpAction.WHOLESALE_TRADE)
                }
        }
    }.unlessRejected(this).withTradeLogged(actor, order, quantity, pesos)
}

/** [outcome]'s state with the fill of [quantity] units of [order] logged for both parties, when it went through. */
private fun Outcome.withTradeLogged(actor: String, order: BoardOrder, quantity: Long, pesos: Long): Outcome {
    if (!accepted) return this
    fun trade(posted: Boolean) = BoardTrade(
        orderId = order.id,
        side = order.side,
        itemId = order.itemId,
        units = quantity,
        pesos = pesos,
        otherPlayerId = if (posted) actor else order.playerId,
        posted = posted,
    )
    return copy(
        state = state.copy(
            players = state.players.map {
                when (it.id) {
                    actor -> it.copy(boardTradesToday = it.boardTradesToday + trade(posted = false))
                    order.playerId -> it.copy(boardTradesToday = it.boardTradesToday + trade(posted = true))
                    else -> it
                }
            },
        ),
    )
}

/**
 * [Action.CancelOrder]: the poster takes their open order down early, its goods (sell) or held money (buy) back as
 * on its last night; the listing fee stays with the Village Fund.
 */
internal fun GameState.cancelOrder(actor: String, orderId: Int): Outcome {
    val order = board.firstOrNull { it.id == orderId } ?: return reject(Rejection.NoSuchOrder(orderId))
    if (order.playerId != actor) return reject(Rejection.NotYourOrder(orderId))
    return copy(board = board.filter { it.id != orderId })
        .spend(tunables.errandCost, actor) { it.withOrderBack(order) }
        .unlessRejected(this)
}

/** [order]'s goods back to the poster's inventory, or the money a buy order held back to their cash. */
private fun Player.withOrderBack(order: BoardOrder): Player = when (order.side) {
    OrderSide.SELL -> copy(inventory = inventory.addAll(order.itemId, order.goods))

    OrderSide.BUY -> (order.quantity * order.price).let { held ->
        copy(cash = cash + held, boardCash = boardCash - held)
    }
}

/** The board with [order] in place of its old self, or without it once nothing is left to fill. */
private fun GameState.withOrder(order: BoardOrder): GameState = copy(
    board = if (order.quantity == 0L) {
        board.filter { it.id != order.id }
    } else {
        board.map { if (it.id == order.id) order else it }
    },
)

/**
 * The board's night (in [NightStep.AGEING]): goods on sell orders age like goods at home and spoil on the same
 * night; then every order whose last day is [night] comes down, its goods back to the poster's inventory and the
 * money a buy order held back to their cash. Returns the state and the units spoiled on the board, per player and
 * item, and the orders that came down (CTL-858's notices; an order whose goods all spoiled before its end is gone
 * already and isn't among them).
 */
internal fun GameState.boardOvernight(
    night: GameDate,
): Triple<GameState, Map<String, Map<String, Long>>, List<BoardOrder>> {
    val spoiled = mutableMapOf<String, MutableMap<String, Long>>()
    val aged = board.mapNotNull { order ->
        if (order.side == OrderSide.BUY) return@mapNotNull order
        val (kept, gone) = Inventory(mapOf(order.itemId to order.goods)).spoil(night, extraDays = 0)
        gone[order.itemId]?.let { units ->
            val mine = spoiled.getOrPut(order.playerId) { mutableMapOf() }
            mine[order.itemId] = (mine[order.itemId] ?: 0L) + units
        }
        val goods = kept.batches[order.itemId].orEmpty()
        val quantity = goods.sumOf { it.quantity }
        if (quantity == 0L) null else order.copy(quantity = quantity, goods = goods)
    }
    val (ending, open) = aged.partition { it.lastDay <= night.day }
    val returned = ending.fold(copy(board = open)) { state, order ->
        state.updatePlayer(order.playerId) { it.withOrderBack(order) }
    }
    return Triple(returned, spoiled, ending)
}

/**
 * How brains (core:ai) use the marketplace board (CTL-883); the engine never reads these. Nested in
 * [Tunables.boardBrains].
 */
@Serializable
data class BoardBrainTunables(
    /**
     * A vendor brain checks the board in the afternoon for tomorrow's stall (CTL-883): after every player's day it
     * fills sell orders for the meat, eggs and fish it plans to list tomorrow, cheapest first, and the fisher posts
     * today's catch for it. Off: the vendor fills orders only at its 05:00 plan, as before.
     */
    val vendorAfternoonBoard: Boolean = false,
)
