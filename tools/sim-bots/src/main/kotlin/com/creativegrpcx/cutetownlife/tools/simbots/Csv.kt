package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GoodDay
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.loanLeft
import java.io.File
import java.util.Locale

/** One CSV file's rows, the header first. Plain values: no locale formatting, `.` decimals. */
class CsvTable(val header: List<String>) {
    val rows = mutableListOf<List<String>>()

    fun add(values: List<Any>) {
        check(values.size == header.size) { "${values.size} values for ${header.size} columns" }
        rows += values.map { it.toString() }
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
 * season, and `days.csv` per actor a day when [daily]. Called after every night ([afterNight]); a season's rows are
 * written on the next season's first morning, from the players' `lastSeasonFlows`.
 */
class Recorder(private val scenario: String, private val seed: Int, private val daily: Boolean) {
    val actors = CsvTable(ACTORS_HEADER)
    val town = CsvTable(TOWN_HEADER)
    val goods = CsvTable(GOODS_HEADER)
    val days = CsvTable(DAYS_HEADER)

    private val activeMinutes = mutableMapOf<String, Int>()
    private val upgradesSpent = mutableMapOf<String, Long>()
    private val goodsSeason = mutableMapOf<String, GoodSeason>()

    fun afterNight(world: World) {
        val state = world.state
        val night = checkNotNull(state.lastNight)
        val where = listOf(scenario, seed)
        world.seats.forEach { actor ->
            val day = night.players.first { it.playerId == actor.playerId }
            activeMinutes.merge(actor.playerId, day.activeMinutes, Int::plus)
            upgradesSpent.merge(actor.playerId, -(day.flows[MoneyFlow.UPGRADES] ?: 0), Long::plus)
            if (daily) {
                val player = state.player(actor.playerId)
                days.add(
                    where + listOf(night.night.day, year(night.night), night.night.season.name) + actor.columns() +
                        listOf(player.cash, player.savings, player.loanLeft, player.debt, day.flows.values.sum()) +
                        listOf(day.activeMinutes) + MoneyFlow.entries.map { day.flows[it] ?: 0 },
                )
            }
        }
        night.goods.forEach { good -> goodsSeason.getOrPut(good.itemId) { GoodSeason() }.add(good) }
        if (state.date.dayOfSeason == 1) closeSeason(world, night.night)
    }

    private fun closeSeason(world: World, lastDay: GameDate) {
        val state = world.state
        val season = listOf(scenario, seed, year(lastDay), lastDay.season.name)
        world.seats.forEach { actor ->
            val player = state.player(actor.playerId)
            val flows = player.lastSeasonFlows
            val income = flows.filterKeys { !it.isLoanPrincipal }.values.sum()
            val minutes = activeMinutes.getValue(actor.playerId)
            val upgrades = upgradesSpent.getValue(actor.playerId)
            val netWorth = player.cash + player.savings - player.loanLeft - player.debt + upgrades
            actors.add(
                season + actor.columns() +
                    listOf(player.cash, player.savings, player.loanLeft, player.debt, netWorth, income) +
                    listOf(decimal(minutes / 60.0), if (minutes == 0) "" else decimal(income * 60.0 / minutes)) +
                    listOf(UPGRADES_BOUGHT) + Skill.entries.map { player.level(it) },
            )
        }
        val supply = state.players.sumOf { it.cash + it.savings - it.loanLeft }
        town.add(
            season + listOf(supply) +
                MoneyFlow.entries.map { kind -> state.players.sumOf { it.lastSeasonFlows[kind] ?: 0 } },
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
        goodsSeason.clear()
    }

    private fun Actor.columns(): List<Any> = listOf(playerId, spec.kind.name, spec.role.name, spec.style.name)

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
        /** No upgrade can be bought yet; CTL-310 and CTL-311 add them and count them here. */
        private const val UPGRADES_BOUGHT = 0

        private val WHO = listOf("actor", "kind", "role", "style")

        /** One column per [MoneyFlow], in its order. */
        val FLOW_COLUMNS = MoneyFlow.entries.map { "flow_" + it.name.lowercase() }

        val ACTORS_HEADER = listOf("scenario", "seed", "year", "season") + WHO +
            listOf("cash", "savings", "loans", "debt", "net_worth", "income", "active_hours", "income_per_hour") +
            listOf("upgrades_bought") + Skill.entries.map { "level_" + it.name.lowercase() }

        val TOWN_HEADER = listOf("scenario", "seed", "year", "season", "money_supply") + FLOW_COLUMNS

        val GOODS_HEADER = listOf(
            "scenario", "seed", "year", "season", "good", "demand", "players_listed", "players_sold", "npc_brought",
            "npc_sold", "avg_price_to_base", "npc_share_sold",
        )

        val DAYS_HEADER = listOf("scenario", "seed", "day", "year", "season") + WHO +
            listOf("cash", "savings", "loans", "debt", "net_flow", "active_minutes") + FLOW_COLUMNS

        fun year(date: GameDate): Int = (date.day - 1) / GameDate.DAYS_PER_YEAR + 1

        fun decimal(value: Double, places: Int = 2): String = String.format(Locale.ROOT, "%.${places}f", value)
    }
}

private fun GameState.player(id: String): Player = players.first { it.id == id }

/** Where a scenario's CSVs go: `build/sim/<scenario>/` in the module. */
fun simOutputDir(scenario: String): File = File("build/sim/$scenario")

/**
 * Writes a scenario's runs (every seed in one file) to [dir]; `days.csv` only when it has rows. Each file starts
 * with the overrides used (`# overrides: {...}`). The files written.
 */
fun writeCsvs(runs: List<WorldRun>, dir: File): List<File> {
    val comments = listOf("overrides: " + overridesLine(runs.first().overrides))
    dir.mkdirs()
    val tables = listOf(
        "actors.csv" to runs.map { it.recorder.actors },
        "town.csv" to runs.map { it.recorder.town },
        "goods.csv" to runs.map { it.recorder.goods },
        "days.csv" to runs.map { it.recorder.days },
    )
    return tables.mapNotNull { (name, perSeed) ->
        val merged = CsvTable(perSeed.first().header).apply { perSeed.forEach { rows += it.rows } }
        if (name == "days.csv" && merged.rows.isEmpty()) {
            File(dir, name).delete()
            return@mapNotNull null
        }
        File(dir, name).apply { writeText(merged.text(comments)) }
    }
}
