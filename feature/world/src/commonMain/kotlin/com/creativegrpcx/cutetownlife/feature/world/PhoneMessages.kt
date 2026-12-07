package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.unreadNotices
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.initial
import com.creativegrpcx.cutetownlife.core.ui.subtitle
import com.creativegrpcx.cutetownlife.core.ui.text
import com.creativegrpcx.cutetownlife.core.ui.title

/** One notice as a bubble: its [text] and whether it was [unread] when the app was built. */
data class MessageBubble(val text: String, val unread: Boolean)

/** A day's notices in a conversation: the [label] ("Rainy 11") and the [bubbles], oldest first. */
data class MessageDay(val label: String, val bubbles: List<MessageBubble>)

/**
 * One sender's thread (CTL-858, D-302): the list row ([title], [initial], the newest notice's [dayLabel] and its
 * [lastLine], how many are [unread]) and the conversation ([subtitle], [days] oldest first, the newest at the bottom).
 */
data class MessageThread(
    val from: NoticeFrom,
    val title: String,
    val initial: String,
    val subtitle: String,
    val dayLabel: String,
    val lastLine: String,
    val unread: Int,
    val days: List<MessageDay>,
)

/**
 * The phone's Messages app: a [threads] row per sender that has notices (the newest thread first), the thread [open]
 * (null: the list; wide layouts show the first thread beside it), or [empty] when there is no notice at all.
 */
data class PhoneMessages(val threads: List<MessageThread>, val open: NoticeFrom?, val empty: String?)

internal const val MESSAGES_EMPTY = "No messages yet."

/** The tile's badge: how many notices are unread, null at 0. */
internal fun Player.messagesBadge(): String? = unreadNotices().size.takeIf { it > 0 }?.toString()

/** Today's newest notice (dated [today]) as a line for the phone home's "Today", or null. */
internal fun Player.noticeToday(today: GameDate): String? = inbox.lastOrNull { it.day == today.day }?.text()

/** The Messages app for [player] with [open] (a sender with notices) over the list, or the list alone. */
internal fun phoneMessages(player: Player, open: NoticeFrom?): PhoneMessages {
    val unread = player.unreadNotices().toSet()
    val threads = NoticeFrom.entries.mapNotNull { from ->
        val notices = player.inbox.filter { it.from == from }
        val newest = notices.lastOrNull() ?: return@mapNotNull null
        MessageThread(
            from = from,
            title = from.title,
            initial = from.initial,
            subtitle = from.subtitle,
            dayLabel = GameDate(newest.day).dayLabel,
            lastLine = newest.text(),
            unread = notices.count { it in unread },
            days = notices.groupBy { it.day }.map { (day, group) ->
                MessageDay(GameDate(day).dayLabel, group.map { MessageBubble(it.text(), it in unread) })
            },
        )
    }.sortedByDescending { thread -> player.inbox.last { it.from == thread.from }.day }
    return PhoneMessages(
        threads = threads,
        open = open?.takeIf { from -> threads.any { it.from == from } },
        empty = MESSAGES_EMPTY.takeIf { threads.isEmpty() },
    )
}
