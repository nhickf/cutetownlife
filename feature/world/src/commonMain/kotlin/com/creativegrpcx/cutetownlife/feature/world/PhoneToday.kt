package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.foodCartsToday
import com.creativegrpcx.cutetownlife.core.sim.openRequests
import com.creativegrpcx.cutetownlife.core.sim.requestsTakenBy
import com.creativegrpcx.cutetownlife.core.sim.startsOf
import com.creativegrpcx.cutetownlife.core.sim.weddingToday
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMiddle
import com.creativegrpcx.cutetownlife.core.sim.yesterdayMiddle
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.postShiftTodayLine

internal const val VILLAGE_TODAY_QUIET = "A quiet day in the village."

/** A wholesale price this much of yesterday's (in percent) or more is a spike worth a line. */
internal const val PRICE_SPIKE_PERCENT = 120

private const val MAX_VILLAGE_LINES = 5

/**
 * The phone home's "Today in the village" lines for [player] (CTL-880): open requests, the requests due today, a
 * birthday, a festival or payday, the biggest price spike at the market, a contract due and the town project's bar
 * (CTL-933). At most five; one quiet
 * line when there is nothing.
 */
internal fun GameState.villageToday(player: Player): List<String> {
    val lines = buildList {
        weddingToday(player.id)?.let { add(weddingLine(it.villagerId, it.place, today = true)) }
        // CTL-1019: the evening Trades class while one is left today.
        tradesClassLine(player)?.let(::add)
        // CTL-968: the post's shift while it is unworked today.
        postShiftToday(player)?.let(::add)
        // CTL-1027: the river's clean-up drive while it is polluted.
        cleanUpToday()?.let(::add)
        val open = openRequests().size
        if (open > 0) add(if (open == 1) "1 request on the board" else "$open requests on the board")
        val due = requestsTakenBy(player.id).count { it.dueDay == date.day }
        if (due > 0) add(if (due == 1) "You have 1 request due today" else "You have $due requests due today")
        Calendar.birthdaysOn(date).filter { it.present }.forEach { add("It's ${it.name}'s birthday") }
        // No calendar events in a world with economy events off: no festival either (see festivalLine).
        if (tunables.economyEvents != EventFrequency.OFF) {
            Calendar.festivalOn(date)?.let {
                // CTL-927: on a food-cart day the festival stalls are for rent from the carts' opening.
                val stalls = if (foodCartsToday()) " · ${FESTIVAL_STALL_LINE.lowercase()}" else ""
                add("${it.name} today$stalls")
            }
        }
        votingLine()?.let { add(it) }
        // CTL-999: the day before the regional fair, from Town.
        fairTomorrow()?.let(::add)
        // CTL-940: a player Councilor's vote today.
        councilVoteToday(player)?.let(::add)
        if (Calendar.isPayday(date)) add("Payday: the market is busy")
        priceSpike()?.let(::add)
        contractLine(player)?.let(::add)
        // CTL-933: the town project bar ("Road repair: 61% funded", "building, 3 days left").
        projectBarLine()?.let(::add)
    }
    return lines.take(MAX_VILLAGE_LINES).ifEmpty { listOf(VILLAGE_TODAY_QUIET) }
}

/**
 * "Your Watch shift: 18:00" (CTL-968): the post's starts still ahead today while the player has worked no shift of it
 * today ([Player.postPayDue] is 0 until the night pays it); null without a post or a start left.
 */
internal fun GameState.postShiftToday(player: Player): String? {
    val post = player.post ?: return null
    if (player.postPayDue > 0) return null
    val starts = tunables.startsOf(post.job).filter { it >= player.clock }
    if (starts.isEmpty()) return null
    return postShiftTodayLine(post, starts.map { it.toString() })
}

/** "Tomato up 25% at the market": the traded good furthest above yesterday's middle, from [PRICE_SPIKE_PERCENT]. */
private fun GameState.priceSpike(): String? {
    val spikes = Wholesale.goods(tunables).sorted().mapNotNull { id ->
        val before = yesterdayMiddle(id)?.takeIf { it > 0 } ?: return@mapNotNull null
        val now = wholesaleMiddle(id)
        if (now * 100 >= before * PRICE_SPIKE_PERCENT) id to (now - before) * 100 / before else null
    }
    val top = spikes.maxByOrNull { it.second } ?: return null
    return "${itemName(top.first)} up ${top.second}% at the market"
}

/** A signed contract of [player]: the seller's delivery due tonight, else a contract that ends today. */
private fun GameState.contractLine(player: Player): String? {
    val mine = contracts.filter {
        it.signed && (it.seller == player.id || it.buyer == player.id) && date.day in it.firstDay..it.lastDay
    }
    mine.firstOrNull { it.seller == player.id }?.let {
        return "Contract: ${it.kgPerDay} kg ${itemName(it.itemId).lowercase()} due tonight"
    }
    return if (mine.any { it.lastDay == date.day }) "Contract ends today" else null
}
