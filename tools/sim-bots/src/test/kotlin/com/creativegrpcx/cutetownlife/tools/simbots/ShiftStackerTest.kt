package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.landTax
import com.creativegrpcx.cutetownlife.core.sim.shiftPay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShiftStackerTest {
    private fun run(start: (Int) -> GameState): List<BotRun> = SEEDS.map { seed ->
        ShiftStackerBot(start(seed)).let { BotRun("stacker", seed, it.play(30), it.rejections.size) }
    }

    @Test
    fun itWorksTwoShiftsEveryDayAndNothingElse() {
        val bot = ShiftStackerBot(GameState.newFarmer(seed = 1)).apply { play(14) }
        val byDay = bot.log.groupBy { it.date }
        assertEquals(14, byDay.size)
        byDay.values.forEach { day ->
            assertEquals(
                listOf(Clock.at(5, 0), Clock.at(10, 0)),
                day.filter {
                    it.action is Action.WorkShift
                }.map { it.at },
            )
            assertTrue(
                day.all {
                    it.action is Action.WorkShift || it.action is Action.Walk || it.action == Action.Sleep
                },
            )
        }
        assertEquals(0, bot.rejections.size)
    }

    /**
     * The doc's side-job targets at CTL-830's rates (P375 a shift, P535 foreman): Design Review M1's week 1 P450–650
     * and days 24–30 P700–950 scaled with the rates (x1.34, PO decision on PR #220 Q2) to week 1 P603–871 and days
     * 24–30 P938–1,273 (the medians of 5 seeds). Those are the targets for side jobs without the worker's perk (the
     * farmer and the vendor here); the worker's shifts pay 19% more (CTL-851: its week 1 now reads P892, above P871), so
     * it is held to its own Early targets in checks.json: week 1 P700–1,200, days 24–30 P1,200–1,800 (CTL-844, CTL-851).
     */
    @Test
    fun sideJobsAloneMeetTheDocsSideJobTargets() {
        // A farmer pays rent on its 4 starting plots on each season's first night (days 1 and 29, CTL-310), side jobs
        // or not: its shifts alone are the week's net with that rent added back.
        val plotRent = 4 * Balance.DEFAULT.plotRentPerSeason / 7.0

        // Every role pays the season's land tax on night 28 (CTL-407), inside days 24-30: added back the same way.
        fun landTax(start: GameState) = start.landTax(start.players.single()) / 7.0
        val farmer = run { GameState.newFarmer(it) }
        assertTrue(median(farmer.map { it.week1Average + plotRent })!! in WEEK_1, "farmer week 1")
        val farmerTax = landTax(GameState.newFarmer(1))
        assertTrue(
            median(farmer.map { it.lastWeekAverage + plotRent + farmerTax })!! in LAST_WEEK,
            "farmer days 24-30",
        )
        listOf<Triple<(Int) -> GameState, ClosedFloatingPointRange<Double>, ClosedFloatingPointRange<Double>>>(
            Triple({ GameState.newWorker(it) }, WORKER_WEEK_1, WORKER_LAST_WEEK),
            Triple({ GameState.newVendor(it) }, WEEK_1, LAST_WEEK),
        ).forEach { (start, week1Band, lastWeekBand) ->
            val runs = run(start)
            val week1 = median(runs.map { it.week1Average.toDouble() })!!
            val lastWeek = median(runs.map { it.lastWeekAverage.toDouble() })!! + landTax(start(1))
            assertTrue(week1 in week1Band, "week 1 $week1")
            assertTrue(lastWeek in lastWeekBand, "days 24-30 $lastWeek")
        }
    }

    /** CTL-830's rates: the same days at P375 a shift and the P535 foreman, 34% more. */
    @Test
    fun theDefaultRatesPayAThirdMore() {
        // The worker (perk 19, CTL-851): 2 x 446 at Labor 1, 2 x 637 as foreman; from day 29 at the wage index 1012,
        // 2 x 644.
        val worker = run { GameState.newWorker(it) }
        assertEquals(892, worker.first().days.first().net)
        assertEquals(2 * Balance.DEFAULT.shiftPay(4, Role.WORKER, 1_012), worker.first().days[29].net)
        assertEquals(1_288, worker.first().days[29].net)
    }

    private companion object {
        /** Design Review M1's side-job targets x1.34 with the rates (PO decision, PR #220 Q2). */
        val WEEK_1 = 603.0..871.0
        val LAST_WEEK = 938.0..1_273.0

        /** The worker's own Early targets (checks.json; CTL-844, CTL-851 PO 2026-12-07). */
        val WORKER_WEEK_1 = 700.0..1_200.0
        val WORKER_LAST_WEEK = 1_200.0..1_800.0
    }
}
