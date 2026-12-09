package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.ai.VendorBrain
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.netWorth
import com.creativegrpcx.cutetownlife.tools.simbots.World.Companion.withDrama
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The round 2 findings run's extra measures (CTL-409) for one scenario: [runs] as the scenario says, [eventsOff] the
 * same seeds with every economy event off (rolled, scheduled and the calendar's), [boardOff] with no brain posting
 * on the marketplace board (`brainOrderDays` and `brainContractDays` 0) and [stormsOff] with no storm rolled
 * (CTL-837). Pooled over the seeds unless a line says per seed.
 */
class Findings(
    val runs: List<WorldRun>,
    val eventsOff: List<WorldRun>,
    val boardOff: List<WorldRun>,
    private val book: CheckBook,
    val stormsOff: List<WorldRun> = emptyList(),
) {
    private val on = SeedTables.of(runs, stormsOff.ifEmpty { null }, eventsOff)
    private val off = eventsOff.map(SeedTables::of)
    private val noBoard = boardOff.map(SeedTables::of)
    private val noStorms = stormsOff.map(SeedTables::of)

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
     * The feed corn chain in one season (CTL-807), every seed pooled, from days.csv's [Recorder.CORN_CHAIN_COLUMNS]:
     * (1) the butchers' corn buy orders and their kg, and the corn contracts they offered (kg a night); (2) the
     * farmers' corn plots planted, kg harvested, kg held on an average evening, and their corn sell orders; (3) corn
     * traded on the board and delivered by contracts (kg, pesos), the contracts farmers signed, and the butchers' corn
     * fed against feed fed (kg; corn as kg of corn); (4) the butchers' feed stock right after feeding, in days of the
     * herd's need: the median, and the share of feeding days it covered [orderDays] days or more (a corn buy order
     * sized to zero). On feeding days too: the median clock, corn's board middle price at that hour (what its corn
     * orders and contracts are priced at and tested by), and the share of them that price passed the corn test
     * (with the board fee, below feed's price × the corn ratio).
     */
    data class CornSeason(
        val season: String,
        val buyOrders: Int,
        val buyOrderKg: Long,
        val contractsOffered: Int,
        val contractKgOffered: Long,
        val planted: Int,
        val grown: Long,
        val heldAvg: Double,
        val sellOrders: Int,
        val sellOrderKg: Long,
        val boardKg: Long,
        val boardPesos: Long,
        val contractKg: Long,
        val contractPesos: Long,
        val contractsSigned: Int,
        val cornFed: Long,
        val feedFedKg: Double,
        val stockDaysMedian: Double?,
        val coveredPercent: Double?,
        val feedClockMedian: Double? = null,
        val cornPriceMedian: Double? = null,
        val pricePassesPercent: Double? = null,
    )

    fun cornChain(
        orderDays: Int = runs.first().world.state.tunables.brainOrderDays,
        fee: Int = runs.first().world.state.tunables.boardFeePercent,
    ): List<CornSeason> =
        on.flatMap { it.daily }.groupBy { it.getValue("year") + " " + it.getValue("season") }.map { (season, rows) ->
            val butchers = rows.filter { it["role"] == Role.BUTCHER.name }
            val farmers = rows.filter { it["role"] == Role.FARMER.name }
            val fed = butchers.filter { it.num("feed_need_g") > 0 }
            val stockDays = fed.map { it.num("feed_stock_g") / it.num("feed_need_g") }
            val farmerDays = farmers.size.coerceAtLeast(1)
            fun sum(of: List<Map<String, String>>, column: String) = of.sumOf { it.num(column) }.toLong()
            CornSeason(
                season = season.lowercase(),
                buyOrders = sum(butchers, "corn_buy_orders").toInt(),
                buyOrderKg = sum(butchers, "corn_buy_order_kg"),
                contractsOffered = sum(butchers, "corn_contracts_offered").toInt(),
                contractKgOffered = sum(butchers, "corn_contract_kg_offered"),
                planted = sum(farmers, "corn_planted").toInt(),
                grown = sum(farmers, "corn_grown"),
                heldAvg = farmers.sumOf { it.num("corn_held") } / farmerDays,
                sellOrders = sum(farmers, "corn_sell_orders").toInt(),
                sellOrderKg = sum(farmers, "corn_sell_order_kg"),
                boardKg = sum(butchers, "corn_board_bought_kg"),
                boardPesos = sum(butchers, "corn_board_bought_pesos"),
                contractKg = sum(butchers, "corn_contract_in_kg"),
                contractPesos = sum(butchers, "corn_contract_in_pesos"),
                contractsSigned = sum(farmers, "corn_contracts_signed").toInt(),
                cornFed = sum(butchers, "corn_fed"),
                feedFedKg = butchers.sumOf { it.num("feed_fed_g") } / 1_000,
                stockDaysMedian = median(stockDays),
                feedClockMedian = median(fed.map { it.num("feed_clock") }),
                cornPriceMedian = median(fed.map { it.num("corn_price_at_feed") }),
                pricePassesPercent = if (fed.isEmpty()) {
                    null
                } else {
                    fed.count {
                        it.num("corn_price_at_feed") * (100 + fee) * 1_000 < it.num("corn_value_at_feed") * 100
                    } * 100.0 / fed.size
                },
                coveredPercent = if (stockDays.isEmpty()) {
                    null
                } else {
                    stockDays.count { it >= orderDays } * 100.0 /
                        stockDays.size
                },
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

    /**
     * Income in every event against its events-off twin (CTL-845): per event and role, the careful windows that lost
     * (net ≤ `minIncome`), how many of those the twin lost too (the role's rhythm, report only) and how many only the
     * event run lost (the event's harm, judged), how many only the twin lost (as many as "the event's harm" when the
     * two runs' rhythms just fall on other days), and the worst judged window with its twin's net over the same days.
     */
    private fun StringBuilder.appendEventWindows() {
        val spec = book.checks.firstOrNull { it.id == "event_income" } ?: return
        val band = Band(spec.band)
        val min = band.num("minIncome")
        val bySeed = runs.zip(on).map { (run, seed) ->
            run.seed to CheckRules.EventIncome.nets(seed, band).filter { it.twin != null }
        }
        val nets = bySeed.flatMap { it.second }
        if (nets.isEmpty()) return
        appendLine()
        appendLine("Event windows against the events-off twin (event + ${band.num("afterDays").toInt()} d, CTL-845)")
        table(
            listOf("Event and role", "Windows", "Losing", "Twin loses too", "Event's harm", "Only twin loses") +
                listOf("Worst harm", "Its twin"),
            nets.groupBy { it.what.lowercase() }.toSortedMap().map { (what, list) ->
                val losing = list.filter { it.income <= min }
                val harm = losing.filter { it.twin!! > min }
                val worst = harm.minByOrNull { it.income }
                listOf(
                    what,
                    "${list.size}",
                    "${losing.size}",
                    "${losing.size - harm.size}",
                    "${harm.size}",
                    "${list.count { it.income > min && it.twin!! <= min }}",
                    worst?.let { peso(it.income.toLong()) } ?: "-",
                    worst?.let { peso(it.twin!!.toLong()) } ?: "-",
                )
            },
        )
        val harmed = bySeed.flatMap { (seed, list) ->
            list.filter { it.income <= min && it.twin!! > min }.map { seed to it }
        }
        if (harmed.isNotEmpty()) {
            appendLine("  Windows only the event run lost (judged):")
            harmed.forEach { (seed, net) ->
                appendLine(
                    "  - seed $seed ${net.actor} ${net.what.lowercase()} days ${net.days.first}-${net.days.last}: " +
                        "${peso(net.income.toLong())} (twin ${peso(net.twin!!.toLong())})",
                )
            }
        }
        // Report only (CTL-845, a question for the PO): the twin read up to N days earlier or later.
        val tolerant = (1..PHASE_DAYS).joinToString { days ->
            val lowest = median(on.mapNotNull { CheckRules.EventIncome.lowest(it, band, days) })
            "±$days d " + (lowest?.let { if (it.isInfinite()) "none below the twin" else peso(it.toLong()) } ?: "n/a")
        }
        appendLine("  Lowest (median of seeds) with the twin's windows shifted up to N days, report only: $tolerant")
    }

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
                        window = if (days.size == window.count()) days.sumOf { it.stormWindowIncome() } else null,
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
        appendCornChain()
        appendLine()
        appendInputs()
        appendLine()
        appendSellPosts()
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
        appendEventWindows()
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
        appendStorms()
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

    /**
     * Storms on and off (CTL-837): each role's storm cost against the same seed with no storms ([stormCosts]), its
     * income a day by season both ways, and Bad luck read on the storms-off run at the storm run's landfall days
     * ([withLandfalls]): what the check reads where no storm hit.
     */
    private fun StringBuilder.appendStorms() {
        if (noStorms.isEmpty()) return
        appendLine()
        appendLine(
            "Storms on and off (CTL-837, Bad luck's measure): careful players' 7 days from each landfall less the " +
                "same days with no storms (same seed and seat), in good days (the storms-off run's mean of the 28 " +
                "days before); storms and super the mean per actor, median of actors and seeds; day 7 that day's " +
                "mean shortfall, median of seeds",
        )
        val recover = book.checks.firstOrNull { it.id == "bad_luck" }?.let { Band(it.band).num("recoverDays").toInt() }
            ?: STORM_WINDOW_DAYS
        table(
            listOf("Role", "Windows", "Storms", "Super", "Day 7"),
            stormCosts(on, noStorms, recover).map { cost ->
                listOf(
                    cost.role.lowercase(),
                    "${cost.windows}",
                    cost.storms?.let { fmt(it, 1) } ?: "n/a",
                    cost.superTyphoon?.let { fmt(it, 1) } ?: "n/a",
                    cost.lastDay?.let { fmt(it, 2) } ?: "n/a",
                )
            },
        )
        appendLine()
        appendLine("Operating income a day before upkeep by season, careful players, storms on / off (from year 2)")
        table(
            listOf("Role") + Season.entries.map { it.name.lowercase() },
            seasonIncome(on, noStorms).map { (role, bySeason) ->
                listOf(role.lowercase()) + Season.entries.map { season ->
                    val (stormy, calm) = bySeason[season] ?: return@map "n/a"
                    peso(Math.round(stormy)) + " / " + peso(Math.round(calm))
                }
            },
        )
        appendLine()
        appendLine("Bad luck with storms and with none at the same landfall days (no storm hit), per seed")
        listOf("storms:  " to on, "no storm:" to withLandfalls(noStorms, on)).forEach { (label, seeds) ->
            appendLine(
                "  bad_luck $label " + perSeed("bad_luck", seeds).joinToString(" | ") + " | median " +
                    median("bad_luck", seeds),
            )
        }
    }

    /**
     * Per role and good over the run, every seed (CTL-861): what vendors and butchers bought for their work through
     * each channel (`wholesale`, `feed`: the feed store, `board`, `contract`; [DayWatch.bought]), units and pesos.
     * Inputs from players is by value: [playersPesos] over [allPesos].
     */
    data class GoodInputs(
        val role: String,
        val good: String,
        val units: Map<String, Long>,
        val pesos: Map<String, Long>,
    ) {
        val allPesos: Long get() = pesos.values.sum()
        val playersPesos: Long get() = PLAYER_CHANNELS.sumOf { pesos[it] ?: 0L }
    }

    fun inputs(): List<GoodInputs> = runs.flatMap { it.recorder.goodTotals.entries }
        .groupBy({ it.key }, { it.value }).toSortedMap()
        .filterKeys { key -> INPUT_ROLES.any { key.startsWith("${it.name} ") } }
        .map { (key, totals) ->
            val bought = totals.flatMap { it.bought.entries }.groupBy({ it.key }, { it.value })
            GoodInputs(
                role = key.substringBefore(' ').lowercase(),
                good = key.substringAfter(' '),
                units = bought.mapValues { (_, list) -> list.sumOf { it.units } },
                pesos = bought.mapValues { (_, list) -> list.sumOf { it.pesos } },
            )
        }.filter { it.allPesos > 0 }

    /**
     * The buy offers of one role for one good over the run, every seed (CTL-861): made, renewals among them, kg a night
     * offered, the median price a unit, signed (in whole or part) and kg a night signed, come down with some of it
     * unsigned, taken down, still open at the end; and the farmers' reasons for those that came down
     * ([ContractDecline], as each farmer last saw the offer; "not seen" when none looked at it).
     */
    data class GoodOffers(
        val role: String,
        val good: String,
        val offers: Int,
        val renewals: Int,
        val kgOffered: Long,
        val price: Double?,
        val signed: Int,
        val kgSigned: Long,
        val expired: Int,
        val takenDown: Int,
        val open: Int,
        val reasons: Map<String, Int>,
    )

    fun offers(): List<GoodOffers> = runs.flatMap { it.world.offers.values }
        .groupBy { it.role.name.lowercase() to it.itemId }.toSortedMap(compareBy({ it.first }, { it.second }))
        .map { (key, list) ->
            val gone = list.filter { it.ended == OfferEnd.EXPIRED }
            GoodOffers(
                role = key.first,
                good = key.second,
                offers = list.size,
                renewals = list.count { it.toOne },
                kgOffered = list.sumOf { it.kgPerDay },
                price = median(list.map { it.price.toDouble() }),
                signed = list.count { it.signings > 0 },
                kgSigned = list.sumOf { it.signedKg },
                expired = gone.size,
                takenDown = list.count { it.ended == OfferEnd.TAKEN_DOWN },
                open = list.count { it.ended == null && it.signedKg < it.kgPerDay },
                reasons = gone.flatMap { offer -> offer.reasons.ifEmpty { listOf(null) } }
                    .groupingBy { it?.name?.lowercase() ?: "not seen" }.eachCount()
                    .entries.sortedByDescending { it.value }.associate { it.key to it.value },
            )
        }

    /** The inputs and buy offers tables (CTL-861). */
    private fun StringBuilder.appendInputs() {
        val inputs = inputs()
        val all = inputs.sumOf { it.allPesos }
        appendLine(
            "Inputs by good (CTL-861): what vendors and butchers bought for their work over the whole run, every " +
                "seed (units; pesos), from players (board, contract) by value, and each good's share of all the pesos",
        )
        table(
            listOf("Role", "Good") + CHANNELS.map { it.replaceFirstChar(Char::uppercase) } +
                listOf("Pesos", "From players", "Share of all"),
            inputs.sortedByDescending { it.allPesos }.map { row ->
                listOf(row.role, row.good) + CHANNELS.map { "${row.units[it] ?: 0}" } +
                    listOf(
                        peso(row.allPesos),
                        fmt(row.playersPesos * 100.0 / row.allPesos, 0) + "%",
                        if (all == 0L) "-" else fmt(row.allPesos * 100.0 / all, 1) + "%",
                    )
            },
        )
        if (all > 0) {
            appendLine("  From players in all: " + fmt(inputs.sumOf { it.playersPesos } * 100.0 / all, 1) + "%")
        }
        appendLine(
            "Buy offers (CTL-861), every seed: made (renewals to one seller), kg a night offered, median price, " +
                "signed in whole or part and kg a night signed, came down unsigned (with the farmers' reasons as " +
                "they last saw them), taken down, open at the end",
        )
        table(
            listOf("Role", "Good", "Offers", "Renewals", "Kg offered", "Price", "Signed", "Kg signed", "Came down") +
                listOf("Taken down", "Open", "Farmers' reasons"),
            offers().map {
                listOf(
                    it.role,
                    it.good,
                    "${it.offers}",
                    "${it.renewals}",
                    "${it.kgOffered}",
                    it.price?.let { p -> peso(Math.round(p)) } ?: "-",
                    "${it.signed}",
                    "${it.kgSigned}",
                    "${it.expired}",
                    "${it.takenDown}",
                    "${it.open}",
                    it.reasons.entries.joinToString { (why, n) -> "$why $n" }.ifEmpty { "-" },
                )
            },
        )
    }

    /** The board sell orders (CTL-882), every seed: by the poster's role and good, posted, units, fees, filled. */
    private fun StringBuilder.appendSellPosts() {
        appendLine(
            "Board sell orders (CTL-882), every seed: orders posted by role and good, units, listing fees, units " +
                "filled by other players",
        )
        val rows: Map<Pair<Role, String>, List<PostWatch>> = runs.flatMap { it.world.sellPosts.entries }
            .groupBy({ it.key }, { it.value })
            .toSortedMap(compareBy<Pair<Role, String>>({ it.first }, { it.second }))
        table(
            listOf("Role", "Good", "Orders", "Units", "Fees", "Filled", "Filled %"),
            rows.entries.map { entry ->
                val list = entry.value
                val units = list.sumOf { it.units }
                val filled = list.sumOf { it.filled }
                listOf(
                    entry.key.first.name.lowercase(),
                    entry.key.second,
                    "${list.sumOf { it.orders }}",
                    "$units",
                    peso(list.sumOf { it.fees }),
                    "$filled",
                    if (units == 0L) "-" else fmt(filled * 100.0 / units, 0) + "%",
                )
            },
        )
    }

    /** The feed corn chain's tables (CTL-807, [cornChain]), links 1–4, a row a season. */
    private fun StringBuilder.appendCornChain() {
        val chain = cornChain()
        val orderDays = runs.first().world.state.tunables.brainOrderDays
        fun perKg(pesos: Long, kg: Long) = if (kg == 0L) "-" else peso(Math.round(pesos.toDouble() / kg))
        appendLine("Feed corn chain (CTL-807), every seed pooled, a row a season")
        appendLine(
            "  1 and 4, butchers: corn buy orders and kg, corn contracts offered and kg a night; feed stock right " +
                "after feeding in days of need (median; share of feeding days with $orderDays days or more); " +
                "on feeding days the median clock, corn's board middle price then, and the share of days it passed " +
                "the corn test",
        )
        table(
            listOf("Season", "Buy orders", "Kg", "Contracts offered", "Kg a night", "Stock days", "≥ $orderDays d") +
                listOf("Fed at", "Corn price", "Price passes"),
            chain.map {
                listOf(
                    it.season,
                    "${it.buyOrders}",
                    "${it.buyOrderKg}",
                    "${it.contractsOffered}",
                    "${it.contractKgOffered}",
                    it.stockDaysMedian?.let { d -> fmt(d, 1) } ?: "-",
                    it.coveredPercent?.let { p -> fmt(p, 0) + "%" } ?: "-",
                    it.feedClockMedian?.let { m -> Clock(m.toInt()).toString() } ?: "-",
                    it.cornPriceMedian?.let { p -> peso(Math.round(p)) } ?: "-",
                    it.pricePassesPercent?.let { p -> fmt(p, 0) + "%" } ?: "-",
                )
            },
        )
        appendLine(
            "  2, farmers: corn plots planted, kg harvested, kg held on an average evening, corn sell orders and kg",
        )
        table(
            listOf("Season", "Plots planted", "Harvested", "Held", "Sell orders", "Kg"),
            chain.map {
                listOf(
                    it.season,
                    "${it.planted}",
                    "${it.grown}",
                    fmt(it.heldAvg, 1),
                    "${it.sellOrders}",
                    "${it.sellOrderKg}",
                )
            },
        )
        appendLine(
            "  3, trades: corn butchers got off the board and by contract (kg, a kg), contracts farmers signed; " +
                "the butchers' corn fed and feed fed (kg)",
        )
        table(
            listOf(
                "Season",
                "Board kg",
                "Board a kg",
                "Contract kg",
                "Contract a kg",
                "Signed",
                "Corn fed",
                "Feed fed",
            ),
            chain.map {
                listOf(
                    it.season,
                    "${it.boardKg}",
                    perKg(it.boardPesos, it.boardKg),
                    "${it.contractKg}",
                    perKg(it.contractPesos, it.contractKg),
                    "${it.contractsSigned}",
                    "${it.cornFed}",
                    fmt(it.feedFedKg, 0),
                )
            },
        )
    }

    companion object {
        const val IDLE_LIMIT_PERCENT = 5.0
        const val CORN_LIMIT_PERCENT = 5.0

        /** The roles whose purchases are inputs to their work (Inputs from players' buyers, CTL-521). */
        val INPUT_ROLES = listOf(Role.VENDOR, Role.BUTCHER)

        /** The channels inputs come through ([DayWatch.bought], CTL-861), and those that are other players. */
        val CHANNELS = listOf("wholesale", "feed", "board", "contract")
        val PLAYER_CHANNELS = listOf("board", "contract")

        /** The widest phase tolerance the event windows' report-only reading shows (CTL-845). */
        const val PHASE_DAYS = 3

        /** Bad luck's window (`recoverDays`) when checks.json has none. */
        const val STORM_WINDOW_DAYS = 7

        /** The storm odds a run with no storm uses: none in any season. */
        val NO_STORMS: JsonElement = JsonObject(emptyMap())

        /** [overrides] with no storm rolled in any season (CTL-837). */
        fun stormsOff(overrides: Map<String, JsonElement>) = overrides + ("stormTenthsPerSeason" to NO_STORMS)

        /** Each role's storm cost in [on] against the same seeds in [off] (no storms): Bad luck's measure. */
        fun stormCosts(on: List<SeedTables>, off: List<SeedTables>, recover: Int): List<CheckRules.BadLuck.RoleCost> =
            CheckRules.BadLuck.roleCosts(on.zip(off).map { (seed, twin) -> seed.withTwin(twin) }, recover)

        /** These tables with [twin] as their storms-off run. */
        private fun SeedTables.withTwin(twin: SeedTables?) =
            SeedTables(days, actors, town, goods, daily, milestones, events, prices, twin, eventTwin)

        /**
         * Per role, careful players' mean [stormWindowIncome] a day by season in [on] and in [off] (storms, none),
         * from year 2 (the first year is the start-up).
         */
        fun seasonIncome(on: List<SeedTables>, off: List<SeedTables>): Map<String, Map<Season, Pair<Double, Double>>> {
            fun means(seeds: List<SeedTables>) = seeds.flatMap { it.daily }
                .filter { it.careful && it.dayNumber > GameDate.DAYS_PER_YEAR }
                .groupBy { it.getValue("role") to seasonOf(it.dayNumber).second }
                .mapValues { (_, rows) -> rows.map { it.stormWindowIncome() }.average() }
            val stormy = means(on)
            val calm = means(off)
            return stormy.keys.groupBy({ it.first }, { it.second }).toSortedMap().mapValues { (role, seasons) ->
                seasons.sorted().associateWith { stormy.getValue(role to it) to (calm[role to it] ?: 0.0) }
            }
        }

        /**
         * [off]'s tables with each daily row's `landfall` taken from the same seed, actor and day in [on], and [off]
         * itself as the twin: Bad luck where no storm hit.
         */
        fun withLandfalls(off: List<SeedTables>, on: List<SeedTables>): List<SeedTables> =
            off.zip(on).map { (calm, stormy) ->
                val landfalls = stormy.daily.associate { (it.getValue("actor") to it.dayNumber) to it["landfall"] }
                SeedTables(
                    days = calm.days,
                    actors = calm.actors,
                    town = calm.town,
                    goods = calm.goods,
                    daily = calm.daily.map {
                        it + ("landfall" to landfalls[it.getValue("actor") to it.dayNumber].orEmpty())
                    },
                    milestones = calm.milestones,
                    events = calm.events,
                    prices = calm.prices,
                    twin = calm,
                )
            }

        private const val SUPER_TYPHOON = "SUPER_TYPHOON"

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

        /** Plays [scenario] four ways (the storms-off [twins] given or played) and returns its findings. */
        fun of(
            scenario: Scenario,
            seeds: Int,
            years: Int,
            overrides: Map<String, JsonElement>,
            book: CheckBook,
            runs: List<WorldRun> = runWorld(scenario, seeds, years, overrides = overrides),
            twins: List<WorldRun> = stormTwins(scenario, seeds, years, overrides),
            eventRuns: List<WorldRun> = eventTwins(scenario, seeds, years, overrides),
        ): Findings = Findings(
            runs = runs,
            eventsOff = eventRuns,
            boardOff = runWorld(scenario, seeds, years, overrides = boardOff(overrides)),
            book = book,
            stormsOff = twins,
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
            // Incidents Off and politics Clean, as in the worlds (CTL-956).
            val t = tunables.copy(brainPurchaseRule = false).withDrama(DramaKept())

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
