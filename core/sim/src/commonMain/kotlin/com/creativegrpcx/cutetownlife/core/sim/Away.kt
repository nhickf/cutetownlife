package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/** A player away from a server world since [day] ([com.creativegrpcx.cutetownlife.core.model.GameDate.day], CTL-979). */
@Serializable
data class AwaySince(val day: Int)

/**
 * The players the shared day waits for (CTL-979, D-1003): humans who are neither asleep nor away, in player order. The
 * Sleeping screen lists them and the server's day timer runs while any is left. AI neighbours finish their day at its
 * start, so they never appear once they have played.
 */
fun dayWaitsFor(state: GameState): List<String> =
    state.players.filter { it.human && it.bedtime == null && it.away == null }.map { it.id }

/**
 * True when the night may resolve (CTL-979): every player is asleep or away, and at least one human is here (asleep)
 * unless the world has no humans at all. A world with every human away doesn't advance: nobody plays, nothing to wait
 * for. Offline (nobody ever away) this is "every player is asleep", as before.
 */
internal fun GameState.nightDue(): Boolean = players.all { it.bedtime != null || it.away != null } &&
    (players.none { it.human } || players.any { it.human && it.away == null })

/**
 * The night, when [nightDue]: an away player still up goes to bed at their own clock first (never passing out, so they
 * wake by the usual rules), then [endDay]. Otherwise the state as it is.
 */
internal fun GameState.nightIfDue(): GameState {
    if (!nightDue()) return this
    val tucked = players.map { if (it.bedtime == null) it.copy(bedtime = Bedtime(it.clock, passedOut = false)) else it }
    return copy(players = tucked).endDay()
}

/**
 * [Action.SetAway]: [deviceId]'s player is away from today (kept from the first day while already away) or back. No
 * clock. Going away may let the night resolve ([nightIfDue]); coming back never does.
 */
internal fun GameState.setAway(deviceId: String, away: Boolean): Outcome {
    val player = playerFor(deviceId) ?: return reject(Rejection.NoSuchDevice(deviceId))
    // Back: the away nights go to the screen and the player's list empties (CTL-980).
    if (!away) {
        return Outcome(
            updatePlayer(player.id) {
                it.copy(away = null, awayNights = emptyList())
            },
            awayNights = player.awayNights,
        )
    }
    val gone = updatePlayer(player.id) { it.copy(away = it.away ?: AwaySince(date.day)) }
    return Outcome(gone.nightIfDue())
}

/**
 * [Action.TimeUp]: the host's day timer ran out for [deviceId]'s player, who goes to bed at their own clock (never
 * passing out; a wake choice, a cave-in warning or a haggle doesn't hold it). The night resolves once nobody else is up.
 */
internal fun GameState.timeUp(deviceId: String): Outcome {
    val player = playerFor(deviceId) ?: return reject(Rejection.NoSuchDevice(deviceId))
    if (player.bedtime != null) return reject(Rejection.Asleep)
    return Outcome(goToBed(player.id, passedOut = false))
}
