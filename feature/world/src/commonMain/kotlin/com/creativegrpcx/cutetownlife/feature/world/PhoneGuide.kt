package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.sim.playDay

/** A tutorial day's row in the Village Guide: [New] reached and not opened, [Read] opened, [Locked] still to come. */
enum class GuideStatus(val label: String) {
    New("New"),
    Read("Read"),
    Locked("Locked"),
}

/**
 * One row of the Village Guide (CTL-857, D-106): play [day], its [title] ("Day 1 · Getting around", or just "Day 4"
 * while locked) and its [status].
 */
data class GuideRow(val day: Int, val title: String, val status: GuideStatus)

/** A tutorial day opened again: Grandma Pilar's [tips] of that day, each as the tip panel shows its lines. */
data class GuideDay(val day: Int, val title: String, val tips: List<List<String>>)

/** The phone's Village Guide (CTL-857): a row per tutorial day, or the [open] day over the list. */
data class PhoneGuide(val rows: List<GuideRow>, val open: GuideDay?)

/** The tutorial's play days, in order: the days a [TutorialStep] falls on. */
internal val GUIDE_DAYS: List<Int> = TutorialStep.entries.map { it.day }.distinct().sorted()

/** What each tutorial day is about, for its row. */
internal fun guideTopic(day: Int): String = when (day) {
    1 -> "Getting around"
    2 -> "Your stall"
    3 -> "The market"
    4 -> "Storms"
    5 -> "The village"
    else -> "Tips"
}

private fun guideTitle(day: Int) = "Day $day · ${guideTopic(day)}"

/** True once [running]'s player has reached play [day] (a skipped tutorial too: the guide still fills). */
internal fun RunningGame.guideReached(day: Int): Boolean = player.playDay(state.date) >= day

/** The tile's badge: a reached day not opened yet in the guide. */
internal fun RunningGame.guideUnread(): Boolean = GUIDE_DAYS.any { guideReached(it) && it !in tutorial.guideRead }

/** The Village Guide for [running] with [open] (a reached day) over the list, or the list alone. */
internal fun phoneGuide(running: RunningGame, open: Int?): PhoneGuide {
    val rows = GUIDE_DAYS.map { day ->
        when {
            !running.guideReached(day) -> GuideRow(day, "Day $day", GuideStatus.Locked)
            day in running.tutorial.guideRead -> GuideRow(day, guideTitle(day), GuideStatus.Read)
            else -> GuideRow(day, guideTitle(day), GuideStatus.New)
        }
    }
    val day = open?.takeIf { it in GUIDE_DAYS && running.guideReached(it) }?.let { day ->
        val player = running.player
        val goals = running.state.tunables.goals
        GuideDay(
            day = day,
            title = guideTitle(day),
            tips = TutorialStep.entries.filter { it.day == day }
                .map { tipLines(it, player, running.villageName, goals) },
        )
    }
    return PhoneGuide(rows, day)
}
