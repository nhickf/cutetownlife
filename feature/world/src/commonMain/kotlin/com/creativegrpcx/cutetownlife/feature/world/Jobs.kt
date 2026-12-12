package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.maxStamina
import com.creativegrpcx.cutetownlife.core.sim.post
import com.creativegrpcx.cutetownlife.core.sim.postShiftPay
import com.creativegrpcx.cutetownlife.core.sim.shiftCost
import com.creativegrpcx.cutetownlife.core.sim.shiftPay
import com.creativegrpcx.cutetownlife.core.sim.startsOf
import com.creativegrpcx.cutetownlife.core.sim.townLevel
import com.creativegrpcx.cutetownlife.core.sim.xp
import com.creativegrpcx.cutetownlife.core.ui.jobOpensAtLine
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.postPayLine
import com.creativegrpcx.cutetownlife.core.ui.skillUnlocks

/** An interactable's `use` for the jobs board beside the Village Hall (D-204). */
internal const val JOBS = "jobs"

/** One start time on a job's card: [time] ("13:00") and whether it has [past] already today (shown disabled). */
data class StartChip(val time: String, val past: Boolean)

/**
 * One job on the board (D-204): its [name] and [place], the start [starts], the [pay] and [cost] lines, and the button:
 * [button] says "Work" ([wait] 0), "Wait N min, then work" ([wait] > 0), or, when not [enabled], the reason
 * ("Worked today", "Next: 05:00 tomorrow", "Too tired", "Too late"); [detail] is the sentence a tap on it toasts.
 */
data class JobRow(
    val job: Job,
    val name: String,
    val place: String,
    val starts: List<StartChip>,
    val pay: String,
    val cost: String,
    val button: String,
    val enabled: Boolean,
    val wait: Int = 0,
    val detail: String? = null,
)

/**
 * The jobs board sheet (D-204): the header lines ([clock], [stamina], [labor], the worker's [perk] when there is one,
 * [shifts]) and a [rows] card a job. CTL-866 (D-903): tabs **Jobs** · **Requests** · **Mine (n)**, the [tab] open, and
 * the villagers' [requests].
 */
data class JobsBoard(
    val clock: String,
    val stamina: String,
    val labor: String,
    val perk: String?,
    val shifts: String,
    val rows: List<JobRow>,
    val tab: JobsTab = JobsTab.Jobs,
    val requests: RequestsView? = null,
    /** CTL-968: the post's shift card, listed first under "Your post" while the player holds one; else null. */
    val post: JobRow? = null,
) {
    /** Every card on the Jobs tab: the post's first, then the side jobs. */
    val allRows: List<JobRow> get() = listOfNotNull(post) + rows
}

/** The jobs board for [player] now: what each job pays, costs and when it can be started. */
fun GameState.jobsBoard(player: Player): JobsBoard {
    val t = tunables
    val level = player.level(Skill.LABOR)
    val cost = t.shiftCost(level)
    val pay = pesos(t.shiftPay(level, player.role, wageIndexPermille))
    val done = player.shiftsToday >= t.maxShiftsADay
    val hours = cost.minutes / MINUTES_PER_HOUR

    // The side jobs; the post's shift (CTL-967) gets its own card first (CTL-968), paid from the Fund.
    fun row(job: Job, pay: String, costLine: String): JobRow {
        val starts = t.startsOf(job)
        val next = starts.firstOrNull { it >= player.clock }
        val (name, place) = job.label()
        val wait = next?.let { it.minutes - player.clock.minutes } ?: 0
        // Why it can't be done, most final first: the day's limit, no start left, the stamina, the 02:00 end.
        val opensAt = job.townLevel?.takeIf { townLevel < it }
        // CTL-1031: the Health desk while the health center is closed for want of upkeep.
        val closed = if (job == Job.HEALTH_DESK) healthDeskClosed() else null
        val why: Pair<String, String>? = when {
            // CTL-996: a town job below its level is locked: "Opens at Town level".
            opensAt != null -> jobOpensAtLine(opensAt) to "${jobOpensAtLine(opensAt)}: the village isn't there yet."

            closed != null -> closed

            done -> "Worked today" to "You've worked both shifts today (${t.maxShiftsADay} a day)."

            next == null -> "Next: ${starts.first()} tomorrow" to
                "No $name shift starts any more today. The next is at ${starts.first()} tomorrow."

            player.stamina < cost.stamina ->
                "Too tired" to
                    "Too tired: a shift needs ${cost.stamina} stamina, you have ${player.stamina}."

            next.minutes + cost.minutes > Clock.DAY_LENGTH ->
                "Too late" to
                    "Too late: the $next shift would end after ${Clock.DAY_END}."

            else -> null
        }
        return JobRow(
            job = job,
            name = name,
            place = place,
            starts = starts.map { StartChip(it.toString(), past = it < player.clock) },
            pay = pay,
            cost = costLine,
            button = when {
                why != null -> why.first
                wait > 0 -> "Wait $wait min, then work"
                else -> "Work"
            },
            enabled = why == null,
            wait = if (why == null) wait else 0,
            detail = why?.second,
        )
    }
    // The side jobs, then the town jobs (CTL-996), locked below their level.
    val rows = Job.entries.filter { it in t.shiftStarts || it.townLevel != null }.map {
        row(it, pay, "$hours h · ${cost.stamina} stamina · paid tonight")
    }
    val post = player.post?.let {
        row(
            it.job,
            postPayLine(postShiftPay(player, it)),
            "$hours h · ${cost.stamina} stamina · ${it.skill.xpTag()} XP",
        )
    }
    return JobsBoard(
        clock = "Now ${player.clock}",
        stamina = "Stamina ${player.stamina}/${player.maxStamina(t)}",
        labor = "Labor $level",
        perk = "+${t.workerPayBonusPercent}% pay (worker)".takeIf { player.role == Role.WORKER },
        shifts = if (done) {
            "Both shifts done today"
        } else {
            "Shift ${player.shiftsToday + 1} of ${t.maxShiftsADay}"
        },
        rows = rows,
        post = post,
    )
}

/** A job's name and where it is worked (D-204). */
internal fun Job.label(): Pair<String, String> = when (this) {
    Job.PORTER -> "Porter" to "Wholesale market"
    Job.CONSTRUCTION -> "Construction helper" to "Town project site"
    Job.DELIVERY -> "Delivery rider" to "Around the village"
    Job.CORNER_STORE -> "Corner store helper" to "Corner store"
    Job.WATCH_PATROL -> "Watch patrol" to "Around the village"
    Job.HEALTH_DESK -> "Health desk" to "Village Hall"
    Job.RESTAURANT -> "Restaurant helper" to "Town restaurant"
    Job.REPAIR_SHOP -> "Repair shop helper" to "Repair shop"
    Job.BARBER_SHOP -> "Barber shop helper" to "Barber shop"
}

private const val MINUTES_PER_HOUR = 60

/**
 * What a worked shift shows (D-204): [job] and its hours ([start] to [end]), then the done card's lines: the [pay] due
 * tonight, the [stamina] spent, the [xp] gained, the [levelUps] reached (Labor 2 and 4 say what they give) and the
 * [bar] text with its [barFraction]. [id] is new for each shift, so the screen plays the working card once.
 */
data class ShiftCard(
    val id: Int,
    val job: String,
    val place: String,
    val start: Clock,
    val end: Clock,
    val pay: String,
    val stamina: String,
    val xp: String,
    val levelUps: List<String>,
    val bar: String?,
    val barFraction: Float,
)

/** The card for a shift that took [before] to [after] (the engine's own numbers, read off both states). */
internal fun shiftCard(id: Int, job: Job, before: Player, after: Player, state: GameState): ShiftCard {
    val t = state.tunables
    val (name, place) = job.label()
    // A post's shift (CTL-968) gives its post's XP (Public Service; Health at the desk, CTL-1023) and its pay comes out
    // of the Fund tonight.
    val skill = job.post?.skill ?: Skill.LABOR
    val skillName = skill.label()
    val level = after.level(skill)
    val xp = after.xp(skill)
    val gained = xp - before.xp(skill)
    val core = if (after.role?.let { Balance.CORE_SKILL[it] } ==
        skill
    ) {
        " (core +${t.coreSkillXpBonusPercent}%)"
    } else {
        ""
    }
    // The level-up lines share the skills panel's wording (CTL-811): Labor 2 and 4 say what they give.
    val unlocks = t.skillUnlocks(skill)
    val levels = ((before.level(skill) + 1)..level).map { reached ->
        val got = unlocks.filter { it.level == reached }
        val head = "$skillName level $reached!"
        if (got.isEmpty()) head else "$head " + got.joinToString(" · ") { it.text }
    }
    val paid = (after.wagesDue + after.postPayDue) - (before.wagesDue + before.postPayDue)
    val fund = if (job.post != null) " from the Fund" else ""
    val next = Balance.XP_FOR_LEVEL.getOrNull(level)
    return ShiftCard(
        id = id,
        job = name,
        place = place,
        start = before.clock,
        end = after.clock,
        pay = "+${pesos(paid)} tonight$fund",
        stamina = "−${before.stamina - after.stamina} stamina",
        xp = "+$gained $skillName XP$core",
        levelUps = levels,
        bar = next?.let { "$xp / $it to level ${level + 1}" },
        barFraction = next?.let { (xp.toFloat() / it).coerceIn(0f, 1f) } ?: 1f,
    )
}

/** A post card's XP tag: "Public Service", "Health" (CTL-1023). */
private fun Skill.xpTag(): String = name.split('_').joinToString(" ") { w ->
    w.lowercase().replaceFirstChar { it.uppercase() }
}
