package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/**
 * A player's rank by net worth (CTL-994, the design doc's Endgame): the highest reached, never lost
 * ([Player.rank]). The pesos each needs are [TownTunables.rankPesos], fixed milestones never inflated.
 */
@Serializable
enum class Rank {
    NEWCOMER,
    KNOWN_AT_MARKET,
    ENTREPRENEUR,
    VILLAGE_TYCOON,
}

/**
 * The growing town's numbers (CTL-994 on, sprint 25), nested at [GovernmentTunables.town] since the Tunables
 * constructor has no slot left. [rankPesos]: the net worth each [Rank] needs (fixed pesos, never inflated).
 */
@Serializable
data class TownTunables(val rankPesos: Map<Rank, Long> = DEFAULT_RANK_PESOS) {
    /** The net worth [rank] needs; a rank missing from [rankPesos] is never reached (NEWCOMER needs 0). */
    fun pesosFor(rank: Rank): Long? = rankPesos[rank] ?: if (rank == Rank.NEWCOMER) 0L else null

    /** The highest rank [netWorth] reaches. */
    fun rankFor(netWorth: Long): Rank =
        Rank.entries.lastOrNull { rank -> pesosFor(rank)?.let { netWorth >= it } == true } ?: Rank.NEWCOMER

    companion object {
        val DEFAULT_RANK_PESOS: Map<Rank, Long> = mapOf(
            Rank.NEWCOMER to 0L,
            Rank.KNOWN_AT_MARKET to 50_000L,
            Rank.ENTREPRENEUR to 250_000L,
            Rank.VILLAGE_TYCOON to 1_000_000L,
        )
    }
}

/**
 * Lifts each player's [Player.rank] to the highest its net worth reaches now ([GameState.netWorth]); a rank is never
 * lowered. Run at the end of each night, before [plaquesEarned] (the Tycoon plaque reads it). Returns the new state
 * and each player id whose rank rose tonight with the rank reached (the highest, when two were crossed at once).
 */
internal fun GameState.ranksReached(): Pair<GameState, Map<String, Rank>> {
    val town = tunables.government.town
    val ups = mutableMapOf<String, Rank>()
    val next = copy(
        players = players.map { player ->
            val reached = town.rankFor(netWorth(player.id))
            if (reached > player.rank) {
                ups[player.id] = reached
                player.copy(rank = reached)
            } else {
                player
            }
        },
    )
    return next to ups
}
