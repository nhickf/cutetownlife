package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Quality

/**
 * What a chat line can say (CTL-991, D-1004): the five emotes and the six phrases, never free text. core:netplay's
 * ChatId as features see it. Only [SELLING] carries an item, a quality and a price.
 */
enum class ChatSay(val emote: Boolean) {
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
    ;

    companion object {
        /** The tray's emote tiles, in D-1004's order (desktop keys 1–5). */
        val EMOTES: List<ChatSay> = entries.filter { it.emote }

        /** The tray's phrase chips, in D-1004's order. */
        val PHRASES: List<ChatSay> = entries.filterNot { it.emote }
    }
}

/** One thing said: [say], and for [ChatSay.SELLING] the catalog [item], its [quality] and the [price] a unit. */
data class ChatSaid(val say: ChatSay, val item: String? = null, val quality: Quality? = null, val price: Long? = null)

/** What a chat log line is: something said, or a player who joined or left (D-1004: those are grey). */
enum class ChatEvent { SAID, JOINED, LEFT }

/**
 * A line of today's chat (CTL-991): [id] grows line by line; the player [playerId] and their [name]; [said] for a
 * [ChatEvent.SAID] line (null for joins and leaves); when it came, [atMillis] on the [WallClock] and [clock], this
 * player's game clock then (the chat log's times). Never saved: the log is today's only.
 */
data class ChatLine(
    val id: Long,
    val playerId: String,
    val name: String,
    val event: ChatEvent,
    val said: ChatSaid?,
    val atMillis: Long,
    val clock: Clock,
)

/** What [GameRepository.say] did. */
sealed interface ChatSent {
    /** Sent to the host, which passes it on to everyone (the sender too). */
    data object Sent : ChatSent

    /** Less than 2 s since this player's last line: wait [waitMillis] (D-1004: "One message every 2 seconds."). */
    data class TooSoon(val waitMillis: Long) : ChatSent

    /** Not a server world, or the connection is down. */
    data object NotConnected : ChatSent

    /** A line the host would drop: SELLING without an item, quality or price (or a price ≤ 0), or another with one. */
    data object Invalid : ChatSent
}

/** The most chat lines a world keeps for the day. */
const val MAX_CHAT_LINES: Int = 200
