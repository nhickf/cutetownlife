package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState

/** Prints one season of the farmer bot. Later this becomes the full balance report against the doc's targets. */
fun main(args: Array<String>) {
    val seed = args.firstOrNull()?.toIntOrNull() ?: DEFAULT_SEED
    val reports = FarmerBot(seed).play(days = GameDate.DAYS_PER_SEASON)
    println("Farmer bot, seed $seed, one season")
    reports.forEach { day ->
        val price = "%.2f".format(day.pricePerKg)
        println(
            "${day.date.season} ${day.date.dayOfSeason}: sold ${day.soldKg} kg at P$price/kg, cash P${day.cashAfter}",
        )
    }
    val earned = reports.last().cashAfter - GameState.STARTING_CASH
    println("Earned P$earned over ${reports.size} days")
}

private const val DEFAULT_SEED = 42
