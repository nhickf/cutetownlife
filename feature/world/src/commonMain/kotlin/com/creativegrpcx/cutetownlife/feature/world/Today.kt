package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.DailyGoal
import com.creativegrpcx.cutetownlife.core.sim.DailyGoalKind
import com.creativegrpcx.cutetownlife.core.sim.DailyGoalTunables
import com.creativegrpcx.cutetownlife.core.sim.DailyReward
import com.creativegrpcx.cutetownlife.core.sim.dailyGoalsOf
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.ui.pesos

/**
 * One of Today's goals (CTL-880) as the sheet shows it: [label], [where] to go, [progress] "1 / 2" with its
 * [fraction], the [reward] it pays, and whether it is [complete] and [claimed] ([index] is the engine's).
 */
data class TodayGoalUi(
    val index: Int,
    val label: String,
    val where: String,
    val progress: String,
    val fraction: Float,
    val reward: String,
    val complete: Boolean,
    val claimed: Boolean,
)

/**
 * The HUD's Today chip ([chip], "Today 1/3") and the sheet behind it: today's [goals], the [bonus] line, and while the
 * first season's goals still apply their [season] section (Grandma Pilar's, CTL-607).
 */
data class TodayUi(val chip: String, val goals: List<TodayGoalUi>, val bonus: String, val season: GoalsUi?)

/**
 * Today for [running]'s player: their goals of the day ([dailyGoalsOf]) and, in the first season, Pilar's goals under
 * them. Null for a player without a role, or when there is nothing to show at all.
 */
fun todayFor(running: RunningGame): TodayUi? {
    val player = running.player
    if (player.role == null || player.isNeighbor) return null
    val tunables = running.state.tunables.daily
    val daily = running.state.dailyGoalsOf(player.id)
    val season = goalsFor(running)
    if (daily.goals.isEmpty() && season == null) return null
    val goals = daily.goals.mapIndexed { index, goal -> todayGoal(index, goal, tunables) }
    val all = if (daily.goals.size == 3) "All three" else "All"
    val chip = when {
        goals.isEmpty() -> season!!.chip
        goals.all { it.claimed } -> "Today ✓"
        else -> "Today ${goals.count { it.complete }}/${goals.size}"
    }
    return TodayUi(
        chip = chip,
        goals = goals,
        bonus = if (daily.bonusClaimed) "Bonus paid" else "$all: +${pesos(tunables.bonusPesos)}",
        season = season,
    )
}

private fun todayGoal(index: Int, goal: DailyGoal, tunables: DailyGoalTunables) = TodayGoalUi(
    index = index,
    label = dailyGoalLabel(goal.kind, goal.target),
    where = dailyGoalWhere(goal.kind),
    progress = "${goal.done} / ${goal.target}",
    fraction = (goal.done.toFloat() / goal.target).coerceIn(0f, 1f),
    reward = dailyRewardLabel(goal.reward, tunables),
    complete = goal.complete,
    claimed = goal.claimed,
)

/** What a goal asks for: "Water 4 plants", "Talk to 2 villagers". */
internal fun dailyGoalLabel(kind: DailyGoalKind, target: Int): String = when (kind) {
    DailyGoalKind.WATER_PLANTS -> "Water $target ${if (target == 1) "plant" else "plants"}"
    DailyGoalKind.SELL_TO_VILLAGER -> "Sell to a villager at your stall"
    DailyGoalKind.CATCH_FISH -> "Catch any fish"
    DailyGoalKind.WORK_SHIFT -> "Work a shift"
    DailyGoalKind.TALK_VILLAGERS -> "Talk to $target ${if (target == 1) "villager" else "villagers"}"
    DailyGoalKind.GIVE_GIFT -> "Give a villager a gift"
    DailyGoalKind.FINISH_REQUEST -> "Deliver a request"
    DailyGoalKind.EAT_MEAL -> "Eat a meal"
    DailyGoalKind.MINE_ROCKS -> "Break $target ${if (target == 1) "rock" else "rocks"}"
    DailyGoalKind.FEED_ANIMALS -> "Feed your animals"
}

/** Where to go for it. */
internal fun dailyGoalWhere(kind: DailyGoalKind): String = when (kind) {
    DailyGoalKind.WATER_PLANTS -> "Your field"
    DailyGoalKind.SELL_TO_VILLAGER -> "Your stall on the plaza: tend it for a haggler"
    DailyGoalKind.CATCH_FISH -> "The pond or the river"
    DailyGoalKind.WORK_SHIFT -> "The jobs board by the Village Hall"
    DailyGoalKind.TALK_VILLAGERS -> "Anyone in the village"
    DailyGoalKind.GIVE_GIFT -> "Any villager you meet"
    DailyGoalKind.FINISH_REQUEST -> "The jobs board's Requests tab"
    DailyGoalKind.EAT_MEAL -> "Mel's eatery, or food in your bag"
    DailyGoalKind.MINE_ROCKS -> "The quarry or the cave"
    DailyGoalKind.FEED_ANIMALS -> "Your coop and pen"
}

/** What a goal pays: "₱100", "+15 XP", "Pilar's friendship". */
internal fun dailyRewardLabel(reward: DailyReward, tunables: DailyGoalTunables): String = when (reward) {
    DailyReward.PESOS -> pesos(tunables.pesos)

    DailyReward.XP -> "+${tunables.xp} XP"

    DailyReward.FRIENDSHIP -> {
        val name =
            Villagers.ALL.firstOrNull { it.id == tunables.fromVillager }?.name?.removePrefix("Grandma ") ?: "A villager"
        "$name's friendship"
    }
}

/** The toast for a claimed goal: "Today: Talk to 2 villagers done · +₱100". */
internal fun dailyClaimToast(goal: DailyGoal, tunables: DailyGoalTunables, bonus: Boolean): String {
    val line = "Today: ${dailyGoalLabel(goal.kind, goal.target)} done · ${dailyRewardLabel(goal.reward, tunables)}"
    return if (bonus) "$line. All done! +${pesos(tunables.bonusPesos)}" else line
}
