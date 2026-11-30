package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlinx.serialization.Serializable

/**
 * What a player has done since joining (CTL-607): the counts Grandma Pilar's first-season goals read. Counted for
 * every player; nothing in the engine or the brains reads them, so they change no run.
 */
@Serializable
data class Tally(
    /** Kg of crops harvested (early harvests too). */
    val harvestedKg: Long = 0,
    /** Nights the stall sold at least one unit. */
    val stallSaleDays: Int = 0,
    /** Units the stall sold. */
    val unitsSold: Long = 0,
    /** Eggs the hens laid into the inventory. */
    val eggsCollected: Long = 0,
    /** Animals butchered or sold live to the butcher shop. */
    val animalsButchered: Int = 0,
    /** Side-job shifts worked. */
    val shiftsWorked: Int = 0,
    /** Whole kg of fish landed in the bag, traps' crab too; a fish counted in pieces as its weight (CTL-708). */
    val fishKg: Long = 0,
)

/** What a first-season goal measures (CTL-607, Design Review M11). */
enum class GoalKind {
    HARVEST_KG,
    STALL_SALE_DAYS,
    UNITS_SOLD,
    REGULARS,
    EGGS_COLLECTED,
    ANIMALS_BUTCHERED,
    SHIFTS_WORKED,
    LABOR_LEVEL,
    FISH_KG,
    FISHING_LEVEL,

    /** Cash and savings together. */
    SAVINGS,
}

/** One of Grandma Pilar's goals: reach [target] of [kind]. */
@Serializable
data class Goal(val kind: GoalKind, val target: Long)

/**
 * The first-season goals' numbers ([Tunables.goals], CTL-609; the ticket's in CTL-607): each role's 3 [byRole] and
 * the gift in pesos ([giftPesos]) for a role whose tool gift doesn't apply.
 */
@Serializable
data class GoalTunables(
    val giftPesos: Long = 1_000,
    val byRole: Map<Role, List<Goal>> = mapOf(
        Role.FARMER to listOf(
            Goal(GoalKind.HARVEST_KG, 50),
            Goal(GoalKind.STALL_SALE_DAYS, 5),
            Goal(GoalKind.SAVINGS, 5_000),
        ),
        Role.VENDOR to listOf(
            Goal(GoalKind.UNITS_SOLD, 200),
            Goal(GoalKind.REGULARS, 15),
            Goal(GoalKind.SAVINGS, 8_000),
        ),
        Role.BUTCHER to listOf(
            Goal(GoalKind.EGGS_COLLECTED, 30),
            Goal(GoalKind.ANIMALS_BUTCHERED, 1),
            Goal(GoalKind.SAVINGS, 6_000),
        ),
        Role.WORKER to listOf(
            Goal(GoalKind.SHIFTS_WORKED, 20),
            Goal(GoalKind.LABOR_LEVEL, 3),
            Goal(GoalKind.SAVINGS, 6_000),
        ),
        Role.FISHER to listOf(
            Goal(GoalKind.FISH_KG, 60),
            Goal(GoalKind.FISHING_LEVEL, 3),
            Goal(GoalKind.SAVINGS, 6_000),
        ),
    ),
)

/** A goal with how far [player] is: [done] of its target, capped at the target. */
data class GoalProgress(val goal: Goal, val done: Long) {
    val complete: Boolean get() = done >= goal.target
}

/** The gift for finishing the first-season goals (CTL-607): a tier 2 tool, or pesos. */
sealed interface GoalGift {
    data class Tool(val upgrade: Upgrade) : GoalGift

    data class Pesos(val amount: Long) : GoalGift
}

/**
 * Grandma Pilar's first-season goals (CTL-607, Design Review M11), 3 a role, and the gift, from a world's
 * [Tunables.goals] (the defaults when none is given). Only a human's [Action.ClaimGoalGift] reads them.
 */
object FirstSeasonGoals {
    /** The goals for [role]. */
    fun of(role: Role, goals: GoalTunables = Balance.DEFAULT.goals): List<Goal> = goals.byRole[role].orEmpty()

    /**
     * The gift [player] gets: a farmer a tier 2 tool they don't hold yet (the watering can, then the hoe), a fisher
     * the tier 2 rod (CTL-708), anyone else (or one holding its tools) [GoalTunables.giftPesos].
     */
    fun giftFor(player: Player, goals: GoalTunables = Balance.DEFAULT.goals): GoalGift {
        val tools = when (player.role) {
            Role.FARMER -> listOf(Upgrade.WATERING_CAN_2, Upgrade.HOE_2)
            Role.FISHER -> listOf(Upgrade.ROD_2)
            else -> emptyList()
        }
        tools.firstOrNull { !player.owns(it) }?.let { return GoalGift.Tool(it) }
        return GoalGift.Pesos(goals.giftPesos)
    }
}

/** How many days [player] has played, today included: 1 on the day they joined. */
fun Player.playDay(date: GameDate): Int = date.day - joinedDay + 1

/** True while [player] is in their first season: play days 1..[GameDate.DAYS_PER_SEASON]. */
fun Player.inFirstSeason(date: GameDate): Boolean = playDay(date) in 1..GameDate.DAYS_PER_SEASON

/** [player]'s first-season goals ([goals]) with their progress; none without a role. */
fun Player.goalProgress(goals: GoalTunables = Balance.DEFAULT.goals): List<GoalProgress> =
    role?.let { FirstSeasonGoals.of(it, goals) }.orEmpty().map { goal ->
        val done = when (goal.kind) {
            GoalKind.HARVEST_KG -> tally.harvestedKg
            GoalKind.STALL_SALE_DAYS -> tally.stallSaleDays.toLong()
            GoalKind.UNITS_SOLD -> tally.unitsSold
            GoalKind.REGULARS -> regulars.toLong()
            GoalKind.EGGS_COLLECTED -> tally.eggsCollected
            GoalKind.ANIMALS_BUTCHERED -> tally.animalsButchered.toLong()
            GoalKind.SHIFTS_WORKED -> tally.shiftsWorked.toLong()
            GoalKind.LABOR_LEVEL -> level(Skill.LABOR).toLong()
            GoalKind.FISH_KG -> tally.fishKg
            GoalKind.FISHING_LEVEL -> level(Skill.FISHING).toLong()
            GoalKind.SAVINGS -> cash + savings
        }
        GoalProgress(goal, done.coerceIn(0, goal.target))
    }

/**
 * [Action.ClaimGoalGift]: once every first-season goal is met, in the first season, the gift ([FirstSeasonGoals.giftFor])
 * is the player's: a tier 2 tool, new, or pesos ([MoneyFlow.GOAL_GIFT]). Once a player; no time, no stamina.
 */
internal fun GameState.claimGoalGift(actor: String): Outcome {
    val player = player(actor)
    val goals = player.goalProgress(tunables.goals)
    return when {
        player.goalGiftClaimed -> reject(Rejection.GiftClaimed)

        goals.isEmpty() || !goals.all { it.complete } || !player.inFirstSeason(date) -> reject(Rejection.GoalsNotMet)

        else -> Outcome(
            updatePlayer(actor) {
                when (val gift = FirstSeasonGoals.giftFor(it, tunables.goals)) {
                    is GoalGift.Tool -> it.copy(tools = it.tools + (gift.upgrade.tool!! to HeldTool(tier = 2)))
                    is GoalGift.Pesos -> it.earn(gift.amount).flow(MoneyFlow.GOAL_GIFT, gift.amount)
                }.copy(goalGiftClaimed = true)
            },
        )
    }
}

/** [units] harvested of [cropId] counted: kg crops only. */
internal fun Player.harvested(cropId: String, units: Long): Player =
    if (Catalog.item(cropId).unit != ItemUnit.KG || units <= 0) {
        this
    } else {
        copy(tally = tally.copy(harvestedKg = tally.harvestedKg + units))
    }
