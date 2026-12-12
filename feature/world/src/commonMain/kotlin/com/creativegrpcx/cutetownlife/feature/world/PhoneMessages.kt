package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.unreadNotices
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.initial
import com.creativegrpcx.cutetownlife.core.ui.subtitle
import com.creativegrpcx.cutetownlife.core.ui.title

/** One notice as a bubble: its [text] and whether it was [unread] when the app was built. */
data class MessageBubble(val text: String, val unread: Boolean)

/** A day's notices in a conversation: the [label] ("Rainy 11") and the [bubbles], oldest first. */
data class MessageDay(val label: String, val bubbles: List<MessageBubble>)

/**
 * One sender's thread (CTL-858, D-302): the list row ([title], [initial], the newest notice's [dayLabel] and its
 * [lastLine], how many are [unread]) and the conversation ([subtitle], [days] oldest first, the newest at the bottom).
 * The Village Hall's thread also holds a player Councilor's [vote] card while a proposal is open (CTL-940), pinned
 * above the bubbles; not voted yet, it counts as one unread and is the list row's line.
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
    val vote: CouncilVoteCard? = null,
    val recall: RecallCard? = null,
)

/**
 * The phone's Messages app: a [threads] row per sender that has notices (the newest thread first), the thread [open]
 * (null: the list; wide layouts show the first thread beside it), or [empty] when there is no notice at all.
 */
data class PhoneMessages(val threads: List<MessageThread>, val open: NoticeFrom?, val empty: String?)

internal const val MESSAGES_EMPTY = "No messages yet."

/** Today's newest notice (dated [today]) as a line for the phone home's "Today", or null. */
internal fun Player.noticeToday(today: GameDate): String? = inbox.lastOrNull { it.day == today.day }?.let(::noticeText)

/**
 * The Messages app for [player] with [open] (a sender with notices or the [vote] card) over the list, or the list
 * alone. [vote] is the player's council vote card ([councilVoteCard]; CTL-940), in the Village Hall's thread.
 */
internal fun phoneMessages(
    player: Player,
    open: NoticeFrom?,
    vote: CouncilVoteCard? = null,
    recall: RecallCard? = null,
    nameOf: (String) -> String? = { null },
): PhoneMessages {
    val unread = player.unreadNotices().toSet()
    val threads = NoticeFrom.entries.mapNotNull { from ->
        val notices = player.inbox.filter { it.from == from }
        val card = vote.takeIf { from == NoticeFrom.VILLAGE_HALL }
        val recallCard = recall.takeIf { from == NoticeFrom.VILLAGE_HALL }
        val newest = notices.lastOrNull()
        if (newest == null && card == null && recallCard == null) return@mapNotNull null
        val waiting = card?.canVote == true
        val recallWaiting = recallCard?.canVote == true
        // The row's line: a vote waiting first, then a recall waiting, then the newest notice, else a card's line.
        val pinned = (card?.lines ?: recallCard?.lines)?.drop(1)?.first()
        MessageThread(
            from = from,
            title = from.title,
            initial = from.initial,
            subtitle = from.subtitle,
            dayLabel = card?.day ?: recallCard?.day ?: GameDate(newest!!.day).dayLabel,
            lastLine = when {
                waiting -> card!!.lines.drop(1).first()
                recallWaiting -> recallCard!!.lines.drop(1).first()
                newest == null -> pinned!!
                else -> player.noticeText(newest, nameOf)
            },
            unread = notices.count { it in unread } + (if (waiting) 1 else 0) + if (recallWaiting) 1 else 0,
            days = notices.groupBy { it.day }.map { (day, group) ->
                MessageDay(
                    GameDate(day).dayLabel,
                    group.map {
                        MessageBubble(player.noticeText(it, nameOf), it in unread)
                    },
                )
            },
            vote = card,
            recall = recallCard,
        )
    }.sortedByDescending { thread ->
        if (thread.vote != null || thread.recall != null) {
            Int.MAX_VALUE
        } else {
            player.inbox.last { it.from == thread.from }.day
        }
    }
    return PhoneMessages(
        threads = threads,
        open = open?.takeIf { from -> threads.any { it.from == from } },
        empty = MESSAGES_EMPTY.takeIf { threads.isEmpty() },
    )
}
