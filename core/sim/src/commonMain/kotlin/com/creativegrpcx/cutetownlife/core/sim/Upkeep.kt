package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Weekday
import kotlinx.serialization.Serializable

/**
 * Building upkeep and closures (CTL-1030, D-1504 "A building closes"; DECISIONS 2026-12-12, sprint 30): each built
 * building of [buildings] costs the Village Fund [permillePerWeek] ‰ of its inflated cost ([projectCost]) every Sunday
 * night. One the Fund can't cover closes until it is paid back. [enabled] is the switch (sim-bots play it off).
 */
@Serializable
data class UpkeepTunables(
    /** Upkeep on (the default) or off: off, nothing is paid and nothing closes. */
    val enabled: Boolean = true,
    /** A week's upkeep in thousandths of the building's cost, rounded half up. */
    val permillePerWeek: Int = 5,
    /** The buildings that do something, so cost upkeep. */
    val buildings: List<TownProject> = DEFAULT_UPKEEP_BUILDINGS,
) {
    companion object {
        /** The default upkeep buildings: the school, the health center and the three City projects. */
        val DEFAULT_UPKEEP_BUILDINGS: List<TownProject> = listOf(
            TownProject.PUBLIC_SCHOOL,
            TownProject.HEALTH_CENTER,
            TownProject.NEW_TERMINAL,
            TownProject.WASTE_FACILITY,
            TownProject.AFFORDABLE_HOUSING,
        )
    }
}

/** A town building closed for want of upkeep (CTL-1030): closed on the night of [since] ([GameDate.day]), owing [owed]. */
@Serializable
data class ClosedBuilding(val since: Int, val owed: Long)

/** One building's week of upkeep (CTL-1030, [upkeepWeek]): [pesos] after inflation. */
@Serializable
data class UpkeepLine(val project: TownProject, val pesos: Long)

/** The buildings that closed and reopened tonight (CTL-1030, [NightSummary.closures]), each in the projects' order. */
@Serializable
data class BuildingClosures(val closed: List<TownProject> = emptyList(), val reopened: List<TownProject> = emptyList())

/** True when [project] is built and not closed for want of upkeep (CTL-1030). */
fun GameState.buildingOpen(project: TownProject): Boolean = project in projects &&
    (!tunables.government.town.upkeep.enabled || project !in closedBuildings)

/** True when [project] is built and closed for want of upkeep (CTL-1030): its work pauses. */
fun GameState.buildingClosed(project: TownProject): Boolean = project in projects && !buildingOpen(project)

/** [project]'s week of upkeep today (CTL-1030): [projectCost] × [UpkeepTunables.permillePerWeek] ‰, rounded half up. */
fun GameState.upkeepOf(project: TownProject): Long =
    roundDiv(projectCost(project) * tunables.government.town.upkeep.permillePerWeek, 1_000)

/**
 * Each built upkeep building's week (CTL-1030), open or closed, in [GovernmentTunables.projectOrder]; empty while upkeep
 * is off.
 */
fun GameState.upkeepWeek(): List<UpkeepLine> {
    val upkeep = tunables.government.town.upkeep
    if (!upkeep.enabled) return emptyList()
    return upkeepOrder().map { UpkeepLine(it, upkeepOf(it)) }
}

/**
 * What the Village Fund owes for upkeep now (CTL-1030): the next Sunday's weeks of the open buildings and every closed
 * building's [ClosedBuilding.owed]. 0 while upkeep is off.
 */
fun GameState.upkeepDue(): Long = upkeepWeek().sumOf { closedBuildings[it.project]?.owed ?: it.pesos }

/** The built upkeep buildings in [GovernmentTunables.projectOrder] (then any built one the order lacks). */
private fun GameState.upkeepOrder(): List<TownProject> {
    val upkeep = tunables.government.town.upkeep
    val order = tunables.government.projectOrder
    return (order + upkeep.buildings.filter { it !in order })
        .filter { it in upkeep.buildings && it in projects }
        .distinct()
}

/**
 * Sunday night's upkeep (CTL-1030, in [NightStep.CASH_FLOWS] after the honoraria and post pay): each open building's
 * week, in order, out of the Village Fund ([FundLine.UPKEEP] by [FundBook.VILLAGE]); the reserve doesn't shield it. One
 * the Fund can't cover in full pays nothing and closes, owing that week; the next is still tried. A closed building's
 * week joins its [ClosedBuilding.owed]. Returns the state and the buildings closed tonight.
 */
internal fun GameState.upkeepPaid(): Pair<GameState, List<TownProject>> {
    if (date.weekday != Weekday.SUNDAY) return this to emptyList()
    var state = this
    val closed = mutableListOf<TownProject>()
    upkeepWeek().forEach { (project, pesos) ->
        val shut = state.closedBuildings[project]
        state = when {
            shut != null -> state.copy(
                closedBuildings =
                    state.closedBuildings + (project to shut.copy(owed = shut.owed + pesos)),
            )

            pesos <= state.villageFund -> state.fundMoved(FundLine.UPKEEP, pesos, FundBook.VILLAGE, project)

            else -> {
                closed += project
                state.copy(closedBuildings = state.closedBuildings + (project to ClosedBuilding(date.day, pesos)))
            }
        }
    }
    return state to closed
}

/**
 * Closed buildings paid back (CTL-1030, in [NightStep.TOWN_PROJECT] after the day's income and before the project's
 * funding): each in order whose [ClosedBuilding.owed] the Village Fund covers is paid ([FundLine.UPKEEP]) and reopens.
 * Returns the state and the buildings reopened tonight.
 */
internal fun GameState.arrearsPaid(): Pair<GameState, List<TownProject>> {
    if (closedBuildings.isEmpty() || !tunables.government.town.upkeep.enabled) return this to emptyList()
    var state = this
    val reopened = mutableListOf<TownProject>()
    val order = tunables.government.projectOrder
    (order.filter { it in closedBuildings } + closedBuildings.keys.filter { it !in order }).forEach { project ->
        val owed = state.closedBuildings.getValue(project).owed
        if (owed <= state.villageFund) {
            reopened += project
            state = state.fundMoved(FundLine.UPKEEP, owed, FundBook.VILLAGE, project)
                .copy(closedBuildings = state.closedBuildings - project)
        }
    }
    return state to reopened
}
