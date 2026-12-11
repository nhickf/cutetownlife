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

/**
 * The activities that give XP, each in one [skill] (Design Review B5). Each pays [Tunables.xpPerAction] per unit:
 * per plot, per animal fed, per product collected, per animal butchered, per unit sold, per trade, per shift.
 * Repeats are counted per unit and per day.
 */
@Serializable
enum class XpAction(val skill: Skill) {
    PLANT(Skill.FARMING),
    WATER(Skill.FARMING),
    HARVEST(Skill.FARMING),

    /** Per animal fed. */
    FEED(Skill.LIVESTOCK),

    /** Per product collected (an egg laid overnight). */
    COLLECT(Skill.LIVESTOCK),

    /** Per animal butchered. */
    BUTCHER(Skill.LIVESTOCK),
    STOCK_STALL(Skill.BUSINESS),

    /** Per unit sold at the stall (paid with the night's sales). */
    SELL(Skill.BUSINESS),

    /** Per haggle (haggles don't exist yet: nothing pays it). */
    HAGGLE(Skill.BUSINESS),
    WHOLESALE_TRADE(Skill.BUSINESS),
    SHIFT(Skill.LABOR),

    /** Per cast that nothing bit (Design Review F1: 1 XP). */
    CAST(Skill.FISHING),

    /** Per fish landed (CTL-701; CTL-702 back-solves it with the fisher brain). */
    CATCH(Skill.FISHING),

    /** Per swing at a quarry node or a cave rock (CTL-703; CTL-704 back-solves it). */
    MINE(Skill.MINING),

    /** Per portion cooked (CTL-886); its XP is [CookingTunables.xpPerPortion], not in [Tunables.xpPerAction]. */
    COOK(Skill.COOKING),

    /** Per passenger driven (CTL-1008); its XP is [TransportTunables.driveXp], not in [Tunables.xpPerAction]. */
    DRIVE(Skill.LABOR),
}

/**
 * XP one unit of [action] gives: [Tunables.xpPerAction], or [CookingTunables.xpPerPortion] for [XpAction.COOK] and
 * [TransportTunables.driveXp] for [XpAction.DRIVE].
 */
fun Tunables.xpFor(action: XpAction): Long = when (action) {
    XpAction.COOK -> cooking.xpPerPortion
    XpAction.DRIVE -> transport.driveXp
    else -> xpPerAction.getValue(action)
}

/** XP is kept in thousandths of a point, so half XP and the +25% core bonus add up exactly. */
private const val MILLI = 1_000L

/** Milli-XP a whole XP ([Player.skillMilliXp]'s unit), for the next generation's inherited skills (CTL-973). */
internal const val XP_MILLI: Long = MILLI

/** The level that [xp] total XP reaches, 1..10. */
fun levelFor(xp: Long): Int = Balance.XP_FOR_LEVEL.count { xp >= it }

/** The player's total XP in [skill], rounded down to whole points. */
fun Player.xp(skill: Skill): Long = (skillMilliXp[skill] ?: 0L) / MILLI

/** The player's level in [skill], 1..10. */
fun Player.level(skill: Skill): Int = levelFor(xp(skill))

/**
 * XP for [units] of [action] (one plot, animal, product, unit sold…): its [Tunables.xpPerAction] each, halved for
 * the units past [Tunables.fullXpRepeatsADay] of the same action today, and +25% in the role's core skill. Work
 * done [automated] pays [Tunables.automatedXpPercent] of that. Counts the repeats.
 */
internal fun Player.gainXp(t: Tunables, action: XpAction, units: Int = 1, automated: Boolean = false): Player {
    if (units <= 0) return this
    val done = actionsToday[action] ?: 0
    val full = (t.fullXpRepeatsADay - done).coerceIn(0, units)
    val base = t.xpFor(action) * MILLI
    val earned = base * full + base * (units - full) * t.repeatXpPercent / 100
    val milli = if (automated) earned * t.automatedXpPercent / 100 else earned
    return addXp(t, action.skill, milli).copy(actionsToday = actionsToday + (action to done + units))
}

/**
 * The tutorial bonus (Design Review B5): [Tunables.tutorialBonusXp] in the role's core skill on a new player's first
 * day, so a new player reaches level 2 that day. Flat: the core skill's +25% doesn't apply to it.
 */
fun Player.withTutorialBonus(t: Tunables): Player {
    val skill = role?.let { Balance.CORE_SKILL[it] } ?: return this
    return copy(skillMilliXp = skillMilliXp + (skill to (skillMilliXp[skill] ?: 0L) + t.tutorialBonusXp * MILLI))
}

/** A good-result bonus of [xp] in [skill] (+25% in the core skill); not counted as a repeat. */
internal fun Player.gainBonusXp(t: Tunables, skill: Skill, xp: Long): Player = addXp(t, skill, xp * MILLI)

/** [xp] in [skill] as it is: no core-skill bonus, not counted as a repeat (CTL-1017's Trades XP). */
internal fun Player.gainPlainXp(skill: Skill, xp: Long): Player =
    copy(skillMilliXp = skillMilliXp + (skill to (skillMilliXp[skill] ?: 0L) + xp * MILLI))

private fun Player.addXp(t: Tunables, skill: Skill, milli: Long): Player {
    val core = role?.let { Balance.CORE_SKILL[it] } == skill
    val earned = if (core) milli * (100 + t.coreSkillXpBonusPercent) / 100 else milli
    return copy(skillMilliXp = skillMilliXp + (skill to (skillMilliXp[skill] ?: 0L) + earned))
}
