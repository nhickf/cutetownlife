package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/** The eleven skills. Each levels 1..10 from total XP ([Balance.XP_FOR_LEVEL]); some levels unlock things. */
@Serializable
enum class Skill {
    FARMING,
    LIVESTOCK,
    BUSINESS,
    FISHING,
    MINING,
    LABOR,
    TRADES,
    TECH,
    PUBLIC_SERVICE,
    HEALTH,
    COOKING,
}

/** The activities that give XP, each in one [skill]; repeats of each are counted per day. */
@Serializable
enum class XpAction(val skill: Skill) {
    PLANT(Skill.FARMING),
    WATER(Skill.FARMING),
    HARVEST(Skill.FARMING),
    FEED(Skill.LIVESTOCK),
    BUTCHER(Skill.LIVESTOCK),
    STOCK_STALL(Skill.BUSINESS),
    WHOLESALE_TRADE(Skill.BUSINESS),
    SHIFT(Skill.LABOR),
}

/** XP is kept in thousandths of a point, so half XP and the +25% core bonus add up exactly. */
private const val MILLI = 1_000L

/** The level that [xp] total XP reaches, 1..10. */
fun levelFor(xp: Long): Int = Balance.XP_FOR_LEVEL.count { xp >= it }

/** The player's total XP in [skill], rounded down to whole points. */
fun Player.xp(skill: Skill): Long = (skillMilliXp[skill] ?: 0L) / MILLI

/** The player's level in [skill], 1..10. */
fun Player.level(skill: Skill): Int = levelFor(xp(skill))

/**
 * XP for one [action]: its [Balance.XP_PER_ACTION], halved once the same action passed
 * [Balance.FULL_XP_REPEATS_A_DAY] today, and +25% in the role's core skill. Counts the repeat.
 */
internal fun Player.gainXp(action: XpAction): Player {
    val done = actionsToday[action] ?: 0
    val halved = done >= Balance.FULL_XP_REPEATS_A_DAY
    val base = Balance.XP_PER_ACTION.getValue(action) * MILLI
    val milli = if (halved) base * Balance.REPEAT_XP_PERCENT / 100 else base
    return addXp(action.skill, milli).copy(actionsToday = actionsToday + (action to done + 1))
}

/** A good-result bonus of [xp] in [skill] (+25% in the core skill); not counted as a repeat. */
internal fun Player.gainBonusXp(skill: Skill, xp: Long): Player = addXp(skill, xp * MILLI)

private fun Player.addXp(skill: Skill, milli: Long): Player {
    val core = role?.let { Balance.CORE_SKILL[it] } == skill
    val earned = if (core) milli * (100 + Balance.CORE_SKILL_XP_BONUS_PERCENT) / 100 else milli
    return copy(skillMilliXp = skillMilliXp + (skill to (skillMilliXp[skill] ?: 0L) + earned))
}
