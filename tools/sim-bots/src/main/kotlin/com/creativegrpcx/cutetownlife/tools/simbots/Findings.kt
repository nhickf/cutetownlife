package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.ai.VendorBrain
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.netWorth
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * The round 2 findings run's extra measures (CTL-409) for one scenario: [runs] as the scenario says, [eventsOff] the
 * same seeds with every economy event off (rolled, scheduled and the calendar's) and [boardOff] with no brain posting
 * on the marketplace board (`brainOrderDays` and `brainContractDays` 0). Pooled over the seeds unless a line says per
 * seed.
 */
class Findings(
    val runs: List<WorldRun>,
    val eventsOff: List<WorldRun>,
    val boardOff: List<WorldRun>,
    private val book: CheckBook,
) {
    private val on = runs.map(SeedTables::of)
    private val off = eventsOff.map(SeedTables::of)
    private val noBoard = boardOff.map(SeedTables::of)

    /**
     * Per role: nights played, nights it paid stall rent with nothing listed, and seasons ended in debt with one; the
     * careful players' nights apart ([carefulPercent], CTL-412's criterion).
     */
    data class IdleStall(
        val role: String,
        val nights: Int,
        val idle: Int,
        val worstActorPercent: Double,
        val debtSeasons: Int,
        val carefulNights: Int = 0,
        val carefulIdle: Int = 0,
    ) {
        val percent: Double get() = if (nights == 0) 0.0 else idle * 100.0 / nights

        val carefulPercent: Double get() = if (carefulNights == 0) 0.0 else carefulIdle * 100.0 / carefulNights

        /** Over 5% of its nights, or a season that ended in debt with idle rent in it: a follow-up ticket. */
        val needsRule: Boolean get() = percent > IDLE_LIMIT_PERCENT || debtSeasons > 0
    }

    fun idleStall(): List<IdleStall> = on.flatMap { seed -> seed.daily.map { seed to it } }
        .groupBy { (_, row) -> row.getValue("role") }.toSortedMap().map { (role, rows) ->
            val byActor = rows.groupBy { (seed, row) -> seed to row.getValue("actor") }
            val debtSeasons = on.sumOf { seed ->
                seed.actors.filter { it["role"] == role && it.num("debt") > 0 }.count { season ->
                    seed.daily.any {
                        it["actor"] == season["actor"] && it["year"] == season["year"] &&
                            it["season"] == season["season"] && it.num("idle_stall") > 0
                    }
                }
            }
            IdleStall(
                role = role,
                nights = rows.size,
                idle = rows.count { (_, row) -> row.num("idle_stall") > 0 },
                worstActorPercent = byActor.values.maxOf { days ->
                    days.count { (_, row) -> row.num("idle_stall") > 0 } * 100.0 / days.size
                },
                debtSeasons = debtSeasons,
                carefulNights = rows.count { (_, row) -> row.careful },
                carefulIdle = rows.count { (_, row) -> row.careful && row.num("idle_stall") > 0 },
            )
        }

    /**
     * Per role, in kilos: corn that came in by day, eaten by animals (and on how many days), spoiled, and spoiled on
     * a night the inventory also held feed.
     */
    data class Corn(
        val role: String,
        val cameIn: Long,
        val fed: Long,
        val fedDays: Int,
        val spoiled: Long,
        val spoiledWithFeed: Long,
    ) {
        val spoiledWithFeedPercent: Double get() = if (cameIn == 0L) 0.0 else spoiledWithFeed * 100.0 / cameIn

        /** Spoiled next to feed over 5% of the corn held: propose corn-first feeding. */
        val needsRule: Boolean get() = spoiledWithFeedPercent > CORN_LIMIT_PERCENT
    }

    fun corn(): List<Corn> = on.flatMap { it.daily }.groupBy { it.getValue("role") }.toSortedMap().map { (role, rows) ->
        Corn(
            role = role,
            cameIn = rows.sumOf { it.num("corn_in").toLong() },
            fed = rows.sumOf { it.num("corn_fed").toLong() },
            fedDays = rows.count { it.num("corn_fed") > 0 },
            spoiled = rows.sumOf { it.num("corn_spoiled").toLong() },
            spoiledWithFeed = rows.filter { it.num("feed_held") > 0 }.sumOf { it.num("corn_spoiled").toLong() },
        )
    }

    /**
     * One careful player in one event: its net (income before wants) over the whole season the event starts in, the
     * same season with events off (same seed and seat), and over the event's days plus `afterDays` (the
     * `event_income` window, before wants and upkeep). [what] is kind and role, the affected shown apart.
     */
    data class EventCase(
        val what: String,
        val season: Double,
        val seasonOff: Double?,
        val window: Double?,
        val where: String,
    )

    fun eventCases(): List<EventCase> {
        val afterDays = book.checks.firstOrNull { it.id == "event_income" }
            ?.let { Band(it.band).num("afterDays").toInt() } ?: 7
        return on.zip(off).flatMap { (seed, offSeed) ->
            seed.events.flatMap { event ->
                val start = event.getValue("start_day").toInt()
                val (year, season) = seasonOf(start)
                val window = start..event.getValue("end_day").toInt() + afterDays
                val affected = event["affected"].orEmpty().split(" ").filter { it.isNotEmpty() }.toSet()
                seed.actors.filter {
                    it.careful && it["year"] == "$year" && it["season"] == season.name
                }.map { row ->
                    val actor = row.getValue("actor")
                    val days = seed.daily.filter { it["actor"] == actor && it.dayNumber in window }
                    EventCase(
                        where = "seed " + row["seed"] + " " + actor + " " + row["role"]?.lowercase() + " year " + year +
                            " " + season.name.lowercase(),
                        what = "${event.getValue("kind")} ${row["role"]}" +
                            if (actor in affected) " (affected)" else "",
                        season = row.beforeWants(),
                        seasonOff = offSeed.actors.firstOrNull {
                            it["actor"] == actor && it["year"] == "$year" && it["season"] == season.name
                        }?.beforeWants(),
                        window = if (days.size == window.count()) days.sumOf { it.beforeUpkeep() } else null,
                    )
                }
            }
        }
    }

    /** [id]'s measured text and verdict on each seed alone, for [seeds]. */
    fun perSeed(id: String, seeds: List<SeedTables>): List<String> {
        val spec = book.checks.first { it.id == id }
        return seeds.map { seed ->
            val result = runChecks(listOf(seed), CheckBook(listOf(spec))).single()
            "${result.measured} (${result.verdict.label})"
        }
    }

    /** The check [id] over every seed of [seeds] (the scenario's table line). */
    fun median(id: String, seeds: List<SeedTables>): String {
        val result = runChecks(seeds, CheckBook(listOf(book.checks.first { it.id == id }))).single()
        return "${result.measured} (${result.verdict.label})"
    }

    /** Per good over the run, every seed: what farmers grew, vendors sold at their stalls, and came off the board. */
    data class GoodOverlap(val good: String, val farmersGrew: Long, val vendorsSold: Long, val boardBought: Long)

    fun overlap(): List<GoodOverlap> {
        val totals = runs.flatMap { it.recorder.goodTotals.entries }.groupBy({ it.key }, { it.value })
        fun sum(role: Role, good: String, of: (Recorder.GoodTotals) -> Long) =
            totals["${role.name} $good"].orEmpty().sumOf(of)
        val goods = totals.keys.map { it.substringAfter(' ') }.distinct().sorted()
        return goods.map { good ->
            GoodOverlap(
                good,
                farmersGrew = sum(Role.FARMER, good) { it.grown },
                vendorsSold = sum(Role.VENDOR, good) { it.stallSold },
                boardBought = Role.entries.sumOf { role -> sum(role, good) { it.boardBought } },
            )
        }.filter { it.farmersGrew > 0 || it.vendorsSold > 0 || it.boardBought > 0 }
    }

    fun report(): String = buildString {
        val seeds = runs.size
        appendLine("Findings (CTL-409), ${runs.first().scenario.name}, ${runs.first().days} days x $seeds seeds")
        appendLine()
        appendLine(
            "Idle stall rent: nights a player paid stall rent with nothing listed (follow-up when > 5% or in debt)",
        )
        table(
            listOf("Role", "Nights", "Idle-rent nights", "Share", "Careful share") +
                listOf("Worst actor", "Debt seasons with one", "Follow-up"),
            idleStall().map {
                listOf(
                    it.role.lowercase(),
                    "${it.nights}",
                    "${it.idle}",
                    fmt(it.percent, 1) + "%",
                    if (it.carefulNights == 0) "n/a" else fmt(it.carefulPercent, 1) + "%",
                    fmt(it.worstActorPercent, 1) + "%",
                    "${it.debtSeasons}",
                    if (it.needsRule) "yes" else "no",
                )
            },
        )
        appendLine()
        appendLine(
            "Corn: kilos in, eaten as feed, spoiled, spoiled on a night the inventory held feed (follow-up > 5%)",
        )
        if (corn().none { it.cameIn > 0 || it.fed > 0 || it.spoiled > 0 }) appendLine("  No role held any corn.")
        table(
            listOf("Role", "Corn in", "Fed", "Days fed corn", "Spoiled", "Spoiled with feed", "Share", "Follow-up"),
            corn().filter { it.cameIn > 0 || it.fed > 0 || it.spoiled > 0 }.map {
                listOf(
                    it.role.lowercase(),
                    "${it.cameIn}",
                    "${it.fed}",
                    "${it.fedDays}",
                    "${it.spoiled}",
                    "${it.spoiledWithFeed}",
                    fmt(it.spoiledWithFeedPercent, 1) + "%",
                    if (it.needsRule) "yes" else "no",
                )
            },
        )
        appendLine()
        appendLine(
            "Events: careful players' net in the season each event starts in (before wants), the same seasons with " +
                "events off, and event_income's window (event + 7 d, before wants and upkeep)",
        )
        val cases = eventCases().groupBy { it.what }.toSortedMap()
        table(
            listOf("Event and role", "Cases", "Season lowest", "Season median", "Losing", "Off lowest") +
                listOf("Losing off too", "Window lowest", "Window median"),
            cases.map { (what, list) ->
                val windows = list.mapNotNull { it.window }
                listOf(
                    what.lowercase(),
                    "${list.size}",
                    peso(list.minOf { it.season }.toLong()),
                    peso(median(list.map { it.season })!!.toLong()),
                    "${list.count { it.season < 0 }}",
                    list.mapNotNull { it.seasonOff }.minOrNull()?.let { peso(it.toLong()) } ?: "n/a",
                    "${list.count { it.season < 0 && (it.seasonOff ?: 0.0) < 0 }}",
                    windows.minOrNull()?.let { peso(it.toLong()) } ?: "n/a",
                    median(windows)?.let { peso(it.toLong()) } ?: "n/a",
                )
            },
        )
        val losing = eventCases().filter { it.season < 0 }.groupBy { it.where }
        if (losing.isNotEmpty()) {
            appendLine("  Seasons a careful player lost, with every event that started in them:")
            losing.forEach { (where, list) ->
                val off = list.first().seasonOff?.let { peso(it.toLong()) } ?: "n/a"
                appendLine(
                    "  - $where: ${peso(list.first().season.toLong())} (events off: $off); " +
                        list.joinToString { it.what.lowercase() },
                )
            }
        }
        appendLine()
        appendLine("Events on and off, per seed (median of seeds last)")
        listOf("no_losing_role", "steady_progress").forEach { id ->
            appendLine("  $id on:  " + perSeed(id, on).joinToString(" | ") + " | median " + median(id, on))
            appendLine("  $id off: " + perSeed(id, off).joinToString(" | ") + " | median " + median(id, off))
        }
        appendLine()
        appendLine("Board posting on and off (brainOrderDays and brainContractDays 0), per seed (median of seeds last)")
        listOf("bad_luck", "player_trade").forEach { id ->
            appendLine("  $id on:  " + perSeed(id, on).joinToString(" | ") + " | median " + median(id, on))
            appendLine("  $id off: " + perSeed(id, noBoard).joinToString(" | ") + " | median " + median(id, noBoard))
        }
        appendLine()
        appendLine("Trade: per good over the run, every seed (units)")
        val overlap = overlap()
        table(
            listOf("Good", "Farmers grew", "Vendors sold at stalls", "Bought off the board"),
            overlap.map { listOf(it.good, "${it.farmersGrew}", "${it.vendorsSold}", "${it.boardBought}") },
        )
        val sold = overlap.sumOf { it.vendorsSold }
        if (sold > 0) {
            val matched = overlap.sumOf { minOf(it.farmersGrew, it.vendorsSold) }
            appendLine(
                "  Overlap: ${fmt(matched * 100.0 / sold, 0)}% of what vendors sold is a good farmers grew " +
                    "(per good, the smaller of the two); goods vendors sold that no farmer grew: " +
                    overlap.filter { it.vendorsSold > 0 && it.farmersGrew == 0L }.joinToString { it.good }
                        .ifEmpty { "none" },
            )
        }
    }

    companion object {
        const val IDLE_LIMIT_PERCENT = 5.0
        const val CORN_LIMIT_PERCENT = 5.0

        /** The year (from 1) and season of [day]. */
        fun seasonOf(day: Int): Pair<Int, Season> {
            val inYear = (day - 1) % GameDate.DAYS_PER_YEAR
            return (day - 1) / GameDate.DAYS_PER_YEAR + 1 to Season.entries[inYear / GameDate.DAYS_PER_SEASON]
        }

        /** [overrides] with every economy event off (the calendar's too). */
        fun eventsOff(overrides: Map<String, JsonElement>) =
            overrides + ("economyEvents" to JsonPrimitive(EventFrequency.OFF.name))

        /** [overrides] with no brain posting on the board: no orders and no supply contracts (CTL-511). */
        fun boardOff(overrides: Map<String, JsonElement>) =
            overrides + ("brainOrderDays" to JsonPrimitive(0)) + ("brainContractDays" to JsonPrimitive(0))

        /** Plays [scenario] three ways and returns its findings. */
        fun of(
            scenario: Scenario,
            seeds: Int,
            years: Int,
            overrides: Map<String, JsonElement>,
            book: CheckBook,
            runs: List<WorldRun> = runWorld(scenario, seeds, years, overrides = overrides),
        ): Findings = Findings(
            runs = runs,
            eventsOff = runWorld(scenario.copy(events = emptyList()), seeds, years, overrides = eventsOff(overrides)),
            boardOff = runWorld(scenario, seeds, years, overrides = boardOff(overrides)),
            book = book,
        )
    }
}

/**
 * The stall display's payback for a vendor alone (CTL-409, PO decision on PR #62): a solo vendor game played by the
 * vendor brain for [days] days with the display from day 1 and without it, the brain's own purchases off in both so
 * only the display differs. The extra net worth gained a day, and the display's price over it in days.
 */
data class DisplayPayback(val seed: Int, val extraPerDay: Double, val price: Long) {
    val days: Double get() = if (extraPerDay <= 0) Double.POSITIVE_INFINITY else price / extraPerDay

    companion object {
        fun of(seed: Int, days: Int = GameDate.DAYS_PER_SEASON, tunables: Tunables = Balance.DEFAULT): DisplayPayback {
            val t = tunables.copy(brainPurchaseRule = false)

            // Gained net worth, so stock bought with the extra sales counts and the display's own value doesn't.
            fun gained(display: Boolean): Long {
                val start = GameState.newVendor(seed, t).let { state ->
                    state.copy(players = state.players.map { it.copy(stallDisplay = display) })
                }
                val id = start.players.single().id
                val brain = VendorBrain(Table(start), id).apply { play(days) }
                check(brain.rejections.isEmpty()) { "${brain.rejections}" }
                return brain.state.netWorth(id) - start.netWorth(id)
            }
            val extra = (gained(display = true) - gained(display = false)).toDouble() / days
            return DisplayPayback(seed, extra, t.stallDisplayPrice)
        }

        /**
         * The display pays back within one season: at most this many days for a vendor alone (CTL-501, the PO's
         * decision with the ₱1,200 price; CTL-311's 5–10 days before).
         */
        const val MAX_DAYS = 28.0

        /**
         * The target, the one the test and the command both judge (CTL-510): bought on day 1, the display's median
         * payback over the seeds, measured over the first season, is at most [MAX_DAYS].
         */
        fun paysBack(firstSeason: List<DisplayPayback>): Boolean = median(firstSeason.map { it.days })!! <= MAX_DAYS

        /**
         * The report: each seed, the median, and the highest price that would put the median within [MAX_DAYS]. Over
         * the first season it carries the target's verdict ([paysBack]); over any other span it is report only: a
         * year's average gain, not the target.
         */
        fun report(days: Int = GameDate.DAYS_PER_SEASON, tunables: Tunables = Balance.DEFAULT): String =
            report(SEEDS.map { of(it, days, tunables) }, days)

        internal fun report(paybacks: List<DisplayPayback>, days: Int): String = buildString {
            appendLine("Stall display payback, a vendor alone, days 1-$days, display P${paybacks.first().price}")
            table(
                listOf("Seed", "Extra a day", "Payback"),
                paybacks.map { listOf("${it.seed}", peso(Math.round(it.extraPerDay)), fmt(it.days, 1) + " d") },
            )
            val extra = median(paybacks.map { it.extraPerDay })!!
            val payback = median(paybacks.map { it.days })!!
            val verdict = when {
                days != GameDate.DAYS_PER_SEASON -> "report only: the target is the first season's"
                paysBack(paybacks) -> "target ≤ ${MAX_DAYS.toInt()}: met"
                else -> "target ≤ ${MAX_DAYS.toInt()}: MISSED"
            }
            appendLine("Median: ${peso(Math.round(extra))} a day, ${fmt(payback, 1)} days ($verdict)")
            if (payback > MAX_DAYS && extra > 0) {
                appendLine(
                    "Price for ≤ ${MAX_DAYS.toInt()} days at that gain: ≤ ${peso(Math.round(extra * MAX_DAYS))} " +
                        "(the payback is the price over a gain the price doesn't change)",
                )
            }
        }
    }
}
