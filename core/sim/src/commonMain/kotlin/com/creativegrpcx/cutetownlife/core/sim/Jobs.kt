package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/**
 * The side jobs, each with fixed shift start times ([Tunables.shiftStarts]), and the posts' shifts (CTL-967, [post]:
 * [GovernmentTunables.postShiftStarts]; [Tunables.startsOf] reads either).
 */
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

    /** The Village Watch's night patrol, from 18:00 (CTL-967): only for a player holding [Post.WATCH]. */
    WATCH_PATROL,

    /** The health desk, at 08:00 or 13:00 (CTL-967): only for a player holding [Post.HEALTH_WORKER]. */
    HEALTH_DESK,

    /** The town's restaurant, at 11:00 or 17:00 (CTL-995): opens at [TownLevel.TOWN]. */
    RESTAURANT,

    /** The town's repair shop, at 08:00 or 13:00 (CTL-995): opens at [TownLevel.TOWN]. */
    REPAIR_SHOP,

    /** The town's barber shop, at 09:00 or 14:00 (CTL-1032): opens at [TownLevel.TOWN]. */
    BARBER_SHOP,
}

/** The level a town job opens at (CTL-995), or null for a job the village has from the start. */
val Job.townLevel: TownLevel?
    get() = when (this) {
        Job.RESTAURANT, Job.REPAIR_SHOP, Job.BARBER_SHOP -> TownLevel.TOWN
        else -> null
    }

/**
 * What a shift pays a player with [role] at Labor [laborLevel] in a town whose wage index is [wageIndexPermille]
 * (Design Review M1): the rate (₱280, ₱400 as foreman from Labor 4) × index ÷ 1000 × 1.19 for the worker (CTL-851) ×
 * (100 + the mini-game bonus) ÷ 100, in whole numbers and rounded half up once, at the end.
 */
fun Tunables.shiftPay(laborLevel: Int, role: Role?, wageIndexPermille: Int = GameState.WAGE_INDEX_BASE): Long {
    val rate = if (laborLevel >= foremanLaborLevel) foremanRate else shiftRate
    val perk = if (role == Role.WORKER) 100L + workerPayBonusPercent else 100L
    val bonus = 100L + miniGameBonusPercent.coerceIn(0, miniGameBonusMaxPercent)
    val scaled = rate * wageIndexPermille * perk * bonus
    val divisor = GameState.WAGE_INDEX_BASE * 100L * 100L
    return (scaled + divisor / 2) / divisor
}

/** A shift's time and stamina at Labor [laborLevel]: 10% less stamina from level 2, rounded half up. */
fun Tunables.shiftCost(laborLevel: Int): Cost {
    if (laborLevel < laborStaminaLevel) return shiftCost
    val stamina = (shiftCost.stamina * laborShiftStaminaPercent + 50) / 100
    return shiftCost.copy(stamina = stamina)
}

/**
 * One shift of [job] for [actor], starting at their clock: only at the job's start times, at most
 * [Tunables.maxShiftsADay] a day, and it must end by 02:00 (the usual time and stamina check). The pay, from the
 * player's Labor level and the town's wage index, is due at night: it's paid with the night's cash flows
 * ([Player.wagesDue], debt first). The shift gives 30 Labor XP; its stamina follows the Labor level. A post's shift
 * (CTL-967) needs the post ([Rejection.NotYourPost]) and pays from the Fund in Public Service XP ([workedPostShift]).
 * A town job (CTL-995, [Job.townLevel]) is refused [Rejection.JobNotOpen] below its level, then works as a side job.
 */
internal fun GameState.workShift(actor: String, job: Job): Outcome {
    val player = player(actor)
    if (player.shiftsToday >= tunables.maxShiftsADay) return reject(Rejection.ShiftLimitReached(tunables.maxShiftsADay))
    val post = job.post
    if (post != null && player.post != post) return reject(Rejection.NotYourPost(post))
    // The health center closed for want of upkeep pauses the desk (CTL-1030); in a Village the desk has no building.
    if (post == Post.HEALTH_WORKER && townLevel >= TownLevel.TOWN && buildingClosed(TownProject.HEALTH_CENTER)) {
        return reject(Rejection.BuildingClosed(TownProject.HEALTH_CENTER))
    }
    job.townLevel?.let { if (townLevel < it) return reject(Rejection.JobNotOpen(it)) }
    if (player.clock !in tunables.startsOf(job)) return reject(Rejection.NotAStartTime(job, player.clock))
    val level = player.level(Skill.LABOR)
    if (post != null) {
        // A post's shift (CTL-967): the same time, stamina and daily cap, paid out of the Fund tonight.
        val worked = spend(tunables.shiftCost(level), actor) {
            it.copy(
                shiftsToday = it.shiftsToday + 1,
                tally = it.tally.copy(shiftsWorked = it.tally.shiftsWorked + 1),
            ).workedPostShift(this, post)
        }
        if (worked.rejection != null) return worked
        return worked.copy(state = worked.state.copy(onDuty = worked.state.onDuty + (post to date.day)))
    }
    val pay = tunables.shiftPay(level, player.role, wageIndexPermille)
    return spend(tunables.shiftCost(level), actor) {
        it.copy(
            shiftsToday = it.shiftsToday + 1,
            wagesDue = it.wagesDue + pay,
            tally = it.tally.copy(shiftsWorked = it.tally.shiftsWorked + 1),
        ).gainXp(tunables, XpAction.SHIFT)
    }
}

/** The night's payday ([NightStep.CASH_FLOWS]): the day's wages are paid, debt first, and recorded as salary. */
internal fun Player.paidWages(): Player =
    if (wagesDue == 0L) this else earn(wagesDue).flow(MoneyFlow.SALARY, wagesDue).copy(wagesDue = 0)
