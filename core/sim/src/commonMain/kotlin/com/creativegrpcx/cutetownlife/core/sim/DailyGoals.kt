package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/** What one of Today's goals asks for (CTL-880): a small thing to do in the village, counted on today's actions. */
@Serializable
enum class DailyGoalKind {
    /** Water growing plots ([Action.Water]); the target is at most the plots the player leases. */
    WATER_PLANTS,

    /** Sell to a villager: a haggler at the stall takes the player's answer with a sale ([Action.AnswerHaggle]). */
    SELL_TO_VILLAGER,

    /** Land any fish ([Action.Cast] that bites). */
    CATCH_FISH,

    /** Finish a side-job shift ([Action.WorkShift]). */
    WORK_SHIFT,

    /** Talk to different villagers today ([Action.Talk]; each villager once). */
    TALK_VILLAGERS,

    /** Give a villager a gift ([Action.GiveGift]). */
    GIVE_GIFT,

    /** Deliver a villager's request ([Action.FinishRequest]). */
    FINISH_REQUEST,

    /** Eat a meal, from the bag or at the eatery ([Action.Eat], [Action.OrderMeal]). */
    EAT_MEAL,

    /** Break rocks at the quarry or in the cave ([Action.MineNode], [Action.MineRock], [Action.KeepSwinging]). */
    MINE_ROCKS,

    /** Feed the animals ([Action.FeedAnimals]). */
    FEED_ANIMALS,
}

/** What a finished goal of Today pays (CTL-880). */
@Serializable
enum class DailyReward {
    /** [DailyGoalTunables.pesos], from the town ([MoneyFlow.DAILY_GOAL], a faucet). */
    PESOS,

    /** [DailyGoalTunables.xp] XP in the player's core skill (+25% as any core XP). */
    XP,

    /** [DailyGoalTunables.villagerPoints] with [DailyGoalTunables.fromVillager], who gives Today's goals. */
    FRIENDSHIP,
}

/** One kind of goal in Today's pool: how many to do ([target]) and what it pays ([reward]). */
@Serializable
data class DailyGoalSpec(val target: Int, val reward: DailyReward)

/**
 * Today's goals' numbers ([Tunables.daily], CTL-880): [perDay] goals a morning from the [pool] (those that fit the
 * player's unlocks, [dailyGoalFits]); a goal pays [pesos], [xp] or [villagerPoints] with [fromVillager] by its
 * [DailyGoalSpec.reward], and all of them done [bonusPesos] more.
 */
@Serializable
data class DailyGoalTunables(
    val perDay: Int = 3,
    val pesos: Long = 100,
    val xp: Long = 15,
    val villagerPoints: Int = 10,
    val fromVillager: String = "pilar",
    val bonusPesos: Long = 250,
    val pool: Map<DailyGoalKind, DailyGoalSpec> = mapOf(
        DailyGoalKind.WATER_PLANTS to DailyGoalSpec(10, DailyReward.XP),
        DailyGoalKind.SELL_TO_VILLAGER to DailyGoalSpec(1, DailyReward.PESOS),
        DailyGoalKind.CATCH_FISH to DailyGoalSpec(1, DailyReward.XP),
        DailyGoalKind.WORK_SHIFT to DailyGoalSpec(1, DailyReward.PESOS),
        DailyGoalKind.TALK_VILLAGERS to DailyGoalSpec(2, DailyReward.FRIENDSHIP),
        DailyGoalKind.GIVE_GIFT to DailyGoalSpec(1, DailyReward.FRIENDSHIP),
        DailyGoalKind.FINISH_REQUEST to DailyGoalSpec(1, DailyReward.PESOS),
        DailyGoalKind.EAT_MEAL to DailyGoalSpec(1, DailyReward.XP),
        DailyGoalKind.MINE_ROCKS to DailyGoalSpec(3, DailyReward.XP),
        DailyGoalKind.FEED_ANIMALS to DailyGoalSpec(1, DailyReward.XP),
    ),
)

/** One of Today's goals: [done] of [target] [kind] so far; [claimed] once its [reward] is paid. */
@Serializable
data class DailyGoal(
    val kind: DailyGoalKind,
    val target: Int,
    val reward: DailyReward,
    val done: Int = 0,
    val claimed: Boolean = false,
) {
    /** True once [done] reaches [target]. */
    val complete: Boolean get() = done >= target
}

/**
 * A player's goals for the day [day] ([com.creativegrpcx.cutetownlife.core.model.GameDate.day]), CTL-880;
 * [bonusClaimed] once the bonus for all of them is paid.
 */
@Serializable
data class DailyGoals(val day: Int, val goals: List<DailyGoal>, val bonusClaimed: Boolean = false) {
    /** True once every goal is done. */
    val allComplete: Boolean get() = goals.isNotEmpty() && goals.all { it.complete }
}

/**
 * True when [kind] fits what [player] has unlocked in this world: watering needs a leased plot and a growing crop or
 * seeds to plant, selling to a villager a stall, fishing a rod and the license, mining the quarry road and the pass,
 * feeding animals some, a request one on the board (open or the player's). Talking, gifts, shifts and meals fit all.
 */
fun GameState.dailyGoalFits(player: Player, kind: DailyGoalKind): Boolean = when (kind) {
    DailyGoalKind.WATER_PLANTS -> player.plots.isNotEmpty()
    DailyGoalKind.SELL_TO_VILLAGER -> player.stall != null
    DailyGoalKind.CATCH_FISH -> player.holdsRod && player.fishing.license
    DailyGoalKind.WORK_SHIFT -> true
    DailyGoalKind.TALK_VILLAGERS -> true
    DailyGoalKind.GIVE_GIFT -> true
    DailyGoalKind.FINISH_REQUEST -> requests.any { it.takenBy == null || it.takenBy == player.id }
    DailyGoalKind.EAT_MEAL -> true
    DailyGoalKind.MINE_ROCKS -> TownProject.QUARRY_ROAD in projects && player.mining.pass
    DailyGoalKind.FEED_ANIMALS -> player.animals.isNotEmpty()
}

/** Salt for Today's goals' own stream (CTL-880), so rolling them never moves any other roll. */
private const val DAILY_STREAM = 0x70DA_7880

private fun dailySalt(id: String): Int = id.fold(DAILY_STREAM) { h, c -> h * 31 + c.code }

/**
 * Player [playerId]'s goals for today: the ones kept on the player when they are today's, else today's roll
 * ([rollDailyGoals]); what the HUD shows before the first action of the day is what that action keeps.
 */
fun GameState.dailyGoalsOf(playerId: String): DailyGoals {
    val player = player(playerId)
    return player.daily?.takeIf { it.day == date.day } ?: rollDailyGoals(player)
}

/**
 * Today's goals for [player]: [DailyGoalTunables.perDay] kinds that fit ([dailyGoalFits]), picked without repeats
 * from the world seed, the day and the player only. Watering's target is at most the plots leased.
 */
internal fun GameState.rollDailyGoals(player: Player): DailyGoals {
    val t = tunables.daily
    val random = SeededRandom(mix(mix(worldSeed, dailySalt(player.id)), date.day))
    val fitting = t.pool.keys.sorted().filter { dailyGoalFits(player, it) }.toMutableList()
    val picked = buildList {
        while (size < t.perDay && fitting.isNotEmpty()) add(fitting.removeAt(random.nextInt(0, fitting.size)))
    }
    val goals = picked.map { kind ->
        val spec = t.pool.getValue(kind)
        val target = if (kind == DailyGoalKind.WATER_PLANTS) minOf(spec.target, player.plots.size) else spec.target
        DailyGoal(kind, target.coerceAtLeast(1), spec.reward)
    }
    return DailyGoals(date.day, goals)
}

/** Player [actor] gets today's goals when they are human and don't have them yet ([rollDailyGoals]). */
internal fun GameState.withDailyGoalsFor(actor: String): GameState {
    val player = player(actor)
    if (player.isNeighbor || player.daily?.day == date.day) return this
    return updatePlayer(actor) { it.copy(daily = rollDailyGoals(player)) }
}

/** Every human player without today's goals gets them ([rollDailyGoals]); AI neighbors never have goals. */
internal fun GameState.withDailyGoalsRolled(): GameState = copy(
    players = players.map { player ->
        if (player.isNeighbor || player.daily?.day == date.day) {
            player
        } else {
            player.copy(daily = rollDailyGoals(player))
        }
    },
)

/**
 * [actor]'s goals counted after an accepted [action] (this is the state after it): each goal of today whose
 * kind the action did moves on (talks count the villagers talked to today). Nothing else changes.
 */
internal fun GameState.countDaily(actor: String, action: Action): GameState {
    val player = player(actor)
    val daily = player.daily?.takeIf { it.day == date.day } ?: return this
    val counted = daily.goals.map { goal ->
        val done = when (goal.kind) {
            DailyGoalKind.WATER_PLANTS -> goal.done + if (action is Action.Water) 1 else 0

            DailyGoalKind.SELL_TO_VILLAGER ->
                goal.done +
                    if (action is Action.AnswerHaggle && player.haggleDeals.lastOrNull()?.pricePercent != null) 1 else 0

            DailyGoalKind.CATCH_FISH ->
                goal.done + if (action is Action.Cast && player.fishing.lastCast?.itemId != null) 1 else 0

            DailyGoalKind.WORK_SHIFT -> goal.done + if (action is Action.WorkShift) 1 else 0

            DailyGoalKind.TALK_VILLAGERS -> player.friendship.values.count { it.talkedOn == date.day }

            DailyGoalKind.GIVE_GIFT -> goal.done + if (action is Action.GiveGift) 1 else 0

            DailyGoalKind.FINISH_REQUEST -> goal.done + if (action is Action.FinishRequest) 1 else 0

            DailyGoalKind.EAT_MEAL -> goal.done + if (action is Action.Eat || action is Action.OrderMeal) 1 else 0

            DailyGoalKind.MINE_ROCKS -> goal.done + if (action.breaksRock() && !player.mining.warning) 1 else 0

            DailyGoalKind.FEED_ANIMALS -> goal.done + if (action is Action.FeedAnimals) 1 else 0
        }
        goal.copy(done = done.coerceAtMost(goal.target))
    }
    if (counted == daily.goals) return this
    return updatePlayer(actor) { it.copy(daily = daily.copy(goals = counted)) }
}

/**
 * [Action.ClaimDailyGoal]: goal [index] of today, done and not yet claimed, pays its reward; when it is the last of
 * them to be claimed, the bonus ([DailyGoalTunables.bonusPesos]) comes with it. Once each; no clock or stamina.
 */
internal fun GameState.claimDailyGoal(actor: String, index: Int): Outcome {
    val player = player(actor)
    val daily = player.daily?.takeIf { it.day == date.day } ?: return reject(Rejection.NoSuchDailyGoal(index))
    val goal = daily.goals.getOrNull(index) ?: return reject(Rejection.NoSuchDailyGoal(index))
    if (goal.claimed) return reject(Rejection.DailyGoalClaimed(index))
    if (!goal.complete) return reject(Rejection.DailyGoalNotDone(index, goal.done, goal.target))
    val t = tunables.daily
    val goals = daily.goals.mapIndexed { i, g -> if (i == index) g.copy(claimed = true) else g }
    val bonus = !daily.bonusClaimed && goals.all { it.claimed }
    return Outcome(
        updatePlayer(actor) { p ->
            val paid = when (goal.reward) {
                DailyReward.PESOS -> p.earn(t.pesos).flow(MoneyFlow.DAILY_GOAL, t.pesos)

                DailyReward.XP -> p.role?.let { Balance.CORE_SKILL[it] }
                    ?.let { p.gainBonusXp(tunables, it, t.xp) } ?: p

                DailyReward.FRIENDSHIP -> {
                    val before = p.friendshipWith(t.fromVillager)
                    val after = before.copy(
                        points = (before.points + t.villagerPoints).coerceIn(0, tunables.friendship.maxPoints),
                        met = true,
                    )
                    p.copy(friendship = p.friendship + (t.fromVillager to after))
                }
            }
            val withBonus = if (bonus) paid.earn(t.bonusPesos).flow(MoneyFlow.DAILY_GOAL, t.bonusPesos) else paid
            withBonus.copy(daily = daily.copy(goals = goals, bonusClaimed = daily.bonusClaimed || bonus))
        },
    )
}

private fun Action.breaksRock(): Boolean =
    this == Action.MineNode || this == Action.MineRock || this == Action.KeepSwinging
