package com.creativegrpcx.cutetownlife.tools.simbots

/** A bot's day-1 and day-30 targets from the design doc (Balancing), in pesos of net cash change that day. */
data class Target(val day1: LongRange, val day30: LongRange)

/** One bot on one seed, summed up for the report. */
data class BotRun(val bot: String, val seed: Int, val days: List<DayReport>, val rejections: Int) {
    val day1Net: Long get() = days.first().net
    val day30Net: Long get() = days[29].net
    val cashDay30: Long get() = days[29].cashAfter
    val lowestCash: Long get() = days.minOf { it.cashAfter }

    /** Context for lumpy incomes (a farmer only earns on harvest days): the average net of days 24–30. */
    val lastWeekAverage: Long get() = days.subList(23, 30).map { it.net }.average().toLong()
}

val TARGETS: Map<String, Target> = mapOf(
    "Farmer" to Target(day1 = 300L..500L, day30 = 1_800L..2_500L),
    "Vendor" to Target(day1 = 400L..700L, day30 = 2_000L..2_800L),
)

val SEEDS: List<Int> = listOf(1, 2, 3, 4, 5)

const val REPORT_DAYS = 30

/** Plays every bot on every seed for [REPORT_DAYS] days. */
fun runAll(): List<BotRun> = SEEDS.flatMap { seed ->
    listOf(FarmerBot(seed), VendorBot(seed)).map { bot ->
        BotRun(bot.name, seed, bot.play(REPORT_DAYS), bot.rejections.size)
    }
}

/** The report as text: one row per bot and seed, the target ranges, and flags for misses and negative cash. */
fun report(runs: List<BotRun>): String = buildString {
    appendLine(
        "Balance report: day-1 and day-30 net (cash change that day, night included) vs the design doc's targets",
    )
    appendLine("Sprint 1 reports only; it doesn't fail the build. 'miss' = outside the target range.")
    appendLine()
    val header = listOf(
        "Bot",
        "Seed",
        "Day 1 net",
        "Target",
        "",
        "Day 30 net",
        "Target",
        "",
        "Avg/day d24-30",
        "Cash day 30",
        "Lowest cash",
    )
    val rows = runs.map { run ->
        val target = TARGETS.getValue(run.bot)
        listOf(
            run.bot,
            run.seed.toString(),
            peso(run.day1Net),
            range(target.day1),
            if (run.day1Net in target.day1) "ok" else "miss",
            peso(run.day30Net),
            range(target.day30),
            if (run.day30Net in target.day30) "ok" else "miss",
            peso(run.lastWeekAverage),
            peso(run.cashDay30),
            peso(run.lowestCash) + if (run.lowestCash < 0) "  NEGATIVE" else "",
        )
    }
    val widths = header.indices.map { col -> (rows.map { it[col] } + header[col]).maxOf { it.length } }
    fun line(cells: List<String>) = cells.mapIndexed { i, cell -> cell.padEnd(widths[i]) }.joinToString("  ").trimEnd()
    appendLine(line(header))
    appendLine(widths.joinToString("  ") { "-".repeat(it) })
    rows.forEach { appendLine(line(it)) }
    appendLine()
    runs.groupBy { it.bot }.forEach { (bot, ofBot) ->
        val day1 = ofBot.map { it.day1Net }.average().toLong()
        val day30 = ofBot.map { it.day30Net }.average().toLong()
        val week = ofBot.map { it.lastWeekAverage }.average().toLong()
        appendLine("$bot average: day 1 ${peso(day1)}, day 30 ${peso(day30)}, days 24-30 ${peso(week)} a day")
    }
    val negative = runs.filter { it.lowestCash < 0 }
    if (negative.isNotEmpty()) {
        appendLine()
        appendLine(
            "Negative cash (rent can take cash below zero; debt or ending the lease is an open PO question): " +
                negative.joinToString { "${it.bot} seed ${it.seed}" },
        )
    }
    val rejected = runs.filter { it.rejections > 0 }
    if (rejected.isNotEmpty()) {
        appendLine()
        appendLine(
            "Refused actions (a bot bug): " + rejected.joinToString {
                "${it.bot} seed ${it.seed}: ${it.rejections}"
            },
        )
    }
}

private fun peso(amount: Long): String = (if (amount < 0) "-P" else "P") + "%,d".format(kotlin.math.abs(amount))

private fun range(range: LongRange): String = "${peso(range.first)}–${peso(range.last)}"

/** Prints the balance report. CI runs it on PRs into main (`./gradlew :tools:sim-bots:run`). */
fun main() {
    print(report(runAll()))
}
