package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.buildingClosed
import com.creativegrpcx.cutetownlife.core.sim.townLevel
import com.creativegrpcx.cutetownlife.core.sim.upkeepDue
import com.creativegrpcx.cutetownlife.core.sim.upkeepWeek
import com.creativegrpcx.cutetownlife.core.ui.UPKEEP_NONE
import com.creativegrpcx.cutetownlife.core.ui.UPKEEP_TITLE
import com.creativegrpcx.cutetownlife.core.ui.buildingClosedLine
import com.creativegrpcx.cutetownlife.core.ui.buildingClosedNightLine
import com.creativegrpcx.cutetownlife.core.ui.buildingClosedShort
import com.creativegrpcx.cutetownlife.core.ui.buildingReopenedLine
import com.creativegrpcx.cutetownlife.core.ui.title
import com.creativegrpcx.cutetownlife.core.ui.upkeepClosedRowLine
import com.creativegrpcx.cutetownlife.core.ui.upkeepDueLine
import com.creativegrpcx.cutetownlife.core.ui.upkeepPaidLine
import com.creativegrpcx.cutetownlife.core.ui.upkeepRowLine
import com.creativegrpcx.cutetownlife.core.ui.upkeepWeekLine

// Building upkeep and closures on screen (CTL-1031, D-1504 "A building closes"; the engine's CTL-1030): the town
// board's Upkeep section, the Chief's desk line, the jobs board's closed Health desk, the night's and the Daily's lines
// and the morning toast after a closure.

/** One upkeep building on the town board: "Health center" · "₱500 a week", or [closed] "Closed · owes ₱1,000". */
data class UpkeepRowUi(val project: TownProject, val name: String, val status: String, val closed: Boolean)

/** The town board's Upkeep section: the [title], the [week] line ("Every Sunday from the Fund: ₱1,000"), the [rows]. */
data class UpkeepSectionUi(
    val title: String = UPKEEP_TITLE,
    val week: String,
    val rows: List<UpkeepRowUi>,
    /** "No buildings to keep up yet." while none is built. */
    val none: String? = null,
)

/** The Upkeep section from Town level (null below it or while upkeep is off). */
internal fun GameState.upkeepSection(): UpkeepSectionUi? {
    if (townLevel < TownLevel.TOWN || !tunables.government.town.upkeep.enabled) return null
    val week = upkeepWeek()
    return UpkeepSectionUi(
        week = upkeepWeekLine(week.sumOf { it.pesos }),
        rows = week.map { (project, pesos) ->
            val shut = closedBuildings[project]
            UpkeepRowUi(
                project = project,
                name = project.title,
                status = shut?.let { upkeepClosedRowLine(it.owed) } ?: upkeepRowLine(pesos),
                closed = shut != null,
            )
        },
        none = UPKEEP_NONE.takeIf { week.isEmpty() },
    )
}

/** The Chief's desk home: "Upkeep this Sunday: ₱1,000" while anything is due. */
internal fun GameState.upkeepDueDeskLine(): String? = upkeepDue().takeIf { it > 0 }?.let { upkeepDueLine(it) }

/** The closed building's words for [project] now ("The health center is closed until the Fund pays ₱500. ..."). */
internal fun GameState.closedLine(project: TownProject): String? =
    closedBuildings[project]?.takeIf { buildingClosed(project) }?.let { buildingClosedLine(project, it.owed) }

/**
 * The jobs board's reason a post shift is shut (CTL-1031): the Health desk while the health center is closed, from Town
 * (the engine's [com.creativegrpcx.cutetownlife.core.sim.Rejection.BuildingClosed]); label and detail.
 */
internal fun GameState.healthDeskClosed(): Pair<String, String>? {
    val project = TownProject.HEALTH_CENTER
    if (townLevel < TownLevel.TOWN || !buildingClosed(project)) return null
    return buildingClosedShort(project) to (closedLine(project) ?: buildingClosedShort(project))
}

/** The Village Daily's lines: each building closed now, then each that reopened last night. */
internal fun GameState.upkeepNews(): List<String> {
    val closed = upkeepWeek().mapNotNull { closedLine(it.project) }
    val reopened = lastNight?.closures?.reopened.orEmpty().map { buildingReopenedLine(it) }
    return closed + reopened
}

/**
 * The night summary's village lines (CTL-1031): "Upkeep: ₱1,000 from the Fund" when the Fund paid upkeep or arrears
 * tonight (the Fund book's [FundLine.UPKEEP] entries of the night's day), then each closure and reopening.
 */
internal fun GameState.nightUpkeepLines(summary: NightSummary): List<SummaryLine> {
    val paid = fundBook.entries.filter { it.line == FundLine.UPKEEP && it.day == summary.night.day }.sumOf { it.pesos }
    val closures = summary.closures
    return listOfNotNull(paid.takeIf { it > 0 }?.let { SummaryLine(upkeepPaidLine(it)) }) +
        closures?.closed.orEmpty().map {
            SummaryLine(buildingClosedNightLine(it, closedBuildings[it]?.owed ?: 0L), kind = LineKind.Danger)
        } +
        closures?.reopened.orEmpty().map { SummaryLine(buildingReopenedLine(it)) }
}

/** The morning toast after a closure (CTL-1031): each building closed last night, in a sentence each. */
internal fun GameState.closureToastLine(summary: NightSummary): String? =
    summary.closures?.closed.orEmpty().mapNotNull { closedLine(it) }.takeIf { it.isNotEmpty() }?.joinToString(" ")
