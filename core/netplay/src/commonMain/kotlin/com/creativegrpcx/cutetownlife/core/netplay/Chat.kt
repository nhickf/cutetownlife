package com.creativegrpcx.cutetownlife.core.netplay

import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlinx.serialization.Serializable

/**
 * What a chat line can say (D-1004): the five emotes and the six phrases, never free text, so the game needs no chat
 * moderation. Only [SELLING] carries an item, a quality and a price ([chatRefusal]).
 */
@Serializable
enum class ChatId(val emote: Boolean) {
    WAVE(emote = true),
    HEART(emote = true),
    LAUGH(emote = true),
    THUMBS_UP(emote = true),
    COME_HERE(emote = true),
    SELLING(emote = false),
    NEED_HELP(emote = false),
    THANKS(emote = false),
    SEE_YOU_AT_MARKET(emote = false),
    GOOD_MORNING(emote = false),
    GOOD_NIGHT(emote = false),
}

/** One chat line: [id], and for [ChatId.SELLING] the [item], its [quality] and the [price] a unit in pesos. */
@Serializable
data class ChatMessage(val id: ChatId, val item: String? = null, val quality: Quality? = null, val price: Long? = null)

/** Why the host drops a chat line instead of passing it on. */
sealed interface ChatRefusal {
    /** [ChatId.SELLING] without an item, a quality or a price. */
    data object NeedsItem : ChatRefusal

    /** Any other line with an item, a quality or a price. */
    data object NoItemAllowed : ChatRefusal

    /** [itemId] isn't in the catalog. */
    data class UnknownItem(val itemId: String) : ChatRefusal

    /** A price of zero or less. */
    data class InvalidPrice(val price: Long) : ChatRefusal

    /** The player sent a line less than [ChatLimiter.intervalMillis] ago; [waitMillis] until the next may go. */
    data class TooSoon(val waitMillis: Long) : ChatRefusal
}

/** Whether [message] is a line the host passes on (D-1004's dev notes), or why not. The rate is [ChatLimiter]'s. */
fun chatRefusal(message: ChatMessage): ChatRefusal? {
    val item = message.item
    val quality = message.quality
    val price = message.price
    if (message.id != ChatId.SELLING) {
        return if (item != null || quality != null || price != null) ChatRefusal.NoItemAllowed else null
    }
    if (item == null || quality == null || price == null) return ChatRefusal.NeedsItem
    if (Catalog.all.none { it.id == item }) return ChatRefusal.UnknownItem(item)
    if (price <= 0) return ChatRefusal.InvalidPrice(price)
    return null
}

/**
 * At most one chat line every [intervalMillis] a player (D-1004: 2 seconds), counted by the host. Pure: the time is
 * passed in, and [sent] returns the next limiter.
 */
data class ChatLimiter(val intervalMillis: Long = CHAT_INTERVAL_MILLIS, val lastSent: Map<String, Long> = emptyMap()) {
    /** How long [playerId] must still wait at [now] before a line goes (0: it may send). */
    fun waitMillis(playerId: String, now: Long): Long {
        val last = lastSent[playerId] ?: return 0
        return (last + intervalMillis - now).coerceAtLeast(0)
    }

    /** [ChatRefusal.TooSoon] while [playerId] must wait at [now], else null. */
    fun refusal(playerId: String, now: Long): ChatRefusal? =
        waitMillis(playerId, now).takeIf { it > 0 }?.let { ChatRefusal.TooSoon(it) }

    /** The limiter after [playerId] sent a line at [now]. */
    fun sent(playerId: String, now: Long): ChatLimiter = copy(lastSent = lastSent + (playerId to now))

    /** The limiter without [playerId] (they left), so it doesn't grow. */
    fun forget(playerId: String): ChatLimiter = copy(lastSent = lastSent - playerId)

    companion object {
        const val CHAT_INTERVAL_MILLIS: Long = 2_000
    }
}
