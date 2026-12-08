package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.sim.FirstSeasonGoals
import com.creativegrpcx.cutetownlife.core.sim.Goal
import com.creativegrpcx.cutetownlife.core.sim.GoalGift
import com.creativegrpcx.cutetownlife.core.sim.GoalKind
import com.creativegrpcx.cutetownlife.core.sim.GoalTunables
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.goalProgress
import com.creativegrpcx.cutetownlife.core.sim.inFirstSeason
import com.creativegrpcx.cutetownlife.core.sim.playDay
import com.creativegrpcx.cutetownlife.core.ui.pesos

/**
 * Grandma Pilar's tips (CTL-607, Design Review M11), each on its [day] of play, in this order: day 1 moving, the
 * context button, eating and the season's goals; day 2 spoilage and the stall; day 3 the wholesale market; day 4 storm
 * warnings in the Village Daily; day 5 the town project bar. Loans are never offered (M11), so no tip names one.
 */
enum class TutorialStep(val day: Int) {
    MOVE(1),
    CONTEXT(1),
    EATING(1),
    GOALS(1),
    SPOILAGE(2),
    STALL(2),
    MARKET(3),
    STORMS(4),
    PROJECT(5),
    ;

    /** The id a save keeps once the tip is shown. */
    val id: String get() = name.lowercase()
}

/** A tip on screen (D-106's overlay): Grandma Pilar's [lines], "[index] of [count]" today, and Got it on the [last]. */
data class TipUi(val step: TutorialStep, val lines: List<String>, val index: Int, val count: Int) {
    val last: Boolean get() = index == count
}

/** One first-season goal on the goals panel: "Harvest 50 kg", "12 / 50 kg". */
data class GoalRowUi(val label: String, val progress: String, val fraction: Float, val complete: Boolean)

/** The HUD's goal chip ("Goals 1/3") and the panel behind it, with the [gift] waiting at the end. */
data class GoalsUi(val chip: String, val rows: List<GoalRowUi>, val gift: String)

/**
 * Today's next tip for [running]'s player: the first step of their play day not yet shown, or null (tutorial skipped,
 * past day 5, or all of today's shown). A step shows only on its own day.
 */
fun tipFor(running: RunningGame): TipUi? {
    val tutorial = running.tutorial
    if (tutorial.skipped) return null
    val player = running.player
    val today = TutorialStep.entries.filter { it.day == player.playDay(running.state.date) }
    val step = today.firstOrNull { it.id !in tutorial.seen } ?: return null
    val lines = tipLines(step, player, running.villageName, running.state.tunables.goals)
    return TipUi(step, lines, today.indexOf(step) + 1, today.size)
}

/** What Grandma Pilar says for [step]. */
internal fun tipLines(step: TutorialStep, player: Player, village: String, goals: GoalTunables): List<String> =
    when (step) {
        TutorialStep.MOVE -> listOf(
            "Welcome to $village, ${player.name}! I'm Grandma Pilar.",
            "Drag on the left half of the screen to walk, or tap where you want to go. On a computer: WASD or the arrows.",
        )

        TutorialStep.CONTEXT -> listOf(
            "The big button on the right does what's in front of you: plant, water, open a door, talk to a shopkeeper.",
            "It names the action first, and tells you why when you can't do it yet.",
        )

        TutorialStep.EATING -> listOf(
            "Work takes stamina. When you're tired, eat: Mel's eatery cooks from 06:00, and food in your bag works anywhere.",
            "The first 3 meals a day count in full; after that they do much less.",
        )

        TutorialStep.GOALS -> listOf("Here's what to aim for this season:") +
            player.goalProgress(goals).map { "· ${goalLabel(it.goal)}" } +
            "Finish all three and I'll have a gift for you: ${giftLabel(FirstSeasonGoals.giftFor(player, goals))}."

        TutorialStep.SPOILAGE -> listOf(
            "Fresh goods don't keep forever. Sell what you have before it spoils.",
            "The night summary tells you what went back to your bag and what went bad.",
        )

        TutorialStep.STALL -> listOf(
            "A stall on the plaza sells to the village every evening. Show your goods at Cheap, Fair or Premium.",
            "Regulars come back to a stall they like. Stand at it to haggle with shoppers.",
        )

        TutorialStep.MARKET -> listOf(
            "The wholesale market buys and sells in bulk from 05:00. Prices follow its stock: the arrows show which way.",
            "Sell there what your stall can't, and buy there what you need.",
        )

        TutorialStep.STORMS -> listOf(
            "Read the Village Daily on your phone: storm warnings come days ahead.",
            "Before a typhoon you can pick a growing crop early with the hoe, for part of its harvest.",
            "The cooperative sells crop insurance on a season's first 3 days.",
        )

        TutorialStep.PROJECT -> listOf(
            "The village grows together. Everyone's work fills the town project bar.",
            "Friends have stories to share as your hearts grow.",
            "When a project is done, more people move in, and more people means more shoppers. That's all from me!",
        )
    }

/**
 * The goal chip for [running]'s player while their first season lasts and the gift is still to come; null for a
 * player without a role, after the season, or once the gift is theirs.
 */
fun goalsFor(running: RunningGame): GoalsUi? {
    val player = running.player
    if (player.role == null || player.goalGiftClaimed || !player.inFirstSeason(running.state.date)) return null
    val goals = running.state.tunables.goals
    // A role without first-season goals shows no chip.
    val progress = player.goalProgress(goals).takeIf { it.isNotEmpty() } ?: return null
    val rows = progress.map {
        GoalRowUi(
            label = goalLabel(it.goal),
            progress = progressLabel(it.goal, it.done),
            fraction = it.done.toFloat() / it.goal.target,
            complete = it.complete,
        )
    }
    return GoalsUi(
        chip = "Goals ${progress.count { it.complete }}/${progress.size}",
        rows = rows,
        gift = "Finish all three for ${giftLabel(FirstSeasonGoals.giftFor(player, goals))}.",
    )
}

/** A goal as Grandma Pilar names it: "Harvest 50 kg". */
internal fun goalLabel(goal: Goal): String = when (goal.kind) {
    GoalKind.HARVEST_KG -> "Harvest ${goal.target} kg"
    GoalKind.STALL_SALE_DAYS -> "Sell at your stall on ${goal.target} days"
    GoalKind.UNITS_SOLD -> "Sell ${goal.target} units at your stall"
    GoalKind.REGULARS -> "Reach ${goal.target} regulars"
    GoalKind.EGGS_COLLECTED -> "Collect ${goal.target} eggs"
    GoalKind.ANIMALS_BUTCHERED -> if (goal.target == 1L) "Butcher one animal" else "Butcher ${goal.target} animals"
    GoalKind.SHIFTS_WORKED -> "Work ${goal.target} shifts"
    GoalKind.LABOR_LEVEL -> "Reach Labor ${goal.target}"
    GoalKind.FISH_KG -> "Catch ${goal.target} kg of fish"
    GoalKind.FISHING_LEVEL -> "Reach Fishing ${goal.target}"
    GoalKind.SAVINGS -> "Save ${pesos(goal.target)}"
}

private fun progressLabel(goal: Goal, done: Long): String = when (goal.kind) {
    GoalKind.HARVEST_KG, GoalKind.FISH_KG -> "$done / ${goal.target} kg"
    GoalKind.STALL_SALE_DAYS -> "$done / ${goal.target} days"
    GoalKind.SAVINGS -> "${pesos(done)} / ${pesos(goal.target)}"
    GoalKind.LABOR_LEVEL, GoalKind.FISHING_LEVEL -> "Level $done / ${goal.target}"
    else -> "$done / ${goal.target}"
}

/** The gift as a sentence's end: "a tier 2 watering can", "₱1,000". */
internal fun giftLabel(gift: GoalGift): String = when (gift) {
    is GoalGift.Pesos -> pesos(gift.amount)

    is GoalGift.Tool -> when (gift.upgrade) {
        Upgrade.WATERING_CAN_2 -> "a tier 2 watering can"
        Upgrade.ROD_2 -> "a tier 2 rod"
        else -> "a tier 2 hoe"
    }
}
