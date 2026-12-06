package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.BoardOrder
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.keepingForFill
import com.creativegrpcx.cutetownlife.core.sim.salesBlocked
import com.creativegrpcx.cutetownlife.core.sim.wholesaleBuyTotal
import com.creativegrpcx.cutetownlife.core.sim.wholesaleSellFactor
import com.creativegrpcx.cutetownlife.core.ui.dayWeekLabel
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/** An interactable's `use` for the marketplace board in the Village Hall (D-302, CTL-823). */
internal const val MARKET_BOARD = "board"

/** The board sheet's tabs (D-302). Post (CTL-824) and Contracts (CTL-826) come with their tickets. */
enum class BoardTab(val label: String) {
    Orders("Orders"),
    Mine("Mine"),
}

/** The Orders tab's filter chips (D-302): every order, only sell orders, only buy orders. */
enum class BoardFilter(val label: String) {
    All("All"),
    Selling("Selling"),
    Buying("Buying"),
}

/**
 * Another player's open order on the board (D-302): what it is ([title]: "Sells 20 kg tomato" or "Wants 10 kg
 * cabbage"), [who] posted it, the time [left], its [price] a unit and the wholesale quote beside it ([market]: "market
 * sells at ₱34" on a sell order, "market buys at ₱26" on a buy order). One action: Buy from a sell order, Sell into a
 * buy order, [amount] of at most [max] (what is left, and what the cash or the bag covers), the [button] ("Buy 5 kg ·
 * ₱150") while [enabled]; [why] says what stops it.
 */
data class OrderCard(
    val orderId: Int,
    val itemId: String,
    val side: OrderSide,
    val title: String,
    val who: String,
    val left: String,
    val price: String,
    val market: String,
    val amount: Long,
    val max: Long,
    val button: String,
    val enabled: Boolean,
    val why: String? = null,
)

/**
 * One of the player's own open orders (D-302 Mine): the [title] ("Selling 20 kg tomato at ₱30/kg"), what the board
 * [holds] for it (the goods, or the money of a buy order) and its [left] line (last day).
 */
data class MyOrderCard(val orderId: Int, val title: String, val holds: String, val left: String)

/**
 * The marketplace board at the Village Hall (CTL-823, D-302): the [tab] open, the Orders tab's [filter], the [cash]
 * line, what a trade [cost]s, the [orders] of other players (filtered) or the player's own ([mine]), and the [empty]
 * line when the list has none.
 */
data class BoardSheet(
    val tab: BoardTab,
    val filter: BoardFilter,
    val cash: String,
    val cost: String,
    val orders: List<OrderCard> = emptyList(),
    val mine: List<MyOrderCard> = emptyList(),
    val empty: String? = null,
)

/** The board sheet's own state while it is open: the [tab], the [filter] and each card's stepper ([amounts]). */
data class BoardView(
    val tab: BoardTab = BoardTab.Orders,
    val filter: BoardFilter = BoardFilter.All,
    val amounts: Map<Int, Long> = emptyMap(),
)

/** Take down asks first (D-302): the order's [title] and the [message] that the fee stays paid. */
data class TakeDownUi(val orderId: Int, val title: String, val message: String)

/** The empty Orders list (D-302). */
internal const val NO_ORDERS = "No orders right now. Neighbors post in the morning."

/** The empty Mine list. */
internal const val NO_ORDERS_OF_YOURS = "You have no orders up. Post one to sell or buy without the market."

/** The board sheet for [player] as [view] has it. */
fun GameState.boardSheet(player: Player, view: BoardView): BoardSheet {
    val cost = tunables.errandCost
    val costLine =
        "Each trade: ${cost.minutes} min" + if (cost.stamina == 0) " · no stamina" else " · ${cost.stamina} stamina"
    return when (view.tab) {
        BoardTab.Orders -> {
            val cards = board
                .filter { it.playerId != player.id && it.quantity > 0 }
                .filter {
                    when (view.filter) {
                        BoardFilter.All -> true
                        BoardFilter.Selling -> it.side == OrderSide.SELL
                        BoardFilter.Buying -> it.side == OrderSide.BUY
                    }
                }
                .sortedWith(compareBy({ itemName(it.itemId) }, { it.side }, { it.id }))
                .map { orderCard(player, it, view.amounts[it.id]) }
            BoardSheet(
                tab = view.tab,
                filter = view.filter,
                cash = "Cash ${pesos(player.cash)}",
                cost = costLine,
                orders = cards,
                empty = NO_ORDERS.takeIf { cards.isEmpty() },
            )
        }

        BoardTab.Mine -> {
            val mine = board.filter { it.playerId == player.id }.sortedBy { it.id }.map { myOrderCard(it) }
            BoardSheet(
                tab = view.tab,
                filter = view.filter,
                cash = "Cash ${pesos(player.cash)}",
                cost = costLine,
                mine = mine,
                empty = NO_ORDERS_OF_YOURS.takeIf { mine.isEmpty() },
            )
        }
    }
}

/** Why a sell order's card can't be bought: all it still holds spoils tonight (CTL-853). */
internal const val SPOILS_TONIGHT = "What's left spoils tonight."

/** "kg" for goods sold by weight, "pc" for the rest. */
private fun unitOf(itemId: String): String = if (Catalog.item(itemId).unit == ItemUnit.KG) "kg" else "pc"

/** [count] units as a button reads them: "5 kg", "3". */
private fun units(itemId: String, count: Long): String =
    if (Catalog.item(itemId).unit == ItemUnit.KG) "$count kg" else "$count"

/** "last day", "2 days left". */
private fun GameState.leftLine(order: BoardOrder): String {
    val left = order.lastDay - date.day + 1
    return if (left <= 1) "last day" else "$left days left"
}

/**
 * The most [player] can fill of [order]: what is left that keeps at least one more night at the buyer (the engine's
 * [keepingForFill], CTL-853), and what their cash (buying) or bag (selling) covers.
 */
internal fun GameState.fillMax(player: Player, order: BoardOrder): Long = when (order.side) {
    OrderSide.SELL -> minOf(keepingForFill(player.id, order), player.cash / order.price.coerceAtLeast(1))
    OrderSide.BUY -> minOf(keepingForFill(player.id, order), player.inventory.count(order.itemId))
}

private fun GameState.orderCard(player: Player, order: BoardOrder, chosen: Long?): OrderCard {
    val item = itemName(order.itemId).lowercase()
    val unit = unitOf(order.itemId)
    val selling = order.side == OrderSide.SELL
    val blocked = !selling && salesBlocked(player.id, order.itemId)
    val max = if (blocked) 0L else fillMax(player, order)
    val amount = (chosen ?: max).coerceIn(1, maxOf(1, max))
    val market = if (selling) {
        "market sells at ${pesos(wholesaleBuyTotal(player.id, order.itemId, 1))}"
    } else {
        val stock = wholesaleStock.getValue(order.itemId)
        "market buys at " +
            pesos(Wholesale.sellTotal(tunables, population, order.itemId, stock, 1, wholesaleSellFactor(order.itemId)))
    }
    val why = when {
        blocked -> "${itemName(order.itemId)} can't be sold while the disease lasts."

        max > 0 -> null

        keepingForFill(player.id, order) == 0L && (selling || player.inventory.count(order.itemId) > 0) ->
            if (selling) SPOILS_TONIGHT else "Your $item would spoil tonight; the buyer needs it fresh."

        selling -> "You need ${pesos(order.price)} for one $unit; you have ${pesos(player.cash)}."

        else -> "You have no $item to sell."
    }
    return OrderCard(
        orderId = order.id,
        itemId = order.itemId,
        side = order.side,
        title = "${if (selling) "Sells" else "Wants"} ${amountOf(order.itemId, order.quantity)}",
        who = players.firstOrNull { it.id == order.playerId }?.name ?: order.playerId,
        left = leftLine(order),
        price = "${pesos(order.price)}/$unit",
        market = market,
        amount = amount,
        max = max,
        button = "${if (selling) "Buy" else "Sell"} ${units(order.itemId, amount)} · ${pesos(amount * order.price)}",
        enabled = max > 0,
        why = why,
    )
}

private fun GameState.myOrderCard(order: BoardOrder): MyOrderCard {
    val selling = order.side == OrderSide.SELL
    return MyOrderCard(
        orderId = order.id,
        title = "${if (selling) "Selling" else "Buying"} ${amountOf(order.itemId, order.quantity)} at " +
            "${pesos(order.price)}/${unitOf(order.itemId)}",
        holds = if (selling) {
            "Held on the board: ${amountOf(order.itemId, order.quantity)}"
        } else {
            "Held on the board: ${pesos(order.quantity * order.price)}"
        },
        left = "Up until ${GameDate(order.lastDay).dayWeekLabel} · ${leftLine(order)}",
    )
}

/** The question before taking [order] down (D-302): the fee isn't refunded. */
internal fun GameState.takeDownUi(order: BoardOrder): TakeDownUi = TakeDownUi(
    orderId = order.id,
    title = myOrderCard(order).title,
    message = "Take this order down? " + if (order.side == OrderSide.SELL) {
        "The goods come back to your bag. The 3% fee isn't refunded."
    } else {
        "The money comes back to your wallet. The 3% fee isn't refunded."
    },
)
