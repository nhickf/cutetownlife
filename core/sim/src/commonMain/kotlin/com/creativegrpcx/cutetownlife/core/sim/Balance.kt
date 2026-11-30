package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlinx.serialization.Serializable

/** What one activity takes from the acting player: game [minutes] on the action clock and [stamina]. */
@Serializable
data class Cost(val minutes: Int, val stamina: Int)

/** One wave of stall buyers: [sharePercent] of a day's village demand shops between [start] and [end]. */
@Serializable
data class BuyerWave(val start: Clock, val end: Clock, val sharePercent: Int)

/**
 * The engine's fixed facts and its default numbers. Every tunable number is a [Tunables] field, read from the
 * world's [GameState.tunables]; [DEFAULT] holds the design doc's values. What stays here are scales and mappings,
 * not tuning: changing one would mean a different game, not a what-if.
 */
object Balance {
    /** The design doc's numbers: what a new world uses unless overridden. */
    val DEFAULT = Tunables()

    /** Stamina runs 0..[MAX_STAMINA]; a normal night's sleep refills it. A scale: the costs are tuned against it. */
    const val MAX_STAMINA = 100

    /** Animal happiness runs 0..[MAX_HAPPINESS]. A scale, like stamina. */
    const val MAX_HAPPINESS = 100

    /** Every player's credit score at the start; also the highest it goes (range 0..this). A scale. */
    const val MAX_CREDIT_SCORE = 10

    /**
     * Total XP needed for each level: index 0 is level 1 (0 XP), up to level 10 at 40,000. XP above it is kept.
     * Fixed: a player's level is read from their XP everywhere without a world ([level]); how fast levels come is
     * tuned through [Tunables.xpPerAction].
     */
    val XP_FOR_LEVEL: List<Long> = listOf(0, 100, 350, 1_000, 3_500, 7_500, 13_000, 20_000, 29_000, 40_000)

    /** Each role's core skill: part of what the role is, not a number. */
    val CORE_SKILL: Map<Role, Skill> = mapOf(
        Role.FARMER to Skill.FARMING,
        Role.VENDOR to Skill.BUSINESS,
        Role.BUTCHER to Skill.LIVESTOCK,
        Role.WORKER to Skill.LABOR,
        Role.FISHER to Skill.FISHING,
    )
}
