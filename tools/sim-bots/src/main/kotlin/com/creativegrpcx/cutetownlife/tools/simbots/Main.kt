package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Brain
import com.creativegrpcx.cutetownlife.core.ai.ButcherBrain
import com.creativegrpcx.cutetownlife.core.ai.DayReport
import com.creativegrpcx.cutetownlife.core.ai.FarmerBrain
import com.creativegrpcx.cutetownlife.core.ai.FisherBrain
import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.ai.VendorBrain
import com.creativegrpcx.cutetownlife.core.ai.WorkerBrain
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.tools.simbots.World.Companion.withDrama
import java.io.File
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * A bot's Balancing targets from the design doc: 7-day averages of daily net in pesos (the cash change less what
 * went to upgrades, [MoneyFlow.UPGRADES]: operating income's rule, CTL-834), for week 1 (days 1–7),
 * days 8–14 when the role has one ([days8to14], the butcher's, CTL-520) and days 24–30. [pendingPo] names the rule
 * that keeps a target out of reach by tuning alone; the gate then reports the bot without failing, instead of the
 * range being loosened.
 */
data class Target(
    val week1: LongRange,
    val lastWeek: LongRange,
    val pendingPo: String? = null,
    val days8to14: LongRange? = null,
)

/**
 * One bot on one seed, summed up for the report. Its averages are of [operatingNet]: each day's cash change with
 * the money spent on upgrades ([MoneyFlow.UPGRADES]: tools, the house, plots, the stall display) left out.
 */
data class BotRun(val bot: String, val seed: Int, val days: List<DayReport>, val rejections: Int) {
    /** The average net of days 1–7. */
    val week1Average: Long get() = average(0 until 7)

    /** The average net of days 8–14. */
    val days8to14Average: Long get() = average(7 until 14)

    /** The average net of days 24–30. */
    val lastWeekAverage: Long get() = average(23 until 30)

    val cashDay30: Long get() = days[29].cashAfter
    val lowestCash: Long get() = days.minOf { it.cashAfter }

    private fun average(range: IntRange): Long = range.map { days[it].operatingNet }.average().toLong()
}

/**
 * The day's cash change less what went to upgrades ([MoneyFlow.UPGRADES], [MoneyFlow.FURNITURE], CTL-854, and
 * [MoneyFlow.JEWELRY], CTL-899, and [MoneyFlow.DONATION], CTL-932; negative
 * when spent): the operating income
 * the world runner's checks use (income less upgrades). A bot plays alone at its table, so the night's players are
 * its own.
 */
val DayReport.operatingNet: Long
    get() = net - night.players.sumOf {
        (it.flows[MoneyFlow.UPGRADES] ?: 0L) + (it.flows[MoneyFlow.FURNITURE] ?: 0L) +
            (it.flows[MoneyFlow.JEWELRY] ?: 0L) + (it.flows[MoneyFlow.DONATION] ?: 0L)
    }

/** One bot's result over every seed: the median of the seeds' 7-day averages, and whether each is in its range. */
data class GateResult(
    val bot: String,
    val target: Target,
    val week1: Long,
    val lastWeek: Long,
    val days8to14: Long = 0,
) {
    val week1Ok: Boolean get() = week1 in target.week1
    val days8to14Ok: Boolean get() = target.days8to14 == null || days8to14 in target.days8to14
    val lastWeekOk: Boolean get() = lastWeek in target.lastWeek

    /** True when every median is in range; a `pending PO` bot passes the gate whatever its numbers. */
    val passes: Boolean get() = target.pendingPo != null || (week1Ok && days8to14Ok && lastWeekOk)
}

/** An open upper end for targets like the butcher's "₱0 or more". */
private const val NO_LIMIT = Long.MAX_VALUE

val TARGETS: Map<String, Target> = mapOf(
    "Farmer" to Target(
        week1 = 300L..500L,
        lastWeek = 1_800L..2_500L,
        pendingPo = "the 4 starting plots already earn about P760 a day in week 1, above range; leased plots and " +
            "Farming yields (CTL-310) lift days 24-30 to about P1,420, short of P1,800, now that wholesale buys " +
            "12% under its middle price (Design Review E4, CTL-404)",
    ),
    "Vendor" to Target(
        week1 = 400L..700L,
        lastWeek = 2_000L..2_800L,
        pendingPo = "with P2,000 to start, a stall cap of 35 units a good a day (E1) and wholesale stock 12% over " +
            "its middle price (E4), week 1 earns about P940, above range, and days 24-30 about P830: the cap keeps " +
            "the stall from doubling its sales, and nothing yet makes a vendor's margin grow (E2: CTL-407)",
    ),
    "Butcher" to Target(
        // A patient role (CTL-520): week 1 at -P100 a day or more, days 8-14 at -P10 a day or more.
        week1 = -100L..NO_LIMIT,
        days8to14 = -10L..NO_LIMIT,
        lastWeek = 2_000L..2_800L,
        pendingPo = "this report is cash: day 1 buys 8 chicks, feed and a P1,000 piglet, about -P670 a day over " +
            "week 1 (the world runner's Early targets count operating income, with a growing animal's feed held " +
            "with it, CTL-520); days 24-30 earn about P1,610 while the pigs grow, short of P2,000",
    ),
    "Worker" to Target(
        week1 = 350L..500L,
        lastWeek = 700L..900L,
        pendingPo = "2 shifts a day at P280 (P400 as foreman from Labor 4) x 1.15 (Design Review M1) earn P644 in " +
            "week 1 and P920 by days 24-30: inside the doc's side-job targets (P450-650 / P700-950), above these",
    ),
    // The fisher's own bands (CTL-834, PO 2026-12-06): +/-20% of the long-run median role a day (P1,515).
    "Fisher" to Target(
        week1 = 700L..1_200L,
        lastWeek = 1_200L..1_800L,
    ),
)

val SEEDS: List<Int> = listOf(1, 2, 3, 4, 5)

const val REPORT_DAYS = 30

/** The report's tunables: the defaults with incidents Off and politics Clean, as in the worlds (CTL-956). */
val BOT_TUNABLES: Tunables = Balance.DEFAULT.withDrama(DramaKept())

/** The bots in the report, one of each role, for [seed], each alone on a new game at [BOT_TUNABLES]. */
fun bots(seed: Int): List<Brain> = listOf(
    FarmerBrain(Table(GameState.newFarmer(seed, BOT_TUNABLES)), SOLO_PLAYER_ID),
    VendorBrain(seed, GameState.newVendor(seed, BOT_TUNABLES)),
    ButcherBrain(seed, GameState.newButcher(seed, BOT_TUNABLES)),
    WorkerBrain(seed, GameState.newWorker(seed, BOT_TUNABLES)),
    FisherBrain(seed, GameState.newFisher(seed, BOT_TUNABLES)),
)

/** Plays every bot on every seed for [REPORT_DAYS] days. */
fun runAll(play: (Int) -> List<Brain> = ::bots): List<BotRun> = SEEDS.flatMap { seed ->
    play(seed).map { bot -> BotRun(bot.name, seed, bot.play(REPORT_DAYS), bot.rejections.size) }
}

/** The balance gate: each bot's median over the seeds (Design Review M3) against its [targets]. */
fun gate(runs: List<BotRun>, targets: Map<String, Target> = TARGETS): List<GateResult> =
    runs.groupBy { it.bot }.map { (bot, ofBot) ->
        GateResult(
            bot = bot,
            target = targets.getValue(bot),
            week1 = median(ofBot.map { it.week1Average.toDouble() })!!.toLong(),
            days8to14 = median(ofBot.map { it.days8to14Average.toDouble() })!!.toLong(),
            lastWeek = median(ofBot.map { it.lastWeekAverage.toDouble() })!!.toLong(),
        )
    }

/** The report as text: one row per bot and seed, then the gate per bot, and flags for negative cash and refusals. */
fun report(runs: List<BotRun>, targets: Map<String, Target> = TARGETS): String = buildString {
    appendLine(
        "Balance report: 7-day averages of daily net (cash change, night included, upgrades left out) vs the " +
            "design doc's targets",
    )
    appendLine("The gate (:tools:sim-bots:test) checks each bot's median over ${SEEDS.size} seeds.")
    appendLine()
    val header = listOf("Bot", "Seed", "Week 1", "Days 24-30", "Cash day 30", "Lowest cash")
    val rows = runs.map { run ->
        listOf(
            run.bot,
            run.seed.toString(),
            peso(run.week1Average),
            peso(run.lastWeekAverage),
            peso(run.cashDay30),
            peso(run.lowestCash) + if (run.lowestCash < 0) "  NEGATIVE" else "",
        )
    }
    table(header, rows)
    appendLine()
    val results = gate(runs, targets)
    table(
        listOf("Gate", "Week 1", "Target", "", "Days 8-14", "Target", "", "Days 24-30", "Target", "", "Status"),
        results.map { result ->
            listOf(
                result.bot,
                peso(result.week1),
                range(result.target.week1),
                if (result.week1Ok) "ok" else "miss",
                peso(result.days8to14),
                result.target.days8to14?.let(::range) ?: "-",
                if (result.target.days8to14 == null) {
                    ""
                } else if (result.days8to14Ok) {
                    "ok"
                } else {
                    "miss"
                },
                peso(result.lastWeek),
                range(result.target.lastWeek),
                if (result.lastWeekOk) "ok" else "miss",
                when {
                    result.target.pendingPo != null -> "pending PO"
                    result.passes -> "pass"
                    else -> "FAIL"
                },
            )
        },
    )
    results.filter { it.target.pendingPo != null }.forEach {
        appendLine()
        appendLine("${it.bot} pending PO: ${it.target.pendingPo}.")
    }
    val negative = runs.filter { it.lowestCash < 0 }
    if (negative.isNotEmpty()) {
        appendLine()
        appendLine(
            "Negative cash (a bug: cash never goes below 0): " + negative.joinToString {
                "${it.bot} seed ${it.seed}"
            },
        )
    }
    val rejected = runs.filter { it.rejections > 0 }
    if (rejected.isNotEmpty()) {
        appendLine()
        appendLine(
            "Refused actions (a bot bug): " + rejected.joinToString { "${it.bot} seed ${it.seed}: ${it.rejections}" },
        )
    }
}

internal fun StringBuilder.table(header: List<String>, rows: List<List<String>>) {
    val widths = header.indices.map { col -> (rows.map { it[col] } + header[col]).maxOf { it.length } }
    fun line(cells: List<String>) = cells.mapIndexed { i, cell -> cell.padEnd(widths[i]) }.joinToString("  ").trimEnd()
    appendLine(line(header))
    appendLine(widths.joinToString("  ") { "-".repeat(it) })
    rows.forEach { appendLine(line(it)) }
}

internal fun peso(amount: Long): String = (if (amount < 0) "-P" else "P") + "%,d".format(kotlin.math.abs(amount))

private fun range(range: LongRange): String =
    if (range.last == NO_LIMIT) "${peso(range.first)} or more" else "${peso(range.first)}–${peso(range.last)}"

/**
 * With no arguments, prints the balance report (CI runs it on PRs into main: `./gradlew :tools:sim-bots:run`).
 * `world ...` plays scenario files instead ([WorldCommand.USAGE]): every file, or the ones named, and writes each
 * one's CSVs to `build/sim/<scenario>/` (`--daily` adds `days.csv` and `prices.csv`; a sweep writes `sweep.csv` and a
 * folder a value; `--findings` plays each scenario with events off and board posting off too and prints CTL-409's
 * [Findings]). `payback` prints the stall display's payback for a vendor alone ([DisplayPayback]).
 */
fun main(args: Array<String>) {
    if (args.isEmpty()) {
        print(report(runAll()))
        return
    }
    if (args.first() == "payback") {
        print(DisplayPayback.report())
        println()
        print(DisplayPayback.report(days = GameDate.DAYS_PER_YEAR))
        return
    }
    try {
        val command = WorldCommand.parse(args.toList())
        command.scenarios().forEach { scenario -> command.run(scenario) }
    } catch (e: ScenarioException) {
        System.err.println(e.message)
        System.err.println(WorldCommand.USAGE)
        kotlin.system.exitProcess(2)
    }
}

/**
 * `world` arguments: scenario names (none: all), [seeds] / [years] in place of each scenario's own, [daily] for a
 * `days.csv` row per actor per day (and a `prices.csv` row per good per day), [findings] for CTL-409's extra
 * measures, and what-if numbers: [overrides] go on top of each scenario's own (from
 * `--overrides file.json`, then each `--set name=value`, later ones winning), and [sweep] runs once per value.
 */
data class WorldCommand(
    val names: List<String>,
    val seeds: Int?,
    val years: Int?,
    val daily: Boolean = false,
    val overrides: Map<String, JsonElement> = emptyMap(),
    val sweep: Sweep? = null,
    val solves: List<SolveTarget> = emptyList(),
    val findings: Boolean = false,
) {
    fun scenarios(): List<Scenario> = if (names.isEmpty()) Scenarios.all() else names.map { Scenarios.named(it) }

    /** Plays [scenario] as asked, prints its report and writes its CSVs. */
    fun run(scenario: Scenario) {
        val seeds = seeds ?: scenario.seeds
        val years = years ?: scenario.years
        val overrides = scenario.overrides + overrides
        try {
            val book = CheckBooks.load()
            if (solves.isNotEmpty()) {
                val result = solve(scenario, solves, seeds, years, overrides, book)
                println("Solve on ${scenario.name}, ${years * GameDate.DAYS_PER_YEAR} days x $seeds seeds")
                println("Overrides: " + if (overrides.isEmpty()) "none" else overridesLine(overrides))
                result.answers.forEach { println(it.line) }
                result.secondPass.forEach { println("Second pass: $it") }
                if (result.found.isNotEmpty()) {
                    val sets = setArguments(result.found, overrides).joinToString(" ") { "--set $it" }
                    println("Proposal only (no default changed); to rerun: $sets")
                }
                println("Tries: " + writeSolve(result, overrides, simOutputDir(scenario.name)).path)
            } else if (sweep == null) {
                val runs = runWorld(scenario, seeds, years, daily, overrides)
                // Bad luck reads each storm against the same seeds with no storm (CTL-837).
                val twins = stormTwins(scenario, seeds, years, overrides)
                // Income in every event reads each event against the same seeds with events off (CTL-845).
                val eventRuns = eventTwins(scenario, seeds, years, overrides)
                print(worldReport(runs))
                println()
                print(checksReport(runChecks(SeedTables.of(runs, twins, eventRuns), book)))
                if (findings) {
                    println()
                    print(Findings.of(scenario, seeds, years, overrides, book, runs, twins, eventRuns).report())
                }
                println("CSVs: " + writeCsvs(runs, simOutputDir(scenario.name)).joinToString { it.path })
            } else {
                val result = runSweep(scenario, sweep, seeds, years, daily, overrides, book)
                result.runs.values.forEach { runs ->
                    print(worldReport(runs))
                    println(checksSummary(runChecks(runs.map(SeedTables::of), book)))
                }
                val files = writeSweep(result, overrides, simOutputDir(scenario.name))
                println("Sweep $sweep: ${files.first().path}, each value's CSVs in ${files.first().parent}/")
            }
        } catch (e: IllegalArgumentException) {
            throw ScenarioException("${scenario.name}: ${e.message}")
        } catch (e: SolveException) {
            throw ScenarioException("${scenario.name}: ${e.message}")
        }
        println()
    }

    companion object {
        const val USAGE = "usage: world [scenario ...] [--seeds N] [--years N] [--daily] [--findings] " +
            "[--set name=value ...] " +
            "[--overrides file.json] [--sweep name=from..to:step] " +
            "[--solve tunable[.key] --for \"check[: measure]\" [--in from..to] ...]"

        fun parse(args: List<String>): WorldCommand {
            if (args.firstOrNull() != "world") throw ScenarioException("unknown command '${args.firstOrNull()}'")
            val names = mutableListOf<String>()
            var seeds: Int? = null
            var years: Int? = null
            var daily = false
            var findings = false
            var fromFile = emptyMap<String, JsonElement>()
            val sets = mutableMapOf<String, JsonElement>()
            var sweep: Sweep? = null
            val solves = mutableListOf<SolveTarget>()
            val rest = args.drop(1).iterator()
            while (rest.hasNext()) {
                when (val arg = rest.next()) {
                    "--seeds" -> seeds = count(arg, rest)
                    "--years" -> years = count(arg, rest)
                    "--daily" -> daily = true
                    "--findings" -> findings = true
                    "--set" -> sets += set(value(arg, rest))
                    "--overrides" -> fromFile = overridesFile(File(value(arg, rest)))
                    "--sweep" -> sweep = Sweep.parse(value(arg, rest))
                    "--solve" -> solves += SolveTarget(value(arg, rest), check = "")
                    "--for" -> solves[lastSolve(solves, arg)] = solves.last().copy(check = value(arg, rest))
                    "--in" -> solves[lastSolve(solves, arg)] = solves.last().copy(range = range(value(arg, rest)))
                    else -> if (arg.startsWith("--")) throw ScenarioException("unknown option '$arg'") else names += arg
                }
            }
            solves.firstOrNull { it.check.isEmpty() }?.let {
                throw ScenarioException("--solve ${it.tunable} needs --for \"check\" after it")
            }
            if (solves.isNotEmpty() && sweep != null) throw ScenarioException("--solve and --sweep can't run together")
            if (findings && (sweep != null || solves.isNotEmpty())) {
                throw ScenarioException("--findings runs with a plain world run, not --sweep or --solve")
            }
            val overrides = fromFile + sets
            try {
                Balance.DEFAULT.withOverrides(overrides)
                sweep?.let { Balance.DEFAULT.withOverrides(overrides + (it.name to JsonPrimitive(it.from))) }
            } catch (e: IllegalArgumentException) {
                throw ScenarioException(e.message.orEmpty())
            }
            return WorldCommand(names, seeds, years, daily, overrides, sweep, solves, findings)
        }

        private fun lastSolve(solves: List<SolveTarget>, option: String): Int =
            if (solves.isEmpty()) throw ScenarioException("$option goes after a --solve") else solves.lastIndex

        private fun range(text: String): LongRange {
            val match = Regex("""(-?\d+)\.\.(-?\d+)""").matchEntire(text)
                ?: throw ScenarioException("--in needs from..to with whole numbers, got '$text'")
            val (from, to) = match.destructured
            if (to.toLong() <= from.toLong()) throw ScenarioException("--in '$text' needs from < to")
            return from.toLong()..to.toLong()
        }

        /**
         * The `--set` arguments for [found] values: one per tunable, and one per map with all its solved entries
         * together (separate ones would overwrite each other).
         */
        fun setArguments(found: Map<String, Long>, overrides: Map<String, JsonElement>): List<String> {
            val plain = found.filterKeys { '.' !in it }.map { (tunable, value) -> "$tunable=$value" }
            val maps = found.filterKeys {
                '.' in it
            }.entries.groupBy { it.key.substringBefore('.') }.map { (name, entries) ->
                val current = Balance.DEFAULT.withOverrides(overrides)
                val map = Json { encodeDefaults = true }.encodeToJsonElement(Tunables.serializer(), current)
                    .jsonObject.getValue(name).jsonObject
                "$name=" + JsonObject(map + entries.associate { it.key.substringAfter('.') to JsonPrimitive(it.value) })
            }
            return plain + maps
        }

        /** `name=value` for `--set`: a map entry `name.key` becomes the whole map with that entry changed. */
        fun setArgument(tunable: String, value: Long, overrides: Map<String, JsonElement>): String {
            if ('.' !in tunable) return "$tunable=$value"
            val name = tunable.substringBefore('.')
            val current = Balance.DEFAULT.withOverrides(overrides)
            val map = Json { encodeDefaults = true }.encodeToJsonElement(Tunables.serializer(), current)
                .jsonObject.getValue(name).jsonObject
            return "$name=" + JsonObject(map + (tunable.substringAfter('.') to JsonPrimitive(value)))
        }

        private fun value(option: String, rest: Iterator<String>): String =
            if (rest.hasNext()) rest.next() else throw ScenarioException("$option needs a value")

        private fun count(option: String, rest: Iterator<String>): Int {
            val value = if (rest.hasNext()) rest.next() else null
            return value?.toIntOrNull()?.takeIf { it >= 1 }
                ?: throw ScenarioException("$option needs a number of 1 or more, got '${value.orEmpty()}'")
        }

        /** `name=value`: the value is JSON (`85`, `{"rice":150}`), or a plain string when it isn't. */
        private fun set(text: String): Pair<String, JsonElement> {
            val name = text.substringBefore('=', missingDelimiterValue = "")
            if (name.isEmpty()) throw ScenarioException("--set needs name=value, got '$text'")
            val raw = text.substringAfter('=')
            val value = try {
                Json.parseToJsonElement(raw)
            } catch (e: SerializationException) {
                JsonPrimitive(raw)
            }
            return name to value
        }

        private fun overridesFile(file: File): Map<String, JsonElement> {
            if (!file.exists()) throw ScenarioException("--overrides: no file $file")
            return try {
                Json.parseToJsonElement(file.readText()).jsonObject
            } catch (e: SerializationException) {
                throw ScenarioException("--overrides $file: ${e.message.orEmpty().lineSequence().first()}")
            } catch (e: IllegalArgumentException) {
                throw ScenarioException("--overrides $file must be a JSON object of tunable name to value")
            }
        }
    }
}
