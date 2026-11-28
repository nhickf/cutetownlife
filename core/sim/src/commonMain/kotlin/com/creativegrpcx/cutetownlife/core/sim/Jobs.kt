package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/** The side jobs, each with fixed shift start times ([Tunables.shiftStarts]). */
@Serializable
enum class Job {
    /** At the wholesale market, from 05:00. */
    PORTER,

    /** At 07:00 or 13:00. */
    CONSTRUCTION,

    /** Any hour from 10:00 to 16:00. */
    DELIVERY,

    /** At 08:00 or 14:00. */
    CORNER_STORE,
}

/**
 * What a shift pays a player with [role] at Labor [laborLevel]: ₱350 at level 1 plus ₱60 a level (₱890 at 10),
 * 15% more for the worker, rounded half up.
 */
fun Tunables.shiftPay(laborLevel: Int, role: Role?): Long {
    val level = laborLevel.coerceIn(1, maxLaborLevel)
    val base = shiftPayLevel1 + (level - 1) * shiftPayPerLevel
    val percent = if (role == Role.WORKER) 100 + workerPayBonusPercent else 100
    return (base * percent + 50) / 100
}

/** A shift's time and stamina at Labor [laborLevel]: 10% less stamina from level 2, rounded half up. */
fun Tunables.shiftCost(laborLevel: Int): Cost {
    if (laborLevel < laborStaminaLevel) return shiftCost
    val stamina = (shiftCost.stamina * laborShiftStaminaPercent + 50) / 100
    return shiftCost.copy(stamina = stamina)
}

/**
 * One shift of [job] for [actor], starting at their clock: only at the job's start times, and it must end by
 * 02:00 (the usual time and stamina check). The pay comes at once, through [Player.earn] (debt first), and the
 * shift gives 30 Labor XP. Pay and stamina follow the player's Labor level.
 */
internal fun GameState.workShift(actor: String, job: Job): Outcome {
    val player = player(actor)
    if (player.clock !in tunables.shiftStarts.getValue(job)) return reject(Rejection.NotAStartTime(job, player.clock))
    val level = player.level(Skill.LABOR)
    val pay = tunables.shiftPay(level, player.role)
    return spend(tunables.shiftCost(level), actor) {
        it.earn(pay).flow(MoneyFlow.SALARY, pay).gainXp(tunables, XpAction.SHIFT)
    }
}
