package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.ProjectSize
import com.creativegrpcx.cutetownlife.core.sim.Role
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** Whether an actor stands for a human player or an AI neighbor (neighbors are only a tag until CTL-313). */
enum class Kind { HUMAN, NEIGHBOR }

/** How an actor plays its role: a brain setting layered on the role's brain ([Bot] describes each). */
enum class Style {
    /** A full day, the role's brain as it is. */
    CAREFUL,

    /** About half the day, skips a day a week, and lists some goods at the wrong tier. */
    CASUAL,

    /** A full day, and borrows whenever a loan pays more than its interest. */
    GREEDY,

    /** Logs in one day a week for a short morning. */
    IDLE,
}

/** How well a neighbor decides (used from CTL-312). */
enum class Difficulty { EASY, NORMAL, HARD }

/**
 * One seat in a scenario: who plays it, in which role and how, and the day it joins (1: from the start).
 * [sellLive]: a butcher sells its ready pigs live to the butcher shop instead of butchering them (CTL-315 findings).
 */
@Serializable
data class ActorSpec(
    val kind: Kind,
    val role: Role,
    val style: Style = Style.CAREFUL,
    val difficulty: Difficulty? = null,
    val joinDay: Int = 1,
    val sellLive: Boolean = false,
)

/** A town project the scenario finishes on the morning of [day] (no action builds projects yet). */
@Serializable
data class ProjectSpec(val day: Int, val size: ProjectSize)

/**
 * A world to simulate, read from `tools/sim-bots/scenarios/<name>.json`: [actors] play [years] years on each of
 * [seeds] seeds (1..seeds). [overrides] are tunable name → value on top of the design doc's numbers
 * ([com.creativegrpcx.cutetownlife.core.sim.Tunables]); [notes] are free text for the reader; [projects] finish on
 * their day.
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
)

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
        if (scenario.projects.any { it.day < 1 }) fail("projects", "has a day below 1")
        try {
            Balance.DEFAULT.withOverrides(scenario.overrides)
        } catch (e: IllegalArgumentException) {
            fail("overrides", "is wrong: ${e.message}")
        }
        return scenario
    }
}
