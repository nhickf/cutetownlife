package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.BoardBrainTunables
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor

/**
 * The brain for a player in [role] at [table]: the one factory the balance bots and the game's neighbors share, so a
 * neighbor plays exactly the brain a bot of its role and [difficulty] does. [miner] adds the miner sub-role
 * ([Brain.miner], CTL-704) to a farmer or a worker.
 */
fun brainFor(
    role: Role,
    table: GameTable,
    playerId: String,
    style: Style = Style.CAREFUL,
    styleSeed: Int = 0,
    difficulty: Difficulty? = null,
    sellLive: Boolean = false,
    miner: Boolean = false,
): Brain {
    require(!miner || role == Role.FARMER || role == Role.WORKER) {
        "the miner sub-role layers on a farmer or a worker"
    }
    return when (role) {
        Role.FARMER -> FarmerBrain(table, playerId, style, styleSeed, difficulty)
        Role.VENDOR -> VendorBrain(table, playerId, style, styleSeed, difficulty)
        Role.BUTCHER -> ButcherBrain(table, playerId, style, styleSeed, sellLive, difficulty)
        Role.WORKER -> WorkerBrain(table, playerId, style, styleSeed, difficulty)
        Role.FISHER -> FisherBrain(table, playerId, style, styleSeed, difficulty)
    }.also { it.miner = miner }
}

/**
 * Drives a world's AI neighbors (CTL-313): at the start of each day, before any human acts, every neighbor on
 * [table] ([isNeighbor]) wakes (resting if it passed out), plays its role's brain at its own difficulty and goes to
 * bed, in player order. The night runs once the humans sleep too. Each neighbor's own rolls come from [seed] and its
 * player id, never from the game's stream.
 */
class Neighbors(private val table: GameTable, private val seed: Int) {
    private val brains = mutableMapOf<String, Brain>()

    /** The brain driving neighbor [playerId], made the first time it is needed. */
    fun brain(playerId: String): Brain = brains.getOrPut(playerId) {
        val player = table.state.players.first { it.id == playerId }
        val role = checkNotNull(player.role) { "$playerId has no role to play" }
        brainFor(role, table, playerId, styleSeed = styleSeed(seed, playerId), difficulty = player.difficulty)
    }

    /**
     * Every neighbor's day, in player order; call it each morning before the humans act. With the vendors' afternoon
     * run (CTL-883, [BoardBrainTunables.vendorAfternoonBoard]) every neighbor plays its day first, then each runs its
     * evening errand and goes to bed, so a vendor sees what the others posted today.
     */
    fun playDay() {
        val brains = table.state.players.filter { it.isNeighbor }.map { brain(it.id) }
        if (!table.state.tunables.boardBrains.vendorAfternoonBoard) {
            brains.forEach {
                it.wake()
                it.playDay()
            }
            return
        }
        brains.forEach {
            it.wake()
            it.playDayAwake()
        }
        brains.forEach {
            it.evening()
            it.toBed()
        }
    }

    companion object {
        /** A neighbor's own stream: the world's seed and its player id, so every neighbor rolls differently. */
        fun styleSeed(seed: Int, playerId: String): Int = seed * 1_000 + playerId.hashCode()
    }
}
