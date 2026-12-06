package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import java.io.File
import kotlin.math.roundToLong
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/** `--sweep name=from..to:step`: the tunable [name] at [from], [from] + [step], … up to [to], one run each. */
data class Sweep(val name: String, val from: Long, val to: Long, val step: Long) {
    val values: List<Long> get() = (from..to step step).toList()

    override fun toString(): String = "$name=$from..$to:$step"

    companion object {
        private val FORMAT = Regex("""([A-Za-z0-9]+)=(-?\d+)\.\.(-?\d+):(\d+)""")

        fun parse(text: String): Sweep {
            val match = FORMAT.matchEntire(text)
                ?: throw ScenarioException("--sweep needs name=from..to:step with whole numbers, got '$text'")
            val (name, from, to, step) = match.destructured
            val sweep = Sweep(name, from.toLong(), to.toLong(), step.toLong())
            if (sweep.step < 1 || sweep.to < sweep.from) {
                throw ScenarioException("--sweep '$text' needs from <= to and a step of 1 or more")
            }
            return sweep
        }
    }
}

/** A finished sweep: the [runs] for each value, and `sweep.csv`'s [table] (one row per value). */
class SweepResult(val sweep: Sweep, val runs: Map<Long, List<WorldRun>>, val table: CsvTable)

/**
 * Plays [scenario] once per value of [sweep], with [overrides] and the swept value on top, and sums each value's
 * run up in one `sweep.csv` row: the value, the money supply at the end and the run's flow totals (town.csv's
 * columns), and per actor the end net worth, the run's income and active hours, and income per hour (actors.csv's
 * columns), every number the mean over the seeds; then each check of [book]: `check_<id>` (pass, warn or n/a) and
 * `check_<id>_measured`. No storms-off or events-off twin is played (CTL-837, CTL-845), so Bad luck and Income in
 * every event read n/a in a sweep.
 */
fun runSweep(
    scenario: Scenario,
    sweep: Sweep,
    seeds: Int = scenario.seeds,
    years: Int = scenario.years,
    daily: Boolean = false,
    overrides: Map<String, JsonElement> = scenario.overrides,
    book: CheckBook = CheckBooks.load(),
): SweepResult {
    val runs = sweep.values.associateWith { value ->
        runWorld(scenario, seeds, years, daily, overrides + (sweep.name to JsonPrimitive(value)))
    }
    val actorIds = runs.values.first().first().world.seats.map { it.playerId }
    val table = CsvTable(
        listOf(sweep.name, "money_supply") + Recorder.FLOW_COLUMNS +
            actorIds.flatMap { id -> SWEEP_ACTOR_COLUMNS.map { "${id}_$it" } } +
            book.checks.flatMap { listOf("check_" + it.id, "check_${it.id}_measured") },
    )
    runs.forEach { (value, ofValue) ->
        val checks = runChecks(ofValue.map(SeedTables::of), book).flatMap { listOf(it.verdict.label, it.measured) }
        table.add(listOf(value) + sweepRow(ofValue, actorIds) + checks)
    }
    return SweepResult(sweep, runs, table)
}

private val SWEEP_ACTOR_COLUMNS = listOf("net_worth", "income", "active_hours", "income_per_hour")

private fun sweepRow(runs: List<WorldRun>, actorIds: List<String>): List<Any> {
    fun mean(values: List<Long>): Long = values.average().roundToLong()
    val supply = mean(runs.map { run -> Recorder.moneySupply(run.world.state) })
    val flows = MoneyFlow.entries.map { kind ->
        mean(runs.map { run -> run.recorder.town.column("flow_" + kind.name.lowercase()).sumOf { it.toLong() } })
    }
    val actors = actorIds.flatMap { id ->
        val rows = runs.map { run -> run.recorder.actorRows(id) }
        val netWorth = mean(rows.map { it.last().getValue("net_worth").toLong() })
        val income = mean(rows.map { ofSeed -> ofSeed.sumOf { it.getValue("income").toLong() } })
        val hours = rows.map { ofSeed -> ofSeed.sumOf { it.getValue("active_hours").toDouble() } }.average()
        listOf(
            netWorth,
            income,
            Recorder.decimal(hours),
            if (hours == 0.0) "" else Recorder.decimal(income / hours),
        )
    }
    return listOf(supply) + flows + actors
}

/**
 * Writes a sweep to [dir]: `sweep.csv`, starting with the overrides under the sweep and the sweep itself, and each
 * value's own CSVs in `<name>=<value>/`. The files written, `sweep.csv` first.
 */
fun writeSweep(result: SweepResult, overrides: Map<String, JsonElement>, dir: File): List<File> {
    dir.mkdirs()
    val comments = listOf("overrides: " + overridesLine(overrides), "sweep: ${result.sweep}")
    val sweepFile = File(dir, "sweep.csv").apply { writeText(result.table.text(comments)) }
    return listOf(sweepFile) + result.runs.flatMap { (value, runs) ->
        writeCsvs(runs, File(dir, "${result.sweep.name}=$value"))
    }
}
