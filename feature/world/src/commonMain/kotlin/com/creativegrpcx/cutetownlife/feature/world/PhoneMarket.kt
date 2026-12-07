package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.BoardOrder
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.middleHistory
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMiddle
import com.creativegrpcx.cutetownlife.core.sim.yesterdayMiddle
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.short

/**
 * The Market board app's tabs (CTL-825, D-302): the prices, the board's orders to read, and the villagers' requests
 * (CTL-866, D-903: read and taken anywhere).
 */
enum class PhoneMarketTab(val label: String) {
    Prices("Prices"),
    Orders("Orders"),
    Requests("Requests"),
}

/**
 * How a bar of a price chart is drawn: [Up] (`status/positive`) and [Down] (`status/danger`) are only today's bar
 * when the price rose or fell since yesterday; every other bar, and a flat today, is [Plain] (`inset/border`).
 */
enum class BarTone { Up, Down, Plain }

/**
 * One bar of a good's 7-day chart: its [price] (a peso label such as "₱34"), the [height] 0..100 against the
 * tallest bar of the good, the [label] under it (the weekday, "Today" for the last) and the [date] ("Dry 9", the
 * large chart's caption), whether it is [today], and its [tone].
 */
data class PriceBar(
    val price: String,
    val height: Int,
    val label: String,
    val date: String,
    val today: Boolean,
    val tone: BarTone,
)

/**
 * A traded good on the Prices list: today's [price], the [change] since yesterday ("+₱3", "−₱2", "±₱0", null
 * without a yesterday), its [move] and the 7-day [bars], oldest first, today's last.
 */
data class PriceRow(
    val itemId: String,
    val name: String,
    val price: String,
    val change: String?,
    val move: PriceMove,
    val bars: List<PriceBar>,
)

/** The locked forecast row (nothing unlocks it yet): the [title] and the [note] on how it opens. */
data class ForecastRow(val title: String, val note: String)

/**
 * A board order as the phone reads it, with no stepper and no button: [title] ("Sells 20 kg tomato" or "Wants 10 kg
 * cabbage"), [who] posted it ("You" for the player), the time [left], the [price] a unit and the wholesale [market]
 * quote beside it.
 */
data class PhoneOrderCard(
    val orderId: Int,
    val title: String,
    val who: String,
    val left: String,
    val price: String,
    val market: String,
    val mine: Boolean,
)

/**
 * The Market board app (CTL-825, D-302): the [tab] open. Prices: a [rows] entry per traded good, the [forecast]
 * row (locked), or the [selected] good's large chart in place of the list. Orders: the [orders] on the board, read
 * only, the [orders]' [empty] line and the [footer] on where to post and fill them. Requests (CTL-866): the board's
 * [requests], the open ones with Take and the player's own.
 */
data class PhoneMarket(
    val tab: PhoneMarketTab,
    val rows: List<PriceRow> = emptyList(),
    val selected: PriceRow? = null,
    val forecast: ForecastRow? = null,
    val orders: List<PhoneOrderCard> = emptyList(),
    val empty: String? = null,
    val footer: String? = null,
    val requests: RequestsView? = null,
)

internal const val FORECAST_TITLE = "Tomorrow's prices · Business 4"
internal const val FORECAST_NOTE = "Locked"
internal const val NO_BOARD_ORDERS = "No orders on the board."
internal const val POST_AT_HALL = "Post and fill orders at the Village Hall board"
internal const val BRING_TO_REQUESTER = "Bring the goods to the requester and talk to them to hand them over."

/** The shortest a bar is drawn, in the model's 0..100, so a cheap day still shows. */
private const val MIN_BAR_HEIGHT = 4

/** The Market board app for [player]: [tab], and the good [selected] (its id) on the Prices tab. */
internal fun GameState.phoneMarket(player: Player, tab: PhoneMarketTab, selected: String?): PhoneMarket = when (tab) {
    PhoneMarketTab.Prices -> {
        val rows = priceRows()
        PhoneMarket(
            tab = tab,
            rows = rows,
            selected = rows.firstOrNull { it.itemId == selected },
            forecast = ForecastRow(FORECAST_TITLE, FORECAST_NOTE),
        )
    }

    PhoneMarketTab.Orders -> {
        val cards = board
            .filter { it.quantity > 0 }
            .sortedWith(compareBy({ itemName(it.itemId) }, { it.side }, { it.id }))
            .map { phoneOrderCard(player, it) }
        PhoneMarket(
            tab = tab,
            orders = cards,
            empty = NO_BOARD_ORDERS.takeIf { cards.isEmpty() },
            footer = POST_AT_HALL,
        )
    }

    PhoneMarketTab.Requests -> PhoneMarket(tab = tab, requests = requestsView(player), footer = BRING_TO_REQUESTER)
}

/** One row per good the wholesale market trades, in catalog order (crops, eggs, meat, fish). */
internal fun GameState.priceRows(): List<PriceRow> {
    val traded = Wholesale.goods(tunables)
    return Catalog.all.filter { it.id in traded }.map { item ->
        val today = wholesaleMiddle(item.id)
        val diff = yesterdayMiddle(item.id)?.let { today - it }
        val move = moveOf(diff)
        // Today's bar is the live middle, so it matches the price beside it.
        val prices = middleHistory(item.id).dropLast(1) + today
        val top = prices.max().coerceAtLeast(1)
        PriceRow(
            itemId = item.id,
            name = itemName(item.id),
            price = pesos(today),
            change = changeLine(diff),
            move = move,
            bars = prices.mapIndexed { i, price ->
                val last = i == prices.lastIndex
                val barDay = GameDate((date.day - (prices.lastIndex - i)).coerceAtLeast(1))
                PriceBar(
                    price = pesos(price),
                    height = (price * 100 / top).toInt().coerceIn(MIN_BAR_HEIGHT, 100),
                    label = if (last) "Today" else barDay.weekday.short,
                    date = barDay.dayLabel,
                    today = last,
                    tone = when {
                        !last -> BarTone.Plain
                        move == PriceMove.Up -> BarTone.Up
                        move == PriceMove.Down -> BarTone.Down
                        else -> BarTone.Plain
                    },
                )
            },
        )
    }
}

private fun GameState.phoneOrderCard(player: Player, order: BoardOrder): PhoneOrderCard {
    val selling = order.side == OrderSide.SELL
    return PhoneOrderCard(
        orderId = order.id,
        title = "${if (selling) "Sells" else "Wants"} ${amountOf(order.itemId, order.quantity)}",
        who = if (order.playerId == player.id) {
            "You"
        } else {
            players.firstOrNull { it.id == order.playerId }?.name ?: order.playerId
        },
        left = leftLine(order),
        price = "${pesos(order.price)}/${if (Catalog.item(order.itemId).unit == ItemUnit.KG) "kg" else "pc"}",
        market = marketQuote(player, order),
        mine = order.playerId == player.id,
    )
}
