package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/**
 * The settlement's level (CTL-995, D-1504, the design doc's Town growth): a Village at the start, a Town at
 * [TownTunables.townPopulation] residents with [TownTunables.townProjects] built, a City at
 * [TownTunables.cityPopulation] with [TownTunables.cityLegacyProjects] legacy projects built. Never back down.
 */
@Serializable
enum class TownLevel { VILLAGE, TOWN, CITY }

/** How fast the population grows (CTL-995): the season's growth × [TownTunables.growthPacePercent]. */
@Serializable
enum class GrowthPace { SLOW, NORMAL, FAST }

/** The legacy projects built so far (CTL-995): those whose [ProjectSpec.legacy] is set. */
fun GameState.legacyProjectsBuilt(): Int = projects.count { tunables.government.projects[it]?.legacy == true }

/** The level after [townLevel], or null at the top. */
val TownLevel.next: TownLevel? get() = TownLevel.entries.getOrNull(ordinal + 1)

/** True when every condition for the level after this one holds tonight (CTL-995); false at the top. */
fun GameState.nextTownLevelMet(): Boolean {
    val town = tunables.government.town
    return when (townLevel) {
        TownLevel.VILLAGE -> population >= town.townPopulation && projects.containsAll(town.townProjects)
        TownLevel.TOWN -> population >= town.cityPopulation && legacyProjectsBuilt() >= town.cityLegacyProjects
        TownLevel.CITY -> false
    }
}

/**
 * The night's promotion (CTL-995, in [townOvernight] after the season's growth): one level up when its conditions hold
 * ([nextTownLevelMet]), at most one a night, never down. [GameState.townLevelSince] becomes tomorrow, the first day at
 * the new level. Returns the state and the level reached tonight, or null.
 */
internal fun GameState.townLevelReached(): Pair<GameState, TownLevel?> {
    val next = townLevel.next ?: return this to null
    if (!nextTownLevelMet()) return this to null
    return copy(townLevel = next, townLevelSince = date.day + 1) to next
}

/** The population ceiling at today's [GameState.townLevel] (CTL-995): the village's, the town's or the city's. */
val GameState.populationCeiling: Int
    get() = when (townLevel) {
        TownLevel.VILLAGE -> villageCeiling
        TownLevel.TOWN -> townCeiling
        TownLevel.CITY -> cityCeiling
    }

/** [Action.SetGrowthPace]: the world's [GameState.growthPace], humans only, no clock (CTL-995). */
internal fun GameState.setGrowthPace(actor: String, pace: GrowthPace): Outcome =
    if (!player(actor).human) reject(Rejection.HumansOnly) else Outcome(copy(growthPace = pace))
