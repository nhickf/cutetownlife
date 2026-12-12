package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlinx.serialization.Serializable

/**
 * The village's two public posts (CTL-967, D-1401; DECISIONS 2026-12-10): a player with reputation applies at the
 * Village Hall ([Action.ApplyForPost]) and then works its [job] like a side job, paid out of the Village Fund. Any number
 * of players may hold the same post (Tomas and Ivy, villagers, keep theirs).
 */
@Serializable
enum class Post(val job: Job, val skill: Skill) {
    /** Night patrols from 18:00: a patrol worked today keeps thieves away from every house that night. */
    WATCH(Job.WATCH_PATROL, Skill.PUBLIC_SERVICE),

    /**
     * The health desk at 08:00 or 13:00: a shift worked today keeps colds away that night and cures the worker. Its XP
     * is Health's (CTL-1023).
     */
    HEALTH_WORKER(Job.HEALTH_DESK, Skill.HEALTH),
}

/** The post whose shift [this] is, or null for a side job anyone works (CTL-967). */
val Job.post: Post?
    get() = Post.entries.firstOrNull { it.job == this }

/**
 * The start times of [job]: a side job's [Tunables.shiftStarts], a post's [GovernmentTunables.postShiftStarts]
 * (CTL-967), a town job's [TownTunables.townJobStarts] (CTL-995). The brains read only [Tunables.shiftStarts], so they
 * never try a post's shift or a town job.
 */
fun Tunables.startsOf(job: Job): List<Clock> =
    shiftStarts[job] ?: government.postShiftStarts[job] ?: government.town.townJobStarts[job].orEmpty()

/** What one post shift pays today (CTL-967): [GovernmentTunables.postShiftPesos] × the wage index ÷ 1000, half up. */
fun GameState.postShiftPay(): Long {
    val scaled = tunables.government.postShiftPesos * wageIndexPermille
    return (scaled + GameState.WAGE_INDEX_BASE / 2) / GameState.WAGE_INDEX_BASE
}

/** True when a shift of [post] was worked on [day] (CTL-967, [GameState.onDuty]). */
fun GameState.postWorked(post: Post, day: Int = date.day): Boolean = onDuty[post] == day

/** The players holding [post] (CTL-967), in player order. */
fun GameState.postHolders(post: Post): List<Player> = players.filter { it.post == post }

/** Why [player] can't apply for [post] now, or null when they can (CTL-967, [Action.ApplyForPost]). */
fun GameState.applyForPostRefusal(player: Player, @Suppress("UNUSED_PARAMETER") post: Post): Rejection? {
    val g = tunables.government
    return when {
        !player.human -> Rejection.HumansOnly
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)
        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)
        player.reputation < g.postMinReputation -> Rejection.ReputationTooLow(g.postMinReputation, player.reputation)
        player.post != null -> Rejection.HasPost(player.post)
        else -> null
    }
}

/** Why [player] can't leave a post, or null when they can (CTL-967, [Action.LeavePost]). */
fun leavePostRefusal(player: Player): Rejection? = if (player.post == null) Rejection.NoPost else null

/** [Action.ApplyForPost]: [actor] holds [post] from now on. Free; no clock or stamina (CTL-967). */
internal fun GameState.applyForPost(actor: String, post: Post): Outcome {
    applyForPostRefusal(player(actor), post)?.let { return reject(it) }
    return Outcome(updatePlayer(actor) { it.copy(post = post) })
}

/** [Action.LeavePost]: [actor] gives the post up, any time; the shifts counted toward reputation stay (CTL-967). */
internal fun GameState.leavePost(actor: String): Outcome {
    leavePostRefusal(player(actor))?.let { return reject(it) }
    return Outcome(updatePlayer(actor) { it.copy(post = null) })
}

/**
 * A post shift's effects on [player] once it is worked (CTL-967): its pay due tonight out of the Fund
 * ([Player.postPayDue]), the shift's XP in the post's [Post.skill] (Public Service, Health for the desk since CTL-1023;
 * the core-skill rule as usual), one more
 * [Player.postShifts] and +1 reputation every [GovernmentTunables.postReputationShifts]; a Health desk shift cures a
 * cold, no fee.
 */
internal fun Player.workedPostShift(state: GameState, post: Post): Player {
    val g = state.tunables.government
    val shifts = postShifts + 1
    val repute = if (g.postReputationShifts > 0 && shifts % g.postReputationShifts == 0) 1 else 0
    return copy(
        postPayDue = postPayDue + state.postShiftPay(this, post),
        postShifts = shifts,
        reputation = reputation + repute,
        sick = if (post == Post.HEALTH_WORKER) null else sick,
    ).gainBonusXp(state.tunables, post.skill, state.tunables.xpFor(XpAction.SHIFT))
}

/**
 * The post shifts' pay (CTL-967, in [NightStep.CASH_FLOWS] after the honoraria): each player's [Player.postPayDue] out
 * of the Village Fund, in player order, what it holds above 0 ([FundLine.SALARIES], [MoneyFlow.HONORARIUM], debt
 * first); what the Fund can't pay is dropped, never debt. Returns the state and each player's pay tonight.
 */
internal fun GameState.postPayPaid(): Pair<GameState, Map<String, Long>> {
    val paidTo = mutableMapOf<String, Long>()
    val after = players.filter { it.postPayDue > 0 }.fold(this) { state, player ->
        val paid = minOf(player.postPayDue, state.villageFund).coerceAtLeast(0)
        val moved = if (paid > 0) {
            paidTo[player.id] = paid
            state.fundMoved(FundLine.SALARIES, paid, player.id)
                .updatePlayer(player.id) { it.earn(paid).flow(MoneyFlow.HONORARIUM, paid) }
        } else {
            state
        }
        moved.updatePlayer(player.id) { it.copy(postPayDue = 0) }
    }
    return after to paidTo
}
