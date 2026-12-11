package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.ChatEvent
import com.creativegrpcx.cutetownlife.core.data.ChatLine
import com.creativegrpcx.cutetownlife.core.data.ChatSaid
import com.creativegrpcx.cutetownlife.core.data.ChatSay
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.boardFee
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.salesBlocked
import com.creativegrpcx.cutetownlife.core.sim.wholesaleBuyTotal
import com.creativegrpcx.cutetownlife.core.sim.wholesaleSellFactor
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

// Chat on a server (CTL-991, D-1004): the tray, the Selling… sheet, bubbles, the small log and the chat log. The
// lines come from core:data (ServerInfo.chat); what is drawn when and for how long (bubbles 4 s, the small log's
// lines 10 s) lives in Compose state (ChatFade), never in the UiState.

/** How long a bubble stays over its speaker (D-1004). */
internal const val CHAT_BUBBLE_MS = 4_000L

/** How long a line stays in the small log under the clock (D-1004). */
internal const val CHAT_LOG_FADE_MS = 10_000L

/** The small log shows this many lines at most. */
internal const val CHAT_LOG_RECENT = 3

/** The limiter's toast (D-1004). */
internal const val CHAT_TOO_SOON_TOAST = "One message every 2 seconds."
internal const val CHAT_NOT_CONNECTED_TOAST = "Not connected."
internal const val CHAT_INVALID_TOAST = "That can't be said."
internal const val CHAT_LOG_EMPTY = "Nothing said yet today."
internal const val CHAT_SELLING_NOTHING = "Nothing in your bag the market trades. Harvest, catch or buy some first."

/** A SELLING line's good of [name]: "Mara has no board order for tomato now." */
internal fun noChatOrderToast(who: String, itemId: String): String =
    "$who has no board order for ${itemName(itemId).lowercase()} now."

/** The five emotes' pictures (the atlas's Emote sprites), null for a phrase. */
internal fun ChatSay.emoteSprite(): String? = when (this) {
    ChatSay.WAVE -> "Emote/Wave"
    ChatSay.HEART -> "Emote/Love"
    ChatSay.LAUGH -> "Emote/Laugh"
    ChatSay.THUMBS_UP -> "Emote/Thumbs up"
    ChatSay.COME_HERE -> "Emote/Come here"
    else -> null
}

/** What the tray's tile or chip says (an emote's name is its description). */
internal fun ChatSay.title(): String = when (this) {
    ChatSay.WAVE -> "Wave"
    ChatSay.HEART -> "Love"
    ChatSay.LAUGH -> "Laugh"
    ChatSay.THUMBS_UP -> "Thumbs up"
    ChatSay.COME_HERE -> "Come here"
    ChatSay.SELLING -> "Selling…"
    ChatSay.NEED_HELP -> "Need help?"
    ChatSay.THANKS -> "Thanks!"
    ChatSay.SEE_YOU_AT_MARKET -> "See you at the market"
    ChatSay.GOOD_MORNING -> "Good morning!"
    ChatSay.GOOD_NIGHT -> "Good night!"
}

/** What a line says, ready to draw: [text] in plain words, an [emote] picture, or a selling line's pieces. */
data class ChatSayUi(
    val text: String,
    val label: String = text,
    val emote: String? = null,
    val item: String? = null,
    val quality: Quality? = null,
    val price: String? = null,
)

/** [said] as the bubbles and logs draw it: emotes the icon alone, SELLING "Selling tomato" + stars + "₱45". */
internal fun ChatSaid.ui(): ChatSayUi {
    val emote = say.emoteSprite()
    if (emote != null) return ChatSayUi(say.title(), emote = emote)
    val itemId = item
    val unitPrice = price
    if (say != ChatSay.SELLING || itemId == null || unitPrice == null) return ChatSayUi(say.title())
    val label = "Selling ${itemName(itemId).lowercase()}"
    val stars = when (quality) {
        Quality.SILVER -> " (silver)"
        Quality.GOLD -> " (gold)"
        else -> ""
    }
    return ChatSayUi(
        text = "$label$stars ${pesos(unitPrice)}",
        label = label,
        item = itemId,
        quality = quality,
        price = pesos(unitPrice),
    )
}

/** A bubble over a speaker: the newest thing [say] said ([lineId]); [you] says it was you. Expiry is Compose's. */
data class ChatBubbleUi(val lineId: Long, val playerId: String, val you: Boolean, val say: ChatSayUi)

/**
 * A line of the small log and the chat log: [text] in plain words ("Mara: Thanks!", "Jun joined the game."), [grey]
 * for joins and leaves, [time] the speaker's game clock ("14:20"), [say] what was said (null for joins and leaves),
 * [findable] a SELLING line of another player (the log's **Find**).
 */
data class ChatLineUi(
    val id: Long,
    val playerId: String,
    val name: String,
    val you: Boolean,
    val text: String,
    val grey: Boolean,
    val time: String,
    val say: ChatSayUi? = null,
    val findable: Boolean = false,
)

/** The chat log sheet (today's lines, oldest first). */
data class ChatLogUi(val lines: List<ChatLineUi>, val empty: String? = null)

/** A tray emote tile: its [say], the [sprite], the [title] and the desktop [key] (1–5). */
data class ChatTileUi(val say: ChatSay, val sprite: String, val title: String, val key: String)

/** A tray phrase chip. */
data class ChatChipUi(val say: ChatSay, val label: String)

/** The tray (D-1004): five emote tiles, then the phrases as wrapping chips. */
data class ChatTrayUi(val emotes: List<ChatTileUi>, val phrases: List<ChatChipUi>) {
    companion object {
        val DEFAULT = ChatTrayUi(
            emotes = ChatSay.EMOTES.mapIndexed { i, say ->
                ChatTileUi(say, say.emoteSprite().orEmpty(), say.title(), "${i + 1}")
            },
            phrases = ChatSay.PHRASES.map { ChatChipUi(it, it.title()) },
        )
    }
}

/**
 * Everything chat puts on the world screen (CTL-991): [active] on a server world, the [button] under the phone
 * button, the open [tray], the [selling] sheet, the [log] sheet, the [bubbles] to draw over the speakers on screen
 * and the [recent] lines of the small log (both candidates only: how long they stay is Compose's, [ChatFade]).
 */
data class ChatUi(
    val active: Boolean = false,
    val button: Boolean = false,
    val tray: ChatTrayUi? = null,
    val selling: SellingSheet? = null,
    val log: ChatLogUi? = null,
    val bubbles: List<ChatBubbleUi> = emptyList(),
    val recent: List<ChatLineUi> = emptyList(),
)

/** Which chat sheet is open (VM state, in [WorldUiState.chatView]). */
data class ChatView(val tray: Boolean = false, val selling: SellingForm? = null, val log: Boolean = false)

/**
 * The Selling… sheet's choices: the good ([itemId], [quality]), the [quantity] and [price] a unit (null: not touched,
 * the whole of it and the wholesale midpoint) and whether to [alsoPost] it on the board.
 */
data class SellingForm(
    val itemId: String? = null,
    val quality: Quality? = null,
    val quantity: Long? = null,
    val price: Long? = null,
    val alsoPost: Boolean = true,
)

/** A good of the bag the board can sell, one cell per item and quality. */
data class SellingGoodUi(
    val itemId: String,
    val quality: Quality,
    val name: String,
    val count: Long,
    val selected: Boolean,
)

/**
 * The Selling… sheet (D-1004): the [goods] of the bag, the [quantity] up to [maxQuantity] of the one picked, the
 * [price] a unit in [minPrice]..[maxPrice] (the board's band, so the post is valid), today's [market] range, the
 * [preview] of the bubble, the [alsoPost] toggle with its [postLine] and [feePesos], and **Say it** while [enabled]
 * ([why] not).
 */
data class SellingSheet(
    val goods: List<SellingGoodUi>,
    val itemId: String? = null,
    val quality: Quality? = null,
    val quantity: Long = 0,
    val maxQuantity: Long = 0,
    val unit: String = "",
    val price: Long = 0,
    val minPrice: Long = 0,
    val maxPrice: Long = 0,
    val market: String = "",
    val preview: ChatSayUi? = null,
    val alsoPost: Boolean = true,
    val postLine: String = "",
    val feePesos: Long = 0,
    val why: String? = null,
    val enabled: Boolean = false,
    val empty: String? = null,
)

/** The Selling… sheet for [player] as [form] has it. */
fun GameState.sellingSheet(player: Player, form: SellingForm): SellingSheet {
    val cells = Wholesale.goods(tunables)
        .filter { player.inventory.count(it) > 0 && !salesBlocked(player.id, it) }
        .sortedBy { itemName(it) }
        .flatMap { itemId ->
            player.inventory.batches[itemId].orEmpty()
                .groupBy { it.quality }
                .entries
                .sortedBy { it.key }
                .map { (quality, batches) -> Triple(itemId, quality, batches.sumOf { it.quantity }) }
        }
        .filter { it.third > 0 }
    val chosen = cells.firstOrNull { it.first == form.itemId && it.second == form.quality } ?: cells.firstOrNull()
    val goods = cells.map { (itemId, quality, count) ->
        val picked = chosen != null && itemId == chosen.first && quality == chosen.second
        SellingGoodUi(itemId, quality, itemName(itemId), count, selected = picked)
    }
    if (chosen == null) return SellingSheet(goods = goods, alsoPost = form.alsoPost, empty = CHAT_SELLING_NOTHING)
    val (itemId, quality, held) = chosen
    val (mid, min, max) = priceBand(player, itemId)
    val price = (form.price ?: mid).coerceIn(min, max)
    val quantity = (form.quantity ?: held).coerceIn(1, held)
    val fee = tunables.boardFee(quantity, price)
    val stock = wholesaleStock.getValue(itemId)
    val buys = Wholesale.sellTotal(tunables, population, itemId, stock, 1, wholesaleSellFactor(itemId))
    val sells = wholesaleBuyTotal(player.id, itemId, 1)
    val low = minOf(buys, sells)
    val high = maxOf(buys, sells)
    val why = if (form.alsoPost && player.cash < fee) {
        "The fee is ${pesos(fee)}; you have ${pesos(player.cash)}."
    } else {
        null
    }
    return SellingSheet(
        goods = goods,
        itemId = itemId,
        quality = quality,
        quantity = quantity,
        maxQuantity = held,
        unit = if (Catalog.item(itemId).unit == ItemUnit.KG) "kg" else "pc",
        price = price,
        minPrice = min,
        maxPrice = max,
        market = if (low == high) "Market ${pesos(low)}" else "Market ${pesos(low)}–${pesos(high)}",
        preview = ChatSaid(ChatSay.SELLING, itemId, quality, price).ui(),
        alsoPost = form.alsoPost,
        postLine = "Posts a 1-day sell order · fee ${pesos(fee)}",
        feePesos = fee,
        why = why,
        enabled = why == null,
    )
}

/** The lines [muted] players said are left out (CTL-992 fills it; nothing does yet). */
private fun List<ChatLine>.unmuted(muted: Set<String>): List<ChatLine> = filter { it.playerId !in muted }

/** One chat line as the logs show it. */
internal fun ChatLine.ui(you: String): ChatLineUi {
    val said = said?.takeIf { event == ChatEvent.SAID }
    val say = said?.ui()
    return ChatLineUi(
        id = id,
        playerId = playerId,
        name = name,
        you = playerId == you,
        text = when (event) {
            ChatEvent.JOINED -> joinedToast(name)
            ChatEvent.LEFT -> leftToast(name)
            ChatEvent.SAID -> "$name: ${say?.text.orEmpty()}"
        },
        grey = event != ChatEvent.SAID,
        time = clock.short(),
        say = say,
        findable = said?.say == ChatSay.SELLING && said.item != null && playerId != you,
    )
}

/**
 * The small log's lines: the last [CHAT_LOG_RECENT] of today's, joins and leaves too, none from [muted] players
 * (the seam for CTL-992).
 */
internal fun recentChat(lines: List<ChatLine>, you: String, muted: Set<String> = emptySet()): List<ChatLineUi> =
    lines.unmuted(muted).takeLast(CHAT_LOG_RECENT).map { it.ui(you) }

/**
 * The bubbles to draw: the newest thing each speaker said, only for [onScreen] speakers (you and the players drawn on
 * this map) and never a [muted] one's; joins and leaves never bubble.
 */
internal fun chatBubbles(
    lines: List<ChatLine>,
    you: String,
    onScreen: Set<String>,
    muted: Set<String> = emptySet(),
): List<ChatBubbleUi> = lines.unmuted(muted)
    .filter { it.event == ChatEvent.SAID && it.said != null && it.playerId in onScreen }
    .groupBy { it.playerId }
    .map { (id, said) -> said.maxBy { it.id }.let { ChatBubbleUi(it.id, id, id == you, it.said!!.ui()) } }
    .sortedBy { it.playerId }

/** Everything chat shows for [running] with [view] open; nothing offline. */
internal fun chatUi(
    running: RunningGame,
    view: ChatView,
    canChat: Boolean,
    otherPlayers: List<OtherPlayerUi>,
    muted: Set<String> = emptySet(),
): ChatUi {
    val server = running.server ?: return ChatUi()
    val you = running.playerId
    return ChatUi(
        active = true,
        button = canChat,
        tray = ChatTrayUi.DEFAULT.takeIf { view.tray && canChat },
        selling = view.selling?.takeIf { canChat }?.let { running.state.sellingSheet(running.player, it) },
        log = if (view.log) {
            val lines = server.chat.unmuted(muted).map { it.ui(you) }
            ChatLogUi(lines, CHAT_LOG_EMPTY.takeIf { lines.isEmpty() })
        } else {
            null
        },
        bubbles = chatBubbles(server.chat, you, otherPlayers.map { it.playerId }.toSet() + you, muted),
        recent = recentChat(server.chat, you, muted),
    )
}
