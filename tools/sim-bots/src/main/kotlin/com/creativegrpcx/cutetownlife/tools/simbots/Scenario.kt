package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Style
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.EconomyEvent
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.ProjectSize
import com.creativegrpcx.cutetownlife.core.sim.ROLLED_KINDS
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** Whether an actor stands for a human player or an AI neighbor (neighbors are only a tag until CTL-313). */
enum class Kind { HUMAN, NEIGHBOR }

/**
 * One seat in a scenario: who plays it, in which role and how, and the day it joins (1: from the start).
 * [sellLive]: a butcher sells its ready pigs live to the butcher shop instead of butchering them (CTL-315 findings).
 * [startDelayMinutes]: its first action of the day waits that long on its own clock (a player who starts later in
 * the day). [realTimeOrder]: its place in every day's real-time order (lower acts first; actors without one keep the
 * daily rotation after them). Together they model players acting at different real times (CTL-319). [miner]: a farmer
 * or a worker with the miner sub-role (CTL-704).
 */
@Serializable
data class ActorSpec(
    val kind: Kind,
    val role: Role,
    val style: Style = Style.CAREFUL,
    val difficulty: Difficulty? = null,
    val joinDay: Int = 1,
    val sellLive: Boolean = false,
    val startDelayMinutes: Int = 0,
    val realTimeOrder: Int? = null,
    val miner: Boolean = false,
)

/**
 * A town project the scenario finishes on the morning of [day] (the AI Chief is off in sim-bots worlds unless a
 * scenario turns it on, CTL-932).
 */
@Serializable
data class ProjectSpec(val day: Int, val size: ProjectSize)

/**
 * An economy event the scenario schedules (CTL-406): [kind] from the morning of [day], for [days] days (the kind's
 * [Tunables.eventDays] when left out) at [strength] (when left out: the middle of its [Tunables.eventStrengthPercent]
 * range, a festival's [Tunables.festivalBoostPercent], inflation's [Tunables.inflationPercent]), on [item] for a
 * bumper harvest (a crop the wholesale market trades) or an animal disease (pork or chicken meat). It is announced
 * its kind's [Tunables.eventNoticeDays] before, like a rolled one (a festival and inflation the night before). An
 * animal disease picks its affected players on its first morning, as a rolled one does.
 */
@Serializable
data class EventSpec(
    val kind: EconomyEventKind,
    val day: Int,
    val days: Int? = null,
    val strength: Int? = null,
    val item: String? = null,
) {
    /** The engine's event for this spec, with [tunables]' defaults. */
    fun event(tunables: Tunables): EconomyEvent {
        val range = tunables.eventStrengthPercent[kind]
        val defaultStrength = when (kind) {
            EconomyEventKind.FESTIVAL_BOOM -> tunables.festivalBoostPercent
            EconomyEventKind.INFLATION -> tunables.inflationPercent
            else -> range?.let { (it.from + it.to + 1) / 2 } ?: 0
        }
        return EconomyEvent(
            kind = kind,
            startDay = day,
            days = days ?: tunables.eventDays[kind] ?: 1,
            strength = strength ?: defaultStrength,
            itemId = item,
            announcedOn = day - (tunables.eventNoticeDays[kind] ?: 1),
        )
    }
}

/**
 * A world to simulate, read from `tools/sim-bots/scenarios/<name>.json`: [actors] play [years] years on each of
 * [seeds] seeds (1..seeds). [overrides] are tunable name → value on top of the design doc's numbers
 * ([com.creativegrpcx.cutetownlife.core.sim.Tunables]); [notes] are free text for the reader; [projects] finish on
 * their day; [events] are economy events on top of the ones the world rolls (set `economyEvents` to `OFF` for only
 * these). The quarry road opens on the morning of [quarryOpensDay] (CTL-703; null: never).
 */
@Serializable
data class Scenario(
    val name: String,
    val years: Int,
    val seeds: Int,
    val actors: List<ActorSpec>,
    val overrides: Map<String, JsonElement> = emptyMap(),
    val notes: String = "",
    val projects: List<ProjectSpec> = emptyList(),
    val events: List<EventSpec> = emptyList(),
    val quarryOpensDay: Int? = null,
)

/**
 * Why [events] can't be scheduled, or null when they can: bad days or items, or two of the rolled kinds
 * ([ROLLED_KINDS], the one-at-a-time cap) running at once.
 */
private fun checkEvents(events: List<EventSpec>, tunables: Tunables): String? {
    events.forEach { spec ->
        if (spec.day < 1) return "has a day below 1"
        if ((spec.days ?: 1) < 1) return "has days below 1"
        val needsItem = when (spec.kind) {
            EconomyEventKind.BUMPER_HARVEST -> Wholesale.goods(tunables) - ANIMAL_GOODS
            EconomyEventKind.ANIMAL_DISEASE -> setOf(ItemIds.PORK, ItemIds.CHICKEN_MEAT)
            else -> null
        }
        if (needsItem != null && spec.item !in needsItem) return "${spec.kind} needs an item in ${needsItem.sorted()}"
    }
    val seasonal = events.filter { it.kind in ROLLED_KINDS }.map { it.event(tunables) }
    seasonal.forEachIndexed { i, a ->
        seasonal.drop(i + 1).firstOrNull { b -> a.startDay <= b.endDay && b.startDay <= a.endDay }?.let { b ->
            return "has ${a.kind} (day ${a.startDay}) and ${b.kind} (day ${b.startDay}) running at once"
        }
    }
    return null
}

private val ANIMAL_GOODS = setOf(ItemIds.EGG, ItemIds.CHICKEN_MEAT, ItemIds.PORK)

/** A scenario file that can't be used; the message names the file and the field. */
class ScenarioException(message: String) : Exception(message)

/** Reads scenario files. Unknown fields, roles, kinds, styles or tunables fail with a [ScenarioException]. */
object Scenarios {
    /** Where the files live, relative to the module (the working directory of `run` and `test`). */
    val DIR = File("scenarios")

    private val json = Json { ignoreUnknownKeys = false }

    /** Every scenario in [dir], by file name. */
    fun all(dir: File = DIR): List<Scenario> =
        (dir.listFiles { file -> file.extension == "json" } ?: throw ScenarioException("no scenario folder at $dir"))
            .sortedBy { it.name }
            .map { load(it) }

    /** The scenario `<name>.json` in [dir]. */
    fun named(name: String, dir: File = DIR): Scenario {
        val file = File(dir, "$name.json")
        if (!file.exists()) {
            val known = dir.listFiles { f -> f.extension == "json" }.orEmpty().map { it.nameWithoutExtension }.sorted()
            throw ScenarioException("no scenario '$name' in $dir (have: ${known.joinToString()})")
        }
        return load(file)
    }

    fun load(file: File): Scenario = parse(file.name, file.readText())

    /** [text] as a scenario; [fileName] goes into every error message. */
    fun parse(fileName: String, text: String): Scenario {
        val scenario = try {
            json.decodeFromString<Scenario>(text)
        } catch (e: SerializationException) {
            throw ScenarioException("$fileName: ${e.message.orEmpty().lineSequence().first()}")
        } catch (e: IllegalArgumentException) {
            throw ScenarioException("$fileName: ${e.message.orEmpty().lineSequence().first()}")
        }
        fun fail(field: String, why: String): Nothing = throw ScenarioException("$fileName: field '$field' $why")
        if (scenario.name != fileName.removeSuffix(".json")) fail("name", "must match the file name")
        if (scenario.years < 1) fail("years", "must be 1 or more")
        if (scenario.seeds < 1) fail("seeds", "must be 1 or more")
        if (scenario.actors.isEmpty()) fail("actors", "must list at least one actor")
        if (scenario.actors.any { it.joinDay < 1 }) fail("actors", "has a joinDay below 1")
        if (scenario.actors.none { it.joinDay == 1 }) fail("actors", "needs at least one actor from day 1")
        val dayLength = Clock.DAY_END.minutes - Clock.DAY_START.minutes
        if (scenario.actors.any { it.startDelayMinutes !in 0 until dayLength }) {
            fail("actors", "has a startDelayMinutes outside 0..${dayLength - 1}")
        }
        if (scenario.actors.any { it.miner && it.role != Role.FARMER && it.role != Role.WORKER }) {
            fail("actors", "has a miner that isn't a farmer or a worker")
        }
        if (scenario.projects.any { it.day < 1 }) fail("projects", "has a day below 1")
        if ((scenario.quarryOpensDay ?: 1) < 1) fail("quarryOpensDay", "must be 1 or more")
        val tunables = try {
            Balance.DEFAULT.withOverrides(scenario.overrides)
        } catch (e: IllegalArgumentException) {
            fail("overrides", "is wrong: ${e.message}")
        }
        checkEvents(scenario.events, tunables)?.let { fail("events", it) }
        return scenario
    }
}
