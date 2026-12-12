package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Helpers
import com.creativegrpcx.cutetownlife.core.sim.HelpersStopped
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerNight
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.helperWages
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

// Leaving with helpers, and while you were away (CTL-990, D-1003).

/** The three helpers a leaving player may hire (D-1003; core:sim's [Helpers]). */
enum class HelperKind { FARMHAND, ANIMAL_KEEPER, STALL_KEEPER }

/** One helper's tick on the leave sheet: [title], its [price] a day, what it [does], and whether it is [ticked]. */
data class HelperRowUi(
    val kind: HelperKind,
    val title: String,
    val price: String,
    val does: String,
    val ticked: Boolean,
)

/**
 * The pause menu's **Leave game** sheet (D-1003): the [intro], a row a helper, the [total] a day, the [wallet] and how
 * many days it pays for, the [limit] line, and [leaving] while the helpers are hired and the player goes away.
 */
data class LeaveSheetUi(
    val intro: String,
    val rows: List<HelperRowUi>,
    val total: String,
    val wallet: String,
    val limit: String,
    val leaving: Boolean = false,
) {
    val title: String get() = LEAVE_TITLE
}

/** What the VM keeps while the leave sheet is open: the ticks and whether the leave is under way. */
internal data class LeaveChoice(
    val farmhand: Boolean,
    val animalKeeper: Boolean,
    val stallKeeper: Boolean,
    val leaving: Boolean = false,
) {
    val helpers: Helpers get() = Helpers(farmhand, animalKeeper, stallKeeper)

    fun toggled(kind: HelperKind): LeaveChoice = when (kind) {
        HelperKind.FARMHAND -> copy(farmhand = !farmhand)
        HelperKind.ANIMAL_KEEPER -> copy(animalKeeper = !animalKeeper)
        HelperKind.STALL_KEEPER -> copy(stallKeeper = !stallKeeper)
    }

    companion object {
        /** The helpers ticked first: the ones with something to look after (plots, animals, a stall). */
        fun startFor(player: Player): LeaveChoice = LeaveChoice(
            farmhand = player.plots.isNotEmpty(),
            animalKeeper = player.animals.isNotEmpty(),
            stallKeeper = player.stall != null,
        )
    }
}

internal const val LEAVE_TITLE = "Leave game"
internal const val LEAVE_FAILED = "Couldn't reach the host. You're still in the game."

/** The leave sheet for [player] in [village] with [choice] ticked: the prices are the engine's wages, inflated. */
internal fun GameState.leaveSheet(player: Player, village: String, choice: LeaveChoice): LeaveSheetUi {
    val h = tunables.helpers
    fun price(helpers: Helpers) = helperWages(helpers)
    val rows = listOf(
        HelperRowUi(
            HelperKind.FARMHAND,
            "Farmhand",
            "${pesos(price(Helpers(farmhand = true)))} a day",
            "Waters and harvests into storage.",
            choice.farmhand,
        ),
        HelperRowUi(
            HelperKind.ANIMAL_KEEPER,
            "Animal keeper",
            "${pesos(price(Helpers(animalKeeper = true)))} a day",
            "Feeds your animals. No breeding.",
            choice.animalKeeper,
        ),
        HelperRowUi(
            HelperKind.STALL_KEEPER,
            "Stall keeper",
            "${pesos(price(Helpers(stallKeeper = true)))} a day + ${h.stallKeeperCutPercent}%",
            "Sells at your prices, about ${h.stallKeeperSalesPercent}% as much. No haggling.",
            choice.stallKeeper,
        ),
    )
    val total = price(choice.helpers)
    val days = if (total > 0) player.cash / total else null
    return LeaveSheetUi(
        intro = "Your house, stall and goods stay in $village. Who looks after things while you're away?",
        rows = rows,
        total = if (total > 0) "Helpers: ${pesos(total)} a day" else "No helpers: things wait for you.",
        wallet = if (days != null) {
            "Wallet ${pesos(player.cash)} · pays for $days ${if (days == 1L) "day" else "days"}"
        } else {
            "Wallet ${pesos(player.cash)}"
        },
        limit = "Helpers stop when the money runs out, or after ${h.maxAwayDays} days away.",
        leaving = choice.leaving,
    )
}

/** One away night on the card: its date, what the helpers did, and their wages that night (null: none paid). */
data class AwayNightUi(val title: String, val lines: List<String>, val wages: String?)

/**
 * While you were away (D-1003), on coming back: the days missed, each night's helpers, their wages in all, why they
 * stopped, Between players, the village's news and, after 7 days, the On hold section ([onHold]).
 */
data class AwayCardUi(
    val missed: String,
    val nights: List<AwayNightUi>,
    val wages: String?,
    val stopped: String?,
    val between: List<String>,
    val news: List<String>,
    val onHold: String?,
) {
    val title: String get() = AWAY_TITLE
}

internal const val AWAY_TITLE = "While you were away"
internal const val ON_HOLD_TITLE = "On hold"

/** The On hold section's words (D-1003), with the helpers' [days] from the tunables. */
internal fun onHoldLine(days: Int): String = "Helpers stopped after $days days. Your crops stopped growing and the " +
    "village fed your animals for free. Everything starts again today."
internal const val NO_HELPERS_LINE = "No helpers."
internal const val QUIET_NEWS = "Quiet days in the village."

/**
 * The away card from the nights the host handed back ([nights], oldest first, the last one last night), in [world]
 * now; null when there are none. A night's date counts back from yesterday by its away day.
 */
internal fun awayCard(nights: List<PlayerNight>, world: GameState): AwayCardUi? {
    if (nights.isEmpty()) return null
    val lastAway = nights.mapNotNull { it.helpers?.awayDay }.maxOrNull() ?: nights.size
    val yesterday = world.date.day - 1
    fun dateOf(index: Int, night: PlayerNight): GameDate {
        val awayDay = night.helpers?.awayDay ?: (lastAway - (nights.size - 1 - index))
        return GameDate((yesterday - (lastAway - awayDay)).coerceAtLeast(1))
    }
    val first = GameDate((yesterday - lastAway + 1).coerceAtLeast(1))
    val missed = if (lastAway == 1) {
        "You missed 1 day (${first.dayLabel})."
    } else {
        "You missed $lastAway days (${first.dayLabel} to ${GameDate(yesterday.coerceAtLeast(1)).dayLabel})."
    }
    val shown = nights.withIndex().filter { it.value.helpers?.onHold != true }.map { (i, night) ->
        AwayNightUi(
            dateOf(i, night).dayLabel,
            night.awayLines(),
            night.helpers?.wages?.takeIf { it > 0 }?.let {
                "Wages ${pesos(it)}"
            },
        )
    }
    val wages = nights.sumOf { it.helpers?.wages ?: 0L }
    val stoppedAt = nights.withIndex().firstOrNull { it.value.helpers?.stopped == HelpersStopped.NO_MONEY }
    val between = betweenPlayers(nights.flatMap { it.boardTrades }, world).map { it.label }
    val news = world.newsLines() + world.projectNews() + world.painNews() + world.upkeepNews()
    return AwayCardUi(
        missed = missed,
        nights = shown,
        wages = wages.takeIf { it > 0 }?.let { "Helpers' wages: ${pesos(it)}" },
        stopped = stoppedAt?.let { (i, night) ->
            "Helpers stopped on ${dateOf(i, night).dayLabel}: not enough cash for their wages."
        },
        between = between,
        news = news.ifEmpty { listOf(QUIET_NEWS) },
        onHold = onHoldLine(world.tunables.helpers.maxAwayDays).takeIf { nights.any { it.helpers?.onHold == true } },
    )
}

/** What a night's helpers did, a line each: watered, harvested, fed, eggs, listed, the stall's sales. */
private fun PlayerNight.awayLines(): List<String> {
    val h = helpers
    val lines = buildList {
        if (h != null) {
            if (h.watered > 0) add("Watered ${h.watered} ${if (h.watered == 1) "plot" else "plots"}")
            h.harvested.filterValues { it > 0 }.forEach { (id, units) -> add("Harvested ${units(id, units)}") }
            if (h.fed > 0) add("Fed ${h.fed} ${if (h.fed == 1) "animal" else "animals"}")
            if (h.eggs > 0) add("${h.eggs} ${if (h.eggs == 1L) "egg" else "eggs"} laid")
            h.listed.filterValues { it > 0 }.forEach { (id, units) -> add("Listed ${units(id, units)}") }
            if (h.stopped == HelpersStopped.NO_MONEY) add("Stopped: not enough cash for their wages")
        }
        val sold = sales.filter { !it.festival && it.sold > 0 }
        if (sold.isNotEmpty()) add("Stall sold ${pesos(sold.sumOf { it.income })}")
    }
    return lines.ifEmpty { listOf(NO_HELPERS_LINE) }
}

/** "12 kg tomato", "4 egg" style: the count with its unit and the item's name. */
private fun units(itemId: String, count: Long): String {
    val unit = if (Catalog.item(itemId).unit == ItemUnit.KG) " kg" else ""
    return "$count$unit ${itemName(itemId).lowercase()}"
}
