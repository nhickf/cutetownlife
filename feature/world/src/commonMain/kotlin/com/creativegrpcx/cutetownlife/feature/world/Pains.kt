package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.CLEAN_UP_PLACE
import com.creativegrpcx.cutetownlife.core.sim.Cost
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GrowingPain
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.cleanUpJoinsThisSeason
import com.creativegrpcx.cutetownlife.core.sim.cleanUpRefusal
import com.creativegrpcx.cutetownlife.core.sim.painsNow
import com.creativegrpcx.cutetownlife.core.sim.polluted
import com.creativegrpcx.cutetownlife.core.sim.risingCosts
import com.creativegrpcx.cutetownlife.core.sim.stallRentNow
import com.creativegrpcx.cutetownlife.core.ui.CLEAN_UP_DONE_TODAY
import com.creativegrpcx.cutetownlife.core.ui.cleanUpTodayLine
import com.creativegrpcx.cutetownlife.core.ui.growingPainLine
import com.creativegrpcx.cutetownlife.core.ui.painEndedNewsLine
import com.creativegrpcx.cutetownlife.core.ui.painNewsLine
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.rentLine

/*
 * Growing pains on screen (CTL-1027, D-1504): the Village Daily's and Today's lines, the river's clean-up spot, the
 * "City prices" rent tag and the night's village lines. The desk's pages are in ChiefDesk.kt.
 */

/** The clean-up spot's interactable kind; its `place` property is the river's name. */
internal const val CLEAN_UP = "cleanup"

/** Clean-up spots' interactable ids, clear of the search (1_950_000), haul (1_960_000) and repair spots'. */
private const val CLEAN_UP_ID_BASE = 1_980_000

/** The effect that plays on the spot after a turn (our art; a missing sprite draws nothing). */
internal const val CLEAN_UP_FX = "FX/Sparkle"

/** True for the clean-up spot. */
internal val Interactable.isCleanUp: Boolean get() = kind == CLEAN_UP

/** One-tile `cleanup` interactables on this map at [tiles] (place name -> tile). */
internal fun TiledMap.cleanUpThings(tiles: Map<String, Tile>): List<Interactable> =
    tiles.entries.mapIndexed { i, (place, tile) ->
        Interactable(CLEAN_UP_ID_BASE + i, place, CLEAN_UP, rectOf(tile), mapOf("use" to CLEAN_UP, "place" to place))
    }

/**
 * The context button at the river's clean-up spot: **Clean up**, Disabled with why ("Done today", "Too tired", "Too
 * late", "From 6:00") from the engine's cleanUpRefusal.
 */
internal fun GameState.cleanUpVerb(player: Player): InReach {
    val pains = tunables.government.town.pains
    val cost = Cost(pains.cleanUpMinutes, pains.cleanUpStamina)
    val blocked = when (val refusal = cleanUpRefusal(player, CLEAN_UP_PLACE)) {
        null -> null

        Rejection.CleanedToday -> Blocked(CLEAN_UP_DONE_TODAY, "You joined the clean-up today. Come back tomorrow.")

        is Rejection.TooTired -> Blocked("Too tired", "Cleaning up takes ${pains.cleanUpStamina} stamina.")

        is Rejection.CleanUpClosed -> if (player.clock < refusal.opens) {
            Blocked("From ${refusal.opens.short()}", "The clean-up starts at ${refusal.opens.short()}.")
        } else {
            Blocked("Too late", "Cleaning up takes ${minutesLabel(cost.minutes)}; it's too late today.")
        }

        else -> Blocked("Not now", refusal.message())
    }
    return InReach(Verb.CleanUp, blocked = blocked, cost = costLabel(cost))
}

/** The Village Daily's lines for the pains running now and the ones that ended last night. */
internal fun GameState.painNews(): List<String> {
    val running = painsNow().sortedBy { it.ordinal }.map { painNewsLine(it) }
    val ended = lastNight?.pains?.ended.orEmpty().map { painEndedNewsLine(it) }
    return running + ended
}

/** Today in the village while the river is polluted: "Clean-up drive at the river: 3 of 5 joined". */
internal fun GameState.cleanUpToday(): String? {
    if (!polluted()) return null
    return cleanUpTodayLine(cleanUpJoinsThisSeason().size, tunables.government.town.pains.cleanUpJoins)
}

/** The stall rent line with the "City prices" tag while costs rise. */
internal fun GameState.stallRentLine(): String = rentLine("Stall rent ${pesos(stallRentNow())} a night", risingCosts())

/** The night summary's village lines for a pain that started or ended tonight. */
internal fun nightPainLines(started: List<GrowingPain>, ended: List<GrowingPain>): List<SummaryLine> =
    started.map { SummaryLine(growingPainLine(it, started = true)) } +
        ended.map { SummaryLine(growingPainLine(it, started = false)) }
