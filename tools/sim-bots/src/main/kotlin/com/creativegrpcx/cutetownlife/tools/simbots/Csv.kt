package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.FlowClass
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GoodDay
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.NewsKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.loanLeft
import com.creativegrpcx.cutetownlife.core.sim.netWorth
import com.creativegrpcx.cutetownlife.core.sim.owns
import com.creativegrpcx.cutetownlife.core.sim.sizeFactor
import com.creativegrpcx.cutetownlife.core.sim.xp
import java.io.File
import java.util.Locale

/** One CSV file's rows, the header first. Plain values: no locale formatting, `.` decimals. */
class CsvTable(val header: List<String>) {
    val rows = mutableListOf<List<String>>()

    fun add(values: List<Any>) {
        check(values.size == header.size) { "${values.size} values for ${header.size} columns" }
        rows += values.map { it.toString() }
    }

    companion object {
        /** A CSV file's [text] as written by [text] (`#` lines skipped, quoted values unquoted). */
        fun parse(text: String): CsvTable {
            val lines = text.lines().filter { it.isNotEmpty() && !it.startsWith("#") }
            return CsvTable(split(lines.first())).apply { lines.drop(1).forEach { rows += split(it) } }
        }

        private fun split(line: String): List<String> {
            val values = mutableListOf<String>()
            val value = StringBuilder()
            var quoted = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                when {
                    quoted && c == '"' && line.getOrNull(i + 1) == '"' -> value.append('"').also { i++ }
                    c == '"' -> quoted = !quoted
                    c == ',' && !quoted -> values += value.toString().also { value.clear() }
                    else -> value.append(c)
                }
                i++
            }
            return values + value.toString()
        }
    }

    /** Every row's value in the column [name]. */
    fun column(name: String): List<String> {
        val index = header.indexOf(name)
        require(index >= 0) { "no column '$name'" }
        return rows.map { it[index] }
    }

    /** The rows as column name → value. */
    fun records(): List<Map<String, String>> = rows.map { header.zip(it).toMap() }

    /**
     * The file's text: UTF-8, comma-separated, `\n` line ends; a value with a comma or a quote is quoted. Each of
     * [comments] comes first as a `# ` line (readers skip them with `comment='#'`).
     */
    fun text(comments: List<String> = emptyList()): String = comments.joinToString("") { "# $it\n" } +
        (listOf(header) + rows).joinToString("") { row -> row.joinToString(",") { quoted(it) } + "\n" }

    private fun quoted(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' }) "\"" + value.replace("\"", "\"\"") + "\"" else value
}

/**
 * Watches one world run and keeps its CSV rows: `actors.csv` and `town.csv` once a season, `goods.csv` per good a
 * season, `days.csv` per actor a day and `prices.csv` per good a day (both kept for the checks; written only when
 * [daily]), `milestones.csv` per milestone and `events.csv` per economy event that ended (CTL-406). [begin] sees the world on day 1, [afterNight] after every night; a season's rows are written on the
 * next season's first morning, from the players' `lastSeasonFlows`. `inputs_held` is what an actor's held inputs were
 * paid ([World.heldInputs], CTL-515; a vendor's stock too, CTL-842) and `inputs_kept` its change over the day (days.csv) or season (actors.csv).
 * actors.csv's mining columns (CTL-704): `miner` (the sub-role), the hours and money of its mining actions
 * ([DayWatch]), its trips, injuries and good mining days lost to them. `quarry_pass` (actors.csv and days.csv) is what
 * the quarry pass cost (money out), which operating income leaves out as an asset. `plot_rent` (days.csv, CTL-829) is the
 * plot rent charged that night (money out, a season's first night only; also in `flow_rent`). `stock_spoiled`
 * (days.csv, CTL-848) is what a vendor's stock that spoiled that night cost ([World.stockSpoiled]). actors.csv's
 * `working_hours` (CTL-852) is the season's working days: each day's clock from the first action to bed, waiting
 * included, sleep and the time after passing out not ([DayWatch.workingMinutes]); `shift_hours` the clock time of its
 * side-job shifts.
 */
class Recorder(private val scenario: String, private val seed: Int, val daily: Boolean) {
    val actors = CsvTable(ACTORS_HEADER)
    val town = CsvTable(TOWN_HEADER)
    val goods = CsvTable(GOODS_HEADER)
    val days = CsvTable(DAYS_HEADER)
    val milestones = CsvTable(MILESTONES_HEADER)
    val events = CsvTable(EVENTS_HEADER)
    val prices = CsvTable(PRICES_HEADER)

    private val activeMinutes = mutableMapOf<String, Int>()

    /** Each actor's working day (first action to bed) and side-job shift minutes over the season (CTL-852). */
    private val workingMinutes = mutableMapOf<String, Int>()
    private val shiftMinutes = mutableMapOf<String, Int>()

    /** Mining over the season per actor (CTL-704), from the [DayWatch]es; [lostDays] runs across seasons. */
    private val mining = mutableMapOf<String, MiningSeason>()
    private val lostDays = mutableMapOf<String, LostMiningDays>()

    /** One actor's mining in a season: minutes and money of its mining actions, trips, injuries, days lost. */
    private class MiningSeason {
        var minutes = 0
        var pesos = 0L
        var trips = 0
        var injuries = 0
        var daysLost = 0
        var pass = 0L
    }
    private val contractSales = mutableMapOf<String, Long>()
    private val milestonesSeason = mutableMapOf<String, Int>()
    private val goodsSeason = mutableMapOf<String, GoodSeason>()
    private val startNetWorth = mutableMapOf<String, Long>()
    private val levels = mutableMapOf<String, Map<Skill, Int>>()
    private val startPlots = mutableMapOf<String, Int>()
    private val upgrades = mutableMapOf<String, Set<String>>()
    private val logged = mutableMapOf<String, Int>()

    /** What each actor's held inputs were paid (CTL-515) on the last morning recorded, and on the season's first. */
    private val inputsHeld = mutableMapOf<String, Long>()
    private val stockSpoiled = mutableMapOf<String, Long>()
    private val inputsSeasonStart = mutableMapOf<String, Long>()

    /**
     * Per role and good over the run (CTL-409): what that role grew, sold at its stalls and bought off the board; and
     * (CTL-861) bought for its work, by channel.
     */
    val goodTotals = sortedMapOf<String, GoodTotals>()

    private fun goodTotals(role: String, itemId: String): GoodTotals = goodTotals.getOrPut("$role $itemId") {
        GoodTotals()
    }

    /** One role's units of one good over a run. */
    class GoodTotals {
        var grown = 0L
        var stallSold = 0L
        var boardBought = 0L

        /** What the role bought for its work, by channel (CTL-861, [DayWatch.bought]): units and pesos. */
        val bought = sortedMapOf<String, Bought>()
    }

    /** The storm landing on the morning of the next day played, from the last night's summary. */
    private var landfall: StormStrength? = null

    /** The world on day 1, before anyone acts: each actor's starting net worth and levels. */
    fun begin(world: World) {
        world.seats.filter(world::joined).forEach { actor ->
            started(actor, world.state.netWorth(actor.playerId), world)
        }
    }

    /** Where [actor]'s numbers start: on day 1, or on the morning a late joiner joined ([World.joinedNetWorth]). */
    private fun started(actor: Actor, netWorth: Long, world: World) {
        startNetWorth[actor.playerId] = netWorth
        levels[actor.playerId] = world.state.player(actor.playerId).levels().mapValues { 1 }
        startPlots[actor.playerId] = world.state.player(actor.playerId).plots.size
        upgrades[actor.playerId] = emptySet()
        logged[actor.playerId] = 0
    }

    fun afterNight(world: World) {
        val state = world.state
        val night = checkNotNull(state.lastNight)
        val date = night.night
        val where = listOf(scenario, seed)
        world.seats.filter(world::joined).forEach { actor ->
            val id = actor.playerId
            if (id !in startNetWorth) started(actor, world.joinedNetWorth.getValue(id), world)
            val day = night.players.first { it.playerId == id }
            val player = state.player(id)
            activeMinutes.merge(id, day.activeMinutes, Int::plus)
            contractSales.merge(id, day.contractSales, Long::plus)
            reachedMilestones(actor, player, date)
            boughtUpgrades(actor, player, date)
            val log = actor.bot.log
            val actions = log.subList(logged.getValue(id), log.size).count { it.action != Action.Sleep }
            logged[id] = log.size
            val netWorth = state.netWorth(id)
            val evening = world.evening?.players?.firstOrNull { it.id == id }
            val watch = world.takeDayWatch(id)
            noteMining(id, watch)
            workingMinutes.merge(id, watch.workingMinutes, Int::plus)
            shiftMinutes.merge(id, watch.shiftMinutes, Int::plus)
            // Rent paid for a stall with nothing on it (CTL-409): the stall as it stood when the night began.
            val idleStall = evening?.stall?.listings?.isEmpty() == true && state.tunables.stallRent > 0
            // Plot rent (CTL-829): charged per leased plot on a season's first night, a bill due on a known night.
            val plots = (evening ?: player).plots.size
            val plotRent = if (date.dayOfSeason == 1) -state.tunables.plotRentPerSeason * plots else 0L
            val held = world.heldInputs(id)
            val kept = held - (inputsHeld[id] ?: 0)
            inputsHeld[id] = held
            val spoiledStock = world.stockSpoiled(id) - (stockSpoiled[id] ?: 0)
            stockSpoiled[id] = world.stockSpoiled(id)
            days.add(
                where + listOf(date.day, year(date), date.season.name) + actor.columns() +
                    listOf(player.cash, player.savings, player.loanLeft, player.debt, day.flows.values.sum()) +
                    listOf(day.activeMinutes, netWorth, netWorth - startNetWorth.getValue(id)) +
                    listOf(day.flows.filterKeys { !it.isLoanPrincipal }.values.sum(), actions, landfall?.name ?: "") +
                    listOf(if (idleStall) 1 else 0, if ((evening?.feedGrams ?: 0) > 0) 1 else 0, watch.cornIn) +
                    listOf(watch.cornFed, watch.cornFeedings, day.spoiled[ItemIds.CORN] ?: 0, held, kept) +
                    listOf(watch.quarryPass, plotRent, spoiledStock) + watch.corn.columns() +
                    MoneyFlow.entries.map { day.flows[it] ?: 0 },
            )
            val role = actor.spec.role.name
            watch.grown.forEach { (itemId, units) -> goodTotals(role, itemId).grown += units }
            watch.boardBought.forEach { (itemId, units) -> goodTotals(role, itemId).boardBought += units }
            watch.bought.forEach { (key, b) ->
                val total = goodTotals(role, key.substringAfter(' ')).bought.getOrPut(key.substringBefore(' ')) {
                    Bought()
                }
                total.units += b.units
                total.pesos += b.pesos
            }
            day.sales.forEach { sale -> goodTotals(role, sale.itemId).stallSold += sale.sold }
        }
        landfall = night.landfall?.strength
        night.goods.forEach { good -> goodsSeason.getOrPut(good.itemId) { GoodSeason() }.add(good) }
        night.goods.forEach { good ->
            val toBase = good.price / Catalog.item(good.itemId).basePrice
            prices.add(where + listOf(date.day, good.itemId, decimal(toBase, 3)))
        }
        night.news.filter { it.what == NewsKind.ENDS }.forEach { (event, _) ->
            events.add(
                where + listOf(
                    event.kind.name,
                    event.startDay,
                    event.endDay,
                    event.strength,
                    event.itemId.orEmpty(),
                    event.affected.orEmpty().joinToString(" "),
                ),
            )
        }
        if (state.date.dayOfSeason == 1) closeSeason(world, date)
    }

    /** Adds [id]'s day of mining (CTL-704) to its season. */
    private fun noteMining(id: String, watch: DayWatch) {
        val season = mining.getOrPut(id) { MiningSeason() }
        season.minutes += watch.miningMinutes
        season.pesos += watch.miningPesos
        season.trips += watch.miningTrips
        season.injuries += watch.miningInjuries
        season.daysLost += lostDays.getOrPut(id) { LostMiningDays() }.day(watch.miningTrips, watch.miningInjuries)
        season.pass += watch.quarryPass
    }

    /** Logs each skill level [player] reached since the last check, and what each level unlocks. */
    private fun reachedMilestones(actor: Actor, player: Player, date: GameDate) {
        val t = actor.bot.state.tunables
        val before = levels.getValue(actor.playerId)
        val now = player.levels()
        Skill.entries.forEach { skill ->
            ((before.getValue(skill) + 1)..now.getValue(skill)).forEach { level ->
                milestone(actor, date, KIND_SKILL_LEVEL, "${skill.name.lowercase()} $level")
                if (skill == Skill.FARMING) {
                    Catalog.crops.filter { it.crop!!.farmingLevel == level }
                        .forEach { milestone(actor, date, KIND_UNLOCK, "crop ${it.id}") }
                }
                if (skill == Skill.LIVESTOCK && level == t.livestock.pigletLivestockLevel) {
                    milestone(actor, date, KIND_UNLOCK, "animal piglet")
                }
            }
        }
        levels[actor.playerId] = now
    }

    /** Logs each upgrade [player] bought since the last check: a leased plot, the stall display, the ice box. */
    private fun boughtUpgrades(actor: Actor, player: Player, date: GameDate) {
        val owned = player.upgradesBought(startPlots.getValue(actor.playerId))
        // By name, not by count: a plot leased after an upgrade comes first in the list.
        val before = upgrades.getValue(actor.playerId)
        (owned - before).forEach { milestone(actor, date, KIND_UPGRADE, it) }
        upgrades[actor.playerId] = owned.toSet()
    }

    private fun milestone(actor: Actor, date: GameDate, kind: String, what: String) {
        milestones.add(listOf(scenario, seed, date.day, actor.playerId, kind, what))
        milestonesSeason.merge(actor.playerId, 1, Int::plus)
    }

    private fun closeSeason(world: World, lastDay: GameDate) {
        val state = world.state
        val season = listOf(scenario, seed, year(lastDay), lastDay.season.name)
        world.seats.filter(world::joined).forEach { actor ->
            val player = state.player(actor.playerId)
            val flows = player.lastSeasonFlows
            val income = flows.filterKeys { !it.isLoanPrincipal }.values.sum()
            val minutes = activeMinutes.getValue(actor.playerId)
            val netWorth = state.netWorth(actor.playerId)
            val coreXp = Balance.CORE_SKILL[actor.spec.role]?.let { player.xp(it) } ?: 0
            val held = inputsHeld[actor.playerId] ?: 0
            val mined = mining[actor.playerId] ?: MiningSeason()
            actors.add(
                season + actor.columns() +
                    listOf(player.cash, player.savings, player.loanLeft, player.debt, netWorth) +
                    listOf(netWorth - startNetWorth.getValue(actor.playerId), income) +
                    listOf(decimal(minutes / 60.0), if (minutes == 0) "" else decimal(income * 60.0 / minutes)) +
                    listOf(upgrades.getValue(actor.playerId).size) + Skill.entries.map { player.level(it) } +
                    listOf(milestonesSeason[actor.playerId] ?: 0, coreXp, contractSales[actor.playerId] ?: 0) +
                    listOf(held - (inputsSeasonStart[actor.playerId] ?: 0)) +
                    listOf(if (actor.spec.miner) 1 else 0, decimal(mined.minutes / 60.0), mined.pesos) +
                    listOf(mined.trips, mined.injuries, mined.daysLost, mined.pass) +
                    listOf(hours(workingMinutes[actor.playerId]), hours(shiftMinutes[actor.playerId])) +
                    MoneyFlow.entries.map { flows[it] ?: 0 },
            )
            inputsSeasonStart[actor.playerId] = held
        }
        val flows = MoneyFlow.entries.associateWith { kind -> state.players.sumOf { it.lastSeasonFlows[kind] ?: 0 } }
        fun total(flowClass: FlowClass) = flows.filterKeys { it.flowClass == flowClass }.values.sum()
        town.add(
            season + listOf(moneySupply(state), state.players.sumOf { it.debt }) +
                listOf(state.population, decimal(state.sizeFactor), state.prosperity, state.wageIndexPermille) +
                listOf(total(FlowClass.FAUCET), -total(FlowClass.SINK), total(FlowClass.TRANSFER)) +
                MoneyFlow.entries.map { flows.getValue(it) },
        )
        goodsSeason.toSortedMap().forEach { (itemId, good) ->
            val sold = good.sold + good.npcSold
            val base = Catalog.item(itemId).basePrice
            goods.add(
                season + listOf(itemId, good.demand, good.listed, good.sold, good.npcBrought, good.npcSold) +
                    listOf(
                        if (sold == 0L) "" else decimal((good.income + good.npcIncome).toDouble() / sold / base, 3),
                        if (sold == 0L) "" else decimal(good.npcSold.toDouble() / sold, 3),
                    ),
            )
        }
        activeMinutes.clear()
        workingMinutes.clear()
        shiftMinutes.clear()
        mining.clear()
        contractSales.clear()
        milestonesSeason.clear()
        goodsSeason.clear()
    }

    private fun hours(minutes: Int?): String = decimal((minutes ?: 0) / 60.0)

    private fun Actor.columns(): List<Any> =
        listOf(playerId, spec.kind.name, spec.role.name, spec.style.name, spec.difficulty?.name ?: "")

    private fun Player.levels(): Map<Skill, Int> = Skill.entries.associateWith { level(it) }

    /** The actors.csv rows of player [playerId], one per season, as column name → value. */
    fun actorRows(playerId: String): List<Map<String, String>> = actors.records().filter { it["actor"] == playerId }

    /** One good's stall market summed over a season. */
    private class GoodSeason {
        var demand = 0L
        var listed = 0L
        var sold = 0L
        var income = 0L
        var npcBrought = 0L
        var npcSold = 0L
        var npcIncome = 0L

        fun add(day: GoodDay) {
            demand += day.demand
            listed += day.listed
            sold += day.sold
            income += day.income
            npcBrought += day.npcBrought
            npcSold += day.npcSold
            npcIncome += day.npcIncome
        }
    }

    companion object {
        const val KIND_SKILL_LEVEL = "SKILL_LEVEL"
        const val KIND_UNLOCK = "UNLOCK"
        const val KIND_UPGRADE = "UPGRADE"

        private val WHO = listOf("actor", "kind", "role", "style", "difficulty")

        /** One column per [MoneyFlow], in its order. */
        val FLOW_COLUMNS = MoneyFlow.entries.map { "flow_" + it.name.lowercase() }

        val ACTORS_HEADER = listOf("scenario", "seed", "year", "season") + WHO +
            listOf("cash", "savings", "loans", "debt", "net_worth", "gained_net_worth", "income", "active_hours") +
            listOf("income_per_hour", "upgrades_bought") + Skill.entries.map { "level_" + it.name.lowercase() } +
            listOf("milestones", "core_xp", "contract_sales", "inputs_kept") +
            listOf("miner", "mining_hours", "mining_income", "mining_trips", "mining_injuries", "mining_days_lost") +
            listOf("quarry_pass", "working_hours", "shift_hours") +
            FLOW_COLUMNS

        val TOWN_HEADER = listOf("scenario", "seed", "year", "season", "money_supply", "debt") +
            listOf("population", "size_factor", "prosperity", "wage_index") +
            listOf("faucets", "sinks", "transfers") + FLOW_COLUMNS

        val GOODS_HEADER = listOf(
            "scenario", "seed", "year", "season", "good", "demand", "players_listed", "players_sold", "npc_brought",
            "npc_sold", "avg_price_to_base", "npc_share_sold",
        )

        /** days.csv's feed corn chain (CTL-807, [CornWatch]), in [CornWatch.columns]' order. */
        val CORN_CHAIN_COLUMNS = listOf(
            "corn_buy_orders", "corn_buy_order_kg", "corn_sell_orders", "corn_sell_order_kg", "corn_contracts_offered",
            "corn_contract_kg_offered", "corn_contracts_signed", "corn_planted", "corn_grown", "corn_board_bought_kg",
            "corn_board_bought_pesos", "corn_board_sold_kg", "corn_contract_in_kg", "corn_contract_in_pesos",
            "corn_contract_out_kg", "feed_fed_g", "feed_need_g", "feed_stock_g", "corn_held",
            "feed_clock", "corn_price_at_feed", "corn_value_at_feed",
        )

        val DAYS_HEADER = listOf("scenario", "seed", "day", "year", "season") + WHO +
            listOf("cash", "savings", "loans", "debt", "net_flow", "active_minutes", "net_worth", "gained_net_worth") +
            listOf("income", "actions", "landfall") +
            listOf("idle_stall", "feed_held", "corn_in", "corn_fed", "corn_feedings", "corn_spoiled") +
            listOf("inputs_held", "inputs_kept", "quarry_pass", "plot_rent", "stock_spoiled") + CORN_CHAIN_COLUMNS +
            FLOW_COLUMNS

        val MILESTONES_HEADER = listOf("scenario", "seed", "day", "actor", "kind", "what")

        val EVENTS_HEADER = listOf("scenario", "seed", "kind", "start_day", "end_day", "strength", "item", "affected")

        val PRICES_HEADER = listOf("scenario", "seed", "day", "good", "price_to_base")

        fun year(date: GameDate): Int = (date.day - 1) / GameDate.DAYS_PER_YEAR + 1

        fun decimal(value: Double, places: Int = 2): String = String.format(Locale.ROOT, "%.${places}f", value)

        /**
         * The town's money supply (Design Review M8): every actor's cash and savings, and what the marketplace board
         * holds for their buy orders.
         */
        fun moneySupply(state: GameState): Long = state.players.sumOf { it.cash + it.savings + it.boardCash }
    }
}

private fun GameState.player(id: String): Player = players.first { it.id == id }

/**
 * Good mining days one actor lost to injuries (CTL-704, Design Review M12), day by day: the day of an injury, then each
 * day after it without a trip to the quarry, until the next trip.
 */
internal class LostMiningDays {
    private var off = false

    /** A day with [trips] to the quarry and [injuries]: the mining days it lost (0 or 1). */
    fun day(trips: Int, injuries: Int): Int = when {
        injuries > 0 -> 1.also { off = true }
        !off -> 0
        trips > 0 -> 0.also { off = false }
        else -> 1
    }
}

/** The files written only with `--daily`. */
private val DAILY_FILES = setOf("days.csv", "prices.csv")

/** Where a scenario's CSVs go: `build/sim/<scenario>/` in the module. */
fun simOutputDir(scenario: String): File = File("build/sim/$scenario")

/**
 * Writes a scenario's runs (every seed in one file) to [dir]; `days.csv` only when the run was [Recorder.daily]. Each file starts
 * with the overrides used (`# overrides: {...}`). The files written.
 */
fun writeCsvs(runs: List<WorldRun>, dir: File): List<File> {
    val comments = listOf("overrides: " + overridesLine(runs.first().overrides))
    dir.mkdirs()
    val tables = listOf(
        "actors.csv" to runs.map { it.recorder.actors },
        "town.csv" to runs.map { it.recorder.town },
        "goods.csv" to runs.map { it.recorder.goods },
        "milestones.csv" to runs.map { it.recorder.milestones },
        "events.csv" to runs.map { it.recorder.events },
        "days.csv" to runs.map { it.recorder.days },
        "prices.csv" to runs.map { it.recorder.prices },
    )
    return tables.mapNotNull { (name, perSeed) ->
        val merged = CsvTable(perSeed.first().header).apply { perSeed.forEach { rows += it.rows } }
        if (name in DAILY_FILES && !runs.first().recorder.daily) {
            File(dir, name).delete()
            return@mapNotNull null
        }
        File(dir, name).apply { writeText(merged.text(comments)) }
    }
}

/**
 * What this player has bought so far, in a fixed order: plots leased beyond the [startPlots] they began with, then
 * each Hardware Store upgrade they own (`actors.csv` counts them as `upgrades_bought`; each is an UPGRADE milestone).
 */
internal fun Player.upgradesBought(startPlots: Int): List<String> =
    List((plots.size - startPlots).coerceAtLeast(0)) { "plot ${it + 1}" } +
        Upgrade.entries.filter { owns(it) }.map { it.name.lowercase() }
