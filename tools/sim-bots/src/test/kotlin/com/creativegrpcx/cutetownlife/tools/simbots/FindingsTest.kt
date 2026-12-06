package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Style
import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-409: the round 2 findings run's extra measures. */
class FindingsTest {
    @Test
    fun theWatchedTableCountsCornTheAnimalsAteAndKeepsTheEvening() {
        val start = GameState.newButcher(seed = 1).let { state ->
            state.copy(
                players = state.players.map {
                    it.copy(
                        feedGrams = 0,
                        animals = listOf(Animal(1, AnimalKind.PIG)),
                        inventory = Inventory.of(ItemIds.CORN to 5L),
                        clock = Clock.at(7, 0),
                    )
                },
            )
        }
        val id = start.players.single().id
        val watched = WatchedTable(Table(start))
        assertNull(watched.apply(PlayerAction(id, Action.FeedAnimals)).rejection)
        val ate = 5 - watched.state.players.single().inventory.count(ItemIds.CORN)
        assertTrue(ate > 0, "a pig eats corn when there's no feed")
        assertEquals(ate, watched.watch.getValue(id).cornFed)
        assertEquals(1, watched.watch.getValue(id).cornFeedings)

        val evening = watched.state
        watched.apply(PlayerAction(id, Action.Sleep))
        assertEquals(evening, watched.evening, "the state the night started from")
    }

    @Test
    fun aStallWithNothingListedAtNightIsAnIdleRentNight() {
        // A vendor who goes straight to bed and keeps its stall (stallIdleDays out of reach): nothing on it, rent
        // charged.
        fun days(tunables: Tunables): List<Map<String, String>> {
            val recorder = Recorder("t", 1, daily = false)
            val again = World(listOf(ActorSpec(Kind.HUMAN, Role.VENDOR, Style.IDLE)), seed = 1, tunables)
            recorder.begin(again)
            again.play(7, recorder::afterNight)
            return recorder.days.records()
        }
        val kept = days(Balance.DEFAULT.copy(stallIdleDays = 1_000))
        assertTrue(kept.any { it["idle_stall"] == "1" }, "an idle vendor rents an empty stall: $kept")
        assertTrue(kept.filter { it["actions"] == "0" }.all { it["idle_stall"] == "1" }, "every day it only slept")
        // CTL-412: by default it gives the stall up on its first off day, so no night rents an empty stall.
        assertTrue(days(Balance.DEFAULT).none { it["idle_stall"] == "1" })
    }

    @Test
    fun findingsReportEveryMeasureTheTicketAsksFor() {
        val scenario = Scenarios.named("server-4")
        val findings = Findings.of(scenario, seeds = 1, years = 1, overrides = emptyMap(), book = CheckBooks.load())
        val report = findings.report()
        listOf("Idle stall rent", "Corn", "Events:", "Events on and off", "Board posting on and off", "Trade:")
            .plus(listOf("Storms on and off", "storms on / off", "bad_luck no storm"))
            .forEach { assertTrue(it in report, "$it in\n$report") }
        assertEquals(listOf("BUTCHER", "FARMER", "FISHER", "VENDOR", "WORKER"), findings.idleStall().map { it.role })
        // Board posting off: no brain posts, so nothing is traded between players.
        assertTrue(findings.boardOff.flatMap { it.recorder.days.column("flow_player_to_player") }.all { it == "0" })
        // Events off: no event at all, the calendar's included.
        assertTrue(findings.eventsOff.all { it.recorder.events.rows.isEmpty() })
        assertTrue(findings.runs.single().recorder.events.rows.isNotEmpty())
        // Storms off (CTL-837): no landfall all year, while the scenario as it is has some.
        assertTrue(findings.stormsOff.single().recorder.days.column("landfall").all { it.isEmpty() })
        assertTrue(findings.runs.single().recorder.days.column("landfall").any { it.isNotEmpty() })
    }

    /** An actor's daily rows: [income] a day, a landfall of [kind] on [landfall]. */
    private fun days(role: String, income: (Int) -> Int, landfall: Int? = null, kind: String = "TYPHOON") =
        (1..60).map { day ->
            mapOf(
                "day" to "$day",
                "actor" to "p1",
                "role" to role,
                "style" to "CAREFUL",
                "income" to "${income(day)}",
                "landfall" to if (day == landfall) kind else "",
            )
        }

    @Test
    fun aStormCostsWhatTheSameSeedEarnedWithoutIt() {
        // CTL-837: ₱100 a day without storms. With a typhoon on day 40 the farmer earns 0 for two days and ₱50 on the
        // 7th: 2.5 good days, the 7th day short by half a good day.
        val off = SeedTables(60, daily = days("FARMER", { 100 }))
        val on = SeedTables(
            60,
            daily = days("FARMER", { day ->
                if (day in 40..41) {
                    0
                } else if (day == 46) {
                    50
                } else {
                    100
                }
            }, landfall = 40),
        )
        val cost = Findings.stormCosts(listOf(on), listOf(off), recover = 7).single()
        assertEquals("FARMER", cost.role)
        assertEquals(1, cost.windows)
        assertEquals(2.5, cost.storms!!, 1e-9)
        assertNull(cost.superTyphoon)
        assertEquals(0.5, cost.lastDay!!, 1e-9)
        // A super typhoon counts apart; a season that is lean both ways costs nothing.
        val lean = { day: Int -> if (day >= 38) 40 else 100 }
        val superCost = Findings.stormCosts(
            listOf(SeedTables(60, daily = days("FARMER", lean, landfall = 40, kind = "SUPER_TYPHOON"))),
            listOf(SeedTables(60, daily = days("FARMER", lean))),
            recover = 7,
        ).single()
        assertNull(superCost.storms)
        assertEquals(0.0, superCost.superTyphoon!!, 1e-9)
    }

    @Test
    fun theStormsOffRunReadsTheLandfallDaysOfTheStormRun() {
        // A lean week that comes with the season reads as storm harm in Bad luck though no storm hit (CTL-837).
        val lean = { day: Int -> if (day in 40..46) 20 else 100 }
        val on = SeedTables(60, daily = days("VENDOR", lean, landfall = 40))
        val off = SeedTables(60, daily = days("VENDOR", lean))
        val moved = Findings.withLandfalls(listOf(off), listOf(on)).single()
        assertEquals("TYPHOON", moved.daily.single { it.dayNumber == 40 }["landfall"])
        assertEquals(listOf("TYPHOON"), moved.daily.map { it["landfall"] }.filter { !it.isNullOrEmpty() })
        val cost = Findings.stormCosts(listOf(on), listOf(off), recover = 7).single()
        assertEquals(0.0, cost.storms!!, 1e-9)
        val windows = CheckRules.BadLuck.windows(moved, recoverDays = 7).single()
        assertTrue(windows.excess(superTyphoon = false)!! > 0, "the check reads the lean week as harm")
    }

    @Test
    fun noStormsIsAnEmptyOddsTable() {
        val tunables = Balance.DEFAULT.withOverrides(Findings.stormsOff(emptyMap()))
        assertTrue(tunables.stormTenthsPerSeason.values.all { it.isEmpty() })
    }

    @Test
    fun aDayFallsInItsYearAndSeason() {
        assertEquals(1 to Season.DRY, Findings.seasonOf(1))
        assertEquals(1 to Season.RAINY, Findings.seasonOf(29))
        assertEquals(2 to Season.DRY, Findings.seasonOf(113))
    }

    @Test
    fun theDisplayPaybackComparesTheSameVendorWithAndWithout() {
        // Over a season the display gains (in its first week it doesn't: the extra sales go into more stock).
        val payback = DisplayPayback.of(seed = 1)
        assertTrue(payback.extraPerDay > 0, "the display sells more: $payback")
        assertEquals(payback.price / payback.extraPerDay, payback.days)
    }

    @Test
    fun aLoneVendorsDisplayPaysBackWithinOneSeason() {
        // CTL-501: at ₱1,200 the median over the seeds is at most 28 days, judged as `payback` judges it (CTL-510).
        val paybacks = SEEDS.map { DisplayPayback.of(it) }
        assertEquals(1_200, paybacks.first().price)
        assertTrue(DisplayPayback.paysBack(paybacks), "$paybacks")
        assertTrue("target ≤ 28: met" in DisplayPayback.report(paybacks, GameDate.DAYS_PER_SEASON))
    }

    @Test
    fun aDisplayThatPaysBackIn43DaysMissesTheTarget() {
        // CTL-510: the test and the command share one verdict, and 43 days fails it.
        val paybacks = SEEDS.map { DisplayPayback(it, extraPerDay = 1_200 / 43.0, price = 1_200) }
        assertFalse(DisplayPayback.paysBack(paybacks))
        val report = DisplayPayback.report(paybacks, GameDate.DAYS_PER_SEASON)
        assertTrue("43.0 days (target ≤ 28: MISSED)" in report, report)
        assertTrue("≤ P781" in report, "the back-solved price: $report")
        // Over a year the same numbers are report only: the target is the first season's.
        assertTrue("report only" in DisplayPayback.report(paybacks, GameDate.DAYS_PER_YEAR))
    }
}
