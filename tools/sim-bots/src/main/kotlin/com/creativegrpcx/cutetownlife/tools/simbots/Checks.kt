package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Style
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A check's outcome: in its band, out of it (advisory: never fails CI), not measurable yet, or measured without a
 * verdict (a [CheckSpec.reportOnly] check).
 */
enum class Verdict(val label: String) { PASS("pass"), WARN("warn"), NA("n/a"), REPORT("report") }

/**
 * One check as `checks.json` describes it: [id] (the rule's name in [CheckRules]), the report's [group] and
 * [name], and its [band] (numbers the rule reads by name). [note] prints under the table. A [reportOnly] check is
 * measured and printed (and can be solved for) but gets no verdict.
 */
@Serializable
data class CheckSpec(
    val id: String,
    val group: String,
    val name: String,
    val band: JsonObject = JsonObject(emptyMap()),
    val note: String = "",
    val reportOnly: Boolean = false,
)

/** The checks to run, in report order. */
@Serializable
data class CheckBook(val checks: List<CheckSpec>)

/** One check's line in the table. */
data class CheckResult(val spec: CheckSpec, val measured: String, val band: String, val verdict: Verdict)

/**
 * One seed's CSV tables, as the report reads them (rows as column name → value); [days] is how long the run was.
 * A check reads only the columns it needs, so a hand-made table can hold just those. [twin] is the same seed played
 * with no storm rolled (CTL-837, [stormTwins]): Bad luck reads each storm against it; null when the run had none.
 * [eventTwin] is the same seed played with every economy event off (CTL-845, [eventTwins]): Income in every event
 * reads each event's window against it; null when the run had none. [scenario] is the scenario's name (a check may
 * read a band only in some scenarios: Early targets' `reportOnlyIn`, CTL-849); empty for a hand-made table.
 */
class SeedTables(
    val days: Int,
    val actors: List<Map<String, String>> = emptyList(),
    val town: List<Map<String, String>> = emptyList(),
    val goods: List<Map<String, String>> = emptyList(),
    val daily: List<Map<String, String>> = emptyList(),
    val milestones: List<Map<String, String>> = emptyList(),
    val events: List<Map<String, String>> = emptyList(),
    val prices: List<Map<String, String>> = emptyList(),
    val twin: SeedTables? = null,
    val eventTwin: SeedTables? = null,
    val scenario: String = "",
) {
    companion object {
        fun of(run: WorldRun, twin: WorldRun? = null, eventTwin: WorldRun? = null): SeedTables = SeedTables(
            days = run.days,
            actors = run.recorder.actors.records(),
            town = run.recorder.town.records(),
            goods = run.recorder.goods.records(),
            daily = run.recorder.days.records(),
            milestones = run.recorder.milestones.records(),
            events = run.recorder.events.records(),
            prices = run.recorder.prices.records(),
            twin = twin?.let { of(it) },
            eventTwin = eventTwin?.let { of(it) },
            scenario = run.scenario.name,
        )

        /**
         * [runs] as tables, each with its seed's storms-off [twins] (CTL-837) and events-off [eventTwins] (CTL-845)
         * when given.
         */
        fun of(runs: List<WorldRun>, twins: List<WorldRun>?, eventTwins: List<WorldRun>? = null): List<SeedTables> =
            runs.mapIndexed { i, run -> of(run, twins?.getOrNull(i), eventTwins?.getOrNull(i)) }
    }
}

/** Reads `checks.json`; a bad file fails with a [ScenarioException] naming it. */
object CheckBooks {
    /** Read at run time from the module folder, so a band changes without a rebuild. */
    val FILE = File("checks.json")

    private val json = Json { ignoreUnknownKeys = false }

    fun load(file: File = FILE): CheckBook {
        if (!file.exists()) throw ScenarioException("no checks file at $file")
        return parse(file.name, file.readText())
    }

    fun parse(fileName: String, text: String): CheckBook {
        val book = try {
            json.decodeFromString<CheckBook>(text)
        } catch (e: SerializationException) {
            throw ScenarioException("$fileName: ${e.message.orEmpty().lineSequence().first()}")
        } catch (e: IllegalArgumentException) {
            throw ScenarioException("$fileName: ${e.message.orEmpty().lineSequence().first()}")
        }
        book.checks.firstOrNull { it.id !in CheckRules.ALL }?.let {
            throw ScenarioException("$fileName: unknown check '${it.id}' (have: ${CheckRules.ALL.keys.joinToString()})")
        }
        return book
    }
}

/** Runs every check of [book] on the seeds of one scenario. */
fun runChecks(seeds: List<SeedTables>, book: CheckBook): List<CheckResult> = book.checks.map { spec ->
    val rule = CheckRules.ALL.getValue(spec.id)
    val band = Band(spec.band)
    val (verdict, measured) = rule.judge(seeds, band)
    val reported = spec.reportOnly && verdict != Verdict.NA
    CheckResult(spec, measured, rule.bandText(band), if (reported) Verdict.REPORT else verdict)
}

/** The checks table and its summary line. */
fun checksReport(results: List<CheckResult>): String = buildString {
    table(
        listOf("Group", "Check", "Measured", "Band", "Verdict"),
        results.map { listOf(it.spec.group, it.spec.name, it.measured, it.band, it.verdict.label) },
    )
    results.filter { it.spec.note.isNotBlank() }.forEach { appendLine("  ${it.spec.name}: ${it.spec.note}") }
    appendLine(checksSummary(results))
}

fun checksSummary(results: List<CheckResult>): String {
    val reported = results.count { it.verdict == Verdict.REPORT }
    return "Checks: ${results.count { it.verdict == Verdict.PASS }} passed, " +
        "${results.count { it.verdict == Verdict.WARN }} warned, ${results.count { it.verdict == Verdict.NA }} n/a" +
        if (reported > 0) ", $reported report only" else ""
}

/** A check's numbers from `checks.json`. */
class Band(private val json: JsonObject) {
    fun num(name: String): Double = json[name]?.jsonPrimitive?.double ?: error("checks.json: band needs '$name'")

    fun range(name: String): ClosedFloatingPointRange<Double> {
        val pair = json[name]?.jsonArray ?: error("checks.json: band needs '$name' as [from, to]")
        return pair[0].jsonPrimitive.double..pair[1].jsonPrimitive.double
    }

    fun obj(name: String): JsonObject = json[name]?.jsonObject ?: error("checks.json: band needs '$name'")

    /** An optional list of names (such as `reportOnlyIn`, CTL-860); empty when the band has none. */
    fun strings(name: String): List<String> = (json[name] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()

    fun ranges(obj: JsonObject, name: String): ClosedFloatingPointRange<Double> {
        val pair = obj[name] as? JsonArray ?: error("checks.json: band needs '$name' as [from, to]")
        return pair[0].jsonPrimitive.double..pair[1].jsonPrimitive.double
    }
}

/** How one check measures and judges. Every number is the median of the seeds (Design Review M3). */
abstract class CheckRule {
    abstract fun bandText(band: Band): String

    /** The verdict and the measured text. */
    abstract fun judge(seeds: List<SeedTables>, band: Band): Pair<Verdict, String>

    /** The check's numbers, each with its own band, for the back-solver ([solve]); empty when it has none. */
    open fun measures(seeds: List<SeedTables>, band: Band): List<Measure> = emptyList()
}

/**
 * One number a check measures: its [name] within the check (empty for a check with one number), the [value] (null
 * when the run can't tell: too short, or no actor to measure), and the [band] it must be in. A one-sided band is open
 * on the other side. [show] formats the value for the table. A measure that isn't [judged] only informs (and can
 * still be solved for): it never decides the verdict. A [reportOnly] one isn't judged either, but it is a reading the
 * check would judge elsewhere (CTL-849: Early targets in a server): measured with no judged one beside it, the check's
 * verdict is `report`, and the text marks it (report) instead of ✗.
 */
class Measure(
    val name: String,
    val value: Double?,
    val band: ClosedFloatingPointRange<Double>,
    val judged: Boolean = true,
    val reportOnly: Boolean = false,
    val show: (Double) -> String = { fmt(it) },
) {
    val inBand: Boolean? get() = value?.let { it in band }

    override fun toString(): String = (if (name.isEmpty()) "" else "$name ") + (value?.let(show) ?: "n/a")
}

/**
 * A check made of [Measure]s: `n/a` when none can be measured, pass when every measured one is in its band, and the
 * measured text lists them (an out-of-band one marked ✗, a [Measure.reportOnly] one (report)), then [detail]. With
 * only report-only measures measured the verdict is `report`.
 */
abstract class MeasuredRule : CheckRule() {
    open fun detail(seeds: List<SeedTables>, band: Band): String = ""

    override fun judge(seeds: List<SeedTables>, band: Band): Pair<Verdict, String> {
        val measures = measures(seeds, band)
        val measured = measures.filter { it.judged && !it.reportOnly && it.value != null }
        val reported = measures.any { it.reportOnly && it.value != null }
        if (measured.isEmpty() && !reported) return Verdict.NA to "n/a"
        val text = measures.joinToString {
            "$it" + when {
                it.reportOnly && it.value != null -> " (report)"
                it.inBand == false -> " ✗"
                else -> ""
            }
        }
        val detail = detail(seeds, band)
        val verdict = if (measured.isEmpty()) Verdict.REPORT else verdict(measured.all { it.inBand == true })
        return verdict to text + if (detail.isEmpty()) "" else "; $detail"
    }
}

private val ANY = Double.NEGATIVE_INFINITY..Double.POSITIVE_INFINITY

private fun atMost(max: Double) = Double.NEGATIVE_INFINITY..max

private fun atLeast(min: Double) = min..Double.POSITIVE_INFINITY

/** A band's top at or above this is "no limit" (checks.json writes 1e9 for "₱0 or more"). */
private const val NO_TOP = 1e9

/** The median of [values] (the mean of the middle two for an even count); null when empty. */
fun median(values: List<Double>): Double? {
    if (values.isEmpty()) return null
    val sorted = values.sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
}

/** The [p]th percentile of [values], linear between the nearest two (p 50 is the median); null when empty. */
fun percentile(values: List<Double>, p: Double): Double? {
    if (values.isEmpty()) return null
    val sorted = values.sorted()
    val at = p / 100 * (sorted.size - 1)
    val below = sorted[floor(at).toInt()]
    return below + (sorted[ceil(at).toInt()] - below) * (at - floor(at))
}

/** The median over seeds of what [measure] gives each one (seeds that give null are left out). */
private fun List<SeedTables>.medianOf(measure: (SeedTables) -> Double?): Double? = median(mapNotNull(measure))

internal fun fmt(value: Double, places: Int = 2): String = String.format(Locale.ROOT, "%.${places}f", value)

private fun pct(value: Double): String = if (value.isInfinite()) "∞" else fmt(value * 100, 0) + "%"

private fun peso(value: Double): String = if (value.isInfinite()) "∞" else peso(Math.round(value))

private fun days(value: Double): String = if (value.isInfinite()) "not reached" else "day ${Math.round(value)}"

private val na = Verdict.NA to "n/a"

private fun verdict(pass: Boolean) = if (pass) Verdict.PASS else Verdict.WARN

internal fun Map<String, String>.num(column: String): Double = getValue(column).toDoubleOrNull() ?: 0.0

/**
 * [column] (a row's `income` or `net_flow`) before wants: what went to the price ladder ([MoneyFlow.UPGRADES], money
 * out) and furniture ([MoneyFlow.FURNITURE], CTL-854) added back, as M3's milestones leave purchases out (CTL-407). Net worth already counts upgrades at 80%.
 */
internal fun Map<String, String>.beforeWants(column: String = "income"): Double =
    num(column) - WANT_COLUMNS.sumOf { this[it]?.toDoubleOrNull() ?: 0.0 }

/** The price ladder, furniture (CTL-854), jewelry (CTL-899) and donations (CTL-932): wants, out of operating income. */
private val WANT_COLUMNS =
    listOf(MoneyFlow.UPGRADES, MoneyFlow.FURNITURE, MoneyFlow.JEWELRY, MoneyFlow.DONATION).map {
        "flow_" +
            it.name.lowercase()
    }

/**
 * A row's operating income (CTL-501, the PO's decision on PR #80): `income` with the purchases of wants and assets
 * added back, the price ladder ([MoneyFlow.UPGRADES]: tools, upgrades, the house) and animals bought
 * ([MoneyFlow.ANIMALS]), and the quarry pass (`quarry_pass`, an asset: the PO's answer on #181), as M3's milestones
 * leave purchases out. Upkeep, rent, feed, seeds and taxes stay in, but
 * held inputs count when they are used (CTL-515): `inputs_kept`, the change in what the feed and feed corn (and a
 * vendor's stock, CTL-842: sold, spoiled or thrown away) still held
 * were paid, is added. The role checks (No losing role, Roles even, Steady progress) use it, and Early targets on a
 * day's `net_flow` (CTL-509).
 */
internal fun Map<String, String>.operatingIncome(column: String = "income"): Double =
    beforeWants(column) - (this[ANIMALS_COLUMN]?.toDoubleOrNull() ?: 0.0) -
        (this[QUARRY_PASS_COLUMN]?.toDoubleOrNull() ?: 0.0) + (this[INPUTS_KEPT_COLUMN]?.toDoubleOrNull() ?: 0.0)

private const val INPUTS_KEPT_COLUMN = "inputs_kept"

private const val QUARRY_PASS_COLUMN = "quarry_pass"

private val ANIMALS_COLUMN = "flow_" + MoneyFlow.ANIMALS.name.lowercase()

private val UPKEEP_COLUMNS = listOf(MoneyFlow.LAND_TAX, MoneyFlow.REPAIRS, MoneyFlow.INSURANCE_PREMIUM)
    .map { "flow_" + it.name.lowercase() }

/**
 * A day's operating income ([operatingIncome]) before scheduled upkeep: land tax, tool repairs, crop insurance's
 * premium (CTL-843, bought on a season's first days like a bill) and plot rent (`plot_rent`, a season's first night)
 * added back; the insurance payout stays in, as income. Bad luck measures a storm on it (CTL-829): feed and animals bought in bulk, the
 * season's plot rent or a land tax bill falling in the days after landfall are no harm from the storm. Income in every
 * event reads it too (CTL-831): a bill due on a known night isn't harm from an event (PO decision, CTL-407).
 */
internal fun Map<String, String>.stormWindowIncome(): Double = operatingIncome() -
    (UPKEEP_COLUMNS + PLOT_RENT_COLUMN).sumOf { this[it]?.toDoubleOrNull() ?: 0.0 }

private const val PLOT_RENT_COLUMN = "plot_rent"

internal val Map<String, String>.careful: Boolean get() = this["style"] == Style.CAREFUL.name

private val Map<String, String>.human: Boolean get() = this["kind"] == Kind.HUMAN.name

internal val Map<String, String>.dayNumber: Int get() = getValue("day").toInt()

/** An actor's identity in a table: who plays and how. */
private val Map<String, String>.brain: String
    get() = listOf(get("role"), get("style"), get("difficulty").orEmpty()).joinToString("/")

/** Seasons in order: the actors' or the town's rows as a list per actor (or one list for the town). */
private fun List<Map<String, String>>.byActor(): Map<String, List<Map<String, String>>> = groupBy {
    it.getValue("actor")
}

/** The rules, by the ids `checks.json` uses. */
object CheckRules {
    val ALL: Map<String, CheckRule> = linkedMapOf(
        "price_stability" to PriceStability,
        "money_supply" to MoneySupply,
        "no_runaway" to NoRunaway,
        "no_losing_role" to NoLosingRole,
        "no_exploit" to NoExploit,
        "no_debt_spiral" to NoDebtSpiral,
        "same_seat" to SameSeat,
        "roles_even" to RolesEven,
        "jobs_vs_business" to JobsVsBusiness,
        "early_targets" to EarlyTargets,
        "skill_pace" to SkillPace,
        "focused_xp" to FocusedXp,
        "ai_fair" to AiFair,
        "steady_progress" to SteadyProgress,
        "look_forward" to LookForward,
        "choices_matter" to ChoicesMatter,
        "bad_luck" to BadLuck,
        "casual_welcome" to CasualWelcome,
        "idle_safe" to IdleSafe,
        "tycoon_pace" to TycoonPace,
        "town_pace" to NotYet("promotion to Town and City doesn't exist yet"),
        "phone_sessions" to PhoneSessions,
        "event_income" to EventIncome,
        "event_recovery" to EventRecovery,
        "wants_upkeep" to WantsUpkeep,
        "player_trade" to PlayerTrade,
        "inputs_from_players" to InputsFromPlayers,
        "mining_safe" to MiningSafe,
        "mining_injury_cost" to MiningInjuryCost,
        "mining_pay" to MiningPay,
    )

    /** One seed's actors.csv rows from the band's `fromSeason`-th season on. */
    private fun fromSeason(seed: SeedTables, band: Band): List<Map<String, String>> = seed.actors.filter {
        val season = (it.getValue("year").toInt() - 1) * Season.entries.size +
            Season.valueOf(it.getValue("season")).ordinal + 1
        season >= band.num("fromSeason").toInt()
    }

    /**
     * Roles that need each other, measured on inputs (CTL-521, the PO's decision of 2026-11-30): from the run's
     * `fromSeason`-th season, the share by value of what vendors and butchers buy for their work that comes from other
     * players (board fills and contract deliveries, [MoneyFlow.BOARD_PURCHASES]) rather than the wholesale market
     * ([MoneyFlow.WHOLESALE_BUY]) or the feed store ([MoneyFlow.FEED_AND_SEED]), at least `minPercent`, median of
     * seeds. Animals bought are assets, not inputs. AI neighbors are players, so a solo world measures it too.
     */
    object InputsFromPlayers : MeasuredRule() {
        override fun bandText(band: Band) = "inputs from players ≥ ${fmt(band.num("minPercent"), 0)}% of what " +
            "vendors and butchers buy from season ${band.num("fromSeason").toInt()}"

        /** One seed's pesos of inputs bought from players and in all, from `fromSeason` on, by the roles [roles]. */
        private fun totals(seed: SeedTables, band: Band, roles: Set<Role> = BUYERS): Pair<Double, Double> {
            val rows = fromSeason(seed, band).filter { row -> roles.any { it.name == row["role"] } }
            val fromPlayers = rows.sumOf { -it.num(PLAYERS_COLUMN) }
            return fromPlayers to fromPlayers + rows.sumOf { row -> NPC_COLUMNS.sumOf { -row.num(it) } }
        }

        private fun share(seed: SeedTables, band: Band, roles: Set<Role> = BUYERS): Double? {
            val (fromPlayers, all) = totals(seed, band, roles)
            return if (all <= 0) null else fromPlayers * 100 / all
        }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> = listOf(
            Measure("", seeds.medianOf { share(it, band) }, atLeast(band.num("minPercent"))) { fmt(it, 1) + "%" },
        )

        /** The pesos bought from players, and each role's own share. */
        override fun detail(seeds: List<SeedTables>, band: Band): String {
            val bought = seeds.medianOf { totals(it, band).first } ?: return ""
            val roles = BUYERS.mapNotNull { role ->
                seeds.medianOf { share(it, band, setOf(role)) }?.let { "${role.name.lowercase()} ${fmt(it, 0)}%" }
            }
            return peso(bought) + " from players" + if (roles.isEmpty()) "" else " (${roles.joinToString()})"
        }

        /** The roles whose purchases are inputs to their work (cooks join them later). */
        private val BUYERS = linkedSetOf(Role.VENDOR, Role.BUTCHER)

        /** Bought from another player: money out, so negative. */
        private val PLAYERS_COLUMN = "flow_" + MoneyFlow.BOARD_PURCHASES.name.lowercase()

        /** Bought from the town's shops: money out, so negative. */
        private val NPC_COLUMNS = listOf(MoneyFlow.WHOLESALE_BUY, MoneyFlow.FEED_AND_SEED)
            .map { "flow_" + it.name.lowercase() }
    }

    /**
     * Roles that need each other (Design Review E4, CTL-408): from the run's `fromSeason`-th season, what players sold
     * each other on the marketplace board ([MoneyFlow.PLAYER_TO_PLAYER]) is at least `minPercent` of every actor's
     * business income (goods sold: to the town's buyers, the wholesale market, the butcher shop, and each other),
     * median of seeds. AI neighbors are players, so a solo world measures it too. Report only since CTL-521: most
     * goods go to the town's shoppers, so [InputsFromPlayers] is the judged measure and this one compares with it.
     */
    object PlayerTrade : MeasuredRule() {
        override fun bandText(band: Band) = "trade between players ≥ ${fmt(band.num("minPercent"), 0)}% of business " +
            "income from season ${band.num("fromSeason").toInt()}"

        /** One seed's pesos traded between players and its business income, from `fromSeason` on. */
        private fun totals(seed: SeedTables, band: Band): Pair<Double, Double> {
            val rows = fromSeason(seed, band)
            val traded = rows.sumOf { it.num(TRADE_COLUMN) }
            return traded to rows.sumOf { row -> BUSINESS_COLUMNS.sumOf { row.num(it) } }
        }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val share = seeds.medianOf { seed ->
                val (traded, business) = totals(seed, band)
                if (business <= 0) null else traded * 100 / business
            }
            return listOf(Measure("", share, atLeast(band.num("minPercent"))) { fmt(it, 1) + "%" })
        }

        /**
         * The pesos traded and, when the rows have them, the share of it that came through supply contracts (CTL-511),
         * split into crops and meat and eggs (CTL-519: what butchers delivered) when the rows say each actor's role.
         */
        override fun detail(seeds: List<SeedTables>, band: Band): String {
            val traded = seeds.medianOf { totals(it, band).first } ?: return ""
            fun share(seed: SeedTables, counts: (Map<String, String>) -> Boolean): Double? {
                val rows = fromSeason(seed, band)
                val total = rows.sumOf { it.num(TRADE_COLUMN) }
                if (total <= 0 || rows.none { CONTRACT_COLUMN in it }) return null
                return rows.filter(counts).sumOf { it.num(CONTRACT_COLUMN) } * 100 / total
            }
            val contracts = seeds.medianOf { share(it) { true } } ?: return peso(traded) + " traded"
            val split = if (seeds.any { seed -> seed.actors.any { "role" in it } }) {
                val meat = seeds.medianOf { share(it) { row -> row["role"] == Role.BUTCHER.name } } ?: 0.0
                val crops = seeds.medianOf { share(it) { row -> row["role"] != Role.BUTCHER.name } } ?: 0.0
                " (crops ${fmt(crops, 0)}%, meat and eggs ${fmt(meat, 0)}%)"
            } else {
                ""
            }
            return peso(traded) + " traded, ${fmt(contracts, 0)}% through contracts" + split
        }

        private val TRADE_COLUMN = "flow_" + MoneyFlow.PLAYER_TO_PLAYER.name.lowercase()

        /** What supply contracts delivered, in actors.csv (CTL-511). */
        private const val CONTRACT_COLUMN = "contract_sales"

        /** Goods sold, money in: the days.csv and actors.csv columns of business income. */
        private val BUSINESS_COLUMNS = listOf(
            MoneyFlow.TOWN_BUYERS,
            MoneyFlow.WHOLESALE_SELL,
            MoneyFlow.ANIMAL_SALES,
            MoneyFlow.PLAYER_TO_PLAYER,
        ).map { "flow_" + it.name.lowercase() }
    }

    /**
     * Economy events (CTL-406): every careful actor's net income before wants and upkeep ([stormWindowIncome]) summed
     * over each event's days plus the `afterDays` after it stays above `minIncome`: the lowest, median of seeds. Only
     * actors who played every day of the window count. CTL-845 (PO decision): each window is read against the same
     * days of the same seed played with every economy event off ([SeedTables.eventTwin]), the twin's window shifted up to
     * [PHASE_DAYS] either way and its lowest net taken (PO on PR #242); a window the twin also
     * loses (its net ≤ `minIncome`) is the role's rhythm (pork days, harvest days), not the event's harm: it prints
     * in the detail and is not judged, so a judged window that loses is below its twin. The settled rule makes an
     * animal disease's affected players unable to sell that meat, so the second measure, "unaffected", leaves those
     * players out of that disease: it shows whether anyone else loses. Both must pass. n/a without a twin.
     */
    object EventIncome : MeasuredRule() {
        override fun bandText(band: Band) =
            "careful net over each event + ${band.num("afterDays").toInt()} d > ${peso(band.num("minIncome"))}" +
                " (or the events-off twin loses too)"

        /**
         * One careful actor's net over one event's window ([income]) and the twin's over the same days ([twin], null
         * when the twin doesn't have every day): what it was (kind and role), if the disease hit it, and where.
         */
        class Net(
            val income: Double,
            val twin: Double?,
            val what: String,
            val affected: Boolean,
            val actor: String = "",
            val days: IntRange = IntRange.EMPTY,
        )

        /**
         * Every careful actor's window in [seed] against [SeedTables.eventTwin] (empty without one). With [phaseDays]
         * above 0 (a report-only reading for the PO, CTL-845) the twin's net is its lowest over windows of the same
         * length starting up to that many days earlier or later: a role whose batches drift a few days from the
         * twin's (the butcher's pork) reads as the rhythm it is.
         */
        fun nets(seed: SeedTables, band: Band, phaseDays: Int = 0): List<Net> {
            val twin = seed.eventTwin ?: return emptyList()
            val twinRows = twin.daily.filter { it.careful }.groupBy { it.getValue("actor") }
            return seed.events.flatMap { event ->
                val days = event.getValue("start_day").toInt()..event.getValue("end_day").toInt() +
                    band.num("afterDays").toInt()
                val affected = event["affected"].orEmpty().split(" ").filter { it.isNotEmpty() }.toSet()
                seed.daily.filter { it.careful && it.dayNumber in days }.groupBy { it.getValue("actor") }
                    .filterValues { rows -> rows.size == days.count() }
                    .map { (actor, rows) ->
                        val hit = actor in affected
                        val what = "${event.getValue("kind")} ${rows.first()["role"]}" + if (hit) " (affected)" else ""
                        val byDay = twinRows[actor].orEmpty().associate { it.dayNumber to it.stormWindowIncome() }
                        val twinNet = (-phaseDays..phaseDays).mapNotNull { shift ->
                            val shifted = days.map { it + shift }
                            if (shifted.all { it in byDay }) shifted.sumOf { byDay.getValue(it) } else null
                        }.minOrNull()
                        Net(rows.sumOf { it.stormWindowIncome() }, twinNet, what, hit, actor, days)
                    }
            }
        }

        /**
         * The lowest net of [seed]'s windows that [include] picks, among those judged (the twin earned more than
         * `minIncome` over the same days); infinite when every such window's twin lost too (nothing the event
         * harmed), null when the seed has no window to read.
         */
        fun lowest(seed: SeedTables, band: Band, phaseDays: Int = 0, include: (Net) -> Boolean = { true }): Double? {
            val read = nets(seed, band, phaseDays).filter { it.twin != null && include(it) }
            if (read.isEmpty()) return null
            return read.filter { it.twin!! > band.num("minIncome") }.minOfOrNull { it.income }
                ?: Double.POSITIVE_INFINITY
        }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            if (seeds.none { it.eventTwin != null }) return emptyList()
            val above = Math.nextUp(band.num("minIncome"))..Double.POSITIVE_INFINITY
            val show = { v: Double -> if (v.isInfinite()) "none below the twin" else peso(v) }
            return listOf(
                Measure("lowest", seeds.medianOf { lowest(it, band, PHASE_DAYS) }, above, show = show),
                Measure(
                    "unaffected",
                    seeds.medianOf { lowest(it, band, PHASE_DAYS) { net -> !net.affected } },
                    above,
                    show = show,
                ),
            )
        }

        override fun detail(seeds: List<SeedTables>, band: Band): String {
            val min = band.num("minIncome")
            val all = seeds.flatMap { nets(it, band, PHASE_DAYS) }.filter { it.twin != null }
            fun names(nets: List<Net>) = nets.map { it.what.lowercase() }.distinct().sorted()
            val losing = names(all.filter { it.twin!! > min && it.income <= min })
            val rhythm = names(all.filter { it.twin!! <= min && it.income <= min })
            val events = seeds.medianOf { seed -> seed.events.size.toDouble() }
            return listOfNotNull(
                events?.let { "${fmt(it, 0)} events" },
                if (losing.isEmpty()) null else "losing: " + losing.joinToString(),
                if (rhythm.isEmpty()) null else "the twin loses too (report only): " + rhythm.joinToString(),
            ).joinToString("; ")
        }

        /**
         * How far the twin's window may drift (PO decision on PR #242, 2026-12-07): the twin is read over windows
         * starting up to this many days earlier or later and its lowest net counts, so a lumpy batch (the butcher's
         * pork) a day or two off the twin's is the role's rhythm, not the event's harm.
         */
        const val PHASE_DAYS = 2
    }

    /**
     * Economy events (CTL-406): after each event ends, the days until every good's day price is back within
     * `min`–`max` × base, at most `withinDays`: the slowest, median of seeds. An event that ends too close to the
     * run's end to tell is left out; one whose prices aren't back within the window counts as never.
     */
    object EventRecovery : MeasuredRule() {
        override fun bandText(band: Band) =
            "prices ${fmt(band.num("min"))}–${fmt(band.num("max"))}× base within ${band.num("withinDays").toInt()} d"

        /** Each measurable event's days to recover in [seed] (infinite: not within the window), with its kind. */
        private fun recoveries(seed: SeedTables, band: Band): List<Pair<Double, String>> {
            val within = band.num("withinDays").toInt()
            val inBand = band.num("min")..band.num("max")
            val byDay = seed.prices.groupBy { it.dayNumber }
            return seed.events.mapNotNull { event ->
                val end = event.getValue("end_day").toInt()
                if (end + within > seed.days) return@mapNotNull null
                val back = (end + 1..end + within).firstOrNull { day ->
                    byDay[day].orEmpty().all { it.num("price_to_base") in inBand }
                }
                (back?.let { (it - end).toDouble() } ?: Double.POSITIVE_INFINITY) to event.getValue("kind")
            }
        }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val slowest = seeds.medianOf { seed -> recoveries(seed, band).maxOfOrNull { it.first } }
            val show = { v: Double -> if (v.isInfinite()) "not back" else fmt(v, 0) + " d" }
            return listOf(Measure("slowest", slowest, atMost(band.num("withinDays")), show = show))
        }

        override fun detail(seeds: List<SeedTables>, band: Band): String {
            val slow = seeds.flatMap { recoveries(it, band) }.filter { it.first > band.num("withinDays") }
                .map { it.second.lowercase() }.distinct().sorted()
            return if (slow.isEmpty()) "" else "not back: " + slow.joinToString()
        }
    }

    /**
     * Things to spend on (Design Review E2, CTL-407): from `fromYear`, what each careful actor spends on wants (the
     * price ladder: [MoneyFlow.UPGRADES]; furniture, [MoneyFlow.FURNITURE], CTL-854) and upkeep (tool repairs, land tax) is at least `minPercent` of their
     * income before that spending (their net income plus it): the lowest, median of seeds; the detail gives each role's.
     * CTL-884: the detail adds the whole run's reading per role (every year) and the year each role bought each house
     * upgrade (median of its careful actors over seeds; "–" when fewer than half did).
     */
    object WantsUpkeep : MeasuredRule() {
        override fun bandText(band: Band) = "careful wants + upkeep ≥ ${fmt(
            band.num("minPercent"),
            0,
        )}% of income from year ${band.num("fromYear").toInt()}"

        private fun shares(seed: SeedTables, band: Band): List<Pair<String, Double>> =
            shares(seed, band.num("fromYear").toInt())

        private fun shares(seed: SeedTables, fromYear: Int): List<Pair<String, Double>> = seed.daily
            .filter { it.careful && it.getValue("year").toInt() >= fromYear }
            .groupBy { it.getValue("actor") }
            .mapNotNull { (_, rows) ->
                val spent = -rows.sumOf { row -> WANTS_AND_UPKEEP.sumOf { row[it]?.toDoubleOrNull() ?: 0.0 } }
                val income = rows.sumOf { it.num("income") } + spent
                if (income <= 0) null else rows.first().getValue("role") to spent * 100 / income
            }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val percent = { v: Double -> fmt(v, 0) + "%" }
            return listOf(
                Measure(
                    "lowest",
                    seeds.medianOf { s -> shares(s, band).minOfOrNull { it.second } },
                    atLeast(band.num("minPercent")),
                    show = percent,
                ),
            )
        }

        override fun detail(seeds: List<SeedTables>, band: Band): String {
            fun byRole(shares: (SeedTables) -> List<Pair<String, Double>>): String {
                val roles = seeds.flatMap(shares).map { it.first }.distinct().sorted()
                return roles.joinToString { role ->
                    val share = seeds.medianOf { s -> median(shares(s).filter { it.first == role }.map { it.second }) }
                    "${role.lowercase()} " + (share?.let { fmt(it, 0) + "%" } ?: "n/a")
                }
            }
            val judged = byRole { shares(it, band) }
            val whole = byRole { shares(it, 1) }
            val houses = houseYears(seeds)
            return listOf(judged, "whole run: $whole", "house 1 / 2 bought in year: $houses")
                .filter { it.isNotEmpty() && !it.endsWith(": ") }.joinToString("; ")
        }

        /**
         * The year each role's careful actors bought house upgrade 1 and 2 (CTL-884): the median over its actors and
         * seeds, a run's end counting as never; "–" when the median is never.
         */
        private fun houseYears(seeds: List<SeedTables>): String {
            val actors = seeds.flatMap { seed ->
                seed.actors.filter { it.careful }.map { it.getValue("actor") to it.getValue("role") }.distinct()
                    .map { (actor, role) -> Triple(seed, actor, role) }
            }
            val roles = actors.map { it.third }.distinct().sorted()
            fun year(seed: SeedTables, actor: String, upgrade: Upgrade): Double = seed.milestones.firstOrNull {
                it["actor"] == actor && it["kind"] == Recorder.KIND_UPGRADE && it["what"] == upgrade.name.lowercase()
            }?.let { GameDate(it.dayNumber).year.toDouble() } ?: Double.POSITIVE_INFINITY
            return roles.joinToString { role ->
                val mine = actors.filter { it.third == role }
                val years = HOUSE.map { upgrade ->
                    median(mine.map { (seed, actor, _) -> year(seed, actor, upgrade) })
                        ?.takeUnless { it.isInfinite() }?.let { fmt(it, 0) } ?: "–"
                }
                "${role.lowercase()} ${years.joinToString(" / ")}"
            }
        }

        private val HOUSE = listOf(Upgrade.HOUSE_UPGRADE_1, Upgrade.HOUSE_UPGRADE_2)

        /** The days.csv columns of wants and upkeep (negative: money out). */
        private val WANTS_AND_UPKEEP =
            listOf(MoneyFlow.UPGRADES, MoneyFlow.FURNITURE, MoneyFlow.REPAIRS, MoneyFlow.LAND_TAX)
                .map { "flow_" + it.name.lowercase() }
    }

    /** Every good's season average stall price within `min`–`max` × base: the lowest and the highest. */
    object PriceStability : MeasuredRule() {
        override fun bandText(band: Band) = "${fmt(band.num("min"))}–${fmt(band.num("max"))}× base"

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            fun prices(seed: SeedTables) = seed.goods.mapNotNull { it.getValue("avg_price_to_base").toDoubleOrNull() }
            val times = { v: Double -> fmt(v) + "×" }
            return listOf(
                Measure("lowest", seeds.medianOf { prices(it).minOrNull() }, atLeast(band.num("min")), show = times),
                Measure("highest", seeds.medianOf { prices(it).maxOrNull() }, atMost(band.num("max")), show = times),
            )
        }
    }

    /** The money supply grows at most `year2Percent` a season in year 2 and `laterPercent` from year 3. */
    object MoneySupply : MeasuredRule() {
        override fun bandText(band: Band) = "≤ ${fmt(
            band.num("year2Percent"),
            0,
        )}%/season in year 2, ≤ ${fmt(band.num("laterPercent"), 0)}% from year 3"

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            fun growth(seed: SeedTables, years: (Int) -> Boolean): Double? = seed.town.zipWithNext { before, after ->
                if (!years(after.getValue("year").toInt())) return@zipWithNext null
                val from = before.num("money_supply")
                if (from <= 0) Double.POSITIVE_INFINITY else (after.num("money_supply") / from - 1) * 100
            }.filterNotNull().maxOrNull()
            val percent = { v: Double -> if (v.isInfinite()) "∞" else fmt(v, 0) + "%" }
            return listOf(
                Measure(
                    "year 2",
                    seeds.medianOf {
                        growth(it) { y -> y == 2 }
                    },
                    atMost(band.num("year2Percent")),
                    show = percent,
                ),
                Measure(
                    "year 3+",
                    seeds.medianOf {
                        growth(it) { y -> y >= 3 }
                    },
                    atMost(band.num("laterPercent")),
                    show = percent,
                ),
            )
        }
    }

    /** Top ÷ bottom gained net worth at day 30 and each year end, among humans and among everyone. */
    object NoRunaway : MeasuredRule() {
        override fun bandText(band: Band) = "top/bottom gained ≤ ${fmt(band.num("maxRatio"), 1)}×"

        private fun ratio(rows: List<Map<String, String>>): Double? {
            if (rows.size < 2) return null
            val gained = rows.map { it.num("gained_net_worth") }
            val top = gained.max()
            val bottom = gained.min()
            return when {
                top <= 0 -> null
                bottom <= 0 -> Double.POSITIVE_INFINITY
                else -> top / bottom
            }
        }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val ratio = seeds.medianOf { seed ->
                val ends = (1..seed.days / GameDate.DAYS_PER_YEAR).map { it * GameDate.DAYS_PER_YEAR }
                (listOf(30) + ends).filter { it <= seed.days }.flatMap { day ->
                    val rows = seed.daily.filter { it.dayNumber == day }
                    listOf(ratio(rows.filter { it.human }), ratio(rows))
                }.filterNotNull().maxOrNull()
            }
            val show = { v: Double -> if (v.isInfinite()) "∞ (someone gained ≤ P0)" else fmt(v, 1) + "×" }
            return listOf(Measure("", ratio, atMost(band.num("maxRatio")), show = show))
        }
    }

    /**
     * AI fair (CTL-313): a neighbor's income over the run within ±`maxGapPercent` of a careful human's of the same
     * role, for every role with both (the median actor of each kind, then the median of seeds). The band is the
     * doc's for Normal neighbors; Easy and Hard scenarios show how far they sit from it.
     */
    object AiFair : MeasuredRule() {
        override fun bandText(band: Band) = "neighbors within ±${fmt(band.num("maxGapPercent"), 0)}% of a careful human"

        /** Each role's median run income of careful actors that are [human] (or neighbors). */
        private fun incomes(seed: SeedTables, human: Boolean): Map<String, Double> =
            seed.actors.filter { it.careful && it.human == human }.groupBy { it.getValue("role") }
                .mapValues { (_, rows) ->
                    median(rows.groupBy { it.getValue("actor") }.values.map { a -> a.sumOf { it.num("income") } })!!
                }

        /** Each role's neighbor gap in [seed], in percent of the human's income. */
        private fun gaps(seed: SeedTables): Map<String, Double> {
            val humans = incomes(seed, human = true)
            return incomes(seed, human = false).filterKeys { it in humans }.mapValues { (role, neighbor) ->
                val human = humans.getValue(role)
                if (human <= 0) Double.POSITIVE_INFINITY else (neighbor - human) / human * 100
            }
        }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val max = band.num("maxGapPercent")
            val roles = seeds.flatMap { gaps(it).keys }.distinct().sorted()
            if (roles.isEmpty()) return listOf(Measure("", null, -max..max))
            val signed = { v: Double -> if (v.isInfinite()) "∞" else (if (v >= 0) "+" else "") + fmt(v, 0) + "%" }
            val perRole = roles.map { role ->
                Measure(role.lowercase(), seeds.medianOf { gaps(it)[role] }, -max..max, show = signed)
            }
            return perRole
        }
    }

    /** No careful actor's season operating income ([operatingIncome]) below `minIncome`. */
    object NoLosingRole : MeasuredRule() {
        override fun bandText(band: Band) = "careful season operating income ≥ ${peso(band.num("minIncome"))}"

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val lowest =
                seeds.medianOf { seed -> seed.actors.filter { it.careful }.minOfOrNull { it.operatingIncome() } }
            return listOf(Measure("", lowest, atLeast(band.num("minIncome")), show = ::peso))
        }

        override fun detail(seeds: List<SeedTables>, band: Band): String {
            val losing = seeds.flatMap { seed -> seed.actors.filter { it.careful } }
                .filter { it.operatingIncome() < band.num("minIncome") }.map { it.getValue("role") }.distinct()
                .sorted()
            return if (losing.isEmpty()) "" else "losing: " + losing.joinToString()
        }
    }

    /** No actor's income per active hour above `maxRatio` × the scenario's median. */
    object NoExploit : MeasuredRule() {
        override fun bandText(band: Band) = "best per hour ≤ ${fmt(band.num("maxRatio"), 1)}× median"

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val ratio = seeds.medianOf { seed ->
                val perHour = seed.actors.byActor().values.mapNotNull { seasons ->
                    val hours = seasons.sumOf { it.num("active_hours") }
                    if (hours <= 0) null else seasons.sumOf { it.num("income") } / hours
                }
                val mid = median(perHour) ?: return@medianOf null
                if (mid <= 0) null else perHour.max() / mid
            }
            return listOf(Measure("", ratio, atMost(band.num("maxRatio"))) { fmt(it, 2) + "× median" })
        }
    }

    /** No actor's debt grows for more than `maxSeasonsGrowing` seasons in a row. */
    object NoDebtSpiral : CheckRule() {
        override fun bandText(band: Band) = "debt grows ≤ ${band.num("maxSeasonsGrowing").toInt()} season in a row"

        override fun judge(seeds: List<SeedTables>, band: Band): Pair<Verdict, String> {
            val spiralling = mutableSetOf<String>()
            val longest = seeds.medianOf { seed ->
                seed.actors.byActor().map { (actor, seasons) ->
                    var run = 0
                    var best = 0
                    var before = 0.0
                    seasons.forEach { season ->
                        val debt = season.num("debt")
                        run = if (debt > before) run + 1 else 0
                        best = maxOf(best, run)
                        before = debt
                    }
                    if (best > band.num("maxSeasonsGrowing")) spiralling += "$actor (${seasons.first().brain})"
                    best.toDouble()
                }.maxOrNull()
            } ?: return na
            val text =
                "${longest.toInt()} seasons" +
                    if (spiralling.isEmpty()) "" else "; " + spiralling.sorted().joinToString()
            return verdict(longest <= band.num("maxSeasonsGrowing")) to text
        }
    }

    /** Actors with the same role, style and difficulty end within `maxGapPercent` of each other's gained net worth. */
    object SameSeat : MeasuredRule() {
        override fun bandText(band: Band) = "same brain within ${fmt(band.num("maxGapPercent"), 0)}%"

        private fun gaps(seed: SeedTables): Map<String, Double> {
            val last = seed.actors.byActor().values.map { it.last() }
            return last.groupBy { it.brain }.filterValues { it.size >= 2 }.mapValues { (_, group) ->
                val gained = group.map { it.num("gained_net_worth") }
                val top = gained.maxOf { abs(it) }
                if (top == 0.0) 0.0 else (gained.max() - gained.min()) / top * 100
            }
        }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> = listOf(
            Measure("", seeds.medianOf { gaps(it).values.maxOrNull() }, atMost(band.num("maxGapPercent"))) {
                fmt(it, 0) + "%"
            },
        )

        override fun detail(seeds: List<SeedTables>, band: Band): String = seeds.flatMap { seed ->
            gaps(seed).filterValues { it > band.num("maxGapPercent") }.keys
        }.distinct().sorted().joinToString()
    }

    /**
     * Careful operating income ([operatingIncome]) per day by role (CTL-802), after season 1: every role within
     * ±`maxDeviationPercent` of the median. A careful bot plays its whole day, so the day is the fair unit; per
     * active hour flattered a role with few active hours. Jobs vs business keeps its per-hour measure.
     */
    object RolesEven : MeasuredRule() {
        override fun bandText(band: Band) =
            "each role's operating income a day ±${fmt(band.num("maxDeviationPercent"), 0)}% of the median"

        /** Careful actors' seasons from the end of season 1. */
        fun careful(seed: SeedTables) = seed.actors.filter { it.careful }.filterNot {
            it.getValue("year") == "1" && it.getValue("season") == "DRY"
        }

        /** Each role's careful operating income per day in [seed]: its seasons' income over their days. */
        fun perRole(seed: SeedTables): Map<String, Double> = careful(seed).groupBy { it.getValue("role") }
            .mapValues { (_, rows) -> rows.sumOf { it.operatingIncome() } / (rows.size * GameDate.DAYS_PER_SEASON) }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val deviation = seeds.medianOf { seed ->
                val perRole = perRole(seed)
                if (perRole.size < 2) return@medianOf null
                val mid = median(perRole.values.toList())!!
                if (mid <= 0) Double.POSITIVE_INFINITY else perRole.values.maxOf { abs(it - mid) / mid * 100 }
            }
            val off = { v: Double -> if (v.isInfinite()) "∞ off" else fmt(v, 0) + "% off" }
            val roles = seeds.flatMap { perRole(it).keys }.distinct().sorted()
            // Each role's own number, for solving one role's pay or price; its band is the check's around the median.
            val perRoleMeasures = roles.map { role ->
                Measure("$role per day".lowercase(), seeds.medianOf { perRole(it)[role] }, ANY, judged = false) {
                    peso(it) + "/d"
                }
            }
            return listOf(Measure("", deviation, atMost(band.num("maxDeviationPercent")), show = off)) + perRoleMeasures
        }
    }

    /** Miners' (CTL-704) actors.csv rows: the [careful] ones, else those that ignore warnings (the greedy style). */
    private fun miners(seed: SeedTables, careful: Boolean) = seed.actors.filter {
        it["miner"] == "1" && if (careful) it.careful else it["style"] == Style.GREEDY.name
    }

    /** Design Review F2 / M12: miners who heed every warning (careful) are injured on under `maxPercent` of trips. */
    object MiningSafe : MeasuredRule() {
        override fun bandText(band: Band) = "careful miners injured on < ${fmt(band.num("maxPercent"), 0)}% of trips"

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val percent = seeds.medianOf { seed ->
                val rows = miners(seed, careful = true)
                val trips = rows.sumOf { it.num("mining_trips") }
                if (trips <= 0) null else rows.sumOf { it.num("mining_injuries") } / trips * 100
            }
            return listOf(Measure("", percent, atMost(band.num("maxPercent"))) { fmt(it, 2) + "%" })
        }
    }

    /**
     * Design Review F2 / M12: miners who ignore the warnings (the greedy style keeps swinging) lose at most `maxDays`
     * good mining days an injured trip (actors.csv `mining_days_lost`: the injury's day and the days after it without a
     * trip).
     */
    object MiningInjuryCost : MeasuredRule() {
        override fun bandText(band: Band) =
            "ignoring warnings ≤ ${fmt(band.num("maxDays"), 0)} mining days lost an injury"

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val days = seeds.medianOf { seed ->
                val rows = miners(seed, careful = false)
                val injuries = rows.sumOf { it.num("mining_injuries") }
                if (injuries <= 0) null else rows.sumOf { it.num("mining_days_lost") } / injuries
            }
            val injuries = seeds.medianOf { seed ->
                miners(seed, careful = false).sumOf { it.num("mining_injuries") }.takeIf { it > 0 }
            }
            return listOf(
                Measure("", days, atMost(band.num("maxDays"))) { fmt(it, 2) + " d" },
                Measure("injuries", injuries, ANY, judged = false) { fmt(it, 0) },
            )
        }
    }

    /**
     * Design Review F2: the careful miners' mining (the money and clock time of their mining actions, actors.csv
     * `mining_income` and `mining_hours`) per active hour as a share of the median core role's operating income per
     * active hour (Roles even's measure, careful actors without the sub-role), after season 1, in
     * `minPercent`..`maxPercent`. CTL-839 (PO, 2026-12-06): only miners whose core role isn't WORKER are judged (the
     * band says what a side activity pays beside a business; a worker mines only when a trip beats its shift, so it
     * can't read below its shift); the worker-miner's reading prints in the detail, and No runaway takes its case.
     */
    object MiningPay : MeasuredRule() {
        override fun bandText(band: Band) =
            "mining an hour ${fmt(band.num("minPercent"), 0)}–${fmt(band.num("maxPercent"), 0)}% of the median " +
                "role's (worker-miners in the detail)"

        /** The careful miners' mining an hour (WORKER-core ones when [workers], else the rest) and the roles'. */
        private fun rates(seed: SeedTables, workers: Boolean = false): Pair<Double?, Double?> {
            val careful = RolesEven.careful(seed)
            val mining = careful.filter { it["miner"] == "1" && (it["role"] == Role.WORKER.name) == workers }
                .let { rows ->
                    val hours = rows.sumOf { it.num("mining_hours") }
                    if (hours <= 0) null else rows.sumOf { it.num("mining_income") } / hours
                }
            val roles = careful.filter {
                it["miner"] != "1"
            }.groupBy { it.getValue("role") }.values.mapNotNull { rows ->
                val hours = rows.sumOf { it.num("active_hours") }
                if (hours <= 0) null else rows.sumOf { it.operatingIncome() } / hours
            }
            return mining to median(roles)
        }

        private fun share(seeds: List<SeedTables>, workers: Boolean): Double? = seeds.medianOf { seed ->
            val (mining, roles) = rates(seed, workers)
            if (mining == null || roles == null || roles <= 0) null else mining / roles * 100
        }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val hourly = { v: Double -> peso(v) + "/h" }
            return listOf(
                Measure("", share(seeds, workers = false), band.num("minPercent")..band.num("maxPercent")) {
                    fmt(it, 0) + "%"
                },
                Measure("mining", seeds.medianOf { rates(it).first }, ANY, judged = false, show = hourly),
                Measure("roles", seeds.medianOf { rates(it).second }, ANY, judged = false, show = hourly),
            )
        }

        /** The worker-miners' reading (not judged), when the run has one. */
        override fun detail(seeds: List<SeedTables>, band: Band): String {
            val share = share(seeds, workers = true) ?: return ""
            val hourly = seeds.medianOf { rates(it, workers = true).first }
            return "worker-miner ${fmt(share, 0)}%" + (hourly?.let { " (mining ${peso(it)}/h, not judged)" } ?: "")
        }

        /** As every measured rule, but a run of worker-miners alone still prints their reading after its `n/a`. */
        override fun judge(seeds: List<SeedTables>, band: Band): Pair<Verdict, String> {
            val judged = super.judge(seeds, band)
            if (judged.first != Verdict.NA) return judged
            val detail = detail(seeds, band)
            return Verdict.NA to if (detail.isEmpty()) "n/a" else "n/a; $detail"
        }
    }

    /**
     * Design Review M2's measure, counted on one working day for both sides (CTL-852): the careful worker's side-job pay
     * ([MoneyFlow.SALARY]) per hour of its shifts (`shift_hours`: the shifts' clock time, 4 h each) as a share of the
     * median business role's operating income ([operatingIncome]) per working hour (`working_hours`: each day's clock
     * from the first action to bed, so waiting at the stall or for the market counts; sleep and the time after passing
     * out don't), after season 1. The old reading (pay and net income `income` per active hour: actions and travel, not
     * waiting; a worker's mining hours, CTL-704, left out) prints in the detail, report only, with each role's active
     * and working hours a day. The band is the Village's (the Entry band, 35% ± 10%); every season is a Village's until
     * promotion to Town exists (Town pace). Advisory. The band describes the starting village: in the scenarios the
     * band's `reportOnlyIn` lists (the servers, CTL-860) the reading is report only ([Measure.reportOnly]), since the
     * median business role follows which roles the world holds; servers are judged by Roles even and No runaway. The
     * detail names the median business role.
     */
    object JobsVsBusiness : MeasuredRule() {
        override fun bandText(band: Band) =
            "side-job pay a shift hour ${fmt(band.num("minPercent"), 0)}–${fmt(band.num("maxPercent"), 0)}% of " +
                "business a working hour (advisory)"

        private fun perHour(
            rows: List<Map<String, String>>,
            hours: (Map<String, String>) -> Double?,
            pay: (Map<String, String>) -> Double,
        ): Double? {
            if (rows.any { hours(it) == null }) return null
            val total = rows.sumOf { hours(it)!! }
            return if (total <= 0) null else rows.sumOf(pay) / total
        }

        /** A row's active hours less its mining hours. */
        private fun jobHours(row: Map<String, String>): Double =
            row.num("active_hours") - (row["mining_hours"]?.toDoubleOrNull() ?: 0.0)

        /** A column that older tables may lack: null then. */
        private fun Map<String, String>.optional(column: String): Double? = this[column]?.toDoubleOrNull()

        /**
         * The worker's pay an hour and the median business role's income an hour in [seed]: by shift and working hours
         * (operating income), or the old way ([old]: active hours, net income).
         */
        private fun rates(seed: SeedTables, old: Boolean = false): Pair<Double?, Double?> {
            val byRole = RolesEven.careful(seed).groupBy { it.getValue("role") }
            val jobs = byRole[Role.WORKER.name]?.let { rows ->
                if (old) {
                    perHour(rows, ::jobHours) { it.num(SALARY_COLUMN) }
                } else {
                    perHour(rows, { it.optional(SHIFT_HOURS) }) { it.num(SALARY_COLUMN) }
                }
            }
            val business = median(
                byRole.filterKeys { it != Role.WORKER.name }.values.mapNotNull { rows ->
                    if (old) {
                        perHour(rows, { it.num("active_hours") }) { it.num("income") }
                    } else {
                        perHour(rows, { it.optional(WORKING_HOURS) }) { it.operatingIncome() }
                    }
                },
            )
            return jobs to business
        }

        private fun share(seeds: List<SeedTables>, old: Boolean): Double? = seeds.medianOf { seed ->
            val (jobs, business) = rates(seed, old)
            if (jobs == null || business == null || business <= 0) null else jobs / business * 100
        }

        /**
         * The business role (or the two, with an even count) whose operating income a working hour is the median in
         * [seed] (CTL-860), lowercase and joined by "/"; null when no business role is measured.
         */
        private fun medianRole(seed: SeedTables): String? {
            val rates = RolesEven.careful(seed).groupBy { it.getValue("role") }
                .filterKeys { it != Role.WORKER.name }
                .mapNotNull { (role, rows) ->
                    perHour(rows, { it.optional(WORKING_HOURS) }) { it.operatingIncome() }?.let { role to it }
                }
                .sortedBy { it.second }
            if (rates.isEmpty()) return null
            val mid = rates.size / 2
            val roles = if (rates.size % 2 == 1) listOf(rates[mid]) else listOf(rates[mid - 1], rates[mid])
            return roles.joinToString("/") { it.first.lowercase() }
        }

        /** The median business role most seeds name, with how many of them (CTL-860). */
        private fun medianRoleText(seeds: List<SeedTables>): String? {
            val named = seeds.mapNotNull(::medianRole)
            val (role, count) = named.groupingBy { it }.eachCount().maxByOrNull { it.value } ?: return null
            return "median business role $role" + if (seeds.size > 1) " ($count of ${seeds.size} seeds)" else ""
        }

        /** Whether [seeds]' scenario is in the band's `reportOnlyIn` list (CTL-860, as Early targets' CTL-849). */
        private fun reportOnly(seeds: List<SeedTables>, band: Band): Boolean =
            seeds.isNotEmpty() && seeds.first().scenario in band.strings("reportOnlyIn")

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val hourly = { v: Double -> peso(v) + "/h" }
            return listOf(
                Measure(
                    "",
                    share(seeds, old = false),
                    band.num("minPercent")..band.num("maxPercent"),
                    reportOnly = reportOnly(seeds, band),
                ) {
                    fmt(it, 0) + "%"
                },
                Measure("jobs", seeds.medianOf { rates(it).first }, ANY, judged = false, show = hourly),
                Measure("business", seeds.medianOf { rates(it).second }, ANY, judged = false, show = hourly),
            )
        }

        /** Each role's careful hours a day in [seed], from a column of season totals. */
        private fun hoursADay(seed: SeedTables, column: String): Map<String, Double> =
            RolesEven.careful(seed).groupBy { it.getValue("role") }.mapNotNull { (role, rows) ->
                if (rows.any { it.optional(column) == null }) {
                    null
                } else {
                    role to rows.sumOf { it.optional(column)!! } / (rows.size * GameDate.DAYS_PER_SEASON)
                }
            }.toMap()

        /** The old reading (report only) and each role's active and working hours a day, median of seeds. */
        override fun detail(seeds: List<SeedTables>, band: Band): String {
            val old = share(seeds, old = true) ?: return ""
            val median = medianRoleText(seeds)?.let { "$it; " }.orEmpty()
            val server = if (reportOnly(seeds, band)) {
                "report only in ${seeds.first().scenario} (CTL-860: the band is the starting village's); "
            } else {
                ""
            }
            val hourly = { v: Double? -> v?.let { peso(it) + "/h" } ?: "n/a" }
            val roles = seeds.flatMap { hoursADay(it, "active_hours").keys }.distinct().sorted()
            val days = roles.joinToString(", ") { role ->
                val active = seeds.medianOf { hoursADay(it, "active_hours")[role] }
                val working = seeds.medianOf { hoursADay(it, WORKING_HOURS)[role] }
                role.lowercase() + " " + (active?.let { fmt(it, 1) } ?: "n/a") + " / " +
                    (working?.let { fmt(it, 1) } ?: "n/a") + " h"
            }
            return server + median + "old (active hours, report) ${fmt(old, 0)}%: jobs ${hourly(
                seeds.medianOf {
                    rates(it, old = true).first
                },
            )}" +
                ", business ${hourly(seeds.medianOf { rates(it, old = true).second })}" +
                if (days.isEmpty()) "" else "; hours a day active / working: $days"
        }

        private const val WORKING_HOURS = "working_hours"

        private const val SHIFT_HOURS = "shift_hours"

        private val SALARY_COLUMN = "flow_" + MoneyFlow.SALARY.name.lowercase()
    }

    /**
     * Careful actors' week 1 and days 24–30 daily net as operating income ([operatingIncome] on `net_flow`, CTL-509:
     * tools, upgrades, the house and animals bought left out), per role, in the doc's ranges (`roles`). A role may add
     * days 8–14 (`days8to14`; the butcher, CTL-520) and a climb (`climbMin`; the farmer, CTL-841): days 24–30 at least
     * that many times week 1. CTL-849 (PO on #241): the bands describe a new player's first month in the starting
     * village, so a role's `reportOnlyIn` lists the scenarios (servers) where its readings are report only
     * ([Measure.reportOnly]); the detail prints each such role's demand per stall there.
     */
    object EarlyTargets : MeasuredRule() {
        override fun bandText(band: Band) = "per role, week 1, days 8–14 and days 24–30 (checks.json)"

        /** A role's windows: the band's key, the measure's label and the days averaged, in report order. */
        private val WINDOWS = listOf(
            Triple("week1", "week 1", 1..7),
            Triple("days8to14", "days 8–14", 8..14),
            Triple("lastWeek", "days 24–30", 24..30),
        )

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val roles = band.obj("roles")
            return roles.keys.flatMap { role ->
                fun average(seed: SeedTables, range: IntRange): Double? {
                    if (seed.days < range.last) return null
                    val actors = seed.daily.filter { it.careful && it["role"] == role }.groupBy { it.getValue("actor") }
                    return median(
                        actors.values.map { days ->
                            days.filter { it.dayNumber in range }.map { it.operatingIncome("net_flow") }.average()
                        },
                    )
                }
                val target = roles.getValue(role).jsonObject

                // A range's top of 1e9 or more means "or more" (checks.json has no infinity): open at the top.
                fun open(range: ClosedFloatingPointRange<Double>) =
                    if (range.endInclusive >= NO_TOP) atLeast(range.start) else range
                val name = role.lowercase()
                val reportOnly = reportOnly(seeds, target)
                val windows = WINDOWS.filter { (key) -> key in target }.map { (key, label, days) ->
                    Measure(
                        "$name $label",
                        seeds.medianOf { average(it, days) },
                        open(band.ranges(target, key)),
                        reportOnly = reportOnly,
                        show = ::peso,
                    )
                }
                windows + listOfNotNull(climb(name, target, windows, reportOnly))
            }.filter { it.value != null }
        }

        /** Whether [seeds]' scenario is in the role's `reportOnlyIn` list (CTL-849). */
        private fun reportOnly(seeds: List<SeedTables>, target: JsonObject): Boolean {
            val scenarios = (target["reportOnlyIn"] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
            return seeds.isNotEmpty() && seeds.first().scenario in scenarios
        }

        /**
         * Each report-only role's demand per stall (CTL-849): the first season's size factor (town.csv) over the
         * role's actors, any style (its stalls), median of seeds.
         */
        override fun detail(seeds: List<SeedTables>, band: Band): String {
            val roles = band.obj("roles")
            val lines = roles.keys.filter { reportOnly(seeds, roles.getValue(it).jsonObject) }.mapNotNull { role ->
                val perStall = seeds.medianOf { seed ->
                    val size = seed.town.firstOrNull()?.get("size_factor")?.toDoubleOrNull() ?: return@medianOf null
                    val stalls = (seed.daily + seed.actors).filter { it["role"] == role }
                        .map { it.getValue("actor") }.distinct().size
                    if (stalls == 0) null else size / stalls
                } ?: return@mapNotNull null
                "${role.lowercase()} ${fmt(perStall)}"
            }
            if (lines.isEmpty()) return ""
            return "report only in ${seeds.first().scenario} (CTL-849), demand per stall: " + lines.joinToString()
        }

        /**
         * The climb (CTL-841): days 24–30 over week 1, each the median of seeds, at least the role's `climbMin`. Only a
         * role with `climbMin` has it; n/a while either window is unmeasured or week 1 isn't above ₱0.
         */
        private fun climb(name: String, target: JsonObject, windows: List<Measure>, reportOnly: Boolean): Measure? {
            val min = target["climbMin"]?.jsonPrimitive?.double ?: return null
            val week1 = windows.firstOrNull { it.name == "$name week 1" }?.value
            val last = windows.firstOrNull { it.name == "$name days 24–30" }?.value
            val ratio = if (week1 == null || last == null || week1 <= 0) null else last / week1
            return Measure("$name climb", ratio, atLeast(min), reportOnly = reportOnly) { fmt(it) + "×" }
        }
    }

    /** Core skill level 5 on days `level5`, level 8 on days `level8`; a Farmer's Rainy and Typhoon XP vs its Dry XP. */
    object SkillPace : MeasuredRule() {
        override fun bandText(band: Band) = band.range("level5").let { l5 ->
            band.range("level8").let { l8 ->
                "L5 days ${l5.start.toInt()}–${l5.endInclusive.toInt()}, L8 days ${l8.start.toInt()}–" +
                    "${l8.endInclusive.toInt()}, farmer wet XP ≥ ${fmt(band.num("farmerWetXpPercent"), 0)}%"
            }
        }

        private fun reached(seed: SeedTables, level: Int, by: Double): Double? {
            val careful = seed.actors.filter { it.careful }.associate { it.getValue("actor") to it.getValue("role") }
            if (careful.isEmpty()) return null
            val days = careful.map { (actor, role) ->
                val skill = Balance.CORE_SKILL[Role.valueOf(role)]?.name?.lowercase()
                seed.milestones.firstOrNull {
                    it["actor"] == actor && it["kind"] == Recorder.KIND_SKILL_LEVEL && it["what"] == "$skill $level"
                }?.dayNumber?.toDouble() ?: Double.POSITIVE_INFINITY
            }
            val mid = median(days)!!
            return if (mid.isInfinite() && seed.days < by) null else mid
        }

        private fun wetXp(seed: SeedTables): Double? = seed.actors.filter {
            it.careful && it["role"] == Role.FARMER.name
        }
            .byActor().values.mapNotNull { seasons ->
                val year1 = seasons.filter { it["year"] == "1" }.map { it.num("core_xp") }
                if (year1.size < 3) return@mapNotNull null
                val dry = year1[0]
                val wet = minOf(year1[1] - year1[0], year1[2] - year1[1])
                if (dry <= 0) null else wet / dry * 100
            }.let { median(it) }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val l5 = band.range("level5")
            val l8 = band.range("level8")
            return listOf(
                Measure("L5", seeds.medianOf { reached(it, 5, l5.endInclusive) }, l5, show = ::days),
                Measure("L8", seeds.medianOf { reached(it, 8, l8.endInclusive) }, l8, show = ::days),
                Measure("farmer wet XP", seeds.medianOf(::wetXp), atLeast(band.num("farmerWetXpPercent"))) {
                    fmt(it, 0) + "%"
                },
            )
        }
    }

    /**
     * A focused careful actor's core-skill XP a day over days 1–28 (Design Review B5): its core XP at the end of the
     * first season ÷ 28, per role (the tutorial bonus included).
     */
    object FocusedXp : MeasuredRule() {
        override fun bandText(band: Band) =
            "${band.num("min").toInt()}–${band.num("max").toInt()} core XP a day, days 1–28"

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val roles = seeds.flatMap { seed ->
                seed.actors.filter { it.careful }.map { it.getValue("role") }
            }.distinct()
            return roles.sorted().map { role ->
                val perDay = seeds.medianOf { seed ->
                    if (seed.days < GameDate.DAYS_PER_SEASON) return@medianOf null
                    median(
                        seed.actors.filter {
                            it.careful && it["role"] == role && it["year"] == "1" &&
                                it["season"] == "DRY"
                        }
                            .map { it.num("core_xp") / GameDate.DAYS_PER_SEASON },
                    )
                }
                Measure(role.lowercase(), perDay, band.num("min")..band.num("max"), show = { fmt(it, 0) + " XP/day" })
            }
        }
    }

    /**
     * Careful operating income ([operatingIncome]) each season ≥ the season before (year 1, Typhoon may dip), ≥ the
     * same season a year back after.
     */
    object SteadyProgress : CheckRule() {
        override fun bandText(band: Band) = "no season's operating income below the one it follows"

        override fun judge(seeds: List<SeedTables>, band: Band): Pair<Verdict, String> {
            val drops = seeds.medianOf { seed ->
                val careful = seed.actors.filter { it.careful }.byActor()
                if (careful.isEmpty()) return@medianOf null
                careful.values.sumOf { seasons -> drops(seasons.map { it.operatingIncome() }) }.toDouble()
            } ?: return na
            return verdict(drops <= band.num("maxDrops")) to "${fmt(drops, 0)} drops"
        }

        /** Year 1: Rainy ≥ Dry, Cool ≥ Rainy (Typhoon may dip); then each season ≥ the same one a year back. */
        fun drops(income: List<Double>): Int {
            var drops = 0
            if (income.size > 1 && income[1] < income[0]) drops++
            if (income.size > 3 && income[3] < income[1]) drops++
            for (i in 4 until income.size) if (income[i] < income[i - 4]) drops++
            return drops
        }
    }

    /** Gaps between a careful actor's milestones: median in season 1, median in years 1–2, longest through year 6. */
    object LookForward : MeasuredRule() {
        override fun bandText(band: Band) = "median gap ≤ ${band.num("season1MedianDays").toInt()} d (season 1), " +
            "≤ ${band.num("years12MedianDays").toInt()} d (years 1–2); longest ≤ ${band.num("longestDays").toInt()} d"

        /** The gaps between milestone days in days 1..[end], from the start and to [end]. */
        fun gaps(milestoneDays: List<Int>, end: Int): List<Double> {
            val points = (listOf(0) + milestoneDays.filter { it <= end }.distinct().sorted() + end).distinct()
            return points.zipWithNext { a, b -> (b - a).toDouble() }
        }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            fun worst(seed: SeedTables, end: Int, measure: (List<Double>) -> Double): Double? {
                if (seed.days < end) return null
                val careful = seed.actors.filter { it.careful }.map { it.getValue("actor") }.distinct()
                return careful.maxOfOrNull { actor ->
                    measure(gaps(seed.milestones.filter { it["actor"] == actor }.map { it.dayNumber }, end))
                }
            }
            val year = GameDate.DAYS_PER_YEAR
            val d = { v: Double -> fmt(v, 0) + " d" }
            return listOf(
                Measure(
                    "season 1",
                    seeds.medianOf { worst(it, GameDate.DAYS_PER_SEASON) { gaps -> median(gaps)!! } },
                    atMost(band.num("season1MedianDays")),
                    show = d,
                ),
                Measure(
                    "years 1–2",
                    seeds.medianOf { worst(it, 2 * year) { gaps -> median(gaps)!! } },
                    atMost(band.num("years12MedianDays")),
                    show = d,
                ),
                Measure(
                    "longest",
                    seeds.medianOf { worst(it, minOf(it.days, 6 * year)) { gaps -> gaps.max() } },
                    atMost(band.num("longestDays")),
                    show = d,
                ),
            )
        }
    }

    /**
     * [measure] of the median net worth of [style] actors and of careful ones, per role that has both, on [day]; null
     * when the run is shorter or no role has both.
     */
    private fun styleVsCareful(
        seed: SeedTables,
        style: Style,
        day: Int,
        measure: (Double, Double) -> Double,
    ): List<Double>? {
        if (seed.days < day) return null
        val rows = seed.daily.filter { it.dayNumber == day }
        return rows.filter { it["style"] == style.name }.groupBy { it.getValue("role") }.mapNotNull { (role, others) ->
            val careful = median(rows.filter { it.careful && it["role"] == role }.map { it.num("net_worth") })
                ?: return@mapNotNull null
            measure(median(others.map { it.num("net_worth") })!!, careful)
        }.ifEmpty { null }
    }

    /** Careful and greedy net worth after `years` years within `maxGapPercent` of each other. */
    object ChoicesMatter : MeasuredRule() {
        override fun bandText(band: Band) =
            "greedy vs careful within ${fmt(band.num("maxGapPercent"), 0)}% at year ${band.num("years").toInt()}"

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val day = band.num("years").toInt() * GameDate.DAYS_PER_YEAR
            val gap = seeds.medianOf { seed ->
                styleVsCareful(seed, Style.GREEDY, day) { greedy, careful ->
                    val top = maxOf(abs(greedy), abs(careful))
                    if (top == 0.0) 0.0 else abs(greedy - careful) / top * 100
                }?.max()
            }
            return listOf(Measure("", gap, atMost(band.num("maxGapPercent"))) { fmt(it, 0) + "%" })
        }
    }

    /**
     * A storm's harm (CTL-837, the PO's decision on PR #232): per careful actor, each landfall's [recoverDays] against
     * the same days of the same seed played with no storm ([SeedTables.twin]), in that twin's good days (the mean of
     * the [GOOD_DAY_SPAN] days before; ≤ ₱0 skipped). Storms and super: every role's median over actors and seeds of an
     * actor's mean cost, at most `maxDays` / `maxDaysSuper`. Back within a week: a role's mean shortfall on the last
     * day of the window (median of seeds) at most `maxLastDay`; "not back" counts the roles above it and must be 0.
     * CTL-831's calm-window reading ([windows]) prints in the detail, report only. n/a without a twin or a landfall.
     */
    object BadLuck : MeasuredRule() {
        override fun bandText(band: Band) = "against no storms: ≤ ${fmt(band.num("maxDays"), 1)} good days " +
            "(${fmt(band.num("maxDaysSuper"), 1)} super) every role, day ${band.num("recoverDays").toInt()} short " +
            "≤ ${fmt(band.num("maxLastDay"), 2)} every role"

        /**
         * One careful actor's landfalls in one seed against its twin: each storm's (and super typhoon's) cost in good
         * days, and each full window's last-day shortfall ([last]); [skipped] landfalls whose good day was ≤ ₱0.
         */
        class ActorCost(
            val role: String,
            val storms: List<Double>,
            val superTyphoon: List<Double>,
            val last: List<Double>,
            val skipped: Int,
        )

        /**
         * Every careful actor's costs in [seed] against [SeedTables.twin] (empty without one): for every landfall with
         * [GOOD_DAY_SPAN] days before it, a good day is the twin's mean [stormWindowIncome] over those days, and the
         * cost is what the twin earned over the [recoverDays] from landfall (cut short by the run's end) less what the
         * storm run earned, over the good day; the last day alone for full windows.
         */
        fun costs(seed: SeedTables, recoverDays: Int): List<ActorCost> {
            val twin = seed.twin ?: return emptyList()
            val twinRows = twin.daily.groupBy { it.getValue("actor") }
            return seed.daily.filter { it.careful }.groupBy { it.getValue("actor") }.mapNotNull { (actor, rows) ->
                costOf(rows, twinRows[actor].orEmpty(), recoverDays)
            }
        }

        private fun costOf(
            rows: List<Map<String, String>>,
            twinRows: List<Map<String, String>>,
            recover: Int,
        ): ActorCost? {
            val stormy = rows.associate { it.dayNumber to it.stormWindowIncome() }
            val calm = twinRows.associate { it.dayNumber to it.stormWindowIncome() }
            val end = rows.maxOf { it.dayNumber }
            fun sum(of: Map<Int, Double>, days: IntRange): Double? = days.sumOf { of[it] ?: return null }
            val storms = mutableListOf<Double>()
            val superTyphoon = mutableListOf<Double>()
            val last = mutableListOf<Double>()
            var skipped = 0
            val landfalls = rows.filter { it["landfall"].orEmpty().isNotEmpty() && it.dayNumber > GOOD_DAY_SPAN }
            if (landfalls.isEmpty()) return null
            landfalls.forEach { row ->
                val day = row.dayNumber
                val good = (sum(calm, day - GOOD_DAY_SPAN until day) ?: return@forEach) / GOOD_DAY_SPAN
                if (good <= 0) {
                    skipped++
                    return@forEach
                }
                val window = day..minOf(day + recover - 1, end)
                val cost = (sum(calm, window) ?: return@forEach) - (sum(stormy, window) ?: return@forEach)
                if (row["landfall"] == SUPER_TYPHOON) superTyphoon += cost / good else storms += cost / good
                val lastDay = day + recover - 1
                if (window.last == lastDay) last += (calm.getValue(lastDay) - stormy.getValue(lastDay)) / good
            }
            return ActorCost(rows.first()["role"].orEmpty(), storms, superTyphoon, last, skipped)
        }

        /**
         * One role's storm cost: [windows] landfalls measured; [storms] (storm and typhoon) and [superTyphoon] the
         * median over actors and seeds of an actor's mean cost; [lastDay] the median over seeds of the role's mean
         * last-day shortfall; each null without such a window.
         */
        data class RoleCost(
            val role: String,
            val windows: Int,
            val storms: Double?,
            val superTyphoon: Double?,
            val lastDay: Double?,
        )

        /** [costs] of every seed, per role in name order. */
        fun roleCosts(seeds: List<SeedTables>, recoverDays: Int): List<RoleCost> {
            val bySeed = seeds.map { costs(it, recoverDays) }
            val all = bySeed.flatten()
            return all.map { it.role }.distinct().sorted().map { role ->
                val actors = all.filter { it.role == role }
                fun of(pick: (ActorCost) -> List<Double>) =
                    median(actors.mapNotNull { actor -> pick(actor).takeIf { it.isNotEmpty() }?.average() })
                RoleCost(
                    role = role,
                    windows = actors.sumOf { it.storms.size + it.superTyphoon.size },
                    storms = of { it.storms },
                    superTyphoon = of { it.superTyphoon },
                    lastDay = median(
                        bySeed.mapNotNull { seed ->
                            seed.filter { it.role == role }.flatMap { it.last }.takeIf { it.isNotEmpty() }?.average()
                        },
                    ),
                )
            }
        }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val roles = roleCosts(seeds, band.num("recoverDays").toInt())
            if (roles.isEmpty()) return emptyList()
            val goodDays = { v: Double -> fmt(v, 1) + " good days" }
            val maxLastDay = band.num("maxLastDay")
            val lastDays = roles.mapNotNull { it.lastDay }
            return listOf(
                Measure(
                    "storms",
                    roles.mapNotNull {
                        it.storms
                    }.maxOrNull(),
                    atMost(band.num("maxDays")),
                    show = goodDays,
                ),
                Measure(
                    "super",
                    roles.mapNotNull { it.superTyphoon }.maxOrNull(),
                    atMost(band.num("maxDaysSuper")),
                    show = goodDays,
                ),
                Measure(
                    "not back in ${band.num("recoverDays").toInt()} d",
                    if (lastDays.isEmpty()) null else lastDays.count { it > maxLastDay }.toDouble(),
                    0.0..0.0,
                ) { fmt(it, 0) },
            )
        }

        /**
         * Per role: storms, super and the last day's shortfall against the twin (the worst role is what the measures
         * read); the landfalls skipped; then CTL-831's calm-window reading per role, report only.
         */
        override fun detail(seeds: List<SeedTables>, band: Band): String {
            val recover = band.num("recoverDays").toInt()
            fun f(v: Double?, places: Int = 1) = v?.let { fmt(it, places) } ?: "n/a"
            val roles = roleCosts(seeds, recover).joinToString { cost ->
                "${cost.role.lowercase()} ${f(cost.storms)} / ${f(cost.superTyphoon)} / ${f(cost.lastDay, 2)}"
            }
            val skipped = seeds.sumOf { seed -> costs(seed, recover).sumOf { it.skipped } }
            return listOfNotNull(
                "storms / super / day $recover by role: $roles",
                "$skipped skipped",
                calmWindows(seeds, recover).takeIf {
                    it.isNotEmpty()
                }?.let { "calm windows (CTL-831, report only): $it" },
            ).joinToString("; ")
        }

        // CTL-831's calm-window reading, report only since CTL-837: each storm against the actor's own calm weeks.

        /** One window of [recoverDays] from a start day: its loss in good days, and its last day's shortfall (full windows). */
        class Window(val loss: Double, val lastDayShort: Double?)

        /**
         * One careful actor's windows in one seed: [storms] by landfall kind, [calm] (no landfall in the window or the
         * days before it), and the storm windows [skipped] because the good day before them was ≤ ₱0.
         */
        class ActorWindows(
            val role: String,
            val storms: Map<String, List<Window>>,
            val calm: List<Window>,
            val skipped: Int,
        ) {
            /** The storm's loss beyond ordinary swings for [superTyphoon] landfalls, floored at 0; null with none. */
            fun excess(superTyphoon: Boolean): Double? =
                excessOf(kind(superTyphoon).map { it.loss }, calm.map { it.loss })

            /** Still below an ordinary day on the window's last day: the p90 of that day's shortfall above calm's. */
            fun notBack(): Boolean? {
                val lastDays = storms.values.flatten().mapNotNull { it.lastDayShort }
                if (lastDays.isEmpty()) return null
                return excessOf(lastDays, calm.mapNotNull { it.lastDayShort })!! > 0
            }

            private fun kind(superTyphoon: Boolean) =
                storms.filterKeys { (it == SUPER_TYPHOON) == superTyphoon }.values.flatten()
        }

        /** p90 of [storm] less p90 of [calm] (0 with no calm window), floored at 0; null when [storm] is empty. */
        fun excessOf(storm: List<Double>, calm: List<Double>): Double? {
            val top = percentile(storm, 90.0) ?: return null
            return maxOf(0.0, top - (percentile(calm, 90.0) ?: 0.0))
        }

        /**
         * Every careful actor's windows in [seed]. A window starts on each day with [GOOD_DAY_SPAN] days before it: a
         * good day is their mean on [stormWindowIncome], and the loss is what the [recoverDays] from the start earned
         * below that many good days, netted (CTL-829). A storm window starts on a landfall (cut short by the run's
         * end); a calm one is full and has no landfall in it or the [recoverDays] before it.
         */
        fun windows(seed: SeedTables, recoverDays: Int): List<ActorWindows> =
            seed.daily.filter { it.careful }.groupBy { it.getValue("actor") }.values.map { rows ->
                val byDay = rows.sortedBy { it.dayNumber }
                val income = byDay.map { it.stormWindowIncome() }
                val landfall = byDay.map { it["landfall"].orEmpty() }
                val storms = mutableMapOf<String, MutableList<Window>>()
                val calm = mutableListOf<Window>()
                var skipped = 0
                for (i in GOOD_DAY_SPAN until byDay.size) {
                    val storm = landfall[i].isNotEmpty()
                    val end = i + recoverDays
                    val isCalm = !storm && end <= byDay.size &&
                        (maxOf(0, i - recoverDays) until end).all { landfall[it].isEmpty() }
                    if (!storm && !isCalm) continue
                    val good = income.subList(i - GOOD_DAY_SPAN, i).average()
                    if (good <= 0) {
                        if (storm) skipped++
                        continue
                    }
                    val after = income.subList(i, minOf(byDay.size, end))
                    val window = Window(
                        loss = maxOf(0.0, good * after.size - after.sum()) / good,
                        lastDayShort = if (after.size == recoverDays) maxOf(0.0, good - after.last()) / good else null,
                    )
                    if (storm) storms.getOrPut(landfall[i]) { mutableListOf() } += window else calm += window
                }
                ActorWindows(byDay.first()["role"].orEmpty(), storms, calm, skipped)
            }

        /** CTL-831's median over actors and seeds of the excess, and over seeds of the actors not back. */
        private fun read(all: List<List<ActorWindows>>): Triple<Double?, Double?, Double?> {
            fun excess(superTyphoon: Boolean) = median(all.flatten().mapNotNull { it.excess(superTyphoon) })
            val notBack = median(
                all.filter { seed -> seed.any { it.notBack() != null } }
                    .map { seed -> seed.count { it.notBack() == true }.toDouble() },
            )
            return Triple(excess(superTyphoon = false), excess(superTyphoon = true), notBack)
        }

        /** CTL-831's reading per role: storms / super / not back against the actor's calm windows. */
        private fun calmWindows(seeds: List<SeedTables>, recover: Int): String {
            val all = seeds.map { windows(it, recover) }
            val roles = all.flatten().filter { it.storms.isNotEmpty() }.map { it.role }.distinct().sorted()
            return roles.joinToString { role ->
                val (storms, sup, back) = read(all.map { seed -> seed.filter { it.role == role } })
                "${role.lowercase()} ${storms?.let { fmt(it, 1) } ?: "n/a"}" +
                    " / ${sup?.let { fmt(it, 1) } ?: "n/a"} / ${back?.let { fmt(it, 0) } ?: "n/a"}"
            }
        }

        const val GOOD_DAY_SPAN = 28

        private const val SUPER_TYPHOON = "SUPER_TYPHOON"
    }

    /** Casual net worth after year 1 at least `minPercent` of careful (same role). */
    object CasualWelcome : MeasuredRule() {
        override fun bandText(band: Band) = "casual ≥ ${fmt(band.num("minPercent"), 0)}% of careful after year 1"

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val share = seeds.medianOf { seed ->
                styleVsCareful(seed, Style.CASUAL, GameDate.DAYS_PER_YEAR) { casual, careful ->
                    if (careful <= 0) 100.0 else casual / careful * 100
                }?.min()
            }
            return listOf(Measure("", share, atLeast(band.num("minPercent"))) { fmt(it, 0) + "%" })
        }
    }

    /** An idle actor is never in debt and earns a positive income over the run. */
    object IdleSafe : CheckRule() {
        override fun bandText(band: Band) = "never in debt, income > P0 (advisory until Design Review M6)"

        override fun judge(seeds: List<SeedTables>, band: Band): Pair<Verdict, String> {
            val idle = seeds.map { seed -> seed.daily.filter { it["style"] == Style.IDLE.name } }
            if (idle.all { it.isEmpty() }) return na
            val debt = median(idle.filter { it.isNotEmpty() }.map { rows -> rows.maxOf { it.num("debt") } })!!
            val income = median(
                idle.filter { it.isNotEmpty() }.map { rows ->
                    rows.groupBy { it.getValue("actor") }.values.minOf { days -> days.sumOf { it.num("income") } }
                },
            )!!
            return verdict(debt <= 0 && income > 0) to "most debt ${peso(debt)}, lowest income ${peso(income)}"
        }
    }

    /** The day careful (and casual) actors first reach `netWorth`, in years. */
    object TycoonPace : MeasuredRule() {
        override fun bandText(band: Band) = band.range("carefulYears").let { careful ->
            band.range("casualYears").let { casual ->
                "${peso(band.num("netWorth"))}: careful ${fmt(careful.start, 1)}–${fmt(careful.endInclusive, 1)} y, " +
                    "casual ${fmt(casual.start, 1)}–${fmt(casual.endInclusive, 1)} y"
            }
        }

        private fun firstYear(seed: SeedTables, style: Style, goal: Double, by: Double): Double? {
            val year = GameDate.DAYS_PER_YEAR.toDouble()
            val actors = seed.daily.filter { it["style"] == style.name }.groupBy { it.getValue("actor") }
            if (actors.isEmpty()) return null
            val day = median(
                actors.values.map { days ->
                    days.firstOrNull { it.num("net_worth") >= goal }?.dayNumber?.toDouble() ?: Double.POSITIVE_INFINITY
                },
            )!!
            return if (day.isInfinite() && seed.days < by * year) null else day / year
        }

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val goal = band.num("netWorth")
            val careful = band.range("carefulYears")
            val casual = band.range("casualYears")
            val years = { v: Double -> if (v.isInfinite()) "not reached" else fmt(v, 1) + " y" }
            return listOf(
                Measure(
                    "careful",
                    seeds.medianOf {
                        firstYear(it, Style.CAREFUL, goal, careful.endInclusive)
                    },
                    careful,
                    show = years,
                ),
                Measure(
                    "casual",
                    seeds.medianOf {
                        firstYear(it, Style.CASUAL, goal, casual.endInclusive)
                    },
                    casual,
                    show = years,
                ),
            )
        }
    }

    /** A careful actor's median actions a day in each season, at most `maxActions`. */
    object PhoneSessions : MeasuredRule() {
        override fun bandText(band: Band) = "≤ ${band.num("maxActions").toInt()} actions a day (median day)"

        override fun measures(seeds: List<SeedTables>, band: Band): List<Measure> {
            val most = seeds.medianOf { seed ->
                seed.daily.filter { it.careful }
                    .groupBy { it.getValue("actor") to (it.getValue("year") + it.getValue("season")) }
                    .values.maxOfOrNull { days -> median(days.map { it.num("actions") })!! }
            }
            return listOf(Measure("", most, atMost(band.num("maxActions"))) { fmt(it, 0) + " actions" })
        }
    }

    /** A check whose rule doesn't exist yet: always `n/a`, saying why. */
    class NotYet(private val why: String) : CheckRule() {
        override fun bandText(band: Band) = "n/a: $why"

        override fun judge(seeds: List<SeedTables>, band: Band): Pair<Verdict, String> = na
    }
}
