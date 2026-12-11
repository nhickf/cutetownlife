package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.BoardOrder
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.boardFee
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.keepingForFill
import com.creativegrpcx.cutetownlife.core.sim.salesBlocked
import com.creativegrpcx.cutetownlife.core.sim.wholesaleBuyTotal
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import com.creativegrpcx.cutetownlife.core.sim.wholesaleSellFactor
import com.creativegrpcx.cutetownlife.core.ui.dayWeekLabel
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/** An interactable's `use` for the marketplace board in the Village Hall (D-302, CTL-823). */
internal const val MARKET_BOARD = "board"

/** The board sheet's tabs (D-302): Post is CTL-824's, Contracts CTL-826's. */
enum class BoardTab(val label: String) {
    Orders("Orders"),
    Post("Post"),
    Contracts("Contracts"),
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
    val focused: Boolean = false,
)

/**
 * One of the player's own open orders (D-302 Mine): the [title] ("Selling 20 kg tomato at ₱30/kg"), what the board
 * [holds] for it (the goods, or the money of a buy order) and its [left] line (last day).
 */
data class MyOrderCard(val orderId: Int, val title: String, val holds: String, val left: String)

/**
 * The marketplace board at the Village Hall (CTL-823, D-302): the [tab] open, the Orders tab's [filter], the [cash]
 * line, what a trade [cost]s, the [orders] of other players (filtered) or the player's own ([mine]), and the [empty]
 * line when the list has none. The Contracts tab ([contracts], CTL-826); Mine lists the player's contracts too
 * ([myContracts]).
 */
data class BoardSheet(
    val tab: BoardTab,
    val filter: BoardFilter,
    val cash: String,
    val cost: String,
    val orders: List<OrderCard> = emptyList(),
    val mine: List<MyOrderCard> = emptyList(),
    val post: PostSheet? = null,
    val contracts: ContractsTab? = null,
    val myContracts: List<MyContractCard> = emptyList(),
    val empty: String? = null,
)

/**
 * The board sheet's own state while it is open: the [tab], the [filter], each card's stepper ([amounts]) and the Post
 * tab's choices ([post]), the Contracts tab's ([contracts], CTL-826).
 */
data class BoardView(
    val tab: BoardTab = BoardTab.Orders,
    val filter: BoardFilter = BoardFilter.All,
    val amounts: Map<Int, Long> = emptyMap(),
    val post: PostForm = PostForm(),
    val contracts: ContractsView = ContractsView(),
    /** An order to show first and marked (CTL-991: the chat log's Find). */
    val focus: Int? = null,
)

/**
 * What the player has chosen on the Post tab (CTL-824): the [side] (I sell / I want), the good ([itemId]), the
 * [quantity] and the [price] a unit, and the [days] it stays up. Null means "not touched yet": the first good, the
 * default amount, the wholesale midpoint; every value is kept inside what the sheet allows when it is drawn.
 */
data class PostForm(
    val side: OrderSide = OrderSide.SELL,
    val itemId: String? = null,
    val quantity: Long? = null,
    val price: Long? = null,
    val days: Int = POST_DEFAULT_DAYS,
)

/**
 * A good on the Post tab's list: its [name] and [line] (I sell: how much is in the bag and of which quality; I want:
 * today's middle price), whether it is [selected], and [why] it can't be posted ([enabled] false).
 */
data class PostGoodRow(
    val itemId: String,
    val name: String,
    val line: String,
    val selected: Boolean,
    val enabled: Boolean = true,
    val why: String? = null,
)

/**
 * The Post tab (CTL-824, D-302): I sell / I want ([side]); the [goods] to choose from and the [selected] one; the
 * [quantity] up to [maxQuantity] (the bag, or what cash covers at the price with the fee); the [price] a unit, starting
 * at the wholesale [midpoint] and kept in [minPrice]..[maxPrice] (the engine's band, the [band] line); the [days] up
 * of [dayOptions]; what it [result]s, the [fee] line, the [button] ("Post · fee ₱8") while [enabled], [why] not, and
 * the [note] on what comes back. [empty] says why there is nothing to post.
 */
data class PostSheet(
    val side: OrderSide,
    val goods: List<PostGoodRow>,
    val selected: String? = null,
    val quantity: Long = 0,
    val maxQuantity: Long = 0,
    val unit: String = "",
    val price: Long = 0,
    val midpoint: Long = 0,
    val minPrice: Long = 0,
    val maxPrice: Long = 0,
    val band: String = "",
    val days: Int = POST_DEFAULT_DAYS,
    val dayOptions: List<Int> = POST_DAYS,
    val result: String = "",
    val feePesos: Long = 0,
    val fee: String = "",
    val button: String = "Post",
    val enabled: Boolean = false,
    val why: String? = null,
    val note: String = "",
    val empty: String? = null,
)

/** How long an order stays up (D-302): 1, 3 or 7 days. */
internal val POST_DAYS = listOf(1, 3, 7)

/** The days chosen until the player picks. */
internal const val POST_DEFAULT_DAYS = 3

/** I sell with nothing the market trades in the bag. */
internal const val NOTHING_TO_POST = "Nothing in your bag the market trades. Harvest, catch or buy some first."

/** Take down asks first (D-302): the order's [title] and the [message] that the fee stays paid. */
data class TakeDownUi(val orderId: Int, val title: String, val message: String)

/** The empty Orders list (D-302). */
internal const val NO_ORDERS = "No orders right now. Neighbors post in the morning."

/** The empty Mine list. */
internal const val NO_ORDERS_OF_YOURS =
    "You have no orders or contracts up. Post one to sell or buy without the market."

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
                .sortedWith(compareBy({ it.id != view.focus }, { itemName(it.itemId) }, { it.side }, { it.id }))
                .map { orderCard(player, it, view.amounts[it.id]).copy(focused = it.id == view.focus) }
            BoardSheet(
                tab = view.tab,
                filter = view.filter,
                cash = "Cash ${pesos(player.cash)}",
                cost = costLine,
                orders = cards,
                empty = NO_ORDERS.takeIf { cards.isEmpty() },
            )
        }

        BoardTab.Post -> BoardSheet(
            tab = view.tab,
            filter = view.filter,
            cash = "Cash ${pesos(player.cash)}",
            cost = costLine,
            post = postSheet(player, view.post),
        )

        BoardTab.Contracts -> BoardSheet(
            tab = view.tab,
            filter = view.filter,
            cash = "Cash ${pesos(player.cash)}",
            cost = costLine,
            contracts = contractsTab(player, view.contracts),
        )

        BoardTab.Mine -> {
            val mine = board.filter { it.playerId == player.id }.sortedBy { it.id }.map { myOrderCard(it) }
            val myContracts = myContracts(player)
            BoardSheet(
                tab = view.tab,
                filter = view.filter,
                cash = "Cash ${pesos(player.cash)}",
                cost = costLine,
                mine = mine,
                myContracts = myContracts,
                empty = NO_ORDERS_OF_YOURS.takeIf { mine.isEmpty() && myContracts.isEmpty() },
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
internal fun GameState.leftLine(order: BoardOrder): String {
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

/** The wholesale quote beside an order: "market sells at ₱34" on a sell order, "market buys at ₱26" on a buy order. */
internal fun GameState.marketQuote(player: Player, order: BoardOrder): String = if (order.side == OrderSide.SELL) {
    "market sells at ${pesos(wholesaleBuyTotal(player.id, order.itemId, 1))}"
} else {
    val stock = wholesaleStock.getValue(order.itemId)
    "market buys at " +
        pesos(Wholesale.sellTotal(tunables, population, order.itemId, stock, 1, wholesaleSellFactor(order.itemId)))
}

internal fun GameState.orderCard(player: Player, order: BoardOrder, chosen: Long?): OrderCard {
    val item = itemName(order.itemId).lowercase()
    val unit = unitOf(order.itemId)
    val selling = order.side == OrderSide.SELL
    val blocked = !selling && salesBlocked(player.id, order.itemId)
    val max = if (blocked) 0L else fillMax(player, order)
    val amount = (chosen ?: max).coerceIn(1, maxOf(1, max))
    val market = marketQuote(player, order)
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

/** "5 normal, 3 silver": how many of each quality [player] holds of [itemId], best last. */
private fun qualities(player: Player, itemId: String): String = player.inventory.batches[itemId].orEmpty()
    .groupBy { it.quality }
    .entries
    .sortedBy { it.key }
    .map { (quality, batches) -> "${batches.sumOf { it.quantity }} ${quality.name.lowercase()}" }
    .joinToString(", ")

/**
 * The most units of [itemId] [player] can want at [price] a unit: the money a buy order holds (quantity × price) and
 * its fee ([boardFee]) both come out of the cash.
 */
internal fun GameState.wantMax(player: Player, price: Long): Long {
    if (price < 1) return 0
    var q = player.cash * 100 / (price * (100 + tunables.boardFeePercent))
    while (q > 0 && q * price + tunables.boardFee(q, price) > player.cash) q--
    while ((q + 1) * price + tunables.boardFee(q + 1, price) <= player.cash) q++
    return q
}

/** The board's price band for [itemId] at [player]'s hour, as the engine checks it (CTL-410): min to max a unit. */
internal fun GameState.priceBand(player: Player, itemId: String): Triple<Long, Long, Long> {
    val mid = wholesaleMidPrice(player.id, itemId)
    val min = maxOf(1L, (mid * tunables.boardMinPricePercent + 99) / 100)
    val max = maxOf(min, mid * tunables.boardMaxPricePercent / 100)
    return Triple(mid, min, max)
}

/** The Post tab for [player] as [form] has it (CTL-824). */
fun GameState.postSheet(player: Player, form: PostForm): PostSheet {
    val selling = form.side == OrderSide.SELL
    val traded = Wholesale.goods(tunables)
    val candidates = if (selling) {
        traded.filter { player.inventory.count(it) > 0 }
    } else {
        traded.toList()
    }.sortedBy { itemName(it) }
    val blocked = { itemId: String -> selling && salesBlocked(player.id, itemId) }
    val chosen = form.itemId?.takeIf { it in candidates && !blocked(it) }
        ?: candidates.firstOrNull { !blocked(it) }
    val goods = candidates.map { itemId ->
        val off = blocked(itemId)
        PostGoodRow(
            itemId = itemId,
            name = itemName(itemId),
            line = if (selling) {
                "${units(itemId, player.inventory.count(itemId))} in your bag · ${qualities(player, itemId)}"
            } else {
                "market middle ${pesos(wholesaleMidPrice(player.id, itemId))}/${unitOf(itemId)} today"
            },
            selected = itemId == chosen,
            enabled = !off,
            why = if (off) "${itemName(itemId)} can't be sold while the disease lasts." else null,
        )
    }
    val days = form.days.takeIf { it in POST_DAYS && it <= tunables.boardMaxDays } ?: POST_DEFAULT_DAYS
    val dayOptions = POST_DAYS.filter { it <= tunables.boardMaxDays }
    val note = if (selling) {
        "Unsold goods come back to your bag when the order comes down."
    } else {
        "Money not spent comes back to your wallet when the order comes down."
    }
    if (chosen == null) {
        return PostSheet(
            side = form.side,
            goods = goods,
            days = days,
            dayOptions = dayOptions,
            note = note,
            empty = if (selling) NOTHING_TO_POST else "The market trades nothing today.",
        )
    }
    val unit = unitOf(chosen)
    val (mid, min, max) = priceBand(player, chosen)
    val price = (form.price ?: mid).coerceIn(min, max)
    val maxQuantity = if (selling) player.inventory.count(chosen) else wantMax(player, price)
    val quantity = (form.quantity ?: if (selling) maxQuantity else 1L).coerceIn(1, maxOf(1, maxQuantity))
    val value = quantity * price
    val fee = tunables.boardFee(quantity, price)
    val why = when {
        maxQuantity < 1 -> "You need ${pesos(price + tunables.boardFee(1, price))} for one $unit and its fee; " +
            "you have ${pesos(player.cash)}."

        selling && player.cash < fee -> "The fee is ${pesos(fee)}; you have ${pesos(player.cash)}."

        else -> null
    }
    return PostSheet(
        side = form.side,
        goods = goods,
        selected = chosen,
        quantity = quantity,
        maxQuantity = maxQuantity,
        unit = unit,
        price = price,
        midpoint = mid,
        minPrice = min,
        maxPrice = max,
        band = "Allowed ${pesos(min)} to ${pesos(max)} · market middle ${pesos(mid)}",
        days = days,
        dayOptions = dayOptions,
        result = if (selling) {
            "Earns ${pesos(value)} if all of it sells"
        } else {
            "Holds ${pesos(value)} until filled"
        },
        feePesos = fee,
        fee = "${tunables.boardFeePercent}% fee · ${pesos(fee)} to the Village Fund",
        button = "Post · fee ${pesos(fee)}",
        enabled = why == null,
        why = why,
        note = note,
    )
}

/** The toast after [sheet] was posted. */
internal fun postedLine(sheet: PostSheet): String {
    val itemId = sheet.selected ?: return "Posted."
    val what = amountOf(itemId, sheet.quantity)
    val days = if (sheet.days == 1) "today only" else "for ${sheet.days} days"
    val verb = if (sheet.side == OrderSide.SELL) "Selling" else "Buying"
    return "Posted: $verb $what at ${pesos(sheet.price)}/${sheet.unit} $days. Fee ${pesos(sheet.feePesos)}."
}
