package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * CTL-403 (Design Review E1, what-if 40): a butcher with P6,500 and P1,000 piglets bought animals it couldn't feed and
 * stayed in debt for 20 seasons. With a feed reserve before every animal it buys, it never spirals.
 */
class ButcherLowCashTest {
    private val runs = runWorld(Scenarios.named("butcher-low-cash"), daily = true)

    @Test
    fun noDebtSpiral() {
        val result = runChecks(runs.map(SeedTables::of), CheckBooks.load()).single { it.spec.id == "no_debt_spiral" }
        assertEquals(Verdict.PASS, result.verdict, result.measured)
    }

    @Test
    fun theButchersNetWorthIsPositiveAtTheEndOfEveryYear() {
        assertEquals(5, runs.size)
        runs.forEach { run ->
            val yearEnds = run.recorder.days.records().filter {
                it["role"] == "BUTCHER" && it.getValue("day").toInt() % GameDate.DAYS_PER_YEAR == 0
            }
            assertEquals(run.scenario.years, yearEnds.size, "seed ${run.seed}")
            yearEnds.forEach {
                val netWorth = it.getValue("net_worth").toLong()
                assertTrue(netWorth > 0, "seed ${run.seed}, day ${it["day"]}: net worth P$netWorth")
            }
        }
    }
}
