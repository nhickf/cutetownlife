package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * One `--solve tunable --for "check[: measure]" [--in from..to]`: [tunable] is a whole-number tunable's name, or
 * `name.key` for one entry of a map; [check] names a check by id or name and, after a colon, one of its measures.
 */
data class SolveTarget(val tunable: String, val check: String, val range: LongRange? = null) {
    override fun toString(): String = "$tunable for \"$check\"" + (range?.let { " in ${it.first}..${it.last}" } ?: "")
}

/** How a bisection ended: a [value] and what it measured, or why it stopped without one. */
sealed interface Bisected {
    data class Found(val value: Long, val measured: Double) : Bisected

    data class Stopped(val reason: String) : Bisected
}

/**
 * Finds the whole number in [range] whose [measure] is nearest [target], by bisection. The measure must move one way
 * as the value grows: equal at both ends, never reaching [target] over the range, or a middle value outside the ends'
 * measures all stop with a reason instead of a wrong answer, as does a value the check can't measure (null or ∞).
 * [inBand] picks, of the last two values, one in the band when only one of them is.
 */
fun bisect(
    range: LongRange,
    target: Double,
    inBand: (Double) -> Boolean = { true },
    show: (Double) -> String = { String.format(Locale.ROOT, "%.2f", it) },
    measure: (Long) -> Double?,
): Bisected {
    fun at(value: Long): Double? = measure(value)?.takeIf { it.isFinite() }
    var lo = range.first
    var hi = range.last
    if (lo >= hi) return Bisected.Stopped("the range $lo..$hi has no room to search")
    var atLo = at(lo) ?: return Bisected.Stopped("the check can't be measured at $lo")
    var atHi = at(hi) ?: return Bisected.Stopped("the check can't be measured at $hi")
    if (atLo == atHi) return Bisected.Stopped("the value doesn't move the check: ${show(atLo)} at both $lo and $hi")
    val rising = atHi > atLo
    if (target < minOf(atLo, atHi) || target > maxOf(atLo, atHi)) {
        return Bisected.Stopped(
            "out of range: from ${show(atLo)} at $lo to ${show(atHi)} at $hi, it never reaches ${show(target)}",
        )
    }
    while (hi - lo > 1) {
        val mid = lo + (hi - lo) / 2
        val atMid = at(mid) ?: return Bisected.Stopped("the check can't be measured at $mid")
        if (atMid < minOf(atLo, atHi) || atMid > maxOf(atLo, atHi)) {
            return Bisected.Stopped(
                "not monotone: ${show(atMid)} at $mid is outside ${show(atLo)} at $lo .. ${show(atHi)} at $hi",
            )
        }
        if (atMid == target) return Bisected.Found(mid, atMid)
        if ((atMid < target) == rising) {
            lo = mid
            atLo = atMid
        } else {
            hi = mid
            atHi = atMid
        }
    }
    val ends = listOf(lo to atLo, hi to atHi)
    val inside = ends.filter { inBand(it.second) }
    val (value, measured) = (inside.ifEmpty { ends }).minBy { abs(it.second - target) }
    return Bisected.Found(value, measured)
}

/** The number a band's measure aims for: its middle, or its finite end when it is open on one side. */
fun aim(band: ClosedFloatingPointRange<Double>): Double = when {
    band.start.isInfinite() && band.endInclusive.isInfinite() -> Double.NaN
    band.start.isInfinite() -> band.endInclusive
    band.endInclusive.isInfinite() -> band.start
    else -> (band.start + band.endInclusive) / 2
}

/** One run of the scenario during a solve, for `solve.csv`. */
data class SolveTry(
    val pass: Int,
    val tunable: String,
    val value: Long,
    val measure: String,
    val measured: Double?,
    val verdict: Verdict,
)

/** A target's answer: the [value] found (null when it [stopped]) and the one-line result. */
data class SolveAnswer(val target: SolveTarget, val value: Long?, val line: String, val stopped: Boolean)

/** A finished solve: each target's answer, every try, and how far the second pass moved each value. */
class SolveResult(val answers: List<SolveAnswer>, val tries: List<SolveTry>, val secondPass: List<String>) {
    /** The values found, as overrides: what `--set` would take to reproduce them. */
    val found: Map<String, Long> get() = answers.filter {
        it.value != null
    }.associate { it.target.tunable to it.value!! }
}

/** Raised for a solve that can't start: an unknown tunable, check or measure. */
class SolveException(message: String) : Exception(message)

/**
 * Back-solves [targets] on [scenario] (CTL-317). One target is plain bisection. Several are worked through in order,
 * each with the values found before it, then every earlier one is solved once more with all the others set (one pass
 * of coordinate descent); a value the second pass moves more than 5% is reported. Every run is the scenario's
 * [seeds] and [years]. Nothing changes a default: the answer is a proposal.
 */
fun solve(
    scenario: Scenario,
    targets: List<SolveTarget>,
    seeds: Int = scenario.seeds,
    years: Int = scenario.years,
    overrides: Map<String, JsonElement> = scenario.overrides,
    book: CheckBook = CheckBooks.load(),
): SolveResult {
    val base = Balance.DEFAULT.withOverrides(overrides)
    val tables = mutableMapOf<Map<String, JsonElement>, List<SeedTables>>()
    // The storms-off twins (CTL-837) only when Bad luck is a target: they double each run.
    val twins = targets.any { findCheck(book, it.check).first.id == "bad_luck" }
    // The events-off twins (CTL-845) likewise, only when Income in every event is a target.
    val withEventTwins = targets.any { findCheck(book, it.check).first.id == "event_income" }
    fun tablesFor(values: Map<String, Long>): List<SeedTables> {
        val all = values.entries.fold(overrides) { acc, (tunable, value) -> acc + override(base, acc, tunable, value) }
        return tables.getOrPut(all) {
            val runs = runWorld(scenario, seeds, years, overrides = all)
            SeedTables.of(
                runs,
                if (twins) stormTwins(scenario, seeds, years, all) else null,
                if (withEventTwins) eventTwins(scenario, seeds, years, all) else null,
            )
        }
    }
    val tries = mutableListOf<SolveTry>()
    val values = linkedMapOf<String, Long>()

    fun solveOne(target: SolveTarget, pass: Int): SolveAnswer {
        val current = currentValue(base, target.tunable)
        val range = target.range ?: defaultRange(current)
        val (spec, measureName) = findCheck(book, target.check)
        val rule = CheckRules.ALL.getValue(spec.id)
        val band = Band(spec.band)
        fun measureAt(value: Long): Measure {
            val measures = rule.measures(tablesFor(values + (target.tunable to value)), band)
            if (measures.isEmpty()) throw SolveException("check '${spec.id}' has no number to solve for in this run")
            return pick(spec, measures, measureName)
        }
        val probe = try {
            measureAt(range.first)
        } catch (e: IllegalArgumentException) {
            throw SolveException("${target.tunable} = ${range.first}: ${e.message}")
        }
        val what = label(spec, probe)
        val goal = aim(probe.band)
        if (goal.isNaN()) throw SolveException("$what has no band to aim for")
        val triesBefore = tries.size
        val bisected = try {
            bisect(range, goal, inBand = { it in probe.band }, show = probe.show) { value ->
                val measure = measureAt(value)
                tries += SolveTry(pass, target.tunable, value, what, measure.value, verdictOf(measure))
                measure.value
            }
        } catch (e: IllegalArgumentException) {
            throw SolveException("${target.tunable}: ${e.message}")
        }
        val runs = tries.size - triesBefore
        return when (bisected) {
            is Bisected.Found -> {
                values[target.tunable] = bisected.value
                val measure = measureAt(bisected.value)
                val bandText = bandText(measure)
                val verdict = if (measure.inBand ==
                    true
                ) {
                    "in band"
                } else {
                    "still out of band: no whole number lands in it"
                }
                SolveAnswer(
                    target,
                    bisected.value,
                    "${target.tunable} = ${bisected.value} → $what ${measure.show(
                        bisected.measured,
                    )} ($bandText, $verdict), $runs runs",
                    stopped = false,
                )
            }

            is Bisected.Stopped -> SolveAnswer(
                target,
                null,
                "${target.tunable} can't solve $what: ${bisected.reason} (${range.first}..${range.last}, $runs runs)",
                stopped = true,
            )
        }
    }

    val firstPass = targets.map { solveOne(it, pass = 1) }
    val secondPass = mutableListOf<String>()
    val answers = firstPass.toMutableList()
    if (targets.size > 1) {
        targets.dropLast(1).forEachIndexed { i, target ->
            val before = firstPass[i].value ?: return@forEachIndexed
            val again = solveOne(target, pass = 2)
            answers[i] = again
            val after = again.value ?: return@forEachIndexed secondPass.plusAssign("${target.tunable}: ${again.line}")
            val moved = if (before ==
                0L
            ) {
                (if (after == 0L) 0.0 else 100.0)
            } else {
                abs(after - before) * 100.0 / abs(before)
            }
            if (moved > SECOND_PASS_PERCENT) {
                secondPass += "${target.tunable} moved from $before to $after in the second pass (" +
                    String.format(Locale.ROOT, "%.0f", moved) + "%, more than $SECOND_PASS_PERCENT%)"
            }
        }
    }
    return SolveResult(answers, tries, secondPass)
}

private const val SECOND_PASS_PERCENT = 5

private val JSON = Json { encodeDefaults = true }

/** [tunable]'s value in [tunables]: a whole number, or for `name.key` that map entry. */
fun currentValue(tunables: Tunables, tunable: String): Long {
    val all = JSON.encodeToJsonElement(Tunables.serializer(), tunables).jsonObject
    val name = tunable.substringBefore('.')
    val element = all[name] ?: throw SolveException(
        "unknown tunable '$name'. Valid names: ${Tunables.NAMES.joinToString()}",
    )
    val value = if ('.' in tunable) {
        val map = element as? JsonObject ?: throw SolveException("'$name' isn't a map, so '$tunable' has no entry")
        map[tunable.substringAfter('.')] ?: throw SolveException(
            "'$name' has no entry '${tunable.substringAfter('.')}' (have: ${map.keys.joinToString()})",
        )
    } else {
        element
    }
    return (value as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
        ?: throw SolveException("'$tunable' isn't a whole number (it is $value), so it can't be solved for")
}

/** The override that sets [tunable] to [value] on top of [overrides]: the whole map for `name.key`. */
private fun override(
    base: Tunables,
    overrides: Map<String, JsonElement>,
    tunable: String,
    value: Long,
): Map<String, JsonElement> {
    if ('.' !in tunable) return mapOf(tunable to JsonPrimitive(value))
    val name = tunable.substringBefore('.')
    val map = overrides[name]?.jsonObject
        ?: JSON.encodeToJsonElement(Tunables.serializer(), base).jsonObject.getValue(name).jsonObject
    return mapOf(name to JsonObject(map + (tunable.substringAfter('.') to JsonPrimitive(value))))
}

/** Without `--in`: 0 to twice today's value (to 10 when it is 0), on the value's side of 0. */
fun defaultRange(current: Long): LongRange = when {
    current > 0 -> 0..current * 2
    current < 0 -> current * 2..0
    else -> 0L..10L
}

private fun normal(text: String) = text.lowercase().replace('–', '-').replace('—', '-').trim()

/** The check [text] names (id or name, before a colon) and the measure after the colon, if any. */
private fun findCheck(book: CheckBook, text: String): Pair<CheckSpec, String?> {
    val check = normal(text.substringBefore(':'))
    val measure = text.substringAfter(':', missingDelimiterValue = "").takeIf { it.isNotBlank() }?.let(::normal)
    val spec = book.checks.firstOrNull { normal(it.id) == check || normal(it.name) == check }
        ?: throw SolveException("no check '$check' (have: ${book.checks.joinToString { it.id }})")
    return spec to measure
}

private fun pick(spec: CheckSpec, measures: List<Measure>, name: String?): Measure {
    if (name == null) {
        return measures.singleOrNull() ?: measures.singleOrNull { it.name.isEmpty() } ?: throw SolveException(
            "check '${spec.id}' has several numbers; name one after a colon, e.g. \"${spec.id}: " +
                "${measures.first().name}\" (have: ${measures.joinToString { it.name.ifEmpty { "(the check)" } }})",
        )
    }
    return measures.firstOrNull { normal(it.name) == name } ?: throw SolveException(
        "check '${spec.id}' has no number '$name' (have: ${measures.joinToString {
            it.name.ifEmpty { "(the check)" }
        }})",
    )
}

private fun label(spec: CheckSpec, measure: Measure): String =
    spec.id + if (measure.name.isEmpty()) "" else " ${measure.name}"

private fun verdictOf(measure: Measure): Verdict = when (measure.inBand) {
    null -> Verdict.NA
    true -> Verdict.PASS
    false -> Verdict.WARN
}

private fun bandText(measure: Measure): String {
    val band = measure.band
    return when {
        band.start.isInfinite() -> "band ≤ ${measure.show(band.endInclusive)}"
        band.endInclusive.isInfinite() -> "band ≥ ${measure.show(band.start)}"
        else -> "band ${measure.show(band.start)}–${measure.show(band.endInclusive)}"
    }
}

/** Writes `solve.csv` (every try) to [dir], starting with the overrides under the solve and the targets. */
fun writeSolve(result: SolveResult, overrides: Map<String, JsonElement>, dir: File): File {
    dir.mkdirs()
    val table = CsvTable(listOf("pass", "tunable", "value", "check", "measured", "verdict"))
    result.tries.forEach { t ->
        table.add(
            listOf(
                t.pass,
                t.tunable,
                t.value,
                t.measure,
                t.measured?.let {
                    Recorder.decimal(it)
                } ?: "",
                t.verdict.label,
            ),
        )
    }
    val comments = listOf("overrides: " + overridesLine(overrides)) +
        result.answers.map { "solve: ${it.target}" }
    return File(dir, "solve.csv").apply { writeText(table.text(comments)) }
}
