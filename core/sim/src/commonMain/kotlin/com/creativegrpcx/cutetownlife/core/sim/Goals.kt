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

    /** Cash and savings together. */
    SAVINGS,
}

/** One of Grandma Pilar's goals: reach [target] of [kind]. */
data class Goal(val kind: GoalKind, val target: Long)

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
 * Grandma Pilar's first-season goals (CTL-607, Design Review M11), 3 a role, and the gift. The numbers are the
 * ticket's; they live here until Tunables has room (CTL-609), and only a human's [Action.ClaimGoalGift] reads them.
 */
object FirstSeasonGoals {
    /** The gift in pesos, for a role whose tool gift doesn't apply. */
    const val GIFT_PESOS = 1_000L

    /** The goals for [role]. */
    fun of(role: Role): List<Goal> = when (role) {
        Role.FARMER -> listOf(
            Goal(GoalKind.HARVEST_KG, 50),
            Goal(GoalKind.STALL_SALE_DAYS, 5),
            Goal(GoalKind.SAVINGS, 5_000),
        )

        Role.VENDOR -> listOf(
            Goal(GoalKind.UNITS_SOLD, 200),
            Goal(GoalKind.REGULARS, 15),
            Goal(GoalKind.SAVINGS, 8_000),
        )

        Role.BUTCHER -> listOf(
            Goal(GoalKind.EGGS_COLLECTED, 30),
            Goal(GoalKind.ANIMALS_BUTCHERED, 1),
            Goal(GoalKind.SAVINGS, 6_000),
        )

        Role.WORKER -> listOf(
            Goal(GoalKind.SHIFTS_WORKED, 20),
            Goal(GoalKind.LABOR_LEVEL, 3),
            Goal(GoalKind.SAVINGS, 6_000),
        )
    }

    /**
     * The gift [player] gets: a farmer a tier 2 tool they don't hold yet (the watering can, then the hoe), anyone
     * else (or a farmer holding both) [GIFT_PESOS].
     */
    fun giftFor(player: Player): GoalGift {
        if (player.role == Role.FARMER) {
            listOf(Upgrade.WATERING_CAN_2, Upgrade.HOE_2).firstOrNull { !player.owns(it) }
                ?.let { return GoalGift.Tool(it) }
        }
        return GoalGift.Pesos(GIFT_PESOS)
    }
}

/** How many days [player] has played, today included: 1 on the day they joined. */
fun Player.playDay(date: GameDate): Int = date.day - joinedDay + 1

/** True while [player] is in their first season: play days 1..[GameDate.DAYS_PER_SEASON]. */
fun Player.inFirstSeason(date: GameDate): Boolean = playDay(date) in 1..GameDate.DAYS_PER_SEASON

/** [player]'s first-season goals with their progress; none without a role. */
fun Player.goalProgress(): List<GoalProgress> = role?.let(FirstSeasonGoals::of).orEmpty().map { goal ->
    val done = when (goal.kind) {
        GoalKind.HARVEST_KG -> tally.harvestedKg
        GoalKind.STALL_SALE_DAYS -> tally.stallSaleDays.toLong()
        GoalKind.UNITS_SOLD -> tally.unitsSold
        GoalKind.REGULARS -> regulars.toLong()
        GoalKind.EGGS_COLLECTED -> tally.eggsCollected
        GoalKind.ANIMALS_BUTCHERED -> tally.animalsButchered.toLong()
        GoalKind.SHIFTS_WORKED -> tally.shiftsWorked.toLong()
        GoalKind.LABOR_LEVEL -> level(Skill.LABOR).toLong()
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
    val goals = player.goalProgress()
    return when {
        player.goalGiftClaimed -> reject(Rejection.GiftClaimed)

        goals.isEmpty() || !goals.all { it.complete } || !player.inFirstSeason(date) -> reject(Rejection.GoalsNotMet)

        else -> Outcome(
            updatePlayer(actor) {
                when (val gift = FirstSeasonGoals.giftFor(it)) {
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
