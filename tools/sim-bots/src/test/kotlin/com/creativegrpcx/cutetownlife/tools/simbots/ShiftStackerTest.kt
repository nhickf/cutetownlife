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

    /** The doc's side-job targets: week 1 P450–650, days 24–30 P700–950 (the medians of 5 seeds). */
    @Test
    fun sideJobsAloneMeetTheDocsSideJobTargets() {
        // A farmer pays rent on its 4 starting plots on each season's first night (days 1 and 29, CTL-310), side jobs
        // or not: its shifts alone are the week's net with that rent added back.
        val plotRent = 4 * Balance.DEFAULT.plotRentPerSeason / 7.0

        // Every role pays the season's land tax on night 28 (CTL-407), inside days 24-30: added back the same way.
        fun landTax(start: GameState) = start.landTax(start.players.single()) / 7.0
        val farmer = run { GameState.newFarmer(it) }
        assertTrue(median(farmer.map { it.week1Average + plotRent })!! in 450.0..650.0, "farmer week 1")
        val farmerTax = landTax(GameState.newFarmer(1))
        assertTrue(
            median(farmer.map { it.lastWeekAverage + plotRent + farmerTax })!! in 700.0..950.0,
            "farmer days 24-30",
        )
        listOf<(Int) -> GameState>({ GameState.newWorker(it) }, { GameState.newVendor(it) })
            .forEach { start ->
                val runs = run(start)
                val week1 = median(runs.map { it.week1Average.toDouble() })!!
                val lastWeek = median(runs.map { it.lastWeekAverage.toDouble() })!! + landTax(start(1))
                assertTrue(week1 in 450.0..650.0, "week 1 $week1")
                assertTrue(lastWeek in 700.0..950.0, "days 24-30 $lastWeek")
            }
        // The worker: 2 x 322 at Labor 1, 2 x 460 as foreman (Labor 4 by day 14); from day 29 the town has grown
        // (120 to 123 residents) and the wage index with it (1012), so 2 x 466.
        val worker = run { GameState.newWorker(it) }
        assertEquals(644, worker.first().days.first().net)
        assertEquals(2 * Balance.DEFAULT.shiftPay(4, Role.WORKER, 1_012), worker.first().days[29].net)
        assertEquals(932, worker.first().days[29].net)
    }
}
